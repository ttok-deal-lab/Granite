package com.estateslug.slug.crew.detail

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.estateslug.slug.R
import com.estateslug.slug.crew.component.CrewCountTitle
import com.estateslug.slug.crew.component.CrewEmptyText
import com.estateslug.slug.crew.component.CrewFormat
import com.estateslug.slug.crew.component.CrewInlineInput
import com.estateslug.slug.crew.component.CrewPreviewData
import com.estateslug.slug.crew.component.CrewReplyBox
import com.estateslug.slug.crew.component.CrewReportRow
import com.estateslug.slug.crew.component.crewAuthorName
import com.estateslug.slug.domain.crew.CrewFeatures
import com.estateslug.slug.domain.crew.CrewPolicy
import com.estateslug.slug.domain.crew.CrewReport
import com.estateslug.slug.domain.crew.CrewReportBoard
import com.estateslug.slug.domain.crew.CrewRole
import com.estateslug.slug.domain.crew.LeaderReport
import com.estateslug.slug.domain.crew.LeaderReportStatus
import com.estateslug.slug.domain.crew.ReviewSatisfaction
import com.estateslug.slug.ui.component.SlugText
import com.estateslug.slug.ui.component.button.basic.BasicButtonSizeType
import com.estateslug.slug.ui.component.button.basic.BasicButtonStyle
import com.estateslug.slug.ui.component.button.basic.BasicTextButton
import com.estateslug.slug.ui.component.label.SlugLabelSmall
import com.estateslug.slug.ui.component.label.SlugLabelStyle
import com.estateslug.slug.ui.component.label.SlugLabelUiModel
import com.estateslug.slug.ui.theme.SlugTheme
import com.estateslug.slug.ui.theme.SlugTypographyStyle
import com.estateslug.slug.util.noRippleClickable

/**
 * 임장보고서 탭. 행 모양은 시안 1822:7228(컨테이너 행), 크루원 보고서 목록은 1822:14886(작성자·파일명 + 크루장 피드백 상자)을
 * 따르고, 템플릿·내 보고서 공개/삭제·크루장 보고서 미리보기/구매 구성은 와이어프레임(1820:2848)을 기존 행 부품으로 옮겼다.
 */
@Composable
fun CrewDetailReportTab(uiState: CrewDetailUiState, actions: CrewDetailActions) {
    val board = uiState.board
    val role = uiState.role
    // 보고서는 임장이 끝난 뒤에 올린다. 그 전에는 템플릿만 받아 두고 업로드 자리에 안내만 둔다
    val canUpload = uiState.crew?.let(CrewPolicy::canUploadReport) == true
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(28.dp),
    ) {
        // 템플릿은 보고서 목록과 따로 받으므로 목록을 못 받았어도 보인다
        ReportSection(stringResource(R.string.crew_detail_report_template)) {
            CrewReportRow(
                // 서버는 템플릿 파일 이름 대신 받을 주소만 준다
                title = board?.templateFileName?.takeIf { it.isNotBlank() }
                    ?: stringResource(R.string.crew_detail_report_template_file),
                actionText = stringResource(R.string.crew_detail_report_download),
                actionEnabled = !uiState.input.isBusy,
                onAction = actions.onDownloadTemplate,
            )
        }
        if (board == null) {
            // 방금 참가해 아직 받지 못했거나 받기에 실패했다 — 빈 칸 대신 다시 받을 길을 둔다
            if (uiState.isLoaded) BoardLoadFailed(onRetry = actions.onRetry)
        } else {
            BoardSections(board, role, canUpload, uiState, actions)
        }
    }
}

@Composable
private fun BoardLoadFailed(onRetry: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CrewEmptyText(text = stringResource(R.string.crew_detail_report_load_failed))
        BasicTextButton(
            buttonText = stringResource(R.string.crew_home_retry),
            onButtonClick = onRetry,
            buttonStyle = BasicButtonStyle.Fill.SECONDARY,
            sizeType = BasicButtonSizeType.MINI,
            fillWide = false,
        )
    }
}

