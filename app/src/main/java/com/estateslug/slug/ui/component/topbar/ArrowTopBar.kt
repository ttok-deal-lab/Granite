package com.estateslug.slug.ui.component.topbar

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.estateslug.slug.R
import com.estateslug.slug.ui.theme.SlugTheme
import com.estateslug.slug.ui.theme.SlugTypographyStyle
import com.estateslug.slug.util.blockingClickable

@Composable
fun ArrowTopBar(
    text: String = "",
    onBackClick: () -> Unit,
    /** 오른쪽 끝 동작(예: 임장보고서 상세의 [다운로드]). 없으면 비워 둔다 */
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(60.dp)
            .background(SlugTheme.colors.neutralInverted)
    ) {
        Row(
            Modifier
                .fillMaxHeight()
                .then(if (trailing != null) Modifier.weight(1f) else Modifier),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val minSizeModifier = Modifier
                .sizeIn(48.dp, minHeight = 48.dp)

            Box(
                modifier = minSizeModifier
                    .blockingClickable(onClick = onBackClick)
                    .padding(start = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    modifier = Modifier.sizeIn(28.dp, minHeight = 28.dp),
                    painter = painterResource(R.drawable.ic_arrow_left_28_28),
                    tint = SlugTheme.colors.neutral,
                    contentDescription = "ArrowBack 뒤로가기"// TODO : i18n
                )
            }
            if (trailing != null) {
                // 오른쪽 동작이 있으면 제목은 한 줄로 줄여 남은 폭만 쓴다 — 긴 제목(파일 이름)이 동작을 밀어내지 않게
                Text(
                    text = text,
                    modifier = Modifier.weight(1f, fill = false),
                    style = SlugTypographyStyle.BodyLargeBold,
                    color = SlugTheme.colors.neutral,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                Text(text = text, style = SlugTypographyStyle.BodyLargeBold, color = SlugTheme.colors.neutral)
            }
            Spacer(Modifier.width(10.dp))
        }
        if (trailing == null) {
            Spacer(Modifier.weight(1f))
        } else {
            Row(
                modifier = Modifier
                    .fillMaxHeight()
                    .padding(end = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                content = trailing,
            )
        }
    }
}

@Composable
@Preview
fun PreviewSettingTopBar() {
    val onBackClick: () -> Unit = {}
    SlugTheme {
        Surface {
            Column {
                ArrowTopBar(
                    text = "설정",
                    onBackClick = onBackClick,
                )
                ArrowTopBar(
                    onBackClick = onBackClick,
                )
            }
        }
    }
}