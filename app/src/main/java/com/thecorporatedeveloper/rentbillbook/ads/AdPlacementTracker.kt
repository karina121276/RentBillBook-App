package com.thecorporatedeveloper.rentbillbook.ads

import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Collections

enum class AdLaunchResult {
    LAUNCHED_CUSTOM_TAB,
    LAUNCHED_EXTERNAL_BROWSER,
    NO_BROWSER_APP,
    INVALID_CONFIGURATION,
    LAUNCH_FAILED
}

data class AdClickLogEntry(
    val placementId: String,
    val timestampMs: Long,
    val launchResult: AdLaunchResult
)

enum class AdFormatType {
    SDK,
    BANNER,
    NATIVE
}

enum class AdDiagnosticEventType {
    INMOBI_INIT_STARTED,
    INMOBI_INIT_SUCCESS,
    INMOBI_INIT_FAILED,
    BANNER_REQUEST_STARTED,
    BANNER_LOADED,
    BANNER_FAILED,
    BANNER_NO_FILL,
    NATIVE_REQUEST_STARTED,
    NATIVE_LOADED,
    NATIVE_FAILED,
    NATIVE_NO_FILL
}

data class AdLoadOutcomeEntry(
    val format: AdFormatType,
    val placementId: Long,
    val screenTag: String,
    val succeeded: Boolean,
    val detail: String,
    val timestampMs: Long,
    val eventType: AdDiagnosticEventType? = null,
    val errorCode: String? = null
)

data class AdDiagnosticLogEntry(
    val eventType: AdDiagnosticEventType,
    val format: AdFormatType,
    val placementId: String,
    val screenTag: String,
    val status: String,
    val errorCode: String? = null,
    val message: String,
    val timestampMs: Long
)

data class FormatRequestSnapshot(
    val status: String = "IDLE",
    val errorCode: String? = null,
    val message: String = "No requests yet",
    val placementId: Long? = null,
    val timestampMs: Long? = null
)

/**
 * Local privacy-safe ad placement and diagnostic logger.
 * Records ONLY placement ID, timestamp, format, status/error code, and technical result.
 * Strictly prohibits storing or transmitting any tenant, landlord, property, financial, or password PII.
 */
object AdPlacementTracker {
    private const val TAG = "RentBillBookAds"
    private const val MAX_LOG_ENTRIES = 200

    private val _clickLogs = MutableStateFlow<List<AdClickLogEntry>>(emptyList())
    val clickLogs: StateFlow<List<AdClickLogEntry>> = _clickLogs.asStateFlow()

    private val _adLoadLogs = MutableStateFlow<List<AdLoadOutcomeEntry>>(emptyList())
    val adLoadLogs: StateFlow<List<AdLoadOutcomeEntry>> = _adLoadLogs.asStateFlow()

    private val _diagnosticLogs = MutableStateFlow<List<AdDiagnosticLogEntry>>(emptyList())
    val diagnosticLogs: StateFlow<List<AdDiagnosticLogEntry>> = _diagnosticLogs.asStateFlow()

    private val _lastBannerSnapshot = MutableStateFlow(FormatRequestSnapshot())
    val lastBannerSnapshot: StateFlow<FormatRequestSnapshot> = _lastBannerSnapshot.asStateFlow()

    private val _lastNativeSnapshot = MutableStateFlow(FormatRequestSnapshot())
    val lastNativeSnapshot: StateFlow<FormatRequestSnapshot> = _lastNativeSnapshot.asStateFlow()

    private val _lastInitTimestampMs = MutableStateFlow<Long?>(null)
    val lastInitTimestampMs: StateFlow<Long?> = _lastInitTimestampMs.asStateFlow()

    private val lock = Any()

    fun recordAdsterraClick(
        placementId: String,
        launchResult: AdLaunchResult,
        timestampMs: Long = System.currentTimeMillis()
    ) {
        val safePlacement = placementId.take(64)
        synchronized(lock) {
            val updated = (_clickLogs.value + AdClickLogEntry(safePlacement, timestampMs, launchResult))
                .takeLast(MAX_LOG_ENTRIES)
            _clickLogs.value = Collections.unmodifiableList(updated)
        }
        runCatching {
            Log.i(TAG, "ADSTERRA_CLICK placement=$safePlacement result=${launchResult.name} ts=$timestampMs")
        }
    }

    fun recordInitEvent(
        eventType: AdDiagnosticEventType,
        status: String,
        message: String,
        errorCode: String? = null,
        timestampMs: Long = System.currentTimeMillis()
    ) {
        val entry = AdDiagnosticLogEntry(
            eventType = eventType,
            format = AdFormatType.SDK,
            placementId = "ACCOUNT",
            screenTag = "app_init",
            status = status,
            errorCode = errorCode?.take(48),
            message = message.take(180),
            timestampMs = timestampMs
        )
        synchronized(lock) {
            _lastInitTimestampMs.value = timestampMs
            val updated = (_diagnosticLogs.value + entry).takeLast(MAX_LOG_ENTRIES)
            _diagnosticLogs.value = Collections.unmodifiableList(updated)
        }
        logDiagnosticToLogcat(entry)
    }

