package com.estateslug.slug.productfilter.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.estateslug.slug.R
import com.estateslug.slug.productfilter.AuctionStatusFilterType
import com.estateslug.slug.productfilter.BuildingFilterType
import com.estateslug.slug.productfilter.FilterButtonState
import com.estateslug.slug.productfilter.FilterOption
import com.estateslug.slug.productfilter.Price
import com.estateslug.slug.productfilter.ToggleFilterType
import com.estateslug.slug.ui.component.image.ImageProcessor
import com.estateslug.slug.ui.component.image.ImageResource
import com.estateslug.slug.ui.component.preview.LightDarkPreview
import com.estateslug.slug.ui.component.preview.SlugPreviewSurface
import com.estateslug.slug.ui.component.skeleton.shimmerEffect
import com.estateslug.slug.ui.theme.SlugTheme
import com.estateslug.slug.ui.theme.SlugTypographyStyle
import com.estateslug.slug.util.blockingClickable
import com.estateslug.slug.util.formatProductCount

@Composable
fun ProductFilterBar(
    verifiedProductExist: Boolean,
    numberOfProduct: Long,
    sortTypeName: String,
    stateList: List<FilterButtonState>,
    onSortingClick: () -> Unit,
    onFilterClick: (FilterOption) -> Unit,
    isLoading: Boolean
) {
    Column(
        modifier = Modifier.fillMaxWidth()
    ) {
        FilterRow(
            stateList = stateList,
            onClick = onFilterClick
        )
        CountAndSort(
            numberOfProduct = numberOfProduct,
            sortTypeName = sortTypeName,
            onSortingClick = onSortingClick,
            isLoading = isLoading,
        )
        if (verifiedProductExist)
            VerifiedProductAnnounce()
    }
}

@Composable
fun FilterRow(stateList: List<FilterButtonState>, onClick: (FilterOption) -> Unit) {
    Row(
        Modifier
            .padding(vertical = 12.dp)
            .horizontalScroll(rememberScrollState())
    ) {
        Spacer(Modifier.width(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            stateList.forEach { state ->
                FilterButton(
                    onClick = { onClick(state.filterOption) },
                    state = state
                )
            }
        }
        Spacer(Modifier.width(20.dp))
    }
}

@Composable
fun CountAndSort(
    isLoading: Boolean,
    numberOfProduct: Long,
    sortTypeName: String,
    onSortingClick: () -> Unit
) {
    val formattedNumber = remember(numberOfProduct) { formatProductCount(numberOfProduct) }
    Row(
        modifier = Modifier
            .padding(horizontal = 20.dp)
            .sizeIn(minHeight = 42.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.animateContentSize(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "상품",
                style = SlugTypographyStyle.BodyMicroMedium,
                color = SlugTheme.colors.neutral
            )
            Spacer(modifier = Modifier.width(4.dp))
            if (isLoading)
                Box(
                    modifier = Modifier
                        .width(35.dp)
                        .height(15.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .shimmerEffect()
                )
            else
                Text(
                    formattedNumber,
                    style = SlugTypographyStyle.BodyMicroBold,
                    color = SlugTheme.colors.neutral
                )
        }
        Spacer(Modifier.weight(1f))
        Row(
            modifier = Modifier
                .blockingClickable(onClick = onSortingClick)
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                sortTypeName,
                style = SlugTypographyStyle.BodyMicroMedium,
                color = SlugTheme.colors.neutral
            )
            ImageProcessor(
                modifier = Modifier.size(22.dp),
                imageResource = ImageResource.Id(R.drawable.arrow_updown_16_16),
                tint = SlugTheme.colors.neutral // 자산 색 #353C3F = Neutral
            )
        }
    }
}

@Composable
fun VerifiedProductAnnounce() {
    Column(
        modifier = Modifier
            .background(color = SlugTheme.colors.neutralLight)
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ImageProcessor(
                modifier = Modifier.size(22.dp),
                imageResource = ImageResource.Id(R.drawable.verified_star_22_22)
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = "인증매물",
                style = SlugTypographyStyle.BodyMediumBold,
                color = SlugTheme.colors.primary
            )
            Text(
                text = "이란?",
                style = SlugTypographyStyle.BodyMediumBold,
                color = SlugTheme.colors.neutral
            )
        }
        Spacer(Modifier.height(4.dp))
        Row {
            Text(
                text = "감정평가서가 존재해 정확한 정보를 확인할 수 있어요.",
                style = SlugTypographyStyle.BodyMiniMedium,
                color = SlugTheme.colors.neutralSubtler
            )
        }
    }
}


