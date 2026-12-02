package com.thecorporatedeveloper.rentbillbook.core.security

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.thecorporatedeveloper.rentbillbook.ui.theme.ThemeDefaults
import com.thecorporatedeveloper.rentbillbook.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec

private val Context.securityDataStore: DataStore<Preferences> by preferencesDataStore(name = "rentbillbook_security")

data class SecurityPreferences(
    val hasPin: Boolean = false,
    val pinLength: Int = 4,
    val appLockEnabled: Boolean = true,
    val biometricEnabled: Boolean = false,
    val autoLockMinutes: Int = 1,
    val languageCode: String = "en",
    val notificationsEnabled: Boolean = true,
    val autoSyncEnabled: Boolean = true,
    val permissionsPromptCompleted: Boolean = false,
    val lastBackupEpochMs: Long = 0L,
    val deviceId: String = "",
    val failedAttempts: Int = 0,
    val lockoutUntilEpochMs: Long = 0L,
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val themePrimaryArgb: Long = ThemeDefaults.DEFAULT_PRIMARY_ARGB,
    val themeSecondaryArgb: Long = ThemeDefaults.DEFAULT_SECONDARY_ARGB,
    val themePresetId: String = ThemeDefaults.DEFAULT_PRESET_ID
)

/**
 * Android Keystore-backed device PIN manager.
 * - Never stores plaintext PIN on disk or in Firestore.
 * - Derives salted PBKDF2WithHmacSHA256 hash, then wraps the hash with an AndroidKeyStore AES-GCM key
 *   (with graceful fallback to salted PBKDF2 hash in JVM unit test environments without AndroidKeyStore).
 */
class PinSecurityManager(private val context: Context) {

    private object Keys {
        val PIN_SALT = stringPreferencesKey("pin_salt")
        val PIN_HASH_ENC = stringPreferencesKey("pin_hash_enc")
        val PIN_IV = stringPreferencesKey("pin_iv")
        val PIN_LENGTH = intPreferencesKey("pin_length")
        val APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        val BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
        val AUTO_LOCK_MINUTES = intPreferencesKey("auto_lock_minutes")
        val LANGUAGE_CODE = stringPreferencesKey("language_code")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val AUTO_SYNC_ENABLED = booleanPreferencesKey("auto_sync_enabled")
        val PERMISSIONS_PROMPT_COMPLETED = booleanPreferencesKey("permissions_prompt_completed")
        val LAST_BACKUP_MS = longPreferencesKey("last_backup_ms")
        val DEVICE_ID = stringPreferencesKey("device_id")
        val FAILED_ATTEMPTS = intPreferencesKey("failed_attempts")
        val LOCKOUT_UNTIL_MS = longPreferencesKey("lockout_until_ms")
        val PENDING_CLOUD_WIPE_LANDLORD = stringPreferencesKey("pending_cloud_wipe_landlord")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val THEME_PRIMARY_ARGB = longPreferencesKey("theme_primary_argb")
        val THEME_SECONDARY_ARGB = longPreferencesKey("theme_secondary_argb")
        val THEME_PRESET_ID = stringPreferencesKey("theme_preset_id")
    }

    companion object {
        private const val KEYSTORE_ALIAS = "rentbillbook_pin_master_key"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val PBKDF2_ITERATIONS = 65536
        const val MAX_FAILED_ATTEMPTS = 5
        const val LOCKOUT_DURATION_MS = 30_000L

        /**
         * Determines whether the app must re-lock when returning from background based on
         * the configured auto-lock timeout (0 = Immediate, >0 = minutes elapsed).
         */
        fun shouldAutoLock(
            lastBackgroundEpochMs: Long,
            nowEpochMs: Long,
            autoLockMinutes: Int
        ): Boolean {
            if (lastBackgroundEpochMs <= 0L) return false
            if (autoLockMinutes <= 0) return true
            val elapsedMs = (nowEpochMs - lastBackgroundEpochMs).coerceAtLeast(0L)
            return elapsedMs >= autoLockMinutes * 60_000L
        }
    }

