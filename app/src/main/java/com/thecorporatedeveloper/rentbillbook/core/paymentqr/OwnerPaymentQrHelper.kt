package com.thecorporatedeveloper.rentbillbook.core.paymentqr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.RectF
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.thecorporatedeveloper.rentbillbook.core.common.AttachmentStorageManager
import com.thecorporatedeveloper.rentbillbook.core.database.LandlordEntity
import java.io.File
import java.net.URLEncoder

enum class UpiIdValidationError {
    NONE,
    INVALID_FORMAT,
    TOO_LONG
}

enum class PaymentQrDisplayMode {
    UPLOADED_QR,
    GENERATED_UPI_QR,
    NONE
}

data class OwnerPaymentSettings(
    val ownerName: String? = null,
    val upiId: String? = null,
    val paymentInstructions: String? = null,
    val qrImagePath: String? = null,
    val qrFileName: String? = null,
    val qrMimeType: String? = null,
    val qrFileSizeBytes: Long? = null,
    val qrSha256: String? = null
) {
    val hasValidUpiId: Boolean
        get() = OwnerPaymentQrHelper.isValidNonBlankUpiId(upiId)

    val hasUploadedQrMetadata: Boolean
        get() = !qrImagePath.isNullOrBlank() || !qrFileName.isNullOrBlank()
}

data class ResolvedBillPaymentQr(
    val bitmap: Bitmap,
    val mode: PaymentQrDisplayMode,
    val ownerName: String?,
    val upiId: String?,
    val instructions: String?,
    val upiUri: String?
)

/**
 * Owner UPI VPA validation, standard static UPI payment URI generation, scannable QR code
 * bitmap generation, aspect-ratio-safe placement math, and local uploaded QR resolution.
 *
 * Payment safety guarantee:
 * - Static UPI URIs intentionally omit the `am` (amount) parameter by default.
 * - Scanning or displaying this QR NEVER marks a bill as paid or creates a payment record.
 */
object OwnerPaymentQrHelper {

    const val MAX_OWNER_NAME_LENGTH = 120
    const val MAX_UPI_ID_LENGTH = 120
    const val MAX_INSTRUCTIONS_LENGTH = 300
    const val DEFAULT_QR_BITMAP_SIZE_PX = 512

    // Standard Indian UPI VPA format: handle@psp (e.g. ramesh.patil@okhdfcbank, 9823045123@ybl)
    private val UPI_VPA_REGEX =
        Regex("^[a-zA-Z0-9][a-zA-Z0-9._-]{1,254}[a-zA-Z0-9]@[a-zA-Z0-9][a-zA-Z0-9.-]{1,62}[a-zA-Z0-9]$|^[a-zA-Z0-9]{2}@[a-zA-Z0-9]{2,64}$")

    fun fromLandlord(landlord: LandlordEntity?): OwnerPaymentSettings {
        if (landlord == null) return OwnerPaymentSettings()
        return OwnerPaymentSettings(
            ownerName = landlord.paymentOwnerName?.trim()?.ifBlank { null },
            upiId = landlord.paymentUpiId?.trim()?.ifBlank { null },
            paymentInstructions = landlord.paymentInstructions?.trim()?.ifBlank { null },
            qrImagePath = landlord.paymentQrImagePath?.trim()?.ifBlank { null },
            qrFileName = landlord.paymentQrFileName?.trim()?.ifBlank { null },
            qrMimeType = landlord.paymentQrMimeType?.trim()?.ifBlank { null },
            qrFileSizeBytes = landlord.paymentQrFileSize,
            qrSha256 = landlord.paymentQrSha256?.trim()?.ifBlank { null }
        )
    }

    /**
     * Validates an optional UPI ID (VPA). Blank/null input returns [UpiIdValidationError.NONE]
     * because an owner may configure only an uploaded QR image or leave payment QR unconfigured.
     */
    fun validateUpiId(raw: String?): UpiIdValidationError {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return UpiIdValidationError.NONE
        if (trimmed.length > MAX_UPI_ID_LENGTH) return UpiIdValidationError.TOO_LONG
        if (trimmed.any { it.isWhitespace() }) return UpiIdValidationError.INVALID_FORMAT
        if (trimmed.count { it == '@' } != 1) return UpiIdValidationError.INVALID_FORMAT
        val parts = trimmed.split('@')
        val localPart = parts[0]
        val pspPart = parts[1]
        if (localPart.length < 2 || pspPart.length < 2) return UpiIdValidationError.INVALID_FORMAT
        if (localPart.contains("..") || pspPart.contains("..")) return UpiIdValidationError.INVALID_FORMAT
        if (!UPI_VPA_REGEX.matches(trimmed)) return UpiIdValidationError.INVALID_FORMAT
        return UpiIdValidationError.NONE
    }

