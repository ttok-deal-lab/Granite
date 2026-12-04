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
import com.estateslug.slug.productfilter.FilteredListLoader
import com.estateslug.slug.productfilter.ProductFilterActions
import com.estateslug.slug.productfilter.ProductFilterController
import com.estateslug.slug.util.CursorPage
import com.estateslug.slug.util.CursorPaginationState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.SharingStarted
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

    // 선언 순서: 목록 상태 → 필터 컨트롤러 → 목록 조회 → init(F04)
    // raw 상태는 서버 진실 그대로 두고(스마트 리프레시 hasSameData 비오염),
    // 관심 오버레이는 방출 시점에 병합한다
    private val _paginationState = MutableStateFlow(CursorPaginationState<ProductItemUiModel>())
    val paginationState: StateFlow<CursorPaginationState<ProductItemUiModel>> =
        combine(_paginationState, favoriteStateStore.overrides) { state, overrides ->
            state.withFavoriteOverrides(overrides)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), _paginationState.value)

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
        currentTotalCount = { listLoader.numberOfProduct.value },
    )

    /** 칩·바텀시트가 읽고 부르는 필터 계약 — 컨트롤러 전용 함수(refresh·reloadNow 등)는 화면에서 부를 수 없다 */
    val filter: ProductFilterActions = filterController

    /** 필터 칩 5개 */
    val filterButtonStates: StateFlow<List<FilterButtonState>> = filterController.buttonStates

    /** 목록 조회·개수 반영(검색과 공통). 페이지마다 관심 상태를 저장소에 알린다 */
    private val listLoader: FilteredListLoader<ProductItemUiModel> = FilteredListLoader(
        scope = viewModelScope,
        filter = filterController,
        state = _paginationState,
        fetchPage = { cursor, query ->
            val page = remoteSearchRepository.getProductListByCursorWithFavorites(cursor, query)
            val items = page.items.map { it.toUiModel() }
            favoriteStateStore.onServerStateObserved(items.associate { it.id to it.isFavorite })
            CursorPage(
                items = items,
                nextCursor = page.nextCursor,
                totalCount = page.totalCount,
            )
        },
    )

    val numberOfProduct: StateFlow<Long> = listLoader.numberOfProduct

    /** '인증매물이란?' 배너 표시 여부(F12) — [FilteredListLoader.hasProducts] */
    val hasProducts: StateFlow<Boolean> = listLoader.hasProducts

    init {
        listLoader.start()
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
        listLoader.loadMore()
    }

    fun retryInitialLoad() {
        listLoader.retry()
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