    val preferencesFlow: Flow<SecurityPreferences> = context.securityDataStore.data.map { prefs ->
        val rawLength = prefs[Keys.PIN_LENGTH] ?: 4
        SecurityPreferences(
            hasPin = !prefs[Keys.PIN_HASH_ENC].isNullOrBlank(),
            pinLength = if (rawLength == 6) 6 else 4,
            appLockEnabled = prefs[Keys.APP_LOCK_ENABLED] ?: true,
            biometricEnabled = prefs[Keys.BIOMETRIC_ENABLED] ?: false,
            autoLockMinutes = prefs[Keys.AUTO_LOCK_MINUTES] ?: 1,
            languageCode = prefs[Keys.LANGUAGE_CODE] ?: "en",
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
            autoSyncEnabled = prefs[Keys.AUTO_SYNC_ENABLED] ?: true,
            permissionsPromptCompleted = prefs[Keys.PERMISSIONS_PROMPT_COMPLETED] ?: false,
            lastBackupEpochMs = prefs[Keys.LAST_BACKUP_MS] ?: 0L,
            deviceId = prefs[Keys.DEVICE_ID] ?: "",
            failedAttempts = prefs[Keys.FAILED_ATTEMPTS] ?: 0,
            lockoutUntilEpochMs = prefs[Keys.LOCKOUT_UNTIL_MS] ?: 0L,
            themeMode = ThemeMode.fromStorageKey(prefs[Keys.THEME_MODE]),
            themePrimaryArgb = prefs[Keys.THEME_PRIMARY_ARGB] ?: ThemeDefaults.DEFAULT_PRIMARY_ARGB,
            themeSecondaryArgb = prefs[Keys.THEME_SECONDARY_ARGB] ?: ThemeDefaults.DEFAULT_SECONDARY_ARGB,
            themePresetId = prefs[Keys.THEME_PRESET_ID] ?: ThemeDefaults.DEFAULT_PRESET_ID
        )
    }

    suspend fun getOrCreateDeviceId(): String {
        val current = context.securityDataStore.data.first()[Keys.DEVICE_ID]
        if (!current.isNullOrBlank()) return current
        val newId = "dev_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        context.securityDataStore.edit { it[Keys.DEVICE_ID] = newId }
        return newId
    }

    fun getDeviceName(): String {
        val manufacturer = Build.MANUFACTURER?.replaceFirstChar { it.uppercase() } ?: "Android"
        val model = Build.MODEL ?: "Device"
        return if (model.startsWith(manufacturer, ignoreCase = true)) model else "$manufacturer $model"
    }

    suspend fun hasPin(): Boolean {
        return !context.securityDataStore.data.first()[Keys.PIN_HASH_ENC].isNullOrBlank()
    }

    suspend fun savePin(pin: String) {
        require(pin.length == 4 || pin.length == 6) { "PIN must be 4 or 6 digits" }
        require(pin.all { it.isDigit() }) { "PIN must contain digits only" }
        val salt = ByteArray(16).apply { SecureRandom().nextBytes(this) }
        val derived = derivePinHash(pin, salt)
        val (cipherBytes, ivBytes) = encryptWithKeystore(derived)

        context.securityDataStore.edit { prefs ->
            prefs[Keys.PIN_SALT] = Base64.encodeToString(salt, Base64.NO_WRAP)
            prefs[Keys.PIN_HASH_ENC] = Base64.encodeToString(cipherBytes, Base64.NO_WRAP)
            if (ivBytes != null) {
                prefs[Keys.PIN_IV] = Base64.encodeToString(ivBytes, Base64.NO_WRAP)
            } else {
                prefs.remove(Keys.PIN_IV)
            }
            prefs[Keys.PIN_LENGTH] = pin.length
            prefs[Keys.APP_LOCK_ENABLED] = true
            prefs[Keys.FAILED_ATTEMPTS] = 0
            prefs[Keys.LOCKOUT_UNTIL_MS] = 0L
        }
    }

    sealed interface PinVerifyResult {
        data object Success : PinVerifyResult
        data class WrongPin(val remainingAttempts: Int) : PinVerifyResult
        data class LockedOut(val remainingSeconds: Long) : PinVerifyResult
        data object NoPinSet : PinVerifyResult
    }

    suspend fun verifyPin(pin: String, nowMs: Long = System.currentTimeMillis()): PinVerifyResult {
        val prefs = context.securityDataStore.data.first()
        val saltB64 = prefs[Keys.PIN_SALT] ?: return PinVerifyResult.NoPinSet
        val hashEncB64 = prefs[Keys.PIN_HASH_ENC] ?: return PinVerifyResult.NoPinSet
        val ivB64 = prefs[Keys.PIN_IV]

        val lockoutUntil = prefs[Keys.LOCKOUT_UNTIL_MS] ?: 0L
        if (lockoutUntil > nowMs) {
            return PinVerifyResult.LockedOut(((lockoutUntil - nowMs) / 1000L) + 1L)
        }

        val salt = Base64.decode(saltB64, Base64.NO_WRAP)
        val storedCipher = Base64.decode(hashEncB64, Base64.NO_WRAP)
        val storedHash = decryptWithKeystore(storedCipher, ivB64?.let { Base64.decode(it, Base64.NO_WRAP) })
        val candidateHash = derivePinHash(pin, salt)

        return if (MessageDigest.isEqual(storedHash, candidateHash)) {
            context.securityDataStore.edit {
                it[Keys.FAILED_ATTEMPTS] = 0
                it[Keys.LOCKOUT_UNTIL_MS] = 0L
            }
            PinVerifyResult.Success
        } else {
            val attempts = (prefs[Keys.FAILED_ATTEMPTS] ?: 0) + 1
            if (attempts >= MAX_FAILED_ATTEMPTS) {
                val until = nowMs + LOCKOUT_DURATION_MS
                context.securityDataStore.edit {
                    it[Keys.FAILED_ATTEMPTS] = 0
                    it[Keys.LOCKOUT_UNTIL_MS] = until
                }
                PinVerifyResult.LockedOut(LOCKOUT_DURATION_MS / 1000L)
            } else {
                context.securityDataStore.edit { it[Keys.FAILED_ATTEMPTS] = attempts }
                PinVerifyResult.WrongPin(MAX_FAILED_ATTEMPTS - attempts)
            }
        }
    }

