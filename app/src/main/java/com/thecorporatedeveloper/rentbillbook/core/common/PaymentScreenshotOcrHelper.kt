package com.thecorporatedeveloper.rentbillbook.core.common

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.content.IntentCompat
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.thecorporatedeveloper.rentbillbook.core.database.DocumentEntity
import com.thecorporatedeveloper.rentbillbook.core.database.PaymentEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

enum class OcrConfidence {
    HIGH, MEDIUM, LOW, NONE
}

data class SharedPaymentImage(
    val localFilePath: String,
    val fileName: String,
    val mimeType: String,
    val fileSizeBytes: Long,
    val sha256Fingerprint: String
)

data class SharedPaymentIntake(
    val images: List<SharedPaymentImage>,
    val skippedCount: Int = 0,
    val errorMessage: String? = null,
    val receivedAtMs: Long = System.currentTimeMillis()
)

data class PaymentOcrResult(
    val amountPaise: Long?,
    val amountConfidence: OcrConfidence,
    val paymentDateIso: String?,
    val dateConfidence: OcrConfidence,
    val transactionReference: String?,
    val referenceConfidence: OcrConfidence,
    val paymentMethod: String?,
    val methodConfidence: OcrConfidence,
    val detectedApp: String?,
    val payerInfo: String?,
    val payeeInfo: String?,
    val upiIds: List<String>,
    val rawText: String,
    val missingFields: List<String>,
    val warnings: List<String>
) {
    val hasAnyExtractedField: Boolean
        get() = amountPaise != null ||
            !paymentDateIso.isNullOrBlank() ||
            !transactionReference.isNullOrBlank() ||
            !paymentMethod.isNullOrBlank()
}

data class DuplicatePaymentMatch(
    val existingPayment: PaymentEntity,
    val reason: String,
    val matchStrength: String // "STRONG" or "MODERATE"
)

/**
 * Handles Android ACTION_SEND and ACTION_SEND_MULTIPLE share intents for payment screenshots.
 * Safely copies temporary content:// URIs into app-private storage (filesDir/photos) with
 * MIME/magic-byte validation, 10 MB size enforcement, and SHA-256 fingerprinting.
 */
object SharedPaymentIntentHandler {

    private const val MAX_SHARED_IMAGE_BYTES = 10L * 1024L * 1024L
    private const val MAX_SHARED_IMAGES = 5

    private val SUPPORTED_MIME_TYPES = setOf(
        "image/jpeg",
        "image/jpg",
        "image/png",
        "image/webp"
    )

    fun isPaymentShareIntent(intent: Intent?): Boolean {
        val action = intent?.action ?: return false
        return action == Intent.ACTION_SEND || action == Intent.ACTION_SEND_MULTIPLE
    }

    fun clearSharedIntent(intent: Intent?) {
        if (intent == null) return
        if (isPaymentShareIntent(intent)) {
            intent.action = null
            intent.removeExtra(Intent.EXTRA_STREAM)
            intent.clipData = null
        }
    }

