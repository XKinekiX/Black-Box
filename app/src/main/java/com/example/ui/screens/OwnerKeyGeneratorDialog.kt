package com.example.ui.screens

import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.EventRepeat
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.example.ui.components.DashedCodeVisualTransformation
import com.example.ui.components.PosPrimaryButton
import com.example.ui.components.PosSubtleButton
import com.example.ui.components.PosWhatsAppButton
import com.example.ui.components.monoNumericStyle
import com.example.ui.theme.appStrings
import com.example.ui.theme.posColors
import kotlinx.coroutines.delay

@Composable
fun OwnerKeyGeneratorDialog(
    licenseStatus: LicenseStatus,
    initialLockSeconds: Int,
    onVerifyPin: (String) -> PinVerifyResult,
    onGenerateKey: (rawDeviceCode: String, isLifetime: Boolean) -> GenerateKeyResult,
    onCopyKey: (String) -> Unit,
    onShareKey: (String) -> Unit,
    onActivateKey: (String) -> ActivationResult,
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

    var targetDeviceInput by remember { mutableStateOf("") }
    var isLifetime by remember { mutableStateOf(false) }
    var generatorError by remember { mutableStateOf<String?>(null) }
    var generatedLicense by remember { mutableStateOf<GeneratedLicense?>(null) }
    var copiedFeedback by remember { mutableStateOf(false) }
    var ownActivateError by remember { mutableStateOf<String?>(null) }

    val quarterlyPreviewDate = remember {
        LicenseManager.formatExpiryDate(LicenseManager.previewQuarterlyExpiryMillis())
    }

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

    val attemptGenerate: () -> Unit = {
        ownActivateError = null
        copiedFeedback = false
        when (val result = onGenerateKey(targetDeviceInput, isLifetime)) {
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
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .widthIn(max = 440.dp)
                .fillMaxWidth()
                .imePadding()
                .testTag("owner_generator_dialog")
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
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
                    Text(
                        text = strings.generatorSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    // Target device code input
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
                        keyboardActions = KeyboardActions(onDone = { attemptGenerate() }),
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

                    // Quick fill with current phone's device code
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

                    // License duration picker
                    Text(
                        text = strings.generatorDurationLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DurationOptionCard(
                            title = strings.generatorQuarterlyOption,
                            subtitle = strings.generatorExpiresPreview(quarterlyPreviewDate),
                            icon = Icons.Outlined.EventRepeat,
                            selected = !isLifetime,
                            onClick = {
                                isLifetime = false
                                generatedLicense = null
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("generator_type_quarterly")
                        )
                        DurationOptionCard(
                            title = strings.generatorLifetimeOption,
                            subtitle = strings.generatorNoExpiry,
                            icon = Icons.Outlined.AllInclusive,
                            selected = isLifetime,
                            onClick = {
                                isLifetime = true
                                generatedLicense = null
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("generator_type_lifetime")
                        )
                    }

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
                        onClick = attemptGenerate,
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

                    // Generated key result
                    AnimatedVisibility(visible = generatedLicense != null) {
                        val generated = generatedLicense ?: return@AnimatedVisibility
                        val isForOwnDevice = generated.deviceCode == licenseStatus.deviceCode
                        val canUpgradeOwn = isForOwnDevice &&
                            (!licenseStatus.isActivated ||
                                (licenseStatus.type == LicenseType.QUARTERLY && generated.type == LicenseType.LIFETIME))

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
                                    strings.generatorSummaryQuarterly(generated.formattedDeviceCode, expText)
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
                                        onClick = {
                                            onCopyKey(generated.formattedKey)
                                            copiedFeedback = true
                                        },
                                        borderColor = if (copiedFeedback) colors.success else MaterialTheme.colorScheme.outline,
                                        contentColor = if (copiedFeedback) colors.success else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("generator_copy_key_button")
                                    ) {
                                        Icon(
                                            imageVector = if (copiedFeedback) {
                                                Icons.Outlined.Check
                                            } else {
                                                Icons.Outlined.ContentCopy
                                            },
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
                                        onClick = {
                                            val shareBody = if (generated.type == LicenseType.LIFETIME) {
                                                strings.generatorShareLifetimeText(
                                                    generated.formattedDeviceCode,
                                                    generated.formattedKey
                                                )
                                            } else {
                                                val expText = generated.expiresAtMillis?.let {
                                                    LicenseManager.formatExpiryDate(it)
                                                } ?: "--/--/----"
                                                strings.generatorShareQuarterlyText(
                                                    generated.formattedDeviceCode,
                                                    generated.formattedKey,
                                                    expText
                                                )
                                            }
                                            onShareKey(shareBody)
                                        },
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

                                if (canUpgradeOwn) {
                                    PosWhatsAppButton(
                                        onClick = {
                                            when (val res = onActivateKey(generated.key)) {
                                                is ActivationResult.Success -> onDismiss()
                                                ActivationResult.AlreadyUsed -> {
                                                    ownActivateError = strings.activationErrorUsed
                                                }
                                                ActivationResult.KeyExpired -> {
                                                    ownActivateError = strings.activationErrorExpired
                                                }
                                                ActivationResult.InvalidFormat -> {
                                                    ownActivateError = strings.activationErrorFormat
                                                }
                                                ActivationResult.InvalidKey -> {
                                                    ownActivateError = strings.activationErrorInvalid
                                                }
                                                is ActivationResult.Locked -> {
                                                    ownActivateError = strings.activationErrorLocked(res.secondsRemaining)
                                                }
                                            }
                                        },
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
                                        text = ownActivateError.orEmpty(),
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

                    Spacer(modifier = Modifier.height(2.dp))
                }
            }
        }
    }
}

@Composable
private fun DurationOptionCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.posColors
    val borderColor = if (selected) colors.cyan else MaterialTheme.colorScheme.outlineVariant
    val bgColor = if (selected) {
        colors.cyan.copy(alpha = 0.14f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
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
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}
