package com.estateslug.slug.productfilter

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.estateslug.slug.R
import com.estateslug.slug.home.AuctionStatusFilterType
import com.estateslug.slug.home.BuildingFilterType
import com.estateslug.slug.home.Price
import com.estateslug.slug.home.bottomsheet.filter.FilterContent
import com.estateslug.slug.home.bottomsheet.filter.PriceRangeFilter
import com.estateslug.slug.home.bottomsheet.sorting.SortingType
import com.estateslug.slug.home.bottomsheet.sorting.SortingTypeItemList
import com.estateslug.slug.ui.theme.SlugTheme
import com.estateslug.slug.util.formatProductCount
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

// 홈·검색 공통 필터 바텀시트 본문. 그리는 부품(SortingTypeItemList·FilterContent·PriceRangeFilter)에
// ProductFilterActions를 잇는 코드만 둔다.
// - 호스트의 when 분기마다 따로 호출한다. FilterContent의 키 없는 remember 초안이 시트 종류 사이에
//   섞이지 않도록 건물·경매를 한 호출 위치로 합치지 않는다(F05·F35).
// - ViewModel·hiltViewModel()·LocalContext 캐스트를 쓰지 않는다. actions는 호출하는 쪽이 넘긴다(F31·F39).

/** 정렬 시트 — 고르면 바로 확정하고 닫는다 */
@Composable
fun ProductSortingSheet(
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
 * 건물용도 시트. 열 때 임시 개수를 목록 총계로 맞추고, 칩을 바꿀 때마다 임시 개수를 다시 조회한다.
 * @param buttonCountText 'N개 매물보기'의 N 표기. 리팩터 동안만 존재(홈 ::formatProductCount, 검색 { it.toString() }) — F18 fix에서 삭제
 */
@Composable
fun ProductBuildingTypeSheet(
    actions: ProductFilterActions,
    requestHideBottomSheet: () -> Unit,
    buttonCountText: (Long) -> String,
) {
    val filterState by actions.filterState.collectAsStateWithLifecycle()
    val valueOfItem by actions.tempProductSize.collectAsStateWithLifecycle()
    val isLoading by actions.isTempCountLoading.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { actions.fetchTempCountFromTotal() }

    FilterContent(
        filterName = stringResource(R.string.filter_header_building),
        selectedOptions = filterState.buildingTypes,
        options = BuildingFilterType.entries,
        buttonText = stringResource(R.string.product_filter_show_count, buttonCountText(valueOfItem)),
        onConfirmClicked = { list ->
            actions.changeBuildingFilterSelectList(list)
            requestHideBottomSheet()
        },
        onSelectionChanged = { actions.updateTempBuildingFilter(it) },
        isLoading = isLoading,
    )
}

/**
 * 경매상태 시트. 동작은 [ProductBuildingTypeSheet]와 같다.
 * @param buttonCountText 'N개 매물보기'의 N 표기. 리팩터 동안만 존재(홈 ::formatProductCount, 검색 { it.toString() }) — F18 fix에서 삭제
 */
@Composable
fun ProductAuctionStateSheet(
    actions: ProductFilterActions,
    requestHideBottomSheet: () -> Unit,
    buttonCountText: (Long) -> String,
) {
    val filterState by actions.filterState.collectAsStateWithLifecycle()
    val valueOfItem by actions.tempProductSize.collectAsStateWithLifecycle()
    val isLoading by actions.isTempCountLoading.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { actions.fetchTempCountFromTotal() }

    FilterContent(
        filterName = stringResource(R.string.filter_header_auction_status),
        selectedOptions = filterState.auctionStatuses,
        options = AuctionStatusFilterType.entries,
        buttonText = stringResource(R.string.product_filter_show_count, buttonCountText(valueOfItem)),
        onConfirmClicked = { list ->
            actions.changeAuctionFilterSelectList(list)
            requestHideBottomSheet()
        },
        onSelectionChanged = { actions.updateTempAuctionFilter(it) },
        isLoading = isLoading,
    )
}

/**
 * 가격 시트. 초안 초기값은 확정 가격이고, 확정 버튼을 누를 때 초안을 반영한다.
 * 버튼 개수는 PriceRangeFilter 안에서 formatProductCount로 표기한다(홈·검색 같음).
 */
@Composable
fun ProductPriceRangeSheet(
    actions: ProductFilterActions,
    requestHideBottomSheet: () -> Unit,
) {
    val valueOfItem by actions.tempProductSize.collectAsStateWithLifecycle()
    val filterState by actions.filterState.collectAsStateWithLifecycle()
    var price: Price by remember { mutableStateOf(filterState.price) }
    val isLoading by actions.isTempCountLoading.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { actions.fetchTempCountFromTotal() }

    fun onRangeChanged(value: Pair<Long, Long>) {
        val result = priceFromSliderValues(value, PriceFilterSpec.MIN_PRICE, PriceFilterSpec.MAX_PRICE)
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
            ProductBuildingTypeSheet(
                actions = actions,
                requestHideBottomSheet = {},
                buttonCountText = ::formatProductCount,
            )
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
            ProductAuctionStateSheet(
                actions = actions,
                requestHideBottomSheet = {},
                buttonCountText = ::formatProductCount,
            )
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
