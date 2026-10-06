package com.estateslug.slug.search.bottomsheet

import androidx.compose.runtime.Composable
import com.estateslug.slug.productfilter.ProductAuctionStateSheet
import com.estateslug.slug.productfilter.ProductBuildingTypeSheet
import com.estateslug.slug.productfilter.ProductFilterSheet
import com.estateslug.slug.productfilter.ProductPriceRangeSheet
import com.estateslug.slug.productfilter.ProductSortingSheet
import com.estateslug.slug.search.SearchViewModel

@Composable
fun SearchBottomSheetContent(
    searchViewModel: SearchViewModel,
    bottomSheetType: ProductFilterSheet,
    requestHideBottomSheet: () -> Unit,
) {

    when (bottomSheetType) {
        ProductFilterSheet.Sorting -> {
            ProductSortingSheet(
                actions = searchViewModel.filter,
                requestHideBottomSheet = requestHideBottomSheet,
            )
        }

        // 건물·경매 버튼은 지금처럼 원시 숫자로 표기한다(F18 fix에서 formatProductCount로 통일)
        ProductFilterSheet.BuildingType -> {
            ProductBuildingTypeSheet(
                actions = searchViewModel.filter,
                requestHideBottomSheet = requestHideBottomSheet,
                buttonCountText = { it.toString() },
            )
        }

        ProductFilterSheet.AuctionState -> {
            ProductAuctionStateSheet(
                actions = searchViewModel.filter,
                requestHideBottomSheet = requestHideBottomSheet,
                buttonCountText = { it.toString() },
            )
        }

        ProductFilterSheet.PriceRange -> {
            ProductPriceRangeSheet(
                actions = searchViewModel.filter,
                requestHideBottomSheet = requestHideBottomSheet,
            )
        }
    }
}
