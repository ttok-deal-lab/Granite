package com.estateslug.slug.productfilter

import com.estateslug.slug.data.network.search.SearchQuery
import com.estateslug.slug.home.AuctionStatusFilterType
import com.estateslug.slug.home.BuildingFilterType
import com.estateslug.slug.home.Price
import com.estateslug.slug.home.bottomsheet.sorting.SortingType
import com.estateslug.slug.home.component.FilterButtonState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 홈·검색 VM이 하나씩 소유한다(합성). ViewModel이 아니고 Hilt·Android 의존도 없다.
 * 생성자는 코루틴을 시작하지 않고 [baseQuery]도 부르지 않는다 — VM 필드 선언 순서와 무관하게 안전하다(F04).
 * 버튼 목록·확정 쿼리는 apply 함수 안에서 MutableStateFlow를 동기 갱신한다(stateIn 파생 금지 — 구독자가 없으면 늦게 갱신된다).
 */
class ProductFilterController(
    scope: CoroutineScope,
    /** 첫 목록 조회 쿼리 — 홈 SearchQuery(), 검색 SearchQuery(keyword = 키워드.ifBlank { "unknown" }) (현행 값 그대로) */
    initialQuery: SearchQuery,
    /** 화면별 기본 조건. 홈: SearchQuery(keyword="unknown", region, district), 검색: SearchQuery(keyword=입력값.trim().ifBlank{"unknown"}) */
    private val baseQuery: () -> SearchQuery,
    /** 개수 조회 — { q -> remoteSearchRepository.getProductListByCursor("", q).map { it.totalCount } } */
    fetchCount: suspend (SearchQuery) -> Result<Long>,
    /** VM의 numberOfProduct.value — 시트를 열 때 임시 개수 초기값 */
    private val currentTotalCount: () -> Long,
    tempCountDelayMillis: Long = TempProductCounter.DEFAULT_DELAY_MILLIS,
) : ProductFilterActions {

    private val _filterState = MutableStateFlow(ProductFilterState())
    override val filterState: StateFlow<ProductFilterState> = _filterState.asStateFlow()

    private val _buttonStates = MutableStateFlow(FilterButtonState.defaultStateList)

    /** 초기값 FilterButtonState.defaultStateList(가격 자리값 포함). 정렬 변경 때는 갱신하지 않음(현행) */
    val buttonStates: StateFlow<List<FilterButtonState>> = _buttonStates.asStateFlow()

    private val _appliedQuery = MutableStateFlow(initialQuery)

    /** 목록 조회용 확정 쿼리(구 _queryState). VM이 debounce(250) 수집과 fetchPage에서 읽는다 */
    val appliedQuery: StateFlow<SearchQuery> = _appliedQuery.asStateFlow()

    // 바텀시트 내 매물 수 표시용
    private val tempCounter = TempProductCounter(
        scope = scope,
        fetchTotalCount = fetchCount,
        delayMillis = tempCountDelayMillis,
    )
    override val tempProductSize: StateFlow<Long> = tempCounter.count
    override val isTempCountLoading: StateFlow<Boolean> = tempCounter.isLoading

    override fun changeVerifiedSelected() {
        applyFilter { it.toggleVerified() }
    }

    override fun changeFinishedSelected() {
        applyFilter { it.toggleFinished() }
    }

    override fun changeBuildingFilterSelectList(list: List<BuildingFilterType>) {
        applyFilter { it.withBuildingTypes(list) }
    }

    override fun changeAuctionFilterSelectList(list: List<AuctionStatusFilterType>) {
        applyFilter { it.withAuctionStatuses(list) }
    }

    override fun changePriceRange(price: Price) {
        applyFilter { it.withPrice(price) }
    }

    /** 정렬은 칩을 다시 계산하지 않는다(현행) — 확정 쿼리만 갱신 */
    override fun requestChangeSortingType(type: SortingType) {
        _filterState.value = _filterState.value.withSortingType(type)
        refresh()
    }

    override fun updateTempBuildingFilter(tempList: List<BuildingFilterType>) {
        tempCounter.request(_appliedQuery.value.withTempBuildingTypes(tempList))
    }

    override fun updateTempAuctionFilter(tempList: List<AuctionStatusFilterType>) {
        tempCounter.request(_appliedQuery.value.withTempAuctionStatuses(tempList))
    }

    override fun updateTempPriceRange(price: Price) {
        tempCounter.request(_appliedQuery.value.withTempPrice(price))
    }

    override fun fetchTempCountFromTotal() {
        tempCounter.postCount(currentTotalCount)
    }

    /** baseQuery가 바뀐 뒤(지역 변경·검색어 확정) 현재 필터로 appliedQuery를 다시 만든다. 칩은 그대로 둔다(현행) */
    fun refresh() {
        _appliedQuery.value = _filterState.value.applyTo(baseQuery())
    }

    /** VM 수집기가 첫 페이지 로드 뒤 부른다 — 확정 총계를 임시 개수에 반영 */
    fun onTotalCountLoaded(total: Long) {
        tempCounter.setCount(total)
    }

    /** 구 clearTempQuery(호출처 0건, F20 fix에서 연결) */
    fun clearTempCount() {
        tempCounter.clear()
    }

    /** 필터 변경 공통 순서: 상태 갱신 → 칩 재계산 → 확정 쿼리 갱신(기존 updateFilterState → refreshPagingByCurrentFilters) */
    private inline fun applyFilter(transform: (ProductFilterState) -> ProductFilterState) {
        val state = transform(_filterState.value)
        _filterState.value = state
        _buttonStates.value = state.toButtonStates()
        refresh()
    }
}
