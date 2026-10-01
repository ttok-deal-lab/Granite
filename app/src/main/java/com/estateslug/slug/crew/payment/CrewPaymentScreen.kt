package com.estateslug.slug.crew.payment

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.estateslug.slug.R
import com.estateslug.slug.crew.component.CrewFormat
import com.estateslug.slug.crew.component.CrewPageScaffold
import com.estateslug.slug.crew.component.CrewPreviewData
import com.estateslug.slug.crew.component.CrewSectionBand
import com.estateslug.slug.crew.component.CrewSelectBox
import com.estateslug.slug.crew.navigation.rememberResumedGuard
import com.estateslug.slug.domain.crew.CardCompany
import com.estateslug.slug.domain.crew.PaymentMethod
import com.estateslug.slug.domain.crew.PaymentPurpose
import com.estateslug.slug.home.bottomsheet.BottomSheetHead
import com.estateslug.slug.ui.component.button.basic.BasicTextButton
import com.estateslug.slug.ui.component.dialog.DoubleButtonAlertDialog
import com.estateslug.slug.ui.component.dialog.OneButtonAlertDialog
import com.estateslug.slug.ui.component.icon.CheckCircleIcon
import com.estateslug.slug.ui.theme.SlugTheme
import com.estateslug.slug.ui.theme.SlugTypographyStyle
import com.estateslug.slug.util.blockingClickable
import com.estateslug.slug.crew.component.CollectCrewEvents

@Composable
internal fun CrewPaymentRoute(
    onLeave: () -> Unit,
    onPaid: (receiptId: String) -> Unit,
    onOpenTerms: (CrewTerms) -> Unit,
    viewModel: CrewPaymentViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // 닫기를 확인한 뒤 나가는 결제 화면의 [결제하기]가 눌리지 않게, 사람이 누른 동작은 맨 위 화면일 때만 받는다
    val guard = rememberResumedGuard()
    // 결제 완료는 상태로 받는다 — 화면이 다시 만들어져도 영수증 id가 남아 있어 완료 화면으로 반드시 넘어간다
    val paidReceiptId = uiState.form.paidReceiptId
    LaunchedEffect(paidReceiptId) {
        paidReceiptId?.let(onPaid)
    }
    CollectCrewEvents(viewModel.events) { event ->
        when (event) {
            PaymentEvent.Leave -> onLeave()
        }
    }
    // 결제 중에는 뒤로 가기를 막고, 그 밖에는 취소 확인을 묻는다(시안 1687:12725)
    BackHandler(onBack = viewModel::requestClose)
    CrewPaymentScreen(
        uiState = uiState,
        onClose = { guard(viewModel::requestClose) },
        onSelectMethod = viewModel::selectMethod,
        onOpenSheet = viewModel::openSheet,
        onDismissSheet = viewModel::dismissSheet,
        onSelectCard = viewModel::selectCardCompany,
        onSelectInstallment = viewModel::selectInstallment,
        onToggleAll = viewModel::toggleAll,
        onToggleTerm = viewModel::toggleTerm,
        onOpenTerms = { terms -> guard { onOpenTerms(terms) } },
        onPay = { guard(viewModel::pay) },
        onDismissDialog = viewModel::dismissDialog,
        onConfirmClose = { guard(viewModel::confirmClose) },
    )
}

