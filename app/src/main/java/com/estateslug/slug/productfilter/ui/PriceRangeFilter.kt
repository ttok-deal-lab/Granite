package com.estateslug.slug.productfilter.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.estateslug.slug.R
import com.estateslug.slug.productfilter.Price
import com.estateslug.slug.productfilter.PriceFilterSpec
import com.estateslug.slug.productfilter.isWholeRange
import com.estateslug.slug.productfilter.priceFromSliderValues
import com.estateslug.slug.productfilter.priceToSliderRatio
import com.estateslug.slug.productfilter.sliderRatioToPrice
import com.estateslug.slug.ui.component.bottomsheet.BottomSheetHead
import com.estateslug.slug.ui.component.button.basic.BasicButton
import com.estateslug.slug.ui.component.button.basic.BasicButtonSizeType
import com.estateslug.slug.ui.component.button.basic.BasicButtonStyle
import com.estateslug.slug.ui.component.preview.LightDarkPreview
import com.estateslug.slug.ui.component.preview.SlugPreviewSurface
import com.estateslug.slug.ui.component.slider.SlugRangeSlider
import com.estateslug.slug.ui.theme.SlugTheme
import com.estateslug.slug.ui.theme.SlugTypographyStyle
import com.estateslug.slug.util.formatProductCount
import com.estateslug.slug.util.numberToCurrency

@Composable
fun <T : Price> PriceRangeFilter(
    valueOfItem: Long,
    minValue: Long,
    maxValue: Long,
    price: T,
    onRangeChanged: (Pair<Long, Long>) -> Unit,
    onConfirmClicked: () -> Unit,
    isLoading: Boolean = false,
) {
    val endString = "${numberToCurrency(maxValue)} 이상"//TODO i18n
    val startString = "${numberToCurrency(minValue)}"//TODO i18n
    val buttonText = stringResource(R.string.product_filter_show_count, formatProductCount(valueOfItem))

    val rangeString =
        if (price.isWholeRange(minValue, maxValue)) stringResource(R.string.filter_price_all)
        else price.getDisplayText()


    // 슬라이더에 넘기는 segments와 금액 계산의 구간 수는 같은 값에서 나와야 한다(멈춤 지점 = segments + 2곳)
    val sliderSegments = PriceFilterSpec.SLIDER_SEGMENTS
    val sliderSteps = sliderSegments + 1

    fun percentageToValue(percentage: (Pair<Float, Float>)): Unit {
        val changed: Pair<Long, Long> =
            Pair(
                sliderRatioToPrice(percentage.first, minValue, maxValue, sliderSteps),
                sliderRatioToPrice(percentage.second, minValue, maxValue, sliderSteps),
            )
        onRangeChanged(changed)
    }

    val startValue = priceToSliderRatio(
        when (price) {
            is Price.Range -> price.start
            is Price.Above -> price.value
            is Price.Below -> minValue
            else -> minValue
        },
        minValue,
        maxValue,
    )

    val endValue = priceToSliderRatio(
        when (price) {
            is Price.Range -> price.end
            is Price.Below -> price.value
            is Price.Above -> maxValue
            else -> maxValue
        },
        minValue,
        maxValue,
    )
    val elementDefaultModifier = Modifier.padding(horizontal = 20.dp)
    Column {
        BottomSheetHead(
            modifier = elementDefaultModifier,
            string = stringResource(R.string.filter_price)
        )
        Spacer(modifier = Modifier.height(1.dp).background(SlugTheme.colors.surfaceInset).fillMaxWidth())
        Spacer(modifier = elementDefaultModifier.height(16.dp))
        Text(
            modifier = elementDefaultModifier,
            text = rangeString,
            style = SlugTypographyStyle.BodyLargeMedium
        )
        Spacer(modifier = elementDefaultModifier.height(12.dp))
        SlugRangeSlider(
            modifier = elementDefaultModifier,
            segments = sliderSegments,
            startValue = startValue,
            endValue = endValue,
            onRangeChanged = ::percentageToValue,

            )
        Spacer(Modifier.height(16.dp))
        Row(
            modifier = elementDefaultModifier
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = startString,
                style = SlugTypographyStyle.BodyTinyMedium,
                color = SlugTheme.colors.neutralSubtler
            )
            Text(
                text = endString,
                style = SlugTypographyStyle.BodyTinyMedium,
                color = SlugTheme.colors.neutralSubtler
            )
        }
        Box(Modifier.padding(vertical = 16.dp)) {
            BasicButton(
                modifier = elementDefaultModifier,
                buttonStyle = BasicButtonStyle.Fill.PRIMARY,
                sizeType = BasicButtonSizeType.LARGE,
                onButtonClick = onConfirmClicked,
                content = { currentSize, currentColor ->
                    Row(
                        modifier = Modifier.absoluteOffset(x = if (isLoading) (-12).dp else 0.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = currentColor.text
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text(
                            text = buttonText,
                            style = currentSize.textStyle,
                            color = currentColor.text
                        )
                    }
                }
            )
        }
    }
}


@LightDarkPreview
@Composable
fun PreviewPriceRangeFilter() {

    val valueOfItem = 1_200L
    val minValue = 0L
    val maxValue = 2_000_000_000L
    var price: Price by remember {
        mutableStateOf(Price.Range(start = minValue, end = maxValue) as Price)
    }

    //preview만을 위한 것 price는 viewmodel에서 관리해줌.
    fun onRangeChanged(value: Pair<Long, Long>) {
        price = priceFromSliderValues(value, minValue, maxValue)
    }

    SlugTheme {
        Surface {
            PriceRangeFilter(
                valueOfItem = valueOfItem,
                minValue = minValue,
                maxValue = maxValue,
                price = price,
                onRangeChanged = ::onRangeChanged,
                onConfirmClicked = { }
            )
        }
    }
}

/** 임시 개수 조회 중 — 버튼에 스피너 */
@LightDarkPreview
@Composable
private fun PreviewPriceRangeFilterLoading() {
    SlugPreviewSurface {
        PriceRangeFilter(
            valueOfItem = 1_234L,
            minValue = PriceFilterSpec.MIN_PRICE,
            maxValue = PriceFilterSpec.MAX_PRICE,
            price = Price.Range(30_000_000L, 120_000_000L),
            onRangeChanged = {},
            onConfirmClicked = {},
            isLoading = true,
        )
    }
}