    suspend fun clearPin() {
        context.securityDataStore.edit { prefs ->
            prefs.remove(Keys.PIN_SALT)
            prefs.remove(Keys.PIN_HASH_ENC)
            prefs.remove(Keys.PIN_IV)
            prefs.remove(Keys.PIN_LENGTH)
            prefs[Keys.FAILED_ATTEMPTS] = 0
            prefs[Keys.LOCKOUT_UNTIL_MS] = 0L
        }
    }

    suspend fun setAppLockEnabled(enabled: Boolean) {
        context.securityDataStore.edit { it[Keys.APP_LOCK_ENABLED] = enabled }
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        context.securityDataStore.edit { it[Keys.BIOMETRIC_ENABLED] = enabled }
    }

    suspend fun setAutoLockMinutes(minutes: Int) {
        context.securityDataStore.edit { it[Keys.AUTO_LOCK_MINUTES] = minutes }
    }

    suspend fun setLanguageCode(code: String) {
        context.securityDataStore.edit { it[Keys.LANGUAGE_CODE] = code }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.securityDataStore.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled }
    }

    suspend fun isAutoSyncEnabled(): Boolean {
        return context.securityDataStore.data.first()[Keys.AUTO_SYNC_ENABLED] ?: true
    }

    suspend fun setAutoSyncEnabled(enabled: Boolean) {
        context.securityDataStore.edit { it[Keys.AUTO_SYNC_ENABLED] = enabled }
    }

    suspend fun markPermissionsPromptCompleted() {
        context.securityDataStore.edit { it[Keys.PERMISSIONS_PROMPT_COMPLETED] = true }
    }

    suspend fun recordLastBackup(epochMs: Long) {
        context.securityDataStore.edit { it[Keys.LAST_BACKUP_MS] = epochMs }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.securityDataStore.edit { it[Keys.THEME_MODE] = mode.storageKey }
    }

    suspend fun saveThemeAppearance(
        mode: ThemeMode,
        primaryArgb: Long,
        secondaryArgb: Long,
        presetId: String
    ) {
        context.securityDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.storageKey
            prefs[Keys.THEME_PRIMARY_ARGB] = primaryArgb
            prefs[Keys.THEME_SECONDARY_ARGB] = secondaryArgb
            prefs[Keys.THEME_PRESET_ID] = presetId
        }
    }

    suspend fun resetThemeAppearance() {
        saveThemeAppearance(
            mode = ThemeMode.LIGHT,
            primaryArgb = ThemeDefaults.DEFAULT_PRIMARY_ARGB,
            secondaryArgb = ThemeDefaults.DEFAULT_SECONDARY_ARGB,
            presetId = ThemeDefaults.DEFAULT_PRESET_ID
        )
    }

    suspend fun getPendingCloudWipeLandlord(): String? {
        return context.securityDataStore.data.first()[Keys.PENDING_CLOUD_WIPE_LANDLORD]
            ?.takeIf { it.isNotBlank() }
    }

    suspend fun setPendingCloudWipeLandlord(landlordId: String?) {
        context.securityDataStore.edit { prefs ->
            if (landlordId.isNullOrBlank()) {
                prefs.remove(Keys.PENDING_CLOUD_WIPE_LANDLORD)
            } else {
                prefs[Keys.PENDING_CLOUD_WIPE_LANDLORD] = landlordId
            }
        }
    }

    private fun derivePinHash(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, PBKDF2_ITERATIONS, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return factory.generateSecret(spec).encoded
    }

    private fun getOrCreateKeystoreSecretKey(): SecretKey? {
        return try {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            (ks.getKey(KEYSTORE_ALIAS, null) as? SecretKey) ?: run {
                val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
                val spec = KeyGenParameterSpec.Builder(
                    KEYSTORE_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
                keyGen.init(spec)
                keyGen.generateKey()
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun encryptWithKeystore(plain: ByteArray): Pair<ByteArray, ByteArray?> {
        val key = getOrCreateKeystoreSecretKey() ?: return plain to null
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key)
            cipher.doFinal(plain) to cipher.iv
        } catch (_: Exception) {
            plain to null
        }
    }

    private fun decryptWithKeystore(stored: ByteArray, iv: ByteArray?): ByteArray {
        if (iv == null) return stored
        val key = getOrCreateKeystoreSecretKey() ?: return stored
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            cipher.doFinal(stored)
        } catch (_: Exception) {
            stored
        }
    }
}
