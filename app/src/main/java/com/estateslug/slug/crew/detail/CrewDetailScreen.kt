package com.estateslug.slug.crew.detail

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.estateslug.slug.R
import com.estateslug.slug.crew.component.CrewCommentItem
import com.estateslug.slug.crew.component.CrewCountTitle
import com.estateslug.slug.crew.component.CrewEmptyText
import com.estateslug.slug.crew.component.CrewFormat
import com.estateslug.slug.crew.component.CrewInfoTable
import com.estateslug.slug.crew.component.CrewInlineInput
import com.estateslug.slug.crew.component.CrewLeaderRow
import com.estateslug.slug.crew.component.CrewPageScaffold
import com.estateslug.slug.crew.component.CrewPreviewData
import com.estateslug.slug.crew.component.CrewReportMimeTypes
import com.estateslug.slug.crew.component.CrewSectionBand
import com.estateslug.slug.crew.component.CrewStatusLabel
import com.estateslug.slug.crew.component.CrewSuccessLabel
import com.estateslug.slug.crew.component.CrewTabs
import com.estateslug.slug.crew.component.displayName
import com.estateslug.slug.crew.component.labelRes
import com.estateslug.slug.crew.component.openCrewLink
import com.estateslug.slug.crew.component.showCrewDownload
import com.estateslug.slug.crew.navigation.rememberResumedGuard
import com.estateslug.slug.domain.crew.Crew
import com.estateslug.slug.domain.crew.CrewFeatures
import com.estateslug.slug.domain.crew.CrewFile
import com.estateslug.slug.domain.crew.CrewProperty
import com.estateslug.slug.domain.crew.CrewRole
import com.estateslug.slug.domain.crew.CrewStatus
import com.estateslug.slug.domain.crew.PaymentPurpose
import com.estateslug.slug.ui.component.button.BOTTOM_CTA_CONTENT_PADDING
import com.estateslug.slug.ui.component.button.basic.BasicButtonSizeType
import com.estateslug.slug.ui.component.button.basic.BasicButtonStyle
import com.estateslug.slug.ui.component.button.basic.BasicTextButton
import com.estateslug.slug.ui.component.dialog.DoubleButtonAlertDialog
import com.estateslug.slug.ui.theme.SlugTheme
import com.estateslug.slug.ui.theme.SlugTypographyStyle
import com.estateslug.slug.crew.component.CollectCrewEvents

