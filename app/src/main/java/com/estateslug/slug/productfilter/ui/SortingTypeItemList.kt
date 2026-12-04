package com.estateslug.slug.productfilter.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.estateslug.slug.R
import com.estateslug.slug.productfilter.SortingType
import com.estateslug.slug.ui.component.bottomsheet.BottomSheetHead
import com.estateslug.slug.ui.component.preview.LightDarkPreview
import com.estateslug.slug.ui.component.preview.SlugPreviewSurface
import com.estateslug.slug.ui.theme.SlugTheme
import com.estateslug.slug.ui.theme.SlugTypographyStyle
import com.estateslug.slug.util.blockingClickable


@Composable
fun SortingTypeItemList(
    lastSelected: SortingType,
    onClick: (SortingType) -> Unit
) {
    val itemList = SortingType.entries
    Column {
        BottomSheetHead(
            modifier = Modifier.padding(horizontal = 20.dp),
            string = stringResource(R.string.sorting_head)
        )
        itemList.forEach { type ->
            SortingTypeItem(
                type = type,
                lastSelectedType = lastSelected,
                onClick = onClick
            )
        }
    }
}

@Composable
fun SortingTypeItem(
    type: SortingType,
    lastSelectedType: SortingType,
    onClick: (SortingType) -> Unit
) {
    val isSelected = type == lastSelectedType
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressedBackgroundColor = SlugTheme.colors.surfaceInset
    val idleBackgroundColor = SlugTheme.colors.surfaceRaised
    val backGroundColor by
    remember(pressedBackgroundColor, idleBackgroundColor) {
        derivedStateOf { if (isPressed) pressedBackgroundColor else idleBackgroundColor }
    }

    Row(
        Modifier
            .blockingClickable(
                onClick = { onClick(type) },
                interactionSource = interactionSource,
            )
            .background(color = backGroundColor)
            .padding(vertical = 16.dp, horizontal = 20.dp),
    ) {
        Text(
            text = stringResource(type.localizedText),
            style = SlugTypographyStyle.BodyLargeMedium,
            color = SlugTheme.colors.neutral
        )
        Spacer(Modifier.weight(1f))
        if (isSelected)
            Icon(
                painterResource(R.drawable.ic_check_20_20),
                tint = SlugTheme.colors.primary,
                contentDescription = "선택됨"
            )
    }
}

@Composable
@LightDarkPreview
fun PreviewSortTypeItem() {
    SlugPreviewSurface {
        val type: SortingType = SortingType.NEWEST
        val onClick: (SortingType) -> Unit = {}
        SortingTypeItem(
            type = type,
            lastSelectedType = SortingType.NEWEST,
            onClick = onClick
        )
    }
}

@Composable
@LightDarkPreview
fun PreviewSortingTypeItemList() {
    SlugPreviewSurface {
        var lastSelected: SortingType by remember { mutableStateOf(SortingType.NEWEST) }
        val onClick: (SortingType) -> Unit = {
            lastSelected = it
        }
        SortingTypeItemList(
            lastSelected = lastSelected,
            onClick = onClick
        )
    }
}
