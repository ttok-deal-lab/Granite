package com.estateslug.slug.productfilter

/**
 * 홈·검색 공통 필터 바텀시트 종류. 시트를 띄우는 호스트(홈 MainBottomSheetHost, 검색 SearchActivity)는 이 값을
 * [ProductFilterSheetContent]에 넘기고, 본문은 그 안에서 고른다(ProductFilterSheetContent.kt).
 */
sealed interface ProductFilterSheet {
    data object Sorting : ProductFilterSheet
    data object BuildingType : ProductFilterSheet
    data object AuctionState : ProductFilterSheet
    data object PriceRange : ProductFilterSheet
}