@Composable
internal fun CrewDetailRoute(
    onBack: () -> Unit,
    /** 삭제를 마쳤을 때. 사용자가 먼저 뒤로 갔으면 아무것도 하지 않는 닫기여야 한다(CrewNavHost) */
    onClosed: () -> Unit,
    onOpenPayment: (crewId: String, purpose: PaymentPurpose) -> Unit,
    onOpenEdit: (crewId: String) -> Unit,
    onOpenReport: (crewId: String, reportId: String) -> Unit,
    onOpenReview: (crewId: String) -> Unit,
    viewModel: CrewDetailViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // 처음 열 때와 결제·후기·보고서 화면에서 돌아올 때마다 서버에서 다시 받는다
    LifecycleStartEffect(viewModel) {
        viewModel.refresh()
        onStopOrDispose { }
    }
    // 사람이 누른 동작만 맨 위 화면일 때 받는다 — 전환 중에 [크루 합류하기]를 또 눌러 결제 화면이 두 번 열리지 않게
    val guard = rememberResumedGuard()
    CollectCrewEvents(viewModel.events) { event ->
        when (event) {
            is CrewDetailEvent.Message ->
                Toast.makeText(context, context.getString(event.res), Toast.LENGTH_SHORT).show()
            is CrewDetailEvent.OpenPayment -> onOpenPayment(event.crewId, event.purpose)
            is CrewDetailEvent.OpenEdit -> onOpenEdit(event.crewId)
            is CrewDetailEvent.OpenReport -> onOpenReport(event.crewId, event.reportId)
            is CrewDetailEvent.OpenReview -> onOpenReview(event.crewId)
            is CrewDetailEvent.OpenLink -> context.openCrewLink(event.url)
            is CrewDetailEvent.Downloaded -> context.showCrewDownload(event.download)
            CrewDetailEvent.Close -> onClosed()
        }
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { viewModel.uploadReport(CrewFile(uri = it.toString(), name = context.displayName(it))) }
    }
    CrewDetailScreen(
        uiState = uiState,
        actions = CrewDetailActions(
            onBack = { guard(onBack) },
            onRetry = { viewModel.refresh(force = true) },
            onSelectTab = viewModel::selectTab,
            onCommentChange = viewModel::setComment,
            onCommentSubmit = viewModel::submitComment,
            onReplyStart = viewModel::startReply,
            onReplyChange = viewModel::setReply,
            onReplySubmit = viewModel::submitReply,
            onJoin = { guard(viewModel::join) },
            onToggleAlarm = viewModel::toggleAlarm,
            onOpenDialog = viewModel::openDialog,
            onDismissDialog = viewModel::dismissDialog,
            onConfirmDialog = viewModel::confirmDialog,
            onEdit = { guard(viewModel::edit) },
            onPublish = viewModel::requestPublish,
            onComplete = { viewModel.openDialog(CrewDetailDialog.COMPLETE) },
            onDownloadTemplate = viewModel::downloadTemplate,
            onDownloadReport = viewModel::downloadReport,
            onUploadReport = { filePicker.launch(CrewReportMimeTypes) },
            onSetMyReportPublic = viewModel::setMyReportPublic,
            onDeleteMyReport = { viewModel.openDialog(CrewDetailDialog.DELETE_MY_REPORT) },
            onToggleLike = viewModel::toggleLike,
            onOpenReport = { reportId -> guard { viewModel.openReport(reportId) } },
            onPurchaseLeaderReport = { guard(viewModel::purchaseLeaderReport) },
            onFeedbackStart = viewModel::startFeedback,
            onFeedbackChange = viewModel::setFeedback,
            onFeedbackSubmit = viewModel::submitFeedback,
            onWriteReview = { guard(viewModel::writeReview) },
            onReviewReplyStart = viewModel::startReviewReply,
            onReviewReplyChange = viewModel::setReviewReply,
            onReviewReplySubmit = viewModel::submitReviewReply,
        ),
    )
}

/** 상세 화면의 사용자 동작 묶음 — 인자 수를 줄이고 Preview에서 한 번에 비워 두려고 모았다 */
data class CrewDetailActions(
    val onBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onSelectTab: (CrewDetailTab) -> Unit = {},
    val onCommentChange: (String) -> Unit = {},
    val onCommentSubmit: () -> Unit = {},
    val onReplyStart: (String) -> Unit = {},
    val onReplyChange: (String) -> Unit = {},
    val onReplySubmit: () -> Unit = {},
    val onJoin: () -> Unit = {},
    val onToggleAlarm: () -> Unit = {},
    val onOpenDialog: (CrewDetailDialog) -> Unit = {},
    val onDismissDialog: () -> Unit = {},
    val onConfirmDialog: () -> Unit = {},
    val onEdit: () -> Unit = {},
    val onPublish: () -> Unit = {},
    val onComplete: () -> Unit = {},
    val onDownloadTemplate: () -> Unit = {},
    val onDownloadReport: (String) -> Unit = {},
    val onUploadReport: () -> Unit = {},
    val onSetMyReportPublic: (Boolean) -> Unit = {},
    val onDeleteMyReport: () -> Unit = {},
    val onToggleLike: (String) -> Unit = {},
    val onOpenReport: (String) -> Unit = {},
    val onPurchaseLeaderReport: () -> Unit = {},
    val onFeedbackStart: (String) -> Unit = {},
    val onFeedbackChange: (String) -> Unit = {},
    val onFeedbackSubmit: () -> Unit = {},
    val onWriteReview: () -> Unit = {},
    val onReviewReplyStart: (String) -> Unit = {},
    val onReviewReplyChange: (String) -> Unit = {},
    val onReviewReplySubmit: () -> Unit = {},
)

