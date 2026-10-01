package com.estateslug.slug.crew.create

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.estateslug.slug.crew.component.CrewEventQueue
import com.estateslug.slug.crew.component.messageRes
import com.estateslug.slug.crew.navigation.RouteCrewCreateGraph
import com.estateslug.slug.data.crew.CrewRepository
import com.estateslug.slug.domain.crew.AddressResult
import com.estateslug.slug.domain.crew.Crew
import com.estateslug.slug.domain.crew.CrewAnalysisItem
import com.estateslug.slug.domain.crew.CrewDraft
import com.estateslug.slug.domain.crew.CrewEditScope
import com.estateslug.slug.domain.crew.CrewException
import com.estateslug.slug.domain.crew.CrewFeatures
import com.estateslug.slug.domain.crew.CrewPlace
import com.estateslug.slug.domain.crew.CrewPolicy
import com.estateslug.slug.domain.crew.CrewProperty
import com.estateslug.slug.domain.crew.CrewRegion
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import javax.inject.Inject

/**
 * 크루 만들기·수정 입력. 모집은 크루를 만들면 바로 시작해 마감일([recruitEnd])만 받는다.
 * 모임 장소는 저장소가 주소 검색을 지원하면([CrewFeatures.placeSearch]) [place]·[placeDetail]로,
 * 아니면(서버) 글자 한 줄([placeText])로 받는다.
 */
data class CrewCreateForm(
    val title: String = "",
    val introduction: String = "",
    val region: CrewRegion? = null,
    /** 대상 매물. 순서가 방문 순서다 */
    val properties: List<CrewProperty> = emptyList(),
    val place: AddressResult? = null,
    val placeDetail: String = "",
    val placeText: String = "",
    val meetingDate: LocalDate? = null,
    val meetingTime: LocalTime? = null,
    val meetingEndTime: LocalTime? = null,
    val recruitEnd: LocalDate? = null,
    /** 숫자만 */
    val capacity: String = "",
    /** 숫자만(화면에서 천 단위 쉼표를 그린다) */
    val fee: String = "",
    /** 참가가 확정된 크루원에게만 보이는 준비물·운영 안내(선택) */
    val operationNotice: String = "",
    val analysisItems: List<CrewAnalysisItem> = emptyList(),
    val analysisNotes: Map<CrewAnalysisItem, String> = emptyMap(),
) {
    val capacityValue: Int? get() = capacity.toIntOrNull()
    val feeValue: Int? get() = fee.toIntOrNull()
    val meetingAt: LocalDateTime? get() = if (meetingDate != null && meetingTime != null) LocalDateTime.of(meetingDate, meetingTime) else null
    val isCapacityValid: Boolean get() = capacityValue?.let { it in Crew.MIN_CAPACITY..Crew.MAX_CAPACITY } == true

    /** 끝나는 시간이 시작 시간보다 늦다(서버 필수) */
    val isMeetingTimeValid: Boolean
        get() = meetingTime != null && meetingEndTime != null && meetingEndTime.isAfter(meetingTime)

    fun isPlaceFilled(placeSearch: Boolean): Boolean = if (placeSearch) place != null else placeText.isNotBlank()

    /**
     * 마감일이 오늘 기준으로 고를 수 있는 날인가 — 3~29일 뒤, 임장 전날까지([CrewPolicy.recruitEndRange]).
     * 되살린 입력이나 작성 중인 크루는 날이 지나 범위를 벗어날 수 있어, 모집을 시작하다 실패하기 전에 다시 고르게 한다.
     */
    fun isRecruitEndValid(today: LocalDate): Boolean {
        val end = recruitEnd ?: return false
        return CrewPolicy.recruitEndRange(today, meetingDate)?.contains(end) == true
    }

    /**
     * 제출할 수 있는가. 시안의 필수(*) 항목 + 제목(* 표시는 없지만 크루 카드에 반드시 보여 필수로 둔다, 디자인 확인 대상).
     * 모집을 시작한 뒤([CrewEditScope.SCHEDULE])에는 바꿀 수 있는 일시·장소만 본다 — 나머지는 불러온 값을 그대로 보낸다.
     */
    fun isComplete(placeSearch: Boolean, scope: CrewEditScope, today: LocalDate): Boolean {
        val isScheduleComplete = meetingDate != null && isMeetingTimeValid && isPlaceFilled(placeSearch)
        return when (scope) {
            CrewEditScope.NONE -> false
            CrewEditScope.SCHEDULE -> isScheduleComplete
            CrewEditScope.FULL -> isScheduleComplete && title.isNotBlank() && region != null &&
                properties.size in 1..Crew.MAX_PROPERTIES && isRecruitEndValid(today) &&
                isCapacityValid && (feeValue ?: 0) > 0
        }
    }
}

