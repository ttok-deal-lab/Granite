package com.estateslug.slug.crew.leader

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.estateslug.slug.R
import com.estateslug.slug.crew.component.CrewFormField
import com.estateslug.slug.crew.component.crewUnitSuffix
import com.estateslug.slug.crew.component.CrewPageScaffold
import com.estateslug.slug.crew.component.CrewReportMimeTypes
import com.estateslug.slug.crew.component.ThousandsSeparatorTransformation
import com.estateslug.slug.crew.component.displayName
import com.estateslug.slug.crew.component.rememberUriThumbnail
import com.estateslug.slug.domain.crew.CrewFile
import com.estateslug.slug.ui.component.button.basic.BasicButtonSizeType
import com.estateslug.slug.ui.component.button.basic.BasicButtonStyle
import com.estateslug.slug.ui.component.button.basic.BasicTextButton
import com.estateslug.slug.ui.component.input.SINGLE_LINE_RADIUS
import com.estateslug.slug.ui.component.input.SlugTextArea
import com.estateslug.slug.ui.component.input.SlugTextField
import com.estateslug.slug.ui.theme.SlugTheme
import com.estateslug.slug.ui.theme.SlugTypographyStyle
import com.estateslug.slug.util.blockingClickable
import com.estateslug.slug.util.noRippleClickable
import com.estateslug.slug.crew.component.CollectCrewEvents

@Composable
internal fun LeaderApplyRoute(
    onBack: () -> Unit,
    onSubmitted: () -> Unit,
    viewModel: LeaderApplyViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    CollectCrewEvents(viewModel.events) { event ->
        when (event) {
            LeaderApplyEvent.Submitted -> {
                // 제출이 끝났다 — 입력 복원용으로 받아 둔 오래 가는 읽기 권한을 돌려준다
                val state = viewModel.uiState.value
                context.contentResolver.releaseReadPermission(state.profileImage)
                context.contentResolver.releaseReadPermission(state.portfolio?.uri?.let(Uri::parse))
                onSubmitted()
            }
            is LeaderApplyEvent.Message ->
                Toast.makeText(context, context.getString(event.res), Toast.LENGTH_SHORT).show()
        }
    }
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        // 입력을 되살렸을 때도 사진이 보이게 한다
        context.contentResolver.keepReadPermission(uri, previous = viewModel.uiState.value.profileImage)
        viewModel.setProfileImage(uri)
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        // 보고서는 제출할 때 읽어 올린다 — 그 사이 프로세스가 죽었다 되살아나도 읽을 수 있게 한다
        val previous = viewModel.uiState.value.portfolio?.uri?.let(Uri::parse)
        context.contentResolver.keepReadPermission(uri, previous = previous)
        viewModel.setPortfolio(CrewFile(uri = uri.toString(), name = context.displayName(uri)))
    }
    LeaderApplyScreen(
        uiState = uiState,
        onBack = onBack,
        onPickImage = {
            imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        },
        onPickFile = { filePicker.launch(CrewReportMimeTypes) },
        onIntroductionChange = viewModel::setIntroduction,
        onActivityRegionChange = viewModel::setActivityRegion,
        onInvestmentYearsChange = viewModel::setInvestmentYears,
        onInvestmentAssetsChange = viewModel::setInvestmentAssets,
        onLinkInputChange = viewModel::setLinkInput,
        onAddLink = viewModel::addLink,
        onRemoveLink = viewModel::removeLink,
        onContactChange = viewModel::setContact,
        onCareerInputChange = viewModel::setCareerInput,
        onAddCareer = viewModel::addCareer,
        onRemoveCareer = viewModel::removeCareer,
        onSubmit = viewModel::submit,
    )
}

/**
 * 선택기가 준 읽기 권한은 앱이 멈추면 끝나, 오래 가는 권한으로 받아 둔다. 파일을 바꾸면 앞 파일의 권한은 돌려준다 —
 * 앱이 받아 둘 수 있는 권한 수에 한도가 있다.
 */
