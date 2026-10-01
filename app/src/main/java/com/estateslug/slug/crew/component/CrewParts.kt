package com.estateslug.slug.crew.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.estateslug.slug.R
import com.estateslug.slug.domain.crew.CrewAuthor
import com.estateslug.slug.domain.crew.CrewComment
import com.estateslug.slug.domain.crew.CrewLeader
import com.estateslug.slug.domain.crew.CrewReply
import com.estateslug.slug.domain.crew.CrewRole
import com.estateslug.slug.ui.component.icon.CheckCircleIcon
import com.estateslug.slug.ui.component.input.SlugTextField
import com.estateslug.slug.ui.theme.SlugTheme
import com.estateslug.slug.ui.theme.SlugTypographyStyle
import com.estateslug.slug.util.blockingClickable
import com.estateslug.slug.util.noRippleClickable

/** 정보 표 상자(시안 1686:3393): 바탕 `surfaceSunken`, 패딩 20, 행 간격 16, 라벨 16/22 Bold 폭 60 + 값 16/22 Medium */
@Composable
fun CrewInfoTable(rows: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    val colors = SlugTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surfaceSunken)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        rows.forEach { (label, value) ->
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(
                    text = label,
                    // 큰 글꼴 배율에서 잘리지 않게 최소 폭만 준다
                    modifier = Modifier.widthIn(min = 60.dp),
                    style = SlugTypographyStyle.BodyMediumBold,
                    color = colors.neutral,
                )
                Text(text = value, style = SlugTypographyStyle.BodyMediumMedium, color = colors.neutral)
            }
        }
    }
}

/** 원형 프로필 자리. 사진이 없으면 `neutralMuted` 원(시안 크루장 59, 답글 32) */
@Composable
fun CrewAvatar(size: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(SlugTheme.colors.neutralMuted),
    )
}

/**
 * 크루장 행(패딩 20, 간격 12): 아바타 59 + 이름 16/22 Bold + 평점 14/18 Medium + 소개 14/18 Medium(두 줄).
 * 서버 크루장 프로필을 받기 전에는 이름 대신 "크루장"을 보이고, 후기가 없으면 평점 줄을 뺀다.
 */
@Composable
fun CrewLeaderRow(leader: CrewLeader, modifier: Modifier = Modifier) {
    val colors = SlugTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CrewAvatar(59.dp)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = leader.name.ifBlank { stringResource(R.string.crew_role_leader) },
                style = SlugTypographyStyle.BodyMediumBold,
                color = colors.neutral,
            )
            leader.rating?.let { rating ->
                Text(
                    text = stringResource(R.string.crew_leader_rating, rating, leader.reviewCount),
                    style = SlugTypographyStyle.BodyMiniMedium,
                    color = colors.neutralSubtle,
                )
            }
            if (leader.headline.isNotBlank()) {
                Text(
                    text = leader.headline,
                    style = SlugTypographyStyle.BodyMiniMedium,
                    color = colors.neutralSubtler,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * 작성자 표기: 크루장 글은 "[크루장] 이름"(시안 1822:2696). 서버는 이름을 주지 않아, 이름이 없으면 역할로 부른다 —
 * 크루장 "크루장", 크루원 "크루원", 그 밖에는 "회원". 내 글은 "나"다.
 */
@Composable
fun crewAuthorName(author: CrewAuthor): String {
    val name = when {
        author.name.isNotBlank() -> author.name
        author.isMe -> stringResource(R.string.crew_role_me)
        author.role == CrewRole.LEADER -> return stringResource(R.string.crew_role_leader)
        author.role == CrewRole.MEMBER -> return stringResource(R.string.crew_role_member)
        else -> return stringResource(R.string.crew_role_guest)
    }
    return if (author.role == CrewRole.LEADER) stringResource(R.string.crew_author_leader_prefix, name) else name
}

/**
 * 댓글 한 개(시안 1686:3393): 메타 14/18 Medium + 본문 16/22 Medium(둘 다 `neutralSubtler`, 간격 8),
 * 아래로 답글 상자. [onReplyClick]이 있으면 "답글 달기"를 보인다(크루장만, 크루장 댓글 제외).
 */
@Composable
fun CrewCommentItem(
    comment: CrewComment,
    modifier: Modifier = Modifier,
    onReplyClick: (() -> Unit)? = null,
    replyEditor: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val colors = SlugTheme.colors
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = if (comment.isDeleted) {
                    CrewFormat.relative(comment.createdAt)
                } else {
                    stringResource(
                        R.string.crew_comment_meta,
                        crewAuthorName(comment.author),
                        CrewFormat.relative(comment.createdAt),
                    )
                },
                style = SlugTypographyStyle.BodyMiniMedium,
                color = colors.neutralSubtler,
            )
            Text(
                text = if (comment.isDeleted) stringResource(R.string.crew_comment_deleted) else comment.content,
                style = SlugTypographyStyle.BodyMediumMedium,
                color = colors.neutralSubtler,
            )
        }
        comment.replies.forEach { CrewReplyBox(it) }
        if (onReplyClick != null && replyEditor == null) {
            Text(
                text = stringResource(R.string.crew_comment_reply_action),
                modifier = Modifier
                    .semantics { role = Role.Button }
                    .noRippleClickable(onClick = onReplyClick),
                style = SlugTypographyStyle.BodyMiniBold,
                color = colors.primary,
            )
        }
        replyEditor?.invoke(this)
    }
}

