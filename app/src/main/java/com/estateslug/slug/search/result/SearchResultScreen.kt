package com.estateslug.slug.search.result

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.estateslug.slug.R
import com.estateslug.slug.home.ProductItemUiModel
import com.estateslug.slug.home.ProductList
import com.estateslug.slug.home.ProductListSkeleton
import com.estateslug.slug.productfilter.FilterButtonState
import com.estateslug.slug.productfilter.FilterOption
import com.estateslug.slug.productfilter.ProductFilterSheet
import com.estateslug.slug.productfilter.onFilterOptionClick
import com.estateslug.slug.productfilter.ui.ProductFilterBar
import com.estateslug.slug.search.SearchViewModel
import com.estateslug.slug.ui.component.ProductListEmpty
import com.estateslug.slug.ui.component.ProductListError
import com.estateslug.slug.ui.theme.SlugTheme
import com.estateslug.slug.util.CursorPaginationState

@Composable
fun SearchResultRoute(
    viewModel: SearchViewModel = hiltViewModel(),
    onItemClick: (String) -> Unit,
    onShowBottomSheet: (ProductFilterSheet) -> Unit,
) {
    val numberOfProduct by viewModel.numberOfProduct.collectAsStateWithLifecycle()
    val hasProducts by viewModel.hasProducts.collectAsStateWithLifecycle()
    val stateList by viewModel.filter.buttonStates.collectAsStateWithLifecycle()
    val filterState by viewModel.filter.filterState.collectAsStateWithLifecycle()
    val paginationState by viewModel.paginationState.collectAsStateWithLifecycle()

    SearchResultScreen(
        numberOfProduct = numberOfProduct,
        hasProducts = hasProducts,
        stateList = stateList,
        sortTypeName = stringResource(filterState.sortingType.localizedText),
        paginationState = paginationState,
        onItemClick = { item ->
            onItemClick(item.id)
        },
        onLoadMore = { viewModel.loadMore() },
        onRetryInitialLoad = { viewModel.retryInitialLoad() },
        onFilterClick = { filterOption ->
            viewModel.filter.onFilterOptionClick(
                option = filterOption,
                openBuildingTypeSheet = { onShowBottomSheet(ProductFilterSheet.BuildingType) },
                openAuctionStateSheet = { onShowBottomSheet(ProductFilterSheet.AuctionState) },
                openPriceRangeSheet = { onShowBottomSheet(ProductFilterSheet.PriceRange) },
            )
        },
        onSortingClick = { onShowBottomSheet(ProductFilterSheet.Sorting) }
    )
}

@Composable
fun SearchResultScreen(
    numberOfProduct: Long,
    hasProducts: Boolean,
    stateList: List<FilterButtonState>,
    sortTypeName: String,
    paginationState: CursorPaginationState<ProductItemUiModel>,
    onItemClick: (ProductItemUiModel) -> Unit,
    onLoadMore: () -> Unit,
    onRetryInitialLoad: () -> Unit,
    onFilterClick: (FilterOption) -> Unit,
    onSortingClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SlugTheme.colors.neutralInverted)
    ) {
        ProductFilterBar(
            verifiedProductExist = hasProducts,
            numberOfProduct = numberOfProduct,
            sortTypeName = sortTypeName,
            stateList = stateList,
            onSortingClick = onSortingClick,
            onFilterClick = onFilterClick,
            isLoading = paginationState.isInitialLoading,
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
                    onItemClicked = onItemClick,
                    onLoadMore = onLoadMore,
                    isLoadingMore = paginationState.isLoadingMore,
                )
            }
        }
    }
}

@Preview
@Composable
fun PreviewSearchResultScreen() {
    Surface {
        SearchResultScreen(
            numberOfProduct = 13894,
            hasProducts = true,
            stateList = FilterButtonState.defaultStateList,
            sortTypeName = "최신 등록순",
            paginationState = CursorPaginationState(items = ProductItemUiModel.testList),
            onItemClick = {},
            onLoadMore = {},
            onRetryInitialLoad = {},
            onFilterClick = {},
            onSortingClick = {},
        )
    }
}
