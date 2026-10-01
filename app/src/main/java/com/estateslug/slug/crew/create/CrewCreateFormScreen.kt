package com.estateslug.slug.crew.create

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.estateslug.slug.R
import com.estateslug.slug.crew.component.CrewEmptyText
import com.estateslug.slug.crew.component.CrewFormField
import com.estateslug.slug.crew.component.crewUnitSuffix
import com.estateslug.slug.crew.component.CrewFormat
import com.estateslug.slug.crew.component.CrewPageScaffold
import com.estateslug.slug.crew.component.CrewSelectBox
import com.estateslug.slug.crew.component.ThousandsSeparatorTransformation
import com.estateslug.slug.crew.component.labelRes
import com.estateslug.slug.data.crew.mock.MockCrewSeed
import com.estateslug.slug.domain.crew.Crew
import com.estateslug.slug.domain.crew.CrewAnalysisItem
import com.estateslug.slug.domain.crew.CrewEditScope
import com.estateslug.slug.domain.crew.CrewProperty
import com.estateslug.slug.domain.crew.CrewRegion
import com.estateslug.slug.home.bottomsheet.FilterChip
import com.estateslug.slug.home.bottomsheet.location.Location
import com.estateslug.slug.home.bottomsheet.location.LocationSelectorList
import com.estateslug.slug.ui.component.button.basic.BasicButtonSizeType
import com.estateslug.slug.ui.component.button.basic.BasicButtonStyle
import com.estateslug.slug.ui.component.button.basic.BasicTextButton
import com.estateslug.slug.ui.component.input.SlugTextArea
import com.estateslug.slug.ui.component.input.SlugTextField
import com.estateslug.slug.ui.theme.SlugTheme
import com.estateslug.slug.ui.theme.SlugTypographyStyle
import java.time.LocalDate
import java.time.LocalTime

/** 폼 화면의 사용자 동작 */
data class CrewCreateFormActions(
    val onBack: () -> Unit = {},
    val onTitleChange: (String) -> Unit = {},
    val onIntroductionChange: (String) -> Unit = {},
    val onOpenRegion: () -> Unit = {},
    val onDismissRegion: () -> Unit = {},
    val onRegionSelected: (Location.LocationMain, Location.LocationSub) -> Unit = { _, _ -> },
    val onOpenProperties: () -> Unit = {},
    val onOpenPlace: () -> Unit = {},
    val onPlaceDetailChange: (String) -> Unit = {},
    val onPlaceTextChange: (String) -> Unit = {},
    val onOpenMeeting: () -> Unit = {},
    val onOpenRecruitEnd: () -> Unit = {},
    val onCapacityChange: (String) -> Unit = {},
    val onFeeChange: (String) -> Unit = {},
    val onOperationNoticeChange: (String) -> Unit = {},
    val onToggleAnalysis: (CrewAnalysisItem) -> Unit = {},
    val onAnalysisNoteChange: (CrewAnalysisItem, String) -> Unit = { _, _ -> },
    val onSubmit: () -> Unit = {},
)