    fun isValidNonBlankUpiId(raw: String?): Boolean {
        val trimmed = raw?.trim().orEmpty()
        return trimmed.isNotEmpty() && validateUpiId(trimmed) == UpiIdValidationError.NONE
    }

    /**
     * Builds a standards-compliant static UPI payment URI:
     * `upi://pay?pa=<encodedUpiId>&pn=<encodedOwnerName>&cu=INR` (omitting `pn` if ownerName is blank).
     *
     * Rules:
     * - Returns null if [upiId] is blank or invalid (never substitutes a hardcoded example UPI ID).
     * - Properly URL-encodes query values using UTF-8 (`%20` for spaces).
     * - Intentionally omits `am` (payment amount) by default.
     */
    fun buildStaticUpiUri(upiId: String?, ownerName: String? = null): String? {
        val cleanUpi = upiId?.trim().orEmpty()
        if (!isValidNonBlankUpiId(cleanUpi)) return null
        val encodedPa = urlEncodeQueryValue(cleanUpi)
        val cleanName = ownerName?.trim()?.take(MAX_OWNER_NAME_LENGTH).orEmpty()
        return if (cleanName.isNotEmpty()) {
            val encodedPn = urlEncodeQueryValue(cleanName)
            "upi://pay?pa=$encodedPa&pn=$encodedPn&cu=INR"
        } else {
            "upi://pay?pa=$encodedPa&cu=INR"
        }
    }

    private fun urlEncodeQueryValue(value: String): String =
        URLEncoder.encode(value, Charsets.UTF_8.name()).replace("+", "%20")

    /**
     * Generates a high-contrast static QR bitmap for a valid UPI URI using ZXing ISO/IEC 18004
     * encoding with Error Correction Level M and a clean white quiet zone.
     */
    fun generateUpiQrBitmap(
        upiUri: String,
        sizePx: Int = DEFAULT_QR_BITMAP_SIZE_PX
    ): Bitmap? {
        val trimmed = upiUri.trim()
        if (trimmed.isEmpty() || !trimmed.startsWith("upi://pay?")) return null
        val safeSize = sizePx.coerceIn(128, 1024)
        return runCatching {
            val hints = mapOf(
                EncodeHintType.CHARACTER_SET to "UTF-8",
                EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
                EncodeHintType.MARGIN to 2
            )
            val matrix = QRCodeWriter().encode(
                trimmed,
                BarcodeFormat.QR_CODE,
                safeSize,
                safeSize,
                hints
            )
            val width = matrix.width
            val height = matrix.height
            val pixels = IntArray(width * height)
            for (y in 0 until height) {
                val offset = y * width
                for (x in 0 until width) {
                    pixels[offset + x] = if (matrix[x, y]) Color.BLACK else Color.WHITE
                }
            }
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            bitmap.setPixels(pixels, 0, width, 0, 0, width, height)
            bitmap.takeIf { isValidQrBitmap(it) }
        }.getOrNull()
    }

    fun isValidQrBitmap(bitmap: Bitmap?): Boolean {
        if (bitmap == null || bitmap.isRecycled) return false
        return bitmap.width >= 32 && bitmap.height >= 32
    }

    /**
     * Decodes a locally stored uploaded QR image safely with power-of-two downsampling to keep
     * memory usage bounded while preserving exact original aspect ratio.
     */
    fun decodeLocalQrBitmap(file: File?, maxDimensionPx: Int = 1024): Bitmap? {
        if (file == null || !file.exists() || file.length() <= 0L) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            val srcW = bounds.outWidth
            val srcH = bounds.outHeight
            if (srcW <= 0 || srcH <= 0) return null

            var sampleSize = 1
            while ((srcW / sampleSize) > maxDimensionPx || (srcH / sampleSize) > maxDimensionPx) {
                sampleSize *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val bitmap = BitmapFactory.decodeFile(file.absolutePath, opts)
            bitmap.takeIf { isValidQrBitmap(it) }
        }.getOrNull()
    }

