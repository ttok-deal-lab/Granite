package com.estateslug.slug.main

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.estateslug.slug.R
import com.estateslug.slug.crew.navigation.RouteCrewHome
import com.estateslug.slug.favorite.RouteFavorite
import com.estateslug.slug.home.navigation.RouteHome
import com.estateslug.slug.mypage.RouteMyPageHome
import com.estateslug.slug.ui.theme.SlugTheme
import com.estateslug.slug.ui.theme.SlugTypographyStyle

@Composable
fun MainBottomBar(
    selectedItem: BottomBarItemUiModel,
    onClick: (BottomBarItemUiModel) -> Unit
) {
    Row(
        modifier = Modifier
//            .navigationBarsPadding()
            .height(64.dp)
    ) {
        BottomBarItemUiModel.entries
            .forEach {
                MainBottomBarItem(
                    isSelected = selectedItem == it,
                    onClick = { onClick(it) },
                    bottomBarItemUiModel = it
                )
            }
    }
}

@Composable
private fun RowScope.MainBottomBarItem(
    isSelected: Boolean,
    bottomBarItemUiModel: BottomBarItemUiModel,
    onClick: () -> Unit
) {
    //fixed
    val size = 28.dp
    val selectedColor: Color = SlugTheme.colors.primary
    val unSelectedColor: Color = SlugTheme.colors.iconUnselected
    val color by animateColorAsState(
        if (isSelected) selectedColor else unSelectedColor,
        label = "color"
    )


    Column(
        modifier = Modifier
            .fillMaxHeight()
            .weight(1f)
            .selectable(
                selected = isSelected,
                indication = null,
                role = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = onClick,
            ),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        BottomIcon(
            size = size, color = color,
            bottomBarItemUiModel = bottomBarItemUiModel
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = stringResource(bottomBarItemUiModel.title),
            style = SlugTypographyStyle.BodyMicroMedium,
            color = color
        )
    }
}

// 분리 되어야 하거나 공통 컴포넌트화 시켜야 할때는 Sealed Class를 이용한 형태로 변경해야함
enum class BottomBarItemUiModel(
    @StringRes val title: Int,
    @DrawableRes val tintAbleResource: Int,
    @DrawableRes val backgroundResource: Int = tintAbleResource,
    @StringRes val iconDescription: Int,
    val route: Route,
) {
    HOME(
        title = R.string.home_bottom_nav_home_title,
        tintAbleResource = R.drawable.ic_home,
        iconDescription = R.string.home_bottom_nav_home_description,
        route = RouteHome,
    ),
    FAVORITES(
        title = R.string.home_bottom_nav_favorites_title,
        tintAbleResource = R.drawable.ic_heart,
        iconDescription = R.string.home_bottom_nav_favorites_description,
        route = RouteFavorite,
    ),

    CREW(
        title = R.string.home_bottom_nav_crew_title,
        tintAbleResource = R.drawable.ic_note_crew_front,
        backgroundResource = R.drawable.ic_note_crew_background,
        iconDescription = R.string.home_bottom_nav_crew_description,
        route = RouteCrewHome,
    ),
    MY_PAGE(
        title = R.string.home_bottom_nav_my_page_title,
        tintAbleResource = R.drawable.ic_person,
        iconDescription = R.string.home_bottom_nav_my_page_description,
        route = RouteMyPageHome,
    ),
    ;
}

@Composable
internal fun BottomIcon(size: Dp, color: Color, bottomBarItemUiModel: BottomBarItemUiModel) {
    with(bottomBarItemUiModel) {
        Box(modifier = Modifier.size(size)) {
            if (backgroundResource != tintAbleResource)
                // 두 겹 아이콘(임장크루)의 바탕 판 — 고정색(#F1F4F6)이면 다크에서 밝은 판으로 튀어서 토큰으로 칠한다
                Icon(
                    painter = painterResource(backgroundResource),
                    tint = SlugTheme.colors.neutralWeak,
                    contentDescription = null
                )
            Icon(
                painter = painterResource(tintAbleResource),
                tint = color,
                contentDescription = stringResource(iconDescription)
            )
        }
    }

}

@Composable
@Preview(device = Devices.PIXEL_7_PRO)
fun PreviewMainBottomBarItem() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(62.dp)
    ) {
        MainBottomBarItem(
            isSelected = true,
            bottomBarItemUiModel = BottomBarItemUiModel.HOME,
            onClick = {}
        )
    }
}

@Composable
@Preview
fun PreviewMainBottomBar() {
    var selectedItem: BottomBarItemUiModel by remember { mutableStateOf(BottomBarItemUiModel.HOME) }
    val onClick: (BottomBarItemUiModel) -> Unit = {
        selectedItem = it
    }
    MainBottomBar(selectedItem = selectedItem, onClick = onClick)
}