    fun extractUrisFromIntent(intent: Intent?): List<Uri> {
        if (!isPaymentShareIntent(intent) || intent == null) return emptyList()
        val uris = LinkedHashSet<Uri>()

        when (intent.action) {
            Intent.ACTION_SEND -> {
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.let {
                    uris.add(it)
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                    ?.filterNotNull()
                    ?.forEach { uris.add(it) }
            }
        }

        intent.clipData?.let { clip ->
            for (i in 0 until clip.itemCount) {
                clip.getItemAt(i)?.uri?.let { uris.add(it) }
            }
        }
        return uris.toList()
    }

    /**
     * Must be invoked while the receiving Activity holds temporary URI read permissions.
     * Persists valid shared image(s) into app-private storage and computes SHA-256 hashes.
     */
    fun extractAndPersistSharedImages(context: Context, intent: Intent?): SharedPaymentIntake? {
        if (!isPaymentShareIntent(intent) || intent == null) return null

        val rawUris = extractUrisFromIntent(intent)
        if (rawUris.isEmpty()) {
            return SharedPaymentIntake(
                images = emptyList(),
                errorMessage = "No supported payment screenshot was attached."
            )
        }

        val accepted = mutableListOf<SharedPaymentImage>()
        var skipped = 0
        var lastError: String? = null
        val photosDir = File(context.filesDir, "photos").apply { mkdirs() }

        for ((idx, uri) in rawUris.take(MAX_SHARED_IMAGES).withIndex()) {
            val scheme = uri.scheme?.lowercase(Locale.US)
            if (scheme != "content" && scheme != "file") {
                skipped++
                lastError = "Unsupported file source."
                continue
            }

            val resolvedMeta = MediaHelper.resolveUriMetadata(context, uri)
            val intentMime = intent.type?.lowercase(Locale.US)
            val declaredMime = resolvedMeta.mimeType.lowercase(Locale.US)
            val mimeLooksImage = declaredMime in SUPPORTED_MIME_TYPES ||
                declaredMime.startsWith("image/") ||
                (intentMime != null && (intentMime in SUPPORTED_MIME_TYPES || intentMime == "image/*"))

            if (!mimeLooksImage) {
                skipped++
                lastError = "Only image screenshots (JPEG, PNG, WebP) are supported."
                continue
            }

            val copied = copyAndValidateSharedImage(
                context = context,
                uri = uri,
                destDir = photosDir,
                index = idx,
                originalFileName = resolvedMeta.fileName,
                declaredMime = declaredMime
            )
            if (copied.isSuccess) {
                accepted.add(copied.getOrThrow())
            } else {
                skipped++
                lastError = copied.exceptionOrNull()?.message ?: "Could not read shared screenshot."
            }
        }

        if (rawUris.size > MAX_SHARED_IMAGES) {
            skipped += (rawUris.size - MAX_SHARED_IMAGES)
        }

        return SharedPaymentIntake(
            images = accepted,
            skippedCount = skipped,
            errorMessage = if (accepted.isEmpty()) {
                lastError ?: "Could not read the shared image. Please share a valid JPEG, PNG, or WebP screenshot."
            } else {
                null
            }
        )
    }

    private fun copyAndValidateSharedImage(
        context: Context,
        uri: Uri,
        destDir: File,
        index: Int,
        originalFileName: String,
        declaredMime: String
    ): Result<SharedPaymentImage> {
        var tempFile: File? = null
        return try {
            val inputStream = context.contentResolver.openInputStream(uri)
                ?: return Result.failure(IllegalArgumentException("Unable to open shared image."))

            val timestamp = System.currentTimeMillis()
            tempFile = File(destDir, "payment_share_tmp_${timestamp}_$index.bin")
            val digest = MessageDigest.getInstance("SHA-256")
            var totalBytes = 0L
            val headerBytes = ByteArray(16)
            var headerRead = 0

            inputStream.use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(8192)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        totalBytes += read
                        if (totalBytes > MAX_SHARED_IMAGE_BYTES) {
                            tempFile.delete()
                            return Result.failure(IllegalArgumentException("Shared screenshot exceeds 10 MB limit."))
                        }
                        if (headerRead < headerBytes.size) {
                            val toCopy = minOf(read, headerBytes.size - headerRead)
                            System.arraycopy(buffer, 0, headerBytes, headerRead, toCopy)
                            headerRead += toCopy
                        }
                        digest.update(buffer, 0, read)
                        output.write(buffer, 0, read)
                    }
                }
            }

            if (totalBytes <= 0L) {
                tempFile.delete()
                return Result.failure(IllegalArgumentException("Shared image file is empty."))
            }

            val detectedMime = detectImageMimeFromHeader(headerBytes, headerRead)
                ?: run {
                    // Fallback check via BitmapFactory bounds decoding
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(tempFile.absolutePath, opts)
                    val bmMime = opts.outMimeType?.lowercase(Locale.US)
                    if (opts.outWidth > 0 && opts.outHeight > 0 && bmMime != null && bmMime.startsWith("image/")) {
                        bmMime
                    } else null
                }

            if (detectedMime == null) {
                tempFile.delete()
                return Result.failure(IllegalArgumentException("File is not a valid image screenshot."))
            }

            val finalMime = if (detectedMime in SUPPORTED_MIME_TYPES) detectedMime else {
                if (declaredMime in SUPPORTED_MIME_TYPES) declaredMime else "image/jpeg"
            }
            val ext = when (finalMime) {
                "image/png" -> "png"
                "image/webp" -> "webp"
                else -> "jpg"
            }
            val finalFile = File(destDir, "payment_screenshot_${timestamp}_$index.$ext")
            if (!tempFile.renameTo(finalFile)) {
                tempFile.copyTo(finalFile, overwrite = true)
                tempFile.delete()
            }
            val sha256Hex = digest.digest().joinToString("") { "%02x".format(it) }
            val cleanDisplayName = originalFileName
                .substringAfterLast('/')
                .ifBlank { finalFile.name }
                .let { name -> if (name.contains('.')) name else "$name.$ext" }

