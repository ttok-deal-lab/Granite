package com.estateslug.slug.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.estateslug.slug.data.favorite.FavoriteStateStore
import com.estateslug.slug.data.favorite.withFavoriteOverride
import com.estateslug.slug.data.favorite.withFavoriteOverrides
import com.estateslug.slug.data.network.search.RemoteSearchRepository
import com.estateslug.slug.data.network.search.SoldOutStatus
import com.estateslug.slug.data.network.search.Sort
import com.estateslug.slug.data.network.search.VerificationStatus
import com.estateslug.slug.home.ProductItemUiModel.Companion.toUiModel
import com.estateslug.slug.home.bottomsheet.location.Location
import com.estateslug.slug.home.bottomsheet.location.Location.Companion.toRegion
import com.estateslug.slug.home.bottomsheet.sorting.SortingType
import com.estateslug.slug.home.component.FilterButtonState
import com.estateslug.slug.productfilter.PriceFilterSpec
import com.estateslug.slug.productfilter.ProductFilterState
import com.estateslug.slug.productfilter.applyTo
import com.estateslug.slug.productfilter.toButtonStates
import com.estateslug.slug.productfilter.withTempAuctionStatuses
import com.estateslug.slug.productfilter.withTempBuildingTypes
import com.estateslug.slug.productfilter.withTempPrice
import com.estateslug.slug.util.CursorPaginationState
import com.estateslug.slug.util.CursorPaginator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val remoteSearchRepository: RemoteSearchRepository,
    private val favoriteStateStore: FavoriteStateStore,
) : ViewModel() {

    private val _queryState = MutableStateFlow(SearchQuery())
//    val queryState = _queryState.asStateFlow()

    private val _selectedSortingType: MutableStateFlow<SortingType> =
        MutableStateFlow(SortingType.NEWEST)
    val selectedSortingType = _selectedSortingType.asStateFlow()

    private val _stateList: MutableStateFlow<List<FilterButtonState>> =
        MutableStateFlow(FilterButtonState.defaultStateList)
    val stateList get() = _stateList.asStateFlow()
    // raw 상태는 서버 진실 그대로 두고(스마트 리프레시 hasSameData 비오염),
    // 관심 오버레이는 방출 시점에 병합한다
    private val _paginationState = MutableStateFlow(CursorPaginationState<ProductItemUiModel>())
    val paginationState: StateFlow<CursorPaginationState<ProductItemUiModel>> =
        combine(_paginationState, favoriteStateStore.overrides) { state, overrides ->
            state.withFavoriteOverrides(overrides)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), _paginationState.value)

    private val paginator = CursorPaginator(
        state = _paginationState,
        fetchPage = { cursor ->
            val query = _queryState.value
            val page = remoteSearchRepository.getProductListByCursorWithFavorites(cursor, query)
            val items = page.items.map { it.toUiModel() }
            favoriteStateStore.onServerStateObserved(items.associate { it.id to it.isFavorite })
            com.estateslug.slug.util.CursorPage(
                items = items,
                nextCursor = page.nextCursor,
                totalCount = page.totalCount,
            )
        }
    )

    private var _tempCountJob: Job? = null

    init {
        viewModelScope.launch {
            _queryState
                .debounce(250)
                .distinctUntilChanged()
                .collectLatest {
                    _numberOfProduct.emit(0L)
                    paginator.loadInitial()
                    val totalCount = _paginationState.value.totalCount
                    _numberOfProduct.emit(totalCount)
                    _tempProductSize.emit(totalCount)
                }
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

    fun retryInitialLoad() {
        viewModelScope.launch { paginator.loadInitial() }
    }

    private val _numberOfProduct: MutableStateFlow<Long> = MutableStateFlow(0L)
    val numberOfProduct = _numberOfProduct.asStateFlow()

    private val _tempProductSize: MutableStateFlow<Long> = MutableStateFlow(0L)
    val tempProductSize get() = _tempProductSize.asStateFlow()

    private val _isTempCountLoading: MutableStateFlow<Boolean> = MutableStateFlow(false)
    val isTempCountLoading: StateFlow<Boolean> = _isTempCountLoading.asStateFlow()


    private var isFinishedProductFilterSelected = false
    private var isVerifiedFilterSelected = false
    private val _buildingFilterSelectedList: MutableStateFlow<List<BuildingFilterType>> =
        MutableStateFlow(listOf())
    val buildingFilterSelectedList get() = _buildingFilterSelectedList.asStateFlow()

    private val _auctionStateFilterSelectedList: MutableStateFlow<List<AuctionStatusFilterType>> =
        MutableStateFlow(listOf())
    val auctionStateFilterSelectedList get() = _auctionStateFilterSelectedList.asStateFlow()

    private val _minPrice: MutableStateFlow<Long> = MutableStateFlow(PriceFilterSpec.MIN_PRICE)
    val minPrice get() = _minPrice.asStateFlow()
    private val _maxPrice: MutableStateFlow<Long> = MutableStateFlow(PriceFilterSpec.MAX_PRICE)
    val maxPrice get() = _maxPrice.asStateFlow()

    private val _priceRange: MutableStateFlow<Price> =
        MutableStateFlow(Price.Range(minPrice.value, maxPrice.value))
    val priceRange get() = _priceRange.asStateFlow()

    //HOME location

    private val _selectedMainLocation: MutableStateFlow<Location.LocationMain> =
        MutableStateFlow(Location.LocationMain.ALL)
    val selectedMainLocation get() = _selectedMainLocation.asStateFlow()

    private val _selectedSubLocation: MutableStateFlow<Location.LocationSub> =
        MutableStateFlow(Location.LocationSub.ALL.ALL)
    val selectedSubLocation get() = _selectedSubLocation.asStateFlow()

    //HOME location


    /** 흩어진 필터 필드를 공통 상태로 묶는다 — 칩·쿼리 조립은 ProductFilterState에 맡긴다 */
    private fun currentState(): ProductFilterState = ProductFilterState(
        isVerifiedSelected = isVerifiedFilterSelected,
        buildingTypes = buildingFilterSelectedList.value,
        auctionStatuses = auctionStateFilterSelectedList.value,
        price = priceRange.value,
        isFinishedSelected = isFinishedProductFilterSelected,
        sortingType = selectedSortingType.value,
    )

    private fun updateFilterState() {
        _stateList.value = currentState().toButtonStates()
    }

    private fun refreshPagingByCurrentFilters() {
        _queryState.value = buildQueryFromCurrentStates()
    }

    private fun buildQueryFromCurrentStates(): SearchQuery =
        currentState().applyTo(
            SearchQuery(
                keyword = "unknown",//TODO : 검색에서는 처리 되어야함!
                region = selectedMainLocation.value.toRegion(),
                district = selectedSubLocation.value.toDistrict(),
            )
        )

    fun changeFinishedSelected() {
        isFinishedProductFilterSelected = !isFinishedProductFilterSelected
        updateFilterState()
        refreshPagingByCurrentFilters()
    }

    fun changeAuctionFilterSelectList(list: List<AuctionStatusFilterType>) {
        //TODO : 더나은 sorting이 필요 할 것으로 예상.
        _auctionStateFilterSelectedList.update {
            AuctionStatusFilterType.entries.filter { list.contains(it) }
        }
        updateFilterState()
        refreshPagingByCurrentFilters()
    }

    fun changeBuildingFilterSelectList(list: List<BuildingFilterType>) {
        //TODO : 더나은 sorting이 필요 할 것으로 예상.
        _buildingFilterSelectedList.update {
            BuildingFilterType.entries.filter { list.contains(it) }
        }
        updateFilterState()
        refreshPagingByCurrentFilters()
    }

    fun changeVerifiedSelected() {
        isVerifiedFilterSelected = !isVerifiedFilterSelected
        updateFilterState()
        refreshPagingByCurrentFilters()
    }

    fun changePriceRange(price: Price) {
        _priceRange.update { price }
        updateFilterState()
        refreshPagingByCurrentFilters()
    }

    fun requestChangeSortingType(type: SortingType) {
        _selectedSortingType.value = type
        refreshPagingByCurrentFilters()
    }

    //HOME location
    fun requestChangeLocationChanged(
        mainLocation: Location.LocationMain,
        subLocation: Location.LocationSub
    ) {
        _selectedMainLocation.update { mainLocation }
        _selectedSubLocation.update { subLocation }

        //TODO : filter초기화
        refreshPagingByCurrentFilters()
    }
    //HOME location

    fun updateTempBuildingFilter(tempList: List<BuildingFilterType>) {
        fetchTempCount(_queryState.value.withTempBuildingTypes(tempList))
    }

    fun updateTempAuctionFilter(tempList: List<AuctionStatusFilterType>) {
        fetchTempCount(_queryState.value.withTempAuctionStatuses(tempList))
    }

    fun updateTempPriceRange(price: Price) {
        fetchTempCount(_queryState.value.withTempPrice(price))
    }

    private fun fetchTempCount(query: SearchQuery) {
        _tempCountJob?.cancel()
        _tempCountJob = viewModelScope.launch {
            _isTempCountLoading.value = true
            delay(300)
            remoteSearchRepository.getProductListByCursor("", query)
                .onSuccess { _tempProductSize.emit(it.totalCount) }
            _isTempCountLoading.value = false
        }
    }

    fun fetchTempCountFromTotal() {
        viewModelScope.launch {
            _tempProductSize.emit(_numberOfProduct.value)
        }
    }


    fun clearTempQuery() {
        _tempCountJob?.cancel()
        _isTempCountLoading.value = false
        viewModelScope.launch { _tempProductSize.emit(0L) }
    }
}


data class SearchQuery(
    val keyword: String = "unknown",
    val region: com.estateslug.slug.data.network.search.Region = com.estateslug.slug.data.network.search.Region.ALL,
    val district: String = "unkwon",
    val buildType: List<com.estateslug.slug.data.network.search.BuildType> = listOf(com.estateslug.slug.data.network.search.BuildType.ALL),
    val auctionFailCount: List<com.estateslug.slug.data.network.search.AuctionFailCount> = listOf(
        com.estateslug.slug.data.network.search.AuctionFailCount.ALL
    ),
    val verificationStatus: VerificationStatus = VerificationStatus.ALL,
    val minimumPrice: Long = -1,
    val maximumPrice: Long = -1,
    val soldOutStatus: SoldOutStatus = SoldOutStatus.ALL,
    val sort: Sort = Sort.LATEST_REGISTERED,
)
