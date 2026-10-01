package com.estateslug.slug.crew.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.estateslug.slug.ui.component.button.BOTTOM_CTA_CONTENT_PADDING
import com.estateslug.slug.ui.component.button.BottomCtaBar
import com.estateslug.slug.ui.component.topbar.ArrowTopBar
import com.estateslug.slug.ui.theme.SlugTheme

/**
 * 크루 하위 화면의 공통 뼈대: 뒤로 상단바(60) → 내용 → 아래 고정 CTA(그라디언트 32 + 버튼).
 * 완료 화면처럼 뒤로 버튼이 없는 화면은 [onBack]을 null로 두면 상단바 높이만큼 비운다(시안 1687:12940).
 *
 * @param scrollable false면 내용이 직접 스크롤을 가진다(LazyColumn 등). 그때는 아래 여백도 내용 쪽에서 준다
 */
@Composable
fun CrewPageScaffold(
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    title: String = "",
    topBarTrailing: (@Composable RowScope.() -> Unit)? = null,
    scrollable: Boolean = true,
    bottomBar: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(SlugTheme.colors.neutralInverted),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (onBack != null) {
                ArrowTopBar(text = title, onBackClick = onBack, trailing = topBarTrailing)
            } else {
                Spacer(modifier = Modifier.height(60.dp))
            }
            val bottomPadding = if (bottomBar != null && scrollable) BOTTOM_CTA_CONTENT_PADDING else 0.dp
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .then(if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                    .padding(bottom = bottomPadding),
                content = content,
            )
        }
        if (bottomBar != null) {
            BottomCtaBar(modifier = Modifier.align(Alignment.BottomCenter), content = bottomBar)
        }
    }
}