            Result.success(
                SharedPaymentImage(
                    localFilePath = finalFile.absolutePath,
                    fileName = cleanDisplayName,
                    mimeType = finalMime,
                    fileSizeBytes = totalBytes,
                    sha256Fingerprint = sha256Hex
                )
            )
        } catch (se: SecurityException) {
            tempFile?.delete()
            Result.failure(IllegalArgumentException("Permission to read the shared screenshot expired. Please share again.", se))
        } catch (e: Exception) {
            tempFile?.delete()
            Result.failure(e)
        }
    }

    internal fun detectImageMimeFromHeader(bytes: ByteArray, length: Int): String? {
        if (length >= 3 &&
            (bytes[0].toInt() and 0xFF) == 0xFF &&
            (bytes[1].toInt() and 0xFF) == 0xD8 &&
            (bytes[2].toInt() and 0xFF) == 0xFF
        ) {
            return "image/jpeg"
        }
        if (length >= 8 &&
            (bytes[0].toInt() and 0xFF) == 0x89 &&
            bytes[1].toInt() == 0x50 &&
            bytes[2].toInt() == 0x4E &&
            bytes[3].toInt() == 0x47
        ) {
            return "image/png"
        }
        if (length >= 12 &&
            bytes[0].toInt() == 'R'.code &&
            bytes[1].toInt() == 'I'.code &&
            bytes[2].toInt() == 'F'.code &&
            bytes[3].toInt() == 'F'.code &&
            bytes[8].toInt() == 'W'.code &&
            bytes[9].toInt() == 'E'.code &&
            bytes[10].toInt() == 'B'.code &&
            bytes[11].toInt() == 'P'.code
        ) {
            return "image/webp"
        }
        return null
    }

    fun computeSha256ForLocalFile(localUriOrPath: String?): String? {
        if (localUriOrPath.isNullOrBlank()) return null
        val path = when {
            localUriOrPath.startsWith("file://") -> Uri.parse(localUriOrPath).path
            localUriOrPath.startsWith("/") -> localUriOrPath
            else -> null
        } ?: return null
        val file = File(path)
        if (!file.exists() || !file.isFile || file.length() <= 0L) return null
        return runCatching {
            val digest = MessageDigest.getInstance("SHA-256")
            FileInputStream(file).use { input ->
                val buf = ByteArray(8192)
                while (true) {
                    val r = input.read(buf)
                    if (r <= 0) break
                    digest.update(buf, 0, r)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        }.getOrNull()
    }
}

/**
 * Confidence-aware on-device OCR extractor for Indian UPI and Bank Transfer payment screenshots
 * (Google Pay, PhonePe, Paytm, BHIM/other UPI apps, IMPS/NEFT/RTGS bank confirmations).
 */
object PaymentScreenshotOcrExtractor {

    /**
     * Test hook allowing deterministic JVM/Robolectric testing without requiring Play Services ML Kit binaries.
     */
    var testExtractorOverride: (suspend (Context, Uri) -> PaymentOcrResult)? = null

    suspend fun extractFromFile(context: Context, filePath: String): Result<PaymentOcrResult> {
        val file = File(filePath)
        if (!file.exists() || file.length() <= 0L) {
            return Result.failure(IllegalArgumentException("Screenshot file is missing or unreadable."))
        }
        return extractFromUri(context, Uri.fromFile(file))
    }

    suspend fun extractFromUri(context: Context, imageUri: Uri): Result<PaymentOcrResult> {
        val override = testExtractorOverride
        if (override != null) {
            return runCatching { override(context, imageUri) }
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
                parsePaymentText(visionText.text)
            } finally {
                recognizer.close()
            }
        }
    }

    /**
     * Parses raw OCR text from Google Pay, PhonePe, Paytm, BHIM/UPI, and bank transfer screenshots.
     * Uses confidence scoring so uncertain values are never silently guessed.
     */
    fun parsePaymentText(rawText: String): PaymentOcrResult {
        val trimmed = rawText.trim()
        if (trimmed.isBlank()) {
            return PaymentOcrResult(
                amountPaise = null,
                amountConfidence = OcrConfidence.NONE,
                paymentDateIso = null,
                dateConfidence = OcrConfidence.NONE,
                transactionReference = null,
                referenceConfidence = OcrConfidence.NONE,
                paymentMethod = null,
                methodConfidence = OcrConfidence.NONE,
                detectedApp = null,
                payerInfo = null,
                payeeInfo = null,
                upiIds = emptyList(),
                rawText = "",
                missingFields = listOf("Payment Amount", "Payment Date", "Transaction Reference / UTR", "Payment Method"),
                warnings = listOf("No readable text found in the screenshot. Please enter payment details manually.")
            )
        }

        val lines = trimmed.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val lowerAll = trimmed.lowercase(Locale.US)

        val (detectedApp, paymentMethod, methodConfidence) = detectAppAndMethod(lowerAll)
        val (amountPaise, amountConfidence) = extractAmount(lines)
        val (dateIso, dateConfidence) = extractDate(lines)
        val (utr, refConfidence) = extractTransactionReference(lines)
        val upiIds = extractUpiIds(trimmed)
        val (payerInfo, payeeInfo) = extractPayerAndPayee(lines)

        val missing = mutableListOf<String>()
        if (amountPaise == null) missing.add("Payment Amount")
        if (dateIso == null) missing.add("Payment Date")
        if (utr == null) missing.add("Transaction Reference / UTR")
        if (paymentMethod == null) missing.add("Payment Method")

        val warnings = mutableListOf<String>()
        if (amountConfidence == OcrConfidence.LOW) {
            warnings.add("Extracted amount has low confidence — please double-check against the screenshot.")
        }
        if (dateConfidence == OcrConfidence.LOW) {
            warnings.add("Extracted date has low confidence — please verify.")
        }
        if (lowerAll.contains("failed") || lowerAll.contains("declined") || lowerAll.contains("pending")) {
            warnings.add("Screenshot mentions a failed or pending transaction status — confirm funds were received.")
        }

        return PaymentOcrResult(
            amountPaise = amountPaise,
            amountConfidence = amountConfidence,
            paymentDateIso = dateIso,
            dateConfidence = dateConfidence,
            transactionReference = utr,
            referenceConfidence = refConfidence,
            paymentMethod = paymentMethod,
            methodConfidence = methodConfidence,
            detectedApp = detectedApp,
            payerInfo = payerInfo,
            payeeInfo = payeeInfo,
            upiIds = upiIds,
            rawText = trimmed,
            missingFields = missing,
            warnings = warnings
        )
    }

    private fun detectAppAndMethod(lowerAll: String): Triple<String?, String?, OcrConfidence> {
        val hasUpiHandle = Regex("[a-z0-9._-]+@(ok[a-z]+|ybl|ibl|axl|paytm|upi|sbi|hdfcbank|icici|axisbank|kotak|apl|fbl|jupiteraxis)").containsMatchIn(lowerAll)
        return when {
            lowerAll.contains("google pay") || lowerAll.contains("gpay") || lowerAll.contains("google transaction id") ->
                Triple("Google Pay", "UPI", OcrConfidence.HIGH)
            lowerAll.contains("phonepe") || (lowerAll.contains("transaction successful") && lowerAll.contains("utr")) ->
                Triple("PhonePe", "UPI", OcrConfidence.HIGH)
            lowerAll.contains("paytm") ->
                Triple("Paytm", "UPI", OcrConfidence.HIGH)
            lowerAll.contains("bhim") ->
                Triple("BHIM UPI", "UPI", OcrConfidence.HIGH)
            lowerAll.contains("amazon pay") ->
                Triple("Amazon Pay UPI", "UPI", OcrConfidence.HIGH)
            lowerAll.contains("upi") || hasUpiHandle ->
                Triple("UPI App", "UPI", OcrConfidence.HIGH)
            lowerAll.contains("imps") || lowerAll.contains("neft") || lowerAll.contains("rtgs") ||
                lowerAll.contains("fund transfer") || lowerAll.contains("bank transfer") ||
                (lowerAll.contains("ifsc") && lowerAll.contains("account")) ->
                Triple("Bank Transfer", "BANK_TRANSFER", OcrConfidence.HIGH)
            else ->
                Triple(null, null, OcrConfidence.NONE)
        }
    }

    private fun extractAmount(lines: List<String>): Pair<Long?, OcrConfidence> {
        // Explicit currency prefix: ₹4,500.00 | Rs. 4,500 | INR 4500 | ₹ 4,920
        val currencyRegex = Regex(
            "(?:₹|rs\\.?|inr)\\s*([0-9]{1,3}(?:,[0-9]{2,3})*(?:\\.[0-9]{1,2})?|[0-9]{1,7}(?:\\.[0-9]{1,2})?)",
            RegexOption.IGNORE_CASE
        )
        // Labeled amount without currency symbol: "Amount: 4500" or "Paid: 4,200.00"
        val labeledAmountRegex = Regex(
            "(?:amount|paid|sent|transferred|total)\\s*[:\\-]?\\s*([0-9]{1,3}(?:,[0-9]{2,3})*(?:\\.[0-9]{1,2})?|[0-9]{2,7}(?:\\.[0-9]{1,2})?)",
            RegexOption.IGNORE_CASE
        )
        // Standalone big formatted number line (e.g., GPay/PhonePe hero line when ML Kit drops ₹ glyph: "4,500" or "4,500.00")
        val standaloneCommaAmountRegex = Regex("^([0-9]{1,2}(?:,[0-9]{2})*,[0-9]{3}(?:\\.[0-9]{1,2})?)$")

        val candidates = mutableListOf<Pair<Long, Int>>()

        lines.forEachIndexed { idx, line ->
            val lower = line.lowercase(Locale.US)
            val prevLower = lines.getOrNull(idx - 1)?.lowercase(Locale.US).orEmpty()
            val nextLower = lines.getOrNull(idx + 1)?.lowercase(Locale.US).orEmpty()

            // Skip lines that are clearly IDs, phone numbers, balances, or fees
            val isExcludedContext = lower.contains("balance") ||
                lower.contains("utr") ||
                lower.contains("ref") ||
                lower.contains("transaction id") ||
                lower.contains("txn id") ||
                lower.contains("account") ||
                lower.contains("mobile") ||
                lower.contains("cashback") ||
                lower.contains("reward") ||
                lower.contains("charges") ||
                lower.contains("fee")

            val hasPositiveContext = lower.contains("paid") ||
                lower.contains("amount") ||
                lower.contains("sent") ||
                lower.contains("successful") ||
                lower.contains("completed") ||
                prevLower.contains("paid") ||
                prevLower.contains("amount") ||
                nextLower.contains("completed") ||
                nextLower.contains("successful") ||
                nextLower.contains("rupees")

            if (!isExcludedContext) {
                currencyRegex.findAll(line).forEach { m ->
                    val paise = MoneyFormatter.parseRupeesToPaise(m.groupValues[1])
                    if (paise != null && paise in 100L..100_000_000_00L) {
                        var score = 80
                        if (hasPositiveContext) score += 25
                        if (idx <= 8) score += 10
                        if (line.length <= 18) score += 10
                        candidates.add(paise to score)
                    }
                }

                labeledAmountRegex.findAll(line).forEach { m ->
                    val rawNum = m.groupValues[1]
                    val digitsOnly = rawNum.replace(",", "").substringBefore(".")
                    if (digitsOnly.length <= 7) {
                        val paise = MoneyFormatter.parseRupeesToPaise(rawNum)
                        if (paise != null && paise in 100L..100_000_000_00L) {
                            candidates.add(paise to 65)
                        }
                    }
                }

                standaloneCommaAmountRegex.matchEntire(line)?.let { m ->
                    val paise = MoneyFormatter.parseRupeesToPaise(m.groupValues[1])
                    if (paise != null && paise in 100L..100_000_000_00L) {
                        val score = if (hasPositiveContext || idx <= 6) 65 else 45
                        candidates.add(paise to score)
                    }
                }
            }
        }

        val best = candidates
            .groupBy { it.first }
            .map { (paise, entries) -> paise to entries.maxOf { it.second } }
            .maxByOrNull { it.second }
            ?: return null to OcrConfidence.NONE

        return when {
            best.second >= 80 -> best.first to OcrConfidence.HIGH
            best.second >= 55 -> best.first to OcrConfidence.MEDIUM
            else -> null to OcrConfidence.NONE // Do not silently guess low-confidence numbers
        }
    }

    private val MONTH_MAP = mapOf(
        "jan" to 1, "january" to 1,
        "feb" to 2, "february" to 2,
        "mar" to 3, "march" to 3,
        "apr" to 4, "april" to 4,
        "may" to 5,
        "jun" to 6, "june" to 6,
        "jul" to 7, "july" to 7,
        "aug" to 8, "august" to 8,
        "sep" to 9, "sept" to 9, "september" to 9,
        "oct" to 10, "october" to 10,
        "nov" to 11, "november" to 11,
        "dec" to 12, "december" to 12
    )

    private fun extractDate(lines: List<String>): Pair<String?, OcrConfidence> {
        val dayMonthYearRegex = Regex(
            "\\b([0-3]?\\d)\\s+(Jan(?:uary)?|Feb(?:ruary)?|Mar(?:ch)?|Apr(?:il)?|May|Jun(?:e)?|Jul(?:y)?|Aug(?:ust)?|Sep(?:t(?:ember)?)?|Oct(?:ober)?|Nov(?:ember)?|Dec(?:ember)?)\\s*,?\\s*'?((?:20)?\\d{2})\\b",
            RegexOption.IGNORE_CASE
        )
        val monthDayYearRegex = Regex(
            "\\b(Jan(?:uary)?|Feb(?:ruary)?|Mar(?:ch)?|Apr(?:il)?|May|Jun(?:e)?|Jul(?:y)?|Aug(?:ust)?|Sep(?:t(?:ember)?)?|Oct(?:ober)?|Nov(?:ember)?|Dec(?:ember)?)\\s+([0-3]?\\d)\\s*,\\s*((?:20)?\\d{2})\\b",
            RegexOption.IGNORE_CASE
        )
        val isoRegex = Regex("\\b(20\\d{2})-(0[1-9]|1[0-2])-(0[1-9]|[12]\\d|3[01])\\b")
        val dmyNumericRegex = Regex("\\b([0-3]?\\d)[/\\-.]([01]?\\d)[/\\-.](20\\d{2}|\\d{2})\\b")

        for (line in lines) {
            dayMonthYearRegex.find(line)?.let { m ->
                val day = m.groupValues[1].toIntOrNull()
                val month = MONTH_MAP[m.groupValues[2].lowercase(Locale.US)]
                val year = normalizeYear(m.groupValues[3])
                buildValidatedIsoDate(year, month, day)?.let { return it to OcrConfidence.HIGH }
            }
            monthDayYearRegex.find(line)?.let { m ->
                val month = MONTH_MAP[m.groupValues[1].lowercase(Locale.US)]
                val day = m.groupValues[2].toIntOrNull()
                val year = normalizeYear(m.groupValues[3])
                buildValidatedIsoDate(year, month, day)?.let { return it to OcrConfidence.HIGH }
            }
            isoRegex.find(line)?.let { m ->
                val year = m.groupValues[1].toIntOrNull()
                val month = m.groupValues[2].toIntOrNull()
                val day = m.groupValues[3].toIntOrNull()
                buildValidatedIsoDate(year, month, day)?.let { return it to OcrConfidence.HIGH }
            }
            dmyNumericRegex.find(line)?.let { m ->
                val day = m.groupValues[1].toIntOrNull()
                val month = m.groupValues[2].toIntOrNull()
                val year = normalizeYear(m.groupValues[3])
                buildValidatedIsoDate(year, month, day)?.let { return it to OcrConfidence.MEDIUM }
            }
        }
        return null to OcrConfidence.NONE
    }

    private fun normalizeYear(raw: String): Int? {
        val y = raw.toIntOrNull() ?: return null
        return if (raw.length == 2) 2000 + y else y
    }

    internal fun buildValidatedIsoDate(year: Int?, month: Int?, day: Int?): String? {
        if (year == null || month == null || day == null) return null
        if (year !in 2020..2035 || month !in 1..12 || day !in 1..31) return null
        val cal = Calendar.getInstance(Locale.US).apply {
            isLenient = false
            clear()
            set(year, month - 1, day)
        }
        return try {
            cal.time
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            sdf.format(cal.time)
        } catch (_: Exception) {
            null
        }
    }

    private fun extractTransactionReference(lines: List<String>): Pair<String?, OcrConfidence> {
        val highPriorityLabels = listOf(
            "utr",
            "upi ref",
            "upi reference",
            "upi transaction id",
            "upi txn id",
            "rrn",
            "imps ref",
            "neft ref",
            "rtgs ref",
            "reference no",
            "reference id",
            "ref no",
            "ref."
        )
        val secondaryLabels = listOf(
            "transaction id",
            "txn id",
            "order id",
            "payment id"
        )
        val tokenRegex = Regex("\\b([A-Za-z0-9]{8,30})\\b")
        val twelveDigitUtrRegex = Regex("(?<![A-Za-z0-9])(\\d{12})(?![A-Za-z0-9])")

        var bestCandidate: Pair<String, Int>? = null

        fun consider(candidate: String, score: Int) {
            val clean = candidate.trim().trimEnd('.', ',', ':', ';')
            if (clean.length < 8 || clean.length > 30) return
            if (!clean.any { it.isDigit() }) return
            // Reject obvious date/phone-like pure 10-digit mobile numbers unless explicitly prefixed with UTR/Ref
            if (clean.length == 10 && clean.all { it.isDigit() } && score < 90) return
            if (bestCandidate == null || score > bestCandidate!!.second) {
                bestCandidate = clean to score
            }
        }

        lines.forEachIndexed { idx, line ->
            val lower = line.lowercase(Locale.US)
            val isGoogleInternalId = lower.contains("google transaction id")
            val hasHighLabel = !isGoogleInternalId && highPriorityLabels.any { lower.contains(it) }
            val hasSecondaryLabel = !isGoogleInternalId && secondaryLabels.any { lower.contains(it) }

            if (hasHighLabel) {
                val afterColon = line.substringAfter(':', "").ifBlank {
                    line.substringAfter("No.", "").ifBlank { line.substringAfter("No", "") }
                }
                twelveDigitUtrRegex.find(afterColon.ifBlank { line })?.let {
                    consider(it.groupValues[1], 110)
                }
                tokenRegex.findAll(afterColon).forEach { m ->
                    val tok = m.groupValues[1]
                    if (tok.any { it.isDigit() }) {
                        consider(tok, if (tok.length == 12 && tok.all { it.isDigit() }) 110 else 95)
                    }
                }
                // Check next line (common in GPay / PhonePe where label is on line N and value on line N+1)
                val nextLine = lines.getOrNull(idx + 1).orEmpty()
                twelveDigitUtrRegex.find(nextLine)?.let {
                    consider(it.groupValues[1], 105)
                }
                tokenRegex.findAll(nextLine).forEach { m ->
                    val tok = m.groupValues[1]
                    if (tok.any { it.isDigit() } && !tok.lowercase(Locale.US).startsWith("202")) {
                        consider(tok, if (tok.length == 12 && tok.all { it.isDigit() }) 105 else 90)
                    }
                }
            } else if (hasSecondaryLabel) {
                val afterColon = line.substringAfter(':', "")
                val searchLine = afterColon.ifBlank { lines.getOrNull(idx + 1).orEmpty() }
                tokenRegex.findAll(searchLine).forEach { m ->
                    val tok = m.groupValues[1]
                    if (tok.any { it.isDigit() }) {
                        consider(tok, if (tok.length == 12 && tok.all { it.isDigit() }) 95 else 75)
                    }
                }
            }
        }

        val best = bestCandidate ?: return null to OcrConfidence.NONE
        val conf = when {
            best.second >= 90 -> OcrConfidence.HIGH
            best.second >= 70 -> OcrConfidence.MEDIUM
            else -> OcrConfidence.LOW
        }
        return best.first to conf
    }

    private fun extractUpiIds(text: String): List<String> {
        val upiRegex = Regex("\\b([a-zA-Z0-9._-]{2,40}@[a-zA-Z]{2,20})\\b")
        return upiRegex.findAll(text)
            .map { it.groupValues[1] }
            .filterNot { it.endsWith(".com", ignoreCase = true) || it.endsWith(".in", ignoreCase = true) }
            .distinct()
            .take(3)
            .toList()
    }

    private fun extractPayerAndPayee(lines: List<String>): Pair<String?, String?> {
        var payer: String? = null
        var payee: String? = null

        lines.forEachIndexed { idx, line ->
            val lower = line.lowercase(Locale.US)
            if (payee == null) {
                when {
                    lower.startsWith("paid to ") -> payee = line.substring(8).trim().ifBlank { null }
                    lower == "paid to" -> payee = lines.getOrNull(idx + 1)?.trim()?.ifBlank { null }
                    lower.startsWith("to:") -> payee = line.substringAfter(':').trim().ifBlank { null }
                    lower.startsWith("to ") && line.length in 5..50 -> payee = line.substring(3).trim().ifBlank { null }
                    lower.startsWith("beneficiary:") -> payee = line.substringAfter(':').trim().ifBlank { null }
                }
            }
            if (payer == null) {
                when {
                    lower.startsWith("from:") -> payer = line.substringAfter(':').trim().ifBlank { null }
                    lower.startsWith("from ") && line.length in 7..60 -> payer = line.substring(5).trim().ifBlank { null }
                    lower.startsWith("paid by ") -> payer = line.substring(8).trim().ifBlank { null }
                    lower.startsWith("debited from") -> {
                        payer = line.substringAfter("debited from", "").trim(':', ' ').ifBlank {
                            lines.getOrNull(idx + 1)?.trim()?.ifBlank { null }
                        }
                    }
                }
            }
        }
        return payer to payee
    }
}

