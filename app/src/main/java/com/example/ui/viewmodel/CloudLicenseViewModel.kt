package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.license.ActivationResult
import com.example.data.license.GenerateKeyResult
import com.example.data.license.GeneratedLicense
import com.example.data.license.LicenseManager
import com.example.data.license.LicenseStatus
import com.example.data.license.LicenseType
import com.example.data.license.PinVerifyResult
import com.example.data.remote.CloudLicenseRepository
import com.example.data.remote.IssuedCodeRecord
import com.example.data.remote.LicenseRequest
import com.example.data.remote.LicenseRequestStatus
import com.example.data.remote.OWNER_ADMIN_EMAIL
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlin.math.ceil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface CloudStreamState<out T> {
    data object Loading : CloudStreamState<Nothing>
    data class Success<T>(val data: T) : CloudStreamState<T>
    data class Error(val message: String) : CloudStreamState<Nothing>
}

class CloudLicenseViewModel(
    private val repository: CloudLicenseRepository,
    private val licenseManager: LicenseManager,
    val currentUserId: String,
    val userEmail: String,
    val userDisplayName: String,
    val isEmailVerified: Boolean
) : ViewModel() {

    val isOwnerAccount: Boolean =
        isEmailVerified && userEmail.equals(OWNER_ADMIN_EMAIL, ignoreCase = true)

    val deviceCode: String = licenseManager.deviceCode
    val formattedDeviceCode: String = licenseManager.formattedDeviceCode
    val deviceModel: String = LicenseManager.getDeviceModelLabel()

    private val _isSyncing = MutableStateFlow(true)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _cloudActionError = MutableStateFlow<String?>(null)
    val cloudActionError: StateFlow<String?> = _cloudActionError.asStateFlow()

    private val _isActivating = MutableStateFlow(false)
    val isActivating: StateFlow<Boolean> = _isActivating.asStateFlow()

    val ownRequestState: StateFlow<CloudStreamState<LicenseRequest?>> =
        repository.observeOwnRequest(currentUserId)
            .map<LicenseRequest?, CloudStreamState<LicenseRequest?>> { CloudStreamState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing own license request", rootError)
                emit(CloudStreamState.Error(rootError.message ?: "Error al verificar la licencia"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = CloudStreamState.Loading
            )

    val allRequestsState: StateFlow<CloudStreamState<List<LicenseRequest>>> =
        if (isOwnerAccount) {
            repository.observeAllRequestsForOwner(currentUserId)
                .map<List<LicenseRequest>, CloudStreamState<List<LicenseRequest>>> {
                    CloudStreamState.Success(it)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val rootError = firestoreError ?: error
                    Log.w(TAG, "Error observing all license requests", rootError)
                    emit(CloudStreamState.Error(rootError.message ?: "Error al cargar solicitudes"))
                }
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                    initialValue = CloudStreamState.Loading
                )
        } else {
            MutableStateFlow<CloudStreamState<List<LicenseRequest>>>(
                CloudStreamState.Success(emptyList())
            ).asStateFlow()
        }

    init {
        syncOnStart()
    }

    fun syncOnStart() {
        viewModelScope.launch {
            _isSyncing.value = true
            _cloudActionError.value = null
            val result = repository.syncOwnRequestOnSignIn(
                email = userEmail,
                displayName = userDisplayName,
                deviceCode = deviceCode,
                deviceModel = deviceModel
            )
            result.onFailure { err ->
                _cloudActionError.value = err.message ?: "No se pudo registrar este dispositivo."
            }
            _isSyncing.value = false
        }
    }

    fun requestRenewal(onResult: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            val result = repository.submitRenewalRequest(deviceCode, deviceModel)
            onResult(result)
        }
    }

    fun computeEffectiveLicenseStatus(
        cloudRequest: LicenseRequest?,
        localStatus: LicenseStatus,
        nowMillis: Long = System.currentTimeMillis()
    ): LicenseStatus {
        if (cloudRequest != null) {
            when (cloudRequest.parsedStatus) {
                LicenseRequestStatus.ACTIVE -> {
                    val plan = cloudRequest.parsedPlanType
                    if (plan == LicenseType.LIFETIME) {
                        return LicenseStatus(
                            isActivated = true,
                            type = LicenseType.LIFETIME,
                            isExpired = false,
                            activatedAtMillis = cloudRequest.activatedAtMillis,
                            expiresAtMillis = null,
                            daysRemaining = null,
                            deviceCode = deviceCode,
                            formattedDeviceCode = formattedDeviceCode
                        )
                    }
                    val exp = cloudRequest.expiresAtMillis
                    if (exp > 0L && nowMillis < exp) {
                        val days = ceil((exp - nowMillis) / DAY_MILLIS.toDouble())
                            .toInt()
                            .coerceAtLeast(1)
                        return LicenseStatus(
                            isActivated = true,
                            type = plan,
                            isExpired = false,
                            activatedAtMillis = cloudRequest.activatedAtMillis,
                            expiresAtMillis = exp,
                            daysRemaining = days,
                            deviceCode = deviceCode,
                            formattedDeviceCode = formattedDeviceCode
                        )
                    }
                    return LicenseStatus(
                        isActivated = false,
                        type = plan,
                        isExpired = true,
                        activatedAtMillis = cloudRequest.activatedAtMillis,
                        expiresAtMillis = exp,
                        daysRemaining = 0,
                        deviceCode = deviceCode,
                        formattedDeviceCode = formattedDeviceCode
                    )
                }

                LicenseRequestStatus.EXPIRED -> {
                    return LicenseStatus(
                        isActivated = false,
                        type = cloudRequest.parsedPlanType,
                        isExpired = true,
                        activatedAtMillis = cloudRequest.activatedAtMillis,
                        expiresAtMillis = cloudRequest.expiresAtMillis,
                        daysRemaining = 0,
                        deviceCode = deviceCode,
                        formattedDeviceCode = formattedDeviceCode
                    )
                }

                LicenseRequestStatus.PENDING, LicenseRequestStatus.CODE_ISSUED -> {
                    // Fall back to local only if not yet activated in cloud?
                    // Wait: license is bound to Google account, so unactivated cloud accounts stay gated.
                    return LicenseStatus(
                        isActivated = false,
                        type = cloudRequest.parsedPlanType,
                        isExpired = false,
                        deviceCode = deviceCode,
                        formattedDeviceCode = formattedDeviceCode
                    )
                }
            }
        }
        return localStatus.copy(
            deviceCode = deviceCode,
            formattedDeviceCode = formattedDeviceCode
        )
    }

    fun activateKeyForAccount(
        rawKey: String,
        cloudRequest: LicenseRequest?,
        onResult: (ActivationResult) -> Unit
    ) {
        val normalized = LicenseManager.normalizeKey(rawKey)
        if (normalized.length != LicenseManager.KEY_LENGTH) {
            onResult(ActivationResult.InvalidFormat)
            return
        }
        val lockRemaining = licenseManager.getActivationLockRemainingSeconds()
        if (lockRemaining > 0) {
            onResult(ActivationResult.Locked(lockRemaining))
            return
        }

        if (cloudRequest?.parsedStatus == LicenseRequestStatus.CODE_ISSUED &&
            !cloudRequest.issuedCodeHash.isNullOrBlank()
        ) {
            viewModelScope.launch {
                _isActivating.value = true
                val redeemResult = repository.redeemIssuedCode(cloudRequest, normalized)
                _isActivating.value = false
                redeemResult.onSuccess { matched ->
                    if (matched) {
                        val exp = if (cloudRequest.parsedPlanType == LicenseType.LIFETIME) {
                            null
                        } else {
                            cloudRequest.codeExpiresAtMillis
                        }
                        // Also store offline local cache when key is valid
                        licenseManager.activateKey(normalized)
                        onResult(ActivationResult.Success(cloudRequest.parsedPlanType, exp))
                    } else {
                        val localAttempt = licenseManager.activateKey(normalized)
                        onResult(localAttempt)
                    }
                }.onFailure { err ->
                    _cloudActionError.value = err.message
                    onResult(ActivationResult.InvalidKey)
                }
            }
        } else {
            val localAttempt = licenseManager.activateKey(normalized)
            onResult(localAttempt)
        }
    }

    fun verifyOwnerPin(rawPin: String): PinVerifyResult = licenseManager.verifyOwnerPin(rawPin)

    fun getOwnerPinLockRemainingSeconds(): Int = licenseManager.getPinLockRemainingSeconds()

    fun generateManualKey(rawDeviceCode: String, plan: LicenseType): GenerateKeyResult {
        return licenseManager.generateKeyForPlan(rawDeviceCode, plan)
    }

    fun issueCodeForCloudRequest(
        target: LicenseRequest,
        plan: LicenseType,
        onComplete: (Result<GeneratedLicense>) -> Unit
    ) {
        val genResult = licenseManager.generateKeyForPlan(target.deviceCode, plan)
        if (genResult !is GenerateKeyResult.Success) {
            onComplete(Result.failure(IllegalArgumentException("Código de dispositivo inválido.")))
            return
        }
        viewModelScope.launch {
            val saveResult = repository.issueCodeForRequest(target, genResult.license)
            saveResult.onSuccess {
                onComplete(Result.success(genResult.license))
            }.onFailure { err ->
                onComplete(Result.failure(err))
            }
        }
    }

    fun loadIssuedCodeForRequest(
        request: LicenseRequest,
        onLoaded: (Result<IssuedCodeRecord?>) -> Unit
    ) {
        val hash = request.issuedCodeHash
        if (hash.isNullOrBlank()) {
            onLoaded(Result.success(null))
            return
        }
        viewModelScope.launch {
            val res = repository.getIssuedCodeByHash(hash)
            onLoaded(res)
        }
    }

    fun resetRequestToPending(targetUserId: String, onDone: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            onDone(repository.resetRequestToPending(targetUserId))
        }
    }

    fun deleteRequest(targetUserId: String, onDone: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            onDone(repository.deleteRequest(targetUserId))
        }
    }

    private companion object {
        const val TAG = "CloudLicenseVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
        const val DAY_MILLIS = 24L * 60L * 60L * 1000L
    }
}
