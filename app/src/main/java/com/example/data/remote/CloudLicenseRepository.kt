package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.data.license.GeneratedLicense
import com.example.data.license.LicenseManager
import com.example.data.license.LicenseType
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class CloudLicenseRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    fun observeOwnRequest(userId: String): Flow<LicenseRequest?> {
        val path = "$COLLECTION_REQUESTS/$userId"
        return db.collection(COLLECTION_REQUESTS).document(userId)
            .snapshots()
            .map { snapshot ->
                if (!snapshot.exists()) {
                    null
                } else {
                    snapshot.toObject(
                        LicenseRequest::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val toLog = firestoreError ?: (error as? Exception)
                if (toLog != null && auth.currentUser?.uid == userId) {
                    handleFirestoreError(toLog, OperationType.GET, path)
                }
                throw error
            }
    }

    fun observeAllRequestsForOwner(ownerUid: String): Flow<List<LicenseRequest>> {
        val path = COLLECTION_REQUESTS
        return db.collection(COLLECTION_REQUESTS)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    LicenseRequest::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedWith(
                    compareBy<LicenseRequest> { statusSortOrder(it.parsedStatus) }
                        .thenByDescending { it.requestedAt ?: Timestamp(0, 0) }
                )
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val toLog = firestoreError ?: (error as? Exception)
                if (toLog != null && auth.currentUser?.uid == ownerUid) {
                    handleFirestoreError(toLog, OperationType.LIST, path)
                }
                throw error
            }
    }

    suspend fun syncOwnRequestOnSignIn(
        email: String,
        displayName: String,
        deviceCode: String,
        deviceModel: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(
            IllegalStateException("Not signed in")
        )
        val path = "$COLLECTION_REQUESTS/$uid"
        return try {
            val cleanEmail = email.trim().take(160)
            val cleanName = displayName.trim().ifBlank { cleanEmail.substringBefore('@') }.take(120)
            val cleanDevice = LicenseManager.normalizeCode(deviceCode).take(8)
            val cleanModel = deviceModel.trim().ifBlank { "Android Device" }.take(100)

            val docRef = db.collection(COLLECTION_REQUESTS).document(uid)
            val existingSnap = docRef.get().await()
            if (!existingSnap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "email" to cleanEmail,
                    "displayName" to cleanName,
                    "deviceCode" to cleanDevice,
                    "deviceModel" to cleanModel,
                    "status" to LicenseRequestStatus.PENDING.name,
                    "planType" to LicenseType.NONE.name,
                    "expiresAtMillis" to 0L,
                    "activatedAtMillis" to 0L,
                    "codeExpiresAtMillis" to 0L,
                    "requestedAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                val current = existingSnap.toObject(
                    LicenseRequest::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                val now = System.currentTimeMillis()
                when (current?.parsedStatus) {
                    LicenseRequestStatus.PENDING, LicenseRequestStatus.EXPIRED -> {
                        docRef.update(
                            mapOf(
                                "email" to cleanEmail,
                                "displayName" to cleanName,
                                "deviceCode" to cleanDevice,
                                "deviceModel" to cleanModel,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                    LicenseRequestStatus.ACTIVE -> {
                        val isTimedExpired = current.parsedPlanType != LicenseType.LIFETIME &&
                            current.expiresAtMillis > 0L &&
                            now >= current.expiresAtMillis
                        if (isTimedExpired) {
                            docRef.update(
                                mapOf(
                                    "status" to LicenseRequestStatus.EXPIRED.name,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            ).await()
                        } else if (current.email != cleanEmail ||
                            current.displayName != cleanName ||
                            current.deviceModel != cleanModel
                        ) {
                            docRef.update(
                                mapOf(
                                    "email" to cleanEmail,
                                    "displayName" to cleanName,
                                    "deviceModel" to cleanModel,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            ).await()
                        }
                    }
                    LicenseRequestStatus.CODE_ISSUED -> {
                        if (current.email != cleanEmail ||
                            current.displayName != cleanName ||
                            current.deviceModel != cleanModel
                        ) {
                            docRef.update(
                                mapOf(
                                    "email" to cleanEmail,
                                    "displayName" to cleanName,
                                    "deviceModel" to cleanModel,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            ).await()
                        }
                    }
                    null -> Unit
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun submitRenewalRequest(
        deviceCode: String,
        deviceModel: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(
            IllegalStateException("Not signed in")
        )
        val path = "$COLLECTION_REQUESTS/$uid"
        return try {
            val cleanDevice = LicenseManager.normalizeCode(deviceCode).take(8)
            val cleanModel = deviceModel.trim().ifBlank { "Android Device" }.take(100)
            db.collection(COLLECTION_REQUESTS).document(uid).update(
                mapOf(
                    "deviceCode" to cleanDevice,
                    "deviceModel" to cleanModel,
                    "status" to LicenseRequestStatus.PENDING.name,
                    "requestedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun redeemIssuedCode(
        request: LicenseRequest,
        rawKey: String
    ): Result<Boolean> {
        val uid = requireUserId()
        check(uid == request.userId) { "Account mismatch while redeeming license code" }
        val normalizedKey = LicenseManager.normalizeKey(rawKey)
        if (normalizedKey.length != LicenseManager.KEY_LENGTH) {
            return Result.success(false)
        }
        val expectedHash = request.issuedCodeHash
        if (request.parsedStatus != LicenseRequestStatus.CODE_ISSUED || expectedHash.isNullOrBlank()) {
            return Result.success(false)
        }
        val computedHash = LicenseManager.computeAccountCodeHash(
            userId = uid,
            rawDeviceCode = request.deviceCode,
            rawKey = normalizedKey
        )
        if (!computedHash.equals(expectedHash, ignoreCase = true)) {
            return Result.success(false)
        }

        val path = "$COLLECTION_REQUESTS/$uid"
        return try {
            val now = System.currentTimeMillis()
            db.collection(COLLECTION_REQUESTS).document(uid).update(
                mapOf(
                    "status" to LicenseRequestStatus.ACTIVE.name,
                    "redeemedCode" to normalizedKey,
                    "activatedAtMillis" to now,
                    "expiresAtMillis" to request.codeExpiresAtMillis,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun issueCodeForRequest(
        request: LicenseRequest,
        generated: GeneratedLicense
    ): Result<String> {
        val ownerUid = requireUserId()
        val path = "$COLLECTION_REQUESTS/${request.userId}"
        return try {
            require(request.userId.isNotBlank()) { "Target userId is blank" }
            val codeHash = LicenseManager.computeAccountCodeHash(
                userId = request.userId,
                rawDeviceCode = request.deviceCode,
                rawKey = generated.key
            )
            val expiresAt = generated.expiresAtMillis ?: 0L
            val durationDays = LicenseManager.durationDaysForPlan(generated.type)

            val batch = db.batch()
            val reqRef = db.collection(COLLECTION_REQUESTS).document(request.userId)
            batch.update(
                reqRef,
                mapOf(
                    "status" to LicenseRequestStatus.CODE_ISSUED.name,
                    "planType" to generated.type.name,
                    "issuedCodeHash" to codeHash,
                    "codeExpiresAtMillis" to expiresAt,
                    "expiresAtMillis" to 0L,
                    "activatedAtMillis" to 0L,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            val vaultRef = db.collection(COLLECTION_ISSUED_CODES).document(codeHash)
            batch.set(
                vaultRef,
                mapOf(
                    "targetUserId" to request.userId,
                    "targetEmail" to request.email.take(160),
                    "targetDisplayName" to request.displayName.take(120),
                    "deviceCode" to request.deviceCode,
                    "formattedKey" to generated.formattedKey,
                    "planType" to generated.type.name,
                    "durationDays" to durationDays,
                    "expiresAtMillis" to expiresAt,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            batch.commit().await()
            android.util.Log.d("CloudLicense", "Issued code by owner $ownerUid for ${request.userId}")
            Result.success(codeHash)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun getIssuedCodeByHash(codeHash: String): Result<IssuedCodeRecord?> {
        val path = "$COLLECTION_ISSUED_CODES/$codeHash"
        return try {
            requireUserId()
            val snap = db.collection(COLLECTION_ISSUED_CODES).document(codeHash).get().await()
            if (!snap.exists()) {
                Result.success(null)
            } else {
                Result.success(
                    snap.toObject(
                        IssuedCodeRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun resetRequestToPending(targetUserId: String): Result<Unit> {
        val path = "$COLLECTION_REQUESTS/$targetUserId"
        return try {
            requireUserId()
            db.collection(COLLECTION_REQUESTS).document(targetUserId).update(
                mapOf(
                    "status" to LicenseRequestStatus.PENDING.name,
                    "planType" to LicenseType.NONE.name,
                    "expiresAtMillis" to 0L,
                    "activatedAtMillis" to 0L,
                    "codeExpiresAtMillis" to 0L,
                    "requestedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteRequest(targetUserId: String): Result<Unit> {
        val path = "$COLLECTION_REQUESTS/$targetUserId"
        return try {
            requireUserId()
            db.collection(COLLECTION_REQUESTS).document(targetUserId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun statusSortOrder(status: LicenseRequestStatus): Int = when (status) {
        LicenseRequestStatus.PENDING -> 0
        LicenseRequestStatus.EXPIRED -> 1
        LicenseRequestStatus.CODE_ISSUED -> 2
        LicenseRequestStatus.ACTIVE -> 3
    }

    companion object {
        const val COLLECTION_REQUESTS = "license_requests"
        const val COLLECTION_ISSUED_CODES = "issued_codes"
    }
}