    /**
     * Resolves the QR display mode and bitmap for a bill PDF or settings preview:
     * 1. Uploaded local QR image exists and is readable -> [PaymentQrDisplayMode.UPLOADED_QR]
     * 2. No uploaded QR image, valid UPI ID exists -> generate static UPI QR ([PaymentQrDisplayMode.GENERATED_UPI_QR])
     * 3. Neither configured -> returns null (bill PDF omits the SCAN & PAY section completely)
     */
    fun resolveQrForBill(
        context: Context,
        landlord: LandlordEntity?,
        generatedSizePx: Int = DEFAULT_QR_BITMAP_SIZE_PX
    ): ResolvedBillPaymentQr? {
        if (landlord == null) return null
        return resolveQrForSettings(
            context = context,
            landlordId = landlord.landlordId,
            settings = fromLandlord(landlord),
            generatedSizePx = generatedSizePx
        )
    }

    fun resolveQrForSettings(
        context: Context,
        landlordId: String,
        settings: OwnerPaymentSettings,
        generatedSizePx: Int = DEFAULT_QR_BITMAP_SIZE_PX
    ): ResolvedBillPaymentQr? {
        val cleanOwner = settings.ownerName?.trim()?.ifBlank { null }
        val cleanUpi = settings.upiId?.trim()?.takeIf { isValidNonBlankUpiId(it) }
        val cleanInstructions = settings.paymentInstructions?.trim()?.ifBlank { null }
        val upiUri = buildStaticUpiUri(cleanUpi, cleanOwner)

        // Priority 1: Uploaded QR image stored locally
        val localFile = if (!settings.qrImagePath.isNullOrBlank() || !settings.qrFileName.isNullOrBlank()) {
            AttachmentStorageManager.findOwnerPaymentQrFile(context, landlordId, settings.qrImagePath)
        } else {
            null
        }
        val uploadedBitmap = decodeLocalQrBitmap(localFile)
        if (uploadedBitmap != null) {
            return ResolvedBillPaymentQr(
                bitmap = uploadedBitmap,
                mode = PaymentQrDisplayMode.UPLOADED_QR,
                ownerName = cleanOwner,
                upiId = cleanUpi,
                instructions = cleanInstructions,
                upiUri = upiUri
            )
        }

        // Priority 2: Valid UPI ID -> generate static UPI QR code
        if (upiUri != null) {
            val generatedBitmap = generateUpiQrBitmap(upiUri, sizePx = generatedSizePx)
            if (generatedBitmap != null) {
                return ResolvedBillPaymentQr(
                    bitmap = generatedBitmap,
                    mode = PaymentQrDisplayMode.GENERATED_UPI_QR,
                    ownerName = cleanOwner,
                    upiId = cleanUpi,
                    instructions = cleanInstructions,
                    upiUri = upiUri
                )
            }
        }

        // Priority 3: Neither uploaded QR nor valid UPI ID -> omit payment section completely
        return null
    }

    /**
     * Computes a centered [RectF] inside the target bounding box that preserves the exact
     * aspect ratio of [srcWidth] x [srcHeight] without stretching or distorting the QR image.
     */
    fun computeAspectPreservingRect(
        srcWidth: Int,
        srcHeight: Int,
        boxLeft: Float,
        boxTop: Float,
        boxWidth: Float,
        boxHeight: Float
    ): RectF {
        if (srcWidth <= 0 || srcHeight <= 0 || boxWidth <= 0f || boxHeight <= 0f) {
            return RectF(boxLeft, boxTop, boxLeft + boxWidth.coerceAtLeast(0f), boxTop + boxHeight.coerceAtLeast(0f))
        }
        val scale = minOf(boxWidth / srcWidth.toFloat(), boxHeight / srcHeight.toFloat())
        val drawW = srcWidth.toFloat() * scale
        val drawH = srcHeight.toFloat() * scale
        val dx = boxLeft + (boxWidth - drawW) / 2f
        val dy = boxTop + (boxHeight - drawH) / 2f
        return RectF(dx, dy, dx + drawW, dy + drawH)
    }
}