/** 내 보고서 → 크루장 보고서 → 크루원 보고서. 부르는 쪽 Column의 간격(28)으로 놓인다 */
@Composable
private fun BoardSections(
    board: CrewReportBoard,
    role: CrewRole,
    canUpload: Boolean,
    uiState: CrewDetailUiState,
    actions: CrewDetailActions,
) {
    if (role == CrewRole.MEMBER) {
        ReportSection(stringResource(R.string.crew_detail_report_mine)) {
            MyReportRow(board.myReport, canUpload, actions)
        }
    }
    ReportSection(stringResource(R.string.crew_detail_report_leader)) {
        LeaderReportRow(board.leaderReport, role, canUpload, actions)
    }
    ReportSection(stringResource(R.string.crew_detail_report_members), count = board.memberReports.size) {
        if (board.memberReports.isEmpty()) {
            CrewEmptyText(
                text = stringResource(R.string.crew_detail_report_members_empty),
                horizontalPadding = 0.dp,
            )
        } else {
            val feedbackEnabled = uiState.features.reportFeedback
            board.memberReports.forEach { report ->
                MemberReportItem(report, role, uiState.input, actions, feedbackEnabled)
            }
            if (feedbackEnabled) {
                Text(
                    text = stringResource(R.string.crew_detail_report_feedback_notice),
                    style = SlugTypographyStyle.BodyTinyMedium,
                    color = SlugTheme.colors.neutralSubtler,
                )
            }
        }
    }
}

@Composable
private fun ReportSection(title: String, count: Int? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val headingModifier = Modifier.semantics(mergeDescendants = true) { heading() }
        if (count != null) {
            CrewCountTitle(title = title, count = count, modifier = headingModifier)
        } else {
            Text(title, modifier = headingModifier, style = SlugTypographyStyle.BodyMediumBold, color = SlugTheme.colors.neutral)
        }
        content()
    }
}

@Composable
private fun MyReportRow(report: CrewReport?, canUpload: Boolean, actions: CrewDetailActions) {
    if (report == null) {
        if (canUpload) {
            CrewReportRow(
                title = stringResource(R.string.crew_detail_report_upload_hint),
                actionText = stringResource(R.string.crew_detail_report_upload),
                onAction = actions.onUploadReport,
            )
        } else {
            CrewReportRow(title = stringResource(R.string.crew_detail_report_after_meeting))
        }
        return
    }
    val colors = SlugTheme.colors
    val publicText = stringResource(
        if (report.isPublic) R.string.crew_detail_report_public else R.string.crew_detail_report_private,
    )
    // 켜짐·꺼짐은 스위치 상태로 읽히므로 설명은 이름만 둔다
    val publicDescription = stringResource(R.string.crew_detail_report_public_description)
    CrewReportRow(
        title = report.fileName,
        subtitle = stringResource(R.string.crew_detail_report_like_subtitle, report.likeCount),
        onClick = { actions.onOpenReport(report.id) },
        trailing = {
            Text(
                text = publicText,
                modifier = Modifier
                    .toggleable(
                        value = report.isPublic,
                        onValueChange = { actions.onSetMyReportPublic(it) },
                        role = Role.Switch,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    )
                    .semantics { contentDescription = publicDescription },
                style = SlugTypographyStyle.BodyMiniBold,
                color = if (report.isPublic) colors.primary else colors.neutralSubtler,
            )
        },
        actionText = stringResource(R.string.crew_detail_report_delete),
        onAction = actions.onDeleteMyReport,
    )
}

