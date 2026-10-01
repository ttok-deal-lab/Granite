package com.estateslug.slug.crew.payment

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.estateslug.slug.R
import com.estateslug.slug.crew.component.CrewEventQueue
import com.estateslug.slug.crew.component.messageRes
import com.estateslug.slug.crew.navigation.RouteCrewPayment
import com.estateslug.slug.data.crew.CrewRepository
import com.estateslug.slug.domain.crew.CardCompany
import com.estateslug.slug.domain.crew.Crew
import com.estateslug.slug.domain.crew.CrewException
import com.estateslug.slug.domain.crew.CrewReportBoard
import com.estateslug.slug.domain.crew.CrewRole
import com.estateslug.slug.domain.crew.CrewStatus
import com.estateslug.slug.domain.crew.LeaderReportStatus
import com.estateslug.slug.domain.crew.PaymentMethod
import com.estateslug.slug.domain.crew.PaymentPurpose
import com.estateslug.slug.domain.crew.PaymentRequest
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** 결제 약관 3종(시안 1687:12727). 본문은 아직 없어 자리표시다 */
enum class CrewTerms(@StringRes val titleRes: Int) {
    SERVICE(R.string.crew_terms_service),
    PRIVACY_COLLECT(R.string.crew_terms_privacy_collect),
    PRIVACY_THIRD_PARTY(R.string.crew_terms_privacy_third_party),
}

enum class PaymentSheet { CARD_COMPANY, INSTALLMENT }

sealed interface PaymentDialog {
    /** 뒤로 가기(시안 1687:12725) */
    data object Close : PaymentDialog

    /** 결제 실패(시안 1687:12726). [leaveAfter]면 확인 후 결제 화면을 닫는다(자리가 없어 다시 결제해도 소용없을 때) */
    data class Failed(@StringRes val descriptionRes: Int, val leaveAfter: Boolean) : PaymentDialog
}

data class PaymentForm(
    val method: PaymentMethod = PaymentMethod.CARD,
    val cardCompany: CardCompany? = null,
    val installmentMonths: Int = 0,
    val agreements: Set<CrewTerms> = emptySet(),
    val sheet: PaymentSheet? = null,
    val dialog: PaymentDialog? = null,
    val isProcessing: Boolean = false,
    /** 결제가 끝나면 영수증 id. 알림 대신 상태로 두어, 화면이 다시 만들어져도 완료 화면으로 반드시 넘어간다 */
    val paidReceiptId: String? = null,
)

data class PaymentUiState(
    val purpose: PaymentPurpose = PaymentPurpose.JOIN,
    val crew: Crew? = null,
    val board: CrewReportBoard? = null,
    val form: PaymentForm = PaymentForm(),
) {
    val amount: Int
        get() = when (purpose) {
            PaymentPurpose.JOIN -> crew?.fee ?: 0
            // 서버가 이 사용자에게 정한 가격을 먼저 쓴다(크루원가 등)
            PaymentPurpose.LEADER_REPORT -> board?.leaderReport?.priceFor(isMember = crew?.myRole == CrewRole.MEMBER) ?: 0
        }

    val allAgreed: Boolean get() = form.agreements.containsAll(CrewTerms.entries)

    /** 5만 원 이상부터 할부(카드사 공통 기준) */
    val installmentOptions: List<Int> get() = if (amount >= INSTALLMENT_MIN_AMOUNT) listOf(0, 2, 3, 4, 5, 6) else listOf(0)

    /** 지금 이 결제를 할 수 있는 대상인가: 참가는 모집중 크루의 일반 사용자, 보고서는 아직 사지 않은 크루원 */
    val isPayable: Boolean
        get() {
            val crew = crew ?: return false
            return when (purpose) {
                PaymentPurpose.JOIN -> crew.status == CrewStatus.RECRUITING && crew.myRole == CrewRole.GUEST
                PaymentPurpose.LEADER_REPORT -> crew.myRole != CrewRole.LEADER &&
                    board?.leaderReport?.let { it.status == LeaderReportStatus.PUBLISHED && !it.isPurchased } == true
            }
        }

    val canPay: Boolean
        get() = isPayable && amount > 0 && allAgreed && !form.isProcessing &&
            (form.method != PaymentMethod.CARD || form.cardCompany != null)

    companion object {
        const val INSTALLMENT_MIN_AMOUNT = 50_000
    }
}

