package com.estateslug.slug.ui.component.label

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.estateslug.slug.R
import com.estateslug.slug.ui.component.SlugText
import com.estateslug.slug.ui.component.image.ImageProcessor
import com.estateslug.slug.ui.component.image.ImageResource
import com.estateslug.slug.ui.theme.NeutralLight
import com.estateslug.slug.ui.theme.SlugTheme
import com.estateslug.slug.ui.theme.SlugTypographyStyle
import com.estateslug.slug.ui.theme.VerifiedGradientLower
import com.estateslug.slug.ui.theme.VerifiedGradientUpper

@Composable
fun SlugLabelLarge(
    uiModel: SlugLabelUiModel,
    modifier: Modifier = Modifier,
    frontSlot: @Composable RowScope.() -> Unit = { },
    backSlot: @Composable RowScope.() -> Unit = { },
) {
    SlugLabel(
        uiModel = uiModel,
        modifier = modifier,
        textStyle = SlugTypographyStyle.BodyMicroMedium,
        frontSlot = frontSlot,
        backSlot = backSlot,
    )
}

@Composable
fun VerifiedSlugLabelLarge(
    uiModel: SlugLabelUiModel,
    modifier: Modifier = Modifier,
    frontSlot: @Composable RowScope.() -> Unit = {
        ImageProcessor(
            modifier = Modifier.size(16.dp),
            imageResource = ImageResource.Id(R.drawable.verified_star_white_22_22)
        )
    },
    backSlot: @Composable RowScope.() -> Unit = { },
) {
    SlugLabel(
        uiModel = uiModel,
        modifier = modifier,
        textStyle = SlugTypographyStyle.BodyMicroMedium,
        frontSlot = frontSlot,
        backSlot = backSlot,
    )
}

@Composable
fun SlugLabelSmall(
    uiModel: SlugLabelUiModel,
    modifier: Modifier = Modifier,
    frontSlot: @Composable RowScope.() -> Unit = { },
    backSlot: @Composable RowScope.() -> Unit = { },
) {
    SlugLabel(
        uiModel = uiModel,
        modifier = modifier,
        textStyle = SlugTypographyStyle.CaptionLargeMedium,
        frontSlot = frontSlot,
        backSlot = backSlot,
    )
}


/**
 * 라벨의 높이는 내용이 정한다. 글자만 있으면 글자 높이(글꼴 크기 설정을 따름), 아이콘 슬롯이 있으면 아이콘(고정 dp)과 글자 중 큰 쪽이다.
 * 그래서 아이콘 있는 라벨과 없는 라벨을 한 줄에 놓으면 높이가 어긋난다(글꼴을 작게 쓸수록 커진다).
 * 한 줄에 섞어 놓는 쪽에서 `Row(Modifier.height(IntrinsicSize.Min))` + `modifier = Modifier.fillMaxHeight()`로 맞춘다.
 */
@Composable
private fun SlugLabel(
    uiModel: SlugLabelUiModel,
    textStyle: TextStyle,
    modifier: Modifier = Modifier,
    frontSlot: @Composable RowScope.() -> Unit = { },
    backSlot: @Composable RowScope.() -> Unit = { },
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .labelBackground(slugBackground = uiModel.labelStyle.resolveBackground())
            .padding(vertical = 3.dp, horizontal = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        frontSlot()
        Text(text = uiModel.text(), color = uiModel.labelStyle.resolveTextColor(), style = textStyle)
        backSlot()
    }
}

@Composable
private fun Modifier.labelBackground(slugBackground: SlugLabelBackground): Modifier {
    return when (val background = slugBackground) {
        is SlugLabelBackground.Solid ->
            background(color = background.getBackground())

        is SlugLabelBackground.Gradient ->
            background(brush = background.getBackground())
    }
}

/**
 * 라벨 색은 렌더 시점에 테마 토큰에서 해석한다. UI 모델(ViewModel)은 역할 객체만 들고 색을 들지 않는다.
 * [Dynamic]은 호출부가 색을 직접 정하는 예외이며 테마를 따르지 않는다.
 */
sealed class SlugLabelStyle {
    @Composable
    abstract fun resolveBackground(): SlugLabelBackground

    @Composable
    abstract fun resolveTextColor(): Color

    sealed class BuildingInfo : SlugLabelStyle() {
        /** 건물 유형: 주요색 연한 배경 + 주요색 글자. */
        data object BuildingType : BuildingInfo() {
            @Composable
            override fun resolveBackground() = SlugLabelBackground.Solid(SlugTheme.colors.primaryLight)

            @Composable
            override fun resolveTextColor() = SlugTheme.colors.primary
        }

        /** 유찰·매각완료 등 상태: 약한 중립 배경 + 보조 글자. */
        data object State : BuildingInfo() {
            @Composable
            override fun resolveBackground() = SlugLabelBackground.Solid(SlugTheme.colors.neutralWeak)

            @Composable
            override fun resolveTextColor() = SlugTheme.colors.neutralSubtler
        }

