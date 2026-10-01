package com.estateslug.slug.crew.create

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.estateslug.slug.R
import com.estateslug.slug.crew.component.CrewFormField
import com.estateslug.slug.crew.component.CrewFormat
import com.estateslug.slug.crew.component.CrewPageScaffold
import com.estateslug.slug.crew.component.CrewSectionBand
import com.estateslug.slug.crew.component.CrewSelectBox
import com.estateslug.slug.domain.crew.CrewPolicy
import com.estateslug.slug.home.bottomsheet.BottomSheetHead
import com.estateslug.slug.ui.component.button.basic.BasicTextButton
import com.estateslug.slug.ui.component.calendar.CalendarSelection
import com.estateslug.slug.ui.component.calendar.SlugCalendar
import com.estateslug.slug.ui.theme.SlugTheme
import com.estateslug.slug.ui.theme.SlugTypographyStyle
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

/** 시작은 22시까지, 끝은 한 시간 뒤인 7시부터 23시까지 — 어느 시작을 골라도 더 늦은 끝을 고를 수 있다 */
private val START_HOURS = (6..22).toList()
private val END_HOURS = (7..23).toList()
private val MINUTES = listOf(0, 10, 20, 30, 40, 50)

/**
 * 임장 일시(외부 템플릿 1631:16476을 다시 그림): 날짜 선택 달력 → 10 띠 → 시간 선택(시작·끝나는 시간의 시·분 고르기 상자)
 * → 아래 선택 바(라벨 + 고른 값 + [선택하기]). 끝나는 시간은 서버 필수라 시안의 시간 줄을 한 번 더 두고 소제목을 붙였다.
 * [firstSelectableDate]부터 고를 수 있다 — 임장은 모집이 끝난 다음 날부터다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CrewMeetingDateScreen(
    initialDate: LocalDate?,
    initialStart: LocalTime?,
    initialEnd: LocalTime?,
    firstSelectableDate: LocalDate,
    onBack: () -> Unit,
    onConfirm: (date: LocalDate, start: LocalTime, end: LocalTime) -> Unit,
    today: LocalDate = LocalDate.now(),
) {
    var month by rememberSaveable { mutableStateOf(YearMonth.from(initialDate ?: firstSelectableDate)) }
    var date by rememberSaveable { mutableStateOf(initialDate) }
    var startHour by rememberSaveable { mutableStateOf(initialStart?.hour) }
    var startMinute by rememberSaveable { mutableStateOf(initialStart?.minute) }
    var endHour by rememberSaveable { mutableStateOf(initialEnd?.hour) }
    var endMinute by rememberSaveable { mutableStateOf(initialEnd?.minute) }
    var sheet by remember { mutableStateOf<TimeSheet?>(null) }
    val colors = SlugTheme.colors

    val chosenDate = date
    val start = timeOf(startHour, startMinute)
    val end = timeOf(endHour, endMinute)
    // 끝나는 시간은 시작보다 늦어야 한다(서버 규칙)
    val isTimeValid = start != null && end != null && end.isAfter(start)
    CrewPageScaffold(
        onBack = onBack,
        title = stringResource(R.string.crew_meeting_title),
        bottomBar = {
            SelectionBarLabel(
                label = stringResource(R.string.crew_meeting_bar_label),
                value = when {
                    chosenDate == null -> stringResource(R.string.crew_meeting_bar_empty)
                    !isTimeValid -> stringResource(
                        R.string.crew_meeting_bar_need_time,
                        CrewFormat.format(chosenDate, R.string.crew_pattern_date_with_day),
                    )
                    else -> meetingText(chosenDate, start, end).orEmpty()
                },
            )
            BasicTextButton(
                buttonText = stringResource(R.string.crew_picker_select),
                onButtonClick = {
                    if (chosenDate != null && start != null && end != null && isTimeValid) onConfirm(chosenDate, start, end)
                },
                isDisabled = chosenDate == null || !isTimeValid,
                fillWide = false,
            )
        },
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SectionTitle(stringResource(R.string.crew_meeting_date_section))
            SlugCalendar(
                month = month,
                onMonthChange = { month = it },
                selection = CalendarSelection.Single(chosenDate),
                onDateClick = { date = it },
                isSelectable = { !it.isBefore(firstSelectableDate) },
                today = today,
                canGoPrevious = month.isAfter(YearMonth.from(today)),
            )
            Text(
                text = stringResource(
                    R.string.crew_meeting_first_day_hint,
                    CrewFormat.format(firstSelectableDate, R.string.crew_pattern_date_with_day),
                ),
                style = SlugTypographyStyle.BodyMiniMedium,
                color = colors.neutralSubtler,
            )
        }
        CrewSectionBand()
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SectionTitle(stringResource(R.string.crew_meeting_time_section))
            TimeFields(
                label = stringResource(R.string.crew_meeting_start_time),
                hour = startHour,
                minute = startMinute,
                onHourClick = { sheet = TimeSheet.START_HOUR },
                onMinuteClick = { sheet = TimeSheet.START_MINUTE },
            )
            TimeFields(
                label = stringResource(R.string.crew_meeting_end_time),
                hour = endHour,
                minute = endMinute,
                onHourClick = { sheet = TimeSheet.END_HOUR },
                onMinuteClick = { sheet = TimeSheet.END_MINUTE },
            )
            if (start != null && end != null && !isTimeValid) {
                Text(
                    text = stringResource(R.string.crew_meeting_time_invalid),
                    style = SlugTypographyStyle.BodyMiniMedium,
                    color = colors.critical,
                )
            }
        }
    }

    sheet?.let { current ->
        ModalBottomSheet(
            onDismissRequest = { sheet = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            dragHandle = { Box(modifier = Modifier.height(32.dp)) },
        ) {
            BottomSheetHead(
                modifier = Modifier.padding(horizontal = 20.dp),
                string = stringResource(if (current.isHour) R.string.crew_meeting_hour else R.string.crew_meeting_minute),
            )
            val options = when (current) {
                TimeSheet.START_HOUR -> START_HOURS
                TimeSheet.END_HOUR -> END_HOURS
                TimeSheet.START_MINUTE, TimeSheet.END_MINUTE -> MINUTES
            }
            val selectedValue = when (current) {
                TimeSheet.START_HOUR -> startHour
                TimeSheet.START_MINUTE -> startMinute
                TimeSheet.END_HOUR -> endHour
                TimeSheet.END_MINUTE -> endMinute
            }
            LazyColumn(modifier = Modifier.padding(bottom = 24.dp)) {
                items(options) { value ->
                    TimeOptionRow(
                        text = stringResource(
                            if (current.isHour) R.string.crew_meeting_hour_value else R.string.crew_meeting_minute_value,
                            value,
                        ),
                        selected = value == selectedValue,
                        onClick = {
                            when (current) {
                                TimeSheet.START_HOUR -> startHour = value
                                TimeSheet.START_MINUTE -> startMinute = value
                                TimeSheet.END_HOUR -> endHour = value
                                TimeSheet.END_MINUTE -> endMinute = value
                            }
                            sheet = null
                        },
                    )
                }
            }
        }
    }
}

private enum class TimeSheet {
    START_HOUR, START_MINUTE, END_HOUR, END_MINUTE;

    val isHour: Boolean get() = this == START_HOUR || this == END_HOUR
}

private fun timeOf(hour: Int?, minute: Int?): LocalTime? =
    if (hour != null && minute != null) LocalTime.of(hour, minute) else null

/** 시작·끝나는 시간 한 줄: 소제목 + 시·분 고르기 상자 */
@Composable
private fun TimeFields(label: String, hour: Int?, minute: Int?, onHourClick: () -> Unit, onMinuteClick: () -> Unit) {
    CrewFormField(label = label, spacing = 8.dp) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CrewSelectBox(
                value = hour?.let { stringResource(R.string.crew_meeting_hour_value, it) },
                placeholder = stringResource(R.string.crew_meeting_hour),
                onClick = onHourClick,
                modifier = Modifier.weight(1f),
            )
            CrewSelectBox(
                value = minute?.let { stringResource(R.string.crew_meeting_minute_value, it) },
                placeholder = stringResource(R.string.crew_meeting_minute),
                onClick = onMinuteClick,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/**
 * 모집 마감일(외부 템플릿 1632:1559를 다시 그림): 날짜 하나를 고르는 달력 → 안내 띠(`surfaceSunken`) → 아래 선택 바.
 * 모집은 크루를 만들면 바로 시작해(서버 흐름) 마감일만 고른다 — 오늘로부터 3~29일 뒤, 임장 전날까지([CrewPolicy.recruitEndRange]).
 * 고를 날이 없으면(임장이 너무 가까우면) 빈 달력 대신 임장 일시를 옮기라고 안내한다.
 */
@Composable
fun CrewRecruitEndScreen(
    initialEnd: LocalDate?,
    meetingDate: LocalDate?,
    onBack: () -> Unit,
    onConfirm: (LocalDate) -> Unit,
    today: LocalDate = LocalDate.now(),
) {
    val range = CrewPolicy.recruitEndRange(today, meetingDate)
    // 날이 지나 범위를 벗어난 마감일은 고른 것으로 두지 않는다 — 그대로 확인해 폼이 다시 막히지 않게
    var end by rememberSaveable { mutableStateOf(initialEnd?.takeIf { range?.contains(it) == true }) }
    var month by rememberSaveable { mutableStateOf(YearMonth.from(end ?: range?.start ?: today)) }
    val chosen = end
    val colors = SlugTheme.colors

    CrewPageScaffold(
        onBack = onBack,
        title = stringResource(R.string.crew_recruit_end_title),
        bottomBar = {
            SelectionBarLabel(
                label = stringResource(R.string.crew_recruit_end_bar_label),
                value = if (chosen == null) {
                    stringResource(R.string.crew_recruit_end_bar_empty)
                } else {
                    CrewFormat.format(chosen, R.string.crew_pattern_date_with_day)
                },
            )
            BasicTextButton(
                buttonText = stringResource(R.string.crew_picker_confirm),
                onButtonClick = { if (chosen != null) onConfirm(chosen) },
                isDisabled = chosen == null,
                fillWide = false,
            )
        },
    ) {
        if (range == null) {
            Text(
                text = stringResource(
                    R.string.crew_recruit_end_unavailable,
                    CrewFormat.format(CrewPolicy.firstMeetingDate(today, null), R.string.crew_pattern_date_with_day),
                ),
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
                style = SlugTypographyStyle.BodyMediumMedium,
                color = colors.neutral,
            )
        } else {
            SlugCalendar(
                month = month,
                onMonthChange = { month = it },
                selection = CalendarSelection.Single(chosen),
                onDateClick = { end = it },
                isSelectable = { it in range },
                today = today,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
                canGoPrevious = month.isAfter(YearMonth.from(range.start)),
                canGoNext = month.isBefore(YearMonth.from(range.endInclusive)),
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surfaceSunken)
                .padding(horizontal = 20.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.crew_recruit_end_guide_title),
                modifier = Modifier.semantics { heading() },
                style = SlugTypographyStyle.BodySmallBold,
                color = colors.neutral,
            )
            listOf(
                stringResource(R.string.crew_recruit_end_guide_start),
                stringResource(R.string.crew_recruit_end_guide_range, CrewPolicy.RECRUIT_MIN_DAYS, CrewPolicy.RECRUIT_MAX_DAYS),
                stringResource(R.string.crew_recruit_end_guide_time),
                stringResource(R.string.crew_recruit_end_guide_success),
            ).forEach {
                Text(it, style = SlugTypographyStyle.BodySmallMedium, color = colors.neutral)
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        modifier = Modifier.semantics { heading() },
        style = SlugTypographyStyle.TitleMediumBold,
        color = SlugTheme.colors.neutral,
    )
}

/** 아래 선택 바 왼쪽: 라벨 15/20 Medium + 고른 값 16/22 Bold(시안 Booking 영역) */
@Composable
private fun RowScope.SelectionBarLabel(label: String, value: String) {
    Column(
        modifier = Modifier
            .weight(1f)
            .align(Alignment.CenterVertically),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(label, style = SlugTypographyStyle.BodySmallMedium, color = SlugTheme.colors.neutral)
        Text(value, style = SlugTypographyStyle.BodyMediumBold, color = SlugTheme.colors.neutral)
    }
}

@Composable
private fun TimeOptionRow(text: String, selected: Boolean, onClick: () -> Unit) {
    val colors = SlugTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, modifier = Modifier.weight(1f), style = SlugTypographyStyle.BodyLargeMedium, color = colors.neutral)
        if (selected) {
            Icon(
                painter = painterResource(R.drawable.ic_check_20_20),
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Preview(widthDp = 360, heightDp = 1100)
@Composable
private fun PreviewCrewMeetingDateScreen() {
    SlugTheme {
        val today = LocalDate.now()
        CrewMeetingDateScreen(
            initialDate = today.plusDays(10),
            initialStart = LocalTime.of(10, 0),
            initialEnd = LocalTime.of(12, 0),
            firstSelectableDate = CrewPolicy.firstMeetingDate(today, today.plusDays(7)),
            onBack = {},
            onConfirm = { _, _, _ -> },
            today = today,
        )
    }
}

@Preview(widthDp = 360, heightDp = 910)
@Composable
private fun PreviewCrewRecruitEndScreen() {
    SlugTheme {
        val today = LocalDate.now()
        CrewRecruitEndScreen(
            initialEnd = today.plusDays(7),
            meetingDate = today.plusDays(14),
            onBack = {},
            onConfirm = {},
            today = today,
        )
    }
}