/**
 * 크루 만들기 폼(시안 1626:20321 현행안). 시안 필드의 순서·문구를 따르고 서버 규칙에 맞춰 바꿨다:
 * - 날짜 두 필드는 외부 부품(흰 바탕·테두리)이라 앱의 고르기 상자(`neutralLight`, 모서리 8)로 다시 그렸다
 * - 지역·모임장소·대상 매물을 고른 뒤에는 이전안(1632:1956)의 "값 + [변경]" 행을 쓴다
 * - 필수 라벨은 일반 라벨 + "*" `critical`로 통일했다
 * - 서버 필수인 대상 매물·끝나는 시간을 더하고, 모집기간은 마감일 하나로 바꿨다(모집은 만들면 바로 시작한다).
 *   운영 안내(선택)를 더했고, 분석할 내용은 저장소가 지원할 때만 보인다
 * - 모임장소는 서버가 글자로 받아 입력칸 하나로 받는다. 주소 검색을 지원하는 저장소(목)는 주소 고르기 + 세부 주소
 * - 모집을 시작한 뒤의 수정은 바꿀 수 있는 일시·장소·운영 안내만 보인다(서버 규칙)
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CrewCreateFormScreen(uiState: CrewCreateUiState, actions: CrewCreateFormActions) {
    val form = uiState.form
    val colors = SlugTheme.colors
    CrewPageScaffold(
        onBack = actions.onBack,
        title = if (uiState.isEdit) stringResource(R.string.crew_create_edit_title) else "",
        bottomBar = {
            BasicTextButton(
                modifier = Modifier.weight(1f),
                buttonText = stringResource(if (uiState.isEdit) R.string.crew_create_submit_edit else R.string.crew_create_submit),
                onButtonClick = actions.onSubmit,
                isDisabled = !uiState.canSubmit,
            )
        },
    ) {
        // 수정할 크루를 받는 동안은 비워 둔다 — 빈 칸을 잠깐 보였다 채우지 않게
        if (uiState.isLoading) return@CrewPageScaffold
        if (uiState.editScope == CrewEditScope.NONE) {
            CrewEmptyText(
                text = stringResource(R.string.crew_create_edit_unavailable),
                modifier = Modifier.padding(top = 16.dp),
            )
            return@CrewPageScaffold
        }
        val isFull = uiState.editScope == CrewEditScope.FULL
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            if (!isFull) {
                Text(
                    text = stringResource(R.string.crew_create_schedule_only_notice),
                    style = SlugTypographyStyle.BodyMiniMedium,
                    color = colors.neutralSubtler,
                )
            }
            if (isFull) {
                CrewFormField(label = stringResource(R.string.crew_create_title)) {
                    SlugTextField(
                        value = form.title,
                        onValueChange = actions.onTitleChange,
                        placeholder = stringResource(R.string.crew_create_title_placeholder),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    )
                }
                CrewFormField(label = stringResource(R.string.crew_create_intro)) {
                    SlugTextArea(
                        value = form.introduction,
                        onValueChange = actions.onIntroductionChange,
                        placeholder = stringResource(R.string.crew_create_intro_placeholder),
                    )
                }
                CrewFormField(label = stringResource(R.string.crew_create_region), required = true) {
                    ValueOrSelect(
                        value = form.region?.label,
                        selectText = stringResource(R.string.crew_create_region_select),
                        changeText = stringResource(R.string.crew_create_region_change),
                        onClick = actions.onOpenRegion,
                    )
                }
                CrewFormField(label = stringResource(R.string.crew_create_property), required = true) {
                    ValueOrSelect(
                        value = propertySummary(form.properties),
                        selectText = stringResource(R.string.crew_create_property_select),
                        changeText = stringResource(R.string.crew_create_property_change),
                        onClick = actions.onOpenProperties,
                    )
                }
            }
            PlaceField(form = form, placeSearch = uiState.features.placeSearch, actions = actions)
            CrewFormField(label = stringResource(R.string.crew_create_meeting), required = true, spacing = 6.dp) {
                CrewSelectBox(
                    value = meetingText(form.meetingDate, form.meetingTime, form.meetingEndTime),
                    placeholder = stringResource(R.string.crew_create_meeting_placeholder),
                    onClick = actions.onOpenMeeting,
                    iconRes = R.drawable.ic_calendar_20_20,
                )
                // 끝나는 시간이 없거나 시작보다 이르면(예전에 저장한 값) 다시 고르게 한다
                if (form.meetingAt != null && !form.isMeetingTimeValid) {
                    FieldError(stringResource(R.string.crew_create_meeting_end_needed))
                }
            }
            if (isFull) {
                CrewFormField(label = stringResource(R.string.crew_create_recruit_end), required = true, spacing = 6.dp) {
                    CrewSelectBox(
                        value = form.recruitEnd?.let { CrewFormat.format(it, R.string.crew_pattern_date_with_day) },
                        placeholder = stringResource(R.string.crew_create_recruit_end_placeholder),
                        onClick = actions.onOpenRecruitEnd,
                        iconRes = R.drawable.ic_calendar_20_20,
                    )
                    // 날이 지나 고를 수 있는 범위를 벗어났으면(되살린 입력·작성 중인 크루) 다시 고르게 한다
                    if (form.recruitEnd != null && !form.isRecruitEndValid(uiState.today)) {
                        FieldError(stringResource(R.string.crew_create_recruit_end_invalid))
                    }
                }
                CrewFormField(label = stringResource(R.string.crew_create_capacity), required = true) {
                    SlugTextField(
                        value = form.capacity,
                        onValueChange = actions.onCapacityChange,
                        placeholder = stringResource(R.string.crew_create_capacity_placeholder, Crew.MIN_CAPACITY, Crew.MAX_CAPACITY),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                        trailing = crewUnitSuffix(form.capacity, stringResource(R.string.crew_create_capacity_unit)),
                    )
                    if (form.capacity.isNotEmpty() && !form.isCapacityValid) {
                        FieldError(stringResource(R.string.crew_create_capacity_invalid, Crew.MIN_CAPACITY, Crew.MAX_CAPACITY))
                    }
                }
                CrewFormField(label = stringResource(R.string.crew_create_fee), required = true) {
                    SlugTextField(
                        value = form.fee,
                        onValueChange = actions.onFeeChange,
                        placeholder = stringResource(R.string.crew_create_fee_placeholder),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                        visualTransformation = ThousandsSeparatorTransformation,
                        trailing = crewUnitSuffix(form.fee, stringResource(R.string.crew_create_fee_unit)),
                    )
                }
            }
            CrewFormField(
                label = stringResource(R.string.crew_create_notice),
                helper = stringResource(R.string.crew_create_notice_helper),
            ) {
                SlugTextArea(
                    value = form.operationNotice,
                    onValueChange = actions.onOperationNoticeChange,
                    placeholder = stringResource(R.string.crew_create_notice_placeholder),
                    minHeight = NOTICE_MIN_HEIGHT,
                )
            }
            if (isFull && uiState.features.analysis) {
                CrewFormField(label = stringResource(R.string.crew_create_analysis)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CrewAnalysisItem.entries.forEach { item ->
                            FilterChip(
                                chipText = stringResource(item.labelRes()),
                                isSelected = item in form.analysisItems,
                                onClick = { actions.onToggleAnalysis(item) },
                                compact = true,
                            )
                        }
                    }
                }
                form.analysisItems.forEach { item ->
                    CrewFormField(label = stringResource(item.labelRes())) {
                        SlugTextArea(
                            value = form.analysisNotes[item].orEmpty(),
                            onValueChange = { actions.onAnalysisNoteChange(item, it) },
                            placeholder = stringResource(item.exampleRes()),
                        )
                    }
                }
            }
        }
    }

    if (uiState.showRegionSheet) {
        ModalBottomSheet(
            onDismissRequest = actions.onDismissRegion,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            dragHandle = { Box(modifier = Modifier.height(32.dp)) },
        ) {
            // 홈 필터의 지역 선택 목록을 그대로 쓴다(시안 1630:5541과 같은 두 열 구조)
            LocationSelectorList(
                lastSelectedMain = Location.LocationMain.SEOUL,
                lastSelectedSub = Location.getSubLocationDefault(Location.LocationMain.SEOUL),
                onLocationSelected = actions.onRegionSelected,
            )
        }
    }
}

/** 모임장소: 저장소가 주소 검색을 지원하면 주소 고르기 + 세부 주소, 아니면(서버) 글자 한 줄 */
@Composable
private fun PlaceField(form: CrewCreateForm, placeSearch: Boolean, actions: CrewCreateFormActions) {
    CrewFormField(label = stringResource(R.string.crew_create_place), required = true) {
        if (placeSearch) {
            ValueOrSelect(
                value = form.place?.roadAddress,
                selectText = stringResource(R.string.crew_create_place_select),
                changeText = stringResource(R.string.crew_create_place_change),
                onClick = actions.onOpenPlace,
            )
            SlugTextField(
                value = form.placeDetail,
                onValueChange = actions.onPlaceDetailChange,
                placeholder = stringResource(R.string.crew_create_place_detail_placeholder),
            )
        } else {
            SlugTextField(
                value = form.placeText,
                onValueChange = actions.onPlaceTextChange,
                placeholder = stringResource(R.string.crew_create_place_text_placeholder),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            )
        }
    }
}

