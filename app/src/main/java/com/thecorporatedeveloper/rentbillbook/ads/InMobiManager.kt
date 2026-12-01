package com.thecorporatedeveloper.rentbillbook.ads

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.inmobi.sdk.InMobiSdk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.util.Locale

/**
 * Application-scoped manager for InMobi Kotlin SDK 11.5.1.
 * Ensures single UI-thread initialization using applicationContext (zero Activity leaks),
 * exposes explicit init states (NotInitialized, Initializing, Initialized, InitializationFailed),
 * enforces privacy/consent defaults with zero PII,
 * and never blocks app startup or offline RentBillBook workflows.
 */
object InMobiManager {
    private const val TAG = "InMobiManager"

    enum class InitState(val displayName: String) {
        NOT_STARTED("NotInitialized"),
        INITIALIZING("Initializing"),
        INITIALIZED("Initialized"),
        FAILED("InitializationFailed")
    }

    private val EEA_AND_UK_COUNTRIES = setOf(
        "AT", "BE", "BG", "HR", "CY", "CZ", "DK", "EE", "FI", "FR",
        "DE", "GR", "HU", "IE", "IT", "LV", "LT", "LU", "MT", "NL",
        "PL", "PT", "RO", "SK", "SI", "ES", "SE", "IS", "LI", "NO",
        "GB", "CH"
    )

    private val _initState = MutableStateFlow(InitState.NOT_STARTED)
    val initState: StateFlow<InitState> = _initState.asStateFlow()

    private val _initError = MutableStateFlow<String?>(null)
    val initError: StateFlow<String?> = _initError.asStateFlow()

    private val _consentGranted = MutableStateFlow<Boolean?>(null)
    val consentGranted: StateFlow<Boolean?> = _consentGranted.asStateFlow()

    private val initLock = Any()

    fun sdkVersion(): String = runCatching { InMobiSdk.getVersion() }.getOrElse { "11.5.1" }

    fun statusLabel(): String {
        val mode = if (InMobiAdConfig.isTestMode) "TEST_MODE" else "PRODUCTION"
        return "$mode • ${_initState.value.displayName}"
    }

