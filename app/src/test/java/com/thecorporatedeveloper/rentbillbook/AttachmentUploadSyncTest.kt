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
import com.thecorporatedeveloper.rentbillbook.core.firebase.FirestoreSyncService
import com.thecorporatedeveloper.rentbillbook.core.pdf.PdfExportService
import com.thecorporatedeveloper.rentbillbook.core.reminder.MonthlyReminderScheduler
import com.thecorporatedeveloper.rentbillbook.core.security.PinSecurityManager
import com.thecorporatedeveloper.rentbillbook.data.repository.RentBillBookRepository
import com.thecorporatedeveloper.rentbillbook.domain.model.SyncStateLabel
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookViewModel
import kotlinx.coroutines.flow.first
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

/**
 * End-to-end JVM + Robolectric verification of RentBillBook's durable local-only attachment
 * storage: streaming copy into app-private filesDir, readable previews/open URIs across source
 * deletion, clean deletion, Firestore metadata queueing without Firebase Storage, and zero
 * false sync-failed states.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AttachmentUploadSyncTest {

    private lateinit var context: Context
    private lateinit var db: RentBillBookDatabase
    private lateinit var securityManager: PinSecurityManager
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
        syncService = FirestoreSyncService(
            dbProvider = { throw IllegalStateException("Offline test Firestore") },
            localDb = db,
            securityManager = securityManager,
            authenticatedUidOverride = { uid }
        )
        repository = RentBillBookRepository(context, db, syncService, securityManager)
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
        context.getSharedPreferences("rbb_attachment_local_index", Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun sampleFile(name: String, bytes: ByteArray): File {
        val dir = File(context.cacheDir, "attach_test_inputs").apply { mkdirs() }
        return File(dir, name).apply { writeBytes(bytes) }
    }

    @Test
    fun `all 7 attachment types persist durably in local app-private storage as LOCAL_ONLY and survive source deletion`() = runBlocking {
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

        // Delete all external source files immediately to confirm durable app-private local storage
        assertTrue(propSrc.delete() && tenantSrc.delete())
        assertTrue(idSrc.delete() && agrSrc.delete() && meterSrc.delete() && paySrc.delete() && billSrc.delete())

        // Verify property & tenant photos remain intact locally
        val localPropPhoto = AttachmentStorageManager.resolvePhotoModel(context, prop.photoPath, "property", prop.propertyId) as? File
        val localTenantPhoto = AttachmentStorageManager.resolvePhotoModel(context, tenant.profilePhotoPath, "tenant", tenant.tenantId) as? File
        assertNotNull(localPropPhoto)
        assertNotNull(localTenantPhoto)
        assertArrayEquals(propBytes, localPropPhoto!!.readBytes())
        assertArrayEquals(tenantPhotoBytes, localTenantPhoto!!.readBytes())

        // Every document is saved strictly as LOCAL_ONLY with readable local file & intact bytes
        val expectedByDoc = listOf(
            idDoc to idProofBytes,
            agrDoc to agreementBytes,
            meterDoc to meterBytes,
            payDoc to paymentProofBytes,
            billDoc to billPdfBytes
        )
        expectedByDoc.forEach { (doc, expectedBytes) ->
            assertEquals("LOCAL_ONLY", doc.uploadStatus)
            assertFalse(doc.storagePath.startsWith("landlords/"))
            assertTrue(AttachmentStorageManager.hasReadableLocalFile(context, doc))
            val localFile = AttachmentStorageManager.findReadableLocalFileForDocument(context, doc)
            assertNotNull(localFile)
            assertArrayEquals(expectedBytes, localFile!!.readBytes())
            assertNotNull(AttachmentStorageManager.resolveOpenUri(context, doc))
        }
    }

    @Test
    fun `deleting a document removes both Room metadata and local app-private file cleanly`() = runBlocking {
        val bytes = "%PDF-1.4\nDeleteMe\n".toByteArray()
        val src = sampleFile("delete_me.pdf", bytes)
        val tenant = repository.saveTenant(uid, null, "Ramesh Kale", "9123456789", "INDIVIDUAL", 1, null, null).getOrThrow()

        val doc = repository.saveDocument(
            uid, "ID_PROOF", "delete_me.pdf", Uri.fromFile(src).toString(),
            "application/pdf", bytes.size.toLong(), tenantId = tenant.tenantId
        ).getOrThrow()
        assertTrue(src.delete())

        val storedFile = AttachmentStorageManager.findReadableLocalFileForDocument(context, doc)
        assertNotNull(storedFile)
        assertTrue(storedFile!!.exists())

        repository.deleteDocument(uid, doc.documentId)

        assertTrue(db.documentNotificationSyncDao().getDocuments(uid).none { it.documentId == doc.documentId })
        assertFalse(storedFile.exists())
        assertNull(AttachmentStorageManager.findReadableLocalFileForDocument(context, doc))
    }

    @Test
    fun `LOCAL_ONLY documents do not trigger SYNC_FAILED or pending cloud work when Firestore queue is clean`() = runBlocking {
        val bytes = "LOCAL_ONLY_RECEIPT_PROOF".toByteArray()
        val src = sampleFile("proof.png", bytes)
        repository.saveDocument(
            uid, "PAYMENT_PROOF", "proof.png", Uri.fromFile(src).toString(),
            "image/png", bytes.size.toLong()
        ).getOrThrow()

        // Mark Firestore sync queue entries synced (simulating successful Firestore metadata sync)
        val dao = db.documentNotificationSyncDao()
        dao.getPendingSyncItems(uid).forEach { q ->
            dao.updateSyncItemStatus(q.operationId, "SYNCED", q.retryCount, null)
        }

        assertFalse("LOCAL_ONLY attachments must not block SyncWorker", syncService.hasPendingOrFailedWork(uid))

        val state = viewModel.uiState.first { it.documents.isNotEmpty() && !it.isInitialLoading }
        assertEquals(SyncStateLabel.SYNCED, state.syncSummary.state)
        assertEquals(0, state.syncSummary.pendingCount)
        assertEquals(0, state.syncSummary.failedCount)
        assertNull(state.syncSummary.lastError)
    }

    @Test
    fun `Firebase Storage files and rules are completely removed from project`() {
        val projectRoot = generateSequence(File(System.getProperty("user.dir") ?: ".")) { it.parentFile }
            .firstOrNull { File(it, "settings.gradle.kts").exists() }
        assertNotNull(projectRoot)
        assertFalse("storage.rules must be removed", File(projectRoot!!, "storage.rules").exists())
        assertFalse(
            "FirebaseStorageService.kt must be removed",
            File(projectRoot, "app/src/main/java/com/thecorporatedeveloper/rentbillbook/core/firebase/FirebaseStorageService.kt").exists()
        )
        val firebaseJson = File(projectRoot, "firebase.json").readText()
        assertFalse("firebase.json must not declare storage rules", firebaseJson.contains("\"storage\""))
        assertTrue("firebase.json must preserve firestore rules", firebaseJson.contains("\"firestore\""))
    }
}
