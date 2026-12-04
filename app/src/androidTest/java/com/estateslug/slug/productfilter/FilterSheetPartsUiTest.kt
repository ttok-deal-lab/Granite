package com.estateslug.slug.productfilter

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.estateslug.slug.productfilter.ui.FilterChip
import com.estateslug.slug.ui.component.bottomsheet.BottomSheetHead
import com.estateslug.slug.ui.component.bottomsheet.BottomSheetHeadRedo
import com.estateslug.slug.ui.theme.SlugTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** 시트 부품 — 선택지 칩(FilterChip)과 시트 제목 줄(BottomSheetHead·BottomSheetHeadRedo) */
@RunWith(AndroidJUnit4::class)
class FilterSheetPartsUiTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun 선택지_칩은_문구를_보여주고_누르면_콜백을_부른다() {
        var clicks = 0
        rule.setContent {
            SlugTheme { Surface { FilterChip(chipText = "아파트", isSelected = true, onClick = { clicks++ }) } }
        }

        rule.onNodeWithText("아파트").performClick()
        rule.waitForIdle()

        assertEquals(1, clicks)
    }

    @Test
    fun 시트_제목_줄은_제목을_보여주고_다시하기를_누르면_콜백을_부른다() {
        var redo = 0
        rule.setContent {
            SlugTheme {
                Surface {
                    Column {
                        BottomSheetHead(string = "정렬")
                        BottomSheetHeadRedo(string = "건물용도", onRedoClick = { redo++ })
                    }
                }
            }
        }

        rule.onNodeWithText("정렬").assertExists()
        rule.onNodeWithText("건물용도").assertExists()
        rule.onNodeWithContentDescription("resetFilter").performClick()
        rule.waitForIdle()

        assertEquals(1, redo)
    }
}
