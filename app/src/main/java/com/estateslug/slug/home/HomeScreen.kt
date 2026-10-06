package com.estateslug.slug.home

import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Devices.PIXEL_7_PRO
import androidx.compose.ui.tooling.preview.Preview
import com.estateslug.slug.R
import com.estateslug.slug.productfilter.AuctionStatusFilterType
import com.estateslug.slug.productfilter.BuildingFilterType
import com.estateslug.slug.productfilter.FilterButtonState
import com.estateslug.slug.productfilter.FilterOption
import com.estateslug.slug.productfilter.Price
import com.estateslug.slug.productfilter.SortingType
import com.estateslug.slug.productfilter.ToggleFilterType
import com.estateslug.slug.productfilter.ui.ProductFilterBar
import com.estateslug.slug.ui.component.ProductListEmpty
import com.estateslug.slug.ui.component.ProductListError
import com.estateslug.slug.util.CursorPaginationState


@Composable
fun HomeScreen(
    padding: PaddingValues, //TODO : 더 상위에서 처리할것
    lastSelectedSortType: SortingType,
    sectionName: String,
    paginationState: CursorPaginationState<ProductItemUiModel>,
    stateList: List<FilterButtonState>,
    numberOfProduct: Long,
    verifiedProductExist: Boolean,
    onItemClicked: (ProductItemUiModel) -> Unit,
    onLoadMore: () -> Unit,
    onSortingClick: () -> Unit,
    onFilterClick: (FilterOption) -> Unit,
    onNotificationClick: () -> Unit,
    onSearchClick: () -> Unit,
    onLocationSelectClick: () -> Unit,
    onRetryInitialLoad: () -> Unit
) {

    Column(modifier = Modifier.padding(padding)) {
        HomeTopBar(
            sectionName = sectionName,
            onLocationSelectClick = onLocationSelectClick,
            onSearchClick = onSearchClick,
            onNotificationClick = onNotificationClick,
        )
        ProductFilterBar(
            isLoading = paginationState.isInitialLoading,
            verifiedProductExist = verifiedProductExist,
            numberOfProduct = numberOfProduct,
            sortTypeName = stringResource(lastSelectedSortType.localizedText),
            stateList = stateList,
            onSortingClick = onSortingClick,
            onFilterClick = onFilterClick,
        )
        when {
            paginationState.isInitialLoading -> {
                ProductListSkeleton()
            }
            paginationState.isInitialError -> {
                ProductListError(
                    title = stringResource(R.string.product_list_error_title),
                    onRetry = onRetryInitialLoad,
                )
            }
            paginationState.isEmpty -> {
                ProductListEmpty(stringResource(R.string.home_product_list_empty_title))
            }
            else -> {
                ProductList(
                    uiModelList = paginationState.items,
                    onItemClicked = onItemClicked,
                    onLoadMore = onLoadMore,
                    isLoadingMore = paginationState.isLoadingMore,
                )
            }
        }
    }
}

@Preview(device = PIXEL_7_PRO)
@Composable
fun PreviewHomeScreen() {
    val sectionName = "서울 관악구"
    val onSectionSelectClick: () -> Unit = {}
    val onSearchClick: () -> Unit = {}
    val onNotificationClick: () -> Unit = {}
    val onFilterClick: (FilterOption) -> Unit = {}
    val verifiedProductExist: Boolean = true
    val numberOfProduct: Long = 123123

    val currentContext = LocalContext.current
    val onItemClicked: (ProductItemUiModel) -> Unit = { model ->
        Toast.makeText(currentContext, model.nameOfProduct, Toast.LENGTH_SHORT).show()
    }
    val stateList: List<FilterButtonState> = listOf(
        FilterButtonState(
            isFilterSelected = true,
            filterOption = ToggleFilterType.VERIFIED,
        ),
        FilterButtonState(
            isFilterSelected = true,
            filterOption = BuildingFilterType.APARTMENT,
        ),
        FilterButtonState(
            isFilterSelected = true,
            filterOption = AuctionStatusFilterType.NEW,
        ),
        FilterButtonState(
            isFilterSelected = true,
            filterOption = Price.Range(820_000_000, 820_000_000),
        ),
        FilterButtonState(
            isFilterSelected = true,
            filterOption = ToggleFilterType.FINISHED_PRODUCT,
        ),
    )

    HomeScreen(
        padding = PaddingValues(),
        onSortingClick = {},
        lastSelectedSortType = SortingType.NEWEST,
        sectionName = sectionName,
        onLocationSelectClick = onSectionSelectClick,
        onSearchClick = onSearchClick,
        onNotificationClick = onNotificationClick,
        verifiedProductExist = verifiedProductExist,
        numberOfProduct = numberOfProduct,
        onItemClicked = onItemClicked,
        stateList = stateList,
        paginationState = CursorPaginationState(items = ProductItemUiModel.testList),
        onFilterClick = onFilterClick,
        onLoadMore = {},
        onRetryInitialLoad = {},
    )
}
