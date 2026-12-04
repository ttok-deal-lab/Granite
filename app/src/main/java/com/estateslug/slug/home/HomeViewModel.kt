package com.estateslug.slug.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.estateslug.slug.data.favorite.FavoriteStateStore
import com.estateslug.slug.data.favorite.withFavoriteOverride
import com.estateslug.slug.data.favorite.withFavoriteOverrides
import com.estateslug.slug.data.network.search.RemoteSearchRepository
import com.estateslug.slug.data.network.search.SearchQuery
import com.estateslug.slug.home.ProductItemUiModel.Companion.toUiModel
import com.estateslug.slug.home.bottomsheet.location.Location
import com.estateslug.slug.home.bottomsheet.location.Location.Companion.toRegion
import com.estateslug.slug.productfilter.FilterButtonState
import com.estateslug.slug.productfilter.ProductFilterActions
import com.estateslug.slug.productfilter.ProductFilterController
import com.estateslug.slug.util.CursorPaginationState
import com.estateslug.slug.util.CursorPaginator
import com.estateslug.slug.util.LoadResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val remoteSearchRepository: RemoteSearchRepository,
    private val favoriteStateStore: FavoriteStateStore,
) : ViewModel() {

    //HOME location

    private val _selectedMainLocation: MutableStateFlow<Location.LocationMain> =
        MutableStateFlow(Location.LocationMain.ALL)
    val selectedMainLocation: StateFlow<Location.LocationMain> = _selectedMainLocation.asStateFlow()

    private val _selectedSubLocation: MutableStateFlow<Location.LocationSub> =
        MutableStateFlow(Location.LocationSub.ALL.ALL)
    val selectedSubLocation: StateFlow<Location.LocationSub> = _selectedSubLocation.asStateFlow()

    //HOME location

    // init의 수집기가 쓰므로 init보다 먼저 선언한다(F04)
    private val _numberOfProduct: MutableStateFlow<Long> = MutableStateFlow(0L)
    val numberOfProduct = _numberOfProduct.asStateFlow()

    private val _hasProducts = MutableStateFlow(true)

    /**
     * '인증매물이란?' 배너 표시 여부(F12) — 목록에 매물이 있을 때만 보인다. 첫 페이지 조회가 성공했을 때만
     * 총계로 갱신하고, 조회 중·실패·취소 때는 직전 값을 둔다(조회마다 깜빡이지 않게).
     * 처음 값은 true — 첫 조회 전에 숨겼다가 띄우면 목록이 아래로 밀린다
     */
    val hasProducts: StateFlow<Boolean> = _hasProducts.asStateFlow()

    /**
     * 필터·정렬·바텀시트 임시 개수. 첫 조회는 SearchQuery()(district "unkwon"),
     * 필터·지역을 바꾼 뒤부터는 지역이 들어간 기본 조건 위에 현재 필터를 얹는다.
     * 컨트롤러는 VM 안에만 두고, 화면에는 [filter]와 [filterButtonStates]만 내보낸다
     */
    private val filterController = ProductFilterController(
        scope = viewModelScope,
        initialQuery = SearchQuery(),
        baseQuery = {
            SearchQuery(
                keyword = "unknown", // 홈은 키워드 검색이 없다 — 검색 화면은 SearchViewModel이 자기 baseQuery에 넣는다
                region = selectedMainLocation.value.toRegion(),
                district = selectedSubLocation.value.toDistrict(),
            )
        },
        fetchCount = { query ->
            remoteSearchRepository.getProductListByCursor("", query).map { it.totalCount }
        },
        currentTotalCount = { _numberOfProduct.value },
    )

    /** 칩·바텀시트가 읽고 부르는 필터 계약 — 컨트롤러 전용 함수(refresh·reloadNow 등)는 화면에서 부를 수 없다 */
    val filter: ProductFilterActions = filterController

    /** 필터 칩 5개 */
    val filterButtonStates: StateFlow<List<FilterButtonState>> = filterController.buttonStates

    // raw 상태는 서버 진실 그대로 두고(스마트 리프레시 hasSameData 비오염),
    // 관심 오버레이는 방출 시점에 병합한다
    private val _paginationState = MutableStateFlow(CursorPaginationState<ProductItemUiModel>())
    val paginationState: StateFlow<CursorPaginationState<ProductItemUiModel>> =
        combine(_paginationState, favoriteStateStore.overrides) { state, overrides ->
            state.withFavoriteOverrides(overrides)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), _paginationState.value)

    /**
     * 지금 목록을 불러온 쿼리. 다음 페이지도 이 쿼리로 부른다 — 확정 쿼리는 재조회보다 250ms 먼저 바뀌므로,
     * 그사이 loadMore가 확정 쿼리를 읽으면 새 쿼리에 옛 목록의 커서를 붙여 보낸다
     */
    private var listQuery: SearchQuery = filterController.appliedQuery.value

    private val paginator = CursorPaginator(
        state = _paginationState,
        fetchPage = { cursor ->
            val page = remoteSearchRepository.getProductListByCursorWithFavorites(cursor, listQuery)
            val items = page.items.map { it.toUiModel() }
            favoriteStateStore.onServerStateObserved(items.associate { it.id to it.isFavorite })
            com.estateslug.slug.util.CursorPage(
                items = items,
                nextCursor = page.nextCursor,
                totalCount = page.totalCount,
            )
        }
    )

    init {
        viewModelScope.launch {
            filterController.listLoadRequests().collectLatest { query -> loadInitialAndPublishCount(query) }
        }
        viewModelScope.launch {
            // raw 상태도 변경 이벤트로 함께 패치한다 — 오버레이만 믿으면 다른 화면의 fetch가
            // 오버레이를 축출한 순간 stale한 raw 값이 노출되어 하트가 되돌아간다
            favoriteStateStore.changes.collect { change ->
                _paginationState.update { state ->
                    state.copy(items = state.items.map { item ->
                        if (item.id == change.productId) item.withFavoriteOverride(change.isFavorite)
                        else item
                    })
                }
            }
        }
    }

    fun loadMore() {
        viewModelScope.launch { paginator.loadMore() }
    }

    /** 쿼리 변경과 같은 수집기로 다시 부른다 — 따로 띄우면 쿼리 변경 조회와 겹쳐 늦게 끝난 쪽이 덮어쓴다 */
    fun retryInitialLoad() {
        filterController.reloadNow()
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
        val totalCount = _paginationState.value.totalCount
        _numberOfProduct.emit(totalCount)
        if (result == LoadResult.LOADED) _hasProducts.value = totalCount > 0
        filterController.onTotalCountLoaded(totalCount)
    }

    //HOME location
    fun requestChangeLocationChanged(
        mainLocation: Location.LocationMain,
        subLocation: Location.LocationSub
    ) {
        _selectedMainLocation.update { mainLocation }
        _selectedSubLocation.update { subLocation }

        //TODO : filter초기화
        filterController.refresh()
    }
    //HOME location
}
