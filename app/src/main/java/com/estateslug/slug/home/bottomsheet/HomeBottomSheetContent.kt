package com.estateslug.slug.home.bottomsheet

import androidx.compose.runtime.Composable
import androidx.hilt.navigation.compose.hiltViewModel
import com.estateslug.slug.home.HomeViewModel
import com.estateslug.slug.home.bottomsheet.location.LocationSelectorContent
import com.estateslug.slug.main.MainBottomSheetType.HomeBottomSheetType
import com.estateslug.slug.productfilter.ProductAuctionStateSheet
import com.estateslug.slug.productfilter.ProductBuildingTypeSheet
import com.estateslug.slug.productfilter.ProductFilterSheet
import com.estateslug.slug.productfilter.ProductPriceRangeSheet
import com.estateslug.slug.productfilter.ProductSortingSheet
import com.estateslug.slug.util.formatProductCount

/**
 * 홈 바텀시트 본문. 필터 시트 4종이 Activity 범위 HomeViewModel을 얻는 유일한 곳이고, 시트에는 [HomeViewModel.filter]만 넘긴다.
 *
 * MainBottomSheetHost가 NavHost 밖에 있어 ModalBottomSheet 컴포지션이 MainActivity의 LocalViewModelStoreOwner를 이어받기 때문에
 * [homeViewModel] 기본값이 HomeRoute와 같은 인스턴스가 된다(F31). 시트 호스트를 NavHost 안으로 옮기면
 * 두 번째 HomeViewModel이 조용히 생기니, 그때는 호출부에서 인스턴스를 명시적으로 넘길 것.
 * 다이얼로그 컴포지션의 LocalContext는 Activity가 아니므로 `LocalContext.current as ViewModelStoreOwner` 캐스트 금지(F39).
 * 지역 선택 시트(LocationSelectorContent)는 지금처럼 자체 hiltViewModel()로 같은 인스턴스를 얻는다.
 */
@Composable
fun HomeBottomSheetContent(
    bottomSheetType: HomeBottomSheetType,
    requestHideBottomSheet: () -> Unit,
    // LocationSelect 분기에서도 평가되지만 LocationSelectorContent가 같은 owner에서 같은 인스턴스를 얻으므로 동작은 같다
    homeViewModel: HomeViewModel = hiltViewModel(),
) {
    when (bottomSheetType) {
        HomeBottomSheetType.LocationSelect -> {
            LocationSelectorContent(requestHideBottomSheet = requestHideBottomSheet)
        }

        is HomeBottomSheetType.Filter -> when (bottomSheetType.sheet) {
            ProductFilterSheet.Sorting -> {
                ProductSortingSheet(
                    actions = homeViewModel.filter,
                    requestHideBottomSheet = requestHideBottomSheet,
                )
            }

            ProductFilterSheet.BuildingType -> {
                ProductBuildingTypeSheet(
                    actions = homeViewModel.filter,
                    requestHideBottomSheet = requestHideBottomSheet,
                    buttonCountText = ::formatProductCount,
                )
            }

            ProductFilterSheet.AuctionState -> {
                ProductAuctionStateSheet(
                    actions = homeViewModel.filter,
                    requestHideBottomSheet = requestHideBottomSheet,
                    buttonCountText = ::formatProductCount,
                )
            }

            ProductFilterSheet.PriceRange -> {
                ProductPriceRangeSheet(
                    actions = homeViewModel.filter,
                    requestHideBottomSheet = requestHideBottomSheet,
                )
            }
        }
    }
}
