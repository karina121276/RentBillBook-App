package com.thecorporatedeveloper.rentbillbook.core.security

import android.content.Context
import android.content.pm.PackageManager
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat

enum class BiometricAvailability {
    AVAILABLE,
    NOT_ENROLLED,
    NOT_SUPPORTED,
    TEMPORARILY_UNAVAILABLE
}

/**
 * Native Android BiometricPrompt helper that checks real device biometric hardware & enrollment
 * and prompts the user via the platform BiometricPrompt API (API 28+).
 */
object BiometricAuthHelper {

    /**
     * Optional test hooks for deterministic Robolectric/JVM testing without physical biometric hardware.
     */
    @Volatile
    var testAvailabilityOverride: BiometricAvailability? = null

    @Volatile
    var testAuthHandlerOverride: ((
        title: String,
        subtitle: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
        onCancelled: () -> Unit
    ) -> Unit)? = null

    fun checkAvailability(context: Context): BiometricAvailability {
        testAvailabilityOverride?.let { return it }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return BiometricAvailability.NOT_SUPPORTED
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val bm = context.getSystemService(BiometricManager::class.java)
                ?: return BiometricAvailability.NOT_SUPPORTED
            val status = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK)
            } else {
                @Suppress("DEPRECATION")
                bm.canAuthenticate()
            }
            return when (status) {
                BiometricManager.BIOMETRIC_SUCCESS -> BiometricAvailability.AVAILABLE
                BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> BiometricAvailability.NOT_ENROLLED
                BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> BiometricAvailability.TEMPORARILY_UNAVAILABLE
                else -> BiometricAvailability.NOT_SUPPORTED
            }
        }
        val pm = context.packageManager
        val hasHardware = pm.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT) ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && pm.hasSystemFeature(PackageManager.FEATURE_FACE))
        return if (hasHardware) BiometricAvailability.AVAILABLE else BiometricAvailability.NOT_SUPPORTED
    }

    fun authenticate(
        context: Context,
        title: String,
        subtitle: String,
        negativeButtonText: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
        onCancelled: () -> Unit = {}
    ) {
        testAuthHandlerOverride?.let { handler ->
            handler(title, subtitle, onSuccess, onError, onCancelled)
            return
        }
        val availability = checkAvailability(context)
        if (availability != BiometricAvailability.AVAILABLE) {
            onError(
                when (availability) {
                    BiometricAvailability.NOT_ENROLLED -> "No fingerprint or face enrolled in device settings."
                    BiometricAvailability.TEMPORARILY_UNAVAILABLE -> "Biometric hardware is temporarily unavailable."
                    else -> "Biometric authentication is not supported on this device."
                }
            )
            return
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            onError("Biometric authentication requires Android 9 or newer.")
            return
        }
        try {
            val executor = ContextCompat.getMainExecutor(context)
            val cancellationSignal = CancellationSignal()
            val promptBuilder = BiometricPrompt.Builder(context)
                .setTitle(title)
                .setSubtitle(subtitle)
                .setNegativeButton(negativeButtonText, executor) { _, _ ->
                    onCancelled()
                }
            val prompt = promptBuilder.build()
            prompt.authenticate(
                cancellationSignal,
                executor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                        onSuccess()
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                        if (errorCode == BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED ||
                            errorCode == BiometricPrompt.BIOMETRIC_ERROR_CANCELED
                        ) {
                            onCancelled()
                        } else {
                            onError(errString?.toString()?.ifBlank { "Biometric authentication failed." } ?: "Biometric authentication failed.")
                        }
                    }

                    override fun onAuthenticationFailed() {
                        // System prompt remains open and lets the user retry.
                    }
                }
            )
        } catch (e: Exception) {
            onError(e.message ?: "Unable to start biometric authentication.")
        }
    }
}
