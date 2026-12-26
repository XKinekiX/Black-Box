package com.example.ui.screens

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PointOfSale
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.R
import com.example.data.license.ActivationResult
import com.example.data.license.LicenseType
import com.example.data.local.SessionFullDetail
import com.example.ui.theme.appStrings
import com.example.ui.theme.posColors
import com.example.ui.viewmodel.CloudLicenseViewModel
import com.example.ui.viewmodel.CloudStreamState
import com.example.ui.viewmodel.SalesTab
import com.example.ui.viewmodel.SalesUiState
import com.example.ui.viewmodel.SalesViewModel
import com.example.ui.viewmodel.UiEvent
import com.example.util.PdfReportGenerator
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun MainScreen(
    viewModel: SalesViewModel,
    cloudLicenseViewModel: CloudLicenseViewModel,
    onSignOut: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val ownRequestState by cloudLicenseViewModel.ownRequestState.collectAsStateWithLifecycle()
    val allRequestsState by cloudLicenseViewModel.allRequestsState.collectAsStateWithLifecycle()
    val isCloudSyncing by cloudLicenseViewModel.isSyncing.collectAsStateWithLifecycle()
    val cloudActionError by cloudLicenseViewModel.cloudActionError.collectAsStateWithLifecycle()
    val isActivating by cloudLicenseViewModel.isActivating.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val strings = MaterialTheme.appStrings
    val isEn = uiState.language == "en"

    val ownCloudRequest = (ownRequestState as? CloudStreamState.Success)?.data
    val ownCloudError = (ownRequestState as? CloudStreamState.Error)?.message ?: cloudActionError
    val effectiveLicenseStatus = remember(ownCloudRequest, uiState.licenseStatus) {
        cloudLicenseViewModel.computeEffectiveLicenseStatus(
            cloudRequest = ownCloudRequest,
            localStatus = uiState.licenseStatus
        )
    }

    val activateKeyWithFeedback: (String, (ActivationResult) -> Unit) -> Unit = { rawKey, onDone ->
        cloudLicenseViewModel.activateKeyForAccount(
            rawKey = rawKey,
            cloudRequest = ownCloudRequest
        ) { result ->
            if (result is ActivationResult.Success) {
                viewModel.refreshLicenseStatus()
                val msg = when (result.type) {
                    LicenseType.LIFETIME -> if (isEn) "Lifetime license activated!" else "¡Licencia de por vida activada!"
                    LicenseType.ONE_MONTH -> if (isEn) "1-month license activated!" else "¡Licencia de 1 mes activada!"
                    LicenseType.ONE_YEAR -> if (isEn) "1-year license activated!" else "¡Licencia de 1 año activada!"
                    else -> if (isEn) "3-month license activated!" else "¡Licencia de 3 meses activada!"
                }
                viewModel.notifyMessage(msg)
            }
            onDone(result)
        }
    }
    var pendingDetailForTxtExport by remember { mutableStateOf<SessionFullDetail?>(null) }
    var pendingDetailForPdfExport by remember { mutableStateOf<SessionFullDetail?>(null) }
    var showEditDateDialog by remember { mutableStateOf(false) }
    var showEditWorkerDialog by remember { mutableStateOf(false) }
    var showOwnerGeneratorDialog by remember { mutableStateOf(false) }
    var shareApkWarningMessage by remember { mutableStateOf<String?>(null) }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val json = viewModel.buildBackupJson()
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(json.toByteArray(Charsets.UTF_8))
                        } ?: error(if (isEn) "Could not open destination file." else "No se pudo abrir el archivo de destino.")
                    }
                }.onSuccess {
                    viewModel.notifyMessage(if (isEn) "Backup saved." else "Copia de seguridad guardada.")
                }.onFailure { err ->
                    viewModel.notifyMessage(err.message ?: if (isEn) "Error saving backup." else "Error al guardar la copia.")
                }
            }
        }
    }

    val exportAllPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val details = viewModel.getAllSessionsDetailsForPdf()
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            PdfReportGenerator.writeSessionsPdf(details, out, uiState.language)
                        } ?: error(if (isEn) "Could not create PDF." else "No se pudo crear el PDF.")
                    }
                }.onSuccess {
                    viewModel.notifyMessage(if (isEn) "PDF report saved successfully." else "Reporte PDF guardado correctamente.")
                }.onFailure { err ->
                    viewModel.notifyMessage(err.message ?: if (isEn) "Error generating PDF." else "Error al generar el PDF.")
                }
            }
        }
    }

    val exportSinglePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val detail = pendingDetailForPdfExport
        pendingDetailForPdfExport = null
        if (uri != null && detail != null) {
            scope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            PdfReportGenerator.writeSessionsPdf(listOf(detail), out, uiState.language)
                        } ?: error(if (isEn) "Could not create PDF." else "No se pudo crear el PDF.")
                    }
                }.onSuccess {
                    viewModel.notifyMessage(if (isEn) "Shift saved as PDF." else "Jornada guardada en PDF.")
                }.onFailure { err ->
                    viewModel.notifyMessage(err.message ?: if (isEn) "Error generating PDF." else "Error al generar el PDF.")
                }
            }
        }
    }

    val exportAllTxtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val report = viewModel.buildAllSessionsTextReport()
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(report.toByteArray(Charsets.UTF_8))
                        } ?: error(if (isEn) "Could not open destination file." else "No se pudo abrir el archivo de destino.")
                    }
                }.onSuccess {
                    viewModel.notifyMessage(if (isEn) "Shift report exported." else "Reporte de jornadas exportado.")
                }.onFailure { err ->
                    viewModel.notifyMessage(err.message ?: if (isEn) "Error exporting shifts." else "Error al exportar las jornadas.")
                }
            }
        }
    }

    val exportSingleTxtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        val detail = pendingDetailForTxtExport
        pendingDetailForTxtExport = null
        if (uri != null && detail != null) {
            scope.launch {
                runCatching {
                    val report = viewModel.buildSingleSessionTextReport(detail)
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(report.toByteArray(Charsets.UTF_8))
                        } ?: error(if (isEn) "Could not open destination file." else "No se pudo abrir el archivo de destino.")
                    }
                }.onSuccess {
                    viewModel.notifyMessage(if (isEn) "Shift exported successfully." else "Jornada exportada correctamente.")
                }.onFailure { err ->
                    viewModel.notifyMessage(err.message ?: if (isEn) "Error exporting shift." else "Error al exportar la jornada.")
                }
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)
                            ?.use { it.readText() }
                            ?: error(if (isEn) "Could not read file." else "No se pudo leer el archivo.")
                    }
                }.onSuccess { json ->
                    viewModel.restoreBackupJson(json)
                }.onFailure { err ->
                    viewModel.notifyMessage(err.message ?: if (isEn) "Error reading JSON file." else "Error al leer el archivo JSON.")
                }
            }
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is UiEvent.ShowMessage -> {
                    snackbarHostState.showSnackbar(event.message)
                }
                is UiEvent.CopyToClipboard -> {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText(context.getString(R.string.app_name), event.text))
                    if (event.confirmationMessage.isNotBlank()) {
                        snackbarHostState.showSnackbar(event.confirmationMessage)
                    }
                }
                is UiEvent.ShareText -> {
                    shareTextIntent(context, event.text, event.preferWhatsApp, isEn)
                }
            }
        }
    }

    if (uiState.selectedTab != SalesTab.SELL &&
        !uiState.showAdminModal &&
        !uiState.showCatalogModal &&
        uiState.selectedHistoryDetail == null &&
        !showEditDateDialog &&
        !showEditWorkerDialog &&
        !showOwnerGeneratorDialog
    ) {
        BackHandler {
            viewModel.selectTab(SalesTab.SELL)
        }
    }

    if (showEditDateDialog) {
        EditDateDialog(
            currentDate = uiState.activeDate,
            onDismiss = { showEditDateDialog = false },
            onSaveDate = viewModel::setCurrentSessionDate
        )
    }

    if (showEditWorkerDialog) {
        EditWorkerDialog(
            currentWorker = uiState.activeWorkerName,
            onDismiss = { showEditWorkerDialog = false },
            onSaveWorker = viewModel::setCurrentSessionWorker
        )
    }

    if (uiState.showCatalogModal) {
        CatalogManagerDialog(
            catalog = uiState.catalog,
            onDismiss = viewModel::closeCatalogModal,
            onSaveProduct = viewModel::saveCatalogProduct,
            onDeleteProduct = viewModel::deleteCatalogProduct,
            onAddToCart = viewModel::addCatalogProductToCart
        )
    }

    if (uiState.showAdminModal) {
        AdminModalDialog(
            archivedSessions = uiState.archivedSessions,
            isDarkTheme = uiState.isDarkTheme,
            language = uiState.language,
            uiScale = uiState.uiScale,
            licenseStatus = effectiveLicenseStatus,
            catalogCount = uiState.catalog.size,
            onToggleTheme = viewModel::toggleTheme,
            onSelectLanguage = viewModel::setLanguage,
            onSelectUiScale = viewModel::setUiScale,
            onOpenCatalogManager = viewModel::openCatalogModal,
            onShareApk = {
                shareAppApk(
                    context = context,
                    scope = scope,
                    viewModel = viewModel,
                    isEn = isEn,
                    onBlocked = { reason -> shareApkWarningMessage = reason }
                )
            },
            onDismiss = viewModel::closeAdminModal,
            onStartNewSession = viewModel::startNewSession,
            onExportAllPdfReport = {
                val datePart = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                exportAllPdfLauncher.launch("Reporte_BlackBox_$datePart.pdf")
            },
            onExportAllTxtReport = {
                val datePart = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                exportAllTxtLauncher.launch("Reporte_Jornadas_$datePart.txt")
            },
            onExportBackup = {
                val datePart = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                exportBackupLauncher.launch("Ventas_$datePart.json")
            },
            onImportBackup = {
                importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
            },
            onOpenHistoryDetail = viewModel::openHistorySessionDetail,
            onDeleteHistorySession = viewModel::deleteArchivedSession,
            onOpenOwnerGenerator = { showOwnerGeneratorDialog = true },
            userEmail = cloudLicenseViewModel.userEmail,
            onSignOut = onSignOut
        )
    }

    if (showOwnerGeneratorDialog) {
        OwnerKeyGeneratorDialog(
            licenseStatus = effectiveLicenseStatus,
            initialLockSeconds = cloudLicenseViewModel.getOwnerPinLockRemainingSeconds(),
            isOwnerAccount = cloudLicenseViewModel.isOwnerAccount,
            requestsState = allRequestsState,
            onVerifyPin = cloudLicenseViewModel::verifyOwnerPin,
            onGenerateManualKey = cloudLicenseViewModel::generateManualKey,
            onIssueCodeForRequest = cloudLicenseViewModel::issueCodeForCloudRequest,
            onLoadIssuedCode = cloudLicenseViewModel::loadIssuedCodeForRequest,
            onResetRequestToPending = cloudLicenseViewModel::resetRequestToPending,
            onDeleteRequest = cloudLicenseViewModel::deleteRequest,
            onCopyKey = { key -> viewModel.copyText(key, "") },
            onShareKey = { text -> viewModel.shareText(text, preferWhatsApp = true) },
            onActivateKey = activateKeyWithFeedback,
            onDismiss = { showOwnerGeneratorDialog = false }
        )
    }

    shareApkWarningMessage?.let { warning ->
        val playUrl = "https://play.google.com/store/apps/details?id=${BuildConfig.APPLICATION_ID}"
        AlertDialog(
            onDismissRequest = { shareApkWarningMessage = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    text = if (isEn) "Cannot share APK from here" else "No se puede compartir el APK desde aquí"
                )
            },
            text = {
                Text(
                    text = warning,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        shareApkWarningMessage = null
                        val body = if (isEn) {
                            "Download Black Box from Google Play:\n$playUrl"
                        } else {
                            "Descarga Black Box desde Google Play:\n$playUrl"
                        }
                        shareTextIntent(context, body, preferWhatsApp = true, isEn = isEn)
                    }
                ) {
                    Text(if (isEn) "Share Play link" else "Enviar enlace de Play")
                }
            },
            dismissButton = {
                TextButton(onClick = { shareApkWarningMessage = null }) {
                    Text(if (isEn) "Close" else "Cerrar")
                }
            }
        )
    }

    val historyDetail = uiState.selectedHistoryDetail
    if (historyDetail != null) {
        SessionDetailDialog(
            detail = historyDetail,
            onDismiss = viewModel::closeHistorySessionDetail,
            onExportPdf = { detail ->
                pendingDetailForPdfExport = detail
                val safeDate = detail.session.date.replace('/', '-')
                val shiftSlug = if (detail.session.shift == "NOCHE") "Noche" else "Dia"
                exportSinglePdfLauncher.launch("Jornada_${safeDate}_$shiftSlug.pdf")
            },
            onExportTxt = { detail ->
                pendingDetailForTxtExport = detail
                val safeDate = detail.session.date.replace('/', '-')
                val shiftSlug = if (detail.session.shift == "NOCHE") "Noche" else "Dia"
                exportSingleTxtLauncher.launch("Jornada_${safeDate}_$shiftSlug.txt")
            },
            onShareWhatsApp = viewModel::shareHistoryDetailWhatsApp,
            onDeleteSession = viewModel::deleteArchivedSession
        )
    }

    val currentShift = uiState.activeShift
    val currentDate = uiState.activeDate.ifBlank { "--/--/----" }
    val currentWorker = uiState.activeWorkerName

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .navigationBarsPadding()
                    .imePadding()
            )
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            val isExpandedScreen = maxWidth >= 840.dp

            if (uiState.isLoading) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            } else if (!effectiveLicenseStatus.isActivated) {
                ActivationScreen(
                    licenseStatus = effectiveLicenseStatus,
                    userEmail = cloudLicenseViewModel.userEmail,
                    deviceModel = cloudLicenseViewModel.deviceModel,
                    cloudRequest = ownCloudRequest,
                    isCloudSyncing = isCloudSyncing || ownRequestState is CloudStreamState.Loading,
                    cloudError = ownCloudError,
                    isActivating = isActivating,
                    isDarkTheme = uiState.isDarkTheme,
                    language = uiState.language,
                    onToggleTheme = viewModel::toggleTheme,
                    onSelectLanguage = viewModel::setLanguage,
                    onActivateKey = activateKeyWithFeedback,
                    onRetryCloudSync = cloudLicenseViewModel::syncOnStart,
                    onRequestRenewal = {
                        cloudLicenseViewModel.requestRenewal { res ->
                            res.onSuccess {
                                viewModel.notifyMessage(strings.activationRenewalSentMessage)
                            }.onFailure { err ->
                                viewModel.notifyMessage(err.message ?: if (isEn) "Could not send request." else "No se pudo enviar la solicitud.")
                            }
                        }
                    },
                    onSignOut = onSignOut,
                    onCopyDeviceCode = { code ->
                        viewModel.copyText(code, strings.activationDeviceCodeCopied)
                    },
                    onShareDeviceCode = { text ->
                        viewModel.shareText(text, preferWhatsApp = true)
                    },
                    onOpenOwnerGenerator = { showOwnerGeneratorDialog = true },
                    modifier = Modifier.fillMaxSize()
                )
            } else if (isExpandedScreen) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .imePadding()
                ) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.background,
                        contentColor = MaterialTheme.colorScheme.onBackground,
                        header = {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.header_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                EditableWorkerChip(
                                    workerName = currentWorker,
                                    onClick = { showEditWorkerDialog = true },
                                    fillWidth = false
                                )
                                EditableDateChip(
                                    dateText = currentDate,
                                    onClick = { showEditDateDialog = true }
                                )
                                ShiftTogglePill(
                                    shift = currentShift,
                                    onShiftChange = viewModel::setCurrentSessionShift
                                )
                                HeaderMoneyBadge(dayTotalSales = uiState.dayTotalSales)
                            }
                        }
                    ) {
                        SalesTab.entries.forEach { tab ->
                            val icon = when (tab) {
                                SalesTab.SELL -> Icons.Outlined.PointOfSale
                                SalesTab.SOLD -> Icons.Outlined.Inventory2
                                SalesTab.BREAKDOWN -> Icons.Outlined.Calculate
                            }
                            val tabLabel = strings.tabTitle(tab)
                            NavigationRailItem(
                                selected = uiState.selectedTab == tab,
                                onClick = { viewModel.selectTab(tab) },
                                icon = { Icon(imageVector = icon, contentDescription = tabLabel) },
                                label = { Text(tabLabel) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primary,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        NavigationRailItem(
                            selected = false,
                            onClick = viewModel::toggleTheme,
                            icon = {
                                Icon(
                                    imageVector = if (uiState.isDarkTheme) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                                    contentDescription = stringResource(R.string.cd_toggle_theme)
                                )
                            },
                            label = {
                                Text(if (uiState.isDarkTheme) strings.themeLightShort else strings.themeDarkShort)
                            },
                            modifier = Modifier.testTag("rail_theme_toggle_button")
                        )
                        NavigationRailItem(
                            selected = false,
                            onClick = viewModel::openAdminModal,
                            icon = {
                                Icon(
                                    imageVector = Icons.Outlined.Settings,
                                    contentDescription = stringResource(R.string.cd_options)
                                )
                            },
                            label = { Text(strings.optionsButton) },
                            modifier = Modifier.testTag("options_button")
                        )
                    }

                    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        TabWorkspaceContent(
                            uiState = uiState,
                            isExpandedWidth = true,
                            viewModel = viewModel,
                            modifier = Modifier.widthIn(max = 1040.dp)
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .imePadding()
                ) {
                    PosHeaderBar(
                        sessionDate = currentDate,
                        currentShift = currentShift,
                        workerName = currentWorker,
                        dayTotalSales = uiState.dayTotalSales,
                        onEditWorker = { showEditWorkerDialog = true },
                        onEditDate = { showEditDateDialog = true },
                        onShiftChange = viewModel::setCurrentSessionShift,
                        onOpenOptions = viewModel::openAdminModal
                    )

                    PosTabStrip(
                        selectedTab = uiState.selectedTab,
                        onSelectTab = viewModel::selectTab
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        TabWorkspaceContent(
                            uiState = uiState,
                            isExpandedWidth = false,
                            viewModel = viewModel,
                            modifier = Modifier.widthIn(max = 620.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PosHeaderBar(
    sessionDate: String,
    currentShift: String,
    workerName: String,
    dayTotalSales: Double,
    onEditWorker: () -> Unit,
    onEditDate: () -> Unit,
    onShiftChange: (String) -> Unit,
    onOpenOptions: () -> Unit
) {
    val strings = MaterialTheme.appStrings

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val isNarrowPhone = maxWidth < 360.dp

        Column(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                // Row 1: Black Box | Worker Chip | Options
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.header_title),
                        style = if (isNarrowPhone) {
                            MaterialTheme.typography.titleSmall
                        } else {
                            MaterialTheme.typography.titleMedium
                        },
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onBackground,
                        letterSpacing = 0.3.sp,
                        maxLines = 1
                    )

                    EditableWorkerChip(
                        workerName = workerName,
                        onClick = onEditWorker,
                        fillWidth = false,
                        modifier = Modifier.weight(1f)
                    )

                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 34.dp)
                            .clip(MaterialTheme.shapes.small)
                            .clickable(onClick = onOpenOptions)
                            .testTag("options_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Settings,
                                contentDescription = stringResource(R.string.cd_options),
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = strings.optionsButton,
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                        }
                    }
                }

                // Row 2: Date | Single Day/Night Toggle | Money Total
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    EditableDateChip(
                        dateText = sessionDate,
                        onClick = onEditDate
                    )

                    ShiftTogglePill(
                        shift = currentShift,
                        onShiftChange = onShiftChange
                    )

                    HeaderMoneyBadge(
                        dayTotalSales = dayTotalSales,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

@Composable
private fun HeaderMoneyBadge(
    dayTotalSales: Double,
    modifier: Modifier = Modifier
) {
    val strings = MaterialTheme.appStrings
    val colors = MaterialTheme.posColors
    val formattedAmount = if (dayTotalSales % 1.0 == 0.0) {
        dayTotalSales.toLong().toString()
    } else {
        com.example.ui.viewmodel.formatMoney(dayTotalSales)
    }

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "${strings.headerMoneyLabel} $$formattedAmount",
            style = com.example.ui.components.monoNumericStyle(
                fontSizeSp = 13,
                fontWeight = FontWeight.ExtraBold
            ),
            color = if (dayTotalSales > 0.0) colors.success else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("header_money_total")
        )
    }
}

@Composable
private fun EditableWorkerChip(
    workerName: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    fillWidth: Boolean = true
) {
    val strings = MaterialTheme.appStrings
    val colors = MaterialTheme.posColors
    val editDesc = stringResource(R.string.cd_edit_worker)
    val hasWorker = workerName.isNotBlank()

    Box(
        modifier = modifier,
        contentAlignment = if (fillWidth) Alignment.CenterStart else Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(
                width = 1.dp,
                color = if (hasWorker) colors.cyan.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outline
            ),
            modifier = Modifier
                .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
                .minimumInteractiveComponentSize()
                .heightIn(min = 34.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onClick)
                .semantics { contentDescription = editDesc }
                .testTag("session_worker_button")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Person,
                    contentDescription = null,
                    tint = if (hasWorker) colors.cyan else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = if (hasWorker) workerName else strings.workerEmptyChip,
                    style = MaterialTheme.typography.labelLarge,
                    fontSize = 13.sp,
                    fontWeight = if (hasWorker) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (hasWorker) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("session_worker_text")
                )
            }
        }
    }
}

