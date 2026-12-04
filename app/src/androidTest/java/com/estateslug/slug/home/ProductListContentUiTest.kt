package com.estateslug.slug.home

import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.estateslug.slug.ui.theme.SlugTheme
import com.estateslug.slug.util.CursorPaginationState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException

/**
 * 목록 본문 공통 함수 [ProductListContent] — 4갈래와 빈 목록 슬롯. 세 화면의 배선은 [ProductListBodyUiTest]가 본다
 */
@RunWith(AndroidJUnit4::class)
class ProductListContentUiTest {

    @get:Rule
    val rule = createComposeRule()

    private val errorTitle = "일시적인 오류가 발생했어요."
    private val emptyText = "빈 목록 슬롯"
    private val item = ProductItemUiModel.testList.first()

    private var retries = 0
    private val clicked = mutableListOf<ProductItemUiModel>()

    private fun show(state: CursorPaginationState<ProductItemUiModel>) {
        rule.setContent {
            SlugTheme {
                Surface {
                    ProductListContent(
                        paginationState = state,
                        onItemClicked = { clicked += it },
                        onLoadMore = {},
                        onRetry = { retries++ },
                        emptyContent = { Text(emptyText) },
                    )
                }
            }
        }
    }

    @Test
    fun 첫_로딩은_스켈레톤만_그린다() {
        show(CursorPaginationState(isInitialLoading = true))

        rule.onNodeWithTag(PRODUCT_LIST_SKELETON_TAG).assertExists()

        rule.onNodeWithText(errorTitle).assertDoesNotExist()
        rule.onNodeWithText(emptyText).assertDoesNotExist()
        rule.onNodeWithText(item.nameOfProduct).assertDoesNotExist()
    }

    @Test
    fun 첫_조회_실패는_오류와_다시_시도를_보여준다() {
        show(CursorPaginationState(error = IOException("network")))

        rule.onNodeWithText(errorTitle).assertExists()
        rule.onNodeWithText("다시 시도").performClick()
        rule.waitForIdle()
        assertEquals(1, retries)
    }

    @Test
    fun 빈_목록은_빈_목록_슬롯을_그린다() {
        show(CursorPaginationState())

        rule.onNodeWithText(emptyText).assertExists()
        rule.onNodeWithText(errorTitle).assertDoesNotExist()
    }

    @Test
    fun 목록은_항목을_그리고_누르면_넘긴다() {
        show(CursorPaginationState(items = ProductItemUiModel.testList))

        rule.onNodeWithText(emptyText).assertDoesNotExist()
        rule.onNodeWithText(item.nameOfProduct).performClick()
        rule.waitForIdle()
        assertEquals(listOf(item), clicked)
    }
}
