package com.estateslug.slug.ui.component.input

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.estateslug.slug.R
import com.estateslug.slug.ui.theme.SlugTheme
import com.estateslug.slug.ui.theme.SlugTypographyStyle
import com.estateslug.slug.util.noRippleClickable

/**
 * 한 줄 입력칸. Figma 확정 컴포넌트 Input/Default·Focus·Active-default의 세 상태를 한 부품으로 그린다
 * (명세: docs/design-system/imjang-crew-wireframe-design_26_09_29.md 공통 부품 절).
 *
 * - 빈 값: 바탕 `neutralLight`, 자리표시 `neutralSubtle`
 * - 입력 중(포커스): 바탕 `neutralWeak`, 커서 `primary`, 값이 있으면 오른쪽 지우기 버튼
 * - 입력 완료(포커스 없음): 바탕 `neutralLight`, 글자 `neutral`
 *
 * 시안은 입력 완료 상태의 모서리가 12, 나머지가 10으로 섞여 있어 한 줄 입력은 10으로 통일했다(디자인 확인 대상).
 * 값과 검증은 상위 화면이 가진다. 오류 상태는 시안에 없어 만들지 않았다.
 *
 * @param trailing 값 뒤에 붙는 단위·버튼(예: "원", [등록]). 지우기 버튼 앞에 놓인다
 */
@Composable
fun SlugTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    showClearButton: Boolean = true,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val colors = SlugTheme.colors
    val shape = RoundedCornerShape(SINGLE_LINE_RADIUS)

    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        enabled = enabled,
        singleLine = true,
        textStyle = SlugTypographyStyle.BodyMediumMedium.copy(
            color = if (enabled) colors.neutral else colors.neutralDisabled,
        ),
        cursorBrush = SolidColor(colors.primary),
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        visualTransformation = visualTransformation,
        interactionSource = interactionSource,
        decorationBox = { innerTextField ->
            Row(
                modifier = Modifier
                    .clip(shape)
                    .background(if (isFocused) colors.neutralWeak else colors.neutralLight)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = SlugTypographyStyle.BodyMediumMedium,
                            color = colors.neutralSubtle,
                            maxLines = 1,
                        )
                    }
                    innerTextField()
                }
                trailing?.invoke(this)
                if (showClearButton && isFocused && value.isNotEmpty() && enabled) {
                    Icon(
                        painter = painterResource(R.drawable.ic_delete_22_22),
                        contentDescription = stringResource(R.string.input_clear_description),
                        tint = colors.neutralSubtle,
                        modifier = Modifier
                            .size(22.dp)
                            .noRippleClickable(onClick = { onValueChange("") }),
                    )
                }
            }
        },
    )
}

/**
 * 여러 줄 입력칸(Figma Input/Text area). 바탕 `neutralLight`, 모서리 12, 패딩 16/12.
 * 소개·설명처럼 긴 글은 [minHeight] 238(시안 값), 댓글처럼 짧은 글은 한 줄 높이로 쓴다.
 */
@Composable
fun SlugTextArea(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    minHeight: Dp = TEXT_AREA_MIN_HEIGHT,
    enabled: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
) {
    val colors = SlugTheme.colors
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        enabled = enabled,
        textStyle = SlugTypographyStyle.BodyMediumMedium.copy(color = colors.neutral),
        cursorBrush = SolidColor(colors.primary),
        keyboardOptions = keyboardOptions,
        decorationBox = { innerTextField ->
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(TEXT_AREA_RADIUS))
                    .background(colors.neutralLight)
                    .heightIn(min = minHeight)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = SlugTypographyStyle.BodyMediumMedium,
                        color = colors.neutralSubtle,
                    )
                }
                innerTextField()
            }
        },
    )
}

val SINGLE_LINE_RADIUS = 10.dp
val TEXT_AREA_RADIUS = 12.dp
val TEXT_AREA_MIN_HEIGHT = 238.dp

@Preview(widthDp = 360)
@Composable
private fun PreviewSlugTextField() {
    SlugTheme {
        Surface(color = SlugTheme.colors.neutralInverted) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                var empty by remember { mutableStateOf("") }
                SlugTextField(value = empty, onValueChange = { empty = it }, placeholder = "세부 주소 입력")
                var filled by remember { mutableStateOf("20,000") }
                SlugTextField(
                    value = filled,
                    onValueChange = { filled = it },
                    placeholder = "참가비",
                    trailing = { Text("원", style = SlugTypographyStyle.BodyMediumMedium) },
                )
                var area by remember { mutableStateOf("") }
                SlugTextArea(value = area, onValueChange = { area = it }, placeholder = "글을 작성해주세요")
                SlugTextField(value = "비활성", onValueChange = {}, placeholder = "", enabled = false)
            }
        }
    }
}
