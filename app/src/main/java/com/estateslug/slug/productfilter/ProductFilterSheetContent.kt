package com.estateslug.slug.productfilter

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.estateslug.slug.R
import com.estateslug.slug.productfilter.ui.FilterContent
import com.estateslug.slug.productfilter.ui.PriceRangeFilter
import com.estateslug.slug.productfilter.ui.SortingTypeItemList
import com.estateslug.slug.ui.theme.SlugTheme
import com.estateslug.slug.util.formatProductCount
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

// 홈·검색 공통 필터 바텀시트 본문. 그리는 부품(SortingTypeItemList·FilterContent·PriceRangeFilter)에
// ProductFilterActions를 잇는 코드만 둔다.
// 시트 종류(sealed interface)는 ProductFilterSheet.kt의 ProductFilterSheet에 있다.
// - 시트 4개는 [ProductFilterSheetContent]의 when 분기마다 따로 호출한다. 건물·경매는 본문을 OptionListSheet로
//   함께 쓰지만 각자 자기 함수에서 부른다 — FilterContent의 키 없는 remember 초안이 시트 종류 사이에 섞이지 않도록
//   두 시트를 when 밖의 한 호출 위치로 합치지 않는다(F05·F35).
// - ViewModel·hiltViewModel()·LocalContext 캐스트를 쓰지 않는다. actions는 호출하는 쪽이 넘긴다(F31·F39).

/**
 * 시트 종류에 맞는 본문을 그린다 — 홈(HomeBottomSheetContent)·검색(SearchActivity) 공통.
 * 시트를 띄우는 호스트와 actions를 얻는 방법은 화면마다 다르므로 호출하는 쪽이 넘긴다
 */
@Composable
fun ProductFilterSheetContent(
    sheet: ProductFilterSheet,
    actions: ProductFilterActions,
    requestHideBottomSheet: () -> Unit,
) {
    when (sheet) {
        ProductFilterSheet.Sorting -> ProductSortingSheet(actions, requestHideBottomSheet)
        ProductFilterSheet.BuildingType -> ProductBuildingTypeSheet(actions, requestHideBottomSheet)
        ProductFilterSheet.AuctionState -> ProductAuctionStateSheet(actions, requestHideBottomSheet)
        ProductFilterSheet.PriceRange -> ProductPriceRangeSheet(actions, requestHideBottomSheet)
    }
}

/** 정렬 시트 — 고르면 바로 확정하고 닫는다 */
@Composable
private fun ProductSortingSheet(
    actions: ProductFilterActions,
    requestHideBottomSheet: () -> Unit,
) {
    val filterState by actions.filterState.collectAsStateWithLifecycle()
    SortingTypeItemList(
        lastSelected = filterState.sortingType,
        onClick = { type ->
            actions.requestChangeSortingType(type)
            requestHideBottomSheet()
        }
    )
}

/**
 * 시트가 닫히거나 다른 시트로 바뀔 때 진행 중인 임시 개수 조회를 버린다.
 * 남겨 두면 늦게 온 응답이 다음에 연 시트의 개수를 덮어쓰거나 스피너를 끈다.
 */
@Composable
private fun CancelTempCountOnDispose(actions: ProductFilterActions) {
    DisposableEffect(actions) {
        onDispose { actions.cancelTempCount() }
    }
}

/** 건물용도 시트. 동작과 버튼 개수 표기는 [OptionListSheet] */
@Composable
private fun ProductBuildingTypeSheet(
    actions: ProductFilterActions,
    requestHideBottomSheet: () -> Unit,
) {
    val filterState by actions.filterState.collectAsStateWithLifecycle()
    OptionListSheet(
        actions = actions,
        filterName = stringResource(R.string.filter_header_building),
        selectedOptions = filterState.buildingTypes,
        options = BuildingFilterType.entries,
        onConfirm = { actions.changeBuildingFilterSelectList(it) },
        onDraftChanged = { actions.updateTempBuildingFilter(it) },
        requestHideBottomSheet = requestHideBottomSheet,
    )
}

/** 경매상태 시트. 동작과 버튼 개수 표기는 [OptionListSheet] */
@Composable
private fun ProductAuctionStateSheet(
    actions: ProductFilterActions,
    requestHideBottomSheet: () -> Unit,
) {
    val filterState by actions.filterState.collectAsStateWithLifecycle()
    OptionListSheet(
        actions = actions,
        filterName = stringResource(R.string.filter_header_auction_status),
        selectedOptions = filterState.auctionStatuses,
        options = AuctionStatusFilterType.entries,
        onConfirm = { actions.changeAuctionFilterSelectList(it) },
        onDraftChanged = { actions.updateTempAuctionFilter(it) },
        requestHideBottomSheet = requestHideBottomSheet,
    )
}

/**
 * 건물·경매처럼 선택지를 여럿 고르는 시트의 공통 본문. 열 때 임시 개수를 목록 총계로 맞추고,
 * 칩을 바꿀 때마다 임시 개수를 다시 조회한다([onDraftChanged]). 확정하면 [onConfirm] 뒤 닫는다.
 * 버튼 개수는 홈·검색 모두 formatProductCount로 표기한다('1,234개', 상한 '9,999+개').
 * 시트마다 위 함수가 따로 부르므로 FilterContent의 remember 초안은 시트 종류 사이에 섞이지 않는다(F05·F35)
 */
