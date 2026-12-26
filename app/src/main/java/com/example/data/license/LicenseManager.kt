package com.example.data.license

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.provider.Settings
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.math.ceil

enum class LicenseType {
    NONE,
    ONE_MONTH,
    THREE_MONTHS,
    ONE_YEAR,
    LIFETIME
}

data class LicenseStatus(
    val isActivated: Boolean = false,
    val type: LicenseType = LicenseType.NONE,
    val isExpired: Boolean = false,
    val activatedAtMillis: Long = 0L,
    val expiresAtMillis: Long? = null,
    val daysRemaining: Int? = null,
    val deviceCode: String = "",
    val formattedDeviceCode: String = ""
)

sealed interface ActivationResult {
    data class Success(val type: LicenseType, val expiresAtMillis: Long?) : ActivationResult
    data object InvalidFormat : ActivationResult
    data object InvalidKey : ActivationResult
    data object AlreadyUsed : ActivationResult
    data object KeyExpired : ActivationResult
    data class Locked(val secondsRemaining: Int) : ActivationResult
}

sealed interface PinVerifyResult {
    data object Success : PinVerifyResult
    data class Invalid(val attemptsRemaining: Int) : PinVerifyResult
    data class Locked(val secondsRemaining: Int) : PinVerifyResult
}

data class GeneratedLicense(
    val deviceCode: String,
    val formattedDeviceCode: String,
    val key: String,
    val formattedKey: String,
    val type: LicenseType,
    val expiresAtMillis: Long?
)

sealed interface GenerateKeyResult {
    data class Success(val license: GeneratedLicense) : GenerateKeyResult
    data object InvalidDeviceCode : GenerateKeyResult
}

/**
 * Offline, device-bound license manager (v3) using HMAC-SHA256 + per-device non-repeating nonce.
 *
 * Every device derives a deterministic 8-character code (XXXX-XXXX) from ANDROID_ID combined with
 * device model/brand/hardware (with a persisted random fallback when ANDROID_ID is missing or
 * degenerate).
 *
 * Each 12-character activation key (XXXX-XXXX-XXXX) packs 60 bits in unambiguous Base32:
 * - 14 bits: expiry payload (0 = lifetime, 1..16383 = UTC day offset from 2026-01-01, through 2070).
 * - 10 bits: full-period pseudo-random nonce (0..1023), guaranteeing up to 1,024 distinct keys
 *   per device per day (and 1,024 distinct lifetime keys per device) with zero repeats.
 * - 36 bits: truncated HMAC-SHA256 tag over (deviceCode, expiryPayload, nonce).
 *
 * The 24-bit header is XOR-masked with HMAC-SHA256(deviceCode, tag36) so every single generated
 * key exhibits a full 12-character avalanche effect and looks completely different on every tap.
 */
