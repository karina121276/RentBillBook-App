package com.thecorporatedeveloper.rentbillbook

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.thecorporatedeveloper.rentbillbook.core.backup.BackupZipManager
import com.thecorporatedeveloper.rentbillbook.core.backup.RestoreMode
import com.thecorporatedeveloper.rentbillbook.core.database.RentBillBookDatabase
import com.thecorporatedeveloper.rentbillbook.core.database.SyncQueueEntity
import com.thecorporatedeveloper.rentbillbook.core.designsystem.SyncStatusBanner
import com.thecorporatedeveloper.rentbillbook.core.firebase.FirestoreSyncGateway
import com.thecorporatedeveloper.rentbillbook.core.firebase.FirestoreSyncService
import com.thecorporatedeveloper.rentbillbook.core.firebase.RemoteDocument
import com.thecorporatedeveloper.rentbillbook.core.firebase.RemoteTransaction
import com.thecorporatedeveloper.rentbillbook.core.firebase.SyncReconciliationEngine
import com.thecorporatedeveloper.rentbillbook.core.security.PinSecurityManager
import com.thecorporatedeveloper.rentbillbook.data.repository.RentBillBookRepository
import com.thecorporatedeveloper.rentbillbook.domain.model.SyncStateLabel
import com.thecorporatedeveloper.rentbillbook.domain.model.SyncSummary
import com.thecorporatedeveloper.rentbillbook.domain.usecase.BillingEngine
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookUiState
import com.thecorporatedeveloper.rentbillbook.feature.payments.PaymentHistoryFilters
import com.thecorporatedeveloper.rentbillbook.feature.payments.PaymentHistoryScreen
import com.thecorporatedeveloper.rentbillbook.feature.payments.PaymentSyncBadgeState
import com.thecorporatedeveloper.rentbillbook.ui.theme.RentBillBookTheme
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Date

/**
 * In-memory Firestore gateway for JVM Robolectric tests that enforces RentBillBook's
 * firestore.rules schema keys, bill balance invariants, allocation immutability,
 * and Firestore transaction read-before-write semantics.
 */
private class InMemoryFirestoreSyncGateway : FirestoreSyncGateway {

    // Map<path, MutableMap<String, Any?>> where path is "landlords/{id}" or "landlords/{id}/{col}/{docId}"
    val store = LinkedHashMap<String, MutableMap<String, Any?>>()

    private fun pathOf(landlordId: String, collection: String?, docId: String): String =
        if (collection == null) "landlords/$landlordId" else "landlords/$landlordId/$collection/$docId"

    private fun resolveValues(data: Map<String, Any>, existing: Map<String, Any?>? = null): MutableMap<String, Any?> {
        val out = existing?.toMutableMap() ?: LinkedHashMap()
        val nowTs = Timestamp(Date())
        for ((k, v) in data) {
            when {
                v == FieldValue.serverTimestamp() -> out[k] = nowTs
                v == FieldValue.delete() -> out.remove(k)
                else -> out[k] = v
            }
        }
        return out
    }

    private fun enforceRulesOnWrite(collection: String?, data: Map<String, Any?>, isCreate: Boolean) {
        when (collection) {
            "bills" -> {
                val allowed = setOf(
                    "landlordId", "billNumber", "propertyId", "unitId", "tenantId", "tenancyId",
                    "billingPeriodStart", "billingPeriodEnd", "billDate",
                    "rentAmountPaise", "electricityAmountPaise", "previousOutstandingPaise",
                    "totalCurrentChargesPaise", "totalPayablePaise", "totalPaidPaise",
                    "remainingAmountPaise", "status", "calculationSnapshot",
                    "correctionVersion", "createdAt", "updatedAt"
                )
                require(data.keys.all { it in allowed }) { "Disallowed bill keys: ${data.keys - allowed}" }
                val payable = (data["totalPayablePaise"] as Number).toLong()
                val paid = (data["totalPaidPaise"] as Number).toLong()
                val rem = (data["remainingAmountPaise"] as Number).toLong()
                require(paid in 0L..payable) { "Invalid bill totalPaidPaise=$paid vs totalPayablePaise=$payable" }
                require(rem == payable - paid) { "Invalid bill remainingAmountPaise=$rem != $payable - $paid" }
                require(data["status"] in setOf("NOT_PAID", "PARTIALLY_PAID", "PAID")) { "Invalid bill status" }
            }
            "payments" -> {
                val allowed = setOf(
                    "landlordId", "paymentNumber", "tenantId", "unitId", "billId",
                    "amountPaise", "paymentMethod", "paymentDate", "recordedAt",
                    "transactionReference", "notes", "proofDocumentId", "syncStatus",
                    "paymentStatus", "receiptId", "idempotencyKey", "createdAt", "updatedAt"
                )
                require(data.keys.all { it in allowed }) { "Disallowed payment keys: ${data.keys - allowed}" }
                val amount = (data["amountPaise"] as Number).toLong()
                require(amount > 0L) { "Payment amount must be > 0" }
            }
            "paymentAllocations" -> {
                require(isCreate) { "firestore.rules forbids updates to paymentAllocations" }
                val allowed = setOf("landlordId", "paymentId", "originalBillId", "allocatedAmountPaise", "createdAt")
                require(data.keys.all { it in allowed }) { "Disallowed allocation keys: ${data.keys - allowed}" }
                val amt = (data["allocatedAmountPaise"] as Number).toLong()
                require(amt > 0L) { "Allocation amount must be > 0" }
            }
            "billLineItems" -> {
                require(isCreate) { "firestore.rules forbids updates to billLineItems" }
                val allowed = setOf(
                    "landlordId", "billId", "itemType", "description",
                    "quantity", "unitRatePaise", "amountPaise", "referenceId", "createdAt"
                )
                require(data.keys.all { it in allowed }) { "Disallowed billLineItem keys: ${data.keys - allowed}" }
            }
        }
    }

