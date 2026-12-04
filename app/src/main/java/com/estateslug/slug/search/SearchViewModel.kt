package com.estateslug.slug.search

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.estateslug.slug.data.local.search.RecentSearchRepository
import com.estateslug.slug.data.network.search.RemoteSearchRepository
import com.estateslug.slug.data.network.search.SearchQuery
import com.estateslug.slug.home.ProductItemUiModel
import com.estateslug.slug.home.ProductItemUiModel.Companion.toUiModel
import com.estateslug.slug.productfilter.FilterButtonState
import com.estateslug.slug.productfilter.ProductFilterActions
import com.estateslug.slug.productfilter.ProductFilterController
import com.estateslug.slug.util.CursorPaginationState
import com.estateslug.slug.util.CursorPaginator
import com.estateslug.slug.util.LoadResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SearchViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val remoteSearchRepository: RemoteSearchRepository,
    private val recentSearchRepository: RecentSearchRepository,
) : ViewModel() {

    // Activity 범위 VM이라 핸들에 내비게이션 인자(RouteSearchResult)가 없다 — 입력값·확정 검색어는 직접 남긴다(F24)
    private val _searchKeyword = MutableStateFlow(savedStateHandle.get<String>(KEY_INPUT_KEYWORD).orEmpty())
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

    private val _hasProducts = MutableStateFlow(true)

    /**
     * '인증매물이란?' 배너 표시 여부(F12) — 목록에 매물이 있을 때만 보인다. 첫 페이지 조회가 성공했을 때만
     * 총계로 갱신하고, 조회 중·실패·취소 때는 직전 값을 둔다(조회마다 깜빡이지 않게).
     * 처음 값은 true — 첫 조회 전에 숨겼다가 띄우면 목록이 아래로 밀린다
     */
    val hasProducts: StateFlow<Boolean> = _hasProducts.asStateFlow()

    /**
     * 필터·정렬·바텀시트 임시 개수. 검색어를 확정하기 전에는 목록을 부르지 않으므로 처음 확정 쿼리는 쓰이지 않는다 —
     * 확정할 때 입력값을 trim한 키워드 위에 현재 필터를 얹어 다시 만든다(필터 변경도 같다).
     * 컨트롤러는 VM 안에만 두고, 화면에는 [filter]와 [filterButtonStates]만 내보낸다
     */
    private val filterController = ProductFilterController(
        scope = viewModelScope,
        initialQuery = SearchQuery(),
        baseQuery = { SearchQuery(keyword = _searchKeyword.value.trim().ifBlank { "unknown" }) },
        fetchCount = { query ->
            remoteSearchRepository.getProductListByCursor("", query).map { it.totalCount }
        },
        currentTotalCount = { _numberOfProduct.value },
    )

    /** 칩·바텀시트가 읽고 부르는 필터 계약 — 컨트롤러 전용 함수(refresh·reloadNow 등)는 화면에서 부를 수 없다 */
    val filter: ProductFilterActions = filterController

    /** 필터 칩 5개 */
    val filterButtonStates: StateFlow<List<FilterButtonState>> = filterController.buttonStates

    private val _paginationState = MutableStateFlow(CursorPaginationState<ProductItemUiModel>())
    val paginationState: StateFlow<CursorPaginationState<ProductItemUiModel>> =
        _paginationState.asStateFlow()

    /**
     * 지금 목록을 불러온 쿼리. 다음 페이지도 이 쿼리로 부른다 — 확정 쿼리는 재조회보다 250ms 먼저 바뀌므로,
     * 그사이 loadMore가 확정 쿼리를 읽으면 새 쿼리에 옛 목록의 커서를 붙여 보낸다
     */
    private var listQuery: SearchQuery = filterController.appliedQuery.value

    private val paginator = CursorPaginator(
        state = _paginationState,
        fetchPage = { cursor ->
            val page = remoteSearchRepository.getProductListByCursorWithFavorites(cursor, listQuery)
            com.estateslug.slug.util.CursorPage(
                items = page.items.map { it.toUiModel() },
                nextCursor = page.nextCursor,
                totalCount = page.totalCount,
            )
        }
    )

    /** 목록 조회 수집기. 검색어를 처음 확정할 때 띄운다 — 그 전(최근 검색어 화면)에는 목록을 부르지 않는다(F19) */
    private var listLoadJob: Job? = null

    init {
        // 프로세스가 죽었다 살아나 결과 화면이 복원되면 확정 검색어로 다시 검색한다 — 안 하면 목록이 영영 비어 있다(F24).
        // 필터·정렬 선택은 남기지 않으므로 기본 필터로 다시 조회한다
        savedStateHandle.get<String>(KEY_CONFIRMED_KEYWORD)?.let { confirmSearch(it) }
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

    /**
     * 검색어 확정 — 목록 조회는 여기서부터 한다. 확정 쿼리(입력값 + 현재 필터)를 다시 만들고 debounce 없이 부른다.
     * 결과 화면이 첫 조회 전에 '결과 없음'을 잠깐 그리지 않게 바로 로딩 상태로 바꾼다 — 같은 검색어를 다시 확정해
     * 확정 쿼리가 그대로여도 reloadNow는 늘 조회하므로 로딩 상태에 머물지 않는다.
     * 확정 검색어는 SavedStateHandle에 남겨 프로세스 복원 때 다시 검색한다
     */
    private fun confirmSearch(keyword: String) {
        setInputKeyword(keyword)
        savedStateHandle[KEY_CONFIRMED_KEYWORD] = keyword
        filterController.refresh()
        paginator.showInitialLoading()
        filterController.reloadNow()
        if (listLoadJob == null) {
            listLoadJob = viewModelScope.launch {
                filterController.listLoadRequests().collectLatest { query -> loadInitialAndPublishCount(query) }
            }
        }
    }

    private fun setInputKeyword(keyword: String) {
        _searchKeyword.value = keyword
        savedStateHandle[KEY_INPUT_KEYWORD] = keyword
    }

    private var autoCompleteJob: Job? = null

    fun updateSearchKeyword(keyword: String) {
        // singleLine TextField도 붙여넣기·IME 경로로 개행이 섞여 들어올 수 있음 — 쿼리에 실리면 서버가 400 반환
        val cleaned = keyword.filterNot { it == '\n' || it == '\r' }
        setInputKeyword(cleaned)
        // 검색어를 고치면 최근 검색어 화면으로 돌아간다 — 그 화면이 복원될 때 지난 결과를 다시 부르지 않게 확정 검색어를 지운다
        savedStateHandle.remove<String>(KEY_CONFIRMED_KEYWORD)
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
            confirmSearch(trimmed)
        }
    }

    private var lastJob: Job? = Job().apply { complete() }

    fun searchWithCheck(keyword: String, onHasResult: () -> Unit) {
        lastJob?.cancel()
        // 취소된 앞 검색은 로딩을 끄지 못하고 끝난다(저장소가 취소를 실패로 바꾸지 않는다).
        // 여기서 끄고, 검색어가 있으면 아래에서 다시 켠다 — 빈 검색어로 다시 검색해도 스피너가 남지 않는다
        _isSearchLoading.value = false
        lastJob = viewModelScope.launch {
            val trimmed = keyword.trim()
            if (trimmed.isBlank()) return@launch
            _isSearchLoading.value = true
            _isSearchResultEmpty.value = false
            addToRecentSearches(trimmed)
            setInputKeyword(trimmed)
            // 사전 확인이 0건·실패면 최근 검색어 화면에 남는다 — 지난 확정 검색어가 남아 있으면 복원 때 입력값을
            // 그 검색어로 되돌리고 목록까지 부른다. 결과가 있으면 confirmSearch가 다시 남긴다
            savedStateHandle.remove<String>(KEY_CONFIRMED_KEYWORD)

            // 검색어를 바꿔도 켜 둔 필터는 유지한다. 사전 확인도 그 필터로 해야 본 조회가 0건인 결과 화면으로
            // 넘어가지 않는다(F09) — 위에서 키워드를 갱신했으므로 currentQuery()는 본 조회 쿼리와 같다
            remoteSearchRepository.getProductListByCursor(
                nextCursor = "",
                query = filterController.currentQuery()
            ).onSuccess { result ->
                if (result.totalCount > 0) {
                    confirmSearch(trimmed)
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

    /**
     * 최근 검색어 화면으로 돌아왔다(시스템 뒤로 포함). 입력값은 두고 확정 검색어만 지운다 — 남겨 두면 이 화면에서
     * 프로세스가 복원될 때 지난 결과를 다시 부르고 입력값을 그 검색어로 덮는다
     */
    fun onReturnedToRecentSearches() {
        savedStateHandle.remove<String>(KEY_CONFIRMED_KEYWORD)
    }

    fun clearSearchKeyword() {
        setInputKeyword("")
        savedStateHandle.remove<String>(KEY_CONFIRMED_KEYWORD)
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

    private suspend fun addToRecentSearches(keyword: String) {
        recentSearchRepository.addRecentSearch(keyword)
    }

    private suspend fun fetchAutoComplete(keyword: String) {
        remoteSearchRepository.searchAutoComplete(keyword)
            .onSuccess { results -> _autoCompleteResults.update { results } }
            .onFailure { _autoCompleteResults.update { emptyList() } }
    }

    private companion object {
        const val KEY_INPUT_KEYWORD = "searchInputKeyword"
        const val KEY_CONFIRMED_KEYWORD = "searchConfirmedKeyword"
    }
}