/**
 * 크루 상세. 시안 1686:3393(참가 전)·1822:2696(참가 후)의 정보·크루장·댓글 구성을 따르고,
 * 참가자에게는 1822:7228의 탭(크루 | 임장보고서)을 붙였다. 후기 탭과 크루장 버전 하단 동작은
 * 와이어프레임(1623:13505·1623:13827·1820:2848)을 기존 부품으로 디자인한 것이다.
 */
@Composable
fun CrewDetailScreen(uiState: CrewDetailUiState, actions: CrewDetailActions) {
    val crew = uiState.crew
    CrewPageScaffold(
        onBack = actions.onBack,
        scrollable = false,
        bottomBar = crew?.let { detailBottomBar(it, uiState, actions) },
    ) {
        if (crew == null) {
            // 받기 전에는 비워 두고, 받지 못했으면(네트워크 등) 다시 시도를, 서버에 없으면 찾을 수 없다고 알린다
            if (uiState.isLoaded) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                ) {
                    if (uiState.load.failed) {
                        CrewEmptyText(text = stringResource(R.string.crew_detail_load_failed))
                        BasicTextButton(
                            buttonText = stringResource(R.string.crew_home_retry),
                            onButtonClick = actions.onRetry,
                            buttonStyle = BasicButtonStyle.Fill.SECONDARY,
                            sizeType = BasicButtonSizeType.MINI,
                            fillWide = false,
                        )
                    } else {
                        CrewEmptyText(text = stringResource(R.string.crew_error_not_found))
                    }
                }
            }
            return@CrewPageScaffold
        }
        val tabs = uiState.tabs
        if (tabs.isNotEmpty()) {
            CrewTabs(
                titles = tabs.map { stringResource(it.titleRes()) },
                selectedIndex = tabs.indexOf(uiState.input.selectedTab).coerceAtLeast(0),
                onSelect = { actions.onSelectTab(tabs[it]) },
            )
        }
        val hasBottomBar = detailBottomBar(crew, uiState, actions) != null
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = if (hasBottomBar) BOTTOM_CTA_CONTENT_PADDING else 24.dp),
        ) {
            when (uiState.input.selectedTab) {
                CrewDetailTab.INFO -> infoTab(crew, uiState, actions)
                CrewDetailTab.REPORT -> item(key = "report") { CrewDetailReportTab(uiState, actions) }
                CrewDetailTab.REVIEW -> item(key = "review") { CrewDetailReviewTab(uiState, actions) }
            }
        }
    }
    when (uiState.input.dialog) {
        CrewDetailDialog.CANCEL_RECRUIT -> ConfirmDialog(
            title = stringResource(R.string.crew_detail_dialog_cancel_recruit_title),
            description = stringResource(R.string.crew_detail_dialog_cancel_recruit_description),
            confirmText = stringResource(R.string.crew_detail_cancel_recruit),
            actions = actions,
        )

        CrewDetailDialog.DELETE -> ConfirmDialog(
            title = stringResource(R.string.crew_detail_dialog_delete_title),
            description = stringResource(R.string.crew_detail_dialog_delete_description),
            confirmText = stringResource(R.string.crew_detail_delete),
            actions = actions,
        )

        CrewDetailDialog.CANCEL_PARTICIPATION -> ConfirmDialog(
            title = stringResource(R.string.crew_detail_dialog_cancel_participation_title),
            description = stringResource(R.string.crew_detail_dialog_cancel_participation_description),
            confirmText = stringResource(R.string.crew_detail_dialog_cancel_participation_confirm),
            actions = actions,
        )

        CrewDetailDialog.DELETE_MY_REPORT -> ConfirmDialog(
            title = stringResource(R.string.crew_detail_dialog_delete_report_title),
            description = stringResource(R.string.crew_detail_dialog_delete_report_description),
            confirmText = stringResource(R.string.crew_detail_delete),
            actions = actions,
        )

        CrewDetailDialog.PUBLISH -> ConfirmDialog(
            title = stringResource(R.string.crew_detail_dialog_publish_title),
            description = stringResource(R.string.crew_detail_dialog_publish_description),
            confirmText = stringResource(R.string.crew_detail_publish),
            actions = actions,
        )

        CrewDetailDialog.COMPLETE -> ConfirmDialog(
            title = stringResource(R.string.crew_detail_dialog_complete_title),
            description = stringResource(R.string.crew_detail_dialog_complete_description),
            confirmText = stringResource(R.string.crew_detail_complete),
            actions = actions,
        )

        null -> Unit
    }
}