/**
 * 결제(시안 1687:12727·1687:12788). 시안은 외부 템플릿이라 hex 색이 박혀 있어 모두 토큰으로 옮겼다:
 * #222729 → `neutralContrast`, #CFD6D9 → `neutralMuted`, #F7F9FA → `neutralLight`. 19/26 제목은 가장 가까운
 * TitleLargeBold(20/26)로 둔다. 카드사 로고는 PG 연동 때 받을 자산이라 머리글자 원으로 대신한다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CrewPaymentScreen(
    uiState: PaymentUiState,
    onClose: () -> Unit,
    onSelectMethod: (PaymentMethod) -> Unit,
    onOpenSheet: (PaymentSheet) -> Unit,
    onDismissSheet: () -> Unit,
    onSelectCard: (CardCompany) -> Unit,
    onSelectInstallment: (Int) -> Unit,
    onToggleAll: () -> Unit,
    onToggleTerm: (CrewTerms) -> Unit,
    onOpenTerms: (CrewTerms) -> Unit,
    onPay: () -> Unit,
    onDismissDialog: () -> Unit,
    onConfirmClose: () -> Unit,
) {
    if (uiState.form.isProcessing) {
        PaymentProcessingContent()
        return
    }
    CrewPageScaffold(
        onBack = onClose,
        bottomBar = {
            BasicTextButton(
                modifier = Modifier.weight(1f),
                buttonText = stringResource(R.string.crew_payment_pay),
                onButtonClick = onPay,
                isDisabled = !uiState.canPay,
            )
        },
    ) {
        SummarySection(uiState)
        CrewSectionBand()
        MethodSection(uiState, onSelectMethod, onOpenSheet)
        CrewSectionBand()
        AgreementSection(uiState, onToggleAll, onToggleTerm, onOpenTerms)
    }

    when (uiState.form.sheet) {
        PaymentSheet.CARD_COMPANY -> PaymentSheetContainer(onDismissSheet) {
            BottomSheetHead(
                modifier = Modifier.padding(horizontal = 20.dp),
                string = stringResource(R.string.crew_payment_card_sheet_title),
            )
            CardCompany.entries.forEach { company ->
                SheetRow(
                    text = stringResource(company.labelRes()),
                    selected = company == uiState.form.cardCompany,
                    onClick = { onSelectCard(company) },
                    leading = { CardLogo(company, 32.dp) },
                )
            }
        }

        PaymentSheet.INSTALLMENT -> PaymentSheetContainer(onDismissSheet) {
            BottomSheetHead(
                modifier = Modifier.padding(horizontal = 20.dp),
                string = stringResource(R.string.crew_payment_installment_sheet_title),
            )
            uiState.installmentOptions.forEach { months ->
                SheetRow(
                    text = installmentText(months),
                    selected = months == uiState.form.installmentMonths,
                    onClick = { onSelectInstallment(months) },
                )
            }
            if (uiState.installmentOptions.size == 1) {
                Text(
                    text = stringResource(R.string.crew_payment_installment_note),
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    style = SlugTypographyStyle.BodyMiniMedium,
                    color = SlugTheme.colors.neutralSubtler,
                )
            }
        }

        null -> Unit
    }

    when (val dialog = uiState.form.dialog) {
        PaymentDialog.Close -> Dialog(onDismissRequest = onDismissDialog) {
            DoubleButtonAlertDialog(
                title = stringResource(R.string.crew_payment_close_title),
                description = stringResource(R.string.crew_payment_close_description),
                leftButtonText = stringResource(R.string.crew_dialog_close),
                onLeftButtonClick = onDismissDialog,
                rightButtonText = stringResource(R.string.crew_payment_close_confirm),
                onRightButtonClick = onConfirmClose,
            )
        }

        is PaymentDialog.Failed -> Dialog(onDismissRequest = onDismissDialog) {
            OneButtonAlertDialog(
                title = stringResource(R.string.crew_payment_fail_title),
                description = stringResource(dialog.descriptionRes),
                buttonText = stringResource(R.string.crew_confirm),
                onButtonClick = onDismissDialog,
            )
        }

        null -> Unit
    }
}

/** 요약(패딩 20, 위 25·아래 24, 간격 20): 금액 제목 24/32 Bold `neutralContrast` + 상품명 16/22 Bold + 임장날짜 14/18 */
@Composable
private fun SummarySection(uiState: PaymentUiState) {
    val colors = SlugTheme.colors
    val crew = uiState.crew
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 25.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Text(
            text = stringResource(R.string.crew_payment_title, CrewFormat.won(uiState.amount)),
            modifier = Modifier.semantics { heading() },
            style = SlugTypographyStyle.HeadingSmallBold,
            color = colors.neutralContrast,
        )
        if (crew != null) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = if (uiState.purpose == PaymentPurpose.LEADER_REPORT) {
                        uiState.board?.leaderReport?.fileName ?: stringResource(R.string.crew_payment_report_item)
                    } else {
                        crew.title
                    },
                    style = SlugTypographyStyle.BodyMediumBold,
                    color = colors.neutral,
                )
                Text(
                    text = stringResource(
                        R.string.crew_payment_meeting_date,
                        CrewFormat.format(crew.meetingAt, R.string.crew_pattern_date_with_day),
                    ),
                    style = SlugTypographyStyle.BodyMiniMedium,
                    color = colors.neutralSubtler,
                )
            }
        }
    }
}