/** 답글·피드백 상자: 바탕 `neutralLight`(바탕 위 패널), 패딩 20/12, 아바타 32 + 이름 14/18 Bold + 본문 14/18 Medium */
@Composable
fun CrewReplyBox(reply: CrewReply, modifier: Modifier = Modifier) {
    val colors = SlugTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.neutralLight)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CrewAvatar(32.dp)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(crewAuthorName(reply.author), style = SlugTypographyStyle.BodyMiniBold, color = colors.neutral)
            Text(reply.content, style = SlugTypographyStyle.BodyMiniMedium, color = colors.neutralSubtler)
        }
    }
}

/** 한 줄 입력 + 오른쪽 [등록](값이 있을 때만). 댓글·답글·피드백 입력에 쓴다 */
@Composable
fun CrewInlineInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    SlugTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = placeholder,
        modifier = modifier,
        enabled = enabled,
        showClearButton = false,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
        keyboardActions = KeyboardActions(onSend = { if (value.isNotBlank()) onSubmit() }),
        trailing = if (value.isNotBlank()) {
            {
                Text(
                    text = stringResource(R.string.crew_submit),
                    modifier = Modifier
                        .semantics { role = Role.Button }
                        .noRippleClickable(onClick = onSubmit),
                    style = SlugTypographyStyle.BodySmallBold,
                    color = SlugTheme.colors.primary,
                )
            }
        } else null,
    )
}

/**
 * 보고서 행(시안 1822:7228·1822:2797): 크루 카드 컨테이너 + 왼쪽 제목 14 + 오른쪽 동작 글자.
 * 동작이 없으면 [actionText]를 null로 둔다.
 */
@Composable
fun CrewReportRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    actionText: String? = null,
    actionEnabled: Boolean = true,
    onAction: () -> Unit = {},
    onClick: (() -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val colors = SlugTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .crewCardContainer(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = SlugTypographyStyle.BodyMiniMedium,
                color = colors.neutral,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(subtitle, style = SlugTypographyStyle.BodyTinyMedium, color = colors.neutralSubtler)
            }
        }
        trailing?.invoke(this)
        if (actionText != null) {
            Text(
                text = actionText,
                modifier = Modifier
                    .semantics { role = Role.Button }
                    .blockingClickable(onClick = onAction, enable = actionEnabled),
                style = SlugTypographyStyle.BodyMiniBold,
                color = if (actionEnabled) colors.primary else colors.neutralDisabled,
            )
        }
    }
}

/** 값이 있을 때만 입력칸 오른쪽에 붙이는 단위("명", "원", "년", "만원"). 비어 있으면 자리표시만 보인다 */
fun crewUnitSuffix(value: String, unit: String): (@Composable RowScope.() -> Unit)? =
    if (value.isEmpty()) null else {
        { Text(unit, style = SlugTypographyStyle.BodyMediumMedium, color = SlugTheme.colors.neutral) }
    }

