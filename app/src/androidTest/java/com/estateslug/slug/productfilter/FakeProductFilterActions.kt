package com.estateslug.slug.productfilter

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * UI 테스트용 가짜 — 불린 함수와 인자를 [calls]에 순서대로 남긴다. 확정은 [filterState]에 반영하고,
 * 임시 개수는 [tempCount]로 고정한다(조회하지 않는다)
 */
class FakeProductFilterActions(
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
