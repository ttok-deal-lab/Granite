package com.estateslug.slug.crew.detail

import android.os.SystemClock
import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.estateslug.slug.R
import com.estateslug.slug.crew.component.CrewEventQueue
import com.estateslug.slug.crew.component.messageRes
import com.estateslug.slug.crew.component.todayFlow
import com.estateslug.slug.crew.navigation.RouteCrewDetail
import com.estateslug.slug.data.crew.CrewRepository
import com.estateslug.slug.domain.crew.Crew
import com.estateslug.slug.domain.crew.CrewComment
import com.estateslug.slug.domain.crew.CrewDownload
import com.estateslug.slug.domain.crew.CrewEditScope
import com.estateslug.slug.domain.crew.CrewException
import com.estateslug.slug.domain.crew.CrewFeatures
import com.estateslug.slug.domain.crew.CrewFile
import com.estateslug.slug.domain.crew.CrewPolicy
import com.estateslug.slug.domain.crew.CrewProperty
import com.estateslug.slug.domain.crew.CrewReportBoard
import com.estateslug.slug.domain.crew.CrewReview
import com.estateslug.slug.domain.crew.CrewRole
import com.estateslug.slug.domain.crew.CrewStatus
import com.estateslug.slug.domain.crew.PaymentMethod
import com.estateslug.slug.domain.crew.PaymentPurpose
import com.estateslug.slug.domain.crew.PaymentRequest
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

enum class CrewDetailTab { INFO, REPORT, REVIEW }

enum class CrewDetailDialog { CANCEL_RECRUIT, DELETE, CANCEL_PARTICIPATION, DELETE_MY_REPORT, PUBLISH, COMPLETE }

/** 화면 안에서만 쓰는 입력·선택 상태 */
data class CrewDetailInput(
    val selectedTab: CrewDetailTab = CrewDetailTab.INFO,
    val comment: String = "",
    val replyTargetId: String? = null,
    val reply: String = "",
    val feedbackTargetId: String? = null,
    val feedback: String = "",
    val reviewReplyTargetId: String? = null,
    val reviewReply: String = "",
    val dialog: CrewDetailDialog? = null,
    val isBusy: Boolean = false,
)

/** 서버에서 크루를 받은 결과. [isLoaded] 전에는 "찾을 수 없어요"를 보이지 않는다 */
data class CrewDetailLoad(
    val isLoaded: Boolean = false,
    val failed: Boolean = false,
    /** 서버가 없는 크루라고 했다(삭제됐거나 작성 중인 남의 크루) */
    val notFound: Boolean = false,
)

data class CrewDetailUiState(
    val crew: Crew? = null,
    val comments: List<CrewComment> = emptyList(),
    val board: CrewReportBoard? = null,
    val reviews: List<CrewReview> = emptyList(),
    /** 대상 매물 이름·주소. 받기 전이거나 실패하면 비어 있다 */
    val properties: List<CrewProperty> = emptyList(),
    val input: CrewDetailInput = CrewDetailInput(),
    val load: CrewDetailLoad = CrewDetailLoad(),
    val features: CrewFeatures = CrewFeatures.SERVER,
    val today: LocalDate = LocalDate.now(),
) {
    val isLoaded: Boolean get() = load.isLoaded
    val role: CrewRole get() = crew?.myRole ?: CrewRole.GUEST

    /** 참가자(크루원·크루장)에게만 탭을 보인다. 후기는 임장이 끝난 뒤에 */
    val tabs: List<CrewDetailTab>
        get() = when {
            crew == null || role == CrewRole.GUEST -> emptyList()
            crew.status == CrewStatus.FINISHED -> CrewDetailTab.entries.toList()
            else -> listOf(CrewDetailTab.INFO, CrewDetailTab.REPORT)
        }

    val hasReviewed: Boolean get() = reviews.any { it.isMine }

    val canCancelParticipation: Boolean
        get() = crew != null && CrewPolicy.canCancelParticipation(crew, today)

    val editScope: CrewEditScope
        get() = crew?.let { CrewPolicy.editScope(it, today) } ?: CrewEditScope.NONE

    val canComplete: Boolean
        get() = crew != null && CrewPolicy.canComplete(crew, today)
}

