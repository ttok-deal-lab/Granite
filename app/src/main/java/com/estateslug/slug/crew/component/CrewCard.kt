package com.estateslug.slug.crew.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.estateslug.slug.R
import com.estateslug.slug.domain.crew.Crew
import com.estateslug.slug.domain.crew.CrewStatus
import com.estateslug.slug.ui.component.SlugText
import com.estateslug.slug.ui.component.label.SlugLabelSmall
import com.estateslug.slug.ui.component.label.SlugLabelStyle
import com.estateslug.slug.ui.component.label.SlugLabelUiModel
import com.estateslug.slug.ui.component.tab.LineHugTab
import com.estateslug.slug.ui.theme.SlugTheme
import com.estateslug.slug.ui.theme.SlugTypographyStyle
import com.estateslug.slug.util.blockingClickable
import com.estateslug.slug.util.dropShadow
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Figma 효과 Drop Shadow/200(Y 2, 흐림 16, #353A3F 4%). 다크에서는 거의 안 보이며 면 색 차이가 위계를 맡는다 */
private val CardShadowColor = Color(0x0A353A3F)
val CrewCardShape = RoundedCornerShape(16.dp)

/** 카드·보고서 행이 함께 쓰는 컨테이너: `surfaceRaised` + 테두리 `neutralWeak` + 모서리 16 + 그림자 200 */
@Composable
fun Modifier.crewCardContainer(onClick: (() -> Unit)? = null): Modifier {
    val colors = SlugTheme.colors
    val base = this
        .dropShadow(CrewCardShape, CardShadowColor, blur = 16.dp, offsetY = 2.dp, offsetX = 0.dp, spread = 0.dp)
        .clip(CrewCardShape)
        .background(colors.surfaceRaised)
        .border(1.dp, colors.neutralWeak, CrewCardShape)
    return if (onClick != null) base.blockingClickable(onClick = onClick) else base
}

/**
 * 크루 카드. 시안의 카드 본문은 자리표시("이름: … 상태: …")라 같은 네 줄 구성(상태·이름·남은 시간·현재 인원)을
 * 앱 매물 카드의 글자 위계로 다시 디자인했다: 라벨 → 제목 BodyLargeBold → 보조 BodyMicroMedium → 굵은 두 줄 BodyMiniBold.
 *
 * @param compact 가로 목록(폭 265)용 — 제목 한 줄
 * @param trailing 오른쪽 부가 버튼(예정 크루의 알림 종)
 */
@Composable
fun CrewCard(
    crew: Crew,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    today: LocalDate = LocalDate.now(),
    compact: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = SlugTheme.colors
    Row(
        modifier = modifier
            .crewCardContainer(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                CrewStatusLabel(crew.status)
                if (crew.isSuccessReached && crew.status in SUCCESS_VISIBLE) CrewSuccessLabel()
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = crew.title,
                    style = SlugTypographyStyle.BodyLargeBold,
                    color = colors.neutral,
                    maxLines = if (compact) 1 else 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val separator = stringResource(R.string.crew_meta_separator)
                Text(
                    text = listOf(
                        crew.region.label,
                        CrewFormat.format(crew.meetingAt, R.string.crew_pattern_meeting_short),
                        CrewFormat.won(crew.fee),
                    ).joinToString(separator),
                    style = SlugTypographyStyle.BodyMicroMedium,
                    color = colors.neutralSubtler,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = crewTimeLine(crew, today),
                    style = SlugTypographyStyle.BodyMiniBold,
                    color = colors.neutral,
                    maxLines = 1,
                )
                Text(
                    text = crewPeopleLine(crew),
                    style = SlugTypographyStyle.BodyMiniBold,
                    color = colors.neutral,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        trailing?.invoke()
    }
}

private val SUCCESS_VISIBLE = setOf(CrewStatus.RECRUITING, CrewStatus.CLOSED)

/** 남은 시간 줄(시안의 "남은시간: n일 남음") */
@Composable
fun crewTimeLine(crew: Crew, today: LocalDate): String = when (crew.status) {
    CrewStatus.DRAFT -> stringResource(R.string.crew_card_draft)
    CrewStatus.UPCOMING -> {
        val start = crew.recruitPeriod.start ?: today
        val days = ChronoUnit.DAYS.between(today, start).toInt().coerceAtLeast(1)
        stringResource(R.string.crew_card_until_start, days)
    }

    CrewStatus.RECRUITING -> {
        val days = ChronoUnit.DAYS.between(today, crew.recruitPeriod.end).toInt()
        if (days <= 0) stringResource(R.string.crew_card_end_today)
        else stringResource(R.string.crew_card_until_end, days)
    }

    CrewStatus.CLOSED -> stringResource(R.string.crew_card_closed)
    CrewStatus.FAILED -> stringResource(R.string.crew_card_failed)
    CrewStatus.CANCELED -> stringResource(R.string.crew_card_canceled)
    CrewStatus.FINISHED -> stringResource(R.string.crew_card_finished)
}

/** 현재 인원 줄(시안의 "현재: 5/10명 신청 (50% 크루 성사!)"). 성사 확정 부분만 주요색 */
@Composable
private fun crewPeopleLine(crew: Crew) = buildAnnotatedString {
    val separator = stringResource(R.string.crew_meta_separator)
    val start = crew.recruitPeriod.start
    if (crew.status == CrewStatus.UPCOMING && start != null) {
        append(
            stringResource(
                R.string.crew_card_recruit_period,
                CrewFormat.format(start, R.string.crew_pattern_date_short),
                CrewFormat.format(crew.recruitPeriod.end, R.string.crew_pattern_date_short),
            )
        )
        append(separator)
        append(stringResource(R.string.crew_card_alarm_count, crew.alarmCount))
        return@buildAnnotatedString
    }
    append(stringResource(R.string.crew_card_participants, crew.participantCount, crew.capacity))
    if (crew.status == CrewStatus.RECRUITING || crew.status == CrewStatus.CLOSED) {
        append(separator)
        if (crew.isSuccessReached) {
            withStyle(SpanStyle(color = SlugTheme.colors.primary)) {
                append(stringResource(R.string.crew_card_success_reached))
            }
        } else {
            append(stringResource(R.string.crew_card_need_more, crew.successThreshold - crew.participantCount))
        }
    }
}

@Composable
fun CrewStatusLabel(status: CrewStatus, modifier: Modifier = Modifier) {
    SlugLabelSmall(
        modifier = modifier,
        uiModel = SlugLabelUiModel(
            labelStyle = if (status == CrewStatus.RECRUITING) SlugLabelStyle.Crew.Recruiting else SlugLabelStyle.Crew.Neutral,
            text = SlugText.Id(status.labelRes()),
        ),
    )
}

@Composable
fun CrewSuccessLabel(modifier: Modifier = Modifier) {
    SlugLabelSmall(
        modifier = modifier,
        uiModel = SlugLabelUiModel(SlugLabelStyle.Crew.Success, SlugText.Id(R.string.crew_label_success)),
    )
}

/** 예정 크루의 모집 시작 알림 종(28, 터치 48). 켜지면 주요색. 화면 낭독기에는 켜짐·꺼짐 스위치로 읽힌다 */
@Composable
fun CrewAlarmBell(isOn: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val description = stringResource(R.string.crew_alarm_description)
    Box(
        modifier = modifier
            .size(48.dp)
            .toggleable(
                value = isOn,
                onValueChange = { onToggle() },
                role = Role.Switch,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            )
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_bell_28_28),
            contentDescription = null,
            tint = if (isOn) SlugTheme.colors.primary else SlugTheme.colors.neutral,
            modifier = Modifier.size(28.dp),
        )
    }
}

/** 섹션 머리: 제목 15/20 Bold + 부제 15/20 Medium + 오른쪽 버튼(시안 2-1 헤더 행, 패딩 20/16) */
@Composable
fun CrewSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    action: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = SlugTypographyStyle.BodySmallBold, color = SlugTheme.colors.neutral)
            if (subtitle != null) {
                Text(subtitle, style = SlugTypographyStyle.BodySmallMedium, color = SlugTheme.colors.neutralSubtler)
            }
        }
        action?.invoke()
    }
}