private fun CrewDetailTab.titleRes(): Int = when (this) {
    CrewDetailTab.INFO -> R.string.crew_detail_tab_info
    CrewDetailTab.REPORT -> R.string.crew_detail_tab_report
    CrewDetailTab.REVIEW -> R.string.crew_detail_tab_review
}

private fun LazyListScope.infoTab(crew: Crew, uiState: CrewDetailUiState, actions: CrewDetailActions) {
    item(key = "info") { CrewInfoSection(crew, uiState.properties, uiState.features) }
    item(key = "band-leader") { CrewSectionBand() }
    item(key = "leader") { CrewLeaderRow(leader = crew.leader) }
    item(key = "band-comments") { CrewSectionBand() }
    item(key = "comments-head") {
        Column(
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CrewCountTitle(title = stringResource(R.string.crew_detail_comments), count = uiState.comments.size)
            CrewInlineInput(
                value = uiState.input.comment,
                onValueChange = actions.onCommentChange,
                placeholder = stringResource(R.string.crew_detail_comment_placeholder),
                onSubmit = actions.onCommentSubmit,
                enabled = !uiState.input.isBusy,
            )
        }
    }
    items(uiState.comments, key = { "comment-${it.id}" }) { comment ->
        val isReplying = uiState.input.replyTargetId == comment.id
        CrewCommentItem(
            comment = comment,
            modifier = Modifier
                .padding(horizontal = 20.dp)
                .padding(top = 24.dp),
            onReplyClick = if (comment.canReply(uiState.role)) {
                { actions.onReplyStart(comment.id) }
            } else null,
            replyEditor = if (isReplying) {
                {
                    CrewInlineInput(
                        value = uiState.input.reply,
                        onValueChange = actions.onReplyChange,
                        placeholder = stringResource(R.string.crew_detail_reply_placeholder),
                        onSubmit = actions.onReplySubmit,
                        enabled = !uiState.input.isBusy,
                    )
                }
            } else null,
        )
    }
}

/**
 * 정보 영역(패딩 20, 간격 16): 라벨 → 제목 18/24 Bold → 선 → 참가비 행 → 정보 표 → 소개 → 대상 매물 → 운영 안내 →
 * 분석 안내 → 참가 안내. 모임 장소·운영 안내는 서버가 참가 확정자와 크루장에게만 주므로 그 전에는 안내 문구를 보인다.
 */
@Composable
private fun CrewInfoSection(crew: Crew, properties: List<CrewProperty>, features: CrewFeatures) {
    val colors = SlugTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            CrewStatusLabel(crew.status)
            if (crew.isSuccessReached && (crew.status == CrewStatus.RECRUITING || crew.status == CrewStatus.CLOSED)) {
                CrewSuccessLabel()
            }
        }
        Text(
            text = crew.title,
            modifier = Modifier.semantics { heading() },
            style = SlugTypographyStyle.TitleMediumBold,
            color = colors.neutral,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(colors.neutralWeak),
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(stringResource(R.string.crew_detail_fee), style = SlugTypographyStyle.TitleMediumBold, color = colors.neutral)
            Text(CrewFormat.won(crew.fee), style = SlugTypographyStyle.TitleMediumBold, color = colors.neutral)
        }
        CrewInfoTable(rows = infoRows(crew, features))
        // 소개·안내는 선택 입력이라, 비어 있으면 빈 줄과 간격이 남지 않게 통째로 뺀다
        if (crew.introduction.isNotBlank()) {
            // 시안은 줄높이 1.7(23.8)이지만 타이포 스케일에 없는 값이라 14/18 스타일 그대로 쓴다(문서 4절)
            Text(
                text = crew.introduction,
                style = SlugTypographyStyle.BodyMiniMedium,
                color = colors.neutral,
            )
        }
        if (crew.propertyIds.isNotEmpty()) {
            PropertyList(count = crew.propertyIds.size, properties = properties)
        }
        crew.operationNotice?.let { notice ->
            InfoParagraph(title = stringResource(R.string.crew_detail_notice_title), body = notice)
        }
        if (features.analysis && crew.analysisItems.any { !crew.analysisNotes[it].isNullOrBlank() }) {
            AnalysisNotes(crew)
        }
        GuideBox(crew)
    }
}