sealed interface CrewDetailEvent {
    data class Message(@StringRes val res: Int) : CrewDetailEvent
    data class OpenPayment(val crewId: String, val purpose: PaymentPurpose) : CrewDetailEvent
    data class OpenEdit(val crewId: String) : CrewDetailEvent
    data class OpenReport(val crewId: String, val reportId: String) : CrewDetailEvent
    data class OpenReview(val crewId: String) : CrewDetailEvent

    /** 밖의 링크(보고서 템플릿)를 연다 */
    data class OpenLink(val url: String) : CrewDetailEvent
    data class Downloaded(val download: CrewDownload) : CrewDetailEvent
    data object Close : CrewDetailEvent
}

/** 입력·날짜·받기 결과·대상 매물 — 저장소 흐름과 합치기 전에 묶어 combine 인자 수를 줄인다 */
private data class DetailExtras(
    val input: CrewDetailInput,
    val today: LocalDate,
    val load: CrewDetailLoad,
    val properties: List<CrewProperty>,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class CrewDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: CrewRepository,
    clock: Clock,
) : ViewModel() {

    private val crewId: String = savedStateHandle.toRoute<RouteCrewDetail>().crewId
    private val input = MutableStateFlow(CrewDetailInput())
    private val load = MutableStateFlow(CrewDetailLoad())
    private var refreshInFlight = false

    /**
     * 마지막으로 크루를 받은 때(부팅 뒤 경과 밀리초). 이 뒤 [REFRESH_INTERVAL_MS] 안에는 화면이 다시 보여도 새로 받지 않는다.
     * 기기 시각을 바꿔도 어긋나지 않게 경과 시간으로 잰다.
     */
    private var lastLoadedAtMillis: Long? = null

    /** 대상 매물 id가 바뀔 때만 이름을 받는다. 실패하면 개수만 보인다 */
    private val properties: Flow<List<CrewProperty>> = repository.crew(crewId)
        .map { it?.propertyIds.orEmpty() }
        .distinctUntilChanged()
        .mapLatest { ids -> if (ids.isEmpty()) emptyList() else repository.properties(ids).getOrDefault(emptyList()) }
        .onStart { emit(emptyList()) }

    private val extras = combine(input, clock.todayFlow(), load, properties) { input, today, load, properties ->
        DetailExtras(input, today, load, properties)
    }

    val uiState: StateFlow<CrewDetailUiState> = combine(
        repository.crew(crewId),
        repository.comments(crewId),
        repository.reportBoard(crewId),
        repository.reviews(crewId),
        extras,
    ) { crew, comments, board, reviews, extras ->
        CrewDetailUiState(
            crew = crew,
            comments = comments,
            board = board,
            reviews = reviews,
            properties = extras.properties,
            // 참가자가 아니게 되면(참가 취소) 탭을 크루 소개로 되돌린다
            input = if (crew?.myRole == CrewRole.GUEST) extras.input.copy(selectedTab = CrewDetailTab.INFO) else extras.input,
            load = extras.load,
            features = repository.features,
            today = extras.today,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CrewDetailUiState())

    private val _events = CrewEventQueue<CrewDetailEvent>()
    val events: Flow<CrewDetailEvent> = _events.events

    private val crew: Crew? get() = uiState.value.crew

    /**
     * 크루와 댓글·보고서·후기를 서버에서 다시 받는다. 화면이 보일 때마다 부르되, 방금([REFRESH_INTERVAL_MS]) 받았으면 건너뛴다 —
     * 회전·접기·파일 선택기에서 돌아올 때마다 요청 여러 건이 다시 돌지 않게. 결제·후기·보고서 쓰기는 저장소가 바뀐 것을
     * 바로 반영하므로 돌아와서 다시 받지 않아도 된다. [force]는 [다시 시도]에서 쓴다. 받는 중이면 무시한다.
     * 받아 둔 크루가 있는데 받지 못했으면 옛 정보라고 한 번 알린다(없으면 화면이 다시 시도를 보인다).
     */
    fun refresh(force: Boolean = false) {
        if (refreshInFlight) return
        val last = lastLoadedAtMillis
        if (!force && last != null && SystemClock.elapsedRealtime() - last < REFRESH_INTERVAL_MS) return
        refreshInFlight = true
        viewModelScope.launch {
            repository.refreshCrew(crewId)
                .onSuccess {
                    lastLoadedAtMillis = SystemClock.elapsedRealtime()
                    load.value = CrewDetailLoad(isLoaded = true)
                }
                .onFailure { error ->
                    val notFound = (error as? CrewException)?.reason == CrewException.Reason.NOT_FOUND
                    // 오프라인에서 화면을 오갈 때마다 같은 안내가 쌓이지 않게, 받기에 처음 실패했을 때만 알린다
                    if (!notFound && crew != null && !load.value.failed) message(R.string.crew_detail_refresh_failed)
                    load.value = CrewDetailLoad(isLoaded = true, failed = !notFound, notFound = notFound)
                }
            refreshInFlight = false
        }
    }

    fun selectTab(tab: CrewDetailTab) = input.update { it.copy(selectedTab = tab) }

    // ---- 댓글 ----
    fun setComment(text: String) = input.update { it.copy(comment = text) }

    fun submitComment() {
        val text = input.value.comment.trim()
        if (text.isEmpty()) return
        runWrite(onSuccess = { input.update { it.copy(comment = "") } }) { repository.addComment(crewId, text) }
    }

    fun startReply(commentId: String) = input.update { it.copy(replyTargetId = commentId, reply = "") }
    fun setReply(text: String) = input.update { it.copy(reply = text) }

    fun submitReply() {
        val target = input.value.replyTargetId ?: return
        val text = input.value.reply.trim()
        if (text.isEmpty()) return
        runWrite(onSuccess = { input.update { it.copy(replyTargetId = null, reply = "") } }) {
            repository.addReply(crewId, target, text)
        }
    }

    // ---- 참가·알림 ----
    /** 유료 크루는 결제 화면으로, 무료 크루는 신청만으로 확정된다(서버 규칙) */
    fun join() {
        val current = crew ?: return
        if (current.fee > 0) {
            _events.send(CrewDetailEvent.OpenPayment(crewId, PaymentPurpose.JOIN))
            return
        }
        runWrite(onSuccess = { message(R.string.crew_detail_join_free_done) }) {
            repository.pay(
                PaymentRequest(
                    crewId = crewId,
                    purpose = PaymentPurpose.JOIN,
                    method = PaymentMethod.CARD,
                    cardCompany = null,
                    installmentMonths = 0,
                )
            ).map { }
        }
    }

    fun toggleAlarm() {
        val current = crew ?: return
        runWrite { repository.setAlarm(crewId, !current.isAlarmOn) }
    }

    fun openDialog(dialog: CrewDetailDialog) = input.update { it.copy(dialog = dialog) }
    fun dismissDialog() = input.update { it.copy(dialog = null) }

    fun confirmDialog() {
        val dialog = input.value.dialog ?: return
        input.update { it.copy(dialog = null) }
        when (dialog) {
            CrewDetailDialog.CANCEL_PARTICIPATION -> runWrite(
                onSuccess = { message(R.string.crew_detail_cancel_participation_done) },
            ) { repository.cancelParticipation(crewId) }

            CrewDetailDialog.CANCEL_RECRUIT -> runWrite(
                onSuccess = { message(R.string.crew_detail_cancel_recruit_done) },
            ) { repository.cancelRecruit(crewId) }

            CrewDetailDialog.DELETE -> runWrite(onSuccess = { _events.send(CrewDetailEvent.Close) }) {
                repository.deleteCrew(crewId)
            }

            CrewDetailDialog.DELETE_MY_REPORT -> runWrite { repository.deleteMyReport(crewId) }

            CrewDetailDialog.PUBLISH -> runWrite(onSuccess = { message(R.string.crew_detail_publish_done) }) {
                repository.publishCrew(crewId)
            }

            CrewDetailDialog.COMPLETE -> runWrite(onSuccess = { message(R.string.crew_detail_complete_done) }) {
                repository.completeCrew(crewId)
            }
        }
    }

    /** 모집 시작 전에 서버와 같은 조건(대상 매물·마감일)을 먼저 본다 — 안 되면 이유를 알리고 묻지 않는다 */
    fun requestPublish() {
        val current = crew ?: return
        if (CrewPolicy.canPublish(current, uiState.value.today)) {
            openDialog(CrewDetailDialog.PUBLISH)
        } else {
            message(R.string.crew_error_publish_invalid)
        }
    }

    /** 수정할 수 있는 범위가 없으면 안내만 한다. 모집을 시작한 뒤에는 폼이 일시·장소·안내만 연다 */
    fun edit() {
        if (uiState.value.editScope == CrewEditScope.NONE) {
            message(R.string.crew_error_edit_locked)
        } else {
            _events.send(CrewDetailEvent.OpenEdit(crewId))
        }
    }

    // ---- 임장보고서 ----
    fun downloadTemplate() = runTask({ repository.reportTemplateUrl(crewId) }) {
        _events.send(CrewDetailEvent.OpenLink(it))
    }

    fun downloadReport(reportId: String) = runTask({ repository.downloadReport(crewId, reportId) }) {
        _events.send(CrewDetailEvent.Downloaded(it))
    }

    fun uploadReport(file: CrewFile) {
        val isLeader = crew?.myRole == CrewRole.LEADER
        runWrite(onSuccess = { message(R.string.crew_detail_report_uploaded) }) {
            if (isLeader) repository.uploadLeaderReport(crewId, file) else repository.uploadMyReport(crewId, file)
        }
    }

    fun setMyReportPublic(isPublic: Boolean) = runWrite { repository.setMyReportPublic(crewId, isPublic) }
    fun toggleLike(reportId: String) = runWrite { repository.toggleReportLike(crewId, reportId) }
    fun openReport(reportId: String) = _events.send(CrewDetailEvent.OpenReport(crewId, reportId))
    fun purchaseLeaderReport() = _events.send(CrewDetailEvent.OpenPayment(crewId, PaymentPurpose.LEADER_REPORT))

    fun startFeedback(reportId: String) = input.update { it.copy(feedbackTargetId = reportId, feedback = "") }
    fun setFeedback(text: String) = input.update { it.copy(feedback = text) }

    fun submitFeedback() {
        val target = input.value.feedbackTargetId ?: return
        val text = input.value.feedback.trim()
        if (text.isEmpty()) return
        runWrite(onSuccess = { input.update { it.copy(feedbackTargetId = null, feedback = "") } }) {
            repository.addReportFeedback(crewId, target, text)
        }
    }

    // ---- 후기 ----
    fun writeReview() = _events.send(CrewDetailEvent.OpenReview(crewId))

    fun startReviewReply(reviewId: String) = input.update { it.copy(reviewReplyTargetId = reviewId, reviewReply = "") }
    fun setReviewReply(text: String) = input.update { it.copy(reviewReply = text) }

    fun submitReviewReply() {
        val target = input.value.reviewReplyTargetId ?: return
        val text = input.value.reviewReply.trim()
        if (text.isEmpty()) return
        runWrite(onSuccess = { input.update { it.copy(reviewReplyTargetId = null, reviewReply = "") } }) {
            repository.replyToReview(crewId, target, text)
        }
    }

    private fun message(@StringRes res: Int) {
        _events.send(CrewDetailEvent.Message(res))
    }

    /** 쓰기 요청 한 건. 진행 중에는 다른 쓰기를 막아 중복 요청을 피한다 */
    private fun runWrite(onSuccess: () -> Unit = {}, block: suspend () -> Result<Unit>) {
        runTask(block) { onSuccess() }
    }

    /** 값을 돌려받는 요청 한 건(내려받기 등). 쓰기와 같은 진행 중 표시를 써서 겹쳐 누르지 않게 한다 */
    private fun <T> runTask(block: suspend () -> Result<T>, onSuccess: (T) -> Unit) {
        if (input.value.isBusy) return
        input.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            block().onSuccess(onSuccess).onFailure { message(it.messageRes()) }
            input.update { it.copy(isBusy = false) }
        }
    }

    private companion object {
        const val REFRESH_INTERVAL_MS = 30_000L
    }
}