data class AddressSearchState(
    val query: String = "",
    val results: List<AddressResult> = emptyList(),
    val hasSearched: Boolean = false,
)

data class MapPickState(
    val latitude: Double = DEFAULT_LATITUDE,
    val longitude: Double = DEFAULT_LONGITUDE,
    val address: AddressResult? = null,
    val isLoading: Boolean = false,
) {
    companion object {
        /** 시청 부근. 주소를 고른 적이 있으면 그 좌표에서 시작한다 */
        const val DEFAULT_LATITUDE = 37.5665
        const val DEFAULT_LONGITUDE = 126.9780
    }
}

/** 대상 매물 고르기의 관심 매물 목록. 저장하지 않는다 — 고르기 화면에 들어올 때마다 새로 받는다 */
data class PropertyPickerState(
    val favorites: List<CrewProperty> = emptyList(),
    /** 한 번이라도 받았다. 그 뒤에는 다시 받는 동안에도 받아 둔 목록을 보인다 */
    val isLoaded: Boolean = false,
    val isLoading: Boolean = false,
    val hasError: Boolean = false,
)

data class CrewCreateUiState(
    val form: CrewCreateForm = CrewCreateForm(),
    /** 날짜 선택의 기준일(오늘과 지난날은 고를 수 없다) */
    val today: LocalDate = LocalDate.now(),
    val isEdit: Boolean = false,
    /** 수정할 크루를 받는 중 */
    val isLoading: Boolean = false,
    /** 저장소가 지원하는 기능 — 장소 입력 방식과 분석할 내용 표시를 정한다 */
    val features: CrewFeatures = CrewFeatures.SERVER,
    /** 바꿀 수 있는 범위. 새 크루는 전부, 수정은 크루를 받은 뒤 정한다(받기 전에는 [CrewEditScope.NONE]) */
    val editScope: CrewEditScope = CrewEditScope.FULL,
    val isSubmitting: Boolean = false,
    val showRegionSheet: Boolean = false,
    val address: AddressSearchState = AddressSearchState(),
    val map: MapPickState = MapPickState(),
    val propertyPicker: PropertyPickerState = PropertyPickerState(),
) {
    val canSubmit: Boolean
        get() = !isLoading && !isSubmitting && form.isComplete(features.placeSearch, editScope, today)

    /**
     * 임장 날짜로 고를 수 있는 첫날. 만들 때는 모집(3일 이상)이 끝난 다음 날부터다([CrewPolicy.firstMeetingDate]).
     * 모집을 시작한 뒤에는 마감일이 이미 정해져 있어 그다음 날부터 고르되, 지난날은 뺀다.
     */
    val firstMeetingDate: LocalDate
        get() = if (editScope == CrewEditScope.SCHEDULE) {
            maxOf(today, form.recruitEnd ?: today).plusDays(1)
        } else {
            CrewPolicy.firstMeetingDate(today, form.recruitEnd)
        }
}

sealed interface CrewCreateEvent {
    /** @param isPublished 새 크루의 모집을 시작했는가. 못 했으면 작성 중으로 남아 상세에서 다시 시작한다 */
    data class Done(val crewId: String, val isEdit: Boolean, val isPublished: Boolean = true) : CrewCreateEvent
    data class Message(@StringRes val res: Int) : CrewCreateEvent
    /** 주소를 골랐다 — 검색·지도 화면을 닫고 폼으로 돌아간다 */
    data object PlaceChosen : CrewCreateEvent
}

/**
 * 크루 만들기·수정 흐름(폼·대상 매물·주소 검색·지도·날짜·모집 마감일)이 함께 쓰는 ViewModel.
 * [RouteCrewCreateGraph] 중첩 그래프 항목에 묶여, 하위 화면을 오가도 폼 값이 남는다.
 *
 * 새 크루는 작성 중으로 만든 뒤 바로 모집을 시작한다(서버 흐름). 수정은 크루 상태로 바꿀 수 있는 범위를 정한다 —
 * 모집을 시작한 뒤에는 일시·장소·운영 안내만([CrewEditScope.SCHEDULE]).
 */
