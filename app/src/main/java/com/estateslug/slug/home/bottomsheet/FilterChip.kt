package com.estateslug.slug.home.bottomsheet

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.estateslug.slug.ui.theme.SlugTheme
import com.estateslug.slug.ui.theme.SlugTypographyStyle
import com.estateslug.slug.util.blockingClickable

/**
 * @param compact 작은 크기(패딩 12/8, 14/18 Medium) — 임장크루 만들기의 분석 항목 칩(시안 1626:20321).
 * 기본값(패딩 14/10, 15/20)은 홈 필터 시트 그대로다
 */
@Composable
fun FilterChip(
    chipText: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val borderColor = if (isSelected) Color.Transparent else SlugTheme.colors.outlineVariant
    val shape = RoundedCornerShape(100.dp)
    val backgroundColor by animateColorAsState(
        if (isSelected) SlugTheme.colors.neutral else SlugTheme.colors.surfaceRaised,
        label = "color"
    )
    val textColor by animateColorAsState(
        if (isSelected) SlugTheme.colors.neutralInverted else SlugTheme.colors.neutral,
        label = "color"
    )

    Box(
        modifier = modifier
            .blockingClickable(onClick = onClick)
            // 색으로만 보이던 선택 상태를 화면 낭독기에도 알린다
            .semantics { selected = isSelected }
            .border(width = 1.dp, color = borderColor, shape = shape)
            .background(color = backgroundColor, shape = shape)
            .padding(
                vertical = if (compact) 8.dp else 10.dp,
                horizontal = if (compact) 12.dp else 14.dp,
            )
    ) {
        Text(
            text = chipText,
            color = textColor,
            style = if (compact) SlugTypographyStyle.BodyMiniMedium else SlugTypographyStyle.BodySmallMedium
        )
    }
}

@Composable
@Preview
fun PreviewFilterChip() {
    var isSelected by remember { mutableStateOf(false) }
    var isSelected2 by remember { mutableStateOf(true) }
    Surface(color = SlugTheme.colors.surfaceRaised) {
        Column(Modifier.padding(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            FilterChip("아파트", isSelected, { isSelected = !isSelected })
            FilterChip("아파트", isSelected2, { isSelected2 = !isSelected2 })
        }
    }
}