package com.estateslug.slug.home

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.estateslug.slug.favorite.FavoriteScreen
import com.estateslug.slug.productfilter.FilterButtonState
import com.estateslug.slug.productfilter.SortingType
import com.estateslug.slug.search.result.SearchResultScreen
import com.estateslug.slug.ui.theme.SlugTheme
import com.estateslug.slug.util.CursorPaginationState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException

/**
 * 목록 본문 4갈래(첫 로딩 스켈레톤·오류와 다시 시도·빈 목록·목록) — 홈·검색 결과·관심 탭 세 화면에서 확인한다
 */
@RunWith(AndroidJUnit4::class)
class ProductListBodyUiTest {

    @get:Rule
    val rule = createComposeRule()

    private enum class Screen(val emptyTitle: String) {
        HOME("조건에 맞는 물건이 없어요."),
        SEARCH("조건에 맞는 물건이 없어요."),
        FAVORITE("관심 내역이 없어요."),
    }

    private val errorTitle = "일시적인 오류가 발생했어요."
    private val item = ProductItemUiModel.testList.first()

    private var retries = 0
    private val clicked = mutableListOf<ProductItemUiModel>()

    @Composable
    private fun ScreenUnderTest(screen: Screen, state: CursorPaginationState<ProductItemUiModel>) {
        when (screen) {
            Screen.HOME -> HomeScreen(
                padding = PaddingValues(),
                lastSelectedSortType = SortingType.NEWEST,
                sectionName = "서울 전체",
                paginationState = state,
                stateList = FilterButtonState.defaultStateList,
                numberOfProduct = 0L,
                verifiedProductExist = false,
                onItemClicked = { clicked += it },
                onLoadMore = {},
                onSortingClick = {},
                onFilterClick = {},
                onNotificationClick = {},
                onSearchClick = {},
                onLocationSelectClick = {},
                onRetryInitialLoad = { retries++ },
            )

            Screen.SEARCH -> SearchResultScreen(
                numberOfProduct = 0L,
                hasProducts = false,
                stateList = FilterButtonState.defaultStateList,
                sortTypeName = "최신 등록 순",
                paginationState = state,
                onItemClick = { clicked += it },
                onLoadMore = {},
                onRetryInitialLoad = { retries++ },
                onFilterClick = {},
                onSortingClick = {},
            )

            Screen.FAVORITE -> FavoriteScreen(
                padding = PaddingValues(),
                paginationState = state,
                onItemClicked = { clicked += it },
                onLoadMore = {},
                onNotificationClick = {},
                onRetry = { retries++ },
            )
        }
    }

    private fun show(screen: Screen, state: CursorPaginationState<ProductItemUiModel>) {
        rule.setContent { SlugTheme { Surface { ScreenUnderTest(screen, state) } } }
    }

    private fun loading(screen: Screen) {
        show(screen, CursorPaginationState(isInitialLoading = true))

        rule.onNodeWithTag(PRODUCT_LIST_SKELETON_TAG).assertExists()

        rule.onNodeWithText(errorTitle).assertDoesNotExist()
        rule.onNodeWithText(screen.emptyTitle).assertDoesNotExist()
        rule.onNodeWithText(item.nameOfProduct).assertDoesNotExist()
    }

    private fun error(screen: Screen) {
        show(screen, CursorPaginationState(error = IOException("network")))

        rule.onNodeWithText(errorTitle).assertExists()
        rule.onNodeWithText("다시 시도").performClick()
        rule.waitForIdle()
        assertEquals(1, retries)
    }

    private fun empty(screen: Screen) {
        show(screen, CursorPaginationState())

        rule.onNodeWithText(screen.emptyTitle).assertExists()
        rule.onNodeWithText(errorTitle).assertDoesNotExist()
    }

    private fun list(screen: Screen) {
        show(screen, CursorPaginationState(items = ProductItemUiModel.testList))

        rule.onNodeWithText(item.nameOfProduct).performClick()
        rule.waitForIdle()
        assertEquals(listOf(item), clicked)
    }

    @Test fun 홈_첫_로딩은_스켈레톤만_그린다() = loading(Screen.HOME)
    @Test fun 홈_오류는_다시_시도를_부른다() = error(Screen.HOME)
    @Test fun 홈_빈_목록은_빈_문구를_보여준다() = empty(Screen.HOME)
    @Test fun 홈_목록은_항목을_누르면_넘긴다() = list(Screen.HOME)

    @Test fun 검색_첫_로딩은_스켈레톤만_그린다() = loading(Screen.SEARCH)
    @Test fun 검색_오류는_다시_시도를_부른다() = error(Screen.SEARCH)
    @Test fun 검색_빈_목록은_빈_문구를_보여준다() = empty(Screen.SEARCH)
    @Test fun 검색_목록은_항목을_누르면_넘긴다() = list(Screen.SEARCH)

    @Test fun 관심_첫_로딩은_스켈레톤만_그린다() = loading(Screen.FAVORITE)
    @Test fun 관심_오류는_다시_시도를_부른다() = error(Screen.FAVORITE)
    @Test fun 관심_빈_목록은_빈_문구를_보여준다() = empty(Screen.FAVORITE)
    @Test fun 관심_목록은_항목을_누르면_넘긴다() = list(Screen.FAVORITE)
}