/** 정보 표 행. 분석할 내용은 선택 입력이고 서버에 없어, 없으면 행을 뺀다 */
@Composable
private fun infoRows(crew: Crew, features: CrewFeatures): List<Pair<String, String>> {
    val analysis = crew.analysisItems.map { stringResource(it.labelRes()) }.joinToString(", ")
    val start = crew.recruitPeriod.start
    val end = CrewFormat.format(crew.recruitPeriod.end, R.string.crew_pattern_date_full)
    val meeting = CrewFormat.format(crew.meetingAt, R.string.crew_pattern_meeting_full)
    return listOfNotNull(
        analysis.takeIf { features.analysis && it.isNotEmpty() }?.let { stringResource(R.string.crew_detail_info_analysis) to it },
        stringResource(R.string.crew_detail_info_participants) to
            stringResource(R.string.crew_detail_participants_value, crew.participantCount, crew.capacity),
        stringResource(R.string.crew_detail_info_place) to
            (crew.place?.label ?: stringResource(R.string.crew_detail_place_hidden)),
        stringResource(R.string.crew_detail_info_meeting) to (
            crew.meetingEndAt?.let {
                stringResource(R.string.crew_detail_meeting_range, meeting, CrewFormat.format(it, R.string.crew_pattern_time))
            } ?: meeting
            ),
        stringResource(R.string.crew_detail_info_period) to (
            // 작성 중인 크루는 모집을 시작한 날이 시작일이라 아직 마감일만 있다
            if (start == null) {
                stringResource(R.string.crew_detail_period_end_only, end)
            } else {
                stringResource(R.string.crew_detail_period_value, CrewFormat.format(start, R.string.crew_pattern_date_full), end)
            }
            ),
        crew.cancelReason?.takeIf { crew.status == CrewStatus.CANCELED }?.let {
            stringResource(R.string.crew_detail_info_cancel_reason) to it
        },
    )
}

/** 대상 매물(방문 순서): 제목 16/22 Bold + 번호·이름 14/18 Bold + 주소 14/18 Medium. 이름을 못 받으면 개수만 보인다 */
@Composable
private fun PropertyList(count: Int, properties: List<CrewProperty>) {
    val colors = SlugTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = stringResource(R.string.crew_detail_properties_title, count),
            modifier = Modifier.semantics { heading() },
            style = SlugTypographyStyle.BodyMediumBold,
            color = colors.neutral,
        )
        properties.forEachIndexed { index, property ->
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.crew_detail_property_name, index + 1, property.name),
                    style = SlugTypographyStyle.BodyMiniBold,
                    color = colors.neutral,
                )
                if (property.address.isNotBlank() && property.address != property.name) {
                    Text(property.address, style = SlugTypographyStyle.BodyMiniMedium, color = colors.neutralSubtler)
                }
            }
        }
    }
}

/** 제목 + 본문 한 덩어리(운영 안내) */
@Composable
private fun InfoParagraph(title: String, body: String) {
    val colors = SlugTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            modifier = Modifier.semantics { heading() },
            style = SlugTypographyStyle.BodyMediumBold,
            color = colors.neutral,
        )
        Text(body, style = SlugTypographyStyle.BodyMiniMedium, color = colors.neutral)
    }
}