sealed interface PaymentEvent {
    data object Leave : PaymentEvent
}

@HiltViewModel
class CrewPaymentViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: CrewRepository,
) : ViewModel() {

    private val route = savedStateHandle.toRoute<RouteCrewPayment>()
    private val purpose = PaymentPurpose.valueOf(route.purpose)
    private val form = MutableStateFlow(PaymentForm())

    val uiState: StateFlow<PaymentUiState> = combine(
        repository.crew(route.crewId),
        repository.reportBoard(route.crewId),
        form,
    ) { crew, board, form ->
        PaymentUiState(purpose = purpose, crew = crew, board = board, form = form)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PaymentUiState(purpose = purpose))

    private val _events = CrewEventQueue<PaymentEvent>()
    val events: Flow<PaymentEvent> = _events.events

    init {
        // 앱이 되살아나 결제 화면부터 열리면 크루·내 참가 신청을 아직 모른다 — 결제할 수 있는지 판단하려고 받아 둔다
        viewModelScope.launch { repository.refreshCrew(route.crewId) }
    }

    fun selectMethod(method: PaymentMethod) = form.update { it.copy(method = method) }
    fun openSheet(sheet: PaymentSheet) = form.update { it.copy(sheet = sheet) }
    fun dismissSheet() = form.update { it.copy(sheet = null) }

    fun selectCardCompany(company: CardCompany) =
        form.update { it.copy(cardCompany = company, installmentMonths = 0, sheet = null) }

    fun selectInstallment(months: Int) = form.update { it.copy(installmentMonths = months, sheet = null) }

    // 판정은 최신 폼 값으로 한다 — uiState는 combine을 거쳐 한 박자 늦어, 빠르게 두 번 누르면 풀리지 않았다
    fun toggleAll() = form.update {
        it.copy(agreements = if (it.agreements.containsAll(CrewTerms.entries)) emptySet() else CrewTerms.entries.toSet())
    }

    fun toggleTerm(terms: CrewTerms) = form.update {
        it.copy(agreements = if (terms in it.agreements) it.agreements - terms else it.agreements + terms)
    }

    fun requestClose() {
        if (form.value.isProcessing) return
        form.update { it.copy(dialog = PaymentDialog.Close) }
    }

    fun dismissDialog() {
        val dialog = form.value.dialog
        form.update { it.copy(dialog = null) }
        if (dialog is PaymentDialog.Failed && dialog.leaveAfter) _events.send(PaymentEvent.Leave)
    }

    fun confirmClose() {
        form.update { it.copy(dialog = null) }
        _events.send(PaymentEvent.Leave)
    }

    fun pay() {
        val state = uiState.value
        if (!state.canPay) return
        form.update { it.copy(isProcessing = true) }
        val isCard = state.form.method == PaymentMethod.CARD
        viewModelScope.launch {
            repository.pay(
                PaymentRequest(
                    crewId = route.crewId,
                    purpose = purpose,
                    method = state.form.method,
                    cardCompany = state.form.cardCompany.takeIf { isCard },
                    installmentMonths = if (isCard) state.form.installmentMonths else 0,
                )
            ).onSuccess { receipt ->
                // 성공하면 진행 중 표시를 끄지 않는다 — 화면이 완료로 바뀔 때까지 [결제하기]가 다시 눌리지 않게
                form.update { it.copy(paidReceiptId = receipt.id) }
            }.onFailure { error ->
                val reason = (error as? CrewException)?.reason
                val leave = reason in setOf(
                    CrewException.Reason.SEAT_TAKEN,
                    CrewException.Reason.NOT_RECRUITING,
                    CrewException.Reason.ALREADY_JOINED,
                    CrewException.Reason.ALREADY_PURCHASED,
                )
                val description = if (reason == null) R.string.crew_payment_fail_description else error.messageRes()
                form.update { it.copy(dialog = PaymentDialog.Failed(description, leave), isProcessing = false) }
            }
        }
    }
}