    fun isNetworkAvailable(context: Context): Boolean {
        val cm = runCatching {
            context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        }.getOrNull() ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    /**
     * Builds a GDPR/privacy consent payload using official InMobi SDK constants.
     * In EEA/UK/CH regions, consent defaults to false unless explicitly granted by a CMP/user.
     */
    fun buildConsentJson(
        gdprApplies: Boolean = isEeaOrUkLocale(),
        consentAvailable: Boolean = !gdprApplies,
        iabTcfString: String? = null
    ): JSONObject = JSONObject().apply {
        put(InMobiSdk.IM_GDPR_CONSENT_GDPR_APPLIES, if (gdprApplies) "1" else "0")
        put(InMobiSdk.IM_GDPR_CONSENT_AVAILABLE, consentAvailable.toString())
        if (!iabTcfString.isNullOrBlank()) {
            put(InMobiSdk.IM_GDPR_CONSENT_IAB, iabTcfString)
        }
    }

    private fun isEeaOrUkLocale(): Boolean =
        Locale.getDefault().country.uppercase(Locale.US) in EEA_AND_UK_COUNTRIES

    /**
     * Initializes InMobi SDK once during Application startup on the Main (UI) thread.
     * Never throws or blocks startup if offline or WebView is unavailable (e.g. headless unit tests).
     */
    fun initialize(context: Context) {
        val appContext = context.applicationContext
        synchronized(initLock) {
            if (_initState.value == InitState.INITIALIZED || _initState.value == InitState.INITIALIZING) {
                return
            }
            if (runCatching { InMobiSdk.isSDKInitialized() }.getOrDefault(false)) {
                _initState.value = InitState.INITIALIZED
                _initError.value = null
                AdPlacementTracker.recordInitEvent(
                    eventType = AdDiagnosticEventType.INMOBI_INIT_SUCCESS,
                    status = InitState.INITIALIZED.displayName,
                    message = "InMobi SDK ${sdkVersion()} already initialized"
                )
                return
            }
            _initState.value = InitState.INITIALIZING
            _initError.value = null
            AdPlacementTracker.recordInitEvent(
                eventType = AdDiagnosticEventType.INMOBI_INIT_STARTED,
                status = InitState.INITIALIZING.displayName,
                message = "Starting InMobi SDK ${sdkVersion()} (${if (InMobiAdConfig.isTestMode) "DEBUG" else "RELEASE"})"
            )
        }

        val runInit = Runnable {
            try {
                // Suppress InMobi's internal Log.e location-permission prompt: RentBillBook
                // intentionally avoids location permissions under least-privilege Play policy,
                // while structured SDK init/load diagnostics are logged via AdPlacementTracker.
                InMobiSdk.setLogLevel(InMobiSdk.LogLevel.NONE)
                // RentBillBook is a general landlord business app (not child-directed)
                InMobiSdk.setIsAgeRestricted(false)

                val gdprApplies = isEeaOrUkLocale()
                val consentGiven = _consentGranted.value ?: !gdprApplies
                val consentJson = buildConsentJson(
                    gdprApplies = gdprApplies,
                    consentAvailable = consentGiven
                )

                InMobiSdk.init(
                    appContext,
                    InMobiAdConfig.ACCOUNT_ID,
                    consentJson,
                    object : com.inmobi.sdk.SdkInitializationListener {
                        override fun onInitializationComplete(error: Error?) {
                            if (error == null) {
                                _initState.value = InitState.INITIALIZED
                                _initError.value = null
                                val msg = "InMobi SDK ${sdkVersion()} initialized (${statusLabel()})"
                                Log.i(TAG, msg)
                                AdPlacementTracker.recordInitEvent(
                                    eventType = AdDiagnosticEventType.INMOBI_INIT_SUCCESS,
                                    status = InitState.INITIALIZED.displayName,
                                    message = msg
                                )
                            } else {
                                val errMsg = error.message ?: "InMobi initialization failed"
                                _initState.value = InitState.FAILED
                                _initError.value = errMsg
                                Log.w(TAG, "InMobi SDK init error: $errMsg")
                                AdPlacementTracker.recordInitEvent(
                                    eventType = AdDiagnosticEventType.INMOBI_INIT_FAILED,
                                    status = InitState.FAILED.displayName,
                                    errorCode = error.javaClass.simpleName,
                                    message = errMsg
                                )
                            }
                        }
                    }
                )
            } catch (t: Throwable) {
                val errMsg = t.message ?: t.javaClass.simpleName
                _initState.value = InitState.FAILED
                _initError.value = errMsg
                Log.w(TAG, "InMobi SDK initialization unavailable: $errMsg")
                AdPlacementTracker.recordInitEvent(
                    eventType = AdDiagnosticEventType.INMOBI_INIT_FAILED,
                    status = InitState.FAILED.displayName,
                    errorCode = t.javaClass.simpleName,
                    message = errMsg
                )
            }
        }

        if (Looper.myLooper() == Looper.getMainLooper()) {
            runInit.run()
        } else {
            Handler(Looper.getMainLooper()).post(runInit)
        }
    }

    /**
     * Explicit manual retry triggered from the hidden Ad Diagnostics developer screen
     * if initialization previously failed or hasn't started. Never runs in an infinite loop.
     */
    fun retryInitialization(context: Context) {
        synchronized(initLock) {
            if (_initState.value == InitState.INITIALIZING || _initState.value == InitState.INITIALIZED) {
                return
            }
            _initState.value = InitState.NOT_STARTED
            _initError.value = null
        }
        initialize(context)
    }

    /**
     * Updates runtime GDPR consent via InMobiSdk.updateGDPRConsent without sending any PII.
     */
    fun updatePrivacyConsent(
        consentGranted: Boolean,
        gdprApplies: Boolean = isEeaOrUkLocale(),
        iabTcfString: String? = null
    ) {
        _consentGranted.value = consentGranted
        val consentJson = buildConsentJson(
            gdprApplies = gdprApplies,
            consentAvailable = consentGranted,
            iabTcfString = iabTcfString
        )
        runCatching {
            InMobiSdk.updateGDPRConsent(consentJson)
        }.onFailure {
            Log.w(TAG, "Failed updating InMobi consent: ${it.message}")
        }
    }

    fun resetForTesting() {
        synchronized(initLock) {
            _initState.value = InitState.NOT_STARTED
            _initError.value = null
            _consentGranted.value = null
        }
    }
}
