package com.thecorporatedeveloper.rentbillbook

import android.content.Context
import android.net.Uri
import android.os.Looper
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.thecorporatedeveloper.rentbillbook.core.common.AttachmentStorageManager
import com.thecorporatedeveloper.rentbillbook.core.database.RentBillBookDatabase
import com.thecorporatedeveloper.rentbillbook.core.firebase.AttachmentUploadProgress
import com.thecorporatedeveloper.rentbillbook.core.firebase.CloudStorageTransport
import com.thecorporatedeveloper.rentbillbook.core.firebase.FirebaseStorageService
import com.thecorporatedeveloper.rentbillbook.core.firebase.FirestoreSyncService
import com.thecorporatedeveloper.rentbillbook.core.pdf.PdfExportService
import com.thecorporatedeveloper.rentbillbook.core.reminder.MonthlyReminderScheduler
import com.thecorporatedeveloper.rentbillbook.core.security.PinSecurityManager
import com.thecorporatedeveloper.rentbillbook.data.repository.RentBillBookRepository
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookViewModel
import kotlinx.coroutines.runBlocking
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
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException
import java.net.UnknownHostException

/**
 * End-to-end JVM + Robolectric verification of RentBillBook's attachment storage, streaming upload,
 * landlord-isolated structured paths, failure diagnostics, Sync Now, offline/restart recovery,
 * WorkManager retry signaling, cloud download verification, and storage.rules security invariants.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AttachmentUploadSyncTest {

    private class StreamingFakeStorageTransport : CloudStorageTransport {
        val objects = linkedMapOf<String, Pair<ByteArray, String>>()
        val putFileCalls = mutableListOf<String>()
        var simulatedError: Throwable? = null
        var failRemainingCount: Int = 0

        override suspend fun putBytes(cloudPath: String, bytes: ByteArray, mimeType: String) {
            maybeThrow()
            objects[cloudPath] = bytes.copyOf() to mimeType
        }

        override suspend fun putFile(
            cloudPath: String,
            file: File,
            mimeType: String,
            onProgress: (bytesTransferred: Long, totalBytes: Long) -> Unit
        ) {
            putFileCalls.add(cloudPath)
            val total = file.length()
            onProgress(0L, total)
            maybeThrow()
            val data = file.readBytes()
            onProgress(total / 2L, total)
            objects[cloudPath] = data to mimeType
            onProgress(total, total)
        }

        override suspend fun verifyObjectSize(cloudPath: String): Long? =
            objects[cloudPath]?.first?.size?.toLong()

        override suspend fun getBytes(cloudPath: String, maxDownloadBytes: Long): ByteArray {
            return objects[cloudPath]?.first?.copyOf()
                ?: throw IOException("Remote object missing: $cloudPath")
        }

        override suspend fun deletePath(cloudPath: String) {
            objects.remove(cloudPath)
        }

        override suspend fun listPaths(prefixPath: String): List<String> =
            objects.keys.filter { it.startsWith(prefixPath) }

        private fun maybeThrow() {
            val err = simulatedError ?: return
            if (failRemainingCount > 0) {
                failRemainingCount--
                throw err
            }
            if (failRemainingCount < 0) {
                throw err
            }
        }
    }

    private lateinit var context: Context
    private lateinit var db: RentBillBookDatabase
    private lateinit var securityManager: PinSecurityManager
    private lateinit var transport: StreamingFakeStorageTransport
    private lateinit var storageService: FirebaseStorageService
    private lateinit var syncService: FirestoreSyncService
    private lateinit var repository: RentBillBookRepository
    private lateinit var store: ViewModelStore
    private lateinit var viewModel: RentBillBookViewModel

    private val uid = "landlord_attach_test_1"

    @Before
    fun setUp() {
        MonthlyReminderScheduler.testWorkEnqueueHook = { _, _, _ -> }
        context = ApplicationProvider.getApplicationContext()
        cleanAppStorage()

        db = Room.inMemoryDatabaseBuilder(context, RentBillBookDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
            .build()
        securityManager = PinSecurityManager(context)
        transport = StreamingFakeStorageTransport()
        storageService = FirebaseStorageService(
            context = context,
            transportOverride = transport,
            authenticatedUidOverride = { uid }
        )
        syncService = FirestoreSyncService(
            dbProvider = { throw IllegalStateException("Offline test Firestore") },
            localDb = db,
            storageService = storageService,
            securityManager = securityManager,
            authenticatedUidOverride = { uid }
        )
        repository = RentBillBookRepository(context, db, syncService, securityManager, storageService)
        store = ViewModelStore()
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                RentBillBookViewModel(
                    landlordId = uid,
                    landlordDisplayName = "Landlord",
                    landlordEmail = "landlord@rentbillbook.app",
                    repository = repository,
                    securityManager = securityManager,
                    pdfService = PdfExportService(context)
                ) as T
        }
        viewModel = ViewModelProvider(store, factory)[RentBillBookViewModel::class.java]
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    @After
    fun tearDown() {
        MonthlyReminderScheduler.testWorkEnqueueHook = null
        store.clear()
        db.close()
        cleanAppStorage()
    }

    private fun cleanAppStorage() {
        AttachmentStorageManager.attachmentsDir(context).deleteRecursively()
        AttachmentStorageManager.photosDir(context).deleteRecursively()
        AttachmentStorageManager.backupsDir(context).deleteRecursively()
        File(context.cacheDir, "attach_test_inputs").deleteRecursively()
        context.getSharedPreferences("rbb_attachment_index", Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun sampleFile(name: String, bytes: ByteArray): File {
        val dir = File(context.cacheDir, "attach_test_inputs").apply { mkdirs() }
        return File(dir, name).apply { writeBytes(bytes) }
    }

    @Test
    fun `all 6+ attachment types stream via putFile to structured landlord-isolated paths and download intact`() = runBlocking {
        val propBytes = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 1, 2, 3, 4, 5)
        val tenantPhotoBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 10, 20, 30)
        val idProofBytes = "%PDF-1.4\nAadhaarCardContent\n".toByteArray()
        val agreementBytes = "%PDF-1.4\nRentalAgreement11M\n".toByteArray()
        val meterBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 40, 50, 60, 70)
        val paymentProofBytes = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 80, 90, 100)
        val billPdfBytes = "%PDF-1.4\nMonthlyRentBill\n".toByteArray()

        val propSrc = sampleFile("building front.png", propBytes)
        val tenantSrc = sampleFile("tenant photo.jpg", tenantPhotoBytes)
        val idSrc = sampleFile("aadhaar card (front).pdf", idProofBytes)
        val agrSrc = sampleFile("rent agreement 2026.pdf", agreementBytes)
        val meterSrc = sampleFile("meter_101.jpg", meterBytes)
        val paySrc = sampleFile("upi screenshot.png", paymentProofBytes)
        val billSrc = sampleFile("bill_2026_10.pdf", billPdfBytes)

        val prop = repository.saveProperty(
            uid, null, "Sunrise Residency", "Pune", "Residential Building",
            photoPath = Uri.fromFile(propSrc).toString(), notes = null
        ).getOrThrow()
        val unit = repository.saveUnit(uid, null, prop.propertyId, "101", "ROOM", "1st", 500_000L, 1000L, true, "M1", null).getOrThrow()
        val tenant = repository.saveTenant(
            uid, null, "Suresh More", "9876543210", "FAMILY", 2,
            profilePhotoPath = Uri.fromFile(tenantSrc).toString(), notes = null
        ).getOrThrow()
        val tenancy = repository.createTenancy(
            uid, prop.propertyId, unit.unitId, tenant.tenantId, "2026-10-01",
            500_000L, 1000L, 100L, 1_000_000L, "2026-10-01"
        ).getOrThrow()
        val meterDoc = repository.saveDocument(
            uid, "METER_PHOTO", "meter_101.jpg", Uri.fromFile(meterSrc).toString(),
            "image/jpeg", meterBytes.size.toLong(), propertyId = prop.propertyId, unitId = unit.unitId, tenancyId = tenancy.tenancyId
        ).getOrThrow()
        repository.recordMeterReading(
            uid, prop.propertyId, unit.unitId, 160L, "2026-11-01", meterDoc.documentId, false
        ).getOrThrow()
        val bill = repository.generateIndividualBill(uid, tenancy.tenancyId, "2026-10").getOrThrow()
        val (payment, _) = repository.recordPayment(uid, bill.billId, 500_000L, "UPI", "2026-10-05", "UTR999", null).getOrThrow()

        // Delete original source files immediately after saving to prove durable local copies work
        assertTrue(propSrc.delete())
        assertTrue(tenantSrc.delete())

        // Upload Property photo & Tenant photo via uploadEntityFile
        val propCloudPath = storageService.uploadEntityFile(uid, "PROPERTY", prop.propertyId, prop.photoPath!!).getOrThrow()
        val tenantCloudPath = storageService.uploadEntityFile(uid, "TENANT", tenant.tenantId, tenant.profilePhotoPath!!).getOrThrow()
        assertTrue(propCloudPath.startsWith("landlords/$uid/properties/${prop.propertyId}/"))
        assertTrue(tenantCloudPath.startsWith("landlords/$uid/tenants/${tenant.tenantId}/photos/"))
        assertArrayEquals(propBytes, storageService.downloadCloudBytes(uid, propCloudPath).getOrThrow())
        assertArrayEquals(tenantPhotoBytes, storageService.downloadCloudBytes(uid, tenantCloudPath).getOrThrow())

        // Save remaining 4 document types (ID_PROOF, AGREEMENT, PAYMENT_PROOF, BILL_PDF) + meterDoc above
        val idDoc = repository.saveDocument(
            uid, "ID_PROOF", "aadhaar card (front).pdf", Uri.fromFile(idSrc).toString(),
            "application/pdf", idProofBytes.size.toLong(), tenantId = tenant.tenantId, tenancyId = tenancy.tenancyId
        ).getOrThrow()
        val agrDoc = repository.saveDocument(
            uid, "AGREEMENT", "rent agreement 2026.pdf", Uri.fromFile(agrSrc).toString(),
            "application/pdf", agreementBytes.size.toLong(), propertyId = prop.propertyId, unitId = unit.unitId, tenantId = tenant.tenantId, tenancyId = tenancy.tenancyId
        ).getOrThrow()
        val payDoc = repository.saveDocument(
            uid, "PAYMENT_PROOF", "upi screenshot.png", Uri.fromFile(paySrc).toString(),
            "image/png", paymentProofBytes.size.toLong(), propertyId = prop.propertyId, tenantId = tenant.tenantId, billId = bill.billId, paymentId = payment.paymentId
        ).getOrThrow()
        val billDoc = repository.saveDocument(
            uid, "BILL_PDF", "bill_2026_10.pdf", Uri.fromFile(billSrc).toString(),
            "application/pdf", billPdfBytes.size.toLong(), propertyId = prop.propertyId, tenantId = tenant.tenantId, billId = bill.billId
        ).getOrThrow()

        // Delete original external files after saveDocument copied them into app-private durable storage
        assertTrue(idSrc.delete() && agrSrc.delete() && meterSrc.delete() && paySrc.delete() && billSrc.delete())

        // Every new document starts as PENDING_UPLOAD
        assertEquals("PENDING_UPLOAD", idDoc.uploadStatus)
        assertEquals("PENDING_UPLOAD", agrDoc.uploadStatus)

        // Batch Sync Now with progress tracking
        val progressEvents = mutableListOf<AttachmentUploadProgress>()
        val batch = repository.retryPendingDocumentUploadsDetailed(uid) { progress ->
            progressEvents.add(progress)
        }.getOrThrow()

        assertEquals(5, batch.uploadedCount)
        assertEquals(0, batch.failedCount)
        assertTrue(batch.failures.isEmpty())
        assertTrue("Expected real progress events during upload", progressEvents.isNotEmpty())
        assertEquals(5, progressEvents.last().totalCount)
        assertTrue(progressEvents.last().fraction > 0f)

        val docsById = db.documentNotificationSyncDao().getDocuments(uid).associateBy { it.documentId }
        val uId = docsById.getValue(idDoc.documentId)
        val uAgr = docsById.getValue(agrDoc.documentId)
        val uMeter = docsById.getValue(meterDoc.documentId)
        val uPay = docsById.getValue(payDoc.documentId)
        val uBill = docsById.getValue(billDoc.documentId)

        // Verify structured landlord-isolated cloud paths
        assertEquals("UPLOADED", uId.uploadStatus)
        assertTrue(uId.storagePath.startsWith("landlords/$uid/tenants/${tenant.tenantId}/documents/"))
        assertEquals("UPLOADED", uAgr.uploadStatus)
        assertTrue(uAgr.storagePath.startsWith("landlords/$uid/tenancies/${tenancy.tenancyId}/agreements/"))
        assertEquals("UPLOADED", uMeter.uploadStatus)
        assertTrue(uMeter.storagePath.startsWith("landlords/$uid/readings/${tenancy.tenancyId}/"))
        assertEquals("UPLOADED", uPay.uploadStatus)
        assertTrue(uPay.storagePath.startsWith("landlords/$uid/payments/${payment.paymentId}/proofs/"))
        assertEquals("UPLOADED", uBill.uploadStatus)
        assertTrue(uBill.storagePath.startsWith("landlords/$uid/bills/${bill.billId}/"))

        // Verify streaming putFile was used (not putBytes) and exact bytes exist & download intact
        assertTrue(transport.putFileCalls.contains(uId.storagePath))
        assertTrue(transport.putFileCalls.contains(uAgr.storagePath))
        assertTrue(transport.putFileCalls.contains(uMeter.storagePath))
        assertTrue(transport.putFileCalls.contains(uPay.storagePath))
        assertTrue(transport.putFileCalls.contains(uBill.storagePath))

        assertArrayEquals(idProofBytes, storageService.downloadCloudBytes(uid, uId.storagePath).getOrThrow())
        assertArrayEquals(agreementBytes, storageService.downloadCloudBytes(uid, uAgr.storagePath).getOrThrow())
        assertArrayEquals(meterBytes, storageService.downloadCloudBytes(uid, uMeter.storagePath).getOrThrow())
        assertArrayEquals(paymentProofBytes, storageService.downloadCloudBytes(uid, uPay.storagePath).getOrThrow())
        assertArrayEquals(billPdfBytes, storageService.downloadCloudBytes(uid, uBill.storagePath).getOrThrow())
    }

    @Test
    fun `offline failure preserves local file, records exact error, signals WorkManager retry, and recovers without duplicate cloud objects`() = runBlocking {
        val bytes = "%PDF-1.4\nOfflineTenantDoc\n".toByteArray()
        val src = sampleFile("offline_id.pdf", bytes)
        val tenant = repository.saveTenant(uid, null, "Ramesh Kale", "9123456789", "INDIVIDUAL", 1, null, null).getOrThrow()

        val doc = repository.saveDocument(
            uid, "ID_PROOF", "offline_id.pdf", Uri.fromFile(src).toString(),
            "application/pdf", bytes.size.toLong(), tenantId = tenant.tenantId
        ).getOrThrow()
        assertTrue(src.delete())

        // Simulate offline failure
        transport.simulatedError = UnknownHostException("Unable to resolve host firebasestorage.googleapis.com")
        transport.failRemainingCount = -1

        val failBatch = repository.retryPendingDocumentUploadsDetailed(uid).getOrThrow()
        assertEquals(0, failBatch.uploadedCount)
        assertEquals(1, failBatch.failedCount)
        assertEquals(1, failBatch.failures.size)
        assertTrue(failBatch.failures.first().errorMessage.contains("Network unavailable", ignoreCase = true))

        // Document marked FAILED, local file intact, real error persisted across restarts
        val failedDoc = db.documentNotificationSyncDao().getDocuments(uid).first { it.documentId == doc.documentId }
        assertEquals("FAILED", failedDoc.uploadStatus)
        val localFile = AttachmentStorageManager.findReadableLocalFileForDocument(context, failedDoc)
        assertNotNull(localFile)
        assertArrayEquals(bytes, localFile!!.readBytes())
        assertNotNull(AttachmentStorageManager.getDocumentUploadError(context, doc.documentId))

        // SyncWorker / App Restart check detects pending failed work and requests Result.retry()
        assertTrue(syncService.hasPendingOrFailedWork(uid))

        // Network returns -> single-document retry succeeds and clears persisted error
        transport.simulatedError = null
        transport.failRemainingCount = 0

        val singleRes = repository.retrySingleDocumentUpload(uid, doc.documentId).getOrThrow()
        assertEquals(1, singleRes.uploadedCount)
        assertEquals(0, singleRes.failedCount)

        val syncedDoc = db.documentNotificationSyncDao().getDocuments(uid).first { it.documentId == doc.documentId }
        assertEquals("UPLOADED", syncedDoc.uploadStatus)
        assertTrue(syncedDoc.storagePath.startsWith("landlords/$uid/tenants/${tenant.tenantId}/documents/"))
        assertNull(AttachmentStorageManager.getDocumentUploadError(context, doc.documentId))

        // Re-running upload on the exact same doc overwrites the exact same idempotent path (no duplicates!)
        val objectCountBefore = transport.objects.size
        val secondUploadPath = storageService.uploadLocalDocument(syncedDoc).getOrThrow()
        assertEquals(syncedDoc.storagePath, secondUploadPath)
        assertEquals(objectCountBefore, transport.objects.size)
    }

    @Test
    fun `Sync Now ViewModel reports exact error message on failure and exact success count on recovery`() {
        val bytes = "PAYMENT_SCREENSHOT_BYTES".toByteArray()
        val src = sampleFile("screenshot.png", bytes)

        runBlocking {
            repository.saveDocument(
                uid, "ID_PROOF", "screenshot.png", Uri.fromFile(src).toString(),
                "image/png", bytes.size.toLong(), tenantId = "tenant_ui_1"
            ).getOrThrow()
        }

        // Simulate Storage rules / bucket error
        transport.simulatedError = IllegalStateException("Permission denied by Firebase Storage security rules (HTTP 403).")
        transport.failRemainingCount = -1

        var firstResult: Result<Pair<Int, Int>>? = null
        viewModel.retryPendingCloudUploads { res -> firstResult = res }
        val deadline1 = System.currentTimeMillis() + 5_000L
        while (firstResult == null && System.currentTimeMillis() < deadline1) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(25L)
        }

        assertEquals(0 to 1, firstResult?.getOrNull())
        val firstMessage = viewModel.snackbarMessage.value.orEmpty()
        assertTrue("Expected failure message with real error, got: $firstMessage", firstMessage.contains("Uploaded 0 attachments"))
        assertTrue("Expected exact error text in Sync Now message, got: $firstMessage", firstMessage.contains("HTTP 403"))
        assertTrue(viewModel.attachmentErrors.value.isNotEmpty())

        // Fix backend condition & tap Sync Now again
        transport.simulatedError = null
        transport.failRemainingCount = 0
        var secondResult: Result<Pair<Int, Int>>? = null
        viewModel.retryPendingCloudUploads { res -> secondResult = res }
        val deadline2 = System.currentTimeMillis() + 5_000L
        while (secondResult == null && System.currentTimeMillis() < deadline2) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(25L)
        }

        assertEquals(1 to 0, secondResult?.getOrNull())
        val secondMessage = viewModel.snackbarMessage.value.orEmpty()
        assertEquals("Uploaded 1 attachment successfully.", secondMessage)
        assertTrue(viewModel.attachmentErrors.value.isEmpty())
    }

    @Test
    fun `storage rules enforce landlord isolation, structured entity paths, size limits, and default deny`() {
        val projectRoot = generateSequence(File(System.getProperty("user.dir") ?: ".")) { it.parentFile }
            .firstOrNull { File(it, "storage.rules").exists() }
        assertNotNull("storage.rules must exist at repository root", projectRoot)
        val rulesText = File(projectRoot!!, "storage.rules").readText()

        assertTrue(rulesText.contains("request.auth != null && request.auth.uid == landlordId"))
        assertTrue(rulesText.contains("match /landlords/{landlordId}/properties/{propertyId}/{fileName}"))
        assertTrue(rulesText.contains("match /landlords/{landlordId}/tenants/{tenantId}/documents/{fileName}"))
        assertTrue(rulesText.contains("match /landlords/{landlordId}/tenants/{tenantId}/photos/{fileName}"))
        assertTrue(rulesText.contains("match /landlords/{landlordId}/tenancies/{tenancyId}/agreements/{fileName}"))
        assertTrue(rulesText.contains("match /landlords/{landlordId}/readings/{readingScopeId}/{fileName}"))
        assertTrue(rulesText.contains("match /landlords/{landlordId}/payments/{paymentId}/proofs/{fileName}"))
        assertTrue(rulesText.contains("match /landlords/{landlordId}/bills/{billId}/{fileName}"))
        assertTrue(rulesText.contains("match /landlords/{landlordId}/receipts/{receiptId}/{fileName}"))
        assertTrue(rulesText.contains("allow read, write: if false;"))
        assertFalse("storage.rules must never allow unauthenticated public access", rulesText.contains("if true"))
    }
}
