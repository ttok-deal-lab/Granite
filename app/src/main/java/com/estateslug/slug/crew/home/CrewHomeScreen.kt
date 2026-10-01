package com.estateslug.slug.crew.home

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.estateslug.slug.R
import com.estateslug.slug.crew.component.CrewAlarmBell
import com.estateslug.slug.crew.component.CrewCard
import com.estateslug.slug.crew.component.CrewEmptyText
import com.estateslug.slug.crew.component.CrewPreviewData
import com.estateslug.slug.crew.component.CrewReportRow
import com.estateslug.slug.crew.component.CrewSectionBand
import com.estateslug.slug.crew.component.CrewSectionHeader
import com.estateslug.slug.crew.component.CrewTabTopBar
import com.estateslug.slug.crew.component.CrewTabs
import com.estateslug.slug.crew.component.showCrewDownload
import com.estateslug.slug.crew.navigation.CrewEntry
import com.estateslug.slug.crew.navigation.startCrewActivity
import com.estateslug.slug.domain.crew.Crew
import com.estateslug.slug.domain.crew.CrewFeatures
import com.estateslug.slug.domain.crew.CrewStatus
import com.estateslug.slug.domain.crew.LeaderQualification
import com.estateslug.slug.domain.crew.LeaderStatus
import com.estateslug.slug.domain.crew.MyReportItem
import com.estateslug.slug.domain.crew.MyReportKind
import com.estateslug.slug.ui.component.button.basic.BasicButtonSizeType
import com.estateslug.slug.ui.component.button.basic.BasicButtonStyle
import com.estateslug.slug.ui.component.button.basic.BasicTextButton
import com.estateslug.slug.ui.theme.SlugTheme
import com.estateslug.slug.crew.component.CollectCrewEvents
import java.time.LocalDate

@Composable
internal fun CrewHomeRoute(
    padding: PaddingValues,
    viewModel: CrewHomeViewModel = hiltViewModel(viewModelStoreOwner = LocalContext.current as ViewModelStoreOwner),
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // 탭에 돌아올 때마다(크루 화면에서 참가·생성하고 돌아온 뒤 포함) 서버에서 다시 받는다
    LifecycleStartEffect(viewModel) {
        viewModel.refresh()
        onStopOrDispose { }
    }
    CollectCrewEvents(viewModel.events) { event ->
        when (event) {
            is CrewHomeEvent.Message -> Toast.makeText(context, context.getString(event.res), Toast.LENGTH_SHORT).show()
            is CrewHomeEvent.Downloaded -> context.showCrewDownload(event.download)
        }
    }
    CrewHomeScreen(
        padding = padding,
        uiState = uiState,
        onOpen = { startCrewActivity(context, it) },
        onTabSelect = viewModel::selectTab,
        onToggleAlarm = viewModel::toggleAlarm,
        onPendingClick = { viewModel.showMessage(R.string.crew_home_banner_pending_toast) },
        onReportDownload = viewModel::downloadReport,
        onRetry = viewModel::refresh,
    )
}

/**
 * 임장크루 탭 홈. 시안 1624:16512(신청 유도)·1626:20121(승인 대기)·1626:20201(승인됨)·1626:22156(크루장)·
 * 1687:13811(크루원)·1822:6896(탭) 을 한 화면으로 합쳤다:
 * 크루장 상태 영역 → 10 띠 → 탭(크루 | 임장보고서) → 탭 내용.
 */
@Composable
fun CrewHomeScreen(
    padding: PaddingValues,
    uiState: CrewHomeUiState,
    onOpen: (CrewEntry) -> Unit,
    onTabSelect: (CrewHomeTab) -> Unit,
    onToggleAlarm: (Crew) -> Unit,
    onPendingClick: () -> Unit,
    onReportDownload: (MyReportItem) -> Unit,
    onRetry: () -> Unit = {},
) {
    val today = uiState.today
    Column(
        modifier = Modifier
            .padding(padding)
            .fillMaxSize()
            .background(SlugTheme.colors.neutralInverted),
    ) {
        CrewTabTopBar(title = stringResource(R.string.crew_home_title))
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            item(key = "leader-area") {
                LeaderArea(uiState = uiState, today = today, onOpen = onOpen, onPendingClick = onPendingClick)
            }
            item(key = "leader-band") { CrewSectionBand() }
            item(key = "tabs") {
                CrewTabs(
                    titles = listOf(
                        stringResource(R.string.crew_home_tab_crew),
                        stringResource(R.string.crew_home_tab_report),
                    ),
                    selectedIndex = uiState.selectedTab.ordinal,
                    onSelect = { onTabSelect(CrewHomeTab.entries[it]) },
                )
            }
            when (uiState.selectedTab) {
                CrewHomeTab.CREW -> crewTab(uiState, today, onOpen, onToggleAlarm, onRetry)
                CrewHomeTab.REPORT -> reportTab(uiState.myReports, uiState.reportsLoaded, onOpen, onReportDownload)
            }
        }
    }
}

