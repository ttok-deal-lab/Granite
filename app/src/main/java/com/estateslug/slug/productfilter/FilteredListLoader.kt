package com.estateslug.slug.productfilter

import com.estateslug.slug.data.network.search.SearchQuery
import com.estateslug.slug.util.CursorPage
import com.estateslug.slug.util.CursorPaginationState
import com.estateslug.slug.util.CursorPaginator
import com.estateslug.slug.util.LoadResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * 필터를 건 매물 목록의 조회와 개수 반영 — 홈·검색 VM이 하나씩 소유한다(합성). ViewModel이 아니고 Hilt·Android 의존도 없다.
 * [filter]의 목록 조회 요청을 받아 첫 페이지를 부르고, 끝나면 '상품 N'·배너·시트 임시 개수에 총계를 반영한다.
 *
 * 생성자는 코루틴을 시작하지 않고 baseQuery도 부르지 않는다(F04). VM 선언 순서는 목록 상태 → 컨트롤러 → 이 클래스 → init이고,
 * 컨트롤러의 currentTotalCount는 `{ listLoader.numberOfProduct.value }`로 넘긴다(람다라 생성 중에는 불리지 않는다).
 * 목록 아이템 타입은 화면 쪽 것(ProductItemUiModel)이라 타입 인자로 받는다 — productfilter가 home을 참조하지 않게.
 */
class FilteredListLoader<T>(
    private val scope: CoroutineScope,
    private val filter: ProductFilterController,
    /** VM이 만들어 넘긴다 — 홈은 관심 상태 패치에 이 상태를 계속 직접 쓴다 */
    private val state: MutableStateFlow<CursorPaginationState<T>>,
    /** 페이지 조회. 쿼리는 [filter]의 확정 쿼리가 아니라 지금 목록을 불러온 쿼리다 */
    fetchPage: suspend (cursor: String?, query: SearchQuery) -> CursorPage<T>,
) {
    private val _numberOfProduct = MutableStateFlow(0L)

    /** '상품 N' — 첫 페이지 조회가 끝날 때 목록 총계로 갱신한다 */
    val numberOfProduct: StateFlow<Long> = _numberOfProduct.asStateFlow()

    private val _hasProducts = MutableStateFlow(true)

    /**
     * '인증매물이란?' 배너 표시 여부(F12) — 목록에 매물이 있을 때만 보인다. 첫 페이지 조회가 성공했을 때만
     * 총계로 갱신하고, 조회 중·실패·취소 때는 직전 값을 둔다(조회마다 깜빡이지 않게).
     * 처음 값은 true — 첫 조회 전에 숨겼다가 띄우면 목록이 아래로 밀린다
     */
    val hasProducts: StateFlow<Boolean> = _hasProducts.asStateFlow()

    /**
     * 지금 목록을 불러온 쿼리. 다음 페이지도 이 쿼리로 부른다 — 확정 쿼리는 재조회보다 250ms 먼저 바뀌므로,
     * 그사이 loadMore가 확정 쿼리를 읽으면 새 쿼리에 옛 목록의 커서를 붙여 보낸다
     */
    private var listQuery: SearchQuery = filter.appliedQuery.value

    private val paginator = CursorPaginator(
        state = state,
        fetchPage = { cursor -> fetchPage(cursor, listQuery) },
    )

    /** 목록 조회 수집기. 재시도 신호가 채널이라 수집기는 하나만 둔다 */
    private var loadJob: Job? = null

    /**
     * 목록 조회 수집을 시작한다. 두 번째 호출부터는 아무것도 하지 않는다.
     * 부르는 시점은 화면마다 다르다 — 홈은 init에서 바로, 검색은 검색어를 처음 확정할 때(F19)
     */
    fun start() {
        if (loadJob != null) return
        loadJob = scope.launch {
            filter.listLoadRequests().collectLatest { query -> loadInitialAndPublishCount(query) }
        }
    }

    /** 목록을 비우고 첫 페이지 로딩 상태로 바꾼다 — 조회를 곧 시작할 호출자가 그 사이 빈 화면을 그리지 않게 */
    fun showInitialLoading() {
        paginator.showInitialLoading()
    }

    fun loadMore() {
        scope.launch { paginator.loadMore() }
    }

    /** 쿼리 변경과 같은 수집기로 다시 부른다 — 따로 띄우면 쿼리 변경 조회와 겹쳐 늦게 끝난 쪽이 덮어쓴다 */
    fun retry() {
        filter.reloadNow()
    }

    /**
     * 첫 페이지 조회와 개수 반영을 한 묶음으로 둔다 — 쿼리 변경과 '다시 시도'가 같은 길을 타야
     * 재시도 뒤에도 '상품 N'과 시트 버튼 건수가 채워진다.
     * 개수는 조회가 끝난 시점의 목록 상태에서 한 번만 읽는다(관심 토글이 totalCount를 ±1 하므로 상태를 계속 따라가지 않는다).
     * 조회를 시작할 때 개수를 0으로 비우지 않는다 — '상품 N'은 로딩 중 shimmer라 보이지 않고,
     * 비우면 재조회 중에 연 시트가 그 0을 복사해 '0개 매물보기'를 띄운다.
     * 밀려난 조회는 아무것도 내보내지 않는다 — 그때 목록 상태는 뒤 조회의 로딩 상태(총계 0)라 같은 0이 나간다
     */
    private suspend fun loadInitialAndPublishCount(query: SearchQuery) {
        listQuery = query
        val result = paginator.loadInitial()
        if (result == LoadResult.SUPERSEDED) return
        val totalCount = state.value.totalCount
        _numberOfProduct.emit(totalCount)
        if (result == LoadResult.LOADED) _hasProducts.value = totalCount > 0
        filter.onTotalCountLoaded(totalCount)
    }
}
