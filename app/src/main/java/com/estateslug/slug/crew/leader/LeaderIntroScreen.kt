package com.estateslug.slug.crew.leader

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.estateslug.slug.R
import com.estateslug.slug.crew.component.CrewPageScaffold
import com.estateslug.slug.data.crew.CrewRepository
import com.estateslug.slug.domain.crew.LeaderQualification
import com.estateslug.slug.domain.crew.LeaderStatus
import com.estateslug.slug.ui.component.button.basic.BasicTextButton
import com.estateslug.slug.ui.theme.SlugTheme
import com.estateslug.slug.ui.theme.SlugTypographyStyle
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class LeaderIntroViewModel @Inject constructor(repository: CrewRepository) : ViewModel() {
    val leaderStatus: StateFlow<LeaderStatus> = repository.leaderStatus

    init {
        // 앱이 되살아나 이 화면으로 바로 들어오면 크루장 상태를 아직 모른다 — 이미 신청한 사람이 다시 신청하지 않게 받아 둔다
        viewModelScope.launch { repository.refresh() }
    }
}

@Composable
internal fun LeaderIntroRoute(
    onBack: () -> Unit,
    onApply: () -> Unit,
    viewModel: LeaderIntroViewModel = hiltViewModel(),
) {
    val status by viewModel.leaderStatus.collectAsStateWithLifecycle()
    LeaderIntroScreen(status = status, onBack = onBack, onApply = onApply)
}

/**
 * 크루장 안내. 시안 1625:19934는 제목과 CTA만 있고 본문이 비어 있어, 경험 설계 보드(1623:13827)의
 * 크루 소개·자격 요건·이점 메모로 본문을 디자인했다. 묶음은 크루 상세의 정보 표 상자(`surfaceSunken`, 패딩 20)와
 * 같은 면을 쓰고, 항목 앞 체크는 결제 약관 목록의 체크(ic_check_20_20, `primary`)를 쓴다.
 * 신청한 적이 없을 때만 신청할 수 있고, 반려·정지 사유가 오면 본문 맨 끝에 보인다.
 */
@Composable
fun LeaderIntroScreen(
    status: LeaderStatus,
    onBack: () -> Unit,
    onApply: () -> Unit,
) {
    val colors = SlugTheme.colors
    CrewPageScaffold(
        onBack = onBack,
        bottomBar = {
            BasicTextButton(
                modifier = Modifier.weight(1f),
                buttonText = stringResource(
                    when (status.qualification) {
                        LeaderQualification.NONE -> R.string.crew_leader_intro_cta
                        LeaderQualification.PENDING -> R.string.crew_leader_intro_cta_pending
                        LeaderQualification.APPROVED -> R.string.crew_leader_intro_cta_approved
                        LeaderQualification.REJECTED -> R.string.crew_leader_intro_cta_rejected
                        LeaderQualification.SUSPENDED -> R.string.crew_leader_intro_cta_suspended
                    }
                ),
                onButtonClick = onApply,
                isDisabled = status.qualification != LeaderQualification.NONE,
            )
        },
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.crew_leader_intro_title),
                    modifier = Modifier.semantics { heading() },
                    style = SlugTypographyStyle.HeadingSmallBold,
                    color = colors.neutral,
                )
                Text(
                    text = stringResource(R.string.crew_leader_intro_subtitle),
                    style = SlugTypographyStyle.BodyMediumMedium,
                    color = colors.neutralSubtler,
                )
            }
            IntroSection(
                title = stringResource(R.string.crew_leader_intro_role_title),
                items = listOf(
                    stringResource(R.string.crew_leader_intro_role_1),
                    stringResource(R.string.crew_leader_intro_role_2),
                    stringResource(R.string.crew_leader_intro_role_3),
                ),
            )
            IntroSection(
                title = stringResource(R.string.crew_leader_intro_who_title),
                items = listOf(
                    stringResource(R.string.crew_leader_intro_who_1),
                    stringResource(R.string.crew_leader_intro_who_2),
                    stringResource(R.string.crew_leader_intro_who_3),
                ),
            )
            IntroSection(
                title = stringResource(R.string.crew_leader_intro_need_title),
                items = listOf(
                    stringResource(R.string.crew_leader_intro_need_1),
                    stringResource(R.string.crew_leader_intro_need_2),
                    stringResource(R.string.crew_leader_intro_need_3),
                ),
            )
            IntroSection(
                title = stringResource(R.string.crew_leader_intro_benefit_title),
                items = listOf(
                    stringResource(R.string.crew_leader_intro_benefit_1),
                    stringResource(R.string.crew_leader_intro_benefit_2),
                ),
            )
            Text(
                text = stringResource(R.string.crew_leader_intro_review_note),
                style = SlugTypographyStyle.BodyMiniMedium,
                color = colors.neutralSubtler,
            )
            status.reason?.let { reason ->
                Text(
                    text = stringResource(R.string.crew_leader_intro_reason, reason),
                    style = SlugTypographyStyle.BodyMiniMedium,
                    color = colors.neutralSubtler,
                )
            }
        }
    }
}

@Composable
private fun IntroSection(title: String, items: List<String>) {
    val colors = SlugTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surfaceSunken)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = title,
            modifier = Modifier.semantics { heading() },
            style = SlugTypographyStyle.BodyLargeBold,
            color = colors.neutral,
        )
        items.forEach { item ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                Icon(
                    painter = painterResource(R.drawable.ic_check_20_20),
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier
                        .padding(top = 1.dp)
                        .size(20.dp),
                )
                Text(text = item, style = SlugTypographyStyle.BodyMediumMedium, color = colors.neutral)
            }
        }
    }
}

@Preview(widthDp = 375, heightDp = 1100)
@Composable
private fun PreviewLeaderIntroScreen() {
    SlugTheme {
        LeaderIntroScreen(status = LeaderStatus(), onBack = {}, onApply = {})
    }
}