/** 크루장 상태에 따라 신청 유도·승인 대기·승인됨 배너, 또는 내가 모집중인 크루 가로 목록 */
@Composable
private fun LeaderArea(
    uiState: CrewHomeUiState,
    today: LocalDate,
    onOpen: (CrewEntry) -> Unit,
    onPendingClick: () -> Unit,
) {
    val createButton: @Composable () -> Unit = {
        MiniButton(text = stringResource(R.string.crew_home_create_action), onClick = { onOpen(CrewEntry.Create) })
    }
    // 처음 받기 전에는 크루장 상태를 모른다 — 승인된 크루장에게 "신청하세요"가 잠깐 보이지 않게 비워 둔다
    if (!uiState.isLoaded) return
    val qualification = uiState.leaderStatus.qualification
    val isLeader = qualification == LeaderQualification.APPROVED || qualification == LeaderQualification.SUSPENDED
    when {
        isLeader && uiState.leadingCrews.isNotEmpty() -> Column {
            val status = uiState.leaderStatus
            CrewSectionHeader(
                title = stringResource(R.string.crew_home_section_leading),
                subtitle = if (qualification == LeaderQualification.SUSPENDED) {
                    status.reason ?: stringResource(R.string.crew_home_banner_suspended_subtitle)
                } else {
                    stringResource(R.string.crew_home_banner_approved_subtitle)
                },
                // 정지된 크루장은 새 크루를 만들 수 없다 — 전에 만든 크루만 보인다
                action = createButton.takeIf { qualification == LeaderQualification.APPROVED },
            )
            LazyRow(
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(uiState.leadingCrews, key = { it.id }) { crew ->
                    CrewCard(
                        crew = crew,
                        onClick = { onOpen(CrewEntry.Detail(crew.id)) },
                        modifier = Modifier.width(265.dp),
                        today = today,
                        compact = true,
                    )
                }
            }
        }

        qualification == LeaderQualification.APPROVED -> CrewSectionHeader(
            title = stringResource(R.string.crew_home_banner_approved_title),
            subtitle = stringResource(R.string.crew_home_banner_approved_subtitle),
            action = createButton,
        )

        qualification == LeaderQualification.SUSPENDED -> CrewSectionHeader(
            title = stringResource(R.string.crew_home_banner_suspended_title),
            subtitle = uiState.leaderStatus.reason ?: stringResource(R.string.crew_home_banner_suspended_subtitle),
        )

        qualification == LeaderQualification.REJECTED -> CrewSectionHeader(
            title = stringResource(R.string.crew_home_banner_rejected_title),
            subtitle = uiState.leaderStatus.reason ?: stringResource(R.string.crew_home_banner_rejected_subtitle),
        )

        qualification == LeaderQualification.PENDING -> CrewSectionHeader(
            title = stringResource(R.string.crew_home_banner_pending_title),
            subtitle = stringResource(R.string.crew_home_banner_pending_subtitle),
            action = {
                MiniButton(
                    text = stringResource(R.string.crew_home_banner_pending_action),
                    onClick = onPendingClick,
                    style = BasicButtonStyle.Fill.TERTIARY,
                )
            },
        )

        else -> CrewSectionHeader(
            title = stringResource(R.string.crew_home_banner_none_title),
            subtitle = stringResource(R.string.crew_home_banner_none_subtitle),
            action = {
                MiniButton(
                    text = stringResource(R.string.crew_home_banner_none_action),
                    onClick = { onOpen(CrewEntry.LeaderIntro) },
                )
            },
        )
    }
}

