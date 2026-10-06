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
import com.estateslug.slug.productfilter.ProductFilterState
import com.estateslug.slug.productfilter.applyTo
import com.estateslug.slug.productfilter.toButtonStates
import com.estateslug.slug.productfilter.withTempAuctionStatuses
import com.estateslug.slug.productfilter.withTempBuildingTypes
import com.estateslug.slug.productfilter.withTempPrice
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

    // 정렬
    private val _selectedSortingType = MutableStateFlow(SortingType.NEWEST)
    val selectedSortingType = _selectedSortingType.asStateFlow()

    // 필터 버튼 UI 상태
    private val _stateList: MutableStateFlow<List<FilterButtonState>> =
        MutableStateFlow(FilterButtonState.defaultStateList)
    val stateList get() = _stateList.asStateFlow()

    // 개별 필터 상태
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
        MutableStateFlow(Price.Range(PriceFilterSpec.MIN_PRICE, PriceFilterSpec.MAX_PRICE))
    val priceRange get() = _priceRange.asStateFlow()

    private var isFinishedProductFilterSelected = false


    // 바텀시트 내 매물 수 표시용
    private val _tempProductSize: MutableStateFlow<Long> = MutableStateFlow(0L)
    val tempProductSize get() = _tempProductSize.asStateFlow()

    private val _isTempCountLoading: MutableStateFlow<Boolean> = MutableStateFlow(false)
    val isTempCountLoading: StateFlow<Boolean> = _isTempCountLoading.asStateFlow()

    private var _tempCountJob: Job? = null

    private val _queryState = MutableStateFlow(
        SearchQuery(keyword = _searchKeyword.value.ifBlank { "unknown" })
    )

    private val _paginationState = MutableStateFlow(CursorPaginationState<ProductItemUiModel>())
    val paginationState: StateFlow<CursorPaginationState<ProductItemUiModel>> =
        _paginationState.asStateFlow()

    private val paginator = CursorPaginator(
        state = _paginationState,
        fetchPage = { cursor ->
            val query = _queryState.value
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
            refreshPagingByCurrentFilters()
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
                    refreshPagingByCurrentFilters()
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

    fun changeVerifiedSelected() {
        isVerifiedFilterSelected = !isVerifiedFilterSelected
        updateFilterState()
        refreshPagingByCurrentFilters()
    }

    fun changeBuildingFilterSelectList(list: List<BuildingFilterType>) {
        _buildingFilterSelectedList.update {
            BuildingFilterType.entries.filter { list.contains(it) }
        }
        updateFilterState()
        refreshPagingByCurrentFilters()
    }

    fun changeAuctionFilterSelectList(list: List<AuctionStatusFilterType>) {
        _auctionStateFilterSelectedList.update {
            AuctionStatusFilterType.entries.filter { list.contains(it) }
        }
        updateFilterState()
        refreshPagingByCurrentFilters()
    }

    fun changePriceRange(price: Price) {
        _priceRange.update { price }
        updateFilterState()
        refreshPagingByCurrentFilters()
    }


    fun changeFinishedSelected() {
        isFinishedProductFilterSelected = !isFinishedProductFilterSelected
        updateFilterState()
        refreshPagingByCurrentFilters()
    }

    fun requestChangeSortingType(type: SortingType) {
        _selectedSortingType.value = type
        refreshPagingByCurrentFilters()
    }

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
            SearchQuery(keyword = _searchKeyword.value.trim().ifBlank { "unknown" })
        )

    private suspend fun addToRecentSearches(keyword: String) {
        recentSearchRepository.addRecentSearch(keyword)
    }

    private suspend fun fetchAutoComplete(keyword: String) {
        remoteSearchRepository.searchAutoComplete(keyword)
            .onSuccess { results -> _autoCompleteResults.update { results } }
            .onFailure { _autoCompleteResults.update { emptyList() } }
    }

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
        viewModelScope.launch { _tempProductSize.emit(_numberOfProduct.value) }
    }

    fun clearTempQuery() {
        _tempCountJob?.cancel()
        _isTempCountLoading.value = false
        viewModelScope.launch { _tempProductSize.emit(0L) }
    }
}
