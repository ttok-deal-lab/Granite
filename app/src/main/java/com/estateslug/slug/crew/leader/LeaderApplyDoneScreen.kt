package com.estateslug.slug.crew.leader

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.estateslug.slug.R
import com.estateslug.slug.crew.component.CrewCompletionContent
import com.estateslug.slug.crew.component.CrewPageScaffold
import com.estateslug.slug.ui.component.button.basic.BasicTextButton
import com.estateslug.slug.ui.theme.SlugTheme

/** 크루장 신청 완료(시안 1624:19766). 뒤로 가기도 [확인]과 같이 흐름을 닫는다 — 신청서로 되돌아가지 않게 */
@Composable
fun LeaderApplyDoneScreen(onConfirm: () -> Unit) {
    BackHandler(onBack = onConfirm)
    CrewPageScaffold(
        onBack = null,
        bottomBar = {
            BasicTextButton(
                modifier = Modifier.weight(1f),
                buttonText = stringResource(R.string.crew_confirm),
                onButtonClick = onConfirm,
            )
        },
    ) {
        CrewCompletionContent(
            title = stringResource(R.string.crew_leader_done_title),
            description = stringResource(R.string.crew_leader_done_description),
        )
    }
}

@Preview(widthDp = 375, heightDp = 812)
@Composable
private fun PreviewLeaderApplyDoneScreen() {
    SlugTheme { LeaderApplyDoneScreen(onConfirm = {}) }
}
