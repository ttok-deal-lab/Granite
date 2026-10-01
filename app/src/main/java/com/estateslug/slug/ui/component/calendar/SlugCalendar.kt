package com.estateslug.slug.ui.component.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.estateslug.slug.R
import com.estateslug.slug.ui.theme.SlugTheme
import com.estateslug.slug.ui.theme.SlugTypographyStyle
import com.estateslug.slug.util.noRippleClickable
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

/** 달력 선택 값. 선택 규칙(어떤 날을 고를 수 있는지)은 화면이 [SlugCalendar]의 isSelectable로 정한다 */
sealed interface CalendarSelection {
    data class Single(val date: LocalDate?) : CalendarSelection

    data class Range(val start: LocalDate?, val end: LocalDate?) : CalendarSelection {
        /** 시작만 고른 상태면 끝을 정하고, 이미 끝까지 골랐거나 시작보다 앞을 누르면 새로 시작한다 */
        fun select(date: LocalDate): Range = when {
            start == null || end != null || date.isBefore(start) -> Range(date, null)
            else -> Range(start, date)
        }
    }
}

/**
 * 월 달력. 외부 템플릿 시안(모집기간 1632:1559, 임장날짜 1631:16476)의 구조를 앱 토큰으로 다시 그렸다.
 * - 요일: 일 `critical`, 토 `primary`, 나머지 `neutral`
 * - 고를 수 없는 날: `neutralDisabled`, 오늘: 숫자 아래 점 4
 * - 기간 선택: 시작~끝을 줄마다 이어지는 알약 모양 `primary`, 글자 `onPrimary`
 * 시안은 날짜 글자가 17과 16으로 섞여 있어 17/24로 통일했다.
 */
@Composable
fun SlugCalendar(
    month: YearMonth,
    onMonthChange: (YearMonth) -> Unit,
    selection: CalendarSelection,
    onDateClick: (LocalDate) -> Unit,
    isSelectable: (LocalDate) -> Boolean,
    today: LocalDate,
    modifier: Modifier = Modifier,
    canGoPrevious: Boolean = true,
    canGoNext: Boolean = true,
) {
    val colors = SlugTheme.colors
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            MonthArrow(
                isNext = false,
                enabled = canGoPrevious,
                onClick = { onMonthChange(month.minusMonths(1)) },
            )
            Text(
                text = stringResource(R.string.calendar_month_format, month.year, month.monthValue),
                style = SlugTypographyStyle.TitleLargeBold,
                color = colors.neutral,
            )
            MonthArrow(
                isNext = true,
                enabled = canGoNext,
                onClick = { onMonthChange(month.plusMonths(1)) },
            )
        }
        Column(modifier = Modifier.fillMaxWidth()) {
            val weekdays = stringArrayResource(R.array.calendar_weekdays)
            Row(modifier = Modifier.fillMaxWidth()) {
                weekdays.forEachIndexed { index, label ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(CELL_HEIGHT),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            style = SlugTypographyStyle.BodyLargeRegular,
                            color = when (index) {
                                0 -> colors.critical
                                6 -> colors.primary
                                else -> colors.neutral
                            },
                        )
                    }
                }
            }
            val first = month.atDay(1)
            val offset = first.dayOfWeek.value % 7 // 일요일 시작
            val length = month.lengthOfMonth()
            val rows = (offset + length + 6) / 7
            for (row in 0 until rows) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    for (column in 0 until 7) {
                        val day = row * 7 + column - offset + 1
                        if (day in 1..length) {
                            val date = month.atDay(day)
                            DayCell(
                                date = date,
                                selection = selection,
                                isSelectable = isSelectable(date),
                                isToday = date == today,
                                isRowStart = column == 0 || day == 1,
                                isRowEnd = column == 6 || day == length,
                                onClick = { onDateClick(date) },
                            )
                        } else {
                            Spacer(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(CELL_HEIGHT),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.DayCell(
    date: LocalDate,
    selection: CalendarSelection,
    isSelectable: Boolean,
    isToday: Boolean,
    isRowStart: Boolean,
    isRowEnd: Boolean,
    onClick: () -> Unit,
) {
    val colors = SlugTheme.colors
    val (start, end) = when (selection) {
        is CalendarSelection.Single -> selection.date to selection.date
        is CalendarSelection.Range -> selection.start to selection.end
    }
    val isStart = date == start
    val isEnd = date == end
    val inRange = start != null && end != null && !date.isBefore(start) && !date.isAfter(end)
    val isHighlighted = inRange || isStart
    val pillShape = RoundedCornerShape(
        topStartPercent = if (isStart || isRowStart) 50 else 0,
        bottomStartPercent = if (isStart || isRowStart) 50 else 0,
        topEndPercent = if (isEnd || isRowEnd || end == null) 50 else 0,
        bottomEndPercent = if (isEnd || isRowEnd || end == null) 50 else 0,
    )
    val textColor = when {
        isHighlighted -> colors.onPrimary
        !isSelectable -> colors.neutralDisabled
        else -> colors.neutral
    }
    // 숫자만 읽히지 않게 달·요일까지 알려 준다. 선택·사용 불가 상태는 selectable이 덧붙인다
    val dayPattern = stringResource(R.string.calendar_day_pattern)
    val description = remember(date, dayPattern) { date.format(DateTimeFormatter.ofPattern(dayPattern, Locale.KOREAN)) }
    Box(
        modifier = Modifier
            .weight(1f)
            .height(CELL_HEIGHT)
            .selectable(
                selected = isHighlighted,
                enabled = isSelectable,
                role = Role.Button,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        if (inRange && start != end) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(CELL_HEIGHT - 1.dp)
                    .clip(pillShape)
                    .background(colors.primary),
            )
        } else if (isHighlighted) {
            Box(
                modifier = Modifier
                    .size(CELL_HEIGHT - 2.dp)
                    .clip(CircleShape)
                    .background(colors.primary),
            )
        }
        Text(
            text = date.dayOfMonth.toString(),
            style = SlugTypographyStyle.BodyLargeRegular,
            color = textColor,
        )
        if (isToday) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 5.dp)
                    .size(4.dp)
                    .clip(CircleShape)
                    .background(if (isHighlighted) colors.onPrimary else colors.primary),
            )
        }
    }
}

@Composable
private fun MonthArrow(isNext: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val colors = SlugTheme.colors
    // 보이는 크기 40. 터치는 Compose가 최소 48까지 넓혀 준다
    Box(
        modifier = Modifier
            .size(40.dp)
            .noRippleClickable(enable = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.arrow_right_16_16),
            contentDescription = stringResource(
                if (isNext) R.string.calendar_next_month else R.string.calendar_previous_month,
            ),
            tint = if (enabled) colors.neutral else colors.neutralDisabled,
            modifier = Modifier
                .size(20.dp)
                .rotate(if (isNext) 0f else 180f),
        )
    }
}

private val CELL_HEIGHT = 46.dp

@Preview(widthDp = 360)
@Composable
private fun PreviewSlugCalendar() {
    SlugTheme {
        Surface(color = SlugTheme.colors.neutralInverted) {
            val today = LocalDate.of(2025, 8, 19)
            var month by remember { mutableStateOf(YearMonth.of(2025, 8)) }
            var range by remember {
                mutableStateOf(CalendarSelection.Range(LocalDate.of(2025, 8, 21), LocalDate.of(2025, 8, 26)))
            }
            SlugCalendar(
                month = month,
                onMonthChange = { month = it },
                selection = range,
                onDateClick = { range = range.select(it) },
                isSelectable = { it.isAfter(today.plusDays(1)) },
                today = today,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
            )
        }
    }
}
