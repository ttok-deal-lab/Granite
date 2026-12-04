package com.estateslug.slug.productfilter.ui

import com.estateslug.slug.productfilter.AuctionStatusFilterType
import com.estateslug.slug.productfilter.BuildingFilterType
import com.estateslug.slug.productfilter.Price
import com.estateslug.slug.productfilter.ProductFilterActions
import com.estateslug.slug.productfilter.ProductFilterState
import com.estateslug.slug.productfilter.SortingType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Preview·UI 테스트(androidTest) 공용 가짜 [ProductFilterActions]. 앱 코드에서는 쓰지 않는다.
 * 불린 함수와 인자를 [calls]에 순서대로 남기고, 확정은 [filterState]에 반영한다.
 * 임시 개수는 [tempCount]로 고정한다(조회하지 않는다)
 */
internal class FakeProductFilterActions(
    initialState: ProductFilterState = ProductFilterState(),
    tempCount: Long = 1_234L,
    isLoading: Boolean = false,
) : ProductFilterActions {
    val calls = mutableListOf<String>()

    private val _filterState = MutableStateFlow(initialState)
    override val filterState: StateFlow<ProductFilterState> = _filterState.asStateFlow()
    override val tempProductSize: StateFlow<Long> = MutableStateFlow(tempCount).asStateFlow()
    override val isTempCountLoading: StateFlow<Boolean> = MutableStateFlow(isLoading).asStateFlow()

    override fun changeVerifiedSelected() {
        calls += "changeVerifiedSelected"
        _filterState.update { it.toggleVerified() }
    }

    override fun changeFinishedSelected() {
        calls += "changeFinishedSelected"
        _filterState.update { it.toggleFinished() }
    }

    override fun changeBuildingFilterSelectList(list: List<BuildingFilterType>) {
        calls += "changeBuildingFilterSelectList${list.toList()}"
        _filterState.update { it.withBuildingTypes(list) }
    }

    override fun changeAuctionFilterSelectList(list: List<AuctionStatusFilterType>) {
        calls += "changeAuctionFilterSelectList${list.toList()}"
        _filterState.update { it.withAuctionStatuses(list) }
    }

    override fun changePriceRange(price: Price) {
        calls += "changePriceRange($price)"
        _filterState.update { it.withPrice(price) }
    }

    override fun requestChangeSortingType(type: SortingType) {
        calls += "requestChangeSortingType($type)"
        _filterState.update { it.withSortingType(type) }
    }

    override fun updateTempBuildingFilter(tempList: List<BuildingFilterType>) {
        calls += "updateTempBuildingFilter${tempList.toList()}"
    }

    override fun updateTempAuctionFilter(tempList: List<AuctionStatusFilterType>) {
        calls += "updateTempAuctionFilter${tempList.toList()}"
    }

    override fun updateTempPriceRange(price: Price) {
        calls += "updateTempPriceRange($price)"
    }

    override fun fetchTempCountFromTotal() {
        calls += "fetchTempCountFromTotal"
    }

    override fun cancelTempCount() {
        calls += "cancelTempCount"
    }
}
