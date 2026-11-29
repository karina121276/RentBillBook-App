package com.thecorporatedeveloper.rentbillbook.core.common

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class MeterOcrResult(
    val suggestedReading: Long?,
    val rawText: String,
    val candidates: List<Long>
)

data class ResolvedMediaMetadata(
    val fileName: String,
    val fileSizeBytes: Long,
    val mimeType: String
)

object MediaHelper {

    fun createCameraCaptureUri(context: Context, prefix: String): Uri {
        val photosDir = File(context.filesDir, "photos").apply { mkdirs() }
        val file = File(photosDir, "${prefix}_${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    fun resolveUriMetadata(context: Context, uri: Uri): ResolvedMediaMetadata {
        var fileName = uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { null }
            ?: "attachment_${System.currentTimeMillis()}"
        var fileSize = 0L
        val mimeType = context.contentResolver.getType(uri)
            ?: when {
                fileName.endsWith(".pdf", ignoreCase = true) -> "application/pdf"
                fileName.endsWith(".png", ignoreCase = true) -> "image/png"
                else -> "image/jpeg"
            }

        runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) {
                        val queriedName = cursor.getString(nameIdx)
                        if (!queriedName.isNullOrBlank()) fileName = queriedName
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        fileSize = cursor.getLong(sizeIdx)
                    }
                }
            }
        }

        if (fileSize <= 0L && uri.scheme == "file" && uri.path != null) {
            fileSize = File(uri.path!!).length()
        }
        if (fileSize <= 0L) {
            runCatching {
                context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                    if (afd.length > 0L) fileSize = afd.length
                }
            }
        }
        return ResolvedMediaMetadata(
            fileName = fileName,
            fileSizeBytes = maxOf(0L, fileSize),
            mimeType = mimeType
        )
    }

    /**
     * Copies a picked image URI (e.g. from zero-permission Android Photo Picker) into app-private
     * filesDir/photos storage so it remains readable across restarts without storage permissions.
     */
    fun copyImageUriToAppStorage(context: Context, uri: Uri, prefix: String): String? {
        return runCatching {
            val photosDir = File(context.filesDir, "photos").apply { mkdirs() }
            val ext = when (context.contentResolver.getType(uri)?.lowercase()) {
                "image/png" -> "png"
                "image/webp" -> "webp"
                else -> "jpg"
            }
            val destFile = File(photosDir, "${prefix}_${System.currentTimeMillis()}.$ext")
            context.contentResolver.openInputStream(uri)?.use { input ->
                destFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: return null
            if (destFile.length() > 0L) destFile.absolutePath else null
        }.getOrNull()
    }
}

class CameraCaptureController(
    private val launchFlow: () -> Unit
) {
    fun capture() = launchFlow()
}

@Composable
fun rememberCameraCaptureController(
    prefix: String,
    onCaptured: (Uri) -> Unit,
    onPermissionDenied: () -> Unit
): CameraCaptureController {
    val context = LocalContext.current
    val onCapturedLatest by rememberUpdatedState(onCaptured)
    val onDeniedLatest by rememberUpdatedState(onPermissionDenied)
    var pendingCaptureUri by remember { mutableStateOf<Uri?>(null) }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCaptureUri
        pendingCaptureUri = null
        if (success && uri != null) {
            onCapturedLatest(uri)
        }
    }

    fun startCapture() {
        val targetUri = MediaHelper.createCameraCaptureUri(context, prefix)
        pendingCaptureUri = targetUri
        takePictureLauncher.launch(targetUri)
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startCapture()
        } else {
            onDeniedLatest()
        }
    }

    return remember(context, prefix) {
        CameraCaptureController {
            val hasCameraPermission = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
            if (hasCameraPermission) {
                startCapture()
            } else {
                permissionLauncher.launch(Manifest.permission.CAMERA)
            }
        }
    }
}

object MeterOcrExtractor {

    /**
     * Test hook allowing Robolectric/unit tests to simulate deterministic OCR output
     * without requiring Google Play Services ML Kit binaries on the JVM.
     */
    var testExtractorOverride: (suspend (Context, Uri, Long?) -> MeterOcrResult)? = null

    suspend fun extractFromUri(
        context: Context,
        imageUri: Uri,
        previousReading: Long? = null
    ): Result<MeterOcrResult> {
        val override = testExtractorOverride
        if (override != null) {
            return runCatching { override(context, imageUri, previousReading) }
        }
        return runCatching {
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            try {
                val inputImage = withContext(Dispatchers.IO) {
                    InputImage.fromFilePath(context, imageUri)
                }
                val visionText = suspendCancellableCoroutine { cont ->
                    recognizer.process(inputImage)
                        .addOnSuccessListener { result ->
                            if (cont.isActive) cont.resume(result)
                        }
                        .addOnFailureListener { exc ->
                            if (cont.isActive) cont.resumeWithException(exc)
                        }
                }
                parseMeterReadingFromText(visionText.text, previousReading)
            } finally {
                recognizer.close()
            }
        }
    }

    /**
     * Parses recognized OCR text from electric meters into candidate integer kWh values.
     * Filters out electrical ratings (e.g. 230V, 50Hz), dates, and oversized serial numbers,
     * and ranks candidates near kWh keywords and >= previousReading.
     */
    fun parseMeterReadingFromText(
        rawText: String,
        previousReading: Long? = null
    ): MeterOcrResult {
        if (rawText.isBlank()) {
            return MeterOcrResult(suggestedReading = null, rawText = "", candidates = emptyList())
        }

        // Strip common non-reading date tokens like 27/11/2026 or 2026-11-27
        val sanitized = rawText
            .replace(Regex("\\b\\d{4}[-/]\\d{1,2}[-/]\\d{1,2}\\b"), " ")
            .replace(Regex("\\b\\d{1,2}[-/]\\d{1,2}[-/]\\d{2,4}\\b"), " ")
            .replace(Regex("\\b\\d+\\s*(v|hz|amp|a|kva|kw)\\b", RegexOption.IGNORE_CASE), " ")

        val lines = sanitized.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val scored = mutableListOf<Pair<Long, Int>>()
        val numberRegex = Regex("(?<!\\d)(\\d{1,7})(?:\\.\\d+)?(?!\\d)")

        for (line in lines) {
            val lower = line.lowercase()
            val hasMeterKeyword = lower.contains("kwh") ||
                lower.contains("reading") ||
                lower.contains("unit") ||
                lower.contains("import") ||
                lower.contains("total") ||
                lower.contains("cum")

            for (match in numberRegex.findAll(line)) {
                val value = match.groupValues[1].toLongOrNull() ?: continue
                if (value < 0L || value > 9_999_999L) continue
                var score = 0
                if (hasMeterKeyword) score += 40
                if (value in 10L..999_999L) score += 15
                if (previousReading != null) {
                    if (value >= previousReading) {
                        score += 50
                        val delta = value - previousReading
                        if (delta in 1L..25_000L) score += 25
                    } else if (value < previousReading) {
                        score -= 30
                    }
                }
                scored.add(value to score)
            }
        }

        val uniqueRanked = scored
            .groupBy { it.first }
            .map { (num, entries) -> num to entries.maxOf { it.second } }
            .sortedWith(compareByDescending<Pair<Long, Int>> { it.second }.thenByDescending { it.first })
            .map { it.first }

        return MeterOcrResult(
            suggestedReading = uniqueRanked.firstOrNull(),
            rawText = rawText.trim(),
            candidates = uniqueRanked.take(5)
        )
    }
}
