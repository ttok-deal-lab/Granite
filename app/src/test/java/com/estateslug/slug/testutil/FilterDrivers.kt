package com.estateslug.slug.testutil

import com.estateslug.slug.home.HomeViewModel
import com.estateslug.slug.productfilter.AuctionStatusFilterType
import com.estateslug.slug.productfilter.BuildingFilterType
import com.estateslug.slug.productfilter.FilterButtonState
import com.estateslug.slug.productfilter.Price
import com.estateslug.slug.productfilter.SortingType
import com.estateslug.slug.search.SearchViewModel

/**
 * 특성화 케이스 파일과 ViewModel 필터 API 사이의 어댑터.
 *
 * 필터 공통화 리팩터 동안 케이스 파일(FilterOptionMappingTest·HomeViewModelFilterCharacterizationTest·
 * SearchViewModelFilterCharacterizationTest)은 바꾸지 않는다. 필터 API가 옮겨 가면 이 파일만 고친다.
 * - apply*: 칩·바텀시트 '확정' (목록 쿼리 변경)
 * - preview*: 바텀시트 안 임시 선택 ('N개 매물보기' 임시 개수 조회)
 */
interface FilterDriver {
    /** 필터 칩 5개(인증·건물·경매·가격·낙찰 순) */
    val buttonStates: List<FilterButtonState>

    /** 바텀시트 버튼의 임시 개수 */
    val tempCount: Long
    val isTempLoading: Boolean

    /** 목록 상단 '상품 N' */
    val numberOfProduct: Long

    fun toggleVerified()
    fun toggleFinished()
    fun applyBuilding(list: List<BuildingFilterType>)
    fun applyAuction(list: List<AuctionStatusFilterType>)
    fun applyPrice(price: Price)
    fun applySort(type: SortingType)

    fun previewBuilding(list: List<BuildingFilterType>)
    fun previewAuction(list: List<AuctionStatusFilterType>)
    fun previewPrice(price: Price)

    /** 바텀시트를 열 때 임시 개수를 목록 총계로 맞춘다 */
    fun resetTempToTotal()
}

class HomeFilterDriver(private val viewModel: HomeViewModel) : FilterDriver {
    override val buttonStates: List<FilterButtonState> get() = viewModel.filter.buttonStates.value
    override val tempCount: Long get() = viewModel.filter.tempProductSize.value
    override val isTempLoading: Boolean get() = viewModel.filter.isTempCountLoading.value
    override val numberOfProduct: Long get() = viewModel.numberOfProduct.value

    override fun toggleVerified() = viewModel.filter.changeVerifiedSelected()
    override fun toggleFinished() = viewModel.filter.changeFinishedSelected()
    override fun applyBuilding(list: List<BuildingFilterType>) = viewModel.filter.changeBuildingFilterSelectList(list)
    override fun applyAuction(list: List<AuctionStatusFilterType>) = viewModel.filter.changeAuctionFilterSelectList(list)
    override fun applyPrice(price: Price) = viewModel.filter.changePriceRange(price)
    override fun applySort(type: SortingType) = viewModel.filter.requestChangeSortingType(type)

    override fun previewBuilding(list: List<BuildingFilterType>) = viewModel.filter.updateTempBuildingFilter(list)
    override fun previewAuction(list: List<AuctionStatusFilterType>) = viewModel.filter.updateTempAuctionFilter(list)
    override fun previewPrice(price: Price) = viewModel.filter.updateTempPriceRange(price)
    override fun resetTempToTotal() = viewModel.filter.fetchTempCountFromTotal()
}

class SearchFilterDriver(private val viewModel: SearchViewModel) : FilterDriver {
    override val buttonStates: List<FilterButtonState> get() = viewModel.filter.buttonStates.value
    override val tempCount: Long get() = viewModel.filter.tempProductSize.value
    override val isTempLoading: Boolean get() = viewModel.filter.isTempCountLoading.value
    override val numberOfProduct: Long get() = viewModel.numberOfProduct.value

    override fun toggleVerified() = viewModel.filter.changeVerifiedSelected()
    override fun toggleFinished() = viewModel.filter.changeFinishedSelected()
    override fun applyBuilding(list: List<BuildingFilterType>) = viewModel.filter.changeBuildingFilterSelectList(list)
    override fun applyAuction(list: List<AuctionStatusFilterType>) = viewModel.filter.changeAuctionFilterSelectList(list)
    override fun applyPrice(price: Price) = viewModel.filter.changePriceRange(price)
    override fun applySort(type: SortingType) = viewModel.filter.requestChangeSortingType(type)

    override fun previewBuilding(list: List<BuildingFilterType>) = viewModel.filter.updateTempBuildingFilter(list)
    override fun previewAuction(list: List<AuctionStatusFilterType>) = viewModel.filter.updateTempAuctionFilter(list)
    override fun previewPrice(price: Price) = viewModel.filter.updateTempPriceRange(price)
    override fun resetTempToTotal() = viewModel.filter.fetchTempCountFromTotal()
}
