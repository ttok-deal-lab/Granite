package com.estateslug.slug.search.bottomsheet

import androidx.compose.runtime.Composable
import com.estateslug.slug.productfilter.ProductAuctionStateSheet
import com.estateslug.slug.productfilter.ProductBuildingTypeSheet
import com.estateslug.slug.productfilter.ProductPriceRangeSheet
import com.estateslug.slug.productfilter.ProductSortingSheet
import com.estateslug.slug.search.SearchViewModel

sealed interface SearchBottomSheetType {
    object ListSorting : SearchBottomSheetType
    object BuildingType : SearchBottomSheetType
    object AuctionState : SearchBottomSheetType
    object PriceRange : SearchBottomSheetType
}

@Composable
fun SearchBottomSheetContent(
    searchViewModel: SearchViewModel,
    bottomSheetType: SearchBottomSheetType,
    requestHideBottomSheet: () -> Unit,
) {

    when (bottomSheetType) {
        SearchBottomSheetType.ListSorting -> {
            ProductSortingSheet(
                actions = searchViewModel.filter,
                requestHideBottomSheet = requestHideBottomSheet,
            )
        }

        // 건물·경매 버튼은 지금처럼 원시 숫자로 표기한다(F18 fix에서 formatProductCount로 통일)
        SearchBottomSheetType.BuildingType -> {
            ProductBuildingTypeSheet(
                actions = searchViewModel.filter,
                requestHideBottomSheet = requestHideBottomSheet,
                buttonCountText = { it.toString() },
            )
        }

        SearchBottomSheetType.AuctionState -> {
            ProductAuctionStateSheet(
                actions = searchViewModel.filter,
                requestHideBottomSheet = requestHideBottomSheet,
                buttonCountText = { it.toString() },
            )
        }

        SearchBottomSheetType.PriceRange -> {
            ProductPriceRangeSheet(
                actions = searchViewModel.filter,
                requestHideBottomSheet = requestHideBottomSheet,
            )
        }
    }
}
