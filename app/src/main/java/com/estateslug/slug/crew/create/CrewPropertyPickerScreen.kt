package com.estateslug.slug.crew.create

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.estateslug.slug.R
import com.estateslug.slug.crew.component.CrewEmptyText
import com.estateslug.slug.crew.component.CrewPageScaffold
import com.estateslug.slug.data.crew.mock.MockCrewSeed
import com.estateslug.slug.domain.crew.Crew
import com.estateslug.slug.domain.crew.CrewProperty
import com.estateslug.slug.ui.component.button.BOTTOM_CTA_CONTENT_PADDING
import com.estateslug.slug.ui.component.button.basic.BasicButtonSizeType
import com.estateslug.slug.ui.component.button.basic.BasicButtonStyle
import com.estateslug.slug.ui.component.button.basic.BasicTextButton
import com.estateslug.slug.ui.theme.SlugTheme
import com.estateslug.slug.ui.theme.SlugTypographyStyle

/**
 * 대상 매물 고르기. 시안이 없어 크루 폼 부품으로 디자인했다: 도움말 → 매물 행 목록 → 아래 [선택 완료 (n)].
 * 관심 매물 중에서 방문할 매물을 누른 순서대로 1~10곳 고른다(서버 규칙) — 고른 행 오른쪽 `primary` 원에 방문 순서를 보이고,
 * 10곳을 고르면 나머지 행은 누를 수 없다.
 *
 * 고른 매물이 관심 목록에서 빠졌어도 선택을 지우지 않는다 — 목록 위에 따로 보여 그대로 두거나 뺄 수 있게 한다.
 * 선택은 이 화면 안에만 두고(회전해도 남는다) [선택 완료]를 누를 때 폼에 넣는다. 뒤로 가면 폼은 그대로다.
 */
@Composable
fun CrewPropertyPickerScreen(
    state: PropertyPickerState,
    initialSelection: List<CrewProperty>,
    onEnter: () -> Unit,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onConfirm: (List<CrewProperty>) -> Unit,
) {
    // 다시 받을지는 ViewModel이 화면 항목 id로 정한다(회전 때는 건너뛰고, 새로 들어오면 다시 받는다)
    LaunchedEffect(Unit) { onEnter() }
    var selectedIds by rememberSaveable { mutableStateOf(initialSelection.map { it.id }) }
    val favoriteIds = state.favorites.map { it.id }.toSet()
    val missing = initialSelection.filter { it.id !in favoriteIds }
    // 관심 목록의 이름·주소가 더 새로우므로 뒤에 둬 덮어쓴다
    val known = (initialSelection + state.favorites).associateBy { it.id }
    val isFull = selectedIds.size >= Crew.MAX_PROPERTIES
    val toggle: (String) -> Unit = { id ->
        selectedIds = when {
            id in selectedIds -> selectedIds - id
            selectedIds.size >= Crew.MAX_PROPERTIES -> selectedIds
            else -> selectedIds + id
        }
    }

    CrewPageScaffold(
        onBack = onBack,
        title = stringResource(R.string.crew_property_picker_title),
        scrollable = false,
        bottomBar = {
            BasicTextButton(
                modifier = Modifier.weight(1f),
                buttonText = stringResource(R.string.crew_property_picker_confirm, selectedIds.size),
                onButtonClick = { onConfirm(selectedIds.mapNotNull { known[it] }) },
                isDisabled = selectedIds.isEmpty(),
            )
        },
    ) {
        when {
            state.isLoaded -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = BOTTOM_CTA_CONTENT_PADDING),
            ) {
                item(key = "helper") {
                    Text(
                        text = stringResource(R.string.crew_property_picker_helper, Crew.MAX_PROPERTIES),
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                        style = SlugTypographyStyle.BodySmallMedium,
                        color = SlugTheme.colors.neutralSubtler,
                    )
                }
                if (missing.isNotEmpty()) {
                    item(key = "missing-caption") {
                        Text(
                            text = stringResource(R.string.crew_property_picker_missing_caption),
                            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp),
                            style = SlugTypographyStyle.BodyMiniBold,
                            color = SlugTheme.colors.neutralSubtler,
                        )
                    }
                    items(missing, key = { "missing-${it.id}" }) { property ->
                        PropertyRow(property, orderOf(selectedIds, property.id), isFull, onToggle = { toggle(property.id) })
                    }
                }
                if (state.favorites.isEmpty()) {
                    item(key = "empty") { EmptyFavorites() }
                } else {
                    items(state.favorites, key = { "favorite-${it.id}" }) { property ->
                        PropertyRow(property, orderOf(selectedIds, property.id), isFull, onToggle = { toggle(property.id) })
                    }
                }
            }

            state.hasError -> LoadError(onRetry = onRetry)
            else -> CrewEmptyText(
                text = stringResource(R.string.crew_property_picker_loading),
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}

