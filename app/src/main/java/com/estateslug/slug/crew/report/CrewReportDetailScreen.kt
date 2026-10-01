package com.estateslug.slug.crew.report

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.estateslug.slug.R
import com.estateslug.slug.crew.component.CrewEmptyText
import com.estateslug.slug.crew.component.CrewEventQueue
import com.estateslug.slug.crew.component.CrewFormat
import com.estateslug.slug.crew.component.CrewPageScaffold
import com.estateslug.slug.crew.component.crewAuthorName
import com.estateslug.slug.crew.component.messageRes
import com.estateslug.slug.crew.component.showCrewDownload
import com.estateslug.slug.crew.detail.CrewLikeButton
import com.estateslug.slug.crew.navigation.RouteCrewReportDetail
import com.estateslug.slug.data.crew.CrewRepository
import com.estateslug.slug.domain.crew.CrewAuthor
import com.estateslug.slug.domain.crew.CrewDownload
import com.estateslug.slug.domain.crew.CrewReportBoard
import com.estateslug.slug.domain.crew.CrewRole
import com.estateslug.slug.domain.crew.LeaderReportStatus
import com.estateslug.slug.ui.component.button.basic.BasicTextButton
import com.estateslug.slug.ui.component.dialog.OneButtonAlertDialog
import com.estateslug.slug.ui.component.icon.ListEmptyIcon
import com.estateslug.slug.ui.theme.SlugTheme
import com.estateslug.slug.ui.theme.SlugTypographyStyle
import com.estateslug.slug.util.noRippleClickable
import com.estateslug.slug.crew.component.CollectCrewEvents
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import javax.inject.Inject

/** 상세에 보일 보고서 한 개. 크루장 보고서와 크루원 보고서를 한 모양으로 맞춘다 */
data class ReportView(
    val crewId: String,
    val crewTitle: String,
    val reportId: String,
    val fileName: String,
    val owner: CrewAuthor,
    val uploadedAt: LocalDateTime?,
    val likeCount: Int,
    val isLiked: Boolean,
    /** 아직 사지 않은 크루장 보고서 — 미리보기만 */
    val isPreview: Boolean,
    /** 사기 전에 보이는 목차·핵심 결론(서버 미리보기). 없으면 안내 문구만 */
    val previewText: String?,
    val price: Int,
    /** 내가 올린 보고서 — 좋아요는 누를 수 없고 개수만 본다 */
    val isMine: Boolean,
)

sealed interface ReportDetailEvent {
    data class Message(@StringRes val res: Int) : ReportDetailEvent
    data class Downloaded(val download: CrewDownload) : ReportDetailEvent
}