@Composable
private fun LeaderReportRow(report: LeaderReport, role: CrewRole, canUpload: Boolean, actions: CrewDetailActions) {
    val colors = SlugTheme.colors
    val leaderReportId = CrewReportBoard.LEADER_REPORT_ID
    when {
        !canUpload && report.status == LeaderReportStatus.WRITING -> CrewReportRow(
            title = stringResource(R.string.crew_detail_report_before_meeting),
            subtitle = stringResource(
                if (role == CrewRole.LEADER) R.string.crew_detail_report_after_meeting
                else R.string.crew_detail_report_leader_after_meeting,
            ),
        )

        role == CrewRole.LEADER && report.status == LeaderReportStatus.WRITING -> CrewReportRow(
            title = stringResource(R.string.crew_detail_report_leader_upload_hint),
            actionText = stringResource(R.string.crew_detail_report_upload),
            onAction = actions.onUploadReport,
        )

        report.status == LeaderReportStatus.WRITING -> CrewReportRow(
            title = stringResource(R.string.crew_detail_report_writing),
            subtitle = stringResource(R.string.crew_detail_report_writing_subtitle),
        )

        role == CrewRole.LEADER || report.isPurchased -> CrewReportRow(
            title = report.fileName.orEmpty(),
            subtitle = stringResource(R.string.crew_detail_report_like_subtitle, report.likeCount),
            onClick = { actions.onOpenReport(leaderReportId) },
            actionText = stringResource(
                if (role == CrewRole.LEADER) R.string.crew_detail_report_view else R.string.crew_detail_report_get,
            ),
            onAction = if (role == CrewRole.LEADER) {
                { actions.onOpenReport(leaderReportId) }
            } else {
                { actions.onDownloadReport(leaderReportId) }
            },
        )

        else -> CrewReportRow(
            title = stringResource(R.string.crew_detail_report_leader),
            subtitle = stringResource(
                R.string.crew_detail_report_price_subtitle,
                CrewFormat.won(report.memberPrice),
                report.likeCount,
            ),
            trailing = {
                Text(
                    text = stringResource(R.string.crew_detail_report_preview),
                    modifier = Modifier
                        .semantics { this.role = Role.Button }
                        .noRippleClickable(onClick = { actions.onOpenReport(leaderReportId) }),
                    style = SlugTypographyStyle.BodyMiniBold,
                    color = colors.neutralSubtler,
                )
            },
            actionText = stringResource(R.string.crew_detail_report_purchase),
            onAction = actions.onPurchaseLeaderReport,
        )
    }
}

/**
 * 크루원 보고서 한 개(시안 1822:14886): 작성자·시각 → 파일명 + 좋아요 → 크루장 피드백 상자.
 * 피드백은 서버에 없어 [feedbackEnabled]일 때만 보인다.
 */
@Composable
private fun MemberReportItem(
    report: CrewReport,
    role: CrewRole,
    input: CrewDetailInput,
    actions: CrewDetailActions,
    feedbackEnabled: Boolean,
) {
    val colors = SlugTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(
                    R.string.crew_comment_meta,
                    crewAuthorName(report.owner),
                    CrewFormat.relative(report.uploadedAt),
                ),
                style = SlugTypographyStyle.BodyMiniMedium,
                color = colors.neutralSubtler,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = report.fileName,
                    modifier = Modifier
                        .weight(1f)
                        .semantics { this.role = Role.Button }
                        .noRippleClickable(onClick = { actions.onOpenReport(report.id) }),
                    style = SlugTypographyStyle.BodyMediumMedium,
                    color = colors.neutral,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                CrewLikeButton(
                    count = report.likeCount,
                    isLiked = report.isLiked,
                    onClick = { actions.onToggleLike(report.id) },
                )
            }
        }
        if (feedbackEnabled) report.feedback?.let { CrewReplyBox(it) }
        if (feedbackEnabled && role == CrewRole.LEADER && report.feedback == null) {
            if (input.feedbackTargetId == report.id) {
                CrewInlineInput(
                    value = input.feedback,
                    onValueChange = actions.onFeedbackChange,
                    placeholder = stringResource(R.string.crew_detail_report_feedback_placeholder),
                    onSubmit = actions.onFeedbackSubmit,
                    enabled = !input.isBusy,
                )
            } else {
                Text(
                    text = stringResource(R.string.crew_detail_report_feedback_action),
                    modifier = Modifier
                        .semantics { this.role = Role.Button }
                        .noRippleClickable(onClick = { actions.onFeedbackStart(report.id) }),
                    style = SlugTypographyStyle.BodyMiniBold,
                    color = colors.primary,
                )
            }
        }
    }
}

/**
 * 좋아요: 하트 18 + 개수 — 매물 목록의 관심 하트와 같은 모양·색(`criticalIcon` / `iconUnselected`).
 * [onClick]이 null이면(내 보고서) 누를 수 없고 개수만 읽힌다.
 */