/** 폼 필드: 라벨 14/18 Bold + 필수 "*" `critical`(시안의 외부 부품 색을 토큰으로 통일) + 도움말 15/20 Medium + 입력 */
@Composable
fun CrewFormField(
    label: String,
    modifier: Modifier = Modifier,
    required: Boolean = false,
    helper: String? = null,
    spacing: androidx.compose.ui.unit.Dp = 12.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = SlugTheme.colors
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(spacing)) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = SlugTypographyStyle.BodyMiniBold, color = colors.neutral)
            if (required) {
                Text(
                    text = stringResource(R.string.crew_required_mark),
                    style = SlugTypographyStyle.BodyMiniBold,
                    color = colors.critical,
                )
            }
        }
        if (helper != null) {
            Text(helper, style = SlugTypographyStyle.BodySmallMedium, color = colors.neutralSubtler)
        }
        content()
    }
}

/**
 * 고르기 상자(드롭다운 모양, 시안 1687:12788): 바탕 `neutralLight`, 높이 48 이상, 패딩 왼 16·오른 12,
 * 모서리 8, 값 16/22 Medium, 오른쪽 아래 꺾쇠 24. 누르면 시트·선택 화면을 연다.
 */
@Composable
fun CrewSelectBox(
    value: String?,
    placeholder: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leading: (@Composable RowScope.() -> Unit)? = null,
    iconRes: Int = R.drawable.ic_caret_down_24_24,
) {
    val colors = SlugTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(colors.neutralLight)
            .semantics { role = Role.Button }
            .blockingClickable(onClick = onClick)
            .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        leading?.invoke(this)
        Text(
            text = value ?: placeholder,
            modifier = Modifier.weight(1f),
            style = SlugTypographyStyle.BodyMediumMedium,
            color = if (value == null) colors.neutralSubtle else colors.neutral,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = colors.neutral,
            modifier = Modifier.size(if (iconRes == R.drawable.ic_calendar_20_20) 20.dp else 24.dp),
        )
    }
}

/** 완료 체크 그림 120: 바깥 원 `primaryLight` + 안쪽 [CheckCircleIcon]. 시안은 PNG라 벡터로 다시 그렸다 */
@Composable
fun CrewSuccessCheck(modifier: Modifier = Modifier) {
    Box(modifier = modifier.size(120.dp), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .size(108.dp)
                .clip(CircleShape)
                .background(SlugTheme.colors.primaryLight),
        )
        CheckCircleIcon(checked = true, modifier = Modifier.size(84.dp))
    }
}

/**
 * 완료 화면 본문(신청 완료 1624:19766, 결제 완료 1687:12940): 체크 120 → 제목 24/32 Bold → 설명 16/22 Medium,
 * 가운데 정렬, 묶음 간격 32. [extra]에 결제 정보 상자 같은 부가 내용을 둔다.
 */
@Composable
fun CrewCompletionContent(
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    extra: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val colors = SlugTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(32.dp),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            CrewSuccessCheck()
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = title,
                    style = SlugTypographyStyle.HeadingSmallBold,
                    color = colors.neutral,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = description,
                    style = SlugTypographyStyle.BodyMediumMedium,
                    color = colors.neutralSubtler,
                    textAlign = TextAlign.Center,
                )
            }
        }
        extra?.invoke(this)
    }
}

/** 결제 정보 같은 요약 상자: 바탕 `neutralLight`, 모서리 8, 패딩 20, 행 간격 20. 행은 라벨 왼쪽·값 오른쪽 17/24 Medium */
@Composable
fun CrewSummaryBox(rows: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    val colors = SlugTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(colors.neutralLight)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        rows.forEach { (label, value) ->
            // 라벨은 제 폭을 지키고 값이 남은 폭에서 줄바꿈한다 — 긴 상품명이 라벨을 한 글자 폭으로 누르지 않게
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(
                    text = label,
                    style = SlugTypographyStyle.BodyLargeMedium,
                    color = colors.neutralSubtler,
                    maxLines = 1,
                )
                Text(
                    text = value,
                    modifier = Modifier.weight(1f),
                    style = SlugTypographyStyle.BodyLargeMedium,
                    color = colors.neutral,
                    textAlign = TextAlign.End,
                )
            }
        }
    }
}

/** 제목 + 개수(시안 "댓글 120", "임장보고서 6"): 16/22 Bold, 개수만 `primary` */
@Composable
fun CrewCountTitle(title: String, count: Int, modifier: Modifier = Modifier) {
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = SlugTypographyStyle.BodyMediumBold, color = SlugTheme.colors.neutral)
        Text(count.toString(), style = SlugTypographyStyle.BodyMediumBold, color = SlugTheme.colors.primary)
    }
}