/** 결제수단(패딩 20/24, 간격 20): 수단 3개(간격 4) → 카드면 카드사·할부 고르기 상자(간격 8) */
@Composable
private fun MethodSection(
    uiState: PaymentUiState,
    onSelectMethod: (PaymentMethod) -> Unit,
    onOpenSheet: (PaymentSheet) -> Unit,
) {
    val form = uiState.form
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Text(
            text = stringResource(R.string.crew_payment_method_title),
            modifier = Modifier.semantics { heading() },
            style = SlugTypographyStyle.TitleLargeBold,
            color = SlugTheme.colors.neutralContrast,
        )
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // 셋 중 하나만 고르는 묶음 — 화면 낭독기가 "3개 중 1번째"처럼 읽게 한다
            Row(modifier = Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                PaymentMethod.entries.forEach { method ->
                    MethodButton(
                        text = stringResource(method.labelRes()),
                        selected = form.method == method,
                        onClick = { onSelectMethod(method) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            if (form.method == PaymentMethod.CARD) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val company = form.cardCompany
                    CrewSelectBox(
                        value = company?.let { stringResource(it.labelRes()) },
                        placeholder = stringResource(R.string.crew_payment_card_placeholder),
                        onClick = { onOpenSheet(PaymentSheet.CARD_COMPANY) },
                        leading = if (company != null) {
                            { CardLogo(company, 24.dp) }
                        } else null,
                    )
                    if (company != null) {
                        CrewSelectBox(
                            value = installmentText(form.installmentMonths),
                            placeholder = "",
                            onClick = { onOpenSheet(PaymentSheet.INSTALLMENT) },
                        )
                    }
                }
            }
        }
    }
}

/** 수단 버튼: 테두리 1, 모서리 8, 패딩 12/16, 14/18 Bold. 선택은 `primary`, 미선택은 테두리 `neutralMuted`·글자 `neutralSubtler` */
@Composable
private fun MethodButton(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = SlugTheme.colors
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .border(1.dp, if (selected) colors.primary else colors.neutralMuted, shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = SlugTypographyStyle.BodyMiniBold,
            color = if (selected) colors.primary else colors.neutralSubtler,
            maxLines = 1,
        )
    }
}

/** 약관(패딩 20/24, 간격 16): 전체 동의(원형 체크 24 + 17/24 Bold) → 항목(체크 20 + [필수] 제목 15/20 + 자세히 16) */
@Composable
private fun AgreementSection(
    uiState: PaymentUiState,
    onToggleAll: () -> Unit,
    onToggleTerm: (CrewTerms) -> Unit,
    onOpenTerms: (CrewTerms) -> Unit,
) {
    val colors = SlugTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(value = uiState.allAgreed, role = Role.Checkbox, onValueChange = { onToggleAll() }),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CheckCircleIcon(checked = uiState.allAgreed, modifier = Modifier.size(24.dp))
            Text(
                text = stringResource(R.string.crew_payment_agree_all),
                style = SlugTypographyStyle.BodyLargeBold,
                color = colors.neutralContrast,
            )
        }
        CrewTerms.entries.forEach { terms ->
            val checked = terms in uiState.form.agreements
            val title = stringResource(terms.titleRes)
            val openDescription = stringResource(R.string.crew_payment_terms_open_description, title)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .toggleable(value = checked, role = Role.Checkbox, onValueChange = { onToggleTerm(terms) }),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_check_20_20),
                        contentDescription = null,
                        tint = if (checked) colors.primary else colors.neutralMuted,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = stringResource(R.string.crew_payment_required) + " " + title,
                        style = SlugTypographyStyle.BodySmallMedium,
                        color = colors.neutralContrast,
                    )
                }
                // 보이는 크기는 시안대로 32. 터치는 Compose가 최소 48까지 넓혀 준다(주변과 겹치지 않을 때)
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .semantics { contentDescription = openDescription }
                        .blockingClickable(onClick = { onOpenTerms(terms) }),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.arrow_right_16_16),
                        contentDescription = null,
                        tint = colors.neutralSubtler,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