class LicenseManager internal constructor(
    context: Context,
    prefsName: String,
    deviceCodeOverride: String?
) {

    constructor(context: Context) : this(
        context = context,
        prefsName = PREFS_NAME,
        deviceCodeOverride = null
    )

    private val appContext = context.applicationContext ?: context
    private val prefs = appContext.getSharedPreferences(prefsName, Context.MODE_PRIVATE)

    val deviceCode: String = deviceCodeOverride?.let { normalizeCode(it) }
        ?: resolveDeviceCode(appContext, prefs)

    val formattedDeviceCode: String = formatDeviceCode(deviceCode)

    fun getStatus(nowMillis: Long = System.currentTimeMillis()): LicenseStatus {
        val rawType = prefs.getString(KEY_TYPE, LicenseType.NONE.name) ?: LicenseType.NONE.name
        val type = parseStoredLicenseType(rawType)
        val boundDevice = prefs.getString(KEY_BOUND_DEVICE, null)
        val activatedAt = prefs.getLong(KEY_ACTIVATED_AT, 0L)
        val expiresAt = prefs.getLong(KEY_EXPIRES_AT, 0L)
        val lastSeen = prefs.getLong(KEY_LAST_SEEN_AT, 0L)

        val effectiveNow = if (lastSeen > nowMillis) lastSeen else nowMillis
        if (nowMillis > lastSeen) {
            prefs.edit().putLong(KEY_LAST_SEEN_AT, nowMillis).apply()
        }

        // Reject licenses without a matching device binding (e.g. transferred prefs or legacy keys).
        if (type != LicenseType.NONE && boundDevice != deviceCode) {
            return LicenseStatus(
                isActivated = false,
                type = LicenseType.NONE,
                isExpired = false,
                deviceCode = deviceCode,
                formattedDeviceCode = formattedDeviceCode
            )
        }

        return when (type) {
            LicenseType.LIFETIME -> LicenseStatus(
                isActivated = true,
                type = LicenseType.LIFETIME,
                isExpired = false,
                activatedAtMillis = activatedAt,
                expiresAtMillis = null,
                daysRemaining = null,
                deviceCode = deviceCode,
                formattedDeviceCode = formattedDeviceCode
            )

            LicenseType.ONE_MONTH, LicenseType.THREE_MONTHS, LicenseType.ONE_YEAR -> {
                if (expiresAt <= 0L || effectiveNow >= expiresAt) {
                    LicenseStatus(
                        isActivated = false,
                        type = type,
                        isExpired = true,
                        activatedAtMillis = activatedAt,
                        expiresAtMillis = expiresAt,
                        daysRemaining = 0,
                        deviceCode = deviceCode,
                        formattedDeviceCode = formattedDeviceCode
                    )
                } else {
                    val millisLeft = (expiresAt - effectiveNow).coerceAtLeast(0L)
                    val days = ceil(millisLeft / DAY_MILLIS.toDouble()).toInt().coerceAtLeast(1)
                    LicenseStatus(
                        isActivated = true,
                        type = type,
                        isExpired = false,
                        activatedAtMillis = activatedAt,
                        expiresAtMillis = expiresAt,
                        daysRemaining = days,
                        deviceCode = deviceCode,
                        formattedDeviceCode = formattedDeviceCode
                    )
                }
            }

            LicenseType.NONE -> LicenseStatus(
                isActivated = false,
                type = LicenseType.NONE,
                isExpired = false,
                deviceCode = deviceCode,
                formattedDeviceCode = formattedDeviceCode
            )
        }
    }

    @SuppressLint("ApplySharedPref")
    fun activateKey(rawKey: String, nowMillis: Long = System.currentTimeMillis()): ActivationResult {
        val lockRemaining = getActivationLockRemainingSeconds(nowMillis)
        if (lockRemaining > 0) {
            return ActivationResult.Locked(lockRemaining)
        }

        val normalized = normalizeKey(rawKey)
        if (normalized.length != KEY_LENGTH) {
            return ActivationResult.InvalidFormat
        }
        val packed60 = decode60Bits(normalized)
            ?: return recordFailedActivation(nowMillis)

        val maskedHeader24 = ((packed60 ushr 36) and 0xFFFFFFL).toInt()
        val providedTag36 = packed60 and TAG_MASK_36
        val mask24 = computeHeaderMask24(deviceCode, providedTag36)
        val header24 = (maskedHeader24 xor mask24) and 0xFFFFFF
        val expiryPayload = (header24 ushr NONCE_BITS) and EXPIRY_MASK
        val nonce = header24 and NONCE_MASK
        val expectedTag36 = computeTag36(deviceCode, expiryPayload, nonce)

        if (!MessageDigest.isEqual(longToBytes(providedTag36), longToBytes(expectedTag36))) {
            return recordFailedActivation(nowMillis)
        }

        val usedKeyHash = sha256Hex("$USED_KEY_SALT$deviceCode|$normalized")
        val existingUsed = prefs.getStringSet(KEY_USED_HASHES, emptySet()) ?: emptySet()
        if (existingUsed.contains(usedKeyHash)) {
            resetActivationLock()
            return ActivationResult.AlreadyUsed
        }

        val lastSeen = prefs.getLong(KEY_LAST_SEEN_AT, 0L)
        val effectiveNow = if (lastSeen > nowMillis) lastSeen else nowMillis

        val updatedUsed = LinkedHashSet<String>(existingUsed.size + 1).apply {
            addAll(existingUsed)
            add(usedKeyHash)
        }

        val editor = prefs.edit()
            .putStringSet(KEY_USED_HASHES, updatedUsed)
            .putString(KEY_BOUND_DEVICE, deviceCode)
            .putLong(KEY_ACTIVATED_AT, effectiveNow)
            .putLong(KEY_LAST_SEEN_AT, effectiveNow)
            .putInt(KEY_ACT_ATTEMPTS, 0)
            .putLong(KEY_ACT_LOCK_UNTIL, 0L)

        return if (expiryPayload == PAYLOAD_LIFETIME) {
            editor
                .putString(KEY_TYPE, LicenseType.LIFETIME.name)
                .putLong(KEY_EXPIRES_AT, 0L)
                .commit()
            ActivationResult.Success(type = LicenseType.LIFETIME, expiresAtMillis = null)
        } else {
            val expiresAt = decodeExpiryMillis(expiryPayload)
            if (effectiveNow >= expiresAt) {
                resetActivationLock()
                return ActivationResult.KeyExpired
            }
            val inferredType = inferTimedPlanType(expiresAt, effectiveNow)
            editor
                .putString(KEY_TYPE, inferredType.name)
                .putLong(KEY_EXPIRES_AT, expiresAt)
                .commit()
            ActivationResult.Success(type = inferredType, expiresAtMillis = expiresAt)
        }
    }

    fun getPinLockRemainingSeconds(nowMillis: Long = System.currentTimeMillis()): Int {
        return remainingSeconds(prefs.getLong(KEY_PIN_LOCK_UNTIL, 0L), nowMillis)
    }

    fun getActivationLockRemainingSeconds(nowMillis: Long = System.currentTimeMillis()): Int {
        return remainingSeconds(prefs.getLong(KEY_ACT_LOCK_UNTIL, 0L), nowMillis)
    }

    @SuppressLint("ApplySharedPref")
    fun verifyOwnerPin(rawPin: String, nowMillis: Long = System.currentTimeMillis()): PinVerifyResult {
        val remainingLock = getPinLockRemainingSeconds(nowMillis)
        if (remainingLock > 0) {
            return PinVerifyResult.Locked(remainingLock)
        }

        val cleanPin = rawPin.filter { it.isDigit() }
        val providedHash = sha256Hex("$MASTER_PIN_SALT$cleanPin")
        val matches = MessageDigest.isEqual(
            providedHash.toByteArray(Charsets.US_ASCII),
            MASTER_PIN_HASH.toByteArray(Charsets.US_ASCII)
        )

        if (matches) {
            prefs.edit()
                .putInt(KEY_PIN_ATTEMPTS, 0)
                .putLong(KEY_PIN_LOCK_UNTIL, 0L)
                .commit()
            return PinVerifyResult.Success
        }

        val attempts = prefs.getInt(KEY_PIN_ATTEMPTS, 0) + 1
        return if (attempts >= MAX_PIN_ATTEMPTS) {
            prefs.edit()
                .putInt(KEY_PIN_ATTEMPTS, 0)
                .putLong(KEY_PIN_LOCK_UNTIL, nowMillis + LOCK_MILLIS)
                .commit()
            PinVerifyResult.Locked((LOCK_MILLIS / 1000L).toInt())
        } else {
            prefs.edit()
                .putInt(KEY_PIN_ATTEMPTS, attempts)
                .commit()
            PinVerifyResult.Invalid(MAX_PIN_ATTEMPTS - attempts)
        }
    }

    /**
     * Generates a fresh, non-repeating 12-character key bound strictly to [rawDeviceCode].
     * Uses a persisted full-period odd-step permutation per device so repeated taps on the same
     * day (or for the same lifetime device) never repeat a previously generated key.
     */
    @SuppressLint("ApplySharedPref")
    fun generateKeyForDevice(
        rawDeviceCode: String,
        isLifetime: Boolean,
        nowMillis: Long = System.currentTimeMillis()
    ): GenerateKeyResult {
        return generateKeyForPlan(
            rawDeviceCode = rawDeviceCode,
            plan = if (isLifetime) LicenseType.LIFETIME else LicenseType.THREE_MONTHS,
            nowMillis = nowMillis
        )
    }

    @SuppressLint("ApplySharedPref")
    fun generateKeyForPlan(
        rawDeviceCode: String,
        plan: LicenseType,
        nowMillis: Long = System.currentTimeMillis()
    ): GenerateKeyResult {
        val cleanDevice = normalizeCode(rawDeviceCode)
        if (cleanDevice.length != DEVICE_CODE_LENGTH || !isValidAlphabet(cleanDevice)) {
            return GenerateKeyResult.InvalidDeviceCode
        }
        val nonce = nextNonRepeatingNonce(cleanDevice)
        return generateLicenseForPlan(
            rawDeviceCode = cleanDevice,
            plan = plan,
            nowMillis = nowMillis,
            nonce = nonce
        )
    }

    @SuppressLint("ApplySharedPref")
    private fun nextNonRepeatingNonce(cleanDevice: String): Int {
        val lastKey = "$KEY_NONCE_LAST_PREFIX$cleanDevice"
        val stepKey = "$KEY_NONCE_STEP_PREFIX$cleanDevice"
        val last = prefs.getInt(lastKey, -1)
        var step = prefs.getInt(stepKey, 0)
        if (step <= 0 || step % 2 == 0) {
            step = (secureRandom.nextInt(NONCE_SPACE / 2) * 2) + 1
        }
        val next = if (last < 0) {
            secureRandom.nextInt(NONCE_SPACE)
        } else {
            (last + step) and NONCE_MASK
        }
        prefs.edit()
            .putInt(lastKey, next)
            .putInt(stepKey, step)
            .commit()
        return next
    }

    @SuppressLint("ApplySharedPref")
    private fun recordFailedActivation(nowMillis: Long): ActivationResult {
        val attempts = prefs.getInt(KEY_ACT_ATTEMPTS, 0) + 1
        return if (attempts >= MAX_ACTIVATION_ATTEMPTS) {
            prefs.edit()
                .putInt(KEY_ACT_ATTEMPTS, 0)
                .putLong(KEY_ACT_LOCK_UNTIL, nowMillis + LOCK_MILLIS)
                .commit()
            ActivationResult.Locked((LOCK_MILLIS / 1000L).toInt())
        } else {
            prefs.edit()
                .putInt(KEY_ACT_ATTEMPTS, attempts)
                .commit()
            ActivationResult.InvalidKey
        }
    }

    @SuppressLint("ApplySharedPref")
    private fun resetActivationLock() {
        if (prefs.getInt(KEY_ACT_ATTEMPTS, 0) != 0 || prefs.getLong(KEY_ACT_LOCK_UNTIL, 0L) != 0L) {
            prefs.edit()
                .putInt(KEY_ACT_ATTEMPTS, 0)
                .putLong(KEY_ACT_LOCK_UNTIL, 0L)
                .commit()
        }
    }

    companion object {
        const val KEY_LENGTH = 12
        const val DEVICE_CODE_LENGTH = 8
        const val OWNER_PIN_LENGTH = 8

        private const val NONCE_BITS = 10
        private const val NONCE_SPACE = 1 shl NONCE_BITS // 1,024 unique keys per device per day
        private const val NONCE_MASK = NONCE_SPACE - 1
        private const val EXPIRY_MASK = 0x3FFF // 14 bits: 0..16,383 (~44.8 years from 2026-01-01)
        private const val TAG_MASK_36 = 0xFFFFFFFFFL // 36 bits (~68.7 billion)
        private const val PAYLOAD_LIFETIME = 0
        private const val MAX_DAY_OFFSET = EXPIRY_MASK

        // 32 unambiguous characters (omits 0, 1, I, O to prevent WhatsApp transcription errors).
        private const val ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"
        private const val PREFS_NAME = "blackbox_license_prefs"
        private const val KEY_TYPE = "license_type_v3"
        private const val KEY_BOUND_DEVICE = "bound_device_code_v3"
        private const val KEY_ACTIVATED_AT = "activated_at_v3"
        private const val KEY_EXPIRES_AT = "expires_at_v3"
        private const val KEY_LAST_SEEN_AT = "last_seen_at_v3"
        private const val KEY_USED_HASHES = "used_key_hashes_v3"
        private const val KEY_FALLBACK_SEED = "fallback_device_seed_v3"
        private const val KEY_PIN_ATTEMPTS = "owner_pin_attempts"
        private const val KEY_PIN_LOCK_UNTIL = "owner_pin_lock_until"
        private const val KEY_ACT_ATTEMPTS = "activation_attempts_v3"
        private const val KEY_ACT_LOCK_UNTIL = "activation_lock_until_v3"
        private const val KEY_NONCE_LAST_PREFIX = "gen_nonce_last_"
        private const val KEY_NONCE_STEP_PREFIX = "gen_nonce_step_"

        private const val MAX_PIN_ATTEMPTS = 5
        private const val MAX_ACTIVATION_ATTEMPTS = 5
        private const val LOCK_MILLIS = 30_000L
        private const val DAY_MILLIS = 24L * 60L * 60L * 1000L
        private const val KNOWN_BAD_ANDROID_ID = "9774d56d682e549c"

        private const val DEVICE_SALT = "BlackBox::DeviceId::Allens::v3::"
        private const val USED_KEY_SALT = "BlackBox::UsedKey::Allens::v3::"
        private const val MASTER_PIN_SALT = "BlackBox::OwnerPin::Allens::v2::"
        private const val MASTER_PIN_HASH =
            "f2787f22ea90d3a818e3482f842266cd6913fe0518b44fe569e905494a48d63a"
        private const val SIGNING_DOMAIN = "BlackBox::HmacKey::AllensSerizeSouto::v3"

        private val secureRandom = SecureRandom()

        private val EPOCH_UTC_MILLIS: Long = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(2026, Calendar.JANUARY, 1, 0, 0, 0)
        }.timeInMillis

        private val KEY_MASK = byteArrayOf(
            59.toByte(), 200.toByte(), 26.toByte(), 117.toByte(),
            42.toByte(), 203.toByte(), 35.toByte(), 23.toByte(),
            153.toByte(), 34.toByte(), 130.toByte(), 41.toByte(),
            206.toByte(), 153.toByte(), 56.toByte(), 184.toByte(),
            145.toByte(), 183.toByte(), 106.toByte(), 244.toByte(),
            245.toByte(), 15.toByte(), 116.toByte(), 150.toByte(),
            107.toByte(), 41.toByte(), 171.toByte(), 173.toByte(),
            76.toByte(), 27.toByte(), 89.toByte(), 229.toByte()
        )

        private val KEY_DATA = byteArrayOf(
            125.toByte(), 166.toByte(), 173.toByte(), 217.toByte(),
            182.toByte(), 3.toByte(), 75.toByte(), 248.toByte(),
            228.toByte(), 224.toByte(), 95.toByte(), 198.toByte(),
            40.toByte(), 171.toByte(), 21.toByte(), 27.toByte(),
            74.toByte(), 34.toByte(), 5.toByte(), 152.toByte(),
            244.toByte(), 66.toByte(), 189.toByte(), 254.toByte(),
            208.toByte(), 60.toByte(), 134.toByte(), 79.toByte(),
            79.toByte(), 23.toByte(), 25.toByte(), 237.toByte()
        )

        fun normalizeKey(raw: String): String {
            return raw.uppercase(Locale.US).filter { it in 'A'..'Z' || it in '0'..'9' }
        }

        fun normalizeCode(raw: String): String = normalizeKey(raw)

        fun formatDeviceCode(raw: String): String {
            val clean = normalizeCode(raw)
            return if (clean.length <= 4) clean else "${clean.substring(0, 4)}-${clean.substring(4)}"
        }

        fun formatLicenseKey(raw: String): String {
            val clean = normalizeKey(raw)
            return buildString {
                clean.forEachIndexed { index, ch ->
                    if (index == 4 || index == 8) append('-')
                    append(ch)
                }
            }
        }

        fun computeAccountCodeHash(
            userId: String,
            rawDeviceCode: String,
            rawKey: String
        ): String {
            val cleanDevice = normalizeCode(rawDeviceCode)
            val cleanKey = normalizeKey(rawKey)
            return sha256Hex("$userId|$cleanDevice|$cleanKey")
        }

        fun getDeviceModelLabel(): String {
            val brand = Build.BRAND.orEmpty().trim()
            val model = Build.MODEL.orEmpty().trim()
            val label = when {
                brand.isEmpty() && model.isEmpty() -> "Android Device"
                model.startsWith(brand, ignoreCase = true) -> model
                else -> "$brand $model".trim()
            }
            return label.take(100)
        }

        fun durationDaysForPlan(plan: LicenseType): Long = when (plan) {
            LicenseType.ONE_MONTH -> 30L
            LicenseType.THREE_MONTHS -> 90L
            LicenseType.ONE_YEAR -> 365L
            LicenseType.LIFETIME, LicenseType.NONE -> 0L
        }

        fun previewExpiryMillisForPlan(
            plan: LicenseType,
            nowMillis: Long = System.currentTimeMillis()
        ): Long? {
            return when (plan) {
                LicenseType.LIFETIME, LicenseType.NONE -> null
                LicenseType.ONE_MONTH, LicenseType.THREE_MONTHS, LicenseType.ONE_YEAR ->
                    decodeExpiryMillis(computeDayOffsetForPlan(plan, nowMillis))
            }
        }

        fun previewQuarterlyExpiryMillis(nowMillis: Long = System.currentTimeMillis()): Long {
            return decodeExpiryMillis(computeDayOffsetForPlan(LicenseType.THREE_MONTHS, nowMillis))
        }

        fun formatExpiryDate(expiresAtMillis: Long): String {
            val formatter = SimpleDateFormat("dd/MM/yyyy", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            return formatter.format(Date(expiresAtMillis))
        }

        fun generateLicenseForDevice(
            rawDeviceCode: String,
            isLifetime: Boolean,
            nowMillis: Long = System.currentTimeMillis(),
            nonce: Int = secureRandom.nextInt(NONCE_SPACE)
        ): GenerateKeyResult {
            return generateLicenseForPlan(
                rawDeviceCode = rawDeviceCode,
                plan = if (isLifetime) LicenseType.LIFETIME else LicenseType.THREE_MONTHS,
                nowMillis = nowMillis,
                nonce = nonce
            )
        }

        fun generateLicenseForPlan(
            rawDeviceCode: String,
            plan: LicenseType,
            nowMillis: Long = System.currentTimeMillis(),
            nonce: Int = secureRandom.nextInt(NONCE_SPACE)
        ): GenerateKeyResult {
            val cleanDevice = normalizeCode(rawDeviceCode)
            if (cleanDevice.length != DEVICE_CODE_LENGTH || !isValidAlphabet(cleanDevice)) {
                return GenerateKeyResult.InvalidDeviceCode
            }

            val resolvedPlan = if (plan == LicenseType.NONE) LicenseType.ONE_MONTH else plan
            val expiryPayload = if (resolvedPlan == LicenseType.LIFETIME) {
                PAYLOAD_LIFETIME
            } else {
                computeDayOffsetForPlan(resolvedPlan, nowMillis)
            }
            val cleanNonce = nonce and NONCE_MASK
            val header24 = ((expiryPayload and EXPIRY_MASK) shl NONCE_BITS) or cleanNonce
            val tag36 = computeTag36(cleanDevice, expiryPayload, cleanNonce)
            val mask24 = computeHeaderMask24(cleanDevice, tag36)
            val maskedHeader24 = (header24 xor mask24) and 0xFFFFFF
            val packed60 = (maskedHeader24.toLong() shl 36) or (tag36 and TAG_MASK_36)
            val rawKey = encode60Bits(packed60)

            val expiresAt = if (resolvedPlan == LicenseType.LIFETIME) {
                null
            } else {
                decodeExpiryMillis(expiryPayload)
            }
            return GenerateKeyResult.Success(
                GeneratedLicense(
                    deviceCode = cleanDevice,
                    formattedDeviceCode = formatDeviceCode(cleanDevice),
                    key = rawKey,
                    formattedKey = formatLicenseKey(rawKey),
                    type = resolvedPlan,
                    expiresAtMillis = expiresAt
                )
            )
        }

        @SuppressLint("HardwareIds", "ApplySharedPref")
        private fun resolveDeviceCode(
            context: Context,
            prefs: android.content.SharedPreferences
        ): String {
            val androidId = runCatching {
                Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
            }.getOrNull()?.trim().orEmpty()

            val idValid = androidId.length >= 8 &&
                !androidId.equals(KNOWN_BAD_ANDROID_ID, ignoreCase = true) &&
                androidId.lowercase(Locale.US).toSet().size > 2

            val hwFingerprint = listOf(Build.BRAND, Build.MODEL, Build.HARDWARE)
                .joinToString("|") { it.orEmpty().trim().lowercase(Locale.US) }

            val rawSeed = if (idValid) {
                "${androidId.lowercase(Locale.US)}|$hwFingerprint"
            } else {
                prefs.getString(KEY_FALLBACK_SEED, null) ?: run {
                    val generated = "fb-${UUID.randomUUID()}|$hwFingerprint"
                    prefs.edit().putString(KEY_FALLBACK_SEED, generated).commit()
                    generated
                }
            }

            val digest = MessageDigest.getInstance("SHA-256")
                .digest("$DEVICE_SALT$rawSeed".toByteArray(Charsets.UTF_8))
            return encodeBits(digest, DEVICE_CODE_LENGTH)
        }

        private fun remainingSeconds(lockUntilMillis: Long, nowMillis: Long): Int {
            if (lockUntilMillis <= nowMillis) return 0
            return ceil((lockUntilMillis - nowMillis) / 1000.0).toInt().coerceAtLeast(1)
        }

        private fun isValidAlphabet(value: String): Boolean {
            return value.all { ALPHABET.indexOf(it) >= 0 }
        }

        private fun parseStoredLicenseType(raw: String): LicenseType = when (raw) {
            LicenseType.ONE_MONTH.name -> LicenseType.ONE_MONTH
            LicenseType.THREE_MONTHS.name, "QUARTERLY" -> LicenseType.THREE_MONTHS
            LicenseType.ONE_YEAR.name -> LicenseType.ONE_YEAR
            LicenseType.LIFETIME.name -> LicenseType.LIFETIME
            else -> LicenseType.NONE
        }

        private fun inferTimedPlanType(expiresAtMillis: Long, nowMillis: Long): LicenseType {
            val days = ((expiresAtMillis - nowMillis) / DAY_MILLIS).coerceAtLeast(0L)
            return when {
                days <= 45L -> LicenseType.ONE_MONTH
                days <= 180L -> LicenseType.THREE_MONTHS
                else -> LicenseType.ONE_YEAR
            }
        }

        private fun computeDayOffsetForPlan(plan: LicenseType, nowMillis: Long): Int {
            val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                timeInMillis = nowMillis
                when (plan) {
                    LicenseType.ONE_MONTH -> add(Calendar.MONTH, 1)
                    LicenseType.THREE_MONTHS -> add(Calendar.MONTH, 3)
                    LicenseType.ONE_YEAR -> add(Calendar.YEAR, 1)
                    LicenseType.LIFETIME, LicenseType.NONE -> Unit
                }
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val offset = ((utcCal.timeInMillis - EPOCH_UTC_MILLIS) / DAY_MILLIS).toInt()
            return offset.coerceIn(1, MAX_DAY_OFFSET)
        }

        private fun decodeExpiryMillis(dayOffset: Int): Long {
            return EPOCH_UTC_MILLIS + (dayOffset.toLong() + 1L) * DAY_MILLIS - 1L
        }

        private fun computeSigningKey(): ByteArray {
            val raw = ByteArray(KEY_DATA.size) { i ->
                (KEY_DATA[i].toInt() xor KEY_MASK[i].toInt()).toByte()
            }
            val digest = MessageDigest.getInstance("SHA-256")
            digest.update(SIGNING_DOMAIN.toByteArray(Charsets.UTF_8))
            digest.update(raw)
            return digest.digest()
        }

        private fun hmacSha256(message: String): ByteArray {
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(computeSigningKey(), "HmacSHA256"))
            return mac.doFinal(message.toByteArray(Charsets.UTF_8))
        }

        private fun computeTag36(deviceCode: String, expiryPayload: Int, nonce: Int): Long {
            val bytes = hmacSha256("BBV3|$deviceCode|$expiryPayload|$nonce")
            val b0 = (bytes[0].toInt() and 0xFF).toLong()
            val b1 = (bytes[1].toInt() and 0xFF).toLong()
            val b2 = (bytes[2].toInt() and 0xFF).toLong()
            val b3 = (bytes[3].toInt() and 0xFF).toLong()
            val b4 = (bytes[4].toInt() and 0xFF).toLong()
            return (b0 shl 28) or (b1 shl 20) or (b2 shl 12) or (b3 shl 4) or (b4 ushr 4)
        }

        private fun computeHeaderMask24(deviceCode: String, tag36: Long): Int {
            val bytes = hmacSha256("MASK3|$deviceCode|$tag36")
            return ((bytes[0].toInt() and 0xFF) shl 16) or
                ((bytes[1].toInt() and 0xFF) shl 8) or
                (bytes[2].toInt() and 0xFF)
        }

        private fun encode60Bits(value: Long): String {
            val chars = CharArray(KEY_LENGTH)
            for (i in 0 until KEY_LENGTH) {
                val shift = (KEY_LENGTH - 1 - i) * 5
                chars[i] = ALPHABET[((value ushr shift) and 0x1FL).toInt()]
            }
            return String(chars)
        }

        private fun decode60Bits(raw: String): Long? {
            if (raw.length != KEY_LENGTH) return null
            var value = 0L
            for (ch in raw) {
                val idx = ALPHABET.indexOf(ch)
                if (idx < 0) return null
                value = (value shl 5) or idx.toLong()
            }
            return value
        }

        private fun longToBytes(value: Long): ByteArray {
            return ByteArray(8) { i -> ((value ushr ((7 - i) * 8)) and 0xFFL).toByte() }
        }

        private fun encodeBits(bytes: ByteArray, charCount: Int): String {
            val sb = StringBuilder(charCount)
            var bitBuffer = 0L
            var bitsInBuffer = 0
            var byteIndex = 0
            while (sb.length < charCount) {
                if (bitsInBuffer < 5) {
                    bitBuffer = (bitBuffer shl 8) or (bytes[byteIndex++].toInt() and 0xFF).toLong()
                    bitsInBuffer += 8
                }
                bitsInBuffer -= 5
                val idx = ((bitBuffer shr bitsInBuffer) and 0x1FL).toInt()
                sb.append(ALPHABET[idx])
            }
            return sb.toString()
        }

        private fun sha256Hex(input: String): String {
            val bytes = MessageDigest.getInstance("SHA-256")
                .digest(input.toByteArray(Charsets.UTF_8))
            return bytes.joinToString("") { "%02x".format(Locale.US, it) }
        }
    }
}
