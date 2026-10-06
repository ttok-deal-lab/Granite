package com.estateslug.slug.productfilter

import com.estateslug.slug.home.AuctionStatusFilterType
import com.estateslug.slug.home.BuildingFilterType
import com.estateslug.slug.home.Price
import com.estateslug.slug.home.bottomsheet.sorting.SortingType
import kotlinx.coroutines.flow.StateFlow

/**
 * 공통 시트·칩이 요구하는 최소 계약. [ProductFilterController]가 구현하고, Preview는 가짜 구현을 쓴다.
 * 이름은 기존 두 VM의 공개 이름을 그대로 쓴다.
 */
interface ProductFilterActions {
    /** 확정된 필터·정렬 */
    val filterState: StateFlow<ProductFilterState>

    /** 바텀시트 'N개 매물보기' 임시 개수 */
    val tempProductSize: StateFlow<Long>
    val isTempCountLoading: StateFlow<Boolean>

    fun changeVerifiedSelected()
    fun changeFinishedSelected()
    fun changeBuildingFilterSelectList(list: List<BuildingFilterType>)
    fun changeAuctionFilterSelectList(list: List<AuctionStatusFilterType>)
    fun changePriceRange(price: Price)
    fun requestChangeSortingType(type: SortingType)

    fun updateTempBuildingFilter(tempList: List<BuildingFilterType>)
    fun updateTempAuctionFilter(tempList: List<AuctionStatusFilterType>)
    fun updateTempPriceRange(price: Price)

    /** 시트를 열 때 확정 총계를 임시 개수로 복사한다 */
    fun fetchTempCountFromTotal()
}