/** 결제 진행 중(시안 1687:12963): 가운데 점 세 개 + 제목·설명. 흐름을 막는 전체 화면이다 */
@Composable
fun PaymentProcessingContent() {
    val colors = SlugTheme.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.neutralInverted),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        LoadingDots()
        Spacer(Modifier.height(24.dp))
        Text(
            text = stringResource(R.string.crew_payment_processing_title),
            style = SlugTypographyStyle.BodyLargeBold,
            color = colors.neutralSubtler,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.crew_payment_processing_description),
            style = SlugTypographyStyle.BodyMediumMedium,
            color = colors.neutralSubtler,
        )
    }
}

@Composable
private fun LoadingDots() {
    val transition = rememberInfiniteTransition(label = "dots")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(3) { index ->
            val alpha by transition.animateFloat(
                initialValue = 0.3f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 600, delayMillis = index * 200),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "dot$index",
            )
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .alpha(alpha)
                    .clip(CircleShape)
                    .background(SlugTheme.colors.neutralMuted),
            )
        }
    }
}

/** 카드사 로고 자리: `neutralWeak` 원 + 머리글자. PG 자산이 오면 교체한다 */
@Composable
fun CardLogo(company: CardCompany, size: Dp) {
    val name = stringResource(company.labelRes())
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(SlugTheme.colors.neutralWeak),
        contentAlignment = Alignment.Center,
    ) {
        Text(name.take(1), style = SlugTypographyStyle.BodyTinyBold, color = SlugTheme.colors.neutralSubtler)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PaymentSheetContainer(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        // 앱의 다른 시트와 같게 손잡이 막대 없이 32 높이 여백만 둔다(MainScreen·SearchActivity)
        dragHandle = { Box(modifier = Modifier.height(32.dp)) },
    ) {
        Column(modifier = Modifier.padding(bottom = 24.dp)) { content() }
    }
}

@Composable
private fun SheetRow(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    leading: (@Composable () -> Unit)? = null,
) {
    val colors = SlugTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        leading?.invoke()
        Text(text, modifier = Modifier.weight(1f), style = SlugTypographyStyle.BodyMediumBold, color = colors.neutral)
        if (selected) {
            Icon(
                painter = painterResource(R.drawable.ic_check_20_20),
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
fun installmentText(months: Int): String =
    if (months == 0) stringResource(R.string.crew_payment_installment_full)
    else stringResource(R.string.crew_payment_installment_months, months)

@StringRes
fun PaymentMethod.labelRes(): Int = when (this) {
    PaymentMethod.CARD -> R.string.crew_payment_method_card
    PaymentMethod.KAKAO_PAY -> R.string.crew_payment_method_kakao
    PaymentMethod.NAVER_PAY -> R.string.crew_payment_method_naver
}

@StringRes
fun CardCompany.labelRes(): Int = when (this) {
    CardCompany.KB -> R.string.crew_card_kb
    CardCompany.HYUNDAI -> R.string.crew_card_hyundai
    CardCompany.SHINHAN -> R.string.crew_card_shinhan
    CardCompany.SAMSUNG -> R.string.crew_card_samsung
    CardCompany.BC -> R.string.crew_card_bc
    CardCompany.LOTTE -> R.string.crew_card_lotte
    CardCompany.HANA -> R.string.crew_card_hana
    CardCompany.NH -> R.string.crew_card_nh
    CardCompany.WOORI -> R.string.crew_card_woori
    CardCompany.CITI -> R.string.crew_card_citi
}

@Preview(widthDp = 375, heightDp = 900)
@Composable
private fun PreviewCrewPaymentScreen() {
    SlugTheme {
        CrewPaymentScreen(
            uiState = PaymentUiState(
                crew = CrewPreviewData.crew(),
                form = PaymentForm(cardCompany = CardCompany.HYUNDAI, agreements = CrewTerms.entries.toSet()),
            ),
            onClose = {}, onSelectMethod = {}, onOpenSheet = {}, onDismissSheet = {}, onSelectCard = {},
            onSelectInstallment = {}, onToggleAll = {}, onToggleTerm = {}, onOpenTerms = {}, onPay = {},
            onDismissDialog = {}, onConfirmClose = {},
        )
    }
}