        /** 매각 임박(D-2 이내): 위험 연한 배경 + 위험 글자. */
        data object SaleImminent : BuildingInfo() {
            @Composable
            override fun resolveBackground() = SlugLabelBackground.Solid(SlugTheme.colors.criticalWeak)

            @Composable
            override fun resolveTextColor() = SlugTheme.colors.critical
        }
    }

    /** 임장크루 상태 라벨(Figma 1626:22156·1687:14056). */
    sealed class Crew : SlugLabelStyle() {
        /** 모집중: 주요색 연한 배경 + 주요색 글자(BuildingType과 같은 색). */
        data object Recruiting : Crew() {
            @Composable
            override fun resolveBackground() = SlugLabelBackground.Solid(SlugTheme.colors.primaryLight)

            @Composable
            override fun resolveTextColor() = SlugTheme.colors.primary
        }

        /** 모집예정·모집완료·모집취소·종료: 약한 중립 배경 + 본문 글자. State 라벨보다 글자가 진하다(시안 값). */
        data object Neutral : Crew() {
            @Composable
            override fun resolveBackground() = SlugLabelBackground.Solid(SlugTheme.colors.neutralWeak)

            @Composable
            override fun resolveTextColor() = SlugTheme.colors.neutral
        }

        /**
         * 성사 확정(정원의 50% 이상 모임): 주요색 채움 + [onPrimary] 글자. 시안에 라벨이 없어 새로 정했다.
         * 이 앱의 `positive`는 파랑이라 모집중(연한 주요색)과 구분되지 않아(다크에서는 같은 색), 같은 계열의 진한 채움으로 구분한다.
         */
        data object Success : Crew() {
            @Composable
            override fun resolveBackground() = SlugLabelBackground.Solid(SlugTheme.colors.primary)

            @Composable
            override fun resolveTextColor() = SlugTheme.colors.onPrimary
        }
    }

    /** 호출부가 색을 직접 정한다. 테마를 따르지 않으므로 테마 무관 색에만 쓴다. */
    data class Dynamic(
        val background: SlugLabelBackground,
        val textColor: Color
    ) : SlugLabelStyle() {
        @Composable
        override fun resolveBackground() = background

        @Composable
        override fun resolveTextColor() = textColor
    }

    sealed class GradientBackground : SlugLabelStyle() {
        data class Dynamic(
            val background: SlugLabelBackground.Gradient,
            val textColor: Color
        ) : GradientBackground() {
            @Composable
            override fun resolveBackground() = background

            @Composable
            override fun resolveTextColor() = textColor
        }

        /** 인증 라벨은 브랜드 그라디언트라 테마와 무관하게 고정한다(글자도 라이트 상수 NeutralLight 고정). */
        data object Verified : GradientBackground() {
            private val background = SlugLabelBackground.Gradient(
                color1 = VerifiedGradientUpper,
                color2 = VerifiedGradientLower
            )

            @Composable
            override fun resolveBackground() = background

            @Composable
            override fun resolveTextColor() = NeutralLight
        }
    }
}

sealed class SlugLabelBackground() {
    data class Solid(val color: Color) : SlugLabelBackground() {
        fun getBackground() = color
    }

    data class Gradient(val color1: Color, val color2: Color) : SlugLabelBackground() {
        fun getBackground(): Brush =
            Brush.linearGradient(
                listOf(color1, color2),
                start = Offset(0.0f, 0.0f),
                end = Offset.Infinite
            )
    }
}

data class SlugLabelUiModel(
    val labelStyle: SlugLabelStyle,
    val text: SlugText,
)


@Composable
@Preview
fun PreviewSlugLabel() {
    val text = SlugText.Text("아파트")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(
            SlugLabelStyle.BuildingInfo.BuildingType,
            SlugLabelStyle.GradientBackground.Verified
        ).forEach { it ->
            Column {
                SlugLabelLarge(uiModel = SlugLabelUiModel(labelStyle = it, text = text))
                Spacer(Modifier.height(8.dp))
                SlugLabelSmall(uiModel = SlugLabelUiModel(labelStyle = it, text = text))
            }
        }

        SlugLabelLarge(
            SlugLabelUiModel(labelStyle = SlugLabelStyle.GradientBackground.Verified, text = text),
            frontSlot = {
                ImageProcessor(
                    modifier = Modifier.size(16.dp),
                    imageResource = ImageResource.Id(R.drawable.verified_star_white_22_22)
                )
            },
            backSlot = {
                ImageProcessor(
                    modifier = Modifier.size(16.dp),
                    imageResource = ImageResource.Id(R.drawable.verified_star_white_22_22)
                )
            }
        )
        SlugLabelLarge(
            SlugLabelUiModel(
                labelStyle = SlugLabelStyle.GradientBackground.Verified,
                text = SlugText.Text("인증매물")
            ),
            frontSlot = {
                ImageProcessor(
                    modifier = Modifier.size(16.dp),
                    imageResource = ImageResource.Id(R.drawable.verified_star_white_22_22)
                )
            }
        )
    }
}