package com.estateslug.slug.productfilter

/**
 * 홈·검색 공통 필터 바텀시트 종류. 시트를 띄우는 호스트(홈 MainBottomSheetHost, 검색 SearchActivity)는 이 값으로
 * [ProductSortingSheet]·[ProductBuildingTypeSheet]·[ProductAuctionStateSheet]·[ProductPriceRangeSheet] 중 하나를 고른다.
 * 시트 Composable 4개는 이름이 한 글자 다른 ProductFilterSheets.kt(복수형)에 있다.
 */
sealed interface ProductFilterSheet {
    data object Sorting : ProductFilterSheet
    data object BuildingType : ProductFilterSheet
    data object AuctionState : ProductFilterSheet
    data object PriceRange : ProductFilterSheet
}
