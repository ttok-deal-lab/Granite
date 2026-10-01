package com.estateslug.slug.ui.component.button

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import com.estateslug.slug.ui.theme.SlugTheme

/**
 * 화면 아래에 고정되는 CTA 영역(Figma "CTA Button": 그림자 영역 32 + 버튼 영역 좌우 20·아래 20).
 * 위쪽 32는 스크롤 내용을 바탕색으로 녹이는 그라디언트다. 끝색은 그 뒤의 면인 화면 바탕 `neutralInverted`
 * (디자인 시스템 README 4절 9 fade 끝색 규칙).
 *
 * 내용 위에 겹쳐 그리므로 스크롤 영역 아래에 [BOTTOM_CTA_CONTENT_PADDING]만큼 여백을 둔다.
 */
@Composable
fun BottomCtaBar(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val background = SlugTheme.colors.neutralInverted
    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp)
                .background(Brush.verticalGradient(listOf(background.copy(alpha = 0f), background))),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(background)
                .padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            content = content,
        )
    }
}

/** 그라디언트 32 + Large 버튼 56 + 아래 20 */
val BOTTOM_CTA_CONTENT_PADDING = 108.dp
