package com.estateslug.slug.crew.home

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.estateslug.slug.crew.component.CrewEventQueue
import com.estateslug.slug.crew.component.messageRes
import com.estateslug.slug.crew.component.todayFlow
import com.estateslug.slug.data.crew.CrewRepository
import com.estateslug.slug.domain.crew.Crew
import com.estateslug.slug.domain.crew.CrewDownload
import com.estateslug.slug.domain.crew.CrewFeatures
import com.estateslug.slug.domain.crew.CrewPolicy
import com.estateslug.slug.domain.crew.CrewRole
import com.estateslug.slug.domain.crew.CrewStatus
import com.estateslug.slug.domain.crew.LeaderStatus
import com.estateslug.slug.domain.crew.MyReportItem
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

enum class CrewHomeTab { CREW, REPORT }

data class CrewHomeUiState(
    val leaderStatus: LeaderStatus = LeaderStatus(),
    val features: CrewFeatures = CrewFeatures.SERVER,
    /** 내가 크루장인 크루 — 시안 "내가 모집중인 크루"(가로 목록) */
    val leadingCrews: List<Crew> = emptyList(),
    /** 내가 결제해 참가한 크루(종료 포함 — 임장 후 보고서로 들어가는 길) */
    val joinedCrews: List<Crew> = emptyList(),
    /** 다른 크루장의 모집중·모집완료 크루 */
    val ongoingCrews: List<Crew> = emptyList(),
    /** 모집 시작 3일 전부터 노출되는 모집예정 크루(목 저장소만) */
    val upcomingCrews: List<Crew> = emptyList(),
    val myReports: List<MyReportItem> = emptyList(),
    val selectedTab: CrewHomeTab = CrewHomeTab.CREW,
    /** 카드의 D-day 기준일. 자정이 지나면 바뀐다 */
    val today: LocalDate = LocalDate.MIN,
    /** 서버에서 한 번이라도 받아 봤다(성공·실패 모두) — 그 전에는 "아직 없어요"를 보이지 않는다 */
    val isLoaded: Boolean = false,
    /** 마지막으로 받기에 실패했다. 보일 목록이 없으면 다시 시도를 보인다 */
    val loadFailed: Boolean = false,
    /** 임장보고서 탭을 한 번이라도 받아 봤다 — 그 전에는 "없어요"를 보이지 않는다 */
    val reportsLoaded: Boolean = false,
)

sealed interface CrewHomeEvent {
    data class Message(@StringRes val res: Int) : CrewHomeEvent
    data class Downloaded(val download: CrewDownload) : CrewHomeEvent
}

/** 받기 상태 — 탭 선택과 함께 한 흐름으로 묶어 combine 인자 수를 줄인다 */
private data class HomeLoad(
    val tab: CrewHomeTab = CrewHomeTab.CREW,
    val isLoaded: Boolean = false,
    val failed: Boolean = false,
    val reportsLoaded: Boolean = false,
)

@HiltViewModel
class CrewHomeViewModel @Inject constructor(
    private val repository: CrewRepository,
    clock: Clock,
) : ViewModel() {

    private val load = MutableStateFlow(HomeLoad())
    private var refreshInFlight = false
    private var downloadInFlight = false

    /** 알림 요청이 끝나기 전에 다시 누르면 무시한다 — 같은 값을 두 번 보내 결과가 뒤집히지 않게 */
    private val alarmInFlight = mutableSetOf<String>()

    val uiState: StateFlow<CrewHomeUiState> = combine(
        repository.leaderStatus,
        repository.crews,
        repository.myReports,
        load,
        clock.todayFlow(),
    ) { leaderStatus, crews, reports, load, today ->
        CrewHomeUiState(
            leaderStatus = leaderStatus,
            features = repository.features,
            leadingCrews = crews.filter { it.myRole == CrewRole.LEADER }
                .sortedBy { LEADING_ORDER.indexOf(it.status) },
            joinedCrews = crews.filter { it.myRole == CrewRole.MEMBER }
                .sortedWith(compareBy<Crew> { JOINED_ORDER.indexOf(it.status) }.thenBy { it.meetingAt }),
            ongoingCrews = crews.filter { it.myRole == CrewRole.GUEST && it.status in ONGOING }
                .sortedWith(compareBy<Crew> { ONGOING_ORDER.indexOf(it.status) }.thenBy { it.recruitPeriod.end }),
            upcomingCrews = crews
                .filter { it.myRole == CrewRole.GUEST && it.status == CrewStatus.UPCOMING && CrewPolicy.isListed(it, today) }
                .sortedBy { it.recruitPeriod.start },
            myReports = reports,
            selectedTab = load.tab,
            today = today,
            isLoaded = load.isLoaded,
            loadFailed = load.failed,
            reportsLoaded = load.reportsLoaded,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CrewHomeUiState())

    private val _events = CrewEventQueue<CrewHomeEvent>()
    val events: Flow<CrewHomeEvent> = _events.events

    /** 홈이 보일 때마다 부른다(다른 화면에서 참가·생성하고 돌아온 뒤에도 서버와 맞게). 받는 중이면 무시한다 */
    fun refresh() {
        if (refreshInFlight) return
        refreshInFlight = true
        viewModelScope.launch {
            val result = repository.refresh()
            load.update { it.copy(isLoaded = true, failed = result.isFailure) }
            if (load.value.tab == CrewHomeTab.REPORT) refreshReports()
            refreshInFlight = false
        }
    }

    fun selectTab(tab: CrewHomeTab) {
        load.update { it.copy(tab = tab) }
        if (tab == CrewHomeTab.REPORT) viewModelScope.launch { refreshReports() }
    }

    private suspend fun refreshReports() {
        repository.refreshMyReports().onFailure { _events.send(CrewHomeEvent.Message(it.messageRes())) }
        load.update { it.copy(reportsLoaded = true) }
    }

    fun toggleAlarm(crew: Crew) {
        if (!alarmInFlight.add(crew.id)) return
        viewModelScope.launch {
            repository.setAlarm(crew.id, !crew.isAlarmOn).onFailure { _events.send(CrewHomeEvent.Message(it.messageRes())) }
            alarmInFlight.remove(crew.id)
        }
    }

    /** 다운로드 폴더에 저장한다. 받는 중에 또 누르면 무시한다 */
    fun downloadReport(report: MyReportItem) {
        if (downloadInFlight) return
        downloadInFlight = true
        viewModelScope.launch {
            repository.downloadReport(report.crewId, report.reportId)
                .onSuccess { _events.send(CrewHomeEvent.Downloaded(it)) }
                .onFailure { _events.send(CrewHomeEvent.Message(it.messageRes())) }
            downloadInFlight = false
        }
    }

    fun showMessage(@StringRes message: Int) {
        _events.send(CrewHomeEvent.Message(message))
    }

    private companion object {
        val ONGOING = setOf(CrewStatus.RECRUITING, CrewStatus.CLOSED)
        val ONGOING_ORDER = listOf(CrewStatus.RECRUITING, CrewStatus.CLOSED)
        val LEADING_ORDER = listOf(
            CrewStatus.DRAFT, CrewStatus.RECRUITING, CrewStatus.UPCOMING, CrewStatus.CLOSED, CrewStatus.FINISHED,
            CrewStatus.FAILED, CrewStatus.CANCELED,
        )
        val JOINED_ORDER = listOf(
            CrewStatus.RECRUITING, CrewStatus.CLOSED, CrewStatus.FINISHED, CrewStatus.UPCOMING, CrewStatus.FAILED,
            CrewStatus.CANCELED,
        )
    }
}
