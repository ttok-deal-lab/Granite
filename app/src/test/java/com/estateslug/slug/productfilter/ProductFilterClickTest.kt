package com.estateslug.slug.productfilter

import com.estateslug.slug.home.AuctionStatusFilterType
import com.estateslug.slug.home.BuildingFilterType
import com.estateslug.slug.home.FilterOption
import com.estateslug.slug.home.Price
import com.estateslug.slug.home.ToggleFilterType
import com.estateslug.slug.home.bottomsheet.sorting.SortingType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 칩 클릭 분기 — 홈 HomeRoute·검색 SearchResultRoute의 when을 대체한 [onFilterOptionClick]이
 * 인증·낙찰은 토글만, 건물·경매·가격은 맞는 시트 열기 람다만 1회 부르는지 고정한다.
 */
class ProductFilterClickTest {

    /** 불린 액션 이름을 순서대로 기록하는 가짜 Actions. 토글 외 액션이 불리면 기록에 남아 단언에서 걸린다 */
    private class RecordingActions : ProductFilterActions {
        val calls = mutableListOf<String>()

        override val filterState: StateFlow<ProductFilterState> = MutableStateFlow(ProductFilterState())
        override val tempProductSize: StateFlow<Long> = MutableStateFlow(0L)
        override val isTempCountLoading: StateFlow<Boolean> = MutableStateFlow(false)

        override fun changeVerifiedSelected() {
            calls += "changeVerifiedSelected"
        }

        override fun changeFinishedSelected() {
            calls += "changeFinishedSelected"
        }

        override fun changeBuildingFilterSelectList(list: List<BuildingFilterType>) {
            calls += "changeBuildingFilterSelectList"
        }

        override fun changeAuctionFilterSelectList(list: List<AuctionStatusFilterType>) {
            calls += "changeAuctionFilterSelectList"
        }

        override fun changePriceRange(price: Price) {
            calls += "changePriceRange"
        }

        override fun requestChangeSortingType(type: SortingType) {
            calls += "requestChangeSortingType"
        }

        override fun updateTempBuildingFilter(tempList: List<BuildingFilterType>) {
            calls += "updateTempBuildingFilter"
        }

        override fun updateTempAuctionFilter(tempList: List<AuctionStatusFilterType>) {
            calls += "updateTempAuctionFilter"
        }

        override fun updateTempPriceRange(price: Price) {
            calls += "updateTempPriceRange"
        }

        override fun fetchTempCountFromTotal() {
            calls += "fetchTempCountFromTotal"
        }
    }

    /** 액션 호출과 시트 열기 람다 호출을 한 목록에 모아 돌려준다 */
    private fun click(option: FilterOption): List<String> {
        val actions = RecordingActions()
        actions.onFilterOptionClick(
            option = option,
            openBuildingTypeSheet = { actions.calls += "openBuildingTypeSheet" },
            openAuctionStateSheet = { actions.calls += "openAuctionStateSheet" },
            openPriceRangeSheet = { actions.calls += "openPriceRangeSheet" },
        )
        return actions.calls
    }

    @Test
    fun `인증 칩은 인증 토글만 부른다`() {
        assertEquals(listOf("changeVerifiedSelected"), click(ToggleFilterType.VERIFIED))
    }

    @Test
    fun `낙찰 칩은 낙찰 토글만 부른다`() {
        assertEquals(listOf("changeFinishedSelected"), click(ToggleFilterType.FINISHED_PRODUCT))
    }

    @Test
    fun `건물 칩은 어떤 값이든 건물 시트만 연다`() {
        BuildingFilterType.entries.forEach { option ->
            assertEquals("$option", listOf("openBuildingTypeSheet"), click(option))
        }
    }

    @Test
    fun `경매 칩은 어떤 값이든 경매 시트만 연다`() {
        AuctionStatusFilterType.entries.forEach { option ->
            assertEquals("$option", listOf("openAuctionStateSheet"), click(option))
        }
    }

    @Test
    fun `가격 칩은 Range·Above·Below 모두 가격 시트만 연다`() {
        listOf(
            Price.Range(PriceFilterSpec.MIN_PRICE, PriceFilterSpec.MAX_PRICE),
            // 칩 기본 목록의 자리값(FilterButtonState.defaultStateList)도 같은 분기를 탄다
            Price.Range(820_000_000, 820_000_000),
            Price.Above(50_000_000),
            Price.Below(100_000_000),
        ).forEach { option ->
            assertEquals("$option", listOf("openPriceRangeSheet"), click(option))
        }
    }
}