/** 섹션 사이 10 높이 띠(`surfaceSunken`) */
@Composable
fun CrewSectionBand(modifier: Modifier = Modifier) {
    Spacer(
        modifier = modifier
            .fillMaxWidth()
            .height(10.dp)
            .background(SlugTheme.colors.surfaceSunken),
    )
}

/** 빈 목록 안내. 화면 가장자리에 둘 때는 좌우 20, 이미 패딩이 있는 영역 안에서는 [horizontalPadding] 0 */
@Composable
fun CrewEmptyText(
    text: String = stringResource(R.string.crew_empty_section),
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 20.dp,
) {
    Text(
        text = text,
        modifier = modifier.padding(horizontal = horizontalPadding, vertical = 8.dp),
        style = SlugTypographyStyle.BodySmallMedium,
        color = SlugTheme.colors.neutralSubtler,
    )
}

/** 탭 줄: LineHugTab + 탭 간격 20 + 줄 아래 테두리 1 `neutralWeak`(시안 1822:7228) */
@Composable
fun CrewTabs(
    titles: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val divider = SlugTheme.colors.neutralWeak
    Row(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                val y = size.height - 0.5.dp.toPx()
                drawLine(divider, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
            }
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        titles.forEachIndexed { index, title ->
            LineHugTab(tabName = title, isSelected = index == selectedIndex, onTabClick = { onSelect(index) })
        }
    }
}

/** 탭 홈 상단바(Top/Home 60, 제목 20/26 Bold) — 관심 탭 상단바와 같은 형식 */
@Composable
fun CrewTabTopBar(title: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(60.dp)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = SlugTypographyStyle.TitleLargeBold, color = SlugTheme.colors.neutral)
    }
}

@Preview(widthDp = 375)
@Composable
private fun PreviewCrewCard() {
    SlugTheme {
        Surface(color = SlugTheme.colors.neutralInverted) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                val today = LocalDate.now()
                CrewPreviewData.crews(today).forEach { crew ->
                    CrewCard(
                        crew = crew,
                        onClick = {},
                        today = today,
                        trailing = if (crew.status == CrewStatus.UPCOMING) {
                            { CrewAlarmBell(isOn = crew.isAlarmOn, onToggle = {}) }
                        } else null,
                    )
                }
            }
        }
    }
}