/**
 * Detects potential duplicate payments using transaction references (UTR), SHA-256 image fingerprints,
 * and existing active payment records so landlords get a clear confirmation warning before saving.
 */
object PaymentDuplicateDetector {

    fun normalizeReference(ref: String?): String =
        ref.orEmpty().trim().replace(Regex("[^A-Za-z0-9]"), "").uppercase(Locale.US)

    fun findPotentialDuplicates(
        candidateAmountPaise: Long?,
        candidateDateIso: String?,
        candidateReference: String?,
        candidateBillId: String?,
        candidateTenantId: String?,
        candidateImageFingerprints: Set<String>,
        existingPayments: List<PaymentEntity>,
        existingDocuments: List<DocumentEntity>,
        existingDocFingerprintsByDocId: Map<String, String> = emptyMap()
    ): List<DuplicatePaymentMatch> {
        val activePayments = existingPayments.filter {
            it.paymentStatus != "REVERSED" && it.paymentStatus != "REJECTED"
        }
        if (activePayments.isEmpty()) return emptyList()

        val matches = LinkedHashMap<String, DuplicatePaymentMatch>()
        val normCandidateRef = normalizeReference(candidateReference)

        // 1. Exact Transaction Reference / UTR match (strongest signal)
        if (normCandidateRef.length >= 6) {
            for (p in activePayments) {
                val existingNorm = normalizeReference(p.transactionReference)
                if (existingNorm.length >= 6 && existingNorm == normCandidateRef) {
                    matches[p.paymentId] = DuplicatePaymentMatch(
                        existingPayment = p,
                        reason = "Same transaction reference / UTR (${p.transactionReference}) was already recorded in ${p.paymentNumber}.",
                        matchStrength = "STRONG"
                    )
                }
            }
        }

        // 2. Exact screenshot image SHA-256 fingerprint match against existing PAYMENT_PROOF documents
        if (candidateImageFingerprints.isNotEmpty()) {
            val activeById = activePayments.associateBy { it.paymentId }
            for (doc in existingDocuments) {
                val paymentId = doc.paymentId ?: continue
                val existingPay = activeById[paymentId] ?: continue
                if (existingPay.paymentId in matches) continue
                val docHash = existingDocFingerprintsByDocId[doc.documentId]
                    ?: SharedPaymentIntentHandler.computeSha256ForLocalFile(doc.storagePath)
                if (docHash != null && docHash in candidateImageFingerprints) {
                    matches[existingPay.paymentId] = DuplicatePaymentMatch(
                        existingPayment = existingPay,
                        reason = "This exact payment screenshot was already attached to ${existingPay.paymentNumber} (${MoneyFormatter.formatRupees(existingPay.amountPaise)}).",
                        matchStrength = "STRONG"
                    )
                }
            }
        }

        // 3. Same bill (or same tenant) + exact same amount + same payment date
        val cleanDate = candidateDateIso?.trim()?.take(10).orEmpty()
        if (candidateAmountPaise != null && candidateAmountPaise > 0L && cleanDate.length == 10) {
            for (p in activePayments) {
                if (p.paymentId in matches) continue
                val sameBill = !candidateBillId.isNullOrBlank() && p.billId == candidateBillId
                val sameTenant = !candidateTenantId.isNullOrBlank() && p.tenantId == candidateTenantId
                if ((sameBill || sameTenant) &&
                    p.amountPaise == candidateAmountPaise &&
                    p.paymentDate.take(10) == cleanDate
                ) {
                    matches[p.paymentId] = DuplicatePaymentMatch(
                        existingPayment = p,
                        reason = "A payment of ${MoneyFormatter.formatRupees(p.amountPaise)} on ${DateUtils.formatDisplayDate(p.paymentDate)} already exists (${p.paymentNumber}).",
                        matchStrength = "MODERATE"
                    )
                }
            }
        }

        return matches.values.toList()
    }
}
