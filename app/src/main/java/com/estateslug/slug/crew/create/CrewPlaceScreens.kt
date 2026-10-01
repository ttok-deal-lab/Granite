package com.estateslug.slug.crew.create

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.estateslug.slug.R
import com.estateslug.slug.crew.component.CrewEmptyText
import com.estateslug.slug.crew.component.CrewPageScaffold
import com.estateslug.slug.domain.crew.AddressResult
import com.estateslug.slug.ui.component.SlugText
import com.estateslug.slug.ui.component.button.basic.BasicTextButton
import com.estateslug.slug.ui.component.input.SlugTextField
import com.estateslug.slug.ui.component.label.SlugLabelSmall
import com.estateslug.slug.ui.component.label.SlugLabelStyle
import com.estateslug.slug.ui.component.label.SlugLabelUiModel
import com.estateslug.slug.ui.component.maps.SlugPickerMap
import com.estateslug.slug.ui.component.topbar.ArrowTopBar
import com.estateslug.slug.ui.theme.SlugTheme
import com.estateslug.slug.ui.theme.SlugTypographyStyle
import com.estateslug.slug.util.blockingClickable
import com.estateslug.slug.util.noRippleClickable

/**
 * 모임장소 주소 검색. 외부 템플릿(시안 1631:14624, 폭 360)을 앱 토큰으로 다시 그렸다:
 * 입력칸은 앱 입력칸(외곽선 대신 `neutralLight` 면), 검색 팁 띠는 `surfaceSunken`, 예시 글자는 `primary`.
 * 서버가 없어 mock 주소 목록에서만 찾는다.
 */
@Composable
fun CrewAddressSearchScreen(
    state: AddressSearchState,
    onBack: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onOpenMap: () -> Unit,
    onChoose: (AddressResult) -> Unit,
) {
    val colors = SlugTheme.colors
    CrewPageScaffold(onBack = onBack, title = stringResource(R.string.crew_address_title)) {
        Column(
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SlugTextField(
                value = state.query,
                onValueChange = onQueryChange,
                placeholder = stringResource(R.string.crew_address_placeholder),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch() }),
            )
            Row(
                modifier = Modifier
                    .align(Alignment.End)
                    .semantics { role = Role.Button }
                    .noRippleClickable(onClick = onOpenMap)
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_location_target_15_15),
                    contentDescription = null,
                    tint = colors.neutral,
                    modifier = Modifier.size(15.dp),
                )
                Text(stringResource(R.string.crew_address_map), style = SlugTypographyStyle.BodyMiniMedium, color = colors.neutral)
            }
        }
        when {
            !state.hasSearched || state.query.isBlank() -> SearchTips()
            state.results.isEmpty() -> CrewEmptyText(text = stringResource(R.string.crew_address_empty))
            else -> state.results.forEach { address -> AddressRow(address = address, onClick = { onChoose(address) }) }
        }
    }
}

@Composable
private fun SearchTips() {
    val colors = SlugTheme.colors
    val tips = listOf(
        R.string.crew_address_tip_road to R.string.crew_address_tip_road_example,
        R.string.crew_address_tip_jibun to R.string.crew_address_tip_jibun_example,
        R.string.crew_address_tip_building to R.string.crew_address_tip_building_example,
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surfaceSunken)
            .padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Text(stringResource(R.string.crew_address_tip_title), style = SlugTypographyStyle.BodySmallMedium, color = colors.neutral)
        tips.forEach { (title, example) ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(title), style = SlugTypographyStyle.BodySmallMedium, color = colors.neutral)
                Text(stringResource(example), style = SlugTypographyStyle.BodyMiniMedium, color = colors.primary)
            }
        }
        Text(stringResource(R.string.crew_address_mock_note), style = SlugTypographyStyle.BodyTinyMedium, color = colors.neutralSubtler)
    }
}

/** 검색 결과 한 줄: 도로명 16/22 Bold + "지번" 라벨과 지번 주소, 아래 선 `neutralWeak` */
@Composable
private fun AddressRow(address: AddressResult, onClick: () -> Unit) {
    val colors = SlugTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .blockingClickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(address.roadAddress, style = SlugTypographyStyle.BodyMediumBold, color = colors.neutral)
        JibunLine(address.jibunAddress)
    }
    Box(
        modifier = Modifier
            .padding(horizontal = 20.dp)
            .fillMaxWidth()
            .height(1.dp)
            .background(colors.neutralWeak),
    )
}

@Composable
private fun JibunLine(jibun: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        SlugLabelSmall(
            uiModel = SlugLabelUiModel(SlugLabelStyle.Crew.Neutral, SlugText.Id(R.string.crew_address_jibun_label)),
        )
        Text(jibun, style = SlugTypographyStyle.BodyMiniMedium, color = SlugTheme.colors.neutralSubtler)
    }
}

/**
 * 지도에서 위치 선택. 외부 템플릿(시안 1631:14712)을 앱 부품으로: 가운데 고정 핀 + 안내 알약(`inverseSurface`) +
 * 아래 주소 패널(`surfaceRaised`, 위 모서리 20) + [이 위치로 주소 선택]. 좌표→주소 변환은 mock이 가장 가까운 예시 주소를 준다.
 * 시안의 "서비스 가능 지역" 라벨과 내 위치 버튼은 판정 기준·위치 권한이 정해지지 않아 넣지 않았다.
 */
@Composable
fun CrewMapLocationScreen(
    state: MapPickState,
    onBack: () -> Unit,
    onEnter: () -> Unit,
    onMoveStart: () -> Unit,
    onMoveEnd: (Double, Double) -> Unit,
    onChoose: () -> Unit,
) {
    val colors = SlugTheme.colors
    // 한 번만 맞추는 판단은 ViewModel이 화면 항목 id로 한다(회전 때는 건너뛰고, 프로세스가 되살아나면 다시 맞춘다)
    LaunchedEffect(Unit) { onEnter() }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.neutralInverted),
    ) {
        ArrowTopBar(text = stringResource(R.string.crew_map_title), onBackClick = onBack)
        Box(modifier = Modifier.weight(1f)) {
            SlugPickerMap(
                latitude = state.latitude,
                longitude = state.longitude,
                onMoveStart = onMoveStart,
                onMoveEnd = onMoveEnd,
                modifier = Modifier.fillMaxSize(),
            )
            Text(
                text = stringResource(R.string.crew_map_hint),
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset(y = 36.dp)
                    .clip(RoundedCornerShape(100.dp))
                    .background(colors.inverseSurface)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                style = SlugTypographyStyle.BodyMiniMedium,
                color = colors.inverseOnSurface,
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                    .background(colors.surfaceRaised)
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val address = state.address
                    Text(
                        text = if (address == null || state.isLoading) stringResource(R.string.crew_map_loading) else address.roadAddress,
                        style = SlugTypographyStyle.TitleMediumBold,
                        color = if (address == null || state.isLoading) colors.neutralSubtle else colors.neutral,
                    )
                    if (address != null && !state.isLoading) JibunLine(address.jibunAddress)
                }
                BasicTextButton(
                    buttonText = stringResource(R.string.crew_map_select),
                    onButtonClick = onChoose,
                    isDisabled = state.address == null || state.isLoading,
                )
            }
        }
    }
}

@Preview(widthDp = 360, heightDp = 800)
@Composable
private fun PreviewCrewAddressSearchScreen() {
    SlugTheme {
        CrewAddressSearchScreen(
            state = AddressSearchState(),
            onBack = {}, onQueryChange = {}, onSearch = {}, onOpenMap = {}, onChoose = {},
        )
    }
}