@HiltViewModel
class CrewReportDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: CrewRepository,
) : ViewModel() {
    private val route = savedStateHandle.toRoute<RouteCrewReportDetail>()

    /** 홈의 보고서 탭에서 바로 들어오면 크루를 아직 받지 않았다 — 받기 전에는 "찾을 수 없어요"를 보이지 않는다 */
    private val loaded = MutableStateFlow(false)
    private var downloadInFlight = false
    private var likeInFlight = false

    /** null = 아직 모름(로딩), Result.failure = 보고서 없음 */
    val report: StateFlow<Result<ReportView>?> = combine(
        repository.crew(route.crewId),
        repository.reportBoard(route.crewId),
        loaded,
    ) { crew, board, loaded ->
        if (crew == null || board == null) {
            return@combine if (loaded) Result.failure(NoSuchElementException()) else null
        }
        if (route.reportId == CrewReportBoard.LEADER_REPORT_ID) {
            val leader = board.leaderReport
            if (leader.status != LeaderReportStatus.PUBLISHED) return@combine Result.failure(NoSuchElementException())
            val isMember = crew.myRole == CrewRole.MEMBER
            Result.success(
                ReportView(
                    crewId = crew.id, crewTitle = crew.title, reportId = route.reportId,
                    fileName = leader.fileName.orEmpty(),
                    owner = CrewAuthor(crew.leader.id, crew.leader.name, CrewRole.LEADER, isMe = crew.myRole == CrewRole.LEADER),
                    uploadedAt = null, likeCount = leader.likeCount, isLiked = leader.isLiked,
                    isPreview = crew.myRole != CrewRole.LEADER && !leader.isPurchased,
                    previewText = leader.previewText,
                    price = leader.priceFor(isMember),
                    isMine = crew.myRole == CrewRole.LEADER,
                )
            )
        } else {
            val report = (listOfNotNull(board.myReport) + board.memberReports).find { it.id == route.reportId }
                ?: return@combine Result.failure(NoSuchElementException())
            Result.success(
                ReportView(
                    crewId = crew.id, crewTitle = crew.title, reportId = report.id, fileName = report.fileName,
                    owner = report.owner, uploadedAt = report.uploadedAt, likeCount = report.likeCount,
                    isLiked = report.isLiked, isPreview = false, previewText = null, price = 0,
                    isMine = report.id == board.myReport?.id,
                )
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _events = CrewEventQueue<ReportDetailEvent>()
    val events: Flow<ReportDetailEvent> = _events.events

    init {
        viewModelScope.launch {
            repository.refreshCrew(route.crewId)
            loaded.value = true
        }
    }

    /** 요청이 끝나기 전에 다시 누르면 무시한다 — 좋아요·취소가 겹쳐 뒤집히지 않게 */
    fun toggleLike() {
        if (likeInFlight) return
        likeInFlight = true
        viewModelScope.launch {
            repository.toggleReportLike(route.crewId, route.reportId)
                .onFailure { _events.send(ReportDetailEvent.Message(it.messageRes())) }
            likeInFlight = false
        }
    }

    /** 다운로드 폴더에 저장한다. 받는 중에 또 누르면 무시한다 */
    fun download() {
        if (downloadInFlight) return
        downloadInFlight = true
        viewModelScope.launch {
            repository.downloadReport(route.crewId, route.reportId)
                .onSuccess { _events.send(ReportDetailEvent.Downloaded(it)) }
                .onFailure { _events.send(ReportDetailEvent.Message(it.messageRes())) }
            downloadInFlight = false
        }
    }
}

@Composable
internal fun CrewReportDetailRoute(
    onBack: () -> Unit,
    onPurchase: (crewId: String) -> Unit,
    viewModel: CrewReportDetailViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val report by viewModel.report.collectAsStateWithLifecycle()
    CollectCrewEvents(viewModel.events) { event ->
        when (event) {
            is ReportDetailEvent.Message -> Toast.makeText(context, context.getString(event.res), Toast.LENGTH_SHORT).show()
            is ReportDetailEvent.Downloaded -> context.showCrewDownload(event.download)
        }
    }
    CrewReportDetailScreen(
        report = report,
        onBack = onBack,
        onDownload = viewModel::download,
        onToggleLike = viewModel::toggleLike,
        onPurchase = onPurchase,
    )
}

/**
 * 임장보고서 상세(와이어프레임 1820:2848 "내임장보고서 상세"·"크루장 보고서 상세"): 상단 [다운로드] → 작성자·크루 →
 * 문서 자리(A4 비율, `surfaceSunken`) → 좋아요 → 무단 배포 안내. 사지 않은 크루장 보고서는 미리보기 안내와 [구매하기].
 * 캡처하면 경고한다(Android 14 이상, 와이어프레임 "캡쳐했을때 알림").
 */
@Composable
fun CrewReportDetailScreen(
    report: Result<ReportView>?,
    onBack: () -> Unit,
    onDownload: () -> Unit,
    onToggleLike: () -> Unit,
    onPurchase: (crewId: String) -> Unit,
) {
    val colors = SlugTheme.colors
    val view = report?.getOrNull()
    var showCaptureWarning by remember { mutableStateOf(false) }
    ScreenCaptureEffect(onCaptured = { showCaptureWarning = true })

    CrewPageScaffold(
        onBack = onBack,
        title = view?.fileName.orEmpty(),
        topBarTrailing = if (view != null && !view.isPreview) {
            {
                Text(
                    text = stringResource(R.string.crew_report_detail_download),
                    modifier = Modifier
                        .semantics { role = Role.Button }
                        .noRippleClickable(onClick = onDownload),
                    style = SlugTypographyStyle.BodySmallBold,
                    color = colors.primary,
                )
            }
        } else null,
        bottomBar = if (view != null && view.isPreview) {
            {
                BasicTextButton(
                    modifier = Modifier.weight(1f),
                    buttonText = stringResource(R.string.crew_report_detail_purchase, CrewFormat.won(view.price)),
                    onButtonClick = { onPurchase(view.crewId) },
                )
            }
        } else null,
    ) {
        when {
            report == null -> Unit
            view == null -> CrewEmptyText(text = stringResource(R.string.crew_report_not_found), modifier = Modifier.padding(vertical = 12.dp))
            else -> Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(view.crewTitle, style = SlugTypographyStyle.BodyMediumBold, color = colors.neutral)
                    val ownerName = crewAuthorName(view.owner)
                    Text(
                        text = if (view.uploadedAt != null) {
                            stringResource(R.string.crew_report_detail_owner, ownerName, CrewFormat.relative(view.uploadedAt))
                        } else {
                            ownerName
                        },
                        style = SlugTypographyStyle.BodyMiniMedium,
                        color = colors.neutralSubtler,
                    )
                }
                if (view.isPreview && view.previewText != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.crew_report_detail_preview_title),
                            style = SlugTypographyStyle.BodyMediumBold,
                            color = colors.neutral,
                        )
                        Text(view.previewText, style = SlugTypographyStyle.BodyMiniMedium, color = colors.neutral)
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f / 1.414f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.surfaceSunken),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ListEmptyIcon(modifier = Modifier.size(50.dp))
                        Text(
                            text = stringResource(
                                if (view.isPreview) R.string.crew_report_detail_preview_notice
                                else R.string.crew_report_detail_viewer_placeholder,
                            ),
                            style = SlugTypographyStyle.BodySmallMedium,
                            color = colors.neutralSubtler,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                CrewLikeButton(count = view.likeCount, isLiked = view.isLiked, onClick = onToggleLike.takeUnless { view.isMine })
                Text(
                    text = stringResource(R.string.crew_report_detail_copyright),
                    style = SlugTypographyStyle.BodyTinyMedium,
                    color = colors.neutralSubtler,
                )
            }
        }
    }

    if (showCaptureWarning) {
        Dialog(onDismissRequest = { showCaptureWarning = false }) {
            OneButtonAlertDialog(
                title = stringResource(R.string.crew_report_capture_title),
                description = stringResource(R.string.crew_report_capture_description),
                buttonText = stringResource(R.string.crew_confirm),
                onButtonClick = { showCaptureWarning = false },
            )
        }
    }
}

/** 화면 캡처 감지(API 34+ Activity.ScreenCaptureCallback). 그보다 낮은 기기에서는 아무것도 하지 않는다 */
@Composable
private fun ScreenCaptureEffect(onCaptured: () -> Unit) {
    val activity = LocalContext.current.findActivity()
    DisposableEffect(activity) {
        if (activity == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return@DisposableEffect onDispose { }
        }
        val callback = Activity.ScreenCaptureCallback { onCaptured() }
        activity.registerScreenCaptureCallback(activity.mainExecutor, callback)
        onDispose { activity.unregisterScreenCaptureCallback(callback) }
    }
}

private fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}