    fun docsIn(landlordId: String, collection: String): Map<String, Map<String, Any?>> {
        val prefix = "landlords/$landlordId/$collection/"
        return store.entries
            .filter { it.key.startsWith(prefix) }
            .associate { it.key.removePrefix(prefix) to it.value.toMap() }
    }

    fun clearBusinessCollections(landlordId: String) {
        val keepRoot = "landlords/$landlordId"
        val keepDevices = "landlords/$landlordId/devices/"
        store.keys.removeAll { it != keepRoot && !it.startsWith(keepDevices) }
    }

    override suspend fun getDoc(landlordId: String, collection: String?, docId: String): RemoteDocument {
        val data = store[pathOf(landlordId, collection, docId)]
        return if (data == null) {
            RemoteDocument(id = docId, exists = false)
        } else {
            RemoteDocument(id = docId, exists = true, data = data.toMap())
        }
    }

    override suspend fun listCollection(landlordId: String, collection: String): List<RemoteDocument> {
        val prefix = "landlords/$landlordId/$collection/"
        return store.entries
            .filter { it.key.startsWith(prefix) }
            .map { RemoteDocument(id = it.key.removePrefix(prefix), exists = true, data = it.value.toMap()) }
    }

    override suspend fun queryWhereEqual(
        landlordId: String,
        collection: String,
        field: String,
        value: Any
    ): List<RemoteDocument> {
        return listCollection(landlordId, collection).filter { it.data[field] == value }
    }

    override suspend fun queryWhereIn(
        landlordId: String,
        collection: String,
        field: String,
        values: List<String>
    ): List<RemoteDocument> {
        val set = values.toSet()
        return listCollection(landlordId, collection).filter { it.data[field] in set }
    }

    override suspend fun setDoc(landlordId: String, collection: String?, docId: String, data: Map<String, Any>) {
        val resolved = resolveValues(data)
        enforceRulesOnWrite(collection, resolved, isCreate = true)
        store[pathOf(landlordId, collection, docId)] = resolved
    }

    override suspend fun updateDoc(landlordId: String, collection: String?, docId: String, data: Map<String, Any>) {
        val path = pathOf(landlordId, collection, docId)
        val existing = store[path] ?: error("Document does not exist for update: $path")
        val resolved = resolveValues(data, existing)
        enforceRulesOnWrite(collection, resolved, isCreate = false)
        store[path] = resolved
    }

    override suspend fun deleteDoc(landlordId: String, collection: String?, docId: String) {
        store.remove(pathOf(landlordId, collection, docId))
    }

    override suspend fun deleteCollectionBatch(landlordId: String, collection: String) {
        val prefix = "landlords/$landlordId/$collection/"
        store.keys.removeAll { it.startsWith(prefix) }
    }

