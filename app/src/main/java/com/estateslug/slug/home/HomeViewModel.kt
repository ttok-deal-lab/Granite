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
import com.estateslug.slug.productfilter.ProductFilterController
import com.estateslug.slug.productfilter.ProductFilterState
import com.estateslug.slug.util.CursorPaginationState
import com.estateslug.slug.util.CursorPaginator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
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

    /**
     * 필터·정렬·바텀시트 임시 개수. 첫 조회는 SearchQuery()(district "unkwon"),
     * 필터·지역을 바꾼 뒤부터는 지역이 들어간 기본 조건 위에 현재 필터를 얹는다
     */
    val filter = ProductFilterController(
        scope = viewModelScope,
        initialQuery = SearchQuery(),
        baseQuery = {
            SearchQuery(
                keyword = "unknown",//TODO : 검색에서는 처리 되어야함!
                region = selectedMainLocation.value.toRegion(),
                district = selectedSubLocation.value.toDistrict(),
            )
        },
        fetchCount = { query ->
            remoteSearchRepository.getProductListByCursor("", query).map { it.totalCount }
        },
        currentTotalCount = { _numberOfProduct.value },
    )

    // 바텀시트가 아직 VM에서 직접 읽는 값 — 시트가 filter를 받게 되면 지운다(UI 전용 임시 파생)
    val selectedSortingType: StateFlow<SortingType> = filterField { it.sortingType }
    val buildingFilterSelectedList: StateFlow<List<BuildingFilterType>> = filterField { it.buildingTypes }
    val auctionStateFilterSelectedList: StateFlow<List<AuctionStatusFilterType>> =
        filterField { it.auctionStatuses }
    val priceRange: StateFlow<Price> = filterField { it.price }
    val minPrice: StateFlow<Long> = MutableStateFlow(PriceFilterSpec.MIN_PRICE).asStateFlow()
    val maxPrice: StateFlow<Long> = MutableStateFlow(PriceFilterSpec.MAX_PRICE).asStateFlow()

    val stateList: StateFlow<List<FilterButtonState>> = filter.buttonStates

    // 바텀시트 내 매물 수 표시용
    val tempProductSize: StateFlow<Long> = filter.tempProductSize
    val isTempCountLoading: StateFlow<Boolean> = filter.isTempCountLoading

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
            val query = filter.appliedQuery.value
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

    init {
        viewModelScope.launch {
            filter.appliedQuery
                .debounce(250)
                .distinctUntilChanged()
                .collectLatest {
                    _numberOfProduct.emit(0L)
                    paginator.loadInitial()
                    val totalCount = _paginationState.value.totalCount
                    _numberOfProduct.emit(totalCount)
                    filter.onTotalCountLoaded(totalCount)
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

    fun changeFinishedSelected() = filter.changeFinishedSelected()

    fun changeAuctionFilterSelectList(list: List<AuctionStatusFilterType>) =
        filter.changeAuctionFilterSelectList(list)

    fun changeBuildingFilterSelectList(list: List<BuildingFilterType>) =
        filter.changeBuildingFilterSelectList(list)

    fun changeVerifiedSelected() = filter.changeVerifiedSelected()

    fun changePriceRange(price: Price) = filter.changePriceRange(price)

    fun requestChangeSortingType(type: SortingType) = filter.requestChangeSortingType(type)

    //HOME location
    fun requestChangeLocationChanged(
        mainLocation: Location.LocationMain,
        subLocation: Location.LocationSub
    ) {
        _selectedMainLocation.update { mainLocation }
        _selectedSubLocation.update { subLocation }

        //TODO : filter초기화
        filter.refresh()
    }
    //HOME location

    fun updateTempBuildingFilter(tempList: List<BuildingFilterType>) =
        filter.updateTempBuildingFilter(tempList)

    fun updateTempAuctionFilter(tempList: List<AuctionStatusFilterType>) =
        filter.updateTempAuctionFilter(tempList)

    fun updateTempPriceRange(price: Price) = filter.updateTempPriceRange(price)

    fun fetchTempCountFromTotal() = filter.fetchTempCountFromTotal()

    fun clearTempQuery() = filter.clearTempCount()

    private fun <T> filterField(select: (ProductFilterState) -> T): StateFlow<T> =
        filter.filterState
            .map(select)
            .stateIn(viewModelScope, SharingStarted.Eagerly, select(filter.filterState.value))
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
