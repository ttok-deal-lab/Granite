package com.estateslug.slug.ui.component.preview

import android.content.res.Configuration
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.estateslug.slug.ui.theme.SlugTheme

/** 라이트·다크 두 장을 한 번에 그리는 Preview. 본문은 [SlugPreviewSurface]로 감싸야 다크가 적용된다 */
@Preview(name = "라이트", showBackground = true)
@Preview(name = "다크", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES or Configuration.UI_MODE_TYPE_NORMAL)
annotation class LightDarkPreview

/** Preview 바탕 — 앱 테마(Preview의 uiMode로 라이트·다크를 고른다)와 그 바탕색 Surface */
@Composable
fun SlugPreviewSurface(content: @Composable () -> Unit) {
    SlugTheme {
        Surface(content = content)
    }
}