private fun ContentResolver.keepReadPermission(uri: Uri, previous: Uri?) {
    previous?.takeIf { it != uri }?.let(::releaseReadPermission)
    runCatching { takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
}

private fun ContentResolver.releaseReadPermission(uri: Uri?) {
    uri ?: return
    runCatching { releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
}

/**
 * 크루장 신청서(시안 1624:16728). 필드·문구는 시안을 따르고, 바꾼 점:
 * - 서버 필수 항목(활동 지역·투자 연차·투자 자산)을 더하고 크루장 소개도 필수로 바꿨다. 이름은 서버가 계정 이름으로 채운다
 * - 프로필 이미지는 서버가 받지 않아 저장소가 지원할 때만 보인다
 * - 연락처 안내 문구는 자리표시를 대신해 새로 썼다
 */
@Composable
fun LeaderApplyScreen(
    uiState: LeaderApplyUiState,
    onBack: () -> Unit,
    onPickImage: () -> Unit,
    onPickFile: () -> Unit,
    onIntroductionChange: (String) -> Unit,
    onActivityRegionChange: (String) -> Unit,
    onInvestmentYearsChange: (String) -> Unit,
    onInvestmentAssetsChange: (String) -> Unit,
    onLinkInputChange: (String) -> Unit,
    onAddLink: () -> Unit,
    onRemoveLink: (String) -> Unit,
    onContactChange: (String) -> Unit,
    onCareerInputChange: (String) -> Unit,
    onAddCareer: () -> Unit,
    onRemoveCareer: (String) -> Unit,
    onSubmit: () -> Unit,
) {
    CrewPageScaffold(
        onBack = onBack,
        bottomBar = {
            BasicTextButton(
                modifier = Modifier.weight(1f),
                buttonText = stringResource(R.string.crew_leader_apply_submit),
                onButtonClick = onSubmit,
                isDisabled = !uiState.canSubmit,
            )
        },
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            Text(
                text = stringResource(R.string.crew_leader_apply_title),
                modifier = Modifier.semantics { heading() },
                style = SlugTypographyStyle.HeadingSmallBold,
                color = SlugTheme.colors.neutral,
            )
            if (uiState.showProfileImage) {
                CrewFormField(label = stringResource(R.string.crew_leader_apply_profile_image), required = true) {
                    ProfileImagePicker(uri = uiState.profileImage, onClick = onPickImage)
                }
            }
            CrewFormField(
                label = stringResource(R.string.crew_leader_apply_report),
                required = true,
                helper = stringResource(R.string.crew_leader_apply_report_helper),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    FileNameBox(
                        fileName = uiState.portfolio?.name,
                        placeholder = stringResource(R.string.crew_leader_apply_report_placeholder),
                        onClick = onPickFile,
                        modifier = Modifier.weight(1f),
                    )
                    BasicTextButton(
                        buttonText = stringResource(R.string.crew_leader_apply_report_pick),
                        onButtonClick = onPickFile,
                        buttonStyle = BasicButtonStyle.Ghost.PRIMARY,
                        sizeType = BasicButtonSizeType.MEDIUM,
                        fillWide = false,
                    )
                }
            }
            CrewFormField(label = stringResource(R.string.crew_leader_apply_intro), required = true) {
                SlugTextArea(
                    value = uiState.introduction,
                    onValueChange = onIntroductionChange,
                    placeholder = stringResource(R.string.crew_leader_apply_intro_placeholder),
                )
            }
            CrewFormField(
                label = stringResource(R.string.crew_leader_apply_region),
                required = true,
                helper = stringResource(R.string.crew_leader_apply_region_helper),
            ) {
                SlugTextField(
                    value = uiState.activityRegion,
                    onValueChange = onActivityRegionChange,
                    placeholder = stringResource(R.string.crew_leader_apply_region_placeholder),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                )
            }
            CrewFormField(label = stringResource(R.string.crew_leader_apply_years), required = true) {
                SlugTextField(
                    value = uiState.investmentYears,
                    onValueChange = onInvestmentYearsChange,
                    placeholder = stringResource(R.string.crew_leader_apply_years_placeholder),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                    trailing = crewUnitSuffix(uiState.investmentYears, stringResource(R.string.crew_leader_apply_years_unit)),
                )
            }
            CrewFormField(
                label = stringResource(R.string.crew_leader_apply_assets),
                required = true,
                helper = stringResource(R.string.crew_leader_apply_assets_helper),
            ) {
                SlugTextField(
                    value = uiState.investmentAssets,
                    onValueChange = onInvestmentAssetsChange,
                    placeholder = stringResource(R.string.crew_leader_apply_assets_placeholder),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                    visualTransformation = ThousandsSeparatorTransformation,
                    trailing = crewUnitSuffix(uiState.investmentAssets, stringResource(R.string.crew_leader_apply_assets_unit)),
                )
            }
            AddableField(
                label = stringResource(R.string.crew_leader_apply_link),
                required = true,
                helper = stringResource(R.string.crew_leader_apply_link_helper),
                input = uiState.linkInput,
                placeholder = stringResource(R.string.crew_leader_apply_link_placeholder),
                items = uiState.links,
                keyboardType = KeyboardType.Uri,
                onInputChange = onLinkInputChange,
                onAdd = onAddLink,
                onRemove = onRemoveLink,
            )
            CrewFormField(
                label = stringResource(R.string.crew_leader_apply_contact),
                required = true,
                helper = stringResource(R.string.crew_leader_apply_contact_helper),
            ) {
                SlugTextField(
                    value = uiState.contact,
                    onValueChange = onContactChange,
                    placeholder = stringResource(R.string.crew_leader_apply_contact_placeholder),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Next),
                )
            }
            AddableField(
                label = stringResource(R.string.crew_leader_apply_career),
                required = false,
                helper = stringResource(R.string.crew_leader_apply_career_helper),
                input = uiState.careerInput,
                placeholder = stringResource(R.string.crew_leader_apply_career_placeholder),
                items = uiState.careers,
                keyboardType = KeyboardType.Text,
                onInputChange = onCareerInputChange,
                onAdd = onAddCareer,
                onRemove = onRemoveCareer,
            )
        }
    }
}

