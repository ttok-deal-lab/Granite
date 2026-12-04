package com.estateslug.slug.productfilter

import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.estateslug.slug.productfilter.ui.FilterButton
import com.estateslug.slug.productfilter.ui.ProductFilterBar
import com.estateslug.slug.ui.theme.SlugTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 필터 바(칩 줄 + 상품 수·정렬 + 인증매물 배너)와 필터 칩 버튼 — 표시와 콜백을 기기에서 확인한다
 */
@RunWith(AndroidJUnit4::class)
class ProductFilterBarUiTest {

    @get:Rule
    val rule = createComposeRule()

    private val clickedOptions = mutableListOf<FilterOption>()
    private var sortingClicks = 0

    private fun showBar(
        stateList: List<FilterButtonState> = FilterButtonState.defaultStateList,
        numberOfProduct: Long = 1_234L,
        verifiedProductExist: Boolean = false,
        isLoading: Boolean = false,
    ) {
        rule.setContent {
            SlugTheme {
                Surface {
                    ProductFilterBar(
                        verifiedProductExist = verifiedProductExist,
                        numberOfProduct = numberOfProduct,
                        sortTypeName = "최신 등록 순",
                        stateList = stateList,
                        onSortingClick = { sortingClicks++ },
                        onFilterClick = { clickedOptions += it },
                        isLoading = isLoading,
                    )
                }
            }
        }
    }

    @Test
    fun 기본_칩_5개는_빈_칩_문구를_보여준다() {
        showBar()

        listOf("인증매물", "건물용도", "경매상태", "가격", "낙찰").forEach {
            rule.onNodeWithText(it).performScrollTo().assertExists()
        }
    }

    @Test
    fun 선택된_칩은_고른_값과_나머지_개수를_보여준다() {
        showBar(
            stateList = listOf(
                FilterButtonState(
                    isFilterSelected = true,
                    filterOptions = listOf(BuildingFilterType.APARTMENT, BuildingFilterType.VILLA),
                ),
                FilterButtonState(isFilterSelected = true, filterOption = AuctionStatusFilterType.NEW),
            )
        )

        rule.onNodeWithText("아파트 외 1").assertExists()
        rule.onNodeWithText("신건").assertExists()
    }

    @Test
    fun 칩을_누르면_그_칩의_필터_값을_넘긴다() {
        showBar()

        listOf("인증매물", "건물용도", "경매상태", "가격", "낙찰").forEach {
            rule.onNodeWithText(it).performScrollTo().performClick()
        }
        rule.waitForIdle()

        assertEquals(FilterButtonState.defaultStateList.map { it.filterOption }, clickedOptions)
    }

    @Test
    fun 상품_수는_천_단위로_묶고_정렬_이름을_누르면_정렬_콜백을_부른다() {
        showBar(numberOfProduct = 1_234L)

        rule.onNodeWithText("상품").assertExists()
        rule.onNodeWithText("1,234").assertExists()
        rule.onNodeWithText("최신 등록 순").performClick()
        rule.waitForIdle()

        assertEquals(1, sortingClicks)
    }

    @Test
    fun 로딩_중에는_상품_수_대신_자리표시를_그린다() {
        showBar(numberOfProduct = 1_234L, isLoading = true)

        rule.onNodeWithText("상품").assertExists()
        rule.onNodeWithText("1,234").assertDoesNotExist()
    }

    @Test
    fun 매물이_있으면_인증매물_배너를_보여준다() {
        showBar(verifiedProductExist = true)

        rule.onNodeWithText("이란?").assertExists()
        rule.onNodeWithText("감정평가서가 존재해 정확한 정보를 확인할 수 있어요.").assertExists()
    }

    @Test
    fun 매물이_없으면_인증매물_배너를_숨긴다() {
        showBar(verifiedProductExist = false)

        rule.onNodeWithText("이란?").assertDoesNotExist()
        rule.onNodeWithText("감정평가서가 존재해 정확한 정보를 확인할 수 있어요.").assertDoesNotExist()
    }

    @Test
    fun 필터_버튼은_칩_문구를_보여주고_누르면_콜백을_부른다() {
        var clicks = 0
        rule.setContent {
            SlugTheme {
                Surface {
                    FilterButton(
                        onClick = { clicks++ },
                        state = FilterButtonState(isFilterSelected = false, filterOption = ToggleFilterType.FINISHED_PRODUCT),
                    )
                }
            }
        }

        rule.onNodeWithText("낙찰").performClick()
        rule.waitForIdle()

        assertEquals(1, clicks)
    }
}