@Composable
fun CrewLikeButton(count: Int, isLiked: Boolean, onClick: (() -> Unit)?, modifier: Modifier = Modifier) {
    val colors = SlugTheme.colors
    val description = if (onClick != null) {
        stringResource(
            R.string.crew_detail_like_description,
            count,
            stringResource(if (isLiked) R.string.crew_detail_like_off else R.string.crew_detail_like_on),
        )
    } else {
        stringResource(R.string.crew_detail_like_count_description, count)
    }
    Row(
        modifier = modifier
            .semantics(mergeDescendants = true) {
                if (onClick != null) role = Role.Button
                contentDescription = description
            }
            .then(if (onClick != null) Modifier.noRippleClickable(onClick = onClick) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_heart),
            contentDescription = null,
            tint = if (isLiked) colors.criticalIcon else colors.iconUnselected,
            modifier = Modifier.size(18.dp),
        )
        Text(count.toString(), style = SlugTypographyStyle.BodyMicroMedium, color = colors.neutralSubtle)
    }
}

/**
 * 후기 탭(와이어프레임 "후기"): 만족도 라벨 + 작성자·시각 + 본문 + 크루장 답글.
 * 서버는 후기를 크루장 단위로 모아, 이 크루장이 다른 크루에서 받은 후기도 함께 보인다. 크루장은 답글을 단다.
 */
@Composable
fun CrewDetailReviewTab(uiState: CrewDetailUiState, actions: CrewDetailActions) {
    val colors = SlugTheme.colors
    val input = uiState.input
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        Text(
            text = stringResource(R.string.crew_detail_review_caption),
            style = SlugTypographyStyle.BodyMiniMedium,
            color = colors.neutralSubtler,
        )
        if (uiState.reviews.isEmpty()) {
            CrewEmptyText(text = stringResource(R.string.crew_detail_review_empty), horizontalPadding = 0.dp)
        }
        uiState.reviews.forEach { review ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SlugLabelSmall(
                        uiModel = SlugLabelUiModel(
                            labelStyle = if (review.satisfaction == ReviewSatisfaction.GOOD) {
                                SlugLabelStyle.Crew.Recruiting
                            } else {
                                SlugLabelStyle.Crew.Neutral
                            },
                            text = SlugText.Id(review.satisfaction.labelRes()),
                        ),
                    )
                    Text(
                        text = stringResource(
                            R.string.crew_comment_meta,
                            crewAuthorName(review.author),
                            CrewFormat.relative(review.createdAt),
                        ),
                        style = SlugTypographyStyle.BodyMiniMedium,
                        color = colors.neutralSubtler,
                    )
                }
                Text(review.content, style = SlugTypographyStyle.BodyMediumMedium, color = colors.neutral)
                review.leaderReply?.let { CrewReplyBox(it) }
                if (uiState.role == CrewRole.LEADER && review.leaderReply == null) {
                    if (input.reviewReplyTargetId == review.id) {
                        CrewInlineInput(
                            value = input.reviewReply,
                            onValueChange = actions.onReviewReplyChange,
                            placeholder = stringResource(R.string.crew_detail_reply_placeholder),
                            onSubmit = actions.onReviewReplySubmit,
                            enabled = !input.isBusy,
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.crew_comment_reply_action),
                            modifier = Modifier
                                .semantics { this.role = Role.Button }
                                .noRippleClickable(onClick = { actions.onReviewReplyStart(review.id) }),
                            style = SlugTypographyStyle.BodyMiniBold,
                            color = colors.primary,
                        )
                    }
                }
            }
        }
    }
}

fun ReviewSatisfaction.labelRes(): Int = when (this) {
    ReviewSatisfaction.GOOD -> R.string.crew_review_good
    ReviewSatisfaction.NORMAL -> R.string.crew_review_normal
    ReviewSatisfaction.BAD -> R.string.crew_review_bad
}

@Preview(widthDp = 375, heightDp = 1000)
@Composable
private fun PreviewCrewDetailReportTab() {
    SlugTheme {
        val crew = CrewPreviewData.crews().first { it.status == com.estateslug.slug.domain.crew.CrewStatus.FINISHED }
        CrewDetailReportTab(
            uiState = CrewDetailUiState(
                crew = crew,
                board = CrewPreviewData.board(crew.id),
                load = CrewDetailLoad(isLoaded = true),
                features = CrewFeatures.ALL,
            ),
            actions = CrewDetailActions(),
        )
    }
}