/** 원형 88 프로필 자리. 사진이 없으면 `neutralMuted` 원에 사람 아이콘 */
@Composable
private fun ProfileImagePicker(uri: Uri?, onClick: () -> Unit) {
    val sizePx = with(LocalDensity.current) { 88.dp.roundToPx() }
    val thumbnail = rememberUriThumbnail(uri, sizePx)
    val description = stringResource(R.string.crew_leader_apply_profile_image_description)
    Box(
        modifier = Modifier
            .size(88.dp)
            .clip(CircleShape)
            .background(SlugTheme.colors.neutralMuted)
            .semantics {
                role = Role.Button
                contentDescription = description
            }
            .blockingClickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (thumbnail != null) {
            Image(
                bitmap = thumbnail,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                painter = painterResource(R.drawable.ic_person),
                contentDescription = null,
                tint = SlugTheme.colors.neutralInverted,
                modifier = Modifier.size(40.dp),
            )
        }
    }
}

/** 파일 이름 칸: 입력칸의 빈 값·입력 완료 모양을 따른 읽기 전용 상자. 누르면 문서 선택기를 연다 */
@Composable
private fun FileNameBox(fileName: String?, placeholder: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = SlugTheme.colors
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(SINGLE_LINE_RADIUS))
            .background(colors.neutralLight)
            .blockingClickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(
            text = fileName ?: placeholder,
            style = SlugTypographyStyle.BodyMediumMedium,
            color = if (fileName == null) colors.neutralSubtle else colors.neutral,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * 입력 + [추가하기] + 추가된 목록. 시안은 입력칸과 버튼까지만 있어, 추가된 항목은 입력 완료 모양의 행에
 * 지우기 버튼을 붙여 보여 준다(와이어프레임 설계).
 */
@Composable
private fun AddableField(
    label: String,
    required: Boolean,
    helper: String,
    input: String,
    placeholder: String,
    items: List<String>,
    keyboardType: KeyboardType,
    onInputChange: (String) -> Unit,
    onAdd: () -> Unit,
    onRemove: (String) -> Unit,
) {
    CrewFormField(label = label, required = required, helper = helper) {
        items.forEach { item ->
            AddedItemRow(text = item, onRemove = { onRemove(item) })
        }
        SlugTextField(
            value = input,
            onValueChange = onInputChange,
            placeholder = placeholder,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onAdd() }),
        )
        BasicTextButton(
            buttonText = stringResource(R.string.crew_leader_apply_add),
            onButtonClick = onAdd,
            buttonStyle = BasicButtonStyle.Fill.SECONDARY,
            sizeType = BasicButtonSizeType.SMALL,
            fillWide = false,
            // 목록이 차면 더 받지 않는다 — 눌러도 아무 일이 없는 버튼으로 두지 않게 끈다
            isDisabled = input.isBlank() || items.size >= LeaderApplyUiState.LIST_MAX,
        )
    }
}

@Composable
private fun AddedItemRow(text: String, onRemove: () -> Unit) {
    val colors = SlugTheme.colors
    val description = stringResource(R.string.crew_leader_apply_remove_description, text)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(SINGLE_LINE_RADIUS))
            .background(colors.neutralLight)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = text,
            modifier = Modifier.weight(1f),
            style = SlugTypographyStyle.BodyMediumMedium,
            color = colors.neutral,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Icon(
            painter = painterResource(R.drawable.ic_delete_22_22),
            contentDescription = description,
            tint = colors.neutralSubtle,
            modifier = Modifier
                .size(22.dp)
                .noRippleClickable(onClick = onRemove),
        )
    }
}

@Preview(widthDp = 375, heightDp = 1900)
@Composable
private fun PreviewLeaderApplyScreen() {
    SlugTheme {
        LeaderApplyScreen(
            uiState = LeaderApplyUiState(
                portfolio = CrewFile(uri = "", name = "report.pdf"),
                investmentYears = "5",
                investmentAssets = "30000",
                links = listOf("https://blog.naver.com/slug"),
                contact = "010-1234-5678",
                showProfileImage = true,
            ),
            onBack = {}, onPickImage = {}, onPickFile = {}, onIntroductionChange = {}, onActivityRegionChange = {},
            onInvestmentYearsChange = {}, onInvestmentAssetsChange = {}, onLinkInputChange = {}, onAddLink = {},
            onRemoveLink = {}, onContactChange = {}, onCareerInputChange = {}, onAddCareer = {}, onRemoveCareer = {},
            onSubmit = {},
        )
    }
}
