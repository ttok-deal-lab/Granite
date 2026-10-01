package com.estateslug.slug.crew.create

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

/**
 * 크루 생성·수정 완료. 시안이 없고 경험 설계 보드(1623:13827)에 "크루 생성 완료 → [확인] 방금 만든 크루 상세페이지로"만 있어,
 * 크루장 신청 완료(1624:19766)와 같은 완료 화면 부품으로 디자인했다.
 *
 * 새 크루는 작성 중으로 만든 뒤 모집을 시작한다. 모집을 시작하지 못했으면([isPublished] false) 저장만 됐다고 알리고
 * 상세에서 [모집 시작]을 누르게 한다 — 다시 만들면 같은 크루가 둘 생긴다.
 */
@Composable
fun CrewCreateDoneScreen(isEdit: Boolean, isPublished: Boolean, onConfirm: () -> Unit) {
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
            title = stringResource(
                when {
                    isEdit -> R.string.crew_create_done_title_edit
                    !isPublished -> R.string.crew_create_done_title_draft
                    else -> R.string.crew_create_done_title
                },
            ),
            description = stringResource(
                when {
                    isEdit -> R.string.crew_create_done_description_edit
                    !isPublished -> R.string.crew_create_done_description_draft
                    else -> R.string.crew_create_done_description
                },
            ),
        )
    }
}

@Preview(widthDp = 375, heightDp = 812)
@Composable
private fun PreviewCrewCreateDoneScreen() {
    SlugTheme { CrewCreateDoneScreen(isEdit = false, isPublished = true, onConfirm = {}) }
}

@Preview(widthDp = 375, heightDp = 812)
@Composable
private fun PreviewCrewCreateDoneScreenDraft() {
    SlugTheme { CrewCreateDoneScreen(isEdit = false, isPublished = false, onConfirm = {}) }
}
