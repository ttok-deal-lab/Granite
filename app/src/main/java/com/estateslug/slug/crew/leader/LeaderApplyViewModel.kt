package com.estateslug.slug.crew.leader

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.estateslug.slug.crew.component.CrewEventQueue
import com.estateslug.slug.crew.component.messageRes
import com.estateslug.slug.data.crew.CrewRepository
import com.estateslug.slug.domain.crew.CrewFile
import com.estateslug.slug.domain.crew.LeaderApplication
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LeaderApplyUiState(
    val profileImage: Uri? = null,
    /** 임장보고서(포트폴리오) 파일 */
    val portfolio: CrewFile? = null,
    val introduction: String = "",
    val activityRegion: String = "",
    /** 숫자만(최대 2자리) */
    val investmentYears: String = "",
    /** 만원 단위 숫자만(화면에서 천 단위 쉼표를 그린다) */
    val investmentAssets: String = "",
    val linkInput: String = "",
    val links: List<String> = emptyList(),
    val contact: String = "",
    val careerInput: String = "",
    val careers: List<String> = emptyList(),
    /** 프로필 사진 칸을 보일지. 서버는 사진을 받지 않아 저장소가 지원할 때만 보이고 필수로 둔다 */
    val showProfileImage: Boolean = false,
    val isSubmitting: Boolean = false,
) {
    /**
     * 필수: 프로필 이미지(보일 때만)·임장보고서·크루장 소개·활동 지역·투자 연차·투자 자산·링크 1개 이상·
     * 연락처(숫자 9~11자리). 시안의 * 표시 필드에 서버 필수 항목(소개·활동 지역·투자 경력)을 더했다
     */
    val canSubmit: Boolean
        get() = (!showProfileImage || profileImage != null) && portfolio != null && introduction.isNotBlank() &&
            activityRegion.isNotBlank() && investmentYears.isNotEmpty() && (investmentAssets.toLongOrNull() ?: 0L) > 0L &&
            links.isNotEmpty() && contact.count(Char::isDigit) in 9..11 && !isSubmitting

    companion object {
        /** 링크·경력은 각각 이만큼까지 더한다. 차면 [추가하기]를 끈다 */
        const val LIST_MAX = 10
    }
}

sealed interface LeaderApplyEvent {
    data object Submitted : LeaderApplyEvent
    data class Message(val res: Int) : LeaderApplyEvent
}