@Composable
@LightDarkPreview
fun PreviewProductFilterBar() {
    SlugPreviewSurface {
        val stateList: List<FilterButtonState> = listOf(
            FilterButtonState(
                isFilterSelected = true,
                filterOption = ToggleFilterType.VERIFIED,
            ),
            FilterButtonState(
                isFilterSelected = true,
                filterOption = BuildingFilterType.APARTMENT,
            ),
            FilterButtonState(
                isFilterSelected = true,
                filterOption = AuctionStatusFilterType.NEW,
            ),
            FilterButtonState(
                isFilterSelected = true,
                filterOption = Price.Range(820_000_000, 820_000_000),
            ),
            FilterButtonState(
                isFilterSelected = true,
                filterOption = ToggleFilterType.FINISHED_PRODUCT,
            ),
        )

        val verifiedProductExist = true
        val numberOfProduct: Long = 13894
        val sortTypeName: String = "최신 등록순"
        val onSortingClick: () -> Unit = { }
        val onFilterClick: (FilterOption) -> Unit = { }
        ProductFilterBar(
            verifiedProductExist = verifiedProductExist,
            numberOfProduct = numberOfProduct,
            sortTypeName = sortTypeName,
            stateList = stateList,
            onSortingClick = onSortingClick,
            onFilterClick = onFilterClick,
            isLoading = true,
        )
    }
}

/** 값이 나온 뒤 · 기본 칩 · 매물 없음(배너 숨김) */
@LightDarkPreview
@Composable
private fun PreviewProductFilterBarLoaded() {
    SlugPreviewSurface {
        ProductFilterBar(
            verifiedProductExist = false,
            numberOfProduct = 0L,
            sortTypeName = "최신 등록 순",
            stateList = FilterButtonState.defaultStateList,
            onSortingClick = {},
            onFilterClick = {},
            isLoading = false,
        )
    }
}

/** 칩 줄 — 기본(아무것도 고르지 않음) */
@LightDarkPreview
@Composable
private fun PreviewFilterRowDefault() {
    SlugPreviewSurface {
        FilterRow(stateList = FilterButtonState.defaultStateList, onClick = {})
    }
}

/** 칩 줄 — 인증·건물 2개·경매·가격·낙찰을 모두 고름 */
@LightDarkPreview
@Composable
private fun PreviewFilterRowSelected() {
    SlugPreviewSurface {
        FilterRow(
            stateList = listOf(
                FilterButtonState(isFilterSelected = true, filterOption = ToggleFilterType.VERIFIED),
                FilterButtonState(
                    isFilterSelected = true,
                    filterOptions = listOf(BuildingFilterType.APARTMENT, BuildingFilterType.VILLA),
                ),
                FilterButtonState(isFilterSelected = true, filterOption = AuctionStatusFilterType.NEW),
                FilterButtonState(isFilterSelected = true, filterOption = Price.Above(50_000_000L)),
                FilterButtonState(isFilterSelected = true, filterOption = ToggleFilterType.FINISHED_PRODUCT),
            ),
            onClick = {},
        )
    }
}

/** 상품 수·정렬 줄 — 조회 중(자리표시) */
@LightDarkPreview
@Composable
private fun PreviewCountAndSortLoading() {
    SlugPreviewSurface {
        CountAndSort(isLoading = true, numberOfProduct = 0L, sortTypeName = "최신 등록 순", onSortingClick = {})
    }
}

/** 상품 수·정렬 줄 — 값(상한 표기 '9,999+') */
@LightDarkPreview
@Composable
private fun PreviewCountAndSortValue() {
    SlugPreviewSurface {
        CountAndSort(isLoading = false, numberOfProduct = 13_894L, sortTypeName = "가격 낮은 순", onSortingClick = {})
    }
}

/** 인증매물 안내 배너 */
@LightDarkPreview
@Composable
private fun PreviewVerifiedProductAnnounce() {
    SlugPreviewSurface {
        VerifiedProductAnnounce()
    }
}