@Composable
private fun <T : FilterOption> OptionListSheet(
    actions: ProductFilterActions,
    filterName: String,
    selectedOptions: List<T>,
    options: List<T>,
    onConfirm: (List<T>) -> Unit,
    onDraftChanged: (List<T>) -> Unit,
    requestHideBottomSheet: () -> Unit,
) {
    val valueOfItem by actions.tempProductSize.collectAsStateWithLifecycle()
    val isLoading by actions.isTempCountLoading.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { actions.fetchTempCountFromTotal() }
    CancelTempCountOnDispose(actions)

    FilterContent(
        filterName = filterName,
        selectedOptions = selectedOptions,
        options = options,
        buttonText = stringResource(R.string.product_filter_show_count, formatProductCount(valueOfItem)),
        onConfirmClicked = { list ->
            onConfirm(list)
            requestHideBottomSheet()
        },
        onSelectionChanged = onDraftChanged,
        isLoading = isLoading,
    )
}

/**
 * 가격 시트. 초안 초기값은 확정 가격이고, 확정 버튼을 누를 때 초안을 반영한다.
 * 임시 개수는 초안이 실제로 바뀔 때만 다시 조회한다.
 * 버튼 개수는 PriceRangeFilter 안에서 formatProductCount로 표기한다(홈·검색 같음).
 */
@Composable
private fun ProductPriceRangeSheet(
    actions: ProductFilterActions,
    requestHideBottomSheet: () -> Unit,
) {
    val valueOfItem by actions.tempProductSize.collectAsStateWithLifecycle()
    val filterState by actions.filterState.collectAsStateWithLifecycle()
    var price: Price by remember { mutableStateOf(filterState.price) }
    val isLoading by actions.isTempCountLoading.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { actions.fetchTempCountFromTotal() }
    CancelTempCountOnDispose(actions)

    fun onRangeChanged(value: Pair<Long, Long>) {
        val result = priceFromSliderValues(value, PriceFilterSpec.MIN_PRICE, PriceFilterSpec.MAX_PRICE)
        // 슬라이더는 크기가 정해질 때도 현재 값을 한 번 알려 준다. 초안과 같으면 조회하지 않는다 —
        // 그러지 않으면 시트를 열기만 해도 개수 요청과 스피너가 생긴다
        if (result == price) return
        price = result
        actions.updateTempPriceRange(result)
    }

    PriceRangeFilter(
        valueOfItem = valueOfItem,
        minValue = PriceFilterSpec.MIN_PRICE,
        maxValue = PriceFilterSpec.MAX_PRICE,
        price = price,
        onRangeChanged = ::onRangeChanged,
        onConfirmClicked = {
            actions.changePriceRange(price)
            requestHideBottomSheet()
        },
        isLoading = isLoading,
    )
}

/** Preview용 가짜 — 확정은 상태에 반영하고, 임시 개수 조회는 하지 않는다 */
private class PreviewProductFilterActions(
    initialState: ProductFilterState = ProductFilterState(),
    tempCount: Long = 1_234L,
    isLoading: Boolean = false,
) : ProductFilterActions {
    private val _filterState = MutableStateFlow(initialState)
    override val filterState: StateFlow<ProductFilterState> = _filterState.asStateFlow()
    override val tempProductSize: StateFlow<Long> = MutableStateFlow(tempCount).asStateFlow()
    override val isTempCountLoading: StateFlow<Boolean> = MutableStateFlow(isLoading).asStateFlow()

    override fun changeVerifiedSelected() = _filterState.update { it.toggleVerified() }
    override fun changeFinishedSelected() = _filterState.update { it.toggleFinished() }
    override fun changeBuildingFilterSelectList(list: List<BuildingFilterType>) =
        _filterState.update { it.withBuildingTypes(list) }

    override fun changeAuctionFilterSelectList(list: List<AuctionStatusFilterType>) =
        _filterState.update { it.withAuctionStatuses(list) }

    override fun changePriceRange(price: Price) = _filterState.update { it.withPrice(price) }
    override fun requestChangeSortingType(type: SortingType) = _filterState.update { it.withSortingType(type) }

    override fun updateTempBuildingFilter(tempList: List<BuildingFilterType>) = Unit
    override fun updateTempAuctionFilter(tempList: List<AuctionStatusFilterType>) = Unit
    override fun updateTempPriceRange(price: Price) = Unit
    override fun fetchTempCountFromTotal() = Unit
    override fun cancelTempCount() = Unit
}

@Preview
@Composable
private fun PreviewProductSortingSheet() {
    val actions = remember {
        PreviewProductFilterActions(ProductFilterState(sortingType = SortingType.PRICE_ASCENDING))
    }
    SlugTheme {
        Surface {
            ProductSortingSheet(actions = actions, requestHideBottomSheet = {})
        }
    }
}

@Preview
@Composable
private fun PreviewProductBuildingTypeSheet() {
    val actions = remember {
        PreviewProductFilterActions(
            ProductFilterState(buildingTypes = listOf(BuildingFilterType.APARTMENT, BuildingFilterType.VILLA))
        )
    }
    SlugTheme {
        Surface {
            ProductBuildingTypeSheet(actions = actions, requestHideBottomSheet = {})
        }
    }
}

@Preview
@Composable
private fun PreviewProductAuctionStateSheet() {
    val actions = remember {
        PreviewProductFilterActions(
            initialState = ProductFilterState(auctionStatuses = listOf(AuctionStatusFilterType.NEW)),
            isLoading = true,
        )
    }
    SlugTheme {
        Surface {
            ProductAuctionStateSheet(actions = actions, requestHideBottomSheet = {})
        }
    }
}

@Preview
@Composable
private fun PreviewProductPriceRangeSheet() {
    val actions = remember {
        PreviewProductFilterActions(ProductFilterState(price = Price.Above(50_000_000L)))
    }
    SlugTheme {
        Surface {
            ProductPriceRangeSheet(actions = actions, requestHideBottomSheet = {})
        }
    }
}
