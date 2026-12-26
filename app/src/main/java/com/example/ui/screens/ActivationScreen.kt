package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.license.ActivationResult
import com.example.data.license.LicenseManager
import com.example.data.license.LicenseStatus
import com.example.data.license.LicenseType
import com.example.data.remote.LicenseRequest
import com.example.data.remote.LicenseRequestStatus
import com.example.ui.components.DashedCodeVisualTransformation
import com.example.ui.components.PosPrimaryButton
import com.example.ui.components.PosSubtleButton
import com.example.ui.components.monoNumericStyle
import com.example.ui.theme.AppStrings
import com.example.ui.theme.appStrings
import com.example.ui.theme.posColors

@Composable
fun ActivationScreen(
    licenseStatus: LicenseStatus,
    userEmail: String,
    deviceModel: String,
    cloudRequest: LicenseRequest?,
    isCloudSyncing: Boolean,
    cloudError: String?,
    isActivating: Boolean,
    isDarkTheme: Boolean,
    language: String,
    onToggleTheme: () -> Unit,
    onSelectLanguage: (String) -> Unit,
    onActivateKey: (String, (ActivationResult) -> Unit) -> Unit,
    onRetryCloudSync: () -> Unit,
    onRequestRenewal: () -> Unit,
    onSignOut: () -> Unit,
    onCopyDeviceCode: (String) -> Unit,
    onShareDeviceCode: (String) -> Unit,
    onOpenOwnerGenerator: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.posColors
    val strings = MaterialTheme.appStrings
    var keyInput by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var logoTapCount by remember { mutableIntStateOf(0) }
    var lastLogoTapMillis by remember { mutableLongStateOf(0L) }

    val glowColor = colors.cyan.copy(alpha = if (isDarkTheme) 0.16f else 0.12f)
    val bgColor = MaterialTheme.colorScheme.background

    val tryActivate: () -> Unit = {
        if (!isActivating) {
            onActivateKey(keyInput) { result ->
                when (result) {
                    is ActivationResult.Success -> {
                        errorMessage = null
                    }
                    ActivationResult.InvalidFormat -> {
                        errorMessage = strings.activationErrorFormat
                    }
                    ActivationResult.AlreadyUsed -> {
                        errorMessage = strings.activationErrorUsed
                    }
                    ActivationResult.InvalidKey -> {
                        errorMessage = strings.activationErrorInvalid
                    }
                    ActivationResult.KeyExpired -> {
                        errorMessage = strings.activationErrorExpired
                    }
                    is ActivationResult.Locked -> {
                        errorMessage = strings.activationErrorLocked(result.secondsRemaining)
                    }
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor)
            .drawBehind {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(glowColor, bgColor),
                        center = Offset(size.width * 0.5f, size.height * 0.18f),
                        radius = size.maxDimension * 0.65f
                    )
                )
            }
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 480.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top controls: Language + Theme
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            onSelectLanguage(if (language == "en") "es" else "en")
                        }
                        .testTag("activation_lang_toggle")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Language,
                            contentDescription = stringResource(R.string.cd_language),
                            tint = colors.cyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (language == "en") "EN / ES" else "ES / EN",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    IconButton(
                        onClick = onToggleTheme,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("activation_theme_toggle")
                    ) {
                        Icon(
                            imageVector = if (isDarkTheme) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                            contentDescription = stringResource(R.string.cd_toggle_theme),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // App Photo / Launcher Logo (5 quick taps opens owner panel)
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.5.dp, colors.cyan.copy(alpha = 0.5f)),
                tonalElevation = 6.dp,
                shadowElevation = 8.dp,
                modifier = Modifier.size(96.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_launcher_image),
                    contentDescription = stringResource(R.string.cd_app_logo),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(26.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            val now = System.currentTimeMillis()
                            if (now - lastLogoTapMillis > 1800L) {
                                logoTapCount = 1
                            } else {
                                logoTapCount += 1
                            }
                            lastLogoTapMillis = now
                            if (logoTapCount >= 5) {
                                logoTapCount = 0
                                onOpenOwnerGenerator()
                            }
                        }
                        .testTag("activation_app_logo")
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = stringResource(R.string.header_title),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 2.sp,
                color = MaterialTheme.colorScheme.onBackground
            )

            Spacer(modifier = Modifier.height(6.dp))

            Surface(
                shape = RoundedCornerShape(50),
                color = colors.cyan.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, colors.cyan.copy(alpha = 0.35f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.VerifiedUser,
                        contentDescription = null,
                        tint = colors.cyan,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = strings.activationBadge,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.cyan,
                        letterSpacing = 0.8.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Verified Google Account Chip + Sign Out
            if (userEmail.isNotBlank()) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, colors.success.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AccountCircle,
                            contentDescription = null,
                            tint = colors.success,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = userEmail,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${strings.verifiedAccountBadge} · $deviceModel",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.success,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = onSignOut,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("activation_sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.Logout,
                                contentDescription = stringResource(R.string.cd_sign_out),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            // Live Cloud Sync / Request Status Banner
            when {
                isCloudSyncing -> {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = colors.cyan
                            )
                            Text(
                                text = strings.activationVerifyingCloud,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                cloudError != null -> {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = colors.deficit.copy(alpha = 0.1f),
                        border = BorderStroke(1.dp, colors.deficit.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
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
                                text = cloudError,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.deficit,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onRetryCloudSync) {
                                Icon(
                                    imageVector = Icons.Outlined.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(strings.activationCloudErrorRetry)
                            }
                        }
                    }
                }

                cloudRequest?.parsedStatus == LicenseRequestStatus.CODE_ISSUED -> {
                    val planText = planDisplayLabel(cloudRequest.parsedPlanType, strings)
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = colors.success.copy(alpha = 0.13f),
                        border = BorderStroke(1.dp, colors.success.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp)
                            .testTag("cloud_code_issued_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CheckCircle,
                                contentDescription = null,
                                tint = colors.success,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = strings.activationCloudCodeIssuedTitle,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.success
                                )
                                Text(
                                    text = strings.activationCloudCodeIssuedBody(planText),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                cloudRequest?.parsedStatus == LicenseRequestStatus.PENDING -> {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = colors.cyan.copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, colors.cyan.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp)
                            .testTag("cloud_pending_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CloudDone,
                                contentDescription = null,
                                tint = colors.cyan,
                                modifier = Modifier.size(19.dp)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = strings.activationCloudPendingTitle,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.cyan
                                )
                                Text(
                                    text = strings.activationCloudPendingBody,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Developer & App Purpose Card
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                val authorName = "Allens Serize Souto"
                val descText = strings.activationDescription
                val startIdx = descText.indexOf(authorName)
                val annotatedDesc = buildAnnotatedString {
                    if (startIdx >= 0) {
                        append(descText.substring(0, startIdx))
                        withStyle(
                            SpanStyle(fontWeight = FontWeight.Bold, color = colors.cyan)
                        ) { append(authorName) }
                        append(descText.substring(startIdx + authorName.length))
                    } else {
                        append(descText)
                    }
                }

                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = annotatedDesc,
                        style = MaterialTheme.typography.bodyMedium,
                        lineHeight = 22.sp,
                        textAlign = TextAlign.Start,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Expired banner if a previous timed license ran out
            AnimatedVisibility(visible = licenseStatus.isExpired) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = colors.deficit.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, colors.deficit.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Schedule,
                                contentDescription = null,
                                tint = colors.deficit,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = strings.activationExpiredNotice,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = colors.deficit
                            )
                        }
                        if (cloudRequest != null) {
                            PosSubtleButton(
                                onClick = onRequestRenewal,
                                borderColor = colors.deficit.copy(alpha = 0.6f),
                                contentColor = colors.deficit,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("request_renewal_button")
                            ) {
                                Text(
                                    text = strings.activationRequestRenewalButton,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }
            }

            // Step 1: Unique Device Code Card
            val formattedDeviceCode = licenseStatus.formattedDeviceCode.ifBlank { "----" }
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, colors.cyan.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PhoneAndroid,
                            contentDescription = null,
                            tint = colors.cyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = strings.activationDeviceCodeTitle,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Text(
                        text = strings.activationDeviceCodeHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = colors.cyan.copy(alpha = 0.1f),
                        border = BorderStroke(1.dp, colors.cyan.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = formattedDeviceCode,
                            style = monoNumericStyle(fontSizeSp = 22, fontWeight = FontWeight.ExtraBold).copy(
                                letterSpacing = 2.5.sp
                            ),
                            color = colors.cyan,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp)
                                .testTag("device_code_text")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PosSubtleButton(
                            onClick = { onCopyDeviceCode(formattedDeviceCode) },
                            borderColor = colors.cyan.copy(alpha = 0.5f),
                            contentColor = colors.cyan,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("copy_device_code_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.copyButton, style = MaterialTheme.typography.labelLarge)
                        }

                        PosSubtleButton(
                            onClick = {
                                val text = if (userEmail.isNotBlank()) {
                                    strings.activationShareAccountDeviceText(
                                        userEmail,
                                        deviceModel,
                                        formattedDeviceCode
                                    )
                                } else {
                                    strings.activationShareDeviceText(formattedDeviceCode)
                                }
                                onShareDeviceCode(text)
                            },
                            borderColor = colors.whatsapp.copy(alpha = 0.7f),
                            contentColor = colors.whatsapp,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("share_device_code_button")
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
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Step 2: Key Input Card
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Key,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = strings.activationKeyPrompt,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = "${keyInput.length}/${LicenseManager.KEY_LENGTH}",
                            style = monoNumericStyle(fontSizeSp = 12, fontWeight = FontWeight.Bold),
                            color = if (keyInput.length == LicenseManager.KEY_LENGTH) {
                                colors.success
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }

                    OutlinedTextField(
                        value = keyInput,
                        onValueChange = { raw ->
                            val clean = LicenseManager.normalizeKey(raw).take(LicenseManager.KEY_LENGTH)
                            keyInput = clean
                            if (errorMessage != null) {
                                errorMessage = null
                            }
                        },
                        placeholder = {
                            Text(
                                text = strings.activationKeyPlaceholder,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                            )
                        },
                        singleLine = true,
                        visualTransformation = DashedCodeVisualTransformation(groupSize = 4),
                        textStyle = monoNumericStyle(fontSizeSp = 18, fontWeight = FontWeight.Bold).copy(
                            textAlign = TextAlign.Center,
                            letterSpacing = 1.5.sp
                        ),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Characters,
                            keyboardType = KeyboardType.Ascii,
                            autoCorrectEnabled = false,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = { tryActivate() }
                        ),
                        isError = errorMessage != null,
                        shape = MaterialTheme.shapes.small,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            errorContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            focusedBorderColor = colors.cyan,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                            errorBorderColor = colors.deficit,
                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("license_key_input")
                    )

                    AnimatedVisibility(visible = errorMessage != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("license_error_text")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = null,
                                tint = colors.deficit,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = errorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = colors.deficit
                            )
                        }
                    }

                    PosPrimaryButton(
                        onClick = tryActivate,
                        enabled = !isActivating,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("activate_license_button")
                    ) {
                        if (isActivating) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = strings.activationVerifyingCloud,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.LockOpen,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = strings.activateButton,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Text(
                        text = strings.activationSingleAccountNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

internal fun planDisplayLabel(plan: LicenseType, strings: AppStrings): String = when (plan) {
    LicenseType.ONE_MONTH -> strings.planOneMonth
    LicenseType.THREE_MONTHS -> strings.planThreeMonths
    LicenseType.ONE_YEAR -> strings.planOneYear
    LicenseType.LIFETIME -> strings.planLifetime
    LicenseType.NONE -> strings.planThreeMonths
}
