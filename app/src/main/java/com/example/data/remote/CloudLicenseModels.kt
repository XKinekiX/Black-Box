package com.example.data.remote

import androidx.annotation.Keep
import com.example.data.license.LicenseType
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

const val OWNER_ADMIN_EMAIL = "lxkinekixl@gmail.com"

enum class LicenseRequestStatus {
    PENDING,
    CODE_ISSUED,
    ACTIVE,
    EXPIRED;

    companion object {
        fun fromRaw(raw: String?): LicenseRequestStatus {
            return entries.firstOrNull { it.name == raw } ?: PENDING
        }
    }
}

fun parsePlanType(raw: String?): LicenseType {
    return when (raw) {
        "ONE_MONTH" -> LicenseType.ONE_MONTH
        "THREE_MONTHS", "QUARTERLY" -> LicenseType.THREE_MONTHS
        "ONE_YEAR" -> LicenseType.ONE_YEAR
        "LIFETIME" -> LicenseType.LIFETIME
        else -> LicenseType.NONE
    }
}

@Keep
@IgnoreExtraProperties
data class LicenseRequest(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val displayName: String = "",
    val deviceCode: String = "",
    val deviceModel: String = "",
    val status: String = LicenseRequestStatus.PENDING.name,
    val planType: String = LicenseType.NONE.name,
    val expiresAtMillis: Long = 0L,
    val activatedAtMillis: Long = 0L,
    val codeExpiresAtMillis: Long = 0L,
    val issuedCodeHash: String? = null,
    val redeemedCode: String? = null,
    @ServerTimestamp val requestedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedStatus: LicenseRequestStatus
        get() = LicenseRequestStatus.fromRaw(status)

    val parsedPlanType: LicenseType
        get() = parsePlanType(planType)
}

@Keep
@IgnoreExtraProperties
data class IssuedCodeRecord(
    @DocumentId val id: String = "",
    val targetUserId: String = "",
    val targetEmail: String = "",
    val targetDisplayName: String = "",
    val deviceCode: String = "",
    val formattedKey: String = "",
    val planType: String = LicenseType.THREE_MONTHS.name,
    val durationDays: Long = 90L,
    val expiresAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedPlanType: LicenseType
        get() = parsePlanType(planType)
}