/** 값이 없으면 [선택] 버튼, 있으면 값 + [변경] 버튼(Small · Fill Secondary) */
@Composable
private fun ValueOrSelect(value: String?, selectText: String, changeText: String, onClick: () -> Unit) {
    if (value == null) {
        BasicTextButton(
            buttonText = selectText,
            onButtonClick = onClick,
            buttonStyle = BasicButtonStyle.Fill.SECONDARY,
            sizeType = BasicButtonSizeType.SMALL,
            fillWide = false,
        )
        return
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = value,
            modifier = Modifier.weight(1f),
            style = SlugTypographyStyle.BodySmallMedium,
            color = SlugTheme.colors.neutral,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        BasicTextButton(
            buttonText = changeText,
            onButtonClick = onClick,
            buttonStyle = BasicButtonStyle.Fill.SECONDARY,
            sizeType = BasicButtonSizeType.SMALL,
            fillWide = false,
        )
    }
}

/** 입력 아래 오류 안내 14/18 Medium `critical` */
@Composable
private fun FieldError(text: String) {
    Text(text = text, style = SlugTypographyStyle.BodyMiniMedium, color = SlugTheme.colors.critical)
}

/** 대상 매물 요약: "1곳 · 이름" 또는 "3곳 · 첫 매물 이름 외 2곳". 고르지 않았으면 null */
@Composable
private fun propertySummary(properties: List<CrewProperty>): String? {
    val first = properties.firstOrNull() ?: return null
    return if (properties.size == 1) {
        stringResource(R.string.crew_create_property_value_one, first.name)
    } else {
        stringResource(R.string.crew_create_property_value_many, properties.size, first.name, properties.size - 1)
    }
}

