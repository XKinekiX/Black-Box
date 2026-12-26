package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.InstallMobile
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.license.LicenseManager
import com.example.data.license.LicenseStatus
import com.example.data.license.LicenseType
import com.example.data.local.ProductCatalogEntity
import com.example.data.local.SessionEntity
import com.example.data.local.SessionFullDetail
import com.example.data.local.TransferEntity
import com.example.data.repository.calculateEffectiveSalary
import com.example.ui.components.PosCard
import com.example.ui.components.PosPrimaryButton
import com.example.ui.components.PosSectionTitle
import com.example.ui.components.PosSubtleButton
import com.example.ui.components.PosTextField
import com.example.ui.components.PosWhatsAppButton
import com.example.ui.components.monoNumericStyle
import com.example.ui.theme.appStrings
import com.example.ui.theme.posColors
import com.example.ui.viewmodel.formatMoney
import com.example.ui.viewmodel.formatQtyForDisplay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

@Composable
fun AdminModalDialog(
    archivedSessions: List<SessionEntity>,
    isDarkTheme: Boolean,
    language: String,
    uiScale: Float,
    licenseStatus: LicenseStatus,
    catalogCount: Int,
    onToggleTheme: () -> Unit,
    onSelectLanguage: (String) -> Unit,
    onSelectUiScale: (Float) -> Unit,
    onOpenCatalogManager: () -> Unit,
    onShareApk: () -> Unit,
    onDismiss: () -> Unit,
    onStartNewSession: () -> Unit,
    onExportAllPdfReport: () -> Unit,
    onExportAllTxtReport: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onOpenHistoryDetail: (Long) -> Unit,
    onDeleteHistorySession: (Long) -> Unit,
    onOpenOwnerGenerator: () -> Unit,
    userEmail: String = "",
    onSignOut: () -> Unit = {}
) {
    BackHandler(onBack = onDismiss)
    var showConfirmNewSession by remember { mutableStateOf(false) }
    var pendingDeleteSession by remember { mutableStateOf<SessionEntity?>(null) }
    var licenseTapCount by remember { mutableIntStateOf(0) }
    var lastLicenseTapMillis by remember { mutableLongStateOf(0L) }
    val colors = MaterialTheme.posColors
    val strings = MaterialTheme.appStrings

    pendingDeleteSession?.let { sessionToDelete ->
        AlertDialog(
            onDismissRequest = { pendingDeleteSession = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(strings.deleteSessionConfirmTitle) },
            text = {
                Text(
                    text = strings.deleteSessionConfirmBody(sessionToDelete.date),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteHistorySession(sessionToDelete.id)
                        pendingDeleteSession = null
                    },
                    modifier = Modifier.testTag("confirm_delete_history_session_button")
                ) {
                    Text(
                        strings.deleteButton,
                        color = colors.deficit,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteSession = null }) {
                    Text(strings.cancelButton, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        )
    }

    if (showConfirmNewSession) {
        AlertDialog(
            onDismissRequest = { showConfirmNewSession = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(strings.startNewSessionTitle) },
            text = {
                Text(
                    text = strings.startNewSessionConfirmBody,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConfirmNewSession = false
                        onStartNewSession()
                    },
                    modifier = Modifier.testTag("confirm_new_session_button")
                ) {
                    Text(
                        strings.confirmButton,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmNewSession = false }) {
                    Text(strings.cancelButton, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .padding(horizontal = 16.dp, vertical = 20.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                PosSectionTitle(
                    title = strings.optionsAndSessionsTitle,
                    trailing = {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("close_admin_modal_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = stringResource(R.string.cd_close_dialog),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                )

                // Theme Toggle Card
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onToggleTheme)
                        .testTag("theme_toggle_row")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (isDarkTheme) Icons.Outlined.DarkMode else Icons.Outlined.LightMode,
                                contentDescription = stringResource(R.string.cd_toggle_theme),
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(18.dp)
                            )
                            Column {
                                Text(
                                    text = if (isDarkTheme) strings.darkModeTitle else strings.lightModeTitle,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = strings.tapToChangeTheme,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = !isDarkTheme,
                            onCheckedChange = { onToggleTheme() },
                            modifier = Modifier.testTag("light_mode_switch")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Language Selector Card (Español / English)
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Language,
                                contentDescription = stringResource(R.string.cd_language),
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(18.dp)
                            )
                            Column {
                                Text(
                                    text = strings.languageLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = strings.languageHint,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            LanguageOptionButton(
                                label = strings.spanishLabel,
                                selected = language != "en",
                                onClick = { onSelectLanguage("es") },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("language_es_button")
                            )
                            LanguageOptionButton(
                                label = strings.englishLabel,
                                selected = language == "en",
                                onClick = { onSelectLanguage("en") },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("language_en_button")
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // UI Scale Selector Card (Shrink / Enlarge UI)
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AspectRatio,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(18.dp)
                            )
                            Column {
                                Text(
                                    text = strings.uiScaleTitle,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = strings.uiScaleHint,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val scaleOptions = listOf(
                                Triple(0.82f, strings.uiScaleXs, "ui_scale_xs"),
                                Triple(0.92f, strings.uiScaleSm, "ui_scale_sm"),
                                Triple(1.00f, strings.uiScaleMd, "ui_scale_md"),
                                Triple(1.15f, strings.uiScaleLg, "ui_scale_lg")
                            )
                            scaleOptions.forEach { (factor, label, tag) ->
                                LanguageOptionButton(
                                    label = label,
                                    selected = abs(uiScale - factor) < 0.03f,
                                    onClick = { onSelectUiScale(factor) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag(tag)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // License Status Card (5 quick taps discreetly opens owner key generator)
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, colors.cyan.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            val now = System.currentTimeMillis()
                            if (now - lastLicenseTapMillis > 1800L) {
                                licenseTapCount = 1
                            } else {
                                licenseTapCount += 1
                            }
                            lastLicenseTapMillis = now
                            if (licenseTapCount >= 5) {
                                licenseTapCount = 0
                                onOpenOwnerGenerator()
                            }
                        }
                        .testTag("license_status_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.VerifiedUser,
                            contentDescription = null,
                            tint = colors.cyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Column {
                            Text(
                                text = strings.licenseCardTitle,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            val licenseDetail = if (licenseStatus.type == LicenseType.LIFETIME) {
                                strings.licenseLifetimeLabel
                            } else {
                                val expDateStr = licenseStatus.expiresAtMillis?.let {
                                    LicenseManager.formatExpiryDate(it)
                                } ?: "--/--/----"
                                strings.licensePlanLabel(
                                    planDisplayLabel(licenseStatus.type, strings),
                                    licenseStatus.daysRemaining ?: 0,
                                    expDateStr
                                )
                            }
                            Text(
                                text = licenseDetail,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.cyan
                            )
                            if (licenseStatus.formattedDeviceCode.isNotBlank()) {
                                Text(
                                    text = strings.licenseDeviceCodeLabel(licenseStatus.formattedDeviceCode),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                if (userEmail.isNotBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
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
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = userEmail,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = strings.verifiedAccountBadge,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.success
                                )
                            }
                            TextButton(
                                onClick = {
                                    onDismiss()
                                    onSignOut()
                                },
                                modifier = Modifier.testTag("admin_sign_out_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.Logout,
                                    contentDescription = stringResource(R.string.cd_sign_out),
                                    tint = colors.deficit,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = strings.signOutButton,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.deficit
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                PosPrimaryButton(
                    onClick = { showConfirmNewSession = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("start_new_session_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Flag,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.startNewSessionButton, style = MaterialTheme.typography.labelLarge)
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = strings.startNewSessionDesc,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(12.dp))

                PosSubtleButton(
                    onClick = {
                        onDismiss()
                        onOpenCatalogManager()
                    },
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    borderColor = MaterialTheme.colorScheme.outline,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_catalog_manager_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Bookmarks,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.savedProductsButton(catalogCount), style = MaterialTheme.typography.labelLarge)
                }

                Spacer(modifier = Modifier.height(8.dp))

                PosSubtleButton(
                    onClick = onShareApk,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    borderColor = colors.surplus.copy(alpha = 0.6f),
                    contentColor = colors.surplus,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("share_apk_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.InstallMobile,
                        contentDescription = stringResource(R.string.cd_share_apk),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.shareApkButton, style = MaterialTheme.typography.labelLarge)
                }

                Spacer(modifier = Modifier.height(8.dp))

                PosSubtleButton(
                    onClick = onExportAllPdfReport,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    borderColor = colors.deficit.copy(alpha = 0.6f),
                    contentColor = colors.deficit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("export_pdf_report_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PictureAsPdf,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.savePdfReportButton, style = MaterialTheme.typography.labelLarge)
                }

                Spacer(modifier = Modifier.height(8.dp))

                PosSubtleButton(
                    onClick = onExportAllTxtReport,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    borderColor = colors.cyan.copy(alpha = 0.6f),
                    contentColor = colors.cyan,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("export_txt_report_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Description,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.exportTxtButton, style = MaterialTheme.typography.labelLarge)
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PosSubtleButton(
                        onClick = onExportBackup,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        borderColor = MaterialTheme.colorScheme.outline,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_backup_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Download,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(strings.backupJsonButton, style = MaterialTheme.typography.labelMedium)
                    }

                    PosSubtleButton(
                        onClick = onImportBackup,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        borderColor = MaterialTheme.colorScheme.outline,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("import_backup_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Upload,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(strings.restoreButton, style = MaterialTheme.typography.labelMedium)
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = strings.historyTitle,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = strings.historySubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))

                if (archivedSessions.isEmpty()) {
                    Text(
                        text = strings.noArchivedSessions,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 240.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        archivedSessions.forEach { history ->
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clickable { onOpenHistoryDetail(history.id) }
                                    .testTag("history_session_card_${history.id}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = history.date,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            ShiftBadge(shift = history.shift)
                                        }
                                        if (history.workerName.isNotBlank()) {
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = "${strings.workerLabel}: ${history.workerName}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.cyan,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Text(
                                            text = strings.salesSummaryLine(
                                                formatMoney(history.totalSalesSnapshot),
                                                history.salesCountSnapshot
                                            ),
                                            style = monoNumericStyle(fontSizeSp = 12, fontWeight = FontWeight.Medium),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        IconButton(
                                            onClick = { pendingDeleteSession = history },
                                            modifier = Modifier
                                                .size(44.dp)
                                                .testTag("delete_history_session_${history.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.DeleteOutline,
                                                contentDescription = stringResource(R.string.cd_delete_archived_session),
                                                tint = colors.deficit,
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                            contentDescription = stringResource(R.string.cd_view_session_detail),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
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
}

@Composable
private fun LanguageOptionButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun CatalogManagerDialog(
    catalog: List<ProductCatalogEntity>,
    onDismiss: () -> Unit,
    onSaveProduct: (oldName: String?, newName: String, priceInput: String) -> Unit,
    onDeleteProduct: (String) -> Unit,
    onAddToCart: (ProductCatalogEntity) -> Unit
) {
    BackHandler(onBack = onDismiss)
    var searchQuery by remember { mutableStateOf("") }
    var editingOldName by remember { mutableStateOf<String?>(null) }
    var nameInput by remember { mutableStateOf("") }
    var priceInput by remember { mutableStateOf("") }
    val colors = MaterialTheme.posColors
    val strings = MaterialTheme.appStrings

    val filtered = remember(catalog, searchQuery) {
        val q = searchQuery.trim().uppercase(Locale.getDefault())
        if (q.isEmpty()) catalog else catalog.filter { it.name.contains(q) }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PosSectionTitle(
                    title = strings.catalogModalTitle(catalog.size),
                    trailing = {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("close_catalog_modal_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = stringResource(R.string.cd_close_dialog),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                )

                // Add or Edit form
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (editingOldName != null) "${strings.editingProductPrefix} $editingOldName" else strings.addOrFixProduct,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (editingOldName != null) {
                                TextButton(
                                    onClick = {
                                        editingOldName = null
                                        nameInput = ""
                                        priceInput = ""
                                    }
                                ) {
                                    Text(strings.cancelEdit, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PosTextField(
                                value = nameInput,
                                onValueChange = { nameInput = it },
                                placeholder = strings.productNamePlaceholder,
                                compact = true,
                                modifier = Modifier
                                    .weight(1.4f)
                                    .testTag("catalog_edit_name_input")
                            )
                            PosTextField(
                                value = priceInput,
                                onValueChange = { priceInput = it },
                                placeholder = strings.pricePlaceholder,
                                keyboardType = KeyboardType.Decimal,
                                textAlign = TextAlign.End,
                                textStyle = monoNumericStyle(fontSizeSp = 13),
                                compact = true,
                                modifier = Modifier
                                    .weight(0.9f)
                                    .testTag("catalog_edit_price_input")
                            )
                            PosPrimaryButton(
                                onClick = {
                                    onSaveProduct(editingOldName, nameInput, priceInput)
                                    editingOldName = null
                                    nameInput = ""
                                    priceInput = ""
                                },
                                modifier = Modifier.testTag("catalog_save_product_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                PosTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = strings.catalogSearchPlaceholder,
                    compact = true,
                    modifier = Modifier.testTag("catalog_search_input")
                )

                Text(
                    text = strings.catalogHelpText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (filtered.isEmpty()) {
                    Text(
                        text = if (catalog.isEmpty()) strings.catalogEmpty else strings.catalogNoMatches,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        filtered.forEach { prod ->
                            val slug = prod.name.lowercase()
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onAddToCart(prod) }
                                    .testTag("catalog_item_row_$slug")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = prod.name,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "$${formatMoney(prod.price)}",
                                            style = monoNumericStyle(fontSizeSp = 12, fontWeight = FontWeight.Medium),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        IconButton(
                                            onClick = {
                                                editingOldName = prod.name
                                                nameInput = prod.name
                                                priceInput = formatQtyForDisplay(prod.price)
                                            },
                                            modifier = Modifier
                                                .size(40.dp)
                                                .testTag("catalog_edit_btn_$slug")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Edit,
                                                contentDescription = strings.editingProductPrefix,
                                                tint = colors.cyan,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = { onDeleteProduct(prod.name) },
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .border(1.dp, colors.dangerBorder, RoundedCornerShape(6.dp))
                                                .testTag("catalog_delete_btn_$slug")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.DeleteOutline,
                                                contentDescription = stringResource(R.string.cd_delete_line),
                                                tint = colors.deficit,
                                                modifier = Modifier.size(18.dp)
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
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditDateDialog(
    currentDate: String,
    onDismiss: () -> Unit,
    onSaveDate: (String) -> Unit
) {
    BackHandler(onBack = onDismiss)
    var dateInput by remember(currentDate) { mutableStateOf(currentDate) }
    var showCalendarPicker by remember { mutableStateOf(false) }
    val strings = MaterialTheme.appStrings

    if (showCalendarPicker) {
        val pickerState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showCalendarPicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).apply {
                                timeZone = TimeZone.getTimeZone("UTC")
                            }
                            dateInput = sdf.format(Date(millis))
                        }
                        showCalendarPicker = false
                    }
                ) {
                    Text(strings.selectButton, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCalendarPicker = false }) {
                    Text(strings.cancelButton)
                }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = strings.sessionDateTitle,
                style = MaterialTheme.typography.titleMedium
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = strings.editDatePrompt,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                PosTextField(
                    value = dateInput,
                    onValueChange = { dateInput = it },
                    placeholder = strings.dateInputPlaceholder,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_date_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PosSubtleButton(
                        onClick = {
                            dateInput = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date())
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("use_today_date_button")
                    ) {
                        Text(strings.todayButton, style = MaterialTheme.typography.labelMedium)
                    }
                    PosSubtleButton(
                        onClick = { showCalendarPicker = true },
                        modifier = Modifier
                            .weight(1.3f)
                            .testTag("open_calendar_picker_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CalendarMonth,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(strings.calendarButton, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (dateInput.trim().isNotEmpty()) {
                        onSaveDate(dateInput.trim())
                        onDismiss()
                    }
                },
                modifier = Modifier.testTag("confirm_manual_date_button")
            ) {
                Text(strings.saveButton, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancelButton, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    )
}

@Composable
fun EditWorkerDialog(
    currentWorker: String,
    onDismiss: () -> Unit,
    onSaveWorker: (String) -> Unit
) {
    BackHandler(onBack = onDismiss)
    var workerInput by remember(currentWorker) { mutableStateOf(currentWorker) }
    val strings = MaterialTheme.appStrings

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Person,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = strings.workerModalTitle,
                    style = MaterialTheme.typography.titleMedium
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = strings.editWorkerPrompt,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                PosTextField(
                    value = workerInput,
                    onValueChange = { workerInput = it },
                    placeholder = strings.workerInputPlaceholder,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_worker_input")
                )
                if (workerInput.isNotBlank()) {
                    PosSubtleButton(
                        onClick = { workerInput = "" },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("clear_worker_button")
                    ) {
                        Text(strings.clearButton, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSaveWorker(workerInput)
                    onDismiss()
                },
                modifier = Modifier.testTag("confirm_worker_button")
            ) {
                Text(strings.saveButton, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancelButton, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    )
}

@Composable
fun SessionDetailDialog(
    detail: SessionFullDetail,
    onDismiss: () -> Unit,
    onExportPdf: (SessionFullDetail) -> Unit,
    onExportTxt: (SessionFullDetail) -> Unit,
    onShareWhatsApp: (SessionFullDetail) -> Unit,
    onDeleteSession: (Long) -> Unit
) {
    BackHandler(onBack = onDismiss)
    val colors = MaterialTheme.posColors
    val strings = MaterialTheme.appStrings
    val isEn = strings.languageCode == "en"
    val session = detail.session
    var showConfirmDelete by remember { mutableStateOf(false) }

    if (showConfirmDelete) {
        AlertDialog(
            onDismissRequest = { showConfirmDelete = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(strings.deleteSessionConfirmTitle) },
            text = {
                Text(
                    text = strings.deleteSessionConfirmBody(session.date),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConfirmDelete = false
                        onDeleteSession(session.id)
                    },
                    modifier = Modifier.testTag("confirm_delete_session_detail_button")
                ) {
                    Text(
                        strings.deleteButton,
                        color = colors.deficit,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDelete = false }) {
                    Text(strings.cancelButton, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        )
    }
    val effectiveSales = if (session.manualSales > 0.0) {
        session.manualSales
    } else {
        detail.sales.sumOf { it.sale.total }
    }
    val usdTotal = session.usdAmount * session.usdRate
    val activeTransfers = remember(detail) {
        if (detail.transfers.isNotEmpty()) {
            detail.transfers.filter { it.baseAmount > 0.0 }
        } else if (session.transferBase > 0.0) {
            listOf(
                TransferEntity(
                    sessionId = session.id,
                    baseAmount = session.transferBase,
                    pct = session.transferPct
                )
            )
        } else {
            emptyList()
        }
    }
    val totalTransferBase = activeTransfers.sumOf { it.baseAmount }
    val activeExtras = remember(detail.extraDeductions) {
        detail.extraDeductions.filter { it.amount > 0.0 || it.concept.isNotBlank() }
    }
    val totalExtras = activeExtras.sumOf { it.amount }
    val effectiveSalary = calculateEffectiveSalary(
        manualSales = effectiveSales,
        salaryBase = session.salary,
        salaryPct = session.salaryPct,
        salaryPctMode = session.salaryPctMode
    )
    val totalExpenses = effectiveSalary +
        usdTotal +
        totalTransferBase +
        session.adminAmount +
        session.rebateAmount +
        totalExtras
    val netExpected = effectiveSales - totalExpenses
    val totalCounted = detail.denominations.sumOf { it.value * it.count }
    val diff = totalCounted - netExpected

    val (statusLabel, statusColor) = when {
        abs(diff) < 0.01 -> strings.statusBalanced to colors.success
        diff > 0 -> "${strings.statusSurplusPrefix} +$${formatMoney(diff)}" to colors.surplus
        else -> "${strings.statusDeficitPrefix} -$${formatMoney(abs(diff))}" to colors.deficit
    }

    val countedDenoms = remember(detail.denominations) {
        detail.denominations.filter { it.count > 0 && it.value > 0.0 }
    }

    val aggregatedProducts = remember(detail.sales, detail.productStates, isEn) {
        data class Acc(var qty: Double = 0.0, var price: Double = 0.0)
        val map = mutableMapOf<String, Acc>()
        detail.sales.forEach { saleWithItems ->
            saleWithItems.items.forEach { item ->
                val acc = map.getOrPut(item.name) { Acc() }
                acc.qty += item.qty
                acc.price = item.price
            }
        }
        val stateMap = detail.productStates.associateBy { it.productName }
        stateMap.keys.forEach { name ->
            if (stateMap[name]?.initialQty != null && !map.containsKey(name)) {
                map[name] = Acc()
            }
        }
        map.keys.sorted().map { name ->
            val acc = map.getValue(name)
            val initial = stateMap[name]?.initialQty
            val iniText = initial?.let { formatQtyForDisplay(it) } ?: "--"
            val finText = initial?.let { formatQtyForDisplay(it - acc.qty) } ?: "--"
            val vendText = formatQtyForDisplay(acc.qty)
            val summary = if (isEn) {
                "$name (Start $iniText | End $finText | Sold $vendText)"
            } else {
                "$name (Ini $iniText | Fin $finText | Vend $vendText)"
            }
            Triple(summary, acc.qty, acc.qty * acc.price)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "${strings.sessionPrefix} ${session.date}",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            ShiftBadge(shift = session.shift)
                        }
                        if (session.workerName.isNotBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "${strings.workerLabel}: ${session.workerName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.cyan
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("close_session_detail_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.cd_close_dialog),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                PosCard(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    PosSectionTitle(title = strings.cashSummaryTitle)
                    DetailRow(strings.totalSalesRow, "$${formatMoney(effectiveSales)}")
                    val salaryLabel = if (session.salaryPct > 0.0) {
                        val pctStr = formatQtyForDisplay(session.salaryPct)
                        val baseWord = if (isEn) "Base" else "Fijo"
                        val salesWord = if (isEn) "% sales" else "% venta"
                        val sep = if (session.salaryPctMode == "BASE") {
                            if (isEn) " or " else " o "
                        } else {
                            " + "
                        }
                        "${strings.salaryTitle} ($baseWord $${formatMoney(session.salary)}$sep$pctStr$salesWord)"
                    } else {
                        strings.salaryTitle
                    }
                    DetailRow(salaryLabel, "-$${formatMoney(effectiveSalary)}")
                    DetailRow(
                        "${if (isEn) "USD" else "Dólares"} (${formatQtyForDisplay(session.usdAmount)} × ${formatQtyForDisplay(session.usdRate)})",
                        "-$${formatMoney(usdTotal)}"
                    )
                    if (activeTransfers.isEmpty()) {
                        DetailRow(if (isEn) "Transfers" else "Transferencias", "-$0.00")
                    } else {
                        activeTransfers.forEachIndexed { idx, t ->
                            val defaultName = if (isEn) "Transfer #${idx + 1}" else "Transferencia #${idx + 1}"
                            val label = t.label.trim().ifEmpty { defaultName }
                            DetailRow(label, "-$${formatMoney(t.baseAmount)}")
                        }
                    }
                    if (session.adminAmount > 0.0 || session.adminNote.isNotBlank()) {
                        val note = session.adminNote.trim().let { if (it.isNotEmpty()) " ($it)" else "" }
                        DetailRow("${strings.adminTitle}$note", "-$${formatMoney(session.adminAmount)}")
                    }
                    if (session.rebateAmount > 0.0 || session.rebateNote.isNotBlank()) {
                        val note = session.rebateNote.trim().let { if (it.isNotEmpty()) " ($it)" else "" }
                        DetailRow("${strings.rebateTitle}$note", "-$${formatMoney(session.rebateAmount)}")
                    }
                    activeExtras.forEachIndexed { idx, extra ->
                        val fallback = if (isEn) "Other #${idx + 1}" else "Otro gasto #${idx + 1}"
                        val concept = extra.concept.trim().ifEmpty { fallback }
                        DetailRow(concept, "-$${formatMoney(extra.amount)}")
                    }
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.padding(vertical = 6.dp)
                    )
                    DetailRow(strings.expectedLabel.removeSuffix(":"), "$${formatMoney(netExpected)}", bold = true)
                    DetailRow(strings.countedLabel.removeSuffix(":"), "$${formatMoney(totalCounted)}", bold = true)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = statusLabel,
                        style = monoNumericStyle(fontSizeSp = 13, fontWeight = FontWeight.Bold),
                        color = statusColor
                    )
                }

                PosCard(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    PosSectionTitle(title = strings.sectionBillCount.removePrefix("3. "))
                    if (countedDenoms.isEmpty()) {
                        Text(
                            text = strings.noBillsRegistered,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        countedDenoms.forEach { d ->
                            DetailRow(
                                label = "$${formatQtyForDisplay(d.value)} × ${d.count}",
                                value = "$${formatMoney(d.value * d.count)}"
                            )
                        }
                    }
                }

                PosCard(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    PosSectionTitle(title = strings.productsRowTitle(aggregatedProducts.size))
                    if (aggregatedProducts.isEmpty()) {
                        Text(
                            text = strings.noSoldProductsRecorded,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        aggregatedProducts.forEach { (label, _, total) ->
                            DetailRow(
                                label = label,
                                value = "$${formatMoney(total)}"
                            )
                        }
                    }
                }

                PosCard(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    PosSectionTitle(title = strings.salesDoneTitle(detail.sales.size))
                    if (detail.sales.isEmpty()) {
                        Text(
                            text = strings.noSalesRecorded,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            detail.sales.forEachIndexed { idx, saleWithItems ->
                                Column {
                                    DetailRow(
                                        label = "#${idx + 1} [${saleWithItems.sale.timestamp}]",
                                        value = "$${formatMoney(saleWithItems.sale.total)}",
                                        bold = true
                                    )
                                    saleWithItems.items.forEach { item ->
                                        Text(
                                            text = "  • ${item.name} (${formatQtyForDisplay(item.qty)} × $${formatMoney(item.price)}) = $${formatMoney(item.total)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PosSubtleButton(
                        onClick = { onExportPdf(detail) },
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        borderColor = colors.deficit.copy(alpha = 0.6f),
                        contentColor = colors.deficit,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_single_session_pdf_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PictureAsPdf,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("PDF", style = MaterialTheme.typography.labelMedium)
                    }

                    PosSubtleButton(
                        onClick = { onExportTxt(detail) },
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        borderColor = colors.cyan.copy(alpha = 0.6f),
                        contentColor = colors.cyan,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_single_session_txt_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Description,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("TXT", style = MaterialTheme.typography.labelMedium)
                    }
                }

                PosWhatsAppButton(
                    onClick = { onShareWhatsApp(detail) },
                    modifier = Modifier.testTag("share_history_whatsapp_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.shareWhatsApp, style = MaterialTheme.typography.labelLarge)
                }

                PosSubtleButton(
                    onClick = { showConfirmDelete = true },
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    borderColor = colors.dangerBorder,
                    contentColor = colors.deficit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("delete_session_detail_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.deleteSessionButton, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun DetailRow(
    label: String,
    value: String,
    bold: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = if (bold) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            color = if (bold) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            style = monoNumericStyle(
                fontSizeSp = if (bold) 13 else 12,
                fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium
            ),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
fun ShiftBadge(
    shift: String,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.posColors
    val strings = MaterialTheme.appStrings
    val isNight = shift == "NOCHE"
    val bgColor = if (isNight) colors.nightChipBg else colors.dayChipBg
    val textColor = if (isNight) colors.nightAccent else colors.dayAccent
    val icon = if (isNight) Icons.Outlined.NightsStay else Icons.Outlined.WbSunny

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bgColor)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = textColor,
            modifier = Modifier.size(12.dp)
        )
        Text(
            text = if (isNight) strings.shiftNight else strings.shiftDay,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = textColor
        )
    }
}