/** 분석할 내용 안내 — 크루 만들기에서 항목별로 받은 설명을 보여 준다(와이어프레임 "분석할 내용 안내") */
@Composable
private fun AnalysisNotes(crew: Crew) {
    val colors = SlugTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = stringResource(R.string.crew_detail_analysis_title),
            style = SlugTypographyStyle.BodyMediumBold,
            color = colors.neutral,
        )
        crew.analysisItems.forEach { item ->
            val note = crew.analysisNotes[item].orEmpty()
            if (note.isNotBlank()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(item.labelRes()), style = SlugTypographyStyle.BodyMiniBold, color = colors.neutral)
                    Text(note, style = SlugTypographyStyle.BodyMiniMedium, color = colors.neutralSubtler)
                }
            }
        }
    }
}

/** 참가 안내(와이어프레임 "취소 규정"·보드 성사 규칙): 바탕 위 패널 `neutralLight`, 모서리 8 */
@Composable
private fun GuideBox(crew: Crew) {
    val colors = SlugTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(colors.neutralLight)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(R.string.crew_detail_guide_title), style = SlugTypographyStyle.BodyMiniBold, color = colors.neutral)
        Text(
            text = stringResource(R.string.crew_detail_guide_success, crew.successThreshold),
            style = SlugTypographyStyle.BodyMiniMedium,
            color = colors.neutralSubtler,
        )
        Text(
            text = stringResource(R.string.crew_detail_guide_refund),
            style = SlugTypographyStyle.BodyMiniMedium,
            color = colors.neutralSubtler,
        )
    }
}

/**
 * 하단 CTA. 역할·상태별로 다르다:
 * - 일반: 모집중 [크루 합류하기]·결제를 마치지 않았으면 [결제 이어하기] / 모집예정 [알림 받기·취소](지원할 때) / 그 밖에는 비활성 안내
 * - 크루원: 취소 가능 기간 [참가 취소하기] / 종료 뒤 후기 전 [후기 쓰기]
 * - 크루장: 작성 중 [수정][삭제][모집 시작] / 모집중 [수정][모집 취소] / 모집완료 [수정][모집 취소], 임장 날부터 [임장 완료] /
 *   모집실패·모집취소 [삭제] (보드 카드 동작 + 서버 상태 흐름)
 */
