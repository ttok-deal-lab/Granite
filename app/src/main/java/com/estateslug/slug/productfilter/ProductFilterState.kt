package com.estateslug.slug.productfilter

import com.estateslug.slug.data.network.search.SearchQuery
import com.estateslug.slug.data.network.search.SoldOutStatus
import com.estateslug.slug.data.network.search.VerificationStatus
import com.estateslug.slug.home.AuctionStatusFilterType
import com.estateslug.slug.home.AuctionStatusFilterType.Companion.toAuctionFailCount
import com.estateslug.slug.home.BuildingFilterType
import com.estateslug.slug.home.BuildingFilterType.Companion.toBuildType
import com.estateslug.slug.home.Price
import com.estateslug.slug.home.ToggleFilterType
import com.estateslug.slug.home.bottomsheet.sorting.SortingType
import com.estateslug.slug.home.component.FilterButtonState

/** 확정된 필터·정렬. 지역(홈)·키워드(검색)는 넣지 않고 applyTo의 base로 받는다 */
data class ProductFilterState(
    val isVerifiedSelected: Boolean = false,
    /** entries 순서로 정렬된 값만 — [withBuildingTypes]로 넣는다 */
    val buildingTypes: List<BuildingFilterType> = emptyList(),
    val auctionStatuses: List<AuctionStatusFilterType> = emptyList(),
    val price: Price = Price.Range(PriceFilterSpec.MIN_PRICE, PriceFilterSpec.MAX_PRICE),
    val isFinishedSelected: Boolean = false,
    val sortingType: SortingType = SortingType.NEWEST,
) {
    fun toggleVerified(): ProductFilterState = copy(isVerifiedSelected = !isVerifiedSelected)

    fun toggleFinished(): ProductFilterState = copy(isFinishedSelected = !isFinishedSelected)

    /** 고른 순서와 무관하게 enum 선언 순서로 정렬(기존 `entries.filter { list.contains(it) }`) */
    fun withBuildingTypes(list: List<BuildingFilterType>): ProductFilterState =
        copy(buildingTypes = BuildingFilterType.entries.filter { list.contains(it) })

    fun withAuctionStatuses(list: List<AuctionStatusFilterType>): ProductFilterState =
        copy(auctionStatuses = AuctionStatusFilterType.entries.filter { list.contains(it) })

    fun withPrice(price: Price): ProductFilterState = copy(price = price)

    fun withSortingType(type: SortingType): ProductFilterState = copy(sortingType = type)
}

/**
 * 칩 5개(인증·건물·경매·가격·낙찰 순) — 기존 updateFilterState와 같은 결과.
 * 건물·경매가 비면 자리값 APARTMENT/NEW를 넣는다 — FilterButton이 첫 값의 타입으로 칩 모양을 고르기 때문
 */
fun ProductFilterState.toButtonStates(): List<FilterButtonState> {
    val isBuildingSelected = buildingTypes.isNotEmpty()
    val isAuctionSelected = auctionStatuses.isNotEmpty()
    return listOf(
        FilterButtonState(
            isFilterSelected = isVerifiedSelected,
            filterOption = ToggleFilterType.VERIFIED,
        ),
        FilterButtonState(
            isFilterSelected = isBuildingSelected,
            filterOptions = if (isBuildingSelected) buildingTypes else listOf(BuildingFilterType.APARTMENT),
        ),
        FilterButtonState(
            isFilterSelected = isAuctionSelected,
            filterOptions = if (isAuctionSelected) auctionStatuses else listOf(AuctionStatusFilterType.NEW),
        ),
        FilterButtonState(
            isFilterSelected = price.isPriceChipSelected(),
            filterOption = price,
        ),
        FilterButtonState(
            isFilterSelected = isFinishedSelected,
            filterOption = ToggleFilterType.FINISHED_PRODUCT,
        ),
    )
}

/** base의 keyword·region·district는 그대로 두고 필터·정렬 필드만 덮어쓴다 */
fun ProductFilterState.applyTo(base: SearchQuery): SearchQuery {
    val (minPrice, maxPrice) = price.toQueryBounds()
    return base.copy(
        buildType = buildingTypes.toBuildType(),
        auctionFailCount = auctionStatuses.toAuctionFailCount(),
        verificationStatus = if (isVerifiedSelected) VerificationStatus.VERIFIED else VerificationStatus.ALL,
        soldOutStatus = if (isFinishedSelected) SoldOutStatus.SOLD_OUT else SoldOutStatus.ALL,
        minimumPrice = minPrice,
        maximumPrice = maxPrice,
        sort = sortingType.toSort(),
    )
}

/** 시트 안 임시 선택 → '확정 쿼리' 기준 임시 쿼리(기존 updateTemp* 3벌). 임시 목록은 정렬하지 않는다(현행) */
fun SearchQuery.withTempBuildingTypes(list: List<BuildingFilterType>): SearchQuery =
    copy(buildType = list.toBuildType())

fun SearchQuery.withTempAuctionStatuses(list: List<AuctionStatusFilterType>): SearchQuery =
    copy(auctionFailCount = list.toAuctionFailCount())

fun SearchQuery.withTempPrice(price: Price): SearchQuery {
    val (min, max) = price.toQueryBounds()
    return copy(minimumPrice = min, maximumPrice = max)
}
