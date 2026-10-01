package com.estateslug.slug.crew.report

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.estateslug.slug.R
import com.estateslug.slug.crew.component.CrewEventQueue
import com.estateslug.slug.crew.component.CrewFormField
import com.estateslug.slug.crew.component.CrewPageScaffold
import com.estateslug.slug.crew.component.messageRes
import com.estateslug.slug.crew.detail.labelRes
import com.estateslug.slug.crew.navigation.RouteCrewReview
import com.estateslug.slug.crew.navigation.rememberResumedGuard
import com.estateslug.slug.data.crew.CrewRepository
import com.estateslug.slug.domain.crew.ReviewSatisfaction
import com.estateslug.slug.home.bottomsheet.FilterChip
import com.estateslug.slug.ui.component.button.basic.BasicTextButton
import com.estateslug.slug.ui.component.input.SlugTextArea
import com.estateslug.slug.ui.theme.SlugTheme
import com.estateslug.slug.ui.theme.SlugTypographyStyle
import com.estateslug.slug.crew.component.CollectCrewEvents
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ReviewUiState(
    val crewTitle: String = "",
    val satisfaction: ReviewSatisfaction? = null,
    val content: String = "",
    val isSubmitting: Boolean = false,
) {
    val canSubmit: Boolean get() = satisfaction != null && content.trim().length >= MIN_LENGTH && !isSubmitting

    companion object {
        const val MIN_LENGTH = 5
    }
}

sealed interface ReviewEvent {
    data object Done : ReviewEvent
    data class Message(val res: Int) : ReviewEvent
}

@HiltViewModel
class CrewReviewViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: CrewRepository,
) : ViewModel() {
    private val crewId = savedStateHandle.toRoute<RouteCrewReview>().crewId
    private val input = MutableStateFlow(ReviewUiState())

    val uiState: StateFlow<ReviewUiState> =
        combine(repository.crew(crewId).map { it?.title.orEmpty() }, input) { title, state -> state.copy(crewTitle = title) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReviewUiState())

    private val _events = CrewEventQueue<ReviewEvent>()
    val events: Flow<ReviewEvent> = _events.events

    init {
        // 후기는 내 참가 신청에 묶인다 — 앱이 되살아나 이 화면부터 열려도 신청을 알도록 받아 둔다
        viewModelScope.launch { repository.refreshCrew(crewId) }
    }

    fun select(satisfaction: ReviewSatisfaction) = input.update { it.copy(satisfaction = satisfaction) }
    fun setContent(text: String) = input.update { it.copy(content = text) }

    fun submit() {
        val state = uiState.value
        val satisfaction = state.satisfaction ?: return
        if (!state.canSubmit) return
        input.update { it.copy(isSubmitting = true) }
        viewModelScope.launch {
            // 성공하면 제출 중 표시를 그대로 둔다 — 화면이 닫히는 동안 [등록]이 다시 눌려 후기가 두 번 가지 않게
            repository.writeReview(crewId, satisfaction, state.content)
                .onSuccess { _events.send(ReviewEvent.Done) }
                .onFailure { error ->
                    input.update { it.copy(isSubmitting = false) }
                    _events.send(ReviewEvent.Message(error.messageRes()))
                }
        }
    }
}

@Composable
internal fun CrewReviewRoute(
    onBack: () -> Unit,
    /** 등록을 마쳤을 때. 사용자가 먼저 뒤로 갔으면 아무것도 하지 않는 닫기여야 한다(CrewNavHost) */
    onDone: () -> Unit,
    viewModel: CrewReviewViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val guard = rememberResumedGuard()
    CollectCrewEvents(viewModel.events) { event ->
        when (event) {
            ReviewEvent.Done -> {
                Toast.makeText(context, context.getString(R.string.crew_review_done), Toast.LENGTH_SHORT).show()
                onDone()
            }
            is ReviewEvent.Message -> Toast.makeText(context, context.getString(event.res), Toast.LENGTH_SHORT).show()
        }
    }
    CrewReviewScreen(
        uiState = uiState,
        onBack = { guard(onBack) },
        onSelect = viewModel::select,
        onContentChange = viewModel::setContent,
        onSubmit = { guard(viewModel::submit) },
    )
}

/**
 * 후기 쓰기(와이어프레임 임장 후 "후기 작성"). 별점 같은 새 모양 대신 앱의 선택 칩(작은 크기) 세 개로 만족도를 고르고,
 * 크루 만들기와 같은 폼 필드·여러 줄 입력칸으로 본문을 받는다.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CrewReviewScreen(
    uiState: ReviewUiState,
    onBack: () -> Unit,
    onSelect: (ReviewSatisfaction) -> Unit,
    onContentChange: (String) -> Unit,
    onSubmit: () -> Unit,
) {
    val colors = SlugTheme.colors
    CrewPageScaffold(
        onBack = onBack,
        title = stringResource(R.string.crew_review_title),
        bottomBar = {
            BasicTextButton(
                modifier = Modifier.weight(1f),
                buttonText = stringResource(R.string.crew_submit),
                onButtonClick = onSubmit,
                isDisabled = !uiState.canSubmit,
            )
        },
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.crew_review_heading),
                    modifier = Modifier.semantics { heading() },
                    style = SlugTypographyStyle.HeadingSmallBold,
                    color = colors.neutral,
                )
                Text(uiState.crewTitle, style = SlugTypographyStyle.BodyMediumMedium, color = colors.neutralSubtler)
            }
            CrewFormField(label = stringResource(R.string.crew_review_satisfaction), required = true) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReviewSatisfaction.entries.forEach { option ->
                        FilterChip(
                            chipText = stringResource(option.labelRes()),
                            isSelected = uiState.satisfaction == option,
                            onClick = { onSelect(option) },
                            compact = true,
                        )
                    }
                }
            }
            CrewFormField(
                label = stringResource(R.string.crew_review_content),
                required = true,
                helper = stringResource(R.string.crew_review_content_helper),
            ) {
                SlugTextArea(
                    value = uiState.content,
                    onValueChange = onContentChange,
                    placeholder = stringResource(R.string.crew_review_content_placeholder),
                )
            }
        }
    }
}

@Preview(widthDp = 375, heightDp = 812)
@Composable
private fun PreviewCrewReviewScreen() {
    SlugTheme {
        CrewReviewScreen(
            uiState = ReviewUiState(crewTitle = "관악구 봉천동 일대 임장", satisfaction = ReviewSatisfaction.GOOD),
            onBack = {}, onSelect = {}, onContentChange = {}, onSubmit = {},
        )
    }
}