private fun detailBottomBar(
    crew: Crew,
    uiState: CrewDetailUiState,
    actions: CrewDetailActions,
): (@Composable RowScope.() -> Unit)? {
    val busy = uiState.input.isBusy
    val deleteButton: @Composable RowScope.() -> Unit = {
        CtaButton(
            textRes = R.string.crew_detail_delete,
            onClick = { actions.onOpenDialog(CrewDetailDialog.DELETE) },
            style = BasicButtonStyle.Fill.SECONDARY,
            enabled = !busy,
        )
    }
    val editButton: @Composable RowScope.() -> Unit = {
        CtaButton(R.string.crew_detail_edit, actions.onEdit, style = BasicButtonStyle.Fill.SECONDARY, enabled = !busy)
    }
    val cancelRecruitButton: @Composable RowScope.() -> Unit = {
        CtaButton(
            textRes = R.string.crew_detail_cancel_recruit,
            onClick = { actions.onOpenDialog(CrewDetailDialog.CANCEL_RECRUIT) },
            style = BasicButtonStyle.Fill.SECONDARY,
            enabled = !busy,
        )
    }
    return when (crew.myRole) {
        CrewRole.GUEST -> when (crew.status) {
            CrewStatus.RECRUITING -> {
                {
                    CtaButton(
                        textRes = if (crew.hasPendingPayment) R.string.crew_detail_continue_payment else R.string.crew_detail_join,
                        onClick = actions.onJoin,
                        enabled = !busy,
                    )
                }
            }

            CrewStatus.UPCOMING -> if (uiState.features.upcomingAlarm) {
                {
                    CtaButton(
                        textRes = if (crew.isAlarmOn) R.string.crew_detail_alarm_off else R.string.crew_detail_alarm_on,
                        onClick = actions.onToggleAlarm,
                        style = if (crew.isAlarmOn) BasicButtonStyle.Fill.SECONDARY else BasicButtonStyle.Fill.PRIMARY,
                        enabled = !busy,
                    )
                }
            } else {
                { CtaButton(R.string.crew_detail_not_started, {}, enabled = false) }
            }

            CrewStatus.DRAFT -> { { CtaButton(R.string.crew_detail_not_started, {}, enabled = false) } }
            CrewStatus.CLOSED -> { { CtaButton(R.string.crew_detail_closed, {}, enabled = false) } }
            CrewStatus.FAILED -> { { CtaButton(R.string.crew_detail_failed, {}, enabled = false) } }
            CrewStatus.CANCELED -> { { CtaButton(R.string.crew_detail_canceled, {}, enabled = false) } }
            CrewStatus.FINISHED -> { { CtaButton(R.string.crew_detail_finished, {}, enabled = false) } }
        }

        CrewRole.MEMBER -> when {
            crew.status == CrewStatus.FINISHED && !uiState.hasReviewed -> {
                { CtaButton(R.string.crew_detail_write_review, actions.onWriteReview) }
            }

            uiState.canCancelParticipation -> {
                {
                    CtaButton(
                        textRes = R.string.crew_detail_cancel_participation,
                        onClick = { actions.onOpenDialog(CrewDetailDialog.CANCEL_PARTICIPATION) },
                        style = BasicButtonStyle.Fill.SECONDARY,
                        enabled = !busy,
                    )
                }
            }

            else -> null
        }

        CrewRole.LEADER -> when (crew.status) {
            CrewStatus.DRAFT -> {
                {
                    editButton()
                    deleteButton()
                    CtaButton(R.string.crew_detail_publish, actions.onPublish, enabled = !busy)
                }
            }

            CrewStatus.UPCOMING -> {
                {
                    editButton()
                    deleteButton()
                }
            }

            CrewStatus.RECRUITING -> {
                {
                    editButton()
                    cancelRecruitButton()
                }
            }

            // 임장 날이 되면 모임을 마쳤다고 알린다 — 그래야 크루원이 보고서·후기를 쓸 수 있다
            CrewStatus.CLOSED -> if (uiState.canComplete) {
                { CtaButton(R.string.crew_detail_complete, actions.onComplete, enabled = !busy) }
            } else {
                {
                    editButton()
                    cancelRecruitButton()
                }
            }

            CrewStatus.FAILED, CrewStatus.CANCELED -> deleteButton
            CrewStatus.FINISHED -> null
        }
    }
}

@Composable
private fun RowScope.CtaButton(
    textRes: Int,
    onClick: () -> Unit,
    style: BasicButtonStyle = BasicButtonStyle.Fill.PRIMARY,
    enabled: Boolean = true,
) {
    BasicTextButton(
        modifier = Modifier.weight(1f),
        buttonText = stringResource(textRes),
        onButtonClick = onClick,
        buttonStyle = style,
        isDisabled = !enabled,
    )
}

@Composable
private fun ConfirmDialog(title: String, description: String, confirmText: String, actions: CrewDetailActions) {
    Dialog(onDismissRequest = actions.onDismissDialog) {
        DoubleButtonAlertDialog(
            title = title,
            description = description,
            leftButtonText = stringResource(R.string.crew_dialog_close),
            onLeftButtonClick = actions.onDismissDialog,
            rightButtonText = confirmText,
            onRightButtonClick = actions.onConfirmDialog,
        )
    }
}

@Preview(widthDp = 375, heightDp = 1500)
@Composable
private fun PreviewCrewDetailGuest() {
    SlugTheme {
        CrewDetailScreen(
            uiState = CrewDetailUiState(
                crew = CrewPreviewData.crew(),
                comments = CrewPreviewData.comments(),
                load = CrewDetailLoad(isLoaded = true),
                features = CrewFeatures.ALL,
            ),
            actions = CrewDetailActions(),
        )
    }
}