@HiltViewModel
class CrewCreateViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val repository: CrewRepository,
    clock: Clock,
) : ViewModel() {

    private val editCrewId: String? = savedStateHandle.toRoute<RouteCrewCreateGraph>().editCrewId

    /** 프로세스가 죽었다 살아났으면 저장해 둔 입력으로 시작한다(문서 선택기 등으로 앱이 뒤에 있을 때) */
    private val restoredForm: CrewCreateForm? =
        savedStateHandle.get<String>(KEY_FORM)?.let { runCatching { CrewCreateFormSnapshot.decode(it) }.getOrNull() }

    private val _uiState = MutableStateFlow(
        CrewCreateUiState(
            form = restoredForm ?: CrewCreateForm(),
            today = LocalDate.now(clock),
            isEdit = editCrewId != null,
            isLoading = editCrewId != null,
            features = repository.features,
            // 수정은 크루를 받아 범위를 정할 때까지 막아 둔다
            editScope = if (editCrewId == null) CrewEditScope.FULL else CrewEditScope.NONE,
        )
    )
    val uiState: StateFlow<CrewCreateUiState> = _uiState.asStateFlow()

    private val _events = CrewEventQueue<CrewCreateEvent>()
    val events: Flow<CrewCreateEvent> = _events.events

    private var searchJob: Job? = null
    private var geocodeJob: Job? = null
    private var favoritesJob: Job? = null

    /**
     * 수정할 때 원래 장소에 좌표가 없었는가, 그리고 장소를 새로 골랐는가. 좌표 없던 장소를 그대로 두면 기본 좌표(시청)를
     * 저장하지 않는다. 주소 글자가 아니라 "골랐는지"로 판단하고, 프로세스가 죽어도 남게 SavedStateHandle에 둔다
     */
    private var originalPlaceUnknown: Boolean
        get() = savedStateHandle[KEY_ORIGINAL_PLACE_UNKNOWN] ?: false
        set(value) { savedStateHandle[KEY_ORIGINAL_PLACE_UNKNOWN] = value }
    private var placeChanged: Boolean
        get() = savedStateHandle[KEY_PLACE_CHANGED] ?: false
        set(value) { savedStateHandle[KEY_PLACE_CHANGED] = value }

    init {
        if (editCrewId != null) loadEditCrew(editCrewId)
    }

    /**
     * 수정할 크루를 받아 바꿀 수 있는 범위를 정한다. 프로세스가 되살아났으면 입력은 저장해 둔 값을 쓰고 범위만 다시 정한다 —
     * 그사이 모집이 시작됐을 수 있어서다. 받지 못하면 수정할 수 없는 상태로 두고 안내한다.
     */
    private fun loadEditCrew(crewId: String) {
        viewModelScope.launch {
            val crew = findCrew(crewId).getOrElse { error ->
                _uiState.update { it.copy(isLoading = false) }
                _events.send(CrewCreateEvent.Message(error.messageRes()))
                return@launch
            }
            if (restoredForm == null) {
                originalPlaceUnknown = crew.place?.let { it.latitude == null || it.longitude == null } ?: true
                val form = crew.toForm(propertiesOf(crew.propertyIds), repository.features.placeSearch)
                updateForm { form }
            }
            _uiState.update { it.copy(isLoading = false, editScope = CrewPolicy.editScope(crew, it.today)) }
        }
    }

    /**
     * 수정은 서버의 최신 값에서 시작한다 — 받아 둔 크루가 옛 값(가려진 장소·안내 등)이면 저장할 때 서버 값을 지울 수 있다.
     * 받지 못하면 받아 둔 크루로 시작하고, 그것도 없으면 실패다.
     */
    private suspend fun findCrew(crewId: String): Result<Crew> {
        val refreshed = repository.refreshCrew(crewId)
        repository.crew(crewId).firstOrNull()?.let { return Result.success(it) }
        return Result.failure(refreshed.exceptionOrNull() ?: CrewException(CrewException.Reason.NOT_FOUND))
    }

    /** 대상 매물의 이름·주소. 받지 못한 매물도 순서와 개수를 지키려고 id를 이름으로 남긴다 */
    private suspend fun propertiesOf(ids: List<String>): List<CrewProperty> {
        if (ids.isEmpty()) return emptyList()
        val byId = repository.properties(ids).getOrNull().orEmpty().associateBy { it.id }
        return ids.map { id -> byId[id] ?: CrewProperty(id = id, name = id, address = "") }
    }

    private fun updateForm(transform: (CrewCreateForm) -> CrewCreateForm) {
        _uiState.update { it.copy(form = transform(it.form)) }
        saveForm()
    }

    private fun saveForm() {
        savedStateHandle[KEY_FORM] = CrewCreateFormSnapshot.encode(_uiState.value.form)
    }

    fun setTitle(text: String) = updateForm { it.copy(title = text.take(TITLE_MAX)) }
    fun setIntroduction(text: String) = updateForm { it.copy(introduction = text.take(LONG_TEXT_MAX)) }
    fun setPlaceDetail(text: String) = updateForm { it.copy(placeDetail = text.take(SHORT_TEXT_MAX)) }
    fun setPlaceText(text: String) = updateForm { it.copy(placeText = text.take(SHORT_TEXT_MAX)) }
    fun setCapacity(text: String) = updateForm { it.copy(capacity = text.filter(Char::isDigit).take(3)) }
    fun setFee(text: String) = updateForm { it.copy(fee = text.filter(Char::isDigit).trimStart('0').take(7)) }
    fun setOperationNotice(text: String) = updateForm { it.copy(operationNotice = text.take(NOTICE_MAX)) }

    fun showRegionSheet(show: Boolean) = _uiState.update { it.copy(showRegionSheet = show) }

    fun setRegion(region: CrewRegion) {
        _uiState.update { it.copy(form = it.form.copy(region = region), showRegionSheet = false) }
        saveForm()
    }

    fun setMeeting(date: LocalDate, start: LocalTime, end: LocalTime) =
        updateForm { it.copy(meetingDate = date, meetingTime = start, meetingEndTime = end) }

    fun setRecruitEnd(date: LocalDate) = updateForm { it.copy(recruitEnd = date) }

    fun toggleAnalysis(item: CrewAnalysisItem) = updateForm { form ->
        val items = if (item in form.analysisItems) form.analysisItems - item else form.analysisItems + item
        form.copy(analysisItems = CrewAnalysisItem.entries.filter { it in items })
    }

    fun setAnalysisNote(item: CrewAnalysisItem, text: String) = updateForm {
        it.copy(analysisNotes = it.analysisNotes + (item to text.take(NOTE_MAX)))
    }

    // ---- 대상 매물 ----
    /** 관심 매물을 받은 화면 항목. 저장하지 않는다 — 회전 때는 다시 받지 않고, 고르기 화면에 새로 들어오면 다시 받는다 */
    private var preparedPickerEntryId: String? = null

    fun preparePropertyPicker(entryId: String) {
        if (preparedPickerEntryId == entryId) return
        preparedPickerEntryId = entryId
        loadFavoriteProperties()
    }

    fun loadFavoriteProperties() {
        if (favoritesJob?.isActive == true) return
        updatePicker { it.copy(isLoading = true, hasError = false) }
        favoritesJob = viewModelScope.launch {
            repository.favoriteProperties()
                // 목록 키가 매물 id라 같은 매물이 두 번 오면 한 번만 둔다
                .onSuccess { list ->
                    updatePicker { it.copy(favorites = list.distinctBy(CrewProperty::id), isLoaded = true, isLoading = false) }
                }
                .onFailure { updatePicker { state -> state.copy(isLoading = false, hasError = true) } }
        }
    }

    private fun updatePicker(transform: (PropertyPickerState) -> PropertyPickerState) {
        _uiState.update { it.copy(propertyPicker = transform(it.propertyPicker)) }
    }

    /** 고른 순서가 방문 순서다. 같은 매물은 한 번만, 최대 [Crew.MAX_PROPERTIES]곳 */
    fun setProperties(properties: List<CrewProperty>) =
        updateForm { it.copy(properties = properties.distinctBy(CrewProperty::id).take(Crew.MAX_PROPERTIES)) }

    // ---- 주소 검색 ----
    fun setAddressQuery(text: String) {
        _uiState.update { it.copy(address = it.address.copy(query = text)) }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MS)
            search(text)
        }
    }

    fun searchNow() {
        searchJob?.cancel()
        searchJob = viewModelScope.launch { search(_uiState.value.address.query) }
    }

    private suspend fun search(query: String) {
        if (query.isBlank()) {
            // 입력한 글자(공백)는 그대로 두고 결과만 비운다
            _uiState.update { it.copy(address = it.address.copy(results = emptyList(), hasSearched = false)) }
            return
        }
        repository.searchAddress(query).onSuccess { results ->
            _uiState.update { it.copy(address = it.address.copy(results = results, hasSearched = true)) }
        }.onFailure { _events.send(CrewCreateEvent.Message(it.messageRes())) }
    }

    fun choosePlace(address: AddressResult) {
        placeChanged = true
        updateForm { it.copy(place = address) }
        _uiState.update { it.copy(map = it.map.copy(latitude = address.latitude, longitude = address.longitude)) }
        _events.send(CrewCreateEvent.PlaceChosen)
    }

    // ---- 지도 ----
    /** 지도를 맞춘 화면 항목. 저장하지 않는다 — 회전 때는 남아 다시 맞추지 않고, 프로세스가 죽었다 살아나면 비어 다시 맞춘다 */
    private var preparedMapEntryId: String? = null

    /**
     * 지도 화면에 들어올 때 고른 주소가 있으면 그 좌표에서 시작한다. 같은 화면 항목([entryId])에서는 한 번만 한다 —
     * 회전으로 화면이 다시 만들어질 때 사용자가 옮긴 위치를 되돌리지 않게.
     */
    fun prepareMap(entryId: String) {
        if (preparedMapEntryId == entryId) return
        preparedMapEntryId = entryId
        val place = _uiState.value.form.place ?: return
        _uiState.update { it.copy(map = it.map.copy(latitude = place.latitude, longitude = place.longitude, address = place)) }
    }

    fun onMapMoveStart() = _uiState.update { it.copy(map = it.map.copy(isLoading = true)) }

    fun onMapMoved(latitude: Double, longitude: Double) {
        // 새 위치의 주소가 오기 전에는 이전 주소를 고를 수 없게 비운다
        _uiState.update {
            it.copy(map = it.map.copy(latitude = latitude, longitude = longitude, address = null, isLoading = true))
        }
        geocodeJob?.cancel()
        geocodeJob = viewModelScope.launch {
            val result = repository.reverseGeocode(latitude, longitude)
            // 그 사이 지도가 또 움직였으면 이 결과는 핀 위치와 다르다 — 버린다
            val map = _uiState.value.map
            if (map.latitude != latitude || map.longitude != longitude) return@launch
            result.onSuccess { address ->
                _uiState.update { it.copy(map = it.map.copy(address = address, isLoading = false)) }
            }.onFailure { _uiState.update { it.copy(map = it.map.copy(isLoading = false)) } }
        }
    }

    fun chooseMapAddress() {
        _uiState.value.map.address?.let(::choosePlace)
    }

    // ---- 제출 ----
    fun submit() {
        val state = _uiState.value
        if (!state.canSubmit) return
        val draft = state.toDraft() ?: return
        _uiState.update { it.copy(isSubmitting = true) }
        viewModelScope.launch {
            if (editCrewId == null) createAndPublish(draft) else saveEdit(editCrewId, draft)
        }
    }

    /**
     * 작성 중으로 만든 뒤 모집을 시작한다(서버는 만들기와 모집 시작이 따로다). 모집을 시작하지 못해도 크루는 남아 있어
     * 완료 화면으로 가고, 상세에서 다시 시작하게 한다 — 다시 만들면 같은 크루가 둘 생긴다.
     * 성공하면 제출 중 표시를 그대로 둔다 — 완료 화면으로 넘어가는 동안 [방 만들기]가 다시 눌려 크루가 둘 생기지 않게.
     */
    private suspend fun createAndPublish(draft: CrewDraft) {
        val crewId = repository.createCrew(draft).getOrElse { error ->
            failSubmit(error)
            return
        }
        val published = repository.publishCrew(crewId)
        published.onFailure { _events.send(CrewCreateEvent.Message(it.messageRes())) }
        _events.send(CrewCreateEvent.Done(crewId, isEdit = false, isPublished = published.isSuccess))
    }

    private suspend fun saveEdit(crewId: String, draft: CrewDraft) {
        repository.updateCrew(crewId, draft)
            .onSuccess { _events.send(CrewCreateEvent.Done(crewId, isEdit = true)) }
            .onFailure(::failSubmit)
    }

    private fun failSubmit(error: Throwable) {
        _uiState.update { it.copy(isSubmitting = false) }
        _events.send(CrewCreateEvent.Message(error.messageRes()))
    }

    /**
     * 입력을 저장소에 보낼 모양으로 바꾼다. 모집을 시작한 뒤의 수정도 불러온 나머지 값(제목·매물·마감일 등)을 그대로 담는다.
     * 분석할 내용은 저장소가 지원할 때만 보낸다.
     */
    private fun CrewCreateUiState.toDraft(): CrewDraft? {
        val date = form.meetingDate ?: return null
        val start = form.meetingTime ?: return null
        val end = form.meetingEndTime ?: return null
        val withAnalysis = features.analysis
        return CrewDraft(
            title = form.title.trim(),
            introduction = form.introduction.trim(),
            region = form.region ?: return null,
            place = placeOf(form, features.placeSearch) ?: return null,
            meetingAt = date.atTime(start),
            meetingEndAt = date.atTime(end),
            recruitEnd = form.recruitEnd ?: return null,
            capacity = form.capacityValue ?: return null,
            fee = form.feeValue ?: return null,
            analysisItems = if (withAnalysis) form.analysisItems else emptyList(),
            analysisNotes = if (withAnalysis) {
                form.analysisNotes
                    .filterKeys { it in form.analysisItems }
                    .mapValues { it.value.trim() }
                    .filterValues { it.isNotEmpty() }
            } else {
                emptyMap()
            },
            operationNotice = form.operationNotice.trim(),
            propertyIds = form.properties.map { it.id },
        )
    }

    /**
     * 모임 장소. 글자로 받으면 그대로 주소 칸에 담는다(서버는 장소를 글자 한 줄로 받는다).
     * 주소 검색이면 좌표도 담되, 좌표 없던 장소를 바꾸지 않았으면 기본 좌표(시청)를 저장하지 않는다.
     */
    private fun placeOf(form: CrewCreateForm, placeSearch: Boolean): CrewPlace? {
        if (!placeSearch) return form.placeText.trim().takeIf { it.isNotEmpty() }?.let { CrewPlace(address = it) }
        val chosen = form.place ?: return null
        val keepsUnknownPosition = originalPlaceUnknown && !placeChanged
        return CrewPlace(
            address = chosen.roadAddress,
            detail = form.placeDetail.trim(),
            latitude = chosen.latitude.takeUnless { keepsUnknownPosition },
            longitude = chosen.longitude.takeUnless { keepsUnknownPosition },
        )
    }

    private fun Crew.toForm(properties: List<CrewProperty>, placeSearch: Boolean) = CrewCreateForm(
        title = title,
        introduction = introduction,
        region = region,
        properties = properties,
        // 좌표가 없는 크루는 지도를 기본 좌표에서 시작한다. 장소를 바꾸지 않으면 그 좌표는 저장하지 않는다(placeOf)
        place = place?.takeIf { placeSearch }?.let {
            AddressResult(it.address, it.address, it.latitude ?: MapPickState.DEFAULT_LATITUDE, it.longitude ?: MapPickState.DEFAULT_LONGITUDE)
        },
        placeDetail = if (placeSearch) place?.detail.orEmpty() else "",
        placeText = if (placeSearch) "" else place?.label.orEmpty(),
        meetingDate = meetingAt.toLocalDate(),
        meetingTime = meetingAt.toLocalTime(),
        meetingEndTime = meetingEndAt?.toLocalTime(),
        recruitEnd = recruitPeriod.end,
        capacity = capacity.toString(),
        fee = fee.toString(),
        operationNotice = operationNotice.orEmpty(),
        analysisItems = analysisItems,
        analysisNotes = analysisNotes,
    )

    private companion object {
        const val TITLE_MAX = 40
        const val SEARCH_DEBOUNCE_MS = 300L
        const val KEY_FORM = "crew_create_form"
        const val KEY_ORIGINAL_PLACE_UNKNOWN = "crew_create_original_place_unknown"
        const val KEY_PLACE_CHANGED = "crew_create_place_changed"

        /** 저장 상태(Bundle)가 1MB 한도에 닿지 않게 긴 글에 상한을 둔다 */
        const val LONG_TEXT_MAX = 2_000
        const val NOTICE_MAX = 1_000
        const val NOTE_MAX = 500
        const val SHORT_TEXT_MAX = 100
    }
}
