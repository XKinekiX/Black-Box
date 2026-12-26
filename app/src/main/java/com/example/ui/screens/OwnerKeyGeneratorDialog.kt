package com.example.ui.screens

import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.AllInclusive
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.EventRepeat
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.license.ActivationResult
import com.example.data.license.GenerateKeyResult
import com.example.data.license.GeneratedLicense
import com.example.data.license.LicenseManager
import com.example.data.license.LicenseStatus
import com.example.data.license.LicenseType
import com.example.data.license.PinVerifyResult
import com.example.data.remote.IssuedCodeRecord
import com.example.data.remote.LicenseRequest
import com.example.data.remote.LicenseRequestStatus
import com.example.ui.components.DashedCodeVisualTransformation
import com.example.ui.components.PosPrimaryButton
import com.example.ui.components.PosSubtleButton
import com.example.ui.components.PosWhatsAppButton
import com.example.ui.components.monoNumericStyle
import com.example.ui.theme.AppStrings
import com.example.ui.theme.appStrings
import com.example.ui.theme.posColors
import com.example.ui.viewmodel.CloudStreamState
import kotlinx.coroutines.delay

@Composable
fun OwnerKeyGeneratorDialog(
    licenseStatus: LicenseStatus,
    initialLockSeconds: Int,
    isOwnerAccount: Boolean,
    requestsState: CloudStreamState<List<LicenseRequest>>,
    onVerifyPin: (String) -> PinVerifyResult,
    onGenerateManualKey: (rawDeviceCode: String, plan: LicenseType) -> GenerateKeyResult,
    onIssueCodeForRequest: (LicenseRequest, LicenseType, (Result<GeneratedLicense>) -> Unit) -> Unit,
    onLoadIssuedCode: (LicenseRequest, (Result<IssuedCodeRecord?>) -> Unit) -> Unit,
    onResetRequestToPending: (String, (Result<Unit>) -> Unit) -> Unit,
    onDeleteRequest: (String, (Result<Unit>) -> Unit) -> Unit,
    onCopyKey: (String) -> Unit,
    onShareKey: (String) -> Unit,
    onActivateKey: (String, (ActivationResult) -> Unit) -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler(onBack = onDismiss)
    val colors = MaterialTheme.posColors
    val strings = MaterialTheme.appStrings
    val context = LocalContext.current

    var isUnlocked by remember { mutableStateOf(false) }
    var pinInput by remember { mutableStateOf("") }
    var showPin by remember { mutableStateOf(false) }
    var pinError by remember {
        mutableStateOf(
            if (initialLockSeconds > 0) strings.ownerPinLocked(initialLockSeconds) else null
        )
    }

    // 0 = Solicitudes (Cloud), 1 = Manual
    var selectedTabIndex by remember(isOwnerAccount) {
        mutableIntStateOf(if (isOwnerAccount) 0 else 1)
    }

    // Cloud request tab state
    var selectedRequestUserId by remember { mutableStateOf<String?>(null) }
    var cloudSelectedPlan by remember { mutableStateOf(LicenseType.THREE_MONTHS) }
    var isIssuingCloudCode by remember { mutableStateOf(false) }
    var cloudActionError by remember { mutableStateOf<String?>(null) }
    var cloudActionSuccess by remember { mutableStateOf<String?>(null) }
    var issuedLicenseDisplay by remember { mutableStateOf<GeneratedLicense?>(null) }
    var isLoadingLastCode by remember { mutableStateOf(false) }
    var pendingDeleteRequest by remember { mutableStateOf<LicenseRequest?>(null) }

    // Manual tab state
    var targetDeviceInput by remember { mutableStateOf("") }
    var manualSelectedPlan by remember { mutableStateOf(LicenseType.THREE_MONTHS) }
    var generatorError by remember { mutableStateOf<String?>(null) }
    var generatedLicense by remember { mutableStateOf<GeneratedLicense?>(null) }
    var copiedFeedback by remember { mutableStateOf(false) }
    var ownActivateError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(copiedFeedback) {
        if (copiedFeedback) {
            delay(2000L)
            copiedFeedback = false
        }
    }

    val attemptUnlock: () -> Unit = {
        when (val result = onVerifyPin(pinInput)) {
            PinVerifyResult.Success -> {
                pinInput = ""
                pinError = null
                isUnlocked = true
            }
            is PinVerifyResult.Invalid -> {
                pinError = strings.ownerPinInvalid(result.attemptsRemaining)
            }
            is PinVerifyResult.Locked -> {
                pinError = strings.ownerPinLocked(result.secondsRemaining)
            }
        }
    }

    val attemptGenerateManual: () -> Unit = {
        ownActivateError = null
        copiedFeedback = false
        when (val result = onGenerateManualKey(targetDeviceInput, manualSelectedPlan)) {
            is GenerateKeyResult.Success -> {
                generatorError = null
                generatedLicense = result.license
            }
            GenerateKeyResult.InvalidDeviceCode -> {
                generatedLicense = null
                generatorError = strings.generatorErrorInvalidDevice
            }
        }
    }

    pendingDeleteRequest?.let { reqToDelete ->
        AlertDialog(
            onDismissRequest = { pendingDeleteRequest = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(strings.generatorDeleteRequestButton) },
            text = {
                Text(
                    text = "${reqToDelete.displayName.ifBlank { reqToDelete.email }}\n${reqToDelete.email}\n${LicenseManager.formatDeviceCode(reqToDelete.deviceCode)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val targetUid = reqToDelete.userId
                        pendingDeleteRequest = null
                        onDeleteRequest(targetUid) { res ->
                            res.onSuccess {
                                if (selectedRequestUserId == targetUid) {
                                    selectedRequestUserId = null
                                    issuedLicenseDisplay = null
                                }
                            }.onFailure { err ->
                                cloudActionError = err.message
                            }
                        }
                    },
                    modifier = Modifier.testTag("confirm_delete_request_button")
                ) {
                    Text(
                        text = strings.deleteButton,
                        color = colors.deficit,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteRequest = null }) {
                    Text(strings.cancelButton)
                }
            }
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            tonalElevation = 8.dp,
            modifier = Modifier
                .padding(horizontal = 14.dp, vertical = 18.dp)
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .imePadding()
                .testTag("owner_generator_dialog")
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (isUnlocked) {
                                Icons.Outlined.AdminPanelSettings
                            } else {
                                Icons.Outlined.Lock
                            },
                            contentDescription = null,
                            tint = colors.cyan,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = if (isUnlocked) strings.generatorTitle else strings.ownerPinTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("owner_generator_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.cd_close_dialog),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (!isUnlocked) {
                    Text(
                        text = strings.ownerPinSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { raw ->
                            pinInput = raw.filter { it.isDigit() }
                                .take(LicenseManager.OWNER_PIN_LENGTH)
                            if (pinError != null) pinError = null
                        },
                        placeholder = {
                            Text(
                                text = strings.ownerPinPlaceholder,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                            )
                        },
                        singleLine = true,
                        visualTransformation = if (showPin) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            IconButton(
                                onClick = { showPin = !showPin },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = if (showPin) {
                                        Icons.Outlined.VisibilityOff
                                    } else {
                                        Icons.Outlined.Visibility
                                    },
                                    contentDescription = stringResource(R.string.cd_toggle_pin_visibility),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        },
                        textStyle = monoNumericStyle(fontSizeSp = 18, fontWeight = FontWeight.Bold).copy(
                            textAlign = TextAlign.Center,
                            letterSpacing = 3.sp
                        ),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.NumberPassword,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = { attemptUnlock() }),
                        isError = pinError != null,
                        shape = MaterialTheme.shapes.small,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            errorContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            focusedBorderColor = colors.cyan,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                            errorBorderColor = colors.deficit
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("owner_pin_input")
                    )

                    AnimatedVisibility(visible = pinError != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.testTag("owner_pin_error_text")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = null,
                                tint = colors.deficit,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = pinError.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.deficit,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PosSubtleButton(
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(strings.cancelButton, style = MaterialTheme.typography.labelLarge)
                        }
                        PosPrimaryButton(
                            onClick = attemptUnlock,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("owner_pin_unlock_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.LockOpen,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.ownerPinUnlockButton, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                } else {
                    // 2-Tab Switcher: Solicitudes | Manual
                    val pendingCount = (requestsState as? CloudStreamState.Success)?.data?.count {
                        it.parsedStatus == LicenseRequestStatus.PENDING ||
                            it.parsedStatus == LicenseRequestStatus.EXPIRED
                    } ?: 0

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            val reqLabel = if (pendingCount > 0) {
                                "${strings.generatorTabRequests} ($pendingCount)"
                            } else {
                                strings.generatorTabRequests
                            }
                            SegmentTabButton(
                                label = reqLabel,
                                icon = Icons.Outlined.Devices,
                                selected = selectedTabIndex == 0,
                                onClick = { selectedTabIndex = 0 },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("owner_tab_requests")
                            )
                            SegmentTabButton(
                                label = strings.generatorTabManual,
                                icon = Icons.Outlined.Key,
                                selected = selectedTabIndex == 1,
                                onClick = { selectedTabIndex = 1 },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("owner_tab_manual")
                            )
                        }
                    }

                    if (selectedTabIndex == 0) {
                        // Cloud Requests Tab
                        if (!isOwnerAccount) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = colors.cyan.copy(alpha = 0.1f),
                                border = BorderStroke(1.dp, colors.cyan.copy(alpha = 0.4f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = strings.generatorRequestsOwnerOnlyNote,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    lineHeight = 19.sp,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        } else {
                            when (requestsState) {
                                CloudStreamState.Loading -> {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 24.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            strokeWidth = 2.dp,
                                            color = colors.cyan
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = strings.generatorRequestsLoading,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                is CloudStreamState.Error -> {
                                    Surface(
                                        shape = MaterialTheme.shapes.small,
                                        color = colors.deficit.copy(alpha = 0.12f),
                                        border = BorderStroke(1.dp, colors.deficit.copy(alpha = 0.45f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.ErrorOutline,
                                                contentDescription = null,
                                                tint = colors.deficit,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = requestsState.message,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.deficit
                                            )
                                        }
                                    }
                                }

                                is CloudStreamState.Success -> {
                                    val requests = requestsState.data
                                    if (requests.isEmpty()) {
                                        Surface(
                                            shape = MaterialTheme.shapes.small,
                                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = strings.generatorRequestsEmpty,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                textAlign = TextAlign.Center,
                                                modifier = Modifier.padding(20.dp)
                                            )
                                        }
                                    } else {
                                        val selectedRequest = requests.firstOrNull {
                                            it.userId == selectedRequestUserId
                                        }

                                        Column(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            requests.forEach { req ->
                                                RequestItemCard(
                                                    request = req,
                                                    selected = req.userId == selectedRequestUserId,
                                                    strings = strings,
                                                    onClick = {
                                                        selectedRequestUserId = req.userId
                                                        cloudActionError = null
                                                        cloudActionSuccess = null
                                                        issuedLicenseDisplay = null
                                                        copiedFeedback = false
                                                        if (req.parsedPlanType != LicenseType.NONE) {
                                                            cloudSelectedPlan = req.parsedPlanType
                                                        }
                                                    },
                                                    modifier = Modifier.testTag("request_card_${req.userId}")
                                                )
                                            }
                                        }

                                        if (selectedRequest != null) {
                                            HorizontalDivider(
                                                color = MaterialTheme.colorScheme.outlineVariant,
                                                modifier = Modifier.padding(vertical = 4.dp)
                                            )

                                            Surface(
                                                shape = MaterialTheme.shapes.medium,
                                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                border = BorderStroke(1.dp, colors.cyan.copy(alpha = 0.5f)),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(12.dp),
                                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                                ) {
                                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                        Text(
                                                            text = strings.generatorSelectedRequesterTitle.uppercase(),
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = colors.cyan,
                                                            fontWeight = FontWeight.Bold,
                                                            letterSpacing = 0.6.sp
                                                        )
                                                        Text(
                                                            text = selectedRequest.displayName.ifBlank { selectedRequest.email },
                                                            style = MaterialTheme.typography.titleSmall,
                                                            fontWeight = FontWeight.Bold,
                                                            color = MaterialTheme.colorScheme.onSurface
                                                        )
                                                        Text(
                                                            text = "${selectedRequest.email} · ${selectedRequest.deviceModel}",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 2,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = LicenseManager.formatDeviceCode(selectedRequest.deviceCode),
                                                            style = monoNumericStyle(fontSizeSp = 13, fontWeight = FontWeight.Bold),
                                                            color = colors.cyan
                                                        )
                                                    }

                                                    Text(
                                                        text = strings.generatorDurationLabel,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )

                                                    PlanDurationGrid(
                                                        selectedPlan = cloudSelectedPlan,
                                                        onSelectPlan = {
                                                            cloudSelectedPlan = it
                                                            issuedLicenseDisplay = null
                                                            cloudActionSuccess = null
                                                        },
                                                        strings = strings,
                                                        tagPrefix = "cloud_plan"
                                                    )

                                                    AnimatedVisibility(visible = cloudActionError != null) {
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Outlined.ErrorOutline,
                                                                contentDescription = null,
                                                                tint = colors.deficit,
                                                                modifier = Modifier.size(16.dp)
                                                            )
                                                            Text(
                                                                text = cloudActionError.orEmpty(),
                                                                style = MaterialTheme.typography.bodySmall,
                                                                color = colors.deficit
                                                            )
                                                        }
                                                    }

                                                    AnimatedVisibility(visible = cloudActionSuccess != null) {
                                                        Text(
                                                            text = cloudActionSuccess.orEmpty(),
                                                            style = MaterialTheme.typography.bodySmall,
                                                            fontWeight = FontWeight.Medium,
                                                            color = colors.success
                                                        )
                                                    }

                                                    PosPrimaryButton(
                                                        onClick = {
                                                            if (isIssuingCloudCode) return@PosPrimaryButton
                                                            isIssuingCloudCode = true
                                                            cloudActionError = null
                                                            cloudActionSuccess = null
                                                            copiedFeedback = false
                                                            onIssueCodeForRequest(selectedRequest, cloudSelectedPlan) { res ->
                                                                isIssuingCloudCode = false
                                                                res.onSuccess { license ->
                                                                    issuedLicenseDisplay = license
                                                                    cloudActionSuccess = strings.generatorCodeSavedNotice
                                                                }.onFailure { err ->
                                                                    cloudActionError = err.message
                                                                }
                                                            }
                                                        },
                                                        enabled = !isIssuingCloudCode,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .testTag("issue_cloud_code_button")
                                                    ) {
                                                        if (isIssuingCloudCode) {
                                                            CircularProgressIndicator(
                                                                modifier = Modifier.size(18.dp),
                                                                strokeWidth = 2.dp,
                                                                color = MaterialTheme.colorScheme.onPrimary
                                                            )
                                                            Spacer(modifier = Modifier.width(8.dp))
                                                            Text(strings.generatorIssuingButton)
                                                        } else {
                                                            Icon(
                                                                imageVector = Icons.Outlined.Key,
                                                                contentDescription = null,
                                                                modifier = Modifier.size(18.dp)
                                                            )
                                                            Spacer(modifier = Modifier.width(6.dp))
                                                            Text(strings.generatorIssueAndSaveButton)
                                                        }
                                                    }

                                                    if (selectedRequest.issuedCodeHash != null && issuedLicenseDisplay == null) {
                                                        PosSubtleButton(
                                                            onClick = {
                                                                if (isLoadingLastCode) return@PosSubtleButton
                                                                isLoadingLastCode = true
                                                                cloudActionError = null
                                                                onLoadIssuedCode(selectedRequest) { res ->
                                                                    isLoadingLastCode = false
                                                                    res.onSuccess { rec ->
                                                                        if (rec != null) {
                                                                            issuedLicenseDisplay = GeneratedLicense(
                                                                                deviceCode = rec.deviceCode,
                                                                                formattedDeviceCode = LicenseManager.formatDeviceCode(rec.deviceCode),
                                                                                key = LicenseManager.normalizeKey(rec.formattedKey),
                                                                                formattedKey = rec.formattedKey,
                                                                                type = rec.parsedPlanType,
                                                                                expiresAtMillis = if (rec.parsedPlanType == LicenseType.LIFETIME || rec.expiresAtMillis <= 0L) null else rec.expiresAtMillis
                                                                            )
                                                                        } else {
                                                                            cloudActionError = strings.generatorCodeUnavailable
                                                                        }
                                                                    }.onFailure { err ->
                                                                        cloudActionError = err.message
                                                                    }
                                                                }
                                                            },
                                                            enabled = !isLoadingLastCode,
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .testTag("view_last_issued_code_button")
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Outlined.Refresh,
                                                                contentDescription = stringResource(R.string.cd_refresh_requests),
                                                                modifier = Modifier.size(16.dp)
                                                            )
                                                            Spacer(modifier = Modifier.width(6.dp))
                                                            Text(strings.generatorViewIssuedCodeButton)
                                                        }
                                                    }

                                                    // Result card for issued cloud code
                                                    issuedLicenseDisplay?.let { generated ->
                                                        GeneratedKeyResultCard(
                                                            generated = generated,
                                                            copiedFeedback = copiedFeedback,
                                                            strings = strings,
                                                            showActivateOwnButton = false,
                                                            ownActivateError = null,
                                                            onCopy = {
                                                                onCopyKey(generated.formattedKey)
                                                                copiedFeedback = true
                                                            },
                                                            onShare = {
                                                                onShareKey(buildShareMessageForLicense(generated, strings))
                                                            },
                                                            onActivateOwn = {}
                                                        )
                                                    }

                                                    // Secondary owner management actions
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        if (selectedRequest.parsedStatus != LicenseRequestStatus.PENDING) {
                                                            PosSubtleButton(
                                                                onClick = {
                                                                    onResetRequestToPending(selectedRequest.userId) { res ->
                                                                        res.onSuccess {
                                                                            issuedLicenseDisplay = null
                                                                            cloudActionSuccess = null
                                                                        }.onFailure { err ->
                                                                            cloudActionError = err.message
                                                                        }
                                                                    }
                                                                },
                                                                modifier = Modifier
                                                                    .weight(1f)
                                                                    .testTag("reset_request_pending_button")
                                                            ) {
                                                                Icon(
                                                                    imageVector = Icons.Outlined.RestartAlt,
                                                                    contentDescription = null,
                                                                    modifier = Modifier.size(16.dp)
                                                                )
                                                                Spacer(modifier = Modifier.width(4.dp))
                                                                Text(
                                                                    text = strings.generatorResetPendingButton,
                                                                    style = MaterialTheme.typography.labelMedium,
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis
                                                                )
                                                            }
                                                        }
                                                        PosSubtleButton(
                                                            onClick = { pendingDeleteRequest = selectedRequest },
                                                            borderColor = colors.deficit.copy(alpha = 0.5f),
                                                            contentColor = colors.deficit,
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .testTag("delete_request_button")
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Outlined.DeleteOutline,
                                                                contentDescription = null,
                                                                modifier = Modifier.size(16.dp)
                                                            )
                                                            Spacer(modifier = Modifier.width(4.dp))
                                                            Text(
                                                                text = strings.generatorDeleteRequestButton,
                                                                style = MaterialTheme.typography.labelMedium
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        // Manual Key Generator Tab
                        Text(
                            text = strings.generatorSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.generatorDeviceCodeLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${targetDeviceInput.length}/${LicenseManager.DEVICE_CODE_LENGTH}",
                                style = monoNumericStyle(fontSizeSp = 12, fontWeight = FontWeight.Bold),
                                color = if (targetDeviceInput.length == LicenseManager.DEVICE_CODE_LENGTH) {
                                    colors.success
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }

                        OutlinedTextField(
                            value = targetDeviceInput,
                            onValueChange = { raw ->
                                targetDeviceInput = LicenseManager.normalizeCode(raw)
                                    .take(LicenseManager.DEVICE_CODE_LENGTH)
                                generatorError = null
                                generatedLicense = null
                            },
                            placeholder = {
                                Text(
                                    text = "K7M2-9P4X",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                )
                            },
                            singleLine = true,
                            visualTransformation = DashedCodeVisualTransformation(groupSize = 4),
                            trailingIcon = {
                                IconButton(
                                    onClick = {
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        val pasted = clipboard.primaryClip?.getItemAt(0)
                                            ?.coerceToText(context)?.toString().orEmpty()
                                        val patternMatch = Regex(
                                            """\b[23456789A-HJ-NP-Z]{4}-[23456789A-HJ-NP-Z]{4}\b""",
                                            RegexOption.IGNORE_CASE
                                        ).find(pasted)?.value
                                        val clean = LicenseManager.normalizeCode(patternMatch ?: pasted)
                                            .take(LicenseManager.DEVICE_CODE_LENGTH)
                                        if (clean.isNotEmpty()) {
                                            targetDeviceInput = clean
                                            generatorError = null
                                            generatedLicense = null
                                        }
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("generator_paste_device_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.ContentPaste,
                                        contentDescription = stringResource(R.string.cd_paste_code),
                                        tint = colors.cyan
                                    )
                                }
                            },
                            textStyle = monoNumericStyle(fontSizeSp = 18, fontWeight = FontWeight.Bold).copy(
                                textAlign = TextAlign.Center,
                                letterSpacing = 2.sp
                            ),
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Characters,
                                keyboardType = KeyboardType.Ascii,
                                autoCorrectEnabled = false,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(onDone = { attemptGenerateManual() }),
                            isError = generatorError != null,
                            shape = MaterialTheme.shapes.small,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                errorContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                focusedBorderColor = colors.cyan,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                                errorBorderColor = colors.deficit
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("generator_device_code_input")
                        )

                        if (licenseStatus.deviceCode.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = colors.cyan.copy(alpha = 0.1f),
                                border = BorderStroke(1.dp, colors.cyan.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        targetDeviceInput = licenseStatus.deviceCode
                                        generatorError = null
                                        generatedLicense = null
                                    }
                                    .testTag("generator_use_own_device_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.PhoneAndroid,
                                        contentDescription = null,
                                        tint = colors.cyan,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = strings.generatorUseThisDevice(licenseStatus.formattedDeviceCode),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.cyan
                                    )
                                }
                            }
                        }

                        Text(
                            text = strings.generatorDurationLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        PlanDurationGrid(
                            selectedPlan = manualSelectedPlan,
                            onSelectPlan = {
                                manualSelectedPlan = it
                                generatedLicense = null
                            },
                            strings = strings,
                            tagPrefix = "generator_type"
                        )

                        AnimatedVisibility(visible = generatorError != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.testTag("generator_error_text")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ErrorOutline,
                                    contentDescription = null,
                                    tint = colors.deficit,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = generatorError.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.deficit,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        PosPrimaryButton(
                            onClick = attemptGenerateManual,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("generator_create_key_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Key,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.generatorCreateButton, style = MaterialTheme.typography.labelLarge)
                        }

                        AnimatedVisibility(visible = generatedLicense != null) {
                            val generated = generatedLicense ?: return@AnimatedVisibility
                            val isForOwnDevice = generated.deviceCode == licenseStatus.deviceCode
                            val canUpgradeOwn = isForOwnDevice &&
                                (!licenseStatus.isActivated ||
                                    (licenseStatus.type != LicenseType.LIFETIME && generated.type == LicenseType.LIFETIME))

                            GeneratedKeyResultCard(
                                generated = generated,
                                copiedFeedback = copiedFeedback,
                                strings = strings,
                                showActivateOwnButton = canUpgradeOwn,
                                ownActivateError = ownActivateError,
                                onCopy = {
                                    onCopyKey(generated.formattedKey)
                                    copiedFeedback = true
                                },
                                onShare = {
                                    onShareKey(buildShareMessageForLicense(generated, strings))
                                },
                                onActivateOwn = {
                                    onActivateKey(generated.key) { res ->
                                        when (res) {
                                            is ActivationResult.Success -> onDismiss()
                                            ActivationResult.AlreadyUsed -> ownActivateError = strings.activationErrorUsed
                                            ActivationResult.KeyExpired -> ownActivateError = strings.activationErrorExpired
                                            ActivationResult.InvalidFormat -> ownActivateError = strings.activationErrorFormat
                                            ActivationResult.InvalidKey -> ownActivateError = strings.activationErrorInvalid
                                            is ActivationResult.Locked -> ownActivateError = strings.activationErrorLocked(res.secondsRemaining)
                                        }
                                    }
                                }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(2.dp))
                }
            }
        }
    }
}

@Composable
private fun SegmentTabButton(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.posColors
    val bg = if (selected) colors.cyan.copy(alpha = 0.16f) else Color.Transparent
    val fg = if (selected) colors.cyan else MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = bg,
        border = if (selected) BorderStroke(1.dp, colors.cyan.copy(alpha = 0.5f)) else null,
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun RequestItemCard(
    request: LicenseRequest,
    selected: Boolean,
    strings: AppStrings,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.posColors
    val (statusText, statusColor) = when (request.parsedStatus) {
        LicenseRequestStatus.PENDING -> strings.generatorStatusPending to colors.cyan
        LicenseRequestStatus.CODE_ISSUED -> strings.generatorStatusCodeIssued to MaterialTheme.colorScheme.primary
        LicenseRequestStatus.ACTIVE -> strings.generatorStatusActive to colors.success
        LicenseRequestStatus.EXPIRED -> strings.generatorStatusExpired to colors.deficit
    }

    Surface(
        shape = MaterialTheme.shapes.small,
        color = if (selected) colors.cyan.copy(alpha = 0.10f) else MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) colors.cyan else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = request.displayName.ifBlank { request.email },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .background(statusColor.copy(alpha = 0.16f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = statusColor
                    )
                }
            }
            Text(
                text = request.email,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = request.deviceModel.ifBlank { "Android" },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = LicenseManager.formatDeviceCode(request.deviceCode),
                    style = monoNumericStyle(fontSizeSp = 12, fontWeight = FontWeight.Bold),
                    color = colors.cyan
                )
            }
            if (request.parsedStatus == LicenseRequestStatus.ACTIVE) {
                val planText = planDisplayLabel(request.parsedPlanType, strings)
                val expText = if (request.parsedPlanType == LicenseType.LIFETIME || request.expiresAtMillis <= 0L) {
                    strings.generatorNoExpiry
                } else {
                    LicenseManager.formatExpiryDate(request.expiresAtMillis)
                }
                Text(
                    text = strings.generatorActiveUntilLabel(planText, expText),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.success,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun PlanDurationGrid(
    selectedPlan: LicenseType,
    onSelectPlan: (LicenseType) -> Unit,
    strings: AppStrings,
    tagPrefix: String
) {
    val oneMonthExp = remember {
        LicenseManager.previewExpiryMillisForPlan(LicenseType.ONE_MONTH)
            ?.let { LicenseManager.formatExpiryDate(it) } ?: "--/--/----"
    }
    val threeMonthsExp = remember {
        LicenseManager.previewExpiryMillisForPlan(LicenseType.THREE_MONTHS)
            ?.let { LicenseManager.formatExpiryDate(it) } ?: "--/--/----"
    }
    val oneYearExp = remember {
        LicenseManager.previewExpiryMillisForPlan(LicenseType.ONE_YEAR)
            ?.let { LicenseManager.formatExpiryDate(it) } ?: "--/--/----"
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DurationOptionCard(
                title = strings.planOneMonth,
                subtitle = strings.generatorExpiresPreview(oneMonthExp),
                icon = Icons.Outlined.Today,
                selected = selectedPlan == LicenseType.ONE_MONTH,
                onClick = { onSelectPlan(LicenseType.ONE_MONTH) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("${tagPrefix}_1m")
            )
            DurationOptionCard(
                title = strings.planThreeMonths,
                subtitle = strings.generatorExpiresPreview(threeMonthsExp),
                icon = Icons.Outlined.EventRepeat,
                selected = selectedPlan == LicenseType.THREE_MONTHS,
                onClick = { onSelectPlan(LicenseType.THREE_MONTHS) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("${tagPrefix}_3m")
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DurationOptionCard(
                title = strings.planOneYear,
                subtitle = strings.generatorExpiresPreview(oneYearExp),
                icon = Icons.Outlined.CalendarMonth,
                selected = selectedPlan == LicenseType.ONE_YEAR,
                onClick = { onSelectPlan(LicenseType.ONE_YEAR) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("${tagPrefix}_1y")
            )
            DurationOptionCard(
                title = strings.planLifetime,
                subtitle = strings.generatorNoExpiry,
                icon = Icons.Outlined.AllInclusive,
                selected = selectedPlan == LicenseType.LIFETIME,
                onClick = { onSelectPlan(LicenseType.LIFETIME) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("${tagPrefix}_lifetime")
            )
        }
    }
}

@Composable
private fun GeneratedKeyResultCard(
    generated: GeneratedLicense,
    copiedFeedback: Boolean,
    strings: AppStrings,
    showActivateOwnButton: Boolean,
    ownActivateError: String?,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onActivateOwn: () -> Unit
) {
    val colors = MaterialTheme.posColors

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = colors.success.copy(alpha = 0.09f),
        border = BorderStroke(1.dp, colors.success.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = strings.generatorResultLabel,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = colors.success,
                letterSpacing = 0.8.sp
            )
            Text(
                text = generated.formattedKey,
                style = monoNumericStyle(fontSizeSp = 21, fontWeight = FontWeight.ExtraBold).copy(
                    letterSpacing = 1.5.sp
                ),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("generator_result_key")
            )

            val summary = if (generated.type == LicenseType.LIFETIME) {
                strings.generatorSummaryLifetime(generated.formattedDeviceCode)
            } else {
                val expText = generated.expiresAtMillis?.let {
                    LicenseManager.formatExpiryDate(it)
                } ?: "--/--/----"
                strings.generatorSummaryPlan(
                    generated.formattedDeviceCode,
                    planDisplayLabel(generated.type, strings),
                    expText
                )
            }
            Text(
                text = summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PosSubtleButton(
                    onClick = onCopy,
                    borderColor = if (copiedFeedback) colors.success else MaterialTheme.colorScheme.outline,
                    contentColor = if (copiedFeedback) colors.success else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("generator_copy_key_button")
                ) {
                    Icon(
                        imageVector = if (copiedFeedback) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (copiedFeedback) strings.copiedLabel else strings.copyButton,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                PosSubtleButton(
                    onClick = onShare,
                    borderColor = colors.whatsapp.copy(alpha = 0.7f),
                    contentColor = colors.whatsapp,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("generator_share_key_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.sendButton, style = MaterialTheme.typography.labelLarge)
                }
            }

            if (showActivateOwnButton) {
                PosWhatsAppButton(
                    onClick = onActivateOwn,
                    modifier = Modifier.testTag("generator_activate_own_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.LockOpen,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = strings.generatorActivateOwnButton,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            if (ownActivateError != null) {
                Text(
                    text = ownActivateError,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.deficit,
                    textAlign = TextAlign.Center
                )
            }

            Text(
                text = strings.generatorSingleDeviceNote(generated.formattedDeviceCode),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

private fun buildShareMessageForLicense(generated: GeneratedLicense, strings: AppStrings): String {
    return if (generated.type == LicenseType.LIFETIME) {
        strings.generatorShareLifetimeText(
            generated.formattedDeviceCode,
            generated.formattedKey
        )
    } else {
        val expText = generated.expiresAtMillis?.let {
            LicenseManager.formatExpiryDate(it)
        } ?: "--/--/----"
        strings.generatorSharePlanText(
            generated.formattedDeviceCode,
            generated.formattedKey,
            planDisplayLabel(generated.type, strings),
            expText
        )
    }
}

@Composable
private fun DurationOptionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.posColors
    val borderColor = if (selected) colors.cyan else MaterialTheme.colorScheme.outlineVariant
    val bgColor = if (selected) {
        colors.cyan.copy(alpha = 0.14f)
    } else {
        MaterialTheme.colorScheme.surface
    }
    val accent = if (selected) colors.cyan else MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        shape = MaterialTheme.shapes.small,
        color = bgColor,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
        modifier = modifier
            .heightIn(min = 60.dp)
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(17.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