/** 임장 일시 "yy.MM.dd(E) HH:mm~HH:mm". 끝나는 시간이 없으면 시작 시각까지만, 날짜·시작이 없으면 null */
@Composable
internal fun meetingText(date: LocalDate?, start: LocalTime?, end: LocalTime?): String? {
    if (date == null || start == null) return null
    val startText = CrewFormat.format(date.atTime(start), R.string.crew_pattern_meeting_with_day)
    if (end == null) return startText
    return stringResource(R.string.crew_create_meeting_value, startText, CrewFormat.format(end, R.string.crew_pattern_time))
}

private fun CrewAnalysisItem.exampleRes(): Int = when (this) {
    CrewAnalysisItem.COMMERCIAL -> R.string.crew_create_analysis_example_commercial
    CrewAnalysisItem.INFRA -> R.string.crew_create_analysis_example_infra
    CrewAnalysisItem.PRICE -> R.string.crew_create_analysis_example_price
    CrewAnalysisItem.SCHOOL -> R.string.crew_create_analysis_example_school
}

/** 지역 선택 결과를 크루 지역으로 바꾼다. 시·군·구 "전체"는 시·도 전체로 본다 */
fun crewRegionOf(main: Location.LocationMain, sub: Location.LocationSub): CrewRegion =
    CrewRegion(
        main = main.getShortLocationString(),
        sub = if ((sub as? Enum<*>)?.name == "ALL") "" else sub.getLocationString(),
    )

/** 운영 안내는 소개보다 짧아 입력칸을 낮게 둔다 */
private val NOTICE_MIN_HEIGHT = 120.dp

@Preview(widthDp = 375, heightDp = 1600)
@Composable
private fun PreviewCrewCreateFormScreen() {
    SlugTheme {
        val meeting = LocalDate.now().plusDays(14)
        CrewCreateFormScreen(
            uiState = CrewCreateUiState(
                form = CrewCreateForm(
                    title = "관악구 봉천동 재개발 임장",
                    region = CrewRegion("서울", "관악구"),
                    properties = MockCrewSeed.properties.take(3),
                    placeText = "서울대입구역 3번 출구 앞",
                    meetingDate = meeting,
                    meetingTime = LocalTime.of(10, 0),
                    meetingEndTime = LocalTime.of(12, 0),
                    recruitEnd = meeting.minusDays(3),
                    capacity = "10",
                    fee = "20000",
                ),
            ),
            actions = CrewCreateFormActions(),
        )
    }
}

@Preview(widthDp = 375, heightDp = 800)
@Composable
private fun PreviewCrewCreateFormScreenSchedule() {
    SlugTheme {
        val meeting = LocalDate.now().plusDays(14)
        CrewCreateFormScreen(
            uiState = CrewCreateUiState(
                form = CrewCreateForm(
                    placeText = "서울대입구역 3번 출구 앞",
                    meetingDate = meeting,
                    meetingTime = LocalTime.of(10, 0),
                    meetingEndTime = LocalTime.of(12, 0),
                ),
                isEdit = true,
                editScope = CrewEditScope.SCHEDULE,
            ),
            actions = CrewCreateFormActions(),
        )
    }
}