private fun LazyListScope.crewTab(
    uiState: CrewHomeUiState,
    today: LocalDate,
    onOpen: (CrewEntry) -> Unit,
    onToggleAlarm: (Crew) -> Unit,
    onRetry: () -> Unit,
) {
    // 받기에 실패했고 보일 크루가 하나도 없으면 빈 안내 대신 다시 시도를 보인다
    val hasAnyCrew = uiState.joinedCrews.isNotEmpty() || uiState.ongoingCrews.isNotEmpty() || uiState.upcomingCrews.isNotEmpty()
    if (uiState.loadFailed && !hasAnyCrew) {
        item(key = "load-failed") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CrewEmptyText(text = stringResource(R.string.crew_home_load_failed))
                MiniButton(
                    text = stringResource(R.string.crew_home_retry),
                    onClick = onRetry,
                    style = BasicButtonStyle.Fill.SECONDARY,
                )
            }
        }
        return
    }
    if (uiState.joinedCrews.isNotEmpty()) {
        item(key = "joined-header") { CrewSectionHeader(title = stringResource(R.string.crew_home_section_joined)) }
        crewCards("joined", uiState.joinedCrews, today, onOpen)
        item(key = "joined-band") { CrewSectionBand(Modifier.padding(top = 4.dp)) }
    }
    item(key = "ongoing-header") { CrewSectionHeader(title = stringResource(R.string.crew_home_section_ongoing)) }
    if (uiState.ongoingCrews.isEmpty() && uiState.isLoaded) {
        item(key = "ongoing-empty") { CrewEmptyText() }
    }
    crewCards("ongoing", uiState.ongoingCrews, today, onOpen)
    // 서버에는 모집 예정·알림이 없다 — 지원하는 저장소에서만 보인다
    if (!uiState.features.upcomingAlarm) return
    item(key = "upcoming-band") { CrewSectionBand(Modifier.padding(top = 4.dp)) }
    item(key = "upcoming-header") {
        CrewSectionHeader(
            title = stringResource(R.string.crew_home_section_upcoming),
            subtitle = stringResource(R.string.crew_home_section_upcoming_caption),
        )
    }
    if (uiState.upcomingCrews.isEmpty() && uiState.isLoaded) {
        item(key = "upcoming-empty") { CrewEmptyText() }
    }
    crewCards("upcoming", uiState.upcomingCrews, today, onOpen) { crew ->
        CrewAlarmBell(isOn = crew.isAlarmOn, onToggle = { onToggleAlarm(crew) })
    }
}

private fun LazyListScope.crewCards(
    section: String,
    crews: List<Crew>,
    today: LocalDate,
    onOpen: (CrewEntry) -> Unit,
    trailing: (@Composable (Crew) -> Unit)? = null,
) {
    items(crews, key = { "$section-${it.id}" }) { crew ->
        val trailingContent: (@Composable () -> Unit)? = if (trailing != null) {
            { trailing(crew) }
        } else {
            null
        }
        CrewCard(
            crew = crew,
            onClick = { onOpen(CrewEntry.Detail(crew.id)) },
            modifier = Modifier
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp),
            today = today,
            trailing = trailingContent,
        )
    }
}

private fun LazyListScope.reportTab(
    reports: List<MyReportItem>,
    isLoaded: Boolean,
    onOpen: (CrewEntry) -> Unit,
    onDownload: (MyReportItem) -> Unit,
) {
    if (reports.isEmpty()) {
        // 받는 중에는 "없어요"를 보이지 않는다
        if (!isLoaded) return
        item(key = "report-empty") {
            CrewEmptyText(
                text = stringResource(R.string.crew_home_report_empty),
                modifier = Modifier.padding(top = 12.dp),
            )
        }
        return
    }
    items(reports, key = { "report-${it.crewId}-${it.reportId}" }) { report ->
        CrewReportRow(
            title = report.fileName,
            subtitle = stringResource(
                if (report.kind == MyReportKind.LEADER_PURCHASED) R.string.crew_home_report_kind_leader
                else R.string.crew_home_report_kind_mine,
            ) + stringResource(R.string.crew_meta_separator) + report.crewTitle,
            actionText = stringResource(R.string.crew_home_report_download),
            onAction = { onDownload(report) },
            onClick = { onOpen(CrewEntry.ReportDetail(report.crewId, report.reportId)) },
            modifier = Modifier
                .padding(horizontal = 20.dp)
                .padding(top = 16.dp),
        )
    }
}

@Composable
private fun MiniButton(
    text: String,
    onClick: () -> Unit,
    style: BasicButtonStyle = BasicButtonStyle.Fill.PRIMARY,
) {
    BasicTextButton(
        buttonText = text,
        onButtonClick = onClick,
        buttonStyle = style,
        sizeType = BasicButtonSizeType.MINI,
        fillWide = false,
    )
}

@Preview(widthDp = 375, heightDp = 1400)
@Composable
private fun PreviewCrewHomeScreen() {
    SlugTheme {
        val crews = CrewPreviewData.crews()
        CrewHomeScreen(
            padding = PaddingValues(),
            uiState = CrewHomeUiState(
                leaderStatus = LeaderStatus(LeaderQualification.NONE),
                features = CrewFeatures.ALL,
                joinedCrews = crews.filter { it.id == "crew-sillim" },
                ongoingCrews = crews.filter { it.status == CrewStatus.RECRUITING && it.id != "crew-sillim" },
                upcomingCrews = crews.filter { it.status == CrewStatus.UPCOMING },
                today = LocalDate.now(),
                isLoaded = true,
            ),
            onOpen = {},
            onTabSelect = {},
            onToggleAlarm = {},
            onPendingClick = {},
            onReportDownload = {},
        )
    }
}