    override suspend fun <T> runTransaction(landlordId: String, block: (RemoteTransaction) -> T): T {
        val stagedWrites = mutableListOf<() -> Unit>()
        var hasWritten = false
        val tx = object : RemoteTransaction {
            override fun getDoc(collection: String?, docId: String): RemoteDocument {
                require(!hasWritten) { "Firestore transactions require all reads before any writes!" }
                val data = store[pathOf(landlordId, collection, docId)]
                return if (data == null) {
                    RemoteDocument(id = docId, exists = false)
                } else {
                    RemoteDocument(id = docId, exists = true, data = data.toMap())
                }
            }

            override fun setDoc(collection: String?, docId: String, data: Map<String, Any>) {
                hasWritten = true
                stagedWrites.add {
                    val resolved = resolveValues(data)
                    enforceRulesOnWrite(collection, resolved, isCreate = true)
                    store[pathOf(landlordId, collection, docId)] = resolved
                }
            }

            override fun updateDoc(collection: String?, docId: String, data: Map<String, Any>) {
                hasWritten = true
                stagedWrites.add {
                    val path = pathOf(landlordId, collection, docId)
                    val existing = store[path] ?: error("Missing doc in tx update: $path")
                    val resolved = resolveValues(data, existing)
                    enforceRulesOnWrite(collection, resolved, isCreate = false)
                    store[path] = resolved
                }
            }
        }
        val result = block(tx)
        stagedWrites.forEach { it() }
        return result
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class BackupRestorePaymentSyncTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: RentBillBookDatabase
    private lateinit var securityManager: PinSecurityManager
    private lateinit var gateway: InMemoryFirestoreSyncGateway
    private lateinit var syncService: FirestoreSyncService
    private lateinit var repository: RentBillBookRepository

    private val uid = "landlord_repro_001"
    private lateinit var deviceId: String

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, RentBillBookDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        securityManager = PinSecurityManager(context)
        deviceId = runBlocking { securityManager.getOrCreateDeviceId() }
        gateway = InMemoryFirestoreSyncGateway()
        syncService = FirestoreSyncService(
            dbProvider = { error("Should use gatewayOverride in tests") },
            localDb = db,
            securityManager = securityManager,
            authenticatedUidOverride = { uid },
            gatewayOverride = gateway
        )
        repository = RentBillBookRepository(context, db, syncService, securityManager)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private data class SeededThreeMonthScenario(
        val propertyId: String,
        val unitId: String,
        val tenantId: String,
        val tenancyId: String,
        val billIds: List<String>,
        val paymentIds: List<String>,
        val allocationIds: List<String>
    )

    /**
     * Reproduces the exact user dataset:
     * Room 101 with 3 monthly bills & 3 payments totaling ₹14,040:
     * - 8 Oct 2026: ₹4,080 (408,000 paise)
     * - 4 Nov 2026: ₹5,000 (500,000 paise)
     * - 1 Dec 2026: ₹4,960 (496,000 paise)
     */
    private suspend fun seedUserScenarioAndSync(): SeededThreeMonthScenario {
        repository.ensureLandlordProfileAndDevice(uid, "Landlord Owner", "owner@rentbillbook.app")
        val prop = repository.saveProperty(
            uid, null, "Sunrise Heights", "12 MG Road", "Residential Building", 4, 2, null, null
        ).getOrThrow()
        val unit = repository.saveUnit(
            uid, null, prop.propertyId, "Room 101", "ROOM", "1",
            monthlyRentPaise = 400_000L, // ₹4,000 base rent
            electricityRatePaise = 800L, // ₹8/unit
            meterApplicable = true, meterNumber = "M-101", notes = null
        ).getOrThrow()
        val tenant = repository.saveTenant(
            uid, null, "Mangesh Sharma", "9876543210", "INDIVIDUAL", 1, null, null
        ).getOrThrow()
        val tenancy = repository.createTenancy(
            uid, prop.propertyId, unit.unitId, tenant.tenantId,
            moveInDate = "2026-09-01",
            monthlyRentPaise = 400_000L,
            electricityRatePaise = 800L,
            initialMeterReading = 100L,
            depositAmountPaise = 800_000L,
            depositReceivedDate = "2026-09-01",
            depositStatus = "PAID",
            notes = null
        ).getOrThrow()

        // Month 1 (Oct 2026): Rent ₹4,000 + 10 units * ₹8 = ₹80 => ₹4,080
        val rOct = repository.recordMeterReadingForPeriod(
            landlordId = uid, propertyId = prop.propertyId, unitId = unit.unitId, tenancyId = tenancy.tenancyId,
            periodStart = "2026-09-01", periodEnd = "2026-10-01",
            currentReading = 110L, readingDate = "2026-10-01"
        ).getOrThrow()
        val billOct = repository.generateIndividualBillForPeriod(
            uid, tenancy.tenancyId, "2026-09-01", "2026-10-01", rOct
        ).getOrThrow()
        assertEquals(408_000L, billOct.totalPayablePaise)
        val (payOct, _) = repository.recordPayment(
            uid, billOct.billId, 408_000L, "UPI", "2026-10-08",
            "UTR-OCT-101", "Oct rent & electricity", "idem_oct_4080"
        ).getOrThrow()

        // Month 2 (Nov 2026): Rent ₹4,000 + 125 units * ₹8 = ₹1,000 => ₹5,000
        val rNov = repository.recordMeterReadingForPeriod(
            landlordId = uid, propertyId = prop.propertyId, unitId = unit.unitId, tenancyId = tenancy.tenancyId,
            periodStart = "2026-10-01", periodEnd = "2026-11-01",
            currentReading = 235L, readingDate = "2026-11-01"
        ).getOrThrow()
        val billNov = repository.generateIndividualBillForPeriod(
            uid, tenancy.tenancyId, "2026-10-01", "2026-11-01", rNov
        ).getOrThrow()
        assertEquals(500_000L, billNov.totalPayablePaise)
        val (payNov, _) = repository.recordPayment(
            uid, billNov.billId, 500_000L, "UPI", "2026-11-04",
            "UTR-NOV-101", "Nov rent & electricity", "idem_nov_5000"
        ).getOrThrow()

        // Month 3 (Dec 2026): Rent ₹4,000 + 120 units * ₹8 = ₹960 => ₹4,960
        val rDec = repository.recordMeterReadingForPeriod(
            landlordId = uid, propertyId = prop.propertyId, unitId = unit.unitId, tenancyId = tenancy.tenancyId,
            periodStart = "2026-11-01", periodEnd = "2026-12-01",
            currentReading = 355L, readingDate = "2026-12-01"
        ).getOrThrow()
        val billDec = repository.generateIndividualBillForPeriod(
            uid, tenancy.tenancyId, "2026-11-01", "2026-12-01", rDec
        ).getOrThrow()
        assertEquals(496_000L, billDec.totalPayablePaise)
        val (payDec, _) = repository.recordPayment(
            uid, billDec.billId, 496_000L, "CASH", "2026-12-01",
            "CASH-DEC-101", "Dec rent & electricity", "idem_dec_4960"
        ).getOrThrow()

        val initialSync = syncService.syncAll(uid, deviceId)
        assertTrue("Initial sync should succeed: ${initialSync.exceptionOrNull()}", initialSync.isSuccess)

        val allocIds = db.billingPaymentDao().getAllocations(uid).map { it.allocationId }.sorted()
        assertEquals(3, allocIds.size)

        return SeededThreeMonthScenario(
            propertyId = prop.propertyId,
            unitId = unit.unitId,
            tenantId = tenant.tenantId,
            tenancyId = tenancy.tenancyId,
            billIds = listOf(billOct.billId, billNov.billId, billDec.billId),
            paymentIds = listOf(payOct.paymentId, payNov.paymentId, payDec.paymentId),
            allocationIds = allocIds
        )
    }

    private suspend fun wipeLocalDatabaseKeepingLandlordAndDevice() {
        db.billingPaymentDao().clearBillLineItems(uid)
        db.billingPaymentDao().clearAllocations(uid)
        db.billingPaymentDao().clearReceipts(uid)
        db.billingPaymentDao().clearPayments(uid)
        db.billingPaymentDao().clearBills(uid)
        db.electricityDao().clearReadings(uid)
        db.electricityDao().clearRateHistory(uid)
        db.propertyUnitDao().clearMeters(uid)
        db.tenantTenancyDao().clearDeposits(uid)
        db.reminderDao().clearReminders(uid)
        db.tenantTenancyDao().clearTenancies(uid)
        db.tenantTenancyDao().clearTenants(uid)
        db.propertyUnitDao().clearUnits(uid)
        db.propertyUnitDao().clearProperties(uid)
        db.documentNotificationSyncDao().clearDocuments(uid)
        db.documentNotificationSyncDao().clearNotifications(uid)
        db.documentNotificationSyncDao().clearAuditLogs(uid)
        db.documentNotificationSyncDao().clearSyncQueue(uid)
    }

    @Test
    fun exactUserScenario_zipBackupWipeRestoreAndSync_syncsAll3PaymentsAndAllocationsWithZeroConflicts() = runBlocking {
        val seeded = seedUserScenarioAndSync()

        // 1. Create complete ZIP backup
        val backupReport = repository.createCompleteZipBackup(uid, recordTimestamp = false).getOrThrow()
        assertEquals(3, backupReport.recordCounts.bills)
        assertEquals(3, backupReport.recordCounts.payments)
        assertEquals(3, backupReport.recordCounts.paymentAllocations)
        val zipBytes = backupReport.zipFile.readBytes()

        // 2. Wipe ALL local Room data AND wipe Firestore business data (full clean reinstall + restore)
        wipeLocalDatabaseKeepingLandlordAndDevice()
        gateway.clearBusinessCollections(uid)
        assertEquals(0, db.billingPaymentDao().getPayments(uid).size)
        assertEquals(0, gateway.docsIn(uid, "payments").size)

        // 3. Inspect and restore ZIP backup
        val inspection = repository.inspectAnyBackupBytes(uid, backupReport.fileName, zipBytes).getOrThrow()
        val restoreReport = repository.restoreFromInspectedBackup(
            landlordId = uid,
            inspection = inspection,
            mode = RestoreMode.MERGE_KEEP_EXISTING,
            confirmOverwrite = false
        ).getOrThrow()

        assertTrue(restoreReport.verifiedInDatabase)
        assertTrue(restoreReport.reconciliationReport.isFinanciallyConsistent)
        assertEquals(3, restoreReport.reconciliationReport.totalBillsRestored)
        assertEquals(3, restoreReport.reconciliationReport.totalPaymentsRestored)
        assertEquals(3, restoreReport.reconciliationReport.totalAllocationsRestored)
        assertEquals(1_404_000L, restoreReport.reconciliationReport.totalPaymentAmountPaise)
        assertEquals(1_404_000L, restoreReport.reconciliationReport.totalAllocatedAmountPaise)
        assertEquals(0L, restoreReport.reconciliationReport.totalOutstandingPaise)

        // Before sync: payments MUST be PENDING_SYNC (never falsely SYNCED) and allocations MUST be queued
        val restoredPaymentsBeforeSync = db.billingPaymentDao().getPayments(uid)
        assertEquals(3, restoredPaymentsBeforeSync.size)
        assertTrue(restoredPaymentsBeforeSync.all { it.syncStatus == "PENDING_SYNC" })
        val queueBeforeSync = db.documentNotificationSyncDao().getAllSyncQueueItems(uid)
        assertEquals(3, queueBeforeSync.count { it.entityType == "PAYMENT" })
        assertEquals(3, queueBeforeSync.count { it.entityType == "PAYMENT_ALLOCATION" })
        assertTrue(queueBeforeSync.any { it.entityType == "BILL_LINE_ITEM" })

        // 4. Sync restored backup to Firestore
        val syncRes = syncService.syncAll(uid, deviceId)
        assertTrue("Post-restore sync must succeed: ${syncRes.exceptionOrNull()}", syncRes.isSuccess)

        // 5. Verify Firestore contents match original IDs, amounts, allocations, and bill balances
        val remotePayments = gateway.docsIn(uid, "payments")
        val remoteAllocations = gateway.docsIn(uid, "paymentAllocations")
        val remoteBills = gateway.docsIn(uid, "bills")
        val remoteLineItems = gateway.docsIn(uid, "billLineItems")

        assertEquals(seeded.paymentIds.toSet(), remotePayments.keys)
        assertEquals(seeded.allocationIds.toSet(), remoteAllocations.keys)
        assertEquals(seeded.billIds.toSet(), remoteBills.keys)
        assertTrue(remoteLineItems.isNotEmpty())

        val remoteTotalPayments = remotePayments.values.sumOf { (it["amountPaise"] as Number).toLong() }
        val remoteTotalAllocations = remoteAllocations.values.sumOf { (it["allocatedAmountPaise"] as Number).toLong() }
        assertEquals(1_404_000L, remoteTotalPayments)
        assertEquals(1_404_000L, remoteTotalAllocations)
        assertTrue(remotePayments.values.all { it["syncStatus"] == "SYNCED" && it["paymentStatus"] == "ACCEPTED" })
        assertTrue(remoteBills.values.all {
            (it["remainingAmountPaise"] as Number).toLong() == 0L && it["status"] == "PAID"
        })

        // 6. Verify Room state & zero queue conflicts/pending items
        val queueAfterSync = db.documentNotificationSyncDao().getAllSyncQueueItems(uid)
        assertEquals(0, queueAfterSync.count { it.syncStatus == "NEEDS_ATTENTION" })
        assertEquals(0, queueAfterSync.count { it.syncStatus == "SYNC_FAILED" })
        assertEquals(0, queueAfterSync.count { it.syncStatus == "PENDING_SYNC" })

        val localPaymentsAfterSync = db.billingPaymentDao().getPayments(uid)
        assertEquals(3, localPaymentsAfterSync.size)
        assertTrue(localPaymentsAfterSync.all { it.syncStatus == "SYNCED" && it.paymentStatus == "ACCEPTED" })
        assertTrue(localPaymentsAfterSync.any { it.notes == "Oct rent & electricity" })

        val pendingIdsAfterSync = PaymentHistoryFilters.pendingSyncPaymentIds(queueAfterSync)
        val summaryAfterSync = PaymentHistoryFilters.buildSummary(localPaymentsAfterSync, pendingIdsAfterSync)
        assertEquals(1_404_000L, summaryAfterSync.totalReceivedPaise)
        assertEquals(3, summaryAfterSync.receivedCount)
        assertEquals(0, summaryAfterSync.pendingSyncCount)

        // 7. Re-run sync (simulating app restart) -> strict idempotency, zero duplicates
        val restartSync = syncService.syncAll(uid, deviceId)
        assertTrue(restartSync.isSuccess)
        assertEquals(3, gateway.docsIn(uid, "payments").size)
        assertEquals(3, gateway.docsIn(uid, "paymentAllocations").size)
        assertEquals(1_404_000L, gateway.docsIn(uid, "payments").values.sumOf { (it["amountPaise"] as Number).toLong() })
    }

    @Test
    fun alreadyAffectedLiveAccount_billsPaidOnServerWithZeroPaymentsAndStuckConflicts_repairsSafely() = runBlocking {
        val seeded = seedUserScenarioAndSync()

        // Simulate the EXACT buggy live state from user's screenshots:
        // - Firestore has properties, units, tenants, tenancies, and 3 bills already marked PAID (remainingAmountPaise = 0)
        // - Firestore has ZERO payments and ZERO paymentAllocations (because earlier sync failed with ₹0 conflict)
        // - Local Room has all 3 payments stuck in PENDING_SYNC and 3 NEEDS_ATTENTION conflict rows
        gateway.deleteCollectionBatch(uid, "payments")
        gateway.deleteCollectionBatch(uid, "paymentAllocations")
        assertEquals(3, gateway.docsIn(uid, "bills").size)
        assertTrue(gateway.docsIn(uid, "bills").values.all { (it["remainingAmountPaise"] as Number).toLong() == 0L })
        assertEquals(0, gateway.docsIn(uid, "payments").size)
        assertEquals(0, gateway.docsIn(uid, "paymentAllocations").size)

        db.documentNotificationSyncDao().clearSyncQueue(uid)
        val localPayments = db.billingPaymentDao().getPayments(uid)
        localPayments.forEach { pay ->
            db.billingPaymentDao().upsertPayment(pay.copy(syncStatus = "PENDING_SYNC"))
            db.documentNotificationSyncDao().enqueueSync(
                SyncQueueEntity(
                    operationId = "stuck_${pay.paymentId}",
                    landlordId = uid,
                    entityType = "PAYMENT",
                    entityId = pay.paymentId,
                    operationType = "CREATE",
                    payload = JSONObject().apply {
                        put("paymentNumber", pay.paymentNumber)
                        put("tenantId", pay.tenantId)
                        put("unitId", pay.unitId)
                        put("billId", pay.billId)
                        put("amountPaise", pay.amountPaise)
                        put("paymentMethod", pay.paymentMethod)
                        put("paymentDate", pay.paymentDate)
                        put("recordedAt", pay.recordedAt)
                        if (pay.transactionReference != null) put("transactionReference", pay.transactionReference)
                        if (pay.notes != null) put("notes", pay.notes)
                        put("paymentStatus", pay.paymentStatus)
                        if (pay.receiptId != null) put("receiptId", pay.receiptId)
                        put("idempotencyKey", pay.idempotencyKey)
                    }.toString(),
                    createdAt = System.currentTimeMillis(),
                    retryCount = 1,
                    syncStatus = "NEEDS_ATTENTION",
                    lastError = "Multi-device conflict: Payment of ₹5000.0 exceeds remaining server balance of ₹0.0."
                )
            )
        }

        // Run safe repair & reconciliation (creates safety backup + re-evaluates NEEDS_ATTENTION + uploads allocations)
        val repairRes = repository.repairAndReconcilePaymentSync(uid)
        assertTrue("Safe repair must succeed: ${repairRes.exceptionOrNull()}", repairRes.isSuccess)

        // All 3 original payments & 3 original allocations are now on Firestore with exact totals!
        assertEquals(seeded.paymentIds.toSet(), gateway.docsIn(uid, "payments").keys)
        assertEquals(seeded.allocationIds.toSet(), gateway.docsIn(uid, "paymentAllocations").keys)
        assertEquals(1_404_000L, gateway.docsIn(uid, "payments").values.sumOf { (it["amountPaise"] as Number).toLong() })

        val queueAfter = db.documentNotificationSyncDao().getAllSyncQueueItems(uid)
        assertEquals(0, queueAfter.count { it.syncStatus == "NEEDS_ATTENTION" })
        assertEquals(0, queueAfter.count { it.syncStatus == "PENDING_SYNC" })
        assertTrue(db.billingPaymentDao().getPayments(uid).all { it.syncStatus == "SYNCED" })
    }

    @Test
    fun genuineMultiDeviceDuplicatePaymentConflict_isStillRejectedWithIntegerPaiseFormatting() = runBlocking {
        val seeded = seedUserScenarioAndSync()
        assertEquals(3, gateway.docsIn(uid, "payments").size)
        assertEquals(3, gateway.docsIn(uid, "paymentAllocations").size)

        // Device B attempts to push a SECOND distinct ₹5,000 payment against the already-paid Nov bill
        val conflictingPaymentId = "pay_device_b_conflict"
        db.documentNotificationSyncDao().enqueueSync(
            SyncQueueEntity(
                operationId = "op_conflict_b",
                landlordId = uid,
                entityType = "PAYMENT",
                entityId = conflictingPaymentId,
                operationType = "CREATE",
                payload = JSONObject().apply {
                    put("paymentNumber", "PAY-2026-9999")
                    put("tenantId", seeded.tenantId)
                    put("unitId", seeded.unitId)
                    put("billId", seeded.billIds[1])
                    put("amountPaise", 500_000L)
                    put("paymentMethod", "UPI")
                    put("paymentDate", "2026-11-05")
                    put("recordedAt", "2026-11-05T10:00:00Z")
                    put("paymentStatus", "PENDING")
                    put("idempotencyKey", "idem_distinct_device_b_conflict")
                }.toString(),
                createdAt = System.currentTimeMillis(),
                retryCount = 0,
                syncStatus = "PENDING_SYNC"
            )
        )

        syncService.syncAll(uid, deviceId)

        // Conflicting payment MUST NOT be written to Firestore and MUST be flagged NEEDS_ATTENTION
        assertFalse(conflictingPaymentId in gateway.docsIn(uid, "payments").keys)
        assertEquals(3, gateway.docsIn(uid, "payments").size)

        val conflictRow = db.documentNotificationSyncDao().getAllSyncQueueItems(uid)
            .firstOrNull { it.entityId == conflictingPaymentId }
        assertNotNull(conflictRow)
        assertEquals("NEEDS_ATTENTION", conflictRow!!.syncStatus)
        // Integer-paise MoneyFormatter formatting (no floating-point ₹5000.0)
        assertTrue("Expected formatted ₹5,000 in: ${conflictRow.lastError}", conflictRow.lastError!!.contains("₹5,000"))
        assertTrue("Expected formatted ₹0 in: ${conflictRow.lastError}", conflictRow.lastError.contains("₹0"))
        assertFalse("Must not contain floating point .0: ${conflictRow.lastError}", conflictRow.lastError.contains("5000.0"))
    }

    @Test
    fun multiBillCarryForwardPartialPayment_backupRestoreAndSync_preservesExactOutstandingWithoutDoubleCounting() = runBlocking {
        repository.ensureLandlordProfileAndDevice(uid, "Owner", "owner@rentbillbook.app")
        val prop = repository.saveProperty(uid, null, "Lake View", "Addr", "Apartment", 2, 1, null, null).getOrThrow()
        val unit = repository.saveUnit(uid, null, prop.propertyId, "Room 201", "ROOM", "2", 500_000L, 1000L, false, null, null).getOrThrow()
        val tenant = repository.saveTenant(uid, null, "Riya Patel", "9999988888", "INDIVIDUAL", 1, null, null).getOrThrow()
        val tenancy = repository.createTenancy(
            uid, prop.propertyId, unit.unitId, tenant.tenantId,
            "2026-09-01", 500_000L, 1000L, 0L, 0L, null, "UNPAID", null
        ).getOrThrow()

        // Month 1: ₹5,000 unpaid
        val b1 = repository.generateIndividualBillForPeriod(uid, tenancy.tenancyId, "2026-09-01", "2026-10-01", null).getOrThrow()
        // Month 2: ₹5,000 rent + ₹5,000 carried forward = ₹10,000 payable
        val b2 = repository.generateIndividualBillForPeriod(uid, tenancy.tenancyId, "2026-10-01", "2026-11-01", null).getOrThrow()
        assertEquals(500_000L, b2.previousOutstandingPaise)
        assertEquals(1_000_000L, b2.totalPayablePaise)

        // Single partial payment of ₹7,000 allocates ₹5,000 -> b1, ₹2,000 -> b2 (remaining ₹3,000)
        val (pay, _) = repository.recordPayment(
            uid, b2.billId, 700_000L, "BANK_TRANSFER", "2026-11-02", "REF-7000", null, "idem_multi_7000"
        ).getOrThrow()

        val jsonBackup = repository.createJsonBackup(uid)
        wipeLocalDatabaseKeepingLandlordAndDevice()
        gateway.clearBusinessCollections(uid)

        // Restore via legacy JSON backup path
        val restoreRes = repository.restoreFromJsonBackup(uid, jsonBackup)
        assertTrue("Legacy JSON restore must succeed: ${restoreRes.exceptionOrNull()}", restoreRes.isSuccess)

        val syncRes = syncService.syncAll(uid, deviceId)
        assertTrue("Sync after legacy JSON restore must succeed: ${syncRes.exceptionOrNull()}", syncRes.isSuccess)

        val remoteBills = gateway.docsIn(uid, "bills")
        val remoteB1 = remoteBills[b1.billId]!!
        val remoteB2 = remoteBills[b2.billId]!!
        assertEquals("PAID", remoteB1["status"])
        assertEquals(0L, (remoteB1["remainingAmountPaise"] as Number).toLong())
        assertEquals("PARTIALLY_PAID", remoteB2["status"])
        assertEquals(700_000L, (remoteB2["totalPaidPaise"] as Number).toLong())
        assertEquals(300_000L, (remoteB2["remainingAmountPaise"] as Number).toLong())

        // Verify 2 allocations synced and authoritative tenant outstanding is strictly ₹3,000
        assertEquals(1, gateway.docsIn(uid, "payments").size)
        assertEquals(2, gateway.docsIn(uid, "paymentAllocations").size)
        val localBills = db.billingPaymentDao().getBills(uid)
        val localAllocs = db.billingPaymentDao().getAllocations(uid)
        assertEquals(300_000L, BillingEngine.computeTenantOutstandingPaise(localBills, localAllocs))
        assertEquals("SYNCED", db.billingPaymentDao().getPayment(uid, pay.paymentId)?.syncStatus)
    }

    @Test
    fun missingParentBillOnFirestore_defersPaymentAsPendingSyncNotConflict_andSyncsWhenBillArrives() = runBlocking {
        val seeded = seedUserScenarioAndSync()

        // Simulate missing bill on Firestore for a brand-new payment queue item
        val missingBillId = "bill_not_synced_yet"
        val deferredPayId = "pay_waiting_for_bill"
        db.documentNotificationSyncDao().enqueueSync(
            SyncQueueEntity(
                operationId = "op_deferred_pay",
                landlordId = uid,
                entityType = "PAYMENT",
                entityId = deferredPayId,
                operationType = "CREATE",
                payload = JSONObject().apply {
                    put("paymentNumber", "PAY-2026-8888")
                    put("tenantId", seeded.tenantId)
                    put("unitId", seeded.unitId)
                    put("billId", missingBillId)
                    put("amountPaise", 100_000L)
                    put("paymentMethod", "CASH")
                    put("paymentDate", "2026-12-10")
                    put("recordedAt", "2026-12-10T10:00:00Z")
                    put("paymentStatus", "PENDING")
                    put("idempotencyKey", "idem_deferred_8888")
                }.toString(),
                createdAt = System.currentTimeMillis(),
                retryCount = 0,
                syncStatus = "PENDING_SYNC"
            )
        )

        syncService.syncAll(uid, deviceId)

        val deferredRow = db.documentNotificationSyncDao().getAllSyncQueueItems(uid)
            .firstOrNull { it.entityId == deferredPayId }
        assertNotNull(deferredRow)
        // Must remain PENDING_SYNC (deferred), NOT NEEDS_ATTENTION and NOT SYNCED
        assertEquals("PENDING_SYNC", deferredRow!!.syncStatus)
        assertFalse(deferredPayId in gateway.docsIn(uid, "payments").keys)

        // Now create the missing bill on Firestore and sync again -> deferred payment succeeds automatically!
        gateway.setDoc(
            uid,
            "bills",
            missingBillId,
            mapOf(
                "landlordId" to uid,
                "billNumber" to "BILL-2026-0099",
                "propertyId" to seeded.propertyId,
                "unitId" to seeded.unitId,
                "tenantId" to seeded.tenantId,
                "tenancyId" to seeded.tenancyId,
                "billingPeriodStart" to "2026-12-01",
                "billingPeriodEnd" to "2027-01-01",
                "billDate" to "2026-12-05",
                "rentAmountPaise" to 100_000L,
                "electricityAmountPaise" to 0L,
                "previousOutstandingPaise" to 0L,
                "totalCurrentChargesPaise" to 100_000L,
                "totalPayablePaise" to 100_000L,
                "totalPaidPaise" to 0L,
                "remainingAmountPaise" to 100_000L,
                "status" to "NOT_PAID",
                "correctionVersion" to 1,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )

        syncService.syncAll(uid, deviceId)

        assertTrue(deferredPayId in gateway.docsIn(uid, "payments").keys)
        val syncedRow = db.documentNotificationSyncDao().getAllSyncQueueItems(uid)
            .firstOrNull { it.entityId == deferredPayId }
        assertEquals("SYNCED", syncedRow!!.syncStatus)
        assertNull(syncedRow.lastError)
    }

    @Test
    fun paymentHistoryUiAndDashboardBanner_separateFinancialAndSyncStatusAndClearConflictBannerAfterSync() = runBlocking {
        val seeded = seedUserScenarioAndSync()
        val backupReport = repository.createCompleteZipBackup(uid, recordTimestamp = false).getOrThrow()
        val zipBytes = backupReport.zipFile.readBytes()

        wipeLocalDatabaseKeepingLandlordAndDevice()
        gateway.clearBusinessCollections(uid)
        val inspection = repository.inspectAnyBackupBytes(uid, backupReport.fileName, zipBytes).getOrThrow()
        repository.restoreFromInspectedBackup(uid, inspection, RestoreMode.MERGE_KEEP_EXISTING, false).getOrThrow()

        // Before sync: UI must show financial status (Received) AND sync status (Pending Sync) separately
        val preSyncPayments = db.billingPaymentDao().getPayments(uid)
        val preSyncQueue = db.documentNotificationSyncDao().getAllSyncQueueItems(uid)
        val prePendingIds = PaymentHistoryFilters.pendingSyncPaymentIds(preSyncQueue)
        assertEquals(3, prePendingIds.size)
        assertTrue(preSyncPayments.all {
            PaymentHistoryFilters.syncBadgeState(it, prePendingIds) == PaymentSyncBadgeState.PENDING_SYNC
        })

        // Sync now -> verify Payment History shows Received (3), Pending Sync (0), and Dashboard banner clears conflict
        syncService.syncAll(uid, deviceId)
        val postPayments = db.billingPaymentDao().getPayments(uid)
        val postUnits = db.propertyUnitDao().getAllUnits(uid)
        val postTenants = db.tenantTenancyDao().getTenants(uid)
        val postQueue = db.documentNotificationSyncDao().getAllSyncQueueItems(uid)

        val stateAfterSync = RentBillBookUiState(
            units = postUnits,
            tenants = postTenants,
            payments = postPayments,
            syncQueue = postQueue,
            syncSummary = SyncSummary(
                state = SyncStateLabel.SYNCED,
                pendingCount = 0,
                failedCount = 0,
                attentionCount = 0,
                lastError = null
            ),
            isInitialLoading = false
        )

        composeRule.setContent {
            RentBillBookTheme {
                PaymentHistoryScreen(
                    propertyIdFilter = null,
                    tenantIdFilter = null,
                    state = stateAfterSync,
                    onBack = null,
                    onOpenPaymentDetails = {},
                    onRecordPayment = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("₹14,040").assertIsDisplayed()
        composeRule.onNodeWithText("Received (3)").assertIsDisplayed()
        composeRule.onNodeWithText("Pending Sync (0)").assertIsDisplayed()
        // Zero cards should display Pending Sync badge once synced
        assertEquals(0, composeRule.onAllNodesWithText("Pending Sync").fetchSemanticsNodes().size - 1) // Only the summary card label remains

        // Verify SyncReconciliationEngine priority ordering explicitly puts parents before children
        val priorityOrder = listOf(
            "LANDLORD", "DEVICE", "PROPERTY", "UNIT", "TENANT", "TENANCY",
            "METER_READING", "BILL", "BILL_LINE_ITEM", "PAYMENT", "PAYMENT_ALLOCATION", "RECEIPT"
        ).map { SyncReconciliationEngine.queuePriority(it, "CREATE") }
        assertEquals(priorityOrder.sorted(), priorityOrder)
        assertTrue(
            SyncReconciliationEngine.queuePriority("PAYMENT", "CREATE") <
                SyncReconciliationEngine.queuePriority("PAYMENT_ALLOCATION", "CREATE")
        )
        assertTrue(
            SyncReconciliationEngine.queuePriority("BILL", "CREATE") <
                SyncReconciliationEngine.queuePriority("PAYMENT", "CREATE")
        )
    }

    @Test
    fun dashboardSyncStatusBanner_displaysSyncedAndNoConflictTextWhenReconciled() {
        composeRule.setContent {
            RentBillBookTheme {
                SyncStatusBanner(
                    syncSummary = SyncSummary(
                        state = SyncStateLabel.SYNCED,
                        pendingCount = 0,
                        failedCount = 0,
                        attentionCount = 0,
                        lastError = null
                    ),
                    onSyncNow = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("sync_status_banner").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithText("Multi-device conflict", substring = true).fetchSemanticsNodes().size)
    }

    @Test
    fun autoSyncScenarios_defaultOn_disablePausesSync_reenableSyncsSafely_manualSyncAndBackupRestore() = runBlocking {
        // Scenario A: Auto Sync is ON by default
        assertTrue("Auto Sync must be ON by default", securityManager.isAutoSyncEnabled())
        repository.ensureLandlordProfileAndDevice(uid, "Owner", "owner@rentbillbook.app")
        val propA = repository.saveProperty(uid, null, "Sunrise Heights", "MG Road", "Apartment", 4, 2, null, null).getOrThrow()
        syncService.syncAll(uid, deviceId)
        assertTrue("Property created while Auto Sync ON must sync to Firestore", propA.propertyId in gateway.docsIn(uid, "properties").keys)

        // Scenario B: Switch Auto Sync OFF -> local CRUD saves in Room & SyncQueue, zero Firestore uploads
        repository.setAutoSyncEnabled(uid, false)
        assertFalse("Auto Sync must be persisted as OFF", securityManager.isAutoSyncEnabled())

        val propB = repository.saveProperty(uid, null, "Lotus Residency", "Station Road", "Apartment", 2, 1, null, null).getOrThrow()
        val unitB = repository.saveUnit(uid, null, propB.propertyId, "Room 101", "ROOM", "1", 500_000L, 1000L, false, null, null).getOrThrow()
        val tenantB = repository.saveTenant(uid, null, "Amit Sharma", "9876543210", "INDIVIDUAL", 2, null, null).getOrThrow()
        val tenancyB = repository.createTenancy(
            uid, propB.propertyId, unitB.unitId, tenantB.tenantId,
            "2026-10-01", 500_000L, 1000L, 0L, 0L, null, "UNPAID", null
        ).getOrThrow()
        val billB = repository.generateIndividualBillForPeriod(uid, tenancyB.tenancyId, "2026-10-01", "2026-11-01", null).getOrThrow()
        val (payB, _) = repository.recordPayment(
            uid, billB.billId, 500_000L, "UPI", "2026-10-05", "UTR-OFF-1", "Paid while Auto Sync OFF", "idem_off_1"
        ).getOrThrow()

        // Verify all records exist locally in Room
        assertNotNull(db.propertyUnitDao().getProperty(uid, propB.propertyId))
        assertNotNull(db.billingPaymentDao().getBill(uid, billB.billId))
        assertNotNull(db.billingPaymentDao().getPayment(uid, payB.paymentId))

        // Attempt automatic sync entry points -> must be skipped while Auto Sync is OFF
        val skippedRes = repository.syncNow(uid, allowWhenAutoSyncDisabled = false).getOrThrow()
        assertEquals(0, skippedRes)
        assertFalse("Property created while Auto Sync OFF must not auto-upload", propB.propertyId in gateway.docsIn(uid, "properties").keys)
        assertFalse("Bill created while Auto Sync OFF must not auto-upload", billB.billId in gateway.docsIn(uid, "bills").keys)
        assertFalse("Payment created while Auto Sync OFF must not auto-upload", payB.paymentId in gateway.docsIn(uid, "payments").keys)

        // Pending queue items must remain preserved (not deleted and not marked SYNCED)
        val pendingWhileOff = db.documentNotificationSyncDao().getReconcilableSyncItems(uid)
        assertTrue("Pending queue items must be retained while Auto Sync is OFF", pendingWhileOff.isNotEmpty())

        // Scenario F: Create complete ZIP backup and restore while Auto Sync is OFF
        val backupReport = repository.createCompleteZipBackup(uid, recordTimestamp = true).getOrThrow()
        val inspection = repository.inspectAnyBackupBytes(uid, backupReport.fileName, backupReport.zipFile.readBytes()).getOrThrow()
        repository.restoreFromInspectedBackup(
            landlordId = uid,
            inspection = inspection,
            mode = RestoreMode.MERGE_KEEP_EXISTING,
            confirmOverwrite = false
        ).getOrThrow()
        assertFalse("Auto Sync preference must remain OFF after backup restore", securityManager.isAutoSyncEnabled())
        assertFalse("No automatic Firestore sync must run during restore while Auto Sync is OFF", propB.propertyId in gateway.docsIn(uid, "properties").keys)

        // Scenario C: Switch Auto Sync ON again -> pending records synchronize in dependency-aware order without duplicates
        repository.setAutoSyncEnabled(uid, true)
        assertTrue("Auto Sync must be ON after re-enabling", securityManager.isAutoSyncEnabled())
        val syncedCount = repository.syncNow(uid).getOrThrow()
        assertTrue("Pending items must process when Auto Sync is re-enabled", syncedCount > 0)
        assertTrue(propB.propertyId in gateway.docsIn(uid, "properties").keys)
        assertTrue(unitB.unitId in gateway.docsIn(uid, "units").keys)
        assertTrue(tenantB.tenantId in gateway.docsIn(uid, "tenants").keys)
        assertTrue(tenancyB.tenancyId in gateway.docsIn(uid, "tenancies").keys)
        assertTrue(billB.billId in gateway.docsIn(uid, "bills").keys)
        assertTrue(payB.paymentId in gateway.docsIn(uid, "payments").keys)
        assertEquals(0, db.documentNotificationSyncDao().getReconcilableSyncItems(uid).size)

        // Scenario E: Manual Sync when Auto Sync is OFF only runs when allowWhenAutoSyncDisabled = true
        repository.setAutoSyncEnabled(uid, false)
        val propManual = repository.saveProperty(uid, null, "Manual Sync Villa", "Hill Road", "House", 1, 1, null, null).getOrThrow()
        repository.syncNow(uid, allowWhenAutoSyncDisabled = false).getOrThrow()
        assertFalse(propManual.propertyId in gateway.docsIn(uid, "properties").keys)
        repository.syncNow(uid, allowWhenAutoSyncDisabled = true).getOrThrow()
        assertTrue("Explicit manual Sync Now must upload pending records while keeping Auto Sync OFF", propManual.propertyId in gateway.docsIn(uid, "properties").keys)
        assertFalse("Auto Sync must remain OFF after one-time manual sync", securityManager.isAutoSyncEnabled())
    }
}
