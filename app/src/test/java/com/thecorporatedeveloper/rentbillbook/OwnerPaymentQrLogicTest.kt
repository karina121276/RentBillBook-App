package com.thecorporatedeveloper.rentbillbook

import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.EncodeHintType
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.thecorporatedeveloper.rentbillbook.core.common.AttachmentStorageManager
import com.thecorporatedeveloper.rentbillbook.core.database.LandlordEntity
import com.thecorporatedeveloper.rentbillbook.core.paymentqr.OwnerPaymentQrHelper
import com.thecorporatedeveloper.rentbillbook.core.paymentqr.UpiIdValidationError
import com.thecorporatedeveloper.rentbillbook.core.pdf.PdfExportService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Fast, zero-network pure JVM verification tests for:
 * 1. Owner UPI VPA validation and static UPI URI encoding (no am= amount parameter)
 * 2. ZXing QR code encode + decode scannability round-trip
 * 3. Strict PNG / JPEG binary header validation for QR image uploads
 * 4. Bill PDF SCAN & PAY layout height & multi-page overflow decisions
 * 5. Complete EN / HI / MR translation parity & Voice Assistant removal
 */
class OwnerPaymentQrLogicTest {

    @Test
    fun `validates standard Indian UPI VPAs and rejects malformed inputs`() {
        assertEquals(UpiIdValidationError.NONE, OwnerPaymentQrHelper.validateUpiId(""))
        assertEquals(UpiIdValidationError.NONE, OwnerPaymentQrHelper.validateUpiId("rajesh.kulkarni@okhdfcbank"))
        assertEquals(UpiIdValidationError.NONE, OwnerPaymentQrHelper.validateUpiId("9823045123@ybl"))
        assertEquals(UpiIdValidationError.NONE, OwnerPaymentQrHelper.validateUpiId("sunrise-heights_1@okicici"))

        assertEquals(UpiIdValidationError.INVALID_FORMAT, OwnerPaymentQrHelper.validateUpiId("missingat"))
        assertEquals(UpiIdValidationError.INVALID_FORMAT, OwnerPaymentQrHelper.validateUpiId("@okaxis"))
        assertEquals(UpiIdValidationError.INVALID_FORMAT, OwnerPaymentQrHelper.validateUpiId("owner@"))
        assertEquals(UpiIdValidationError.INVALID_FORMAT, OwnerPaymentQrHelper.validateUpiId("owner name@okaxis"))
        assertEquals(UpiIdValidationError.INVALID_FORMAT, OwnerPaymentQrHelper.validateUpiId("owner..1@okaxis"))
        assertEquals(UpiIdValidationError.INVALID_FORMAT, OwnerPaymentQrHelper.validateUpiId("a@b"))
        assertEquals(
            UpiIdValidationError.TOO_LONG,
            OwnerPaymentQrHelper.validateUpiId("${"x".repeat(120)}@okhdfcbank")
        )
    }

    @Test
    fun `builds static UPI URI with URL encoding, INR currency, no amount param, and ZXing scannability`() {
        val uri = OwnerPaymentQrHelper.buildStaticUpiUri(
            upiId = "rajesh.kulkarni@okhdfcbank",
            ownerName = "Rajesh Kulkarni & Sons"
        )
        assertNotNull(uri)
        assertEquals(
            "upi://pay?pa=rajesh.kulkarni%40okhdfcbank&pn=Rajesh%20Kulkarni%20%26%20Sons&cu=INR",
            uri
        )
        assertFalse(uri!!.contains("&am="))
        assertFalse(uri.contains("?am="))

        // Omitting ownerName omits pn cleanly
        assertEquals(
            "upi://pay?pa=9823045123%40ybl&cu=INR",
            OwnerPaymentQrHelper.buildStaticUpiUri("9823045123@ybl", "  ")
        )

        // Blank or invalid UPI ID never falls back to any hardcoded example UPI ID
        assertNull(OwnerPaymentQrHelper.buildStaticUpiUri("", "Rajesh"))
        assertNull(OwnerPaymentQrHelper.buildStaticUpiUri("invalid", "Rajesh"))

        // Encode via ZXing QRCodeWriter (same params as OwnerPaymentQrHelper) and decode back via QRCodeReader
        val hints = mapOf(
            EncodeHintType.CHARACTER_SET to "UTF-8",
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.MARGIN to 2
        )
        val matrix = QRCodeWriter().encode(uri, BarcodeFormat.QR_CODE, 360, 360, hints)
        val pixels = IntArray(matrix.width * matrix.height) { idx ->
            val x = idx % matrix.width
            val y = idx / matrix.width
            if (matrix[x, y]) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
        }
        val decoded = QRCodeReader().decode(
            BinaryBitmap(HybridBinarizer(RGBLuminanceSource(matrix.width, matrix.height, pixels)))
        ).text
        assertEquals(uri, decoded)
    }

