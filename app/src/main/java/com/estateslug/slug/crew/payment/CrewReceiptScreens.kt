package com.estateslug.slug.crew.payment

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.estateslug.slug.R
import com.estateslug.slug.crew.component.CrewCompletionContent
import com.estateslug.slug.crew.component.CrewFormat
import com.estateslug.slug.crew.component.CrewPageScaffold
import com.estateslug.slug.crew.component.CrewSummaryBox
import com.estateslug.slug.crew.navigation.RouteCrewTerms
import com.estateslug.slug.data.crew.CrewRepository
import com.estateslug.slug.domain.crew.PaymentMethod
import com.estateslug.slug.domain.crew.PaymentPurpose
import com.estateslug.slug.domain.crew.PaymentReceipt
import com.estateslug.slug.ui.component.button.basic.BasicTextButton
import com.estateslug.slug.ui.theme.SlugTheme
import com.estateslug.slug.ui.theme.SlugTypographyStyle
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDateTime
import javax.inject.Inject

/** 결제 완료·결제 상세가 함께 쓴다. 두 경로 모두 receiptId 인자를 가진다 */
@HiltViewModel
class CrewReceiptViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    repository: CrewRepository,
) : ViewModel() {
    private val receiptId: String = checkNotNull(savedStateHandle.get<String>("receiptId"))

    val receipt: StateFlow<PaymentReceipt?> =
        repository.receipt(receiptId).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

@Composable
internal fun CrewPaymentDoneRoute(
    onDetail: (receiptId: String) -> Unit,
    onClose: () -> Unit,
    viewModel: CrewReceiptViewModel = hiltViewModel(),
) {
    val receipt by viewModel.receipt.collectAsStateWithLifecycle()
    BackHandler(onBack = onClose)
    CrewPaymentDoneScreen(receipt = receipt, onDetail = { receipt?.let { onDetail(it.id) } })
}

/** 결제 완료(시안 1687:12940): 뒤로 버튼 없는 상단 자리 60 → 체크·제목·설명 → 결제 정보 상자 → [상세 내역 보기] */
@Composable
fun CrewPaymentDoneScreen(receipt: PaymentReceipt?, onDetail: () -> Unit) {
    CrewPageScaffold(
        onBack = null,
        bottomBar = {
            BasicTextButton(
                modifier = Modifier.weight(1f),
                buttonText = stringResource(R.string.crew_payment_done_detail),
                onButtonClick = onDetail,
                isDisabled = receipt == null,
            )
        },
    ) {
        val summary: (@Composable ColumnScope.() -> Unit)? = if (receipt != null) {
            {
                CrewSummaryBox(
                    rows = listOf(
                        stringResource(R.string.crew_payment_row_method) to methodText(receipt),
                        stringResource(R.string.crew_payment_row_amount) to CrewFormat.won(receipt.amount),
                        stringResource(R.string.crew_payment_row_paid_at) to
                            CrewFormat.format(receipt.paidAt, R.string.crew_pattern_datetime),
                    ),
                )
            }
        } else {
            null
        }
        CrewCompletionContent(
            title = stringResource(R.string.crew_payment_done_title),
            description = stringResource(R.string.crew_payment_done_description),
            extra = summary,
        )
    }
}

@Composable
internal fun CrewPaymentDetailRoute(onBack: () -> Unit, viewModel: CrewReceiptViewModel = hiltViewModel()) {
    val receipt by viewModel.receipt.collectAsStateWithLifecycle()
    CrewPaymentDetailScreen(receipt = receipt, onBack = onBack)
}

/**
 * 결제 상세 내역. 시안이 없어([상세 내역 보기]의 도착 화면) 결제 완료의 정보 상자에 상품·할부·결제 번호를 더하고,
 * 크루 상세의 참가 안내 패널 모양으로 환불 안내를 붙였다.
 */
@Composable
fun CrewPaymentDetailScreen(receipt: PaymentReceipt?, onBack: () -> Unit) {
    val colors = SlugTheme.colors
    CrewPageScaffold(onBack = onBack, title = stringResource(R.string.crew_payment_detail_title)) {
        if (receipt == null) return@CrewPageScaffold
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            CrewSummaryBox(
                rows = buildList {
                    add(stringResource(R.string.crew_payment_row_item) to receipt.itemTitle)
                    add(stringResource(R.string.crew_payment_row_method) to methodText(receipt))
                    if (receipt.method == PaymentMethod.CARD) {
                        add(stringResource(R.string.crew_payment_row_installment) to installmentText(receipt.installmentMonths))
                    }
                    add(stringResource(R.string.crew_payment_row_amount) to CrewFormat.won(receipt.amount))
                    add(
                        stringResource(R.string.crew_payment_row_paid_at) to
                            CrewFormat.format(receipt.paidAt, R.string.crew_pattern_datetime)
                    )
                    add(stringResource(R.string.crew_payment_row_number) to receipt.id)
                },
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.neutralLight)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.crew_payment_detail_refund_title),
                    style = SlugTypographyStyle.BodyMiniBold,
                    color = colors.neutral,
                )
                Text(
                    text = stringResource(
                        if (receipt.purpose == PaymentPurpose.JOIN) R.string.crew_payment_detail_refund_join
                        else R.string.crew_payment_detail_refund_report,
                    ),
                    style = SlugTypographyStyle.BodyMiniMedium,
                    color = colors.neutralSubtler,
                )
            }
        }
    }
}

/** 결제 수단은 이 기기에서 고른 값이라, 앱을 다시 켠 뒤 서버 주문으로 만든 영수증에는 없다 */
@Composable
private fun methodText(receipt: PaymentReceipt): String = when (val method = receipt.method) {
    null -> stringResource(R.string.crew_payment_method_unknown)
    PaymentMethod.CARD -> receipt.cardCompany?.let { stringResource(it.labelRes()) }
        ?: stringResource(R.string.crew_payment_method_card)
    else -> stringResource(method.labelRes())
}

/** 약관 자세히 보기(시안 1687:12854 등). 시안 본문은 다른 서비스 약관 자리표시라 옮기지 않았다 */
@HiltViewModel
class CrewTermsViewModel @Inject constructor(savedStateHandle: SavedStateHandle) : ViewModel() {
    val terms: CrewTerms = CrewTerms.valueOf(savedStateHandle.toRoute<RouteCrewTerms>().type)
}

@Composable
internal fun CrewTermsRoute(onBack: () -> Unit, viewModel: CrewTermsViewModel = hiltViewModel()) {
    CrewPageScaffold(onBack = onBack, title = stringResource(viewModel.terms.titleRes)) {
        Text(
            text = stringResource(R.string.crew_terms_body_placeholder),
            modifier = Modifier.padding(20.dp),
            style = SlugTypographyStyle.BodyMediumMedium,
            color = SlugTheme.colors.neutralSubtler,
        )
    }
}

@Preview(widthDp = 375, heightDp = 812)
@Composable
private fun PreviewCrewPaymentDoneScreen() {
    SlugTheme {
        CrewPaymentDoneScreen(
            receipt = PaymentReceipt(
                id = "pay1001", crewId = "crew-jamsil", purpose = PaymentPurpose.JOIN,
                itemTitle = "발품으로 1억 버는 서울 경기 아파트 임장 모임", method = PaymentMethod.CARD,
                cardCompany = com.estateslug.slug.domain.crew.CardCompany.HYUNDAI, installmentMonths = 0,
                amount = 20_000, paidAt = LocalDateTime.now(),
            ),
            onDetail = {},
        )
    }
}