/** 고른 순서(1부터). 고르지 않았으면 null */
private fun orderOf(selectedIds: List<String>, id: String): Int? =
    selectedIds.indexOf(id).takeIf { it >= 0 }?.plus(1)

/**
 * 매물 한 줄(패딩 20/16): 이름 16/22 Bold + 주소 14/18 Medium `neutralSubtler`, 오른쪽 순서 표시, 아래 선 `neutralWeak`.
 * 체크박스처럼 읽히고, 고른 행은 "체크됨" 대신 방문 순서를 읽는다. 다 고른 뒤 고르지 않은 행은 흐리게 막는다.
 */
@Composable
private fun PropertyRow(property: CrewProperty, order: Int?, isFull: Boolean, onToggle: () -> Unit) {
    val colors = SlugTheme.colors
    val enabled = order != null || !isFull
    val orderState = order?.let { stringResource(R.string.crew_property_picker_order_state, it) }
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(value = order != null, enabled = enabled, role = Role.Checkbox, onValueChange = { onToggle() })
                .semantics { if (orderState != null) stateDescription = orderState }
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = property.name,
                    style = SlugTypographyStyle.BodyMediumBold,
                    color = if (enabled) colors.neutral else colors.neutralDisabled,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                // 서버는 건물 이름이 없으면 주소를 이름으로 준다 — 같은 글을 두 번 보이지 않는다
                if (property.address.isNotBlank() && property.address != property.name) {
                    Text(
                        text = property.address,
                        style = SlugTypographyStyle.BodyMiniMedium,
                        color = if (enabled) colors.neutralSubtler else colors.neutralDisabled,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            OrderMark(order = order, enabled = enabled)
        }
        Box(
            modifier = Modifier
                .padding(horizontal = 20.dp)
                .fillMaxWidth()
                .height(1.dp)
                .background(colors.neutralWeak),
        )
    }
}

/** 순서 표시 원 24: 고르면 `primary` 바탕에 번호(`onPrimary`), 안 고르면 테두리만. 번호는 행의 상태로 읽혀 따로 읽지 않는다 */
@Composable
private fun OrderMark(order: Int?, enabled: Boolean) {
    val colors = SlugTheme.colors
    Box(
        modifier = Modifier
            .size(24.dp)
            .clip(CircleShape)
            .then(
                if (order != null) {
                    Modifier.background(colors.primary)
                } else {
                    Modifier.border(1.dp, if (enabled) colors.outlineVariant else colors.neutralWeak, CircleShape)
                }
            )
            .clearAndSetSemantics { },
        contentAlignment = Alignment.Center,
    ) {
        if (order != null) {
            Text(order.toString(), style = SlugTypographyStyle.BodyMiniBold, color = colors.onPrimary)
        }
    }
}

@Composable
private fun EmptyFavorites() {
    val colors = SlugTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.crew_property_picker_empty_title),
            modifier = Modifier.semantics { heading() },
            style = SlugTypographyStyle.BodyMediumBold,
            color = colors.neutral,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(R.string.crew_property_picker_empty_description),
            style = SlugTypographyStyle.BodySmallMedium,
            color = colors.neutralSubtler,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun LoadError(onRetry: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(R.string.crew_property_picker_error),
            style = SlugTypographyStyle.BodyMediumMedium,
            color = SlugTheme.colors.neutralSubtler,
            textAlign = TextAlign.Center,
        )
        BasicTextButton(
            buttonText = stringResource(R.string.retry),
            onButtonClick = onRetry,
            buttonStyle = BasicButtonStyle.Fill.SECONDARY,
            sizeType = BasicButtonSizeType.SMALL,
            fillWide = false,
        )
    }
}

@Preview(widthDp = 360, heightDp = 800)
@Composable
private fun PreviewCrewPropertyPickerScreen() {
    SlugTheme {
        val favorites = MockCrewSeed.properties
        CrewPropertyPickerScreen(
            state = PropertyPickerState(favorites = favorites.drop(1), isLoaded = true),
            // 첫 매물은 관심 목록에서 빠졌지만 고른 상태
            initialSelection = listOf(favorites[2], favorites[0]),
            onEnter = {},
            onBack = {},
            onRetry = {},
            onConfirm = {},
        )
    }
}
