package com.thecorporatedeveloper.rentbillbook

import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.thecorporatedeveloper.rentbillbook.core.backup.BackupZipManager
import com.thecorporatedeveloper.rentbillbook.core.backup.RestoreMode
import com.thecorporatedeveloper.rentbillbook.core.common.AttachmentStorageManager
import com.thecorporatedeveloper.rentbillbook.core.database.BillEntity
import com.thecorporatedeveloper.rentbillbook.core.database.BillLineItemEntity
import com.thecorporatedeveloper.rentbillbook.core.database.LandlordEntity
import com.thecorporatedeveloper.rentbillbook.core.database.PropertyEntity
import com.thecorporatedeveloper.rentbillbook.core.database.RentBillBookDatabase
import com.thecorporatedeveloper.rentbillbook.core.database.TenantEntity
import com.thecorporatedeveloper.rentbillbook.core.database.UnitEntity
import com.thecorporatedeveloper.rentbillbook.core.firebase.FirestoreSyncService
import com.thecorporatedeveloper.rentbillbook.core.paymentqr.OwnerPaymentQrHelper
import com.thecorporatedeveloper.rentbillbook.core.paymentqr.PaymentQrDisplayMode
import com.thecorporatedeveloper.rentbillbook.core.paymentqr.UpiIdValidationError
import com.thecorporatedeveloper.rentbillbook.core.pdf.PdfExportService
import com.thecorporatedeveloper.rentbillbook.core.reminder.MonthlyReminderScheduler
import com.thecorporatedeveloper.rentbillbook.core.security.PinSecurityManager
import com.thecorporatedeveloper.rentbillbook.data.repository.RentBillBookRepository
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import java.util.zip.ZipFile
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OwnerPaymentQrUnitTest {

    private lateinit var context: Context
    private lateinit var db: RentBillBookDatabase
    private lateinit var securityManager: PinSecurityManager
    private lateinit var syncService: FirestoreSyncService
    private lateinit var repository: RentBillBookRepository
    private lateinit var pdfService: PdfExportService

    private val uid = "landlord_qr_test"

    @Before
    fun setUp() {
        MonthlyReminderScheduler.testWorkEnqueueHook = { _, _, _ -> }
        context = ApplicationProvider.getApplicationContext()
        AttachmentStorageManager.attachmentsDir(context).deleteRecursively()
        AttachmentStorageManager.photosDir(context).deleteRecursively()
        AttachmentStorageManager.backupsDir(context).deleteRecursively()

        db = Room.inMemoryDatabaseBuilder(context, RentBillBookDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
            .build()
        securityManager = PinSecurityManager(context)
        runBlocking {
            securityManager.clearPin()
            securityManager.setLanguageCode("en")
            securityManager.setAutoSyncEnabled(true)
        }
        syncService = FirestoreSyncService(
            dbProvider = { throw IllegalStateException("Offline unit test Firestore") },
            localDb = db,
            securityManager = securityManager,
            authenticatedUidOverride = { uid }
        )
        repository = RentBillBookRepository(context, db, syncService, securityManager)
        pdfService = PdfExportService(context)
    }

    @After
    fun tearDown() {
        MonthlyReminderScheduler.testWorkEnqueueHook = null
        db.close()
        AttachmentStorageManager.attachmentsDir(context).deleteRecursively()
        AttachmentStorageManager.photosDir(context).deleteRecursively()
        AttachmentStorageManager.backupsDir(context).deleteRecursively()
    }

    private suspend fun seedLandlord(): LandlordEntity {
        val landlord = LandlordEntity(
            landlordId = uid,
            fullName = "Rajesh Kulkarni",
            email = "rajesh@rentbillbook.app",
            phone = "9823045123",
            preferredLanguage = "en",
            createdAt = 1_000L,
            updatedAt = 1_000L
        )
        db.landlordDao().upsert(landlord)
        return landlord
    }

    private fun createSampleQrImageBytes(
        width: Int = 240,
        height: Int = 240,
        format: Bitmap.CompressFormat = Bitmap.CompressFormat.PNG
    ): ByteArray {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.WHITE)
        for (y in 20 until height - 20) {
            for (x in 20 until width - 20) {
                if ((x / 12 + y / 12) % 2 == 0) {
                    bmp.setPixel(x, y, Color.BLACK)
                }
            }
        }
        val out = ByteArrayOutputStream()
        bmp.compress(format, 95, out)
        bmp.recycle()
        return out.toByteArray()
    }

    private fun createTempFile(name: String, bytes: ByteArray): File {
        val dir = File(context.cacheDir, "qr_unit_inputs").apply { mkdirs() }
        return File(dir, name).apply { writeBytes(bytes) }
    }

    private fun decodeQrBitmap(bitmap: Bitmap): String {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val source = RGBLuminanceSource(w, h, pixels)
        val binary = BinaryBitmap(HybridBinarizer(source))
        return QRCodeReader().decode(binary).text
    }

    @Test
    fun `UPI ID validation accepts valid VPAs and rejects invalid formats`() {
        assertEquals(UpiIdValidationError.NONE, OwnerPaymentQrHelper.validateUpiId(""))
        assertEquals(UpiIdValidationError.NONE, OwnerPaymentQrHelper.validateUpiId("   "))
        assertEquals(UpiIdValidationError.NONE, OwnerPaymentQrHelper.validateUpiId("rajesh.kulkarni@okhdfcbank"))
        assertEquals(UpiIdValidationError.NONE, OwnerPaymentQrHelper.validateUpiId("9823045123@ybl"))
        assertEquals(UpiIdValidationError.NONE, OwnerPaymentQrHelper.validateUpiId("rent-home_01@okicici"))
        assertEquals(UpiIdValidationError.NONE, OwnerPaymentQrHelper.validateUpiId("ab@ok"))

        assertEquals(UpiIdValidationError.INVALID_FORMAT, OwnerPaymentQrHelper.validateUpiId("invalidupi"))
        assertEquals(UpiIdValidationError.INVALID_FORMAT, OwnerPaymentQrHelper.validateUpiId("@okhdfcbank"))
        assertEquals(UpiIdValidationError.INVALID_FORMAT, OwnerPaymentQrHelper.validateUpiId("rajesh@"))
        assertEquals(UpiIdValidationError.INVALID_FORMAT, OwnerPaymentQrHelper.validateUpiId("rajesh @okhdfcbank"))
        assertEquals(UpiIdValidationError.INVALID_FORMAT, OwnerPaymentQrHelper.validateUpiId("rajesh..k@okhdfcbank"))
        assertEquals(UpiIdValidationError.INVALID_FORMAT, OwnerPaymentQrHelper.validateUpiId("a@b"))
        assertEquals(UpiIdValidationError.INVALID_FORMAT, OwnerPaymentQrHelper.validateUpiId("rajesh@@okhdfcbank"))
        assertEquals(
            UpiIdValidationError.TOO_LONG,
            OwnerPaymentQrHelper.validateUpiId("${"a".repeat(115)}@okhdfcbank")
        )
    }

    @Test
    fun `static UPI URI encodes fields cleanly, omits amount by default, and round-trips through ZXing QR`() {
        val uriWithName = OwnerPaymentQrHelper.buildStaticUpiUri(
            upiId = "rajesh.kulkarni@okhdfcbank",
            ownerName = "Rajesh Kulkarni & Sons"
        )
        assertNotNull(uriWithName)
        assertTrue(uriWithName!!.startsWith("upi://pay?"))
        assertTrue(uriWithName.contains("pa=rajesh.kulkarni%40okhdfcbank"))
        assertTrue(uriWithName.contains("pn=Rajesh%20Kulkarni%20%26%20Sons"))
        assertTrue(uriWithName.contains("cu=INR"))
        assertFalse("Static UPI QR must NOT include am= amount parameter", uriWithName.contains("&am="))
        assertFalse("Static UPI QR must NOT include am= amount parameter", uriWithName.contains("?am="))

        val uriWithoutName = OwnerPaymentQrHelper.buildStaticUpiUri(
            upiId = "9823045123@ybl",
            ownerName = "   "
        )
        assertEquals("upi://pay?pa=9823045123%40ybl&cu=INR", uriWithoutName)

        // Blank/invalid UPI ID must return null — never substitute any hardcoded UPI ID
        assertNull(OwnerPaymentQrHelper.buildStaticUpiUri("", "Rajesh"))
        assertNull(OwnerPaymentQrHelper.buildStaticUpiUri("not-a-upi", "Rajesh"))

        // Generate actual QR bitmap and decode it back with ZXing to verify scannability
        val bitmap = OwnerPaymentQrHelper.generateUpiQrBitmap(uriWithName, sizePx = 400)
        assertNotNull(bitmap)
        assertEquals(400, bitmap!!.width)
        assertEquals(400, bitmap.height)
        val decoded = decodeQrBitmap(bitmap)
        assertEquals(uriWithName, decoded)
        bitmap.recycle()
    }

    @Test
    fun `computeAspectPreservingRect preserves aspect ratio for square, portrait, and landscape QR images`() {
        val square = OwnerPaymentQrHelper.computeAspectPreservingRect(400, 400, 10f, 20f, 120f, 120f)
        assertEquals(120f, square.width(), 0.01f)
        assertEquals(120f, square.height(), 0.01f)

        val portrait = OwnerPaymentQrHelper.computeAspectPreservingRect(300, 600, 10f, 20f, 120f, 120f)
        assertEquals(60f, portrait.width(), 0.01f)
        assertEquals(120f, portrait.height(), 0.01f)
        assertTrue(abs((portrait.width() / portrait.height()) - 0.5f) < 0.001f)

        val landscape = OwnerPaymentQrHelper.computeAspectPreservingRect(800, 400, 10f, 20f, 120f, 120f)
        assertEquals(120f, landscape.width(), 0.01f)
        assertEquals(60f, landscape.height(), 0.01f)
        assertTrue(abs((landscape.width() / landscape.height()) - 2.0f) < 0.001f)
    }

    @Test
    fun `save, replace, remove QR image and reject non-image files locally with Room and metadata sync`() { runBlocking {
        seedLandlord()

        // 1. Reject non-image file
        val badFile = createTempFile("not_an_image.txt", "hello world".toByteArray())
        val badResult = repository.updateOwnerPaymentSettings(
            landlordId = uid,
            ownerName = "Rajesh",
            upiId = "rajesh@okhdfcbank",
            paymentInstructions = "Pay via UPI",
            newQrSourceUriOrPath = Uri.fromFile(badFile).toString(),
            removeQrImage = false
        )
        assertTrue(badResult.isFailure)

        // 2. Upload valid PNG QR image
        val pngBytes = createSampleQrImageBytes(260, 260, Bitmap.CompressFormat.PNG)
        val pngFile = createTempFile("owner_qr.png", pngBytes)
        val savedPng = repository.updateOwnerPaymentSettings(
            landlordId = uid,
            ownerName = "Rajesh Kulkarni",
            upiId = "rajesh.kulkarni@okhdfcbank",
            paymentInstructions = "Mention Room No in UPI remarks",
            newQrSourceUriOrPath = Uri.fromFile(pngFile).toString(),
            removeQrImage = false
        ).getOrThrow()

        assertEquals("Rajesh Kulkarni", savedPng.paymentOwnerName)
        assertEquals("rajesh.kulkarni@okhdfcbank", savedPng.paymentUpiId)
        assertEquals("Mention Room No in UPI remarks", savedPng.paymentInstructions)
        assertEquals("image/png", savedPng.paymentQrMimeType)
        assertNotNull(savedPng.paymentQrImagePath)
        val storedPng = File(savedPng.paymentQrImagePath!!)
        assertTrue(storedPng.exists())
        assertArrayEquals(pngBytes, storedPng.readBytes())

        // Verify metadata-only sync payload (never includes local absolute file path)
        val queued = db.documentNotificationSyncDao().getPendingSyncItems(uid)
            .filter { it.entityType == "LANDLORD" && it.entityId == uid }
        assertTrue(queued.isNotEmpty())
        val payload = JSONObject(queued.last().payload)
        assertEquals("rajesh.kulkarni@okhdfcbank", payload.optString("paymentUpiId"))
        assertFalse(payload.has("paymentQrImagePath"))

        // 3. Replace with JPG QR image -> old PNG file deleted
        val jpgBytes = createSampleQrImageBytes(300, 240, Bitmap.CompressFormat.JPEG)
        val jpgFile = createTempFile("owner_qr_new.jpg", jpgBytes)
        val replaced = repository.updateOwnerPaymentSettings(
            landlordId = uid,
            ownerName = "Rajesh Kulkarni",
            upiId = "rajesh.kulkarni@okhdfcbank",
            paymentInstructions = "Updated instructions",
            newQrSourceUriOrPath = Uri.fromFile(jpgFile).toString(),
            removeQrImage = false
        ).getOrThrow()

        assertEquals("image/jpeg", replaced.paymentQrMimeType)
        assertFalse("Old PNG file should be cleaned up on replacement", storedPng.exists())
        val storedJpg = File(replaced.paymentQrImagePath!!)
        assertTrue(storedJpg.exists())

        // 4. Remove QR image while keeping UPI ID -> falls back to GENERATED_UPI_QR
        val removed = repository.updateOwnerPaymentSettings(
            landlordId = uid,
            ownerName = "Rajesh Kulkarni",
            upiId = "rajesh.kulkarni@okhdfcbank",
            paymentInstructions = null,
            newQrSourceUriOrPath = null,
            removeQrImage = true
        ).getOrThrow()

        assertNull(removed.paymentQrImagePath)
        assertNull(removed.paymentQrFileName)
        assertFalse(storedJpg.exists())

        val resolvedAfterRemove = OwnerPaymentQrHelper.resolveQrForBill(context, removed)
        assertNotNull(resolvedAfterRemove)
        assertEquals(PaymentQrDisplayMode.GENERATED_UPI_QR, resolvedAfterRemove!!.mode)
        resolvedAfterRemove.bitmap.recycle()
    } }

    @Test
    fun `Auto Sync OFF saves payment details locally without failing or losing persistence`() { runBlocking {
        seedLandlord()
        securityManager.setAutoSyncEnabled(false)

        val result = repository.updateOwnerPaymentSettings(
            landlordId = uid,
            ownerName = "Offline Owner",
            upiId = "offlineowner@okaxis",
            paymentInstructions = "Offline save",
            newQrSourceUriOrPath = null,
            removeQrImage = false
        )
        assertTrue(result.isSuccess)
        val reloaded = db.landlordDao().getLandlord(uid)
        assertEquals("Offline Owner", reloaded?.paymentOwnerName)
        assertEquals("offlineowner@okaxis", reloaded?.paymentUpiId)
    } }

    @Test
    fun `bill PDF generation handles uploaded QR, auto UPI QR, unconfigured omission, multi-page overflow, and payment safety`() { runBlocking {
        val landlord = seedLandlord()
        val property = PropertyEntity(
            propertyId = "prop_1",
            landlordId = uid,
            propertyName = "Sunrise Heights",
            address = "Pune",
            propertyType = "Residential",
            totalUnits = 1,
            createdAt = 1_000L,
            updatedAt = 1_000L
        )
        val unit = UnitEntity(
            unitId = "unit_1",
            landlordId = uid,
            propertyId = property.propertyId,
            unitName = "Room 101",
            unitType = "Room",
            monthlyRentPaise = 700_000L,
            electricityRatePaise = 1_200L,
            meterApplicable = true,
            occupancyStatus = "OCCUPIED",
            createdAt = 1_000L,
            updatedAt = 1_000L
        )
        val tenant = TenantEntity(
            tenantId = "ten_1",
            landlordId = uid,
            fullName = "Suresh Patil",
            mobileNumber = "9823045123",
            createdAt = 1_000L,
            updatedAt = 1_000L
        )
        val bill = BillEntity(
            billId = "bill_1",
            landlordId = uid,
            billNumber = "RBB-2026-0101",
            propertyId = property.propertyId,
            unitId = unit.unitId,
            tenancyId = "tcy_1",
            tenantId = tenant.tenantId,
            billingPeriodStart = "2026-09-01",
            billingPeriodEnd = "2026-09-30",
            billDate = "2026-10-01",
            rentAmountPaise = 700_000L,
            electricityAmountPaise = 48_000L,
            previousOutstandingPaise = 0L,
            totalCurrentChargesPaise = 748_000L,
            totalPayablePaise = 748_000L,
            totalPaidPaise = 0L,
            remainingAmountPaise = 748_000L,
            status = "UNPAID",
            createdAt = 1_000L,
            updatedAt = 1_000L
        )
        db.propertyUnitDao().upsertProperty(property)
        db.propertyUnitDao().upsertUnit(unit)
        db.tenantTenancyDao().upsertTenant(tenant)
        db.billingPaymentDao().upsertBill(bill)

        // Case A: Neither QR nor UPI ID -> resolveQrForBill is null, PDF builds cleanly without QR section
        assertNull(OwnerPaymentQrHelper.resolveQrForBill(context, landlord))
        val pdfNoQr = pdfService.generateBillPdf(landlord, property, unit, tenant, bill, emptyList())
        assertTrue(pdfNoQr.exists() && pdfNoQr.length() > 100L)

        // Case B: UPI ID only -> resolves GENERATED_UPI_QR, PDF builds cleanly
        val landlordUpiOnly = landlord.copy(
            paymentOwnerName = "Rajesh Kulkarni",
            paymentUpiId = "rajesh@okhdfcbank",
            paymentInstructions = "Pay before 5th of the month"
        )
        val resolvedUpi = OwnerPaymentQrHelper.resolveQrForBill(context, landlordUpiOnly)
        assertEquals(PaymentQrDisplayMode.GENERATED_UPI_QR, resolvedUpi?.mode)
        resolvedUpi?.bitmap?.recycle()
        val pdfUpi = pdfService.generateBillPdf(landlordUpiOnly, property, unit, tenant, bill, emptyList())
        assertTrue(pdfUpi.exists() && pdfUpi.length() > 100L)

        // Case C: Uploaded QR image + 28 line items -> forces multi-page overflow cleanly
        val qrBytes = createSampleQrImageBytes(300, 300, Bitmap.CompressFormat.PNG)
        val persisted = AttachmentStorageManager.persistOwnerPaymentQrBytes(context, uid, qrBytes).getOrThrow()
        val landlordWithUpload = landlordUpiOnly.copy(
            paymentQrImagePath = persisted.file.absolutePath,
            paymentQrFileName = persisted.fileName,
            paymentQrMimeType = persisted.mimeType,
            paymentQrFileSize = persisted.fileSizeBytes,
            paymentQrSha256 = persisted.sha256
        )
        val longLineItems = (1..28).map { idx ->
            BillLineItemEntity(
                lineItemId = "li_$idx",
                landlordId = uid,
                billId = bill.billId,
                itemType = "ADJUSTMENT",
                description = "Charge Item #$idx",
                quantity = 1L,
                unitRatePaise = 10_000L,
                amountPaise = 10_000L
            )
        }
        val cardHeight = PdfExportService.computeScanPayCardHeight(
            hasOwnerName = true,
            hasUpiId = true,
            instructionLineCount = 2
        )
        assertTrue(PdfExportService.shouldBreakPageForScanPay(cardTopY = 650f, cardHeight = cardHeight))
        assertFalse(PdfExportService.shouldBreakPageForScanPay(cardTopY = 480f, cardHeight = cardHeight))

        val pdfMultiPage = pdfService.generateBillPdf(landlordWithUpload, property, unit, tenant, bill, longLineItems)
        assertTrue(pdfMultiPage.exists() && pdfMultiPage.length() > 100L)

        // Payment safety: generating bill PDF with QR NEVER marks bill paid or creates payment rows
        val billAfterPdf = db.billingPaymentDao().getBill(uid, bill.billId)!!
        assertEquals("UNPAID", billAfterPdf.status)
        assertEquals(0L, billAfterPdf.totalPaidPaise)
        assertEquals(748_000L, billAfterPdf.remainingAmountPaise)
        assertTrue(db.billingPaymentDao().getPayments(uid).isEmpty())
    } }

    @Test
    fun `complete ZIP backup and restore preserves Payment QR settings and QR binary after full wipe`() { runBlocking {
        seedLandlord()
        val qrBytes = createSampleQrImageBytes(256, 256, Bitmap.CompressFormat.PNG)
        val qrInput = createTempFile("backup_qr.png", qrBytes)

        val saved = repository.updateOwnerPaymentSettings(
            landlordId = uid,
            ownerName = "Rajesh Kulkarni",
            upiId = "rajesh.kulkarni@okhdfcbank",
            paymentInstructions = "Scan and pay rent via any UPI app",
            newQrSourceUriOrPath = Uri.fromFile(qrInput).toString(),
            removeQrImage = false
        ).getOrThrow()

        val zipManager = BackupZipManager(context, db, securityManager)
        val backupReport = zipManager.createCompleteZipBackup(uid).getOrThrow()
        assertTrue(backupReport.zipFile.exists())
        assertTrue(backupReport.zipVerified)
        assertTrue(backupReport.includedAttachmentsCount >= 1)

        // Verify ZIP archive contains payment_qr attachment & backup.json payment fields
        ZipFile(backupReport.zipFile).use { zf ->
            val manifest = JSONObject(zf.getInputStream(zf.getEntry("manifest.json")).readBytes().decodeToString())
            val attachments = manifest.getJSONArray("attachments")
            var foundQrEntry = false
            for (i in 0 until attachments.length()) {
                val entry = attachments.getJSONObject(i)
                if (entry.optString("sourceType") == "OWNER_PAYMENT_QR") {
                    foundQrEntry = true
                    assertEquals("payment_qr", entry.optString("fileCategory"))
                    assertEquals(saved.paymentQrSha256, entry.optString("checksum"))
                    assertNotNull(zf.getEntry(entry.optString("zipPath")))
                }
            }
            assertTrue("ZIP manifest must contain OWNER_PAYMENT_QR entry", foundQrEntry)

            val backupJson = JSONObject(zf.getInputStream(zf.getEntry("backup.json")).readBytes().decodeToString())
            val landlordJson = backupJson.getJSONObject("landlord")
            assertEquals("Rajesh Kulkarni", landlordJson.optString("paymentOwnerName"))
            assertEquals("rajesh.kulkarni@okhdfcbank", landlordJson.optString("paymentUpiId"))
            assertEquals("Scan and pay rent via any UPI app", landlordJson.optString("paymentInstructions"))
        }

        // Simulate full local wipe (clear QR files and clear payment fields in Room)
        AttachmentStorageManager.deleteOwnerPaymentQrFiles(context, uid)
        db.landlordDao().upsert(
            saved.copy(
                paymentOwnerName = null,
                paymentUpiId = null,
                paymentInstructions = null,
                paymentQrImagePath = null,
                paymentQrFileName = null,
                paymentQrMimeType = null,
                paymentQrFileSize = null,
                paymentQrSha256 = null
            )
        )
        assertNull(OwnerPaymentQrHelper.resolveQrForBill(context, db.landlordDao().getLandlord(uid)))

        // Restore from ZIP (OVERWRITE_EXISTING)
        val restoreReport = zipManager.restoreFromZipFile(
            landlordId = uid,
            zipFile = backupReport.zipFile,
            mode = RestoreMode.OVERWRITE_EXISTING,
            confirmOverwrite = true
        ).getOrThrow()

        assertTrue(restoreReport.attachmentsRestored >= 1)
        val restoredLandlord = db.landlordDao().getLandlord(uid)!!
        assertEquals("Rajesh Kulkarni", restoredLandlord.paymentOwnerName)
        assertEquals("rajesh.kulkarni@okhdfcbank", restoredLandlord.paymentUpiId)
        assertEquals("Scan and pay rent via any UPI app", restoredLandlord.paymentInstructions)
        assertEquals(saved.paymentQrSha256, restoredLandlord.paymentQrSha256)
        assertNotNull(restoredLandlord.paymentQrImagePath)
        val restoredFile = File(restoredLandlord.paymentQrImagePath!!)
        assertTrue(restoredFile.exists())
        assertArrayEquals(qrBytes, restoredFile.readBytes())

        val resolvedAfterRestore = OwnerPaymentQrHelper.resolveQrForBill(context, restoredLandlord)
        assertEquals(PaymentQrDisplayMode.UPLOADED_QR, resolvedAfterRestore?.mode)
        resolvedAfterRestore?.bitmap?.recycle()
    } }

    @Test
    fun `English, Hindi, and Marathi translations exist for all Payment QR and PDF SCAN & PAY strings`() {
        val requiredIds = listOf(
            R.string.payment_qr_settings_title,
            R.string.payment_qr_settings_subtitle,
            R.string.payment_qr_owner_name_label,
            R.string.payment_qr_upi_id_label,
            R.string.payment_qr_instructions_label,
            R.string.payment_qr_default_instructions,
            R.string.payment_qr_upload_gallery,
            R.string.payment_qr_scan_or_capture,
            R.string.payment_qr_replace,
            R.string.payment_qr_remove,
            R.string.payment_qr_save_button,
            R.string.payment_qr_saved_success,
            R.string.payment_qr_safety_note,
            R.string.pdf_scan_and_pay_title,
            R.string.pdf_scan_and_pay_owner,
            R.string.pdf_scan_and_pay_upi
        )

        val enTitle = localizedString("en", R.string.payment_qr_settings_title)
        val hiTitle = localizedString("hi", R.string.payment_qr_settings_title)
        val mrTitle = localizedString("mr", R.string.payment_qr_settings_title)

        assertTrue(enTitle.contains("Payment QR"))
        assertTrue(hiTitle != enTitle && hiTitle.isNotBlank())
        assertTrue(mrTitle != enTitle && mrTitle.isNotBlank())

        listOf("en", "hi", "mr").forEach { lang ->
            requiredIds.forEach { resId ->
                val value = localizedString(lang, resId)
                assertTrue("Missing/blank translation for $lang resId=$resId", value.isNotBlank())
            }
        }
    }

    @Test
    fun `Voice Assistant RECORD_AUDIO permission is completely removed from manifest`() {
        val pkgInfo = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS
        )
        val requested = pkgInfo.requestedPermissions?.toList().orEmpty()
        assertFalse(
            "RECORD_AUDIO permission should have been removed with Voice Assistant",
            requested.contains(android.Manifest.permission.RECORD_AUDIO)
        )
    }

    private fun localizedString(lang: String, resId: Int): String {
        val config = Configuration(context.resources.configuration)
        config.setLocale(Locale.forLanguageTag(lang))
        return context.createConfigurationContext(config).getString(resId)
    }
}