@HiltViewModel
class LeaderApplyViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val repository: CrewRepository,
) : ViewModel() {

    // 문서·사진 선택기를 연 사이 프로세스가 죽어도 입력이 남도록 값마다 SavedStateHandle에 둔다.
    // 사진 칸을 보일지는 저장소가 정하므로 저장하지 않고 만들 때마다 다시 읽는다
    private val _uiState = MutableStateFlow(restore().copy(showProfileImage = repository.features.leaderProfileImage))
    val uiState: StateFlow<LeaderApplyUiState> = _uiState.asStateFlow()

    private val _events = CrewEventQueue<LeaderApplyEvent>()
    val events: Flow<LeaderApplyEvent> = _events.events

    fun setProfileImage(uri: Uri) = edit { it.copy(profileImage = uri) }
    fun setPortfolio(file: CrewFile) = edit { it.copy(portfolio = file) }
    fun setIntroduction(text: String) = edit { it.copy(introduction = text.take(LONG_TEXT_MAX)) }
    fun setActivityRegion(text: String) = edit { it.copy(activityRegion = text.take(SHORT_TEXT_MAX)) }
    fun setInvestmentYears(text: String) = edit { it.copy(investmentYears = text.filter(Char::isDigit).take(2)) }

    /** 만원 단위 숫자만 받는다. 앞자리 0은 지운다 — 쉼표를 그릴 때 "0,001"처럼 보이지 않게(참가비 입력과 같다) */
    fun setInvestmentAssets(text: String) = edit {
        it.copy(investmentAssets = text.filter(Char::isDigit).trimStart('0').take(9))
    }

    fun setLinkInput(text: String) = edit { it.copy(linkInput = text.take(ITEM_MAX)) }
    fun setCareerInput(text: String) = edit { it.copy(careerInput = text.take(ITEM_MAX)) }

    /** 숫자와 하이픈만 받는다. 형식 검증은 제출 가능 여부에서 숫자 개수로만 본다 */
    fun setContact(text: String) = edit { state ->
        state.copy(contact = text.filter { it.isDigit() || it == '-' }.take(13))
    }

    fun addLink() = edit { state ->
        val link = state.linkInput.trim()
        if (link.isEmpty() || link in state.links || state.links.size >= LeaderApplyUiState.LIST_MAX) state.copy(linkInput = "")
        else state.copy(links = state.links + link, linkInput = "")
    }

    fun removeLink(link: String) = edit { it.copy(links = it.links - link) }

    fun addCareer() = edit { state ->
        val career = state.careerInput.trim()
        if (career.isEmpty() || career in state.careers || state.careers.size >= LeaderApplyUiState.LIST_MAX) state.copy(careerInput = "")
        else state.copy(careers = state.careers + career, careerInput = "")
    }

    fun removeCareer(career: String) = edit { it.copy(careers = it.careers - career) }

    fun submit() {
        val state = _uiState.value
        val portfolio = state.portfolio
        if (!state.canSubmit || portfolio == null) return
        _uiState.update { it.copy(isSubmitting = true) }
        viewModelScope.launch {
            repository.applyLeader(
                LeaderApplication(
                    profileImageUri = if (state.showProfileImage) state.profileImage?.toString() else null,
                    portfolio = portfolio,
                    introduction = state.introduction.trim(),
                    links = state.links,
                    contact = state.contact,
                    careers = state.careers,
                    activityRegion = state.activityRegion.trim(),
                    // 둘 다 제출 가능 여부에서 숫자가 있는 것을 확인했다
                    investmentYears = state.investmentYears.toInt(),
                    investmentAssets = state.investmentAssets.toLong() * WON_PER_MAN_WON,
                )
            ).onSuccess {
                // 성공하면 제출 중 표시를 그대로 둔다 — 완료 화면으로 넘어가는 동안 [제출]이 다시 눌리지 않게
                _events.send(LeaderApplyEvent.Submitted)
            }.onFailure { error ->
                _uiState.update { it.copy(isSubmitting = false) }
                _events.send(LeaderApplyEvent.Message(error.messageRes()))
            }
        }
    }

    private fun edit(transform: (LeaderApplyUiState) -> LeaderApplyUiState) {
        _uiState.update(transform)
        save(_uiState.value)
    }

    private fun save(state: LeaderApplyUiState) {
        savedStateHandle[KEY_PROFILE_IMAGE] = state.profileImage
        savedStateHandle[KEY_PORTFOLIO_URI] = state.portfolio?.uri
        savedStateHandle[KEY_PORTFOLIO_NAME] = state.portfolio?.name
        savedStateHandle[KEY_INTRODUCTION] = state.introduction
        savedStateHandle[KEY_ACTIVITY_REGION] = state.activityRegion
        savedStateHandle[KEY_INVESTMENT_YEARS] = state.investmentYears
        savedStateHandle[KEY_INVESTMENT_ASSETS] = state.investmentAssets
        savedStateHandle[KEY_LINK_INPUT] = state.linkInput
        savedStateHandle[KEY_LINKS] = ArrayList(state.links)
        savedStateHandle[KEY_CONTACT] = state.contact
        savedStateHandle[KEY_CAREER_INPUT] = state.careerInput
        savedStateHandle[KEY_CAREERS] = ArrayList(state.careers)
    }

    private fun restore() = LeaderApplyUiState(
        profileImage = savedStateHandle[KEY_PROFILE_IMAGE],
        portfolio = savedStateHandle.get<String>(KEY_PORTFOLIO_URI)?.let { uri ->
            CrewFile(uri = uri, name = savedStateHandle.get<String>(KEY_PORTFOLIO_NAME).orEmpty())
        },
        introduction = savedStateHandle[KEY_INTRODUCTION] ?: "",
        activityRegion = savedStateHandle[KEY_ACTIVITY_REGION] ?: "",
        investmentYears = savedStateHandle[KEY_INVESTMENT_YEARS] ?: "",
        investmentAssets = savedStateHandle[KEY_INVESTMENT_ASSETS] ?: "",
        linkInput = savedStateHandle[KEY_LINK_INPUT] ?: "",
        links = savedStateHandle.get<ArrayList<String>>(KEY_LINKS).orEmpty(),
        contact = savedStateHandle[KEY_CONTACT] ?: "",
        careerInput = savedStateHandle[KEY_CAREER_INPUT] ?: "",
        careers = savedStateHandle.get<ArrayList<String>>(KEY_CAREERS).orEmpty(),
    )

    private companion object {
        const val KEY_PROFILE_IMAGE = "leader_apply_profile_image"
        const val KEY_PORTFOLIO_URI = "leader_apply_portfolio_uri"
        const val KEY_PORTFOLIO_NAME = "leader_apply_portfolio_name"
        const val KEY_INTRODUCTION = "leader_apply_introduction"
        const val KEY_ACTIVITY_REGION = "leader_apply_activity_region"
        const val KEY_INVESTMENT_YEARS = "leader_apply_investment_years"
        const val KEY_INVESTMENT_ASSETS = "leader_apply_investment_assets"
        const val KEY_LINK_INPUT = "leader_apply_link_input"
        const val KEY_LINKS = "leader_apply_links"
        const val KEY_CONTACT = "leader_apply_contact"
        const val KEY_CAREER_INPUT = "leader_apply_career_input"
        const val KEY_CAREERS = "leader_apply_careers"

        /** 저장 상태(Bundle)가 1MB 한도에 닿지 않게 입력에 상한을 둔다 */
        const val LONG_TEXT_MAX = 2_000
        const val SHORT_TEXT_MAX = 100
        const val ITEM_MAX = 200

        /** 투자 자산은 만원 단위로 받고 서버에는 원으로 보낸다 */
        const val WON_PER_MAN_WON = 10_000L
    }
}