@Composable
private fun EditableDateChip(
    dateText: String,
    onClick: () -> Unit
) {
    val editDesc = stringResource(R.string.cd_edit_date)
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 32.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .semantics { contentDescription = editDesc }
            .testTag("session_date_button")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = dateText,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                modifier = Modifier.testTag("session_date_text")
            )
            Icon(
                imageVector = Icons.Outlined.Edit,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(11.dp)
            )
        }
    }
}

@Composable
private fun ShiftTogglePill(
    shift: String,
    onShiftChange: (String) -> Unit
) {
    val toggleDesc = stringResource(R.string.cd_toggle_shift)
    val strings = MaterialTheme.appStrings
    val colors = MaterialTheme.posColors
    val isNight = shift == "NOCHE"
    val nextShift = if (isNight) "DÍA" else "NOCHE"
    val bgColor = if (isNight) colors.nightChipBg else colors.dayChipBg
    val contentColor = if (isNight) colors.nightAccent else colors.dayAccent
    val label = if (isNight) strings.shiftNight else strings.shiftDay

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = bgColor,
        border = BorderStroke(1.dp, contentColor.copy(alpha = 0.45f)),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 32.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable { onShiftChange(nextShift) }
            .semantics { contentDescription = toggleDesc }
            .testTag(if (isNight) "shift_toggle_noche" else "shift_toggle_dia")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = if (isNight) Icons.Outlined.NightsStay else Icons.Outlined.WbSunny,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = contentColor,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun PosTabStrip(
    selectedTab: SalesTab,
    onSelectTab: (SalesTab) -> Unit
) {
    val strings = MaterialTheme.appStrings

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            SalesTab.entries.forEach { tab ->
                val isSelected = tab == selectedTab
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clickable { onSelectTab(tab) }
                        .testTag("nav_tab_${tab.name.lowercase()}"),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = strings.tabTitle(tab).uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.onBackground
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .background(
                                if (isSelected) MaterialTheme.colorScheme.onBackground
                                else Color.Transparent
                            )
                    )
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun TabWorkspaceContent(
    uiState: SalesUiState,
    isExpandedWidth: Boolean,
    viewModel: SalesViewModel,
    modifier: Modifier = Modifier
) {
    when (uiState.selectedTab) {
        SalesTab.SELL -> SellTabScreen(
            uiState = uiState,
            isExpandedWidth = isExpandedWidth,
            onCashGivenChange = viewModel::updateCashGiven,
            onAddCartLine = viewModel::addCartLine,
            onRemoveCartLine = viewModel::removeCartLine,
            onStepCartQty = viewModel::stepCartQty,
            onCartNameChange = viewModel::updateCartName,
            onApplyCatalogProductToLine = viewModel::applyCatalogProductToLine,
            onOpenCatalogManager = viewModel::openCatalogModal,
            onCartQtyChange = viewModel::updateCartQty,
            onCartPriceChange = viewModel::updateCartPrice,
            onCommitSale = viewModel::commitSale,
            onToggleSaleExpanded = viewModel::toggleSaleExpanded,
            onCancelSale = viewModel::cancelSale,
            onCancelSaleItem = viewModel::cancelSaleItem,
            modifier = modifier
        )

        SalesTab.SOLD -> SoldTabScreen(
            uiState = uiState,
            onSearchQueryChange = viewModel::updateInventorySearch,
            onToggleChecked = viewModel::toggleProductChecked,
            onInitialQtyChange = viewModel::updateProductInitialQty,
            modifier = modifier
        )

        SalesTab.BREAKDOWN -> BreakdownTabScreen(
            uiState = uiState,
            getDenominationValueInput = viewModel::getDenominationValueInput,
            getDenominationCountInput = viewModel::getDenominationCountInput,
            getTransferLabelInput = viewModel::getTransferLabelInput,
            getTransferBaseInput = viewModel::getTransferBaseInput,
            getTransferPctInput = viewModel::getTransferPctInput,
            getExtraDeductionConceptInput = viewModel::getExtraDeductionConceptInput,
            getExtraDeductionAmountInput = viewModel::getExtraDeductionAmountInput,
            onCopySalesFromTab1 = viewModel::copySalesFromTab1,
            onManualSalesChange = viewModel::updateManualSales,
            onSalaryChange = viewModel::updateSalary,
            onSalaryPctChange = viewModel::updateSalaryPct,
            onSalaryPctModeChange = viewModel::updateSalaryPctMode,
            onUsdAmountChange = viewModel::updateUsdAmount,
            onUsdRateChange = viewModel::updateUsdRate,
            onAddTransfer = viewModel::addTransfer,
            onTransferLabelChange = viewModel::updateTransferLabel,
            onTransferBaseChange = viewModel::updateTransferBase,
            onTransferPctChange = viewModel::updateTransferPct,
            onRemoveTransfer = viewModel::removeTransfer,
            onAdminAmountChange = viewModel::updateAdminAmount,
            onAdminNoteChange = viewModel::updateAdminNote,
            onRebateAmountChange = viewModel::updateRebateAmount,
            onRebateNoteChange = viewModel::updateRebateNote,
            onAddExtraDeduction = viewModel::addExtraDeduction,
            onExtraDeductionConceptChange = viewModel::updateExtraDeductionConcept,
            onExtraDeductionAmountChange = viewModel::updateExtraDeductionAmount,
            onRemoveExtraDeduction = viewModel::removeExtraDeduction,
            onAddDenominationAtStart = viewModel::addDenominationAtStart,
            onDenominationValueChange = viewModel::updateDenominationValue,
            onDenominationCountChange = viewModel::updateDenominationCount,
            onRemoveDenomination = viewModel::removeDenomination,
            onShareWhatsApp = viewModel::shareBreakdownWhatsApp,
            modifier = modifier
        )
    }
}

private fun shareTextIntent(
    context: Context,
    text: String,
    preferWhatsApp: Boolean,
    isEn: Boolean
) {
    val baseIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    if (preferWhatsApp) {
        val whatsappIntent = Intent(baseIntent).apply {
            setPackage("com.whatsapp")
        }
        try {
            context.startActivity(whatsappIntent)
            return
        } catch (_: ActivityNotFoundException) {
            // Fall back to standard chooser if WhatsApp is not installed
        }
    }
    runCatching {
        context.startActivity(
            Intent.createChooser(baseIntent, if (isEn) "Share with" else "Compartir con")
        )
    }
}

private sealed interface ApkShareCheck {
    data class Ready(val uri: android.net.Uri) : ApkShareCheck
    data class Blocked(val reason: String) : ApkShareCheck
}

private fun shareAppApk(
    context: Context,
    scope: CoroutineScope,
    viewModel: SalesViewModel,
    isEn: Boolean,
    onBlocked: (String) -> Unit
) {
    scope.launch {
        runCatching {
            withContext(Dispatchers.IO) {
                val appInfo = context.applicationInfo
                val hasSplits = !appInfo.splitPublicSourceDirs.isNullOrEmpty()
                val installerPackage = runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        context.packageManager.getInstallSourceInfo(context.packageName).installingPackageName
                    } else {
                        @Suppress("DEPRECATION")
                        context.packageManager.getInstallerPackageName(context.packageName)
                    }
                }.getOrNull()
                val installedFromPlay = installerPackage == "com.android.vending"

                val sourcePath = appInfo.publicSourceDir
                    ?: appInfo.sourceDir
                    ?: error(if (isEn) "Could not locate app APK." else "No se encontró el archivo APK.")
                val sourceFile = File(sourcePath)
                val abisInApk = runCatching {
                    ZipFile(sourceFile).use { zip ->
                        zip.entries().asSequence()
                            .map { it.name }
                            .filter { it.startsWith("lib/") }
                            .mapNotNull { it.split('/').getOrNull(1) }
                            .toSet()
                    }
                }.getOrDefault(emptySet())
                val hasBothPhoneAbis = abisInApk.isEmpty() ||
                    ("armeabi-v7a" in abisInApk && "arm64-v8a" in abisInApk)

                if (hasSplits || !hasBothPhoneAbis || installedFromPlay) {
                    val reason = if (isEn) {
                        "This phone is running a Google Play or split installation. Sending this file alone causes other phones to show \"not compatible\".\n\nShare the Google Play link below, or install the universal APK exported directly from AI Studio to share the standalone .apk file."
                    } else {
                        "Este teléfono tiene la app instalada desde Google Play o como paquete dividido. Si envías este archivo solo, otros teléfonos dirán \"no compatible\".\n\nComparte el enlace de Google Play abajo, o instala primero el APK universal exportado directamente desde AI Studio para poder compartir el archivo .apk completo."
                    }
                    return@withContext ApkShareCheck.Blocked(reason)
                }

                val shareDir = File(context.cacheDir, "share").apply { mkdirs() }
                val outFile = File(shareDir, "BlackBox_v${BuildConfig.VERSION_NAME}_universal.apk")
                sourceFile.inputStream().use { input ->
                    outFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
                val fileUri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    outFile
                )
                ApkShareCheck.Ready(fileUri)
            }
        }.onSuccess { result ->
            when (result) {
                is ApkShareCheck.Blocked -> onBlocked(result.reason)
                is ApkShareCheck.Ready -> {
                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "application/vnd.android.package-archive"
                        putExtra(Intent.EXTRA_STREAM, result.uri)
                        putExtra(Intent.EXTRA_SUBJECT, "Black Box v${BuildConfig.VERSION_NAME} APK")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(
                        Intent.createChooser(
                            sendIntent,
                            if (isEn) "Send Black Box APK" else "Enviar APK de Black Box"
                        )
                    )
                }
            }
        }.onFailure { err ->
            viewModel.notifyMessage(
                err.message ?: if (isEn) "Could not share APK." else "No se pudo compartir el APK."
            )
        }
    }
}