    @Test
    fun `detectPngOrJpegMime accepts PNG and JPEG headers and rejects non-images`() {
        val pngHeader = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x00)
        val jpgHeader = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0x00, 0x10, 0x4A, 0x46)
        val textBytes = "Not a QR image".toByteArray()

        assertEquals("image/png", AttachmentStorageManager.detectPngOrJpegMime(pngHeader))
        assertEquals("image/jpeg", AttachmentStorageManager.detectPngOrJpegMime(jpgHeader))
        assertNull(AttachmentStorageManager.detectPngOrJpegMime(textBytes))
        assertNull(AttachmentStorageManager.detectPngOrJpegMime(byteArrayOf(1, 2, 3)))
    }

    @Test
    fun `fromLandlord trims and maps payment fields cleanly`() {
        val landlord = LandlordEntity(
            landlordId = "l1",
            fullName = "Rajesh",
            email = "r@example.com",
            createdAt = 1L,
            updatedAt = 1L,
            paymentOwnerName = "  Rajesh Kulkarni  ",
            paymentUpiId = "  rajesh@okhdfcbank ",
            paymentInstructions = "  Pay via UPI  ",
            paymentQrFileName = "owner_payment_qr_l1.png"
        )
        val settings = OwnerPaymentQrHelper.fromLandlord(landlord)
        assertEquals("Rajesh Kulkarni", settings.ownerName)
        assertEquals("rajesh@okhdfcbank", settings.upiId)
        assertEquals("Pay via UPI", settings.paymentInstructions)
        assertTrue(settings.hasValidUpiId)
        assertTrue(settings.hasUploadedQrMetadata)
    }

    @Test
    fun `PDF SCAN & PAY height and page-break calculations prevent footer overlap`() {
        val compactHeight = PdfExportService.computeScanPayCardHeight(
            hasOwnerName = false,
            hasUpiId = true,
            instructionLineCount = 1
        )
        val fullHeight = PdfExportService.computeScanPayCardHeight(
            hasOwnerName = true,
            hasUpiId = true,
            instructionLineCount = 4
        )
        assertTrue(compactHeight >= 168f)
        assertTrue(fullHeight >= compactHeight)

        // Plenty of room on page 1 -> keep on same page
        assertFalse(PdfExportService.shouldBreakPageForScanPay(cardTopY = 500f, cardHeight = fullHeight))
        // Too close to footer (772f) -> cleanly break to page 2
        assertTrue(PdfExportService.shouldBreakPageForScanPay(cardTopY = 640f, cardHeight = fullHeight))
    }

    @Test
    fun `all 41 Payment QR strings exist in EN, HI, MR and all Voice Assistant artifacts are removed`() {
        val resRoot = File("src/main/res").takeIf { it.exists() } ?: File("app/src/main/res")
        assertTrue("Expected res directory at ${resRoot.absolutePath}", resRoot.exists())

        val enXml = File(resRoot, "values/strings.xml").readText()
        val hiXml = File(resRoot, "values-hi/strings.xml").readText()
        val mrXml = File(resRoot, "values-mr/strings.xml").readText()

        val keyPattern = Regex("""name="(payment_qr_[a-z0-9_]+|pdf_scan_and_pay_[a-z0-9_]+)"""")
        val enKeys = keyPattern.findAll(enXml).map { it.groupValues[1] }.toSet()
        val hiKeys = keyPattern.findAll(hiXml).map { it.groupValues[1] }.toSet()
        val mrKeys = keyPattern.findAll(mrXml).map { it.groupValues[1] }.toSet()

        assertTrue("Expected at least 40 Payment QR string keys, found ${enKeys.size}", enKeys.size >= 40)
        assertEquals("Hindi keys must exactly match English keys", enKeys, hiKeys)
        assertEquals("Marathi keys must exactly match English keys", enKeys, mrKeys)

        // Voice Assistant strings must be completely removed
        assertFalse(enXml.contains("voice_assistant_"))
        assertFalse(hiXml.contains("voice_assistant_"))
        assertFalse(mrXml.contains("voice_assistant_"))

        // AndroidManifest must not request RECORD_AUDIO or RecognitionService
        val manifestFile = File("src/main/AndroidManifest.xml").takeIf { it.exists() }
            ?: File("app/src/main/AndroidManifest.xml")
        val manifestText = manifestFile.readText()
        assertFalse(manifestText.contains("RECORD_AUDIO"))
        assertFalse(manifestText.contains("android.hardware.microphone"))
        assertFalse(manifestText.contains("RecognitionService"))
    }
}