    fun recordInMobiRequestStarted(
        format: AdFormatType,
        placementId: Long,
        screenTag: String,
        timestampMs: Long = System.currentTimeMillis()
    ) {
        val eventType = when (format) {
            AdFormatType.BANNER -> AdDiagnosticEventType.BANNER_REQUEST_STARTED
            AdFormatType.NATIVE -> AdDiagnosticEventType.NATIVE_REQUEST_STARTED
            AdFormatType.SDK -> AdDiagnosticEventType.INMOBI_INIT_STARTED
        }
        val entry = AdDiagnosticLogEntry(
            eventType = eventType,
            format = format,
            placementId = placementId.toString(),
            screenTag = screenTag.take(64),
            status = "REQUESTING",
            errorCode = null,
            message = "Ad request started",
            timestampMs = timestampMs
        )
        synchronized(lock) {
            val snapshot = FormatRequestSnapshot(
                status = "REQUESTING",
                errorCode = null,
                message = "Requesting placement $placementId ($screenTag)",
                placementId = placementId,
                timestampMs = timestampMs
            )
            if (format == AdFormatType.BANNER) {
                _lastBannerSnapshot.value = snapshot
            } else if (format == AdFormatType.NATIVE) {
                _lastNativeSnapshot.value = snapshot
            }
            val updated = (_diagnosticLogs.value + entry).takeLast(MAX_LOG_ENTRIES)
            _diagnosticLogs.value = Collections.unmodifiableList(updated)
        }
        logDiagnosticToLogcat(entry)
    }

    fun recordInMobiOutcome(
        format: AdFormatType,
        placementId: Long,
        screenTag: String,
        succeeded: Boolean,
        detail: String,
        timestampMs: Long = System.currentTimeMillis(),
        isNoFill: Boolean = false,
        errorCode: String? = null
    ) {
        val eventType = when (format) {
            AdFormatType.BANNER -> when {
                succeeded -> AdDiagnosticEventType.BANNER_LOADED
                isNoFill -> AdDiagnosticEventType.BANNER_NO_FILL
                else -> AdDiagnosticEventType.BANNER_FAILED
            }
            AdFormatType.NATIVE -> when {
                succeeded -> AdDiagnosticEventType.NATIVE_LOADED
                isNoFill -> AdDiagnosticEventType.NATIVE_NO_FILL
                else -> AdDiagnosticEventType.NATIVE_FAILED
            }
            AdFormatType.SDK -> if (succeeded) AdDiagnosticEventType.INMOBI_INIT_SUCCESS else AdDiagnosticEventType.INMOBI_INIT_FAILED
        }
        val statusText = when {
            succeeded -> "LOADED"
            isNoFill -> "NO_FILL"
            else -> "FAILED"
        }
        val outcome = AdLoadOutcomeEntry(
            format = format,
            placementId = placementId,
            screenTag = screenTag.take(64),
            succeeded = succeeded,
            detail = detail.take(160),
            timestampMs = timestampMs,
            eventType = eventType,
            errorCode = errorCode?.take(48)
        )
        val diagEntry = AdDiagnosticLogEntry(
            eventType = eventType,
            format = format,
            placementId = placementId.toString(),
            screenTag = screenTag.take(64),
            status = statusText,
            errorCode = errorCode?.take(48),
            message = detail.take(180),
            timestampMs = timestampMs
        )
        synchronized(lock) {
            val updatedOutcomes = (_adLoadLogs.value + outcome).takeLast(MAX_LOG_ENTRIES)
            _adLoadLogs.value = Collections.unmodifiableList(updatedOutcomes)

            val updatedDiagnostics = (_diagnosticLogs.value + diagEntry).takeLast(MAX_LOG_ENTRIES)
            _diagnosticLogs.value = Collections.unmodifiableList(updatedDiagnostics)

            val snapshot = FormatRequestSnapshot(
                status = statusText,
                errorCode = errorCode?.take(48),
                message = detail.take(160),
                placementId = placementId,
                timestampMs = timestampMs
            )
            if (format == AdFormatType.BANNER) {
                _lastBannerSnapshot.value = snapshot
            } else if (format == AdFormatType.NATIVE) {
                _lastNativeSnapshot.value = snapshot
            }
        }
        logDiagnosticToLogcat(diagEntry)
    }

    private fun logDiagnosticToLogcat(entry: AdDiagnosticLogEntry) {
        runCatching {
            val msg = buildString {
                append(entry.eventType.name)
                append(" placement=").append(entry.placementId)
                append(" screen=").append(entry.screenTag)
                append(" status=").append(entry.status)
                if (!entry.errorCode.isNullOrBlank()) {
                    append(" code=").append(entry.errorCode)
                }
                append(" msg=").append(entry.message)
                append(" ts=").append(entry.timestampMs)
            }
            if (entry.status == "FAILED" || entry.eventType == AdDiagnosticEventType.INMOBI_INIT_FAILED) {
                Log.w(TAG, msg)
            } else {
                Log.i(TAG, msg)
            }
        }
    }

    fun clearForTesting() {
        synchronized(lock) {
            _clickLogs.value = emptyList()
            _adLoadLogs.value = emptyList()
            _diagnosticLogs.value = emptyList()
            _lastBannerSnapshot.value = FormatRequestSnapshot()
            _lastNativeSnapshot.value = FormatRequestSnapshot()
            _lastInitTimestampMs.value = null
        }
    }
}
