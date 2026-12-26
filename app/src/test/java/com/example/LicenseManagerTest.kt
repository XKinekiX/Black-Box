package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.license.ActivationResult
import com.example.data.license.GenerateKeyResult
import com.example.data.license.LicenseManager
import com.example.data.license.LicenseType
import com.example.data.license.PinVerifyResult
import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LicenseManagerTest {

    private lateinit var context: Context
    private val deviceACode = "K7M29P4X"
    private val deviceBCode = "B3T84V5Z"
    private val generatorCode = "Q4W98R2N"

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        clearPrefs("test_license_a")
        clearPrefs("test_license_b")
        clearPrefs("test_license_gen")
        clearPrefs("blackbox_license_prefs")
    }

    private fun clearPrefs(name: String) {
        context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun utcMillis(year: Int, month: Int, day: Int, hour: Int = 12): Long {
        return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(year, month, day, hour, 0, 0)
        }.timeInMillis
    }

    @Test
    fun `repeated generations for the same device and day never repeat across full 1024 cycle`() {
        val generator = LicenseManager(context, "test_license_gen", generatorCode)
        val now = utcMillis(2026, Calendar.DECEMBER, 17)

        val quarterlyKeys = (1..1024).map {
            val res = generator.generateKeyForDevice(deviceACode, isLifetime = false, nowMillis = now)
            (res as GenerateKeyResult.Success).license.key
        }
        assertEquals(1024, quarterlyKeys.toSet().size)
        quarterlyKeys.forEach { assertEquals(12, it.length) }

        val lifetimeKeys = (1..200).map {
            val res = generator.generateKeyForDevice(deviceBCode, isLifetime = true, nowMillis = now)
            (res as GenerateKeyResult.Success).license.key
        }
        assertEquals(200, lifetimeKeys.toSet().size)
        assertNotEquals(lifetimeKeys[0].take(3), lifetimeKeys[1].take(3))
    }

    @Test
    fun `lifetime key activates only on target device, rejects reuse, and accepts a newly generated key`() {
        val generator = LicenseManager(context, "test_license_gen", generatorCode)
        val deviceA = LicenseManager(context, "test_license_a", deviceACode)
        val deviceB = LicenseManager(context, "test_license_b", deviceBCode)

        val license1 = (generator.generateKeyForDevice("k7m2-9p4x", isLifetime = true) as GenerateKeyResult.Success).license
        val license2 = (generator.generateKeyForDevice("k7m2-9p4x", isLifetime = true) as GenerateKeyResult.Success).license
        assertNotEquals(license1.key, license2.key)
        assertEquals(LicenseType.LIFETIME, license1.type)
        assertNull(license1.expiresAtMillis)
        assertEquals(12, license1.key.length)
        assertEquals("K7M2-9P4X", license1.formattedDeviceCode)

        // Device B cannot use Device A's key
        assertEquals(ActivationResult.InvalidKey, deviceB.activateKey(license1.formattedKey))
        assertFalse(deviceB.getStatus().isActivated)

        // Flipping any single character fails validation on Device A
        val tampered = buildString {
            append(license1.key)
            setCharAt(0, if (license1.key[0] == '2') '3' else '2')
        }
        assertEquals(ActivationResult.InvalidKey, deviceA.activateKey(tampered))

        // Device A activates cleanly with flexible formatting
        val result = deviceA.activateKey(license1.formattedKey.lowercase().replace("-", " "))
        assertTrue(result is ActivationResult.Success)
        assertEquals(LicenseType.LIFETIME, (result as ActivationResult.Success).type)
        assertNull(result.expiresAtMillis)

        val status = deviceA.getStatus()
        assertTrue(status.isActivated)
        assertEquals(LicenseType.LIFETIME, status.type)
        assertEquals("K7M2-9P4X", status.formattedDeviceCode)

        // Re-entering the exact same key on the same install returns AlreadyUsed
        assertEquals(ActivationResult.AlreadyUsed, deviceA.activateKey(license1.key))

        // A freshly generated second key for the same device is accepted
        assertTrue(deviceA.activateKey(license2.key) is ActivationResult.Success)
    }

    @Test
    fun `quarterly key expires after 3 months, resists rollback, and stays expired on reinstall`() {
        val start = utcMillis(2026, Calendar.JANUARY, 15)
        val generator = LicenseManager(context, "test_license_gen", generatorCode)
        val deviceA = LicenseManager(context, "test_license_a", deviceACode)

        val license = (generator.generateKeyForDevice(deviceACode, isLifetime = false, nowMillis = start)
            as GenerateKeyResult.Success).license
        assertEquals(LicenseType.THREE_MONTHS, license.type)
        assertEquals("15/04/2026", LicenseManager.formatExpiryDate(license.expiresAtMillis!!))

        // Same day key for Device B fails on Device A
        val licenseB = (generator.generateKeyForDevice(deviceBCode, isLifetime = false, nowMillis = start)
            as GenerateKeyResult.Success).license
        assertEquals(ActivationResult.InvalidKey, deviceA.activateKey(licenseB.key, start))

        // Activate on Device A
        assertTrue(deviceA.activateKey(license.key, start) is ActivationResult.Success)
        assertEquals(ActivationResult.AlreadyUsed, deviceA.activateKey(license.key, start + 1000L))

        // Still valid 60 days later
        val mid = utcMillis(2026, Calendar.MARCH, 16)
        val midStatus = deviceA.getStatus(mid)
        assertTrue(midStatus.isActivated)
        assertFalse(midStatus.isExpired)
        assertTrue((midStatus.daysRemaining ?: 0) in 29..32)

        // Expired the day after 15/04/2026 UTC
        val expired = utcMillis(2026, Calendar.APRIL, 16, hour = 1)
        val expiredStatus = deviceA.getStatus(expired)
        assertFalse(expiredStatus.isActivated)
        assertTrue(expiredStatus.isExpired)

        // Clock rollback does NOT revive an expired license
        val rollbackStatus = deviceA.getStatus(mid)
        assertFalse(rollbackStatus.isActivated)
        assertTrue(rollbackStatus.isExpired)

        // Fresh reinstall after expiry still rejects the old expired key
        clearPrefs("test_license_a")
        val reinstalledA = LicenseManager(context, "test_license_a", deviceACode)
        assertEquals(ActivationResult.KeyExpired, reinstalledA.activateKey(license.key, expired))
        assertFalse(reinstalledA.getStatus(expired).isActivated)

        // A newly generated 3-month key works immediately
        val renewal = (generator.generateKeyForDevice(deviceACode, isLifetime = false, nowMillis = expired)
            as GenerateKeyResult.Success).license
        assertTrue(reinstalledA.activateKey(renewal.key, expired) is ActivationResult.Success)
        assertTrue(reinstalledA.getStatus(expired).isActivated)
    }

    @Test
    fun `transferred prefs, malformed keys, and brute-force attempts are blocked`() {
        val generator = LicenseManager(context, "test_license_gen", generatorCode)
        val deviceA = LicenseManager(context, "test_license_a", deviceACode)
        val lifetime = (generator.generateKeyForDevice(deviceACode, isLifetime = true) as GenerateKeyResult.Success).license
        assertTrue(deviceA.activateKey(lifetime.key) is ActivationResult.Success)

        // Opening the exact same SharedPreferences on Device B fails device binding check
        val clonedOnB = LicenseManager(context, "test_license_a", deviceBCode)
        assertFalse(clonedOnB.getStatus().isActivated)

        val t0 = utcMillis(2026, Calendar.DECEMBER, 17)
        assertEquals(ActivationResult.InvalidFormat, clonedOnB.activateKey("ABC123", t0))
        assertEquals(GenerateKeyResult.InvalidDeviceCode, LicenseManager.generateLicenseForDevice("1234", true))
        assertEquals(GenerateKeyResult.InvalidDeviceCode, LicenseManager.generateLicenseForDevice("O0I1ABCD", true))

        // 5 invalid keys trigger a 30-second activation cooldown
        assertEquals(ActivationResult.InvalidKey, clonedOnB.activateKey("0000-1111-IIOO", t0 + 100L))
        assertEquals(ActivationResult.InvalidKey, clonedOnB.activateKey("MB6M-KM95-6CRL", t0 + 200L))
        assertEquals(ActivationResult.InvalidKey, clonedOnB.activateKey("AAAA-BBBB-CCCC", t0 + 300L))
        assertEquals(ActivationResult.InvalidKey, clonedOnB.activateKey("2222-3333-4444", t0 + 400L))
        assertEquals(ActivationResult.Locked(30), clonedOnB.activateKey("5555-6666-7777", t0 + 500L))
        assertTrue(clonedOnB.activateKey("8888-9999-AAAA", t0 + 10_000L) is ActivationResult.Locked)

        // Valid key succeeds after cooldown expires
        val validForB = (generator.generateKeyForDevice(deviceBCode, isLifetime = true) as GenerateKeyResult.Success).license
        assertTrue(clonedOnB.activateKey(validForB.key, t0 + 31_000L) is ActivationResult.Success)
    }

    @Test
    fun `owner pin verifies master code and enforces temporary lockout`() {
        val manager = LicenseManager(context, "test_license_a", deviceACode)
        val t0 = utcMillis(2026, Calendar.DECEMBER, 17)

        for (attempt in 1..4) {
            val res = manager.verifyOwnerPin("00000000", nowMillis = t0 + attempt * 100L)
            assertEquals(PinVerifyResult.Invalid(5 - attempt), res)
        }

        val locked = manager.verifyOwnerPin("99999999", nowMillis = t0 + 500L)
        assertEquals(PinVerifyResult.Locked(30), locked)
        assertTrue(manager.getPinLockRemainingSeconds(t0 + 10_500L) in 19..21)

        val masterPin = listOf("1973", "2846").joinToString("")
        assertTrue(manager.verifyOwnerPin(masterPin, nowMillis = t0 + 15_000L) is PinVerifyResult.Locked)

        assertEquals(PinVerifyResult.Success, manager.verifyOwnerPin(masterPin, nowMillis = t0 + 31_000L))
        assertEquals(0, manager.getPinLockRemainingSeconds(t0 + 31_000L))
    }

    @Test
    fun `one month and one year plans generate distinct keys and account code hash is deterministic`() {
        val start = utcMillis(2026, Calendar.JANUARY, 15)
        val generator = LicenseManager(context, "test_license_gen", generatorCode)
        val deviceA = LicenseManager(context, "test_license_a", deviceACode)

        val oneMonth = (generator.generateKeyForPlan(deviceACode, LicenseType.ONE_MONTH, nowMillis = start)
            as GenerateKeyResult.Success).license
        assertEquals(LicenseType.ONE_MONTH, oneMonth.type)
        assertEquals("15/02/2026", LicenseManager.formatExpiryDate(oneMonth.expiresAtMillis!!))
        assertEquals(30L, LicenseManager.durationDaysForPlan(LicenseType.ONE_MONTH))

        val oneYear = (generator.generateKeyForPlan(deviceACode, LicenseType.ONE_YEAR, nowMillis = start)
            as GenerateKeyResult.Success).license
        assertEquals(LicenseType.ONE_YEAR, oneYear.type)
        assertEquals("15/01/2027", LicenseManager.formatExpiryDate(oneYear.expiresAtMillis!!))
        assertEquals(365L, LicenseManager.durationDaysForPlan(LicenseType.ONE_YEAR))

        val actResult = deviceA.activateKey(oneMonth.key, start)
        assertTrue(actResult is ActivationResult.Success)
        assertEquals(LicenseType.ONE_MONTH, (actResult as ActivationResult.Success).type)

        val h1 = LicenseManager.computeAccountCodeHash("uid_123", "k7m2-9p4x", oneMonth.formattedKey)
        val h2 = LicenseManager.computeAccountCodeHash("uid_123", "K7M29P4X", oneMonth.key.lowercase())
        val hOtherUser = LicenseManager.computeAccountCodeHash("uid_999", "K7M29P4X", oneMonth.key)
        assertEquals(64, h1.length)
        assertEquals(h1, h2)
        assertNotEquals(h1, hOtherUser)
    }
}
