package com.estateslug.slug.productfilter

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.estateslug.slug.ui.theme.SlugTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 필터 시트 4종 — 가짜 [ProductFilterActions]로 선택·다시하기·임시 개수 버튼 문구·확정·닫힘을 기기에서 확인한다.
 * 시트는 호스트처럼 시트 종류 when으로 고른다([SheetUnderTest]).
 */
@RunWith(AndroidJUnit4::class)
class ProductFilterSheetUiTest {

    @get:Rule
    val rule = createComposeRule()

    private var hideCount = 0

    /** 홈·검색 호스트가 시트 종류로 본문을 고르는 것과 같은 모양 */
    @Composable
    private fun SheetUnderTest(sheet: ProductFilterSheet, actions: ProductFilterActions) {
        val hide: () -> Unit = { hideCount++ }
        when (sheet) {
            ProductFilterSheet.Sorting -> ProductSortingSheet(actions, hide)
            ProductFilterSheet.BuildingType -> ProductBuildingTypeSheet(actions, hide)
            ProductFilterSheet.AuctionState -> ProductAuctionStateSheet(actions, hide)
            ProductFilterSheet.PriceRange -> ProductPriceRangeSheet(actions, hide)
        }
    }

    private fun show(sheet: ProductFilterSheet, actions: ProductFilterActions) {
        rule.setContent {
            SlugTheme { Surface { SheetUnderTest(sheet, actions) } }
        }
    }

    // --- 정렬 ---

    @Test
    fun 정렬_시트는_6개_정렬을_보여주고_고르면_확정하고_닫는다() {
        val actions = FakeProductFilterActions()
        show(ProductFilterSheet.Sorting, actions)

        rule.onNodeWithText("정렬").assertExists()
        listOf("최신 등록 순", "관심 많은 순", "기일 임박 순", "유찰 적은 순", "가격 높은 순", "가격 낮은 순")
            .forEach { rule.onNodeWithText(it).assertExists() }

        rule.onNodeWithText("가격 낮은 순").performClick()
        rule.waitForIdle()

        assertEquals(listOf("requestChangeSortingType(PRICE_ASCENDING)"), actions.calls)
        assertEquals(1, hideCount)
    }

    // --- 건물 ---

    @Test
    fun 건물_시트는_열_때_총계를_복사하고_임시_개수를_버튼에_보여준다() {
        val actions = FakeProductFilterActions(tempCount = 1_234L)
        show(ProductFilterSheet.BuildingType, actions)

        rule.onNodeWithText("건물용도").assertExists()
        rule.onNodeWithText("1,234개 매물보기").assertExists()
        rule.waitForIdle()
        assertEquals(listOf("fetchTempCountFromTotal"), actions.calls)
    }

    @Test
    fun 건물_시트에서_칩을_고르면_임시_개수를_다시_묻고_확정하면_고른_목록으로_확정한다() {
        val actions = FakeProductFilterActions(
            ProductFilterState(buildingTypes = listOf(BuildingFilterType.APARTMENT))
        )
        show(ProductFilterSheet.BuildingType, actions)

        rule.onNodeWithText("주택").performClick()
        rule.onNodeWithText("1,234개 매물보기").performClick()
        rule.waitForIdle()

        assertEquals(
            listOf(
                "fetchTempCountFromTotal",
                "updateTempBuildingFilter[APARTMENT, HOUSE]",
                "changeBuildingFilterSelectList[APARTMENT, HOUSE]",
            ),
            actions.calls,
        )
        assertEquals(1, hideCount)
    }

    @Test
    fun 건물_시트의_다시하기는_선택을_비우고_빈_목록으로_임시_개수를_묻는다() {
        val actions = FakeProductFilterActions(
            ProductFilterState(buildingTypes = listOf(BuildingFilterType.APARTMENT, BuildingFilterType.VILLA))
        )
        show(ProductFilterSheet.BuildingType, actions)

        rule.onNodeWithContentDescription("resetFilter").performClick()
        rule.onNodeWithText("1,234개 매물보기").performClick()
        rule.waitForIdle()

        assertEquals(
            listOf(
                "fetchTempCountFromTotal",
                "updateTempBuildingFilter[]",
                "changeBuildingFilterSelectList[]",
            ),
            actions.calls,
        )
    }

    @Test
    fun 시트가_닫히면_진행_중인_임시_개수_조회를_버린다() {
        val actions = FakeProductFilterActions()
        var visible by mutableStateOf(true)
        rule.setContent {
            SlugTheme { Surface { if (visible) SheetUnderTest(ProductFilterSheet.BuildingType, actions) } }
        }
        rule.waitForIdle()
        assertFalse(actions.calls.contains("cancelTempCount"))

        visible = false
        rule.waitForIdle()

        assertEquals(listOf("fetchTempCountFromTotal", "cancelTempCount"), actions.calls)
    }

    // --- 경매 ---

    @Test
    fun 경매_시트는_경매상태_선택지로_같은_흐름을_탄다() {
        val actions = FakeProductFilterActions()
        show(ProductFilterSheet.AuctionState, actions)

        rule.onNodeWithText("경매상태").assertExists()
        rule.onNodeWithText("신건").performClick()
        rule.onNodeWithText("1,234개 매물보기").performClick()
        rule.waitForIdle()

        assertEquals(
            listOf(
                "fetchTempCountFromTotal",
                "updateTempAuctionFilter[NEW]",
                "changeAuctionFilterSelectList[NEW]",
            ),
            actions.calls,
        )
        assertEquals(1, hideCount)
    }

    @Test
    fun 건물_시트에서_고르다_경매_시트로_바꾸면_초안이_섞이지_않는다() {
        // F05·F35 — 시트 종류가 바뀌면 FilterContent의 초안이 새로 만들어져야 한다
        val actions = FakeProductFilterActions()
        var sheet: ProductFilterSheet by mutableStateOf(ProductFilterSheet.BuildingType)
        rule.setContent {
            SlugTheme { Surface { SheetUnderTest(sheet, actions) } }
        }
        rule.onNodeWithText("아파트").performClick()
        rule.waitForIdle()

        sheet = ProductFilterSheet.AuctionState
        rule.onNodeWithText("1,234개 매물보기").performClick()
        rule.waitForIdle()

        assertEquals("changeAuctionFilterSelectList[]", actions.calls.last())
        assertTrue(actions.calls.contains("cancelTempCount"))
    }

    // --- 가격 ---

    @Test
    fun 가격_시트는_열기만_해서는_임시_개수를_묻지_않는다() {
        // F23 — 슬라이더가 크기를 정할 때 알려 주는 현재 값은 초안과 같아 조회하지 않는다
        val actions = FakeProductFilterActions()
        show(ProductFilterSheet.PriceRange, actions)
        rule.waitForIdle()

        rule.onNodeWithText("가격").assertExists()
        rule.onNodeWithText("전체").assertExists()
        rule.onNodeWithText("1,234개 매물보기").assertExists()
        assertEquals(listOf("fetchTempCountFromTotal"), actions.calls)
    }

    @Test
    fun 가격_시트의_확정은_초안_가격으로_확정하고_닫는다() {
        val price = Price.Above(50_000_000L)
        val actions = FakeProductFilterActions(ProductFilterState(price = price))
        show(ProductFilterSheet.PriceRange, actions)

        rule.onNodeWithText("1,234개 매물보기").performClick()
        rule.waitForIdle()

        assertEquals(listOf("fetchTempCountFromTotal", "changePriceRange($price)"), actions.calls)
        assertEquals(1, hideCount)
    }
}
