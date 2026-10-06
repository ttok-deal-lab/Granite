package com.estateslug.slug.search

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.estateslug.slug.data.local.search.RecentSearchRepository
import com.estateslug.slug.data.network.search.RemoteSearchRepository
import com.estateslug.slug.home.AuctionStatusFilterType
import com.estateslug.slug.home.BuildingFilterType
import com.estateslug.slug.home.Price
import com.estateslug.slug.home.ProductItemUiModel
import com.estateslug.slug.home.ProductItemUiModel.Companion.toUiModel
import com.estateslug.slug.home.SearchQuery
import com.estateslug.slug.home.bottomsheet.sorting.SortingType
import com.estateslug.slug.home.component.FilterButtonState
import com.estateslug.slug.productfilter.PriceFilterSpec
import com.estateslug.slug.productfilter.ProductFilterController
import com.estateslug.slug.productfilter.ProductFilterState
import com.estateslug.slug.search.navigation.RouteSearchResult
import com.estateslug.slug.util.CursorPaginationState
import com.estateslug.slug.util.CursorPaginator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SearchViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val remoteSearchRepository: RemoteSearchRepository,
    private val recentSearchRepository: RecentSearchRepository,
) : ViewModel() {

    private val route: RouteSearchResult? = runCatching {
        savedStateHandle.toRoute<RouteSearchResult>()
    }.getOrNull()

    private val _searchKeyword = MutableStateFlow(route?.keyword?.trim() ?: "")
    val searchKeyword = _searchKeyword.asStateFlow()

    val recentSearches: StateFlow<List<String>> =
        recentSearchRepository.getRecentSearchKeywords()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), emptyList())

    private val _autoCompleteResults = MutableStateFlow<List<String>>(emptyList())
    val autoCompleteResults = _autoCompleteResults.asStateFlow()

    private val _isSearchResultEmpty = MutableStateFlow(false)
    val isSearchResultEmpty = _isSearchResultEmpty.asStateFlow()

    private val _isSearchLoading = MutableStateFlow(false)
    val isSearchLoading = _isSearchLoading.asStateFlow()

    private val _numberOfProduct = MutableStateFlow(0L)
    val numberOfProduct = _numberOfProduct.asStateFlow()

    /**
     * 필터·정렬·바텀시트 임시 개수. 첫 조회 키워드는 trim 없이 ifBlank,
     * 검색어 확정·필터 변경 뒤에는 입력값을 trim한 키워드 위에 현재 필터를 얹는다
     */
    val filter = ProductFilterController(
        scope = viewModelScope,
        initialQuery = SearchQuery(keyword = _searchKeyword.value.ifBlank { "unknown" }),
        baseQuery = { SearchQuery(keyword = _searchKeyword.value.trim().ifBlank { "unknown" }) },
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

    // 필터 버튼 UI 상태
    val stateList: StateFlow<List<FilterButtonState>> = filter.buttonStates

    // 바텀시트 내 매물 수 표시용
    val tempProductSize: StateFlow<Long> = filter.tempProductSize
    val isTempCountLoading: StateFlow<Boolean> = filter.isTempCountLoading

    private val _paginationState = MutableStateFlow(CursorPaginationState<ProductItemUiModel>())
    val paginationState: StateFlow<CursorPaginationState<ProductItemUiModel>> =
        _paginationState.asStateFlow()

    private val paginator = CursorPaginator(
        state = _paginationState,
        fetchPage = { cursor ->
            val query = filter.appliedQuery.value
            val page = remoteSearchRepository.getProductListByCursorWithFavorites(cursor, query)
            com.estateslug.slug.util.CursorPage(
                items = page.items.map { it.toUiModel() },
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
    }

    fun loadMore() {
        viewModelScope.launch { paginator.loadMore() }
    }

    fun retryInitialLoad() {
        viewModelScope.launch { paginator.loadInitial() }
    }

    private var autoCompleteJob: Job? = null

    fun updateSearchKeyword(keyword: String) {
        // singleLine TextField도 붙여넣기·IME 경로로 개행이 섞여 들어올 수 있음 — 쿼리에 실리면 서버가 400 반환
        val cleaned = keyword.filterNot { it == '\n' || it == '\r' }
        _searchKeyword.update { cleaned }
        _isSearchResultEmpty.value = false
        autoCompleteJob?.cancel()
        if (cleaned.isNotEmpty()) {
            autoCompleteJob = viewModelScope.launch {
                delay(300L)
                fetchAutoComplete(cleaned.trim())
            }
        } else {
            _autoCompleteResults.update { emptyList() }
        }
    }

    fun search(keyword: String) {
        viewModelScope.launch {
            val trimmed = keyword.trim()
            if (trimmed.isBlank()) return@launch
            addToRecentSearches(trimmed)
            _searchKeyword.update { trimmed }
            filter.refresh()
        }
    }

    private var lastJob: Job? = Job().apply { complete() }

    fun searchWithCheck(keyword: String, onHasResult: () -> Unit) {
        lastJob?.cancel()
        lastJob = viewModelScope.launch {
            val trimmed = keyword.trim()
            if (trimmed.isBlank()) return@launch
            _isSearchLoading.value = true
            _isSearchResultEmpty.value = false
            addToRecentSearches(trimmed)
            _searchKeyword.update { trimmed }

            remoteSearchRepository.getProductListByCursor(
                nextCursor = "",
                query = SearchQuery(keyword = trimmed)
            ).onSuccess { result ->
                if (result.totalCount > 0) {
                    filter.refresh()
                    onHasResult()
                } else {
                    _isSearchResultEmpty.value = true
                }
            }.onFailure {
                _isSearchResultEmpty.value = true
            }

            _isSearchLoading.value = false
        }
    }

    fun clearSearchKeyword() {
        _searchKeyword.update { "" }
        _autoCompleteResults.update { emptyList() }
    }

    fun removeRecentSearch(keyword: String) {
        viewModelScope.launch {
            recentSearchRepository.removeRecentSearch(keyword)
        }
    }

    fun clearAllRecentSearches() {
        viewModelScope.launch {
            recentSearchRepository.clearRecentSearches()
        }
    }

    // --- 필터/정렬 ---

    fun changeVerifiedSelected() = filter.changeVerifiedSelected()

    fun changeBuildingFilterSelectList(list: List<BuildingFilterType>) =
        filter.changeBuildingFilterSelectList(list)

    fun changeAuctionFilterSelectList(list: List<AuctionStatusFilterType>) =
        filter.changeAuctionFilterSelectList(list)

    fun changePriceRange(price: Price) = filter.changePriceRange(price)

    fun changeFinishedSelected() = filter.changeFinishedSelected()

    fun requestChangeSortingType(type: SortingType) = filter.requestChangeSortingType(type)

    private suspend fun addToRecentSearches(keyword: String) {
        recentSearchRepository.addRecentSearch(keyword)
    }

    private suspend fun fetchAutoComplete(keyword: String) {
        remoteSearchRepository.searchAutoComplete(keyword)
            .onSuccess { results -> _autoCompleteResults.update { results } }
            .onFailure { _autoCompleteResults.update { emptyList() } }
    }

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
