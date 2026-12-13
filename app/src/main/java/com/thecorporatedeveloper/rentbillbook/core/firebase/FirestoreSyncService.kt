package com.thecorporatedeveloper.rentbillbook.core.firebase

import android.content.Context
import com.thecorporatedeveloper.rentbillbook.R
import com.thecorporatedeveloper.rentbillbook.core.database.AuditLogEntity
import com.thecorporatedeveloper.rentbillbook.core.database.BillEntity
import com.thecorporatedeveloper.rentbillbook.core.database.BillLineItemEntity
import com.thecorporatedeveloper.rentbillbook.core.database.DepositEntity
import com.thecorporatedeveloper.rentbillbook.core.database.DocumentEntity
import com.thecorporatedeveloper.rentbillbook.core.database.LandlordEntity
import com.thecorporatedeveloper.rentbillbook.core.database.MeterEntity
import com.thecorporatedeveloper.rentbillbook.core.database.MeterReadingEntity
import com.thecorporatedeveloper.rentbillbook.core.common.NotificationTypes
import com.thecorporatedeveloper.rentbillbook.core.database.NotificationEntity
import com.thecorporatedeveloper.rentbillbook.core.database.PaymentAllocationEntity
import com.thecorporatedeveloper.rentbillbook.core.database.PaymentEntity
import com.thecorporatedeveloper.rentbillbook.core.database.PropertyEntity
import com.thecorporatedeveloper.rentbillbook.core.database.RateHistoryEntity
import com.thecorporatedeveloper.rentbillbook.core.database.ReceiptEntity
import com.thecorporatedeveloper.rentbillbook.core.database.RentBillBookDatabase
import com.thecorporatedeveloper.rentbillbook.core.database.SyncQueueEntity
import com.thecorporatedeveloper.rentbillbook.core.database.TenancyEntity
import com.thecorporatedeveloper.rentbillbook.core.database.TenancyReminderEntity
import com.thecorporatedeveloper.rentbillbook.core.database.TenantEntity
import com.thecorporatedeveloper.rentbillbook.core.database.UnitEntity
import com.thecorporatedeveloper.rentbillbook.core.database.UserDeviceEntity
import com.thecorporatedeveloper.rentbillbook.core.security.PinSecurityManager
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.util.UUID

class PaymentConflictException(message: String) : Exception(message)
class DeviceRevokedException(message: String) : Exception(message)

/**
 * Real Cloud Firestore push & pull synchronization engine targeting the provisioned custom database ID.
 * Enforces strict landlord isolation under /landlords/{landlordId}/... and 1:1 parity with firestore.rules.
 */
class FirestoreSyncService(
    private val dbProvider: () -> FirebaseFirestore,
    private val localDb: RentBillBookDatabase,
    private val authProvider: () -> FirebaseAuth = { Firebase.auth },
    private val securityManager: PinSecurityManager? = null,
    private val authenticatedUidOverride: (() -> String?)? = null,
    private val gatewayOverride: FirestoreSyncGateway? = null
) {
    private val gateway: FirestoreSyncGateway by lazy {
        gatewayOverride ?: RealFirestoreSyncGateway(dbProvider)
    }
    private val auth: FirebaseAuth by lazy { authProvider() }
    private val syncMutex = Mutex()

    constructor(
        context: Context,
        localDb: RentBillBookDatabase,
        securityManager: PinSecurityManager? = PinSecurityManager(context.applicationContext)
    ) : this(
        dbProvider = {
            val dbId = context.applicationContext.getString(R.string.firestore_database_id).trim()
            require(dbId.isNotBlank() && dbId != "(default)") {
                "firestore_database_id must be configured to a named Firestore database."
            }
            FirebaseFirestore.getInstance(dbId)
        },
        localDb = localDb,
        securityManager = securityManager
    )

    private fun requireLandlordUid(expectedLandlordId: String): String {
        val uid = authenticatedUidOverride?.invoke() ?: auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        check(uid == expectedLandlordId) { "Signed-in user does not match requested landlord." }
        return uid
    }

    /**
     * Checks if this device was remotely revoked by the landlord on another device.
     */
    suspend fun isDeviceRevoked(landlordId: String, deviceId: String): Boolean {
        val path = "landlords/$landlordId/devices/$deviceId"
        return try {
            requireLandlordUid(landlordId)
            val snap = gateway.getDoc(landlordId, "devices", deviceId)
            if (!snap.exists) false else snap.getString("status") == "REVOKED"
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            false
        }
    }

    /**
     * Centralized synchronization eligibility check: returns true if automatic Firestore
     * synchronization is currently enabled (defaults to true when no securityManager is provided).
     */
    suspend fun isAutoSyncEligible(): Boolean {
        return securityManager?.isAutoSyncEnabled() ?: true
    }

    /**
     * Processes all pending, failed, and reconcilable conflict items in strict dependency order,
     * verifies parent dependencies and authoritative server balances in integer paise,
     * and pulls remote updates from Firestore.
     *
     * When [allowWhenAutoSyncDisabled] is false (the default for all automatic entry points),
     * synchronization is skipped immediately if Auto Sync is OFF, and any running loop stops
     * scheduling further operations if Auto Sync is switched OFF mid-run.
     */
    suspend fun syncAll(
        landlordId: String,
        deviceId: String,
        allowWhenAutoSyncDisabled: Boolean = false
    ): Result<Int> = syncMutex.withLock {
        return@withLock try {
            if (!allowWhenAutoSyncDisabled && !isAutoSyncEligible()) {
                return@withLock Result.success(0)
            }
            requireLandlordUid(landlordId)
            if (isDeviceRevoked(landlordId, deviceId)) {
                localDb.landlordDao().revokeDevice(landlordId, deviceId)
                return@withLock Result.failure(DeviceRevokedException("This device has been removed from your RentBillBook account."))
            }

            if (securityManager?.getPendingCloudWipeLandlord() == landlordId) {
                val wipeRes = clearAllLandlordBusinessDataInternal(landlordId)
                if (wipeRes.isFailure) {
                    return@withLock Result.failure(
                        wipeRes.exceptionOrNull() ?: IllegalStateException("Pending cloud data wipe failed.")
                    )
                }
                securityManager.setPendingCloudWipeLandlord(null)
            }

            val syncDao = localDb.documentNotificationSyncDao()
            // Self-heal any locally unsynced payments or allocations that lack an active queue item
            ensureStrandedFinancialRecordsQueued(landlordId)

            val rawPending = syncDao.getReconcilableSyncItems(landlordId)
            val orderedQueue = SyncReconciliationEngine.sortQueueForSync(rawPending)
            var processedCount = 0

            // Track queue rows already resolved atomically within this sync pass (e.g., allocations
            // committed inside their parent payment's Firestore transaction)
            val resolvedAllocationIdsThisPass = HashSet<String>()

            for (item in orderedQueue) {
                // Race-condition guard: if Auto Sync was switched OFF while a sync job is running,
                // stop starting additional uploads immediately while keeping remaining items queued.
                if (!allowWhenAutoSyncDisabled && !isAutoSyncEligible()) {
                    return@withLock Result.success(processedCount)
                }

                if (item.entityType == "PAYMENT_ALLOCATION" &&
                    item.operationType == "CREATE" &&
                    item.entityId in resolvedAllocationIdsThisPass
                ) {
                    syncDao.updateSyncItemStatus(item.operationId, "SYNCED", item.retryCount, null)
                    processedCount++
                    continue
                }

                val pushRes = pushQueueItem(item, resolvedAllocationIdsThisPass)
                if (pushRes.isSuccess) {
                    syncDao.updateSyncItemStatus(item.operationId, "SYNCED", item.retryCount, null)
                    processedCount++
                } else {
                    val err = pushRes.exceptionOrNull()
                    when (err) {
                        is MissingParentDependencyException -> {
                            // Keep PENDING_SYNC (deferred until parent syncs); never mark synced or permanent conflict
                            syncDao.updateSyncItemStatus(
                                item.operationId,
                                "PENDING_SYNC",
                                item.retryCount + 1,
                                err.message
                            )
                        }
                        is PaymentConflictException -> {
                            syncDao.updateSyncItemStatus(
                                item.operationId,
                                "NEEDS_ATTENTION",
                                item.retryCount + 1,
                                err.message
                            )
                            if (item.entityType == "PAYMENT") {
                                localDb.billingPaymentDao().getPayment(landlordId, item.entityId)?.let { localPay ->
                                    if (localPay.syncStatus != "SYNCED") {
                                        localDb.billingPaymentDao().upsertPayment(
                                            localPay.copy(syncStatus = "NEEDS_ATTENTION")
                                        )
                                    }
                                }
                            }
                        }
                        else -> {
                            syncDao.updateSyncItemStatus(
                                item.operationId,
                                "SYNC_FAILED",
                                item.retryCount + 1,
                                err?.localizedMessage ?: "Sync error"
                            )
                        }
                    }
                }
            }

            if (!allowWhenAutoSyncDisabled && !isAutoSyncEligible()) {
                return@withLock Result.success(processedCount)
            }

            pullRemoteChanges(landlordId)

            // Update device lastSuccessfulSyncAt on server and locally
            val now = System.currentTimeMillis()
            try {
                val snap = gateway.getDoc(landlordId, "devices", deviceId)
                if (snap.exists) {
                    gateway.updateDoc(
                        landlordId,
                        "devices",
                        deviceId,
                        mapOf(
                            "lastActiveAt" to FieldValue.serverTimestamp(),
                            "lastSuccessfulSyncAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                val localDevice = localDb.landlordDao().getDevices(landlordId).firstOrNull { it.deviceId == deviceId }
                if (localDevice != null) {
                    localDb.landlordDao().upsertDevice(
                        localDevice.copy(lastActiveAt = now, lastSuccessfulSyncAt = now)
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.UPDATE, "landlords/$landlordId/devices/$deviceId")
            }

            syncDao.pruneSyncedQueue(now - 7L * 24L * 3600L * 1000L)
            Result.success(processedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "landlords/$landlordId")
            Result.failure(e)
        }
    }

    /**
     * Repairs and reconciles any locally stored payments, payment allocations, bills, or line items
     * that exist in Room but are missing on Firestore or stuck in NEEDS_ATTENTION / PENDING_SYNC.
     * Never deletes or modifies payment amounts or original IDs.
     */
    suspend fun repairAndReconcileFinancialSync(
        landlordId: String,
        deviceId: String,
        allowWhenAutoSyncDisabled: Boolean = false
    ): Result<Int> {
        return try {
            if (!allowWhenAutoSyncDisabled && !isAutoSyncEligible()) {
                return Result.success(0)
            }
            requireLandlordUid(landlordId)
            val syncDao = localDb.documentNotificationSyncDao()
            val activeQueue = syncDao.getReconcilableSyncItems(landlordId)
            val activeKeys = activeQueue.mapTo(HashSet()) { "${it.entityType}:${it.entityId}" }

            val remotePayments = gateway.listCollection(landlordId, "payments").mapTo(HashSet()) { it.id }
            val remoteAllocs = gateway.listCollection(landlordId, "paymentAllocations").mapTo(HashSet()) { it.id }
            val remoteBills = gateway.listCollection(landlordId, "bills").mapTo(HashSet()) { it.id }

            var seq = System.currentTimeMillis()
            val localBills = localDb.billingPaymentDao().getBills(landlordId)
            for (b in localBills) {
                if (b.billId !in remoteBills && "BILL:${b.billId}" !in activeKeys) {
                    syncDao.enqueueSync(
                        SyncQueueEntity(
                            operationId = "sync_${UUID.randomUUID().toString().replace("-", "").take(16)}",
                            landlordId = landlordId,
                            entityType = "BILL",
                            entityId = b.billId,
                            operationType = "CREATE",
                            payload = JSONObject().apply {
                                put("billNumber", b.billNumber)
                                put("propertyId", b.propertyId)
                                put("unitId", b.unitId)
                                put("tenantId", b.tenantId)
                                put("tenancyId", b.tenancyId)
                                put("billingPeriodStart", b.billingPeriodStart)
                                put("billingPeriodEnd", b.billingPeriodEnd)
                                put("billDate", b.billDate)
                                put("rentAmountPaise", b.rentAmountPaise)
                                put("electricityAmountPaise", b.electricityAmountPaise)
                                put("previousOutstandingPaise", b.previousOutstandingPaise)
                                put("totalCurrentChargesPaise", b.totalCurrentChargesPaise)
                                put("totalPayablePaise", b.totalPayablePaise)
                                put("totalPaidPaise", 0L)
                                put("remainingAmountPaise", b.totalPayablePaise)
                                put("status", "NOT_PAID")
                                if (b.calculationSnapshot != null) put("calculationSnapshot", b.calculationSnapshot)
                                put("correctionVersion", b.correctionVersion)
                            }.toString(),
                            createdAt = seq++,
                            retryCount = 0,
                            syncStatus = "PENDING_SYNC"
                        )
                    )
                    activeKeys.add("BILL:${b.billId}")
                }
            }

            val localPayments = localDb.billingPaymentDao().getPayments(landlordId)
            for (p in localPayments) {
                if (p.paymentId !in remotePayments && "PAYMENT:${p.paymentId}" !in activeKeys) {
                    if (p.syncStatus == "SYNCED") {
                        localDb.billingPaymentDao().upsertPayment(p.copy(syncStatus = "PENDING_SYNC"))
                    }
                    syncDao.enqueueSync(
                        SyncQueueEntity(
                            operationId = "sync_${UUID.randomUUID().toString().replace("-", "").take(16)}",
                            landlordId = landlordId,
                            entityType = "PAYMENT",
                            entityId = p.paymentId,
                            operationType = "CREATE",
                            payload = JSONObject().apply {
                                put("paymentNumber", p.paymentNumber)
                                put("tenantId", p.tenantId)
                                put("unitId", p.unitId)
                                put("billId", p.billId)
                                put("amountPaise", p.amountPaise)
                                put("paymentMethod", p.paymentMethod)
                                put("paymentDate", p.paymentDate)
                                put("recordedAt", p.recordedAt)
                                if (p.transactionReference != null) put("transactionReference", p.transactionReference)
                                if (p.notes != null) put("notes", p.notes)
                                if (p.proofDocumentId != null) put("proofDocumentId", p.proofDocumentId)
                                put("syncStatus", "PENDING_SYNC")
                                put("paymentStatus", p.paymentStatus)
                                if (p.receiptId != null) put("receiptId", p.receiptId)
                                put("idempotencyKey", p.idempotencyKey)
                                put("isRestored", true)
                            }.toString(),
                            createdAt = seq++,
                            retryCount = 0,
                            syncStatus = "PENDING_SYNC"
                        )
                    )
                    activeKeys.add("PAYMENT:${p.paymentId}")
                }
            }

            val localAllocs = localDb.billingPaymentDao().getAllocations(landlordId)
            for (a in localAllocs) {
                if (a.allocationId !in remoteAllocs && "PAYMENT_ALLOCATION:${a.allocationId}" !in activeKeys) {
                    syncDao.enqueueSync(
                        SyncQueueEntity(
                            operationId = "sync_${UUID.randomUUID().toString().replace("-", "").take(16)}",
                            landlordId = landlordId,
                            entityType = "PAYMENT_ALLOCATION",
                            entityId = a.allocationId,
                            operationType = "CREATE",
                            payload = JSONObject().apply {
                                put("paymentId", a.paymentId)
                                put("originalBillId", a.originalBillId)
                                put("allocatedAmountPaise", a.allocatedAmountPaise)
                            }.toString(),
                            createdAt = seq++,
                            retryCount = 0,
                            syncStatus = "PENDING_SYNC"
                        )
                    )
                    activeKeys.add("PAYMENT_ALLOCATION:${a.allocationId}")
                }
            }

            syncAll(landlordId, deviceId, allowWhenAutoSyncDisabled = allowWhenAutoSyncDisabled)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "landlords/$landlordId")
            Result.failure(e)
        }
    }

    private suspend fun ensureStrandedFinancialRecordsQueued(landlordId: String) {
        val syncDao = localDb.documentNotificationSyncDao()
        val activeQueue = syncDao.getReconcilableSyncItems(landlordId)
        val activePaymentIds = activeQueue
            .filter { it.entityType == "PAYMENT" }
            .mapTo(HashSet()) { it.entityId }
        val activeAllocIds = activeQueue
            .filter { it.entityType == "PAYMENT_ALLOCATION" }
            .mapTo(HashSet()) { it.entityId }

        val localPayments = localDb.billingPaymentDao().getPayments(landlordId)
        val unsyncedPaymentIds = HashSet<String>()
        var seq = System.currentTimeMillis()
        for (p in localPayments) {
            if (p.syncStatus != "SYNCED") {
                unsyncedPaymentIds.add(p.paymentId)
                if (p.paymentId !in activePaymentIds) {
                    syncDao.enqueueSync(
                        SyncQueueEntity(
                            operationId = "sync_${UUID.randomUUID().toString().replace("-", "").take(16)}",
                            landlordId = landlordId,
                            entityType = "PAYMENT",
                            entityId = p.paymentId,
                            operationType = "CREATE",
                            payload = JSONObject().apply {
                                put("paymentNumber", p.paymentNumber)
                                put("tenantId", p.tenantId)
                                put("unitId", p.unitId)
                                put("billId", p.billId)
                                put("amountPaise", p.amountPaise)
                                put("paymentMethod", p.paymentMethod)
                                put("paymentDate", p.paymentDate)
                                put("recordedAt", p.recordedAt)
                                if (p.transactionReference != null) put("transactionReference", p.transactionReference)
                                if (p.notes != null) put("notes", p.notes)
                                if (p.proofDocumentId != null) put("proofDocumentId", p.proofDocumentId)
                                put("syncStatus", "PENDING_SYNC")
                                put("paymentStatus", p.paymentStatus)
                                if (p.receiptId != null) put("receiptId", p.receiptId)
                                put("idempotencyKey", p.idempotencyKey)
                                put("isRestored", true)
                            }.toString(),
                            createdAt = seq++,
                            retryCount = 0,
                            syncStatus = "PENDING_SYNC"
                        )
                    )
                    activePaymentIds.add(p.paymentId)
                }
            }
        }

        if (unsyncedPaymentIds.isNotEmpty() || activePaymentIds.isNotEmpty()) {
            val targetPayIds = unsyncedPaymentIds + activePaymentIds
            val localAllocs = localDb.billingPaymentDao().getAllocations(landlordId)
            for (a in localAllocs) {
                if (a.paymentId in targetPayIds && a.allocationId !in activeAllocIds) {
                    syncDao.enqueueSync(
                        SyncQueueEntity(
                            operationId = "sync_${UUID.randomUUID().toString().replace("-", "").take(16)}",
                            landlordId = landlordId,
                            entityType = "PAYMENT_ALLOCATION",
                            entityId = a.allocationId,
                            operationType = "CREATE",
                            payload = JSONObject().apply {
                                put("paymentId", a.paymentId)
                                put("originalBillId", a.originalBillId)
                                put("allocatedAmountPaise", a.allocatedAmountPaise)
                            }.toString(),
                            createdAt = seq++,
                            retryCount = 0,
                            syncStatus = "PENDING_SYNC"
                        )
                    )
                    activeAllocIds.add(a.allocationId)
                }
            }
        }
    }

    private suspend fun pushQueueItem(
        item: SyncQueueEntity,
        resolvedAllocationIdsThisPass: MutableSet<String>
    ): Result<Unit> {
        val landlordId = item.landlordId
        val collection = if (item.entityType == "LANDLORD") null else collectionNameFor(item.entityType)
        val docPath = if (collection == null) {
            "landlords/$landlordId"
        } else {
            "landlords/$landlordId/$collection/${item.entityId}"
        }
        return try {
            requireLandlordUid(landlordId)
            val json = JSONObject(item.payload)

            if (item.entityType == "PAYMENT" && item.operationType == "CREATE") {
                val committedAllocIds = pushPaymentWithConflictCheck(landlordId, item.entityId, json)
                resolvedAllocationIdsThisPass.addAll(committedAllocIds)
                return Result.success(Unit)
            }

            if (item.entityType == "PAYMENT_ALLOCATION" && item.operationType == "CREATE") {
                pushPaymentAllocationSafely(landlordId, item.entityId, json)
                resolvedAllocationIdsThisPass.add(item.entityId)
                return Result.success(Unit)
            }

            if (item.entityType == "BILL" && item.operationType == "UPDATE" &&
                !json.optBoolean("isCorrection", false) &&
                !json.optBoolean("isTenantReassignment", false)
            ) {
                reconcileBillBalanceOnServer(landlordId, item.entityId)
                return Result.success(Unit)
            }

            when (item.operationType) {
                "DELETE" -> {
                    gateway.deleteDoc(landlordId, collection, item.entityId)
                }
                "CREATE" -> {
                    if (item.entityType == "DOCUMENT") {
                        json.put("uploadStatus", "LOCAL_ONLY")
                    }
                    val existingSnap = gateway.getDoc(landlordId, collection, item.entityId)
                    if (!existingSnap.exists) {
                        val map = buildCreateMap(item.entityType, landlordId, json)
                        gateway.setDoc(landlordId, collection, item.entityId, map)
                    } else if (isMutableOnCreateRetry(item.entityType, existingSnap)) {
                        val updateMap = buildUpdateMap(item.entityType, json)
                        if (updateMap.isNotEmpty()) {
                            gateway.updateDoc(landlordId, collection, item.entityId, updateMap)
                        }
                    }
                }
                "UPDATE" -> {
                    val existingSnap = gateway.getDoc(landlordId, collection, item.entityId)
                    if (!existingSnap.exists) {
                        val hydrated = hydratePayloadForCreate(item.entityType, landlordId, item.entityId, json)
                        if (hydrated != null) {
                            val map = buildCreateMap(item.entityType, landlordId, hydrated)
                            gateway.setDoc(landlordId, collection, item.entityId, map)
                        }
                    } else if (canApplyUpdate(item.entityType, existingSnap, json)) {
                        val updateMap = buildUpdateMap(item.entityType, json)
                        if (updateMap.isNotEmpty()) {
                            gateway.updateDoc(landlordId, collection, item.entityId, updateMap)
                        }
                    }
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: MissingParentDependencyException) {
            Result.failure(e)
        } catch (e: PaymentConflictException) {
            Result.failure(e)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    /**
     * Checks whether any pending/failed Firestore SyncQueue items remain for [landlordId],
     * used by SyncWorker to schedule exponential backoff retry instead of stopping early.
     */
    suspend fun hasPendingOrFailedWork(landlordId: String): Boolean {
        val dao = localDb.documentNotificationSyncDao()
        return dao.getPendingSyncItems(landlordId).isNotEmpty()
    }

    private fun isMutableOnCreateRetry(entityType: String, existingSnap: RemoteDocument): Boolean = when (entityType) {
        "LANDLORD", "DEVICE", "PROPERTY", "UNIT", "TENANT", "DEPOSIT", "DOCUMENT", "NOTIFICATION", "TENANCY_REMINDER" -> true
        "TENANCY" -> existingSnap.getString("tenancyStatus") != "MOVED_OUT"
        else -> false
    }

    private fun canApplyUpdate(entityType: String, existingSnap: RemoteDocument, json: JSONObject): Boolean = when (entityType) {
        "TENANCY" -> {
            if (existingSnap.getString("tenancyStatus") != "MOVED_OUT") {
                true
            } else {
                // Past tenancies permit move-out date / notes / tenant reassignment corrections
                json.has("moveOutDate") || json.has("notes") || json.has("tenantId")
            }
        }
        "PAYMENT" -> existingSnap.getString("paymentStatus") != "REVERSED"
        "METER_READING" -> if (json.optBoolean("isEdit", false)) {
            existingSnap.getString("billId").isNullOrBlank()
        } else {
            true
        }
        "BILL" -> if (json.optBoolean("isTenantReassignment", false)) {
            true
        } else if (json.optBoolean("isCorrection", false)) {
            (existingSnap.getLong("totalPaidPaise") ?: 0L) == 0L
        } else {
            true
        }
        else -> true
    }

    /**
     * Hydrates a full CREATE payload from local Room when an UPDATE operation arrives for a document
     * that has not yet been created on Firestore (e.g., partial occupancy/status update).
     */
    private suspend fun hydratePayloadForCreate(
        entityType: String,
        landlordId: String,
        entityId: String,
        patch: JSONObject
    ): JSONObject? {
        return when (entityType) {
            "LANDLORD" -> localDb.landlordDao().getLandlord(landlordId)?.let { l ->
                JSONObject().apply {
                    put("fullName", patch.optNonBlank("fullName") ?: l.fullName)
                    put("email", l.email)
                    (patch.optNonBlank("phone") ?: l.phone)?.let { put("phone", it) }
                    (patch.optNonBlank("profilePhotoPath") ?: l.profilePhotoPath)?.let { put("profilePhotoPath", it) }
                    val payOwner = if (patch.has("paymentOwnerName")) patch.optNonBlank("paymentOwnerName") else l.paymentOwnerName
                    payOwner?.let { put("paymentOwnerName", it) }
                    val payUpi = if (patch.has("paymentUpiId")) patch.optNonBlank("paymentUpiId") else l.paymentUpiId
                    payUpi?.let { put("paymentUpiId", it) }
                    val payInstr = if (patch.has("paymentInstructions")) patch.optNonBlank("paymentInstructions") else l.paymentInstructions
                    payInstr?.let { put("paymentInstructions", it) }
                    val qrFile = if (patch.has("paymentQrFileName")) patch.optNonBlank("paymentQrFileName") else l.paymentQrFileName
                    qrFile?.let { put("paymentQrFileName", it) }
                    val qrMime = if (patch.has("paymentQrMimeType")) patch.optNonBlank("paymentQrMimeType") else l.paymentQrMimeType
                    qrMime?.let { put("paymentQrMimeType", it) }
                    val qrSize = if (patch.has("paymentQrFileSize")) {
                        if (patch.isNull("paymentQrFileSize")) null else patch.optLong("paymentQrFileSize", -1L).takeIf { it >= 0L }
                    } else {
                        l.paymentQrFileSize
                    }
                    qrSize?.let { put("paymentQrFileSize", it) }
                    val qrSha = if (patch.has("paymentQrSha256")) patch.optNonBlank("paymentQrSha256") else l.paymentQrSha256
                    qrSha?.let { put("paymentQrSha256", it) }
                    put("preferredLanguage", patch.optNonBlank("preferredLanguage") ?: l.preferredLanguage)
                    put("accountStatus", patch.optNonBlank("accountStatus") ?: l.accountStatus)
                }
            }
            "DEVICE" -> localDb.landlordDao().getDevices(landlordId).firstOrNull { it.deviceId == entityId }?.let { d ->
                JSONObject().apply {
                    put("deviceName", patch.optNonBlank("deviceName") ?: d.deviceName)
                    put("platform", d.platform)
                    put("status", patch.optNonBlank("status") ?: d.status)
                }
            }
            "PROPERTY" -> localDb.propertyUnitDao().getProperty(landlordId, entityId)?.let { p ->
                JSONObject().apply {
                    put("propertyName", p.propertyName)
                    put("address", p.address)
                    put("propertyType", p.propertyType)
                    put("totalUnits", p.totalUnits)
                    p.floorCount?.let { put("floorCount", it) }
                    put("defaultElectricityRatePaise", p.defaultElectricityRatePaise)
                    p.photoPath?.let { put("photoPath", it) }
                    p.notes?.let { put("notes", it) }
                    put("active", p.isActive)
                }
            }
            "UNIT" -> localDb.propertyUnitDao().getUnit(landlordId, entityId)?.let { u ->
                JSONObject().apply {
                    put("propertyId", u.propertyId)
                    put("unitName", u.unitName)
                    put("unitType", u.unitType)
                    u.floor?.let { put("floor", it) }
                    put("monthlyRentPaise", u.monthlyRentPaise)
                    put("electricityRatePaise", u.electricityRatePaise)
                    put("meterApplicable", u.meterApplicable)
                    u.meterNumber?.let { put("meterNumber", it) }
                    put("occupancyStatus", patch.optNonBlank("occupancyStatus") ?: u.occupancyStatus)
                    u.notes?.let { put("notes", it) }
                    put("active", if (patch.has("active")) patch.getBoolean("active") else u.isActive)
                }
            }
            "TENANT" -> localDb.tenantTenancyDao().getTenant(landlordId, entityId)?.let { t ->
                JSONObject().apply {
                    put("fullName", t.fullName)
                    put("mobileNumber", t.mobileNumber)
                    put("tenantType", t.tenantType)
                    put("memberCount", t.memberCount)
                    t.profilePhotoPath?.let { put("profilePhotoPath", it) }
                    t.notes?.let { put("notes", it) }
                    put("active", if (patch.has("active")) patch.getBoolean("active") else t.isActive)
                }
            }
            "TENANCY" -> localDb.tenantTenancyDao().getTenancy(landlordId, entityId)?.let { tc ->
                JSONObject().apply {
                    put("propertyId", tc.propertyId)
                    put("unitId", tc.unitId)
                    put("tenantId", tc.tenantId)
                    put("moveInDate", tc.moveInDate)
                    tc.moveOutDate?.let { put("moveOutDate", it) }
                    put("monthlyRentPaise", tc.monthlyRentPaise)
                    put("electricityRatePaise", tc.electricityRatePaise)
                    put("initialMeterReading", tc.initialMeterReading)
                    tc.initialReadingDocumentId?.let { put("initialReadingDocumentId", it) }
                    put("depositAmountPaise", tc.depositAmountPaise)
                    tc.depositReceivedDate?.let { put("depositReceivedDate", it) }
                    put("depositStatus", tc.depositStatus)
                    put("tenancyStatus", tc.tenancyStatus)
                    tc.notes?.let { put("notes", it) }
                }
            }
            "DEPOSIT" -> localDb.tenantTenancyDao().getDeposits(landlordId).firstOrNull { it.depositId == entityId }?.let { dep ->
                JSONObject().apply {
                    put("tenancyId", dep.tenancyId)
                    put("tenantId", dep.tenantId)
                    put("unitId", dep.unitId)
                    put("depositAmountPaise", dep.depositAmountPaise)
                    put("receivedDate", dep.receivedDate)
                    put("refundAmountPaise", dep.refundAmountPaise)
                    dep.refundDate?.let { put("refundDate", it) }
                    put("status", dep.status)
                }
            }
            "NOTIFICATION" -> localDb.documentNotificationSyncDao().getNotifications(landlordId).firstOrNull { it.notificationId == entityId }?.let { n ->
                JSONObject().apply {
                    put("title", n.title)
                    put("message", n.message)
                    put("notificationType", n.notificationType)
                    n.relatedEntityId?.let { put("relatedEntityId", it) }
                    put("read", n.isRead)
                }
            }
            "TENANCY_REMINDER" -> localDb.reminderDao().getReminder(landlordId, entityId)?.let { r ->
                JSONObject().apply {
                    put("tenancyId", r.tenancyId)
                    put("propertyId", r.propertyId)
                    put("unitId", r.unitId)
                    put("tenantId", r.tenantId)
                    put("cycleKey", r.cycleKey)
                    put("billingPeriodStart", r.billingPeriodStart)
                    put("billingPeriodEnd", r.billingPeriodEnd)
                    put("dueDate", r.dueDate)
                    put("stage", patch.optNonBlank("stage") ?: r.stage)
                    put("readingCompleted", if (patch.has("readingCompleted")) patch.getBoolean("readingCompleted") else r.readingCompleted)
                    put("billCompleted", if (patch.has("billCompleted")) patch.getBoolean("billCompleted") else r.billCompleted)
                    (patch.optNonBlank("readingId") ?: r.readingId)?.let { put("readingId", it) }
                    (patch.optNonBlank("billId") ?: r.billId)?.let { put("billId", it) }
                    (patch.optNonBlank("lastNotifiedSlotKey") ?: r.lastNotifiedSlotKey)?.let { put("lastNotifiedSlotKey", it) }
                    (patch.optNonBlank("lastNotifiedDate") ?: r.lastNotifiedDate)?.let { put("lastNotifiedDate", it) }
                    put("dailySentCount", if (patch.has("dailySentCount")) patch.getInt("dailySentCount") else r.dailySentCount)
                    (patch.optNonBlank("lastNotifiedDeviceId") ?: r.lastNotifiedDeviceId)?.let { put("lastNotifiedDeviceId", it) }
                }
            }
            else -> null
        }
    }

    private fun RemoteDocument.toServerBillSnapshot(): ServerBillSnapshot = ServerBillSnapshot(
        billId = id,
        tenantId = getString("tenantId") ?: "",
        billDate = getString("billDate") ?: "",
        billingPeriodStart = getString("billingPeriodStart") ?: "",
        rentAmountPaise = getLong("rentAmountPaise") ?: 0L,
        electricityAmountPaise = getLong("electricityAmountPaise") ?: 0L,
        previousOutstandingPaise = getLong("previousOutstandingPaise") ?: 0L,
        totalCurrentChargesPaise = getLong("totalCurrentChargesPaise") ?: 0L,
        totalPayablePaise = getLong("totalPayablePaise") ?: 0L,
        totalPaidPaise = getLong("totalPaidPaise") ?: 0L,
        remainingAmountPaise = getLong("remainingAmountPaise") ?: 0L,
        status = getString("status") ?: "NOT_PAID",
        createdAtMs = getTimestampMillis("createdAt", 0L)
    )

    private fun RemoteDocument.toServerPaymentSnapshot(): ServerPaymentSnapshot = ServerPaymentSnapshot(
        paymentId = id,
        tenantId = getString("tenantId") ?: "",
        billId = getString("billId") ?: "",
        amountPaise = getLong("amountPaise") ?: 0L,
        paymentStatus = getString("paymentStatus") ?: "ACCEPTED",
        idempotencyKey = getString("idempotencyKey") ?: id,
        paymentDate = getString("paymentDate") ?: "",
        createdAtMs = getTimestampMillis("createdAt", 0L)
    )

    private fun RemoteDocument.toServerAllocationSnapshot(): ServerAllocationSnapshot = ServerAllocationSnapshot(
        allocationId = id,
        paymentId = getString("paymentId") ?: "",
        originalBillId = getString("originalBillId") ?: "",
        allocatedAmountPaise = getLong("allocatedAmountPaise") ?: 0L
    )

    /**
     * Authoritative, idempotent, multi-device atomic transaction guard for both newly recorded
     * offline payments and backup-restored historical payments:
     * - Verifies parent tenant and all referenced bills exist on Firestore (defers cleanly if not).
     * - Computes authoritative server remaining obligation strictly from Firestore bills minus
     *   active server paymentAllocations (never trusting a stale/denormalized remainingAmountPaise=0
     *   that has no backing server payment/allocation).
     * - Rejects genuine multi-device duplicate/overpayment conflicts with integer-paise formatting.
     * - Atomically writes payment, original paymentAllocations, authoritative bill balances, and receipt.
     * - Marks local Room PaymentEntity as SYNCED ONLY AFTER Firestore transaction confirms.
     *
     * @return list of allocationIds confirmed/committed on Firestore during this transaction.
     */
    private suspend fun pushPaymentWithConflictCheck(
        landlordId: String,
        paymentId: String,
        json: JSONObject
    ): List<String> {
        val tenantId = json.getString("tenantId")
        val primaryBillId = json.getString("billId")
        val amountPaise = json.getLong("amountPaise")
        val receiptId = json.optString("receiptId", "").ifBlank { null }
        val idempotencyKey = json.optString("idempotencyKey", "").ifBlank { paymentId }
        val requestedPaymentStatus = json.optString("paymentStatus", "ACCEPTED").ifBlank { "ACCEPTED" }

        // Pre-query authoritative tenant scope outside the transaction (Firestore Android SDK
        // restricts collection queries inside runTransaction; every touched document is then
        // re-read transactionally inside runTransaction for optimistic concurrency safety).
        val tenantDoc = gateway.getDoc(landlordId, "tenants", tenantId)
        val tenantBillDocs = gateway.queryWhereEqual(landlordId, "bills", "tenantId", tenantId)
        val tenantPaymentDocs = gateway.queryWhereEqual(landlordId, "payments", "tenantId", tenantId)
        val paymentUnitId = json.optString("unitId", "")

        // Strictly isolate multi-room tenants per tenancy/room so payments for Room 202 never mix with Room 204.
        val prePrimaryBillDoc = tenantBillDocs.firstOrNull { it.id == primaryBillId }
            ?: gateway.getDoc(landlordId, "bills", primaryBillId).takeIf { it.exists }
        val targetTenancyId = prePrimaryBillDoc?.getString("tenancyId").orEmpty()
        val scopedBillDocs = when {
            targetTenancyId.isNotBlank() -> tenantBillDocs.filter { it.getString("tenancyId") == targetTenancyId }
            paymentUnitId.isNotBlank() -> tenantBillDocs.filter { it.getString("unitId") == paymentUnitId }
            else -> tenantBillDocs
        }
        val candidateBillIds = (scopedBillDocs.map { it.id } + primaryBillId).distinct()
        val scopedBillIdSet = candidateBillIds.toSet()
        val serverAllocDocs = if (candidateBillIds.isNotEmpty()) {
            gateway.queryWhereIn(landlordId, "paymentAllocations", "originalBillId", candidateBillIds)
        } else {
            emptyList()
        }

        val localAllocsForPayment = localDb.billingPaymentDao()
            .getAllocations(landlordId)
            .filter { it.paymentId == paymentId }

        val allCandidateBillIds = (candidateBillIds + localAllocsForPayment.map { it.originalBillId }).distinct()
        val allScopedBillIdSet = allCandidateBillIds.toSet()
        val scopedAllocPaymentIds = serverAllocDocs.mapTo(HashSet()) { it.getString("paymentId").orEmpty() }
        val preServerPayments = tenantPaymentDocs
            .filter { p ->
                val pBillId = p.getString("billId").orEmpty()
                val pUnitId = p.getString("unitId").orEmpty()
                p.id == paymentId ||
                    pBillId in allScopedBillIdSet ||
                    p.id in scopedAllocPaymentIds ||
                    (targetTenancyId.isBlank() && paymentUnitId.isNotBlank() && pUnitId == paymentUnitId)
            }
            .map { it.toServerPaymentSnapshot() }
        val preServerAllocs = serverAllocDocs
            .filter { (it.getString("originalBillId").orEmpty()) in allScopedBillIdSet }
            .map { it.toServerAllocationSnapshot() }

        // Candidate allocation IDs we might write (read inside tx first to prevent duplicate writes)
        val candidateAllocIds = (
            localAllocsForPayment.map { it.allocationId } +
                allCandidateBillIds.map { bId -> "alc_${paymentId.take(24)}_${bId.take(24)}" }
            ).distinct()

        data class TxOutcome(
            val resolvedPaymentStatus: String,
            val committedAllocationIds: List<String>,
            val isReversed: Boolean
        )

        val outcome = gateway.runTransaction(landlordId) { tx ->
            // Firestore requires ALL reads before ANY writes in a transaction.
            val existingPaySnap = tx.getDoc("payments", paymentId)
            val txBillSnaps = allCandidateBillIds.map { bId -> tx.getDoc("bills", bId) }
            val txAllocSnapsById = candidateAllocIds.associateWith { aId -> tx.getDoc("paymentAllocations", aId) }
            val receiptSnap = receiptId?.let { tx.getDoc("receipts", it) }

            val liveServerBills = txBillSnaps
                .filter { it.exists }
                .map { it.toServerBillSnapshot() }

            val liveServerPayments = buildList {
                addAll(preServerPayments)
                if (existingPaySnap.exists && preServerPayments.none { it.paymentId == paymentId }) {
                    add(existingPaySnap.toServerPaymentSnapshot())
                }
            }

            val liveServerAllocs = buildList {
                addAll(preServerAllocs)
                val seenIds = preServerAllocs.mapTo(HashSet()) { it.allocationId }
                txAllocSnapsById.values.filter { it.exists && it.id !in seenIds }.forEach { snap ->
                    add(snap.toServerAllocationSnapshot())
                }
            }

            val decision = SyncReconciliationEngine.validateAndPlanPaymentSync(
                paymentId = paymentId,
                tenantId = tenantId,
                primaryBillId = primaryBillId,
                amountPaise = amountPaise,
                idempotencyKey = idempotencyKey,
                requestedPaymentStatus = requestedPaymentStatus,
                tenantExistsOnServer = tenantDoc.exists,
                serverBills = liveServerBills,
                serverPayments = liveServerPayments,
                serverAllocations = liveServerAllocs,
                localAllocationsForPayment = localAllocsForPayment
            )

            when (decision) {
                is PaymentSyncDecision.MissingDependency -> {
                    throw MissingParentDependencyException(decision.reason)
                }
                is PaymentSyncDecision.Conflict -> {
                    throw PaymentConflictException(decision.reason)
                }
                is PaymentSyncDecision.AlreadyOnServer -> {
                    val writtenAllocs = mutableListOf<String>()
                    for (alc in decision.missingAllocationsToWrite) {
                        val snap = txAllocSnapsById[alc.allocationId]
                        if (snap == null || !snap.exists) {
                            val alcMap = buildCreateMap(
                                "PAYMENT_ALLOCATION",
                                landlordId,
                                JSONObject().apply {
                                    put("paymentId", alc.paymentId)
                                    put("originalBillId", alc.originalBillId)
                                    put("allocatedAmountPaise", alc.allocatedAmountPaise)
                                }
                            )
                            tx.setDoc("paymentAllocations", alc.allocationId, alcMap)
                        }
                        writtenAllocs.add(alc.allocationId)
                    }
                    for (bu in decision.billUpdates) {
                        tx.updateDoc(
                            "bills",
                            bu.billId,
                            mapOf(
                                "totalPaidPaise" to bu.totalPaidPaise,
                                "remainingAmountPaise" to bu.remainingAmountPaise,
                                "status" to bu.status,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    val isRev = decision.serverPaymentStatus.equals("REVERSED", ignoreCase = true)
                    if (receiptId != null && receiptSnap != null && receiptSnap.exists &&
                        !isRev && receiptSnap.getString("status") != "VOIDED" &&
                        receiptSnap.getString("status") != "ISSUED"
                    ) {
                        tx.updateDoc(
                            "receipts",
                            receiptId,
                            mapOf(
                                "status" to "ISSUED",
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    TxOutcome(
                        resolvedPaymentStatus = decision.serverPaymentStatus,
                        committedAllocationIds = (localAllocsForPayment.map { it.allocationId } + writtenAllocs).distinct(),
                        isReversed = isRev
                    )
                }
                is PaymentSyncDecision.WritePaymentAndReconcileBills -> {
                    val payPayload = buildCreateMap("PAYMENT", landlordId, json).toMutableMap()
                    payPayload["syncStatus"] = "SYNCED"
                    payPayload["paymentStatus"] = decision.resolvedPaymentStatus
                    tx.setDoc("payments", paymentId, payPayload)

                    val committedAllocs = mutableListOf<String>()
                    for (alc in decision.allocationsToWrite) {
                        val snap = txAllocSnapsById[alc.allocationId]
                        if (snap == null || !snap.exists) {
                            val alcMap = buildCreateMap(
                                "PAYMENT_ALLOCATION",
                                landlordId,
                                JSONObject().apply {
                                    put("paymentId", alc.paymentId)
                                    put("originalBillId", alc.originalBillId)
                                    put("allocatedAmountPaise", alc.allocatedAmountPaise)
                                }
                            )
                            tx.setDoc("paymentAllocations", alc.allocationId, alcMap)
                        }
                        committedAllocs.add(alc.allocationId)
                    }

                    for (bu in decision.billUpdates) {
                        tx.updateDoc(
                            "bills",
                            bu.billId,
                            mapOf(
                                "totalPaidPaise" to bu.totalPaidPaise,
                                "remainingAmountPaise" to bu.remainingAmountPaise,
                                "status" to bu.status,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }

                    val isRev = decision.resolvedPaymentStatus.equals("REVERSED", ignoreCase = true)
                    if (receiptId != null && receiptSnap != null && receiptSnap.exists &&
                        !isRev && receiptSnap.getString("status") != "VOIDED"
                    ) {
                        tx.updateDoc(
                            "receipts",
                            receiptId,
                            mapOf(
                                "status" to "ISSUED",
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    TxOutcome(
                        resolvedPaymentStatus = decision.resolvedPaymentStatus,
                        committedAllocationIds = committedAllocs,
                        isReversed = isRev
                    )
                }
            }
        }

        // ONLY AFTER Firestore transaction confirms persistence: update local Room payment, receipt & allocation queue
        val localPay = localDb.billingPaymentDao().getPayment(landlordId, paymentId)
        if (localPay != null) {
            localDb.billingPaymentDao().upsertPayment(
                localPay.copy(
                    syncStatus = "SYNCED",
                    paymentStatus = outcome.resolvedPaymentStatus
                )
            )
            if (!outcome.isReversed) {
                val localReceipt = localDb.billingPaymentDao().getReceiptForPayment(landlordId, paymentId)
                if (localReceipt != null && localReceipt.status != "VOIDED") {
                    localDb.billingPaymentDao().upsertReceipt(localReceipt.copy(status = "ISSUED"))
                }
            }
        }
        val syncDao = localDb.documentNotificationSyncDao()
        for (alcId in outcome.committedAllocationIds) {
            syncDao.markEntityQueueSynced(landlordId, "PAYMENT_ALLOCATION", alcId)
        }
        return outcome.committedAllocationIds
    }

    /**
     * Standalone idempotent handler for PAYMENT_ALLOCATION CREATE queue items.
     * Verifies both parent payment and originalBill exist on Firestore before writing,
     * and reconciles server bill balances if needed.
     */
    private suspend fun pushPaymentAllocationSafely(
        landlordId: String,
        allocationId: String,
        json: JSONObject
    ) {
        val paymentId = json.getString("paymentId")
        val originalBillId = json.getString("originalBillId")

        val existingAlloc = gateway.getDoc(landlordId, "paymentAllocations", allocationId)
        if (existingAlloc.exists) {
            return
        }

        val parentPayment = gateway.getDoc(landlordId, "payments", paymentId)
        if (!parentPayment.exists) {
            throw MissingParentDependencyException(
                "Waiting for payment $paymentId to sync before syncing allocation $allocationId."
            )
        }
        val parentBill = gateway.getDoc(landlordId, "bills", originalBillId)
        if (!parentBill.exists) {
            throw MissingParentDependencyException(
                "Waiting for bill $originalBillId to sync before syncing allocation $allocationId."
            )
        }

        val map = buildCreateMap("PAYMENT_ALLOCATION", landlordId, json)
        gateway.setDoc(landlordId, "paymentAllocations", allocationId, map)

        // Reconcile tenant bill balances from authoritative server allocations
        val tenantId = parentBill.getString("tenantId").orEmpty()
        if (tenantId.isNotBlank()) {
            reconcileTenantBillsOnServer(landlordId, tenantId)
        }
    }

    private suspend fun reconcileBillBalanceOnServer(landlordId: String, billId: String) {
        val billDoc = gateway.getDoc(landlordId, "bills", billId)
        if (!billDoc.exists) {
            throw MissingParentDependencyException("Waiting for bill $billId to be created before updating balance.")
        }
        val tenantId = billDoc.getString("tenantId").orEmpty()
        if (tenantId.isNotBlank()) {
            reconcileTenantBillsOnServer(landlordId, tenantId)
        }
    }

    private suspend fun reconcileTenantBillsOnServer(landlordId: String, tenantId: String) {
        val billDocs = gateway.queryWhereEqual(landlordId, "bills", "tenantId", tenantId)
        if (billDocs.isEmpty()) return
        val paymentDocs = gateway.queryWhereEqual(landlordId, "payments", "tenantId", tenantId)
        val billIds = billDocs.map { it.id }
        val allocDocs = gateway.queryWhereIn(landlordId, "paymentAllocations", "originalBillId", billIds)
        val allPayments = paymentDocs.map { it.toServerPaymentSnapshot() }
        val allAllocs = allocDocs.map { it.toServerAllocationSnapshot() }

        // Group bills by tenancyId (fallback unitId) so multi-room tenants never blend room balances.
        val billsByScope = billDocs.groupBy { doc ->
            doc.getString("tenancyId").orEmpty().ifBlank { doc.getString("unitId").orEmpty() }
        }
        for ((_, scopedDocs) in billsByScope) {
            val scopedBillIds = scopedDocs.mapTo(HashSet()) { it.id }
            val scopedAllocs = allAllocs.filter { it.originalBillId in scopedBillIds }
            val scopedPaymentIds = scopedAllocs.mapTo(HashSet()) { it.paymentId }
            val scopedPayments = allPayments.filter { it.billId in scopedBillIds || it.paymentId in scopedPaymentIds }
            val sortedBills = scopedDocs.map { it.toServerBillSnapshot() }.sortedWith(
                compareBy<ServerBillSnapshot> { it.billDate }
                    .thenBy { it.billingPeriodStart }
                    .thenBy { it.createdAtMs }
                    .thenBy { it.billId }
            )
            val updates = SyncReconciliationEngine.recomputeBillUpdates(
                sortedBills = sortedBills,
                allServerPayments = scopedPayments,
                allAllocations = scopedAllocs
            )
            for (bu in updates) {
                gateway.updateDoc(
                    landlordId,
                    "bills",
                    bu.billId,
                    mapOf(
                        "totalPaidPaise" to bu.totalPaidPaise,
                        "remainingAmountPaise" to bu.remainingAmountPaise,
                        "status" to bu.status,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
        }
    }

    private fun collectionNameFor(entityType: String): String = when (entityType) {
        "DEVICE" -> "devices"
        "PROPERTY" -> "properties"
        "UNIT" -> "units"
        "TENANT" -> "tenants"
        "TENANCY" -> "tenancies"
        "METER" -> "meters"
        "RATE_HISTORY" -> "rateHistory"
        "METER_READING" -> "meterReadings"
        "BILL" -> "bills"
        "BILL_LINE_ITEM" -> "billLineItems"
        "PAYMENT" -> "payments"
        "PAYMENT_ALLOCATION" -> "paymentAllocations"
        "DEPOSIT" -> "deposits"
        "DOCUMENT" -> "documents"
        "RECEIPT" -> "receipts"
        "NOTIFICATION" -> "notifications"
        "AUDIT_LOG" -> "auditLogs"
        "TENANCY_REMINDER" -> "tenancyReminders"
        else -> throw IllegalArgumentException("Unknown sync entity type: $entityType")
    }

    private fun JSONObject.optNonBlank(key: String): String? =
        if (has(key) && !isNull(key)) optString(key).takeIf { it.isNotBlank() } else null

    private fun buildCreateMap(entityType: String, landlordId: String, j: JSONObject): Map<String, Any> {
        val raw = mutableMapOf<String, Any?>("landlordId" to landlordId)
        when (entityType) {
            "LANDLORD" -> {
                raw["fullName"] = j.optString("fullName", "Landlord").trim().ifBlank { "Landlord" }.take(120)
                raw["email"] = j.optString("email", "").trim().takeIf { it.length >= 3 }?.take(180)
                    ?: "landlord@rentbillbook.app"
                raw["phone"] = j.optNonBlank("phone")?.take(30)
                raw["profilePhotoPath"] = j.optNonBlank("profilePhotoPath")?.take(500)
                raw["paymentOwnerName"] = j.optNonBlank("paymentOwnerName")?.take(120)
                raw["paymentUpiId"] = j.optNonBlank("paymentUpiId")?.take(120)
                raw["paymentInstructions"] = j.optNonBlank("paymentInstructions")?.take(300)
                raw["paymentQrFileName"] = j.optNonBlank("paymentQrFileName")?.take(260)
                raw["paymentQrMimeType"] = j.optNonBlank("paymentQrMimeType")?.take(60)
                if (j.has("paymentQrFileSize") && !j.isNull("paymentQrFileSize")) {
                    raw["paymentQrFileSize"] = j.optLong("paymentQrFileSize", 0L).coerceAtLeast(0L)
                }
                raw["paymentQrSha256"] = j.optNonBlank("paymentQrSha256")?.take(128)
                val lang = j.optString("preferredLanguage", "en")
                raw["preferredLanguage"] = if (lang in setOf("en", "hi", "mr")) lang else "en"
                raw["accountStatus"] = j.optString("accountStatus", "ACTIVE")
                raw["createdAt"] = FieldValue.serverTimestamp()
                raw["updatedAt"] = FieldValue.serverTimestamp()
            }
            "DEVICE" -> {
                raw["deviceName"] = j.optString("deviceName", "Android Device").trim().ifBlank { "Android Device" }.take(120)
                raw["platform"] = j.optString("platform", "ANDROID").trim().ifBlank { "ANDROID" }.take(40)
                raw["registeredAt"] = FieldValue.serverTimestamp()
                raw["lastActiveAt"] = FieldValue.serverTimestamp()
                raw["lastSuccessfulSyncAt"] = FieldValue.serverTimestamp()
                raw["status"] = j.optString("status", "ACTIVE")
                raw["createdAt"] = FieldValue.serverTimestamp()
                raw["updatedAt"] = FieldValue.serverTimestamp()
            }
            "PROPERTY" -> {
                raw["propertyName"] = j.getString("propertyName").trim().take(120)
                raw["address"] = j.getString("address").trim().take(300)
                raw["propertyType"] = j.getString("propertyType").trim().take(60)
                raw["totalUnits"] = j.getInt("totalUnits").coerceIn(0, 10000)
                if (j.has("floorCount") && !j.isNull("floorCount")) raw["floorCount"] = j.getInt("floorCount").coerceIn(0, 200)
                raw["defaultElectricityRatePaise"] = j.optLong("defaultElectricityRatePaise", 0L).coerceAtLeast(0L)
                raw["photoPath"] = j.optNonBlank("photoPath")?.take(500)
                raw["notes"] = j.optNonBlank("notes")?.take(1000)
                raw["active"] = j.optBoolean("active", true)
                raw["createdAt"] = FieldValue.serverTimestamp()
                raw["updatedAt"] = FieldValue.serverTimestamp()
            }
            "UNIT" -> {
                raw["propertyId"] = j.getString("propertyId")
                raw["unitName"] = j.getString("unitName")
                raw["unitType"] = j.getString("unitType")
                raw["floor"] = j.optNonBlank("floor")
                raw["monthlyRentPaise"] = j.getLong("monthlyRentPaise")
                raw["electricityRatePaise"] = j.getLong("electricityRatePaise")
                raw["meterApplicable"] = j.getBoolean("meterApplicable")
                raw["meterNumber"] = j.optNonBlank("meterNumber")
                raw["occupancyStatus"] = j.optString("occupancyStatus", "VACANT")
                raw["notes"] = j.optNonBlank("notes")
                raw["active"] = j.optBoolean("active", true)
                raw["createdAt"] = FieldValue.serverTimestamp()
                raw["updatedAt"] = FieldValue.serverTimestamp()
            }
            "TENANT" -> {
                raw["fullName"] = j.getString("fullName")
                raw["mobileNumber"] = j.getString("mobileNumber")
                raw["tenantType"] = j.optString("tenantType", "INDIVIDUAL")
                raw["memberCount"] = j.optInt("memberCount", 1)
                raw["profilePhotoPath"] = j.optNonBlank("profilePhotoPath")
                raw["notes"] = j.optNonBlank("notes")
                raw["active"] = j.optBoolean("active", true)
                raw["createdAt"] = FieldValue.serverTimestamp()
                raw["updatedAt"] = FieldValue.serverTimestamp()
            }
            "TENANCY" -> {
                raw["propertyId"] = j.getString("propertyId")
                raw["unitId"] = j.getString("unitId")
                raw["tenantId"] = j.getString("tenantId")
                raw["moveInDate"] = j.getString("moveInDate")
                raw["moveOutDate"] = j.optNonBlank("moveOutDate")
                raw["monthlyRentPaise"] = j.getLong("monthlyRentPaise")
                raw["electricityRatePaise"] = j.getLong("electricityRatePaise")
                raw["initialMeterReading"] = j.getLong("initialMeterReading")
                raw["initialReadingDocumentId"] = j.optNonBlank("initialReadingDocumentId")
                raw["depositAmountPaise"] = j.getLong("depositAmountPaise")
                raw["depositReceivedDate"] = j.optNonBlank("depositReceivedDate")
                raw["depositStatus"] = j.optNonBlank("depositStatus")
                    ?: if (j.optLong("depositAmountPaise", 0L) > 0L) "PAID" else "UNPAID"
                raw["tenancyStatus"] = j.optString("tenancyStatus", "ACTIVE")
                raw["notes"] = j.optNonBlank("notes")?.take(1000)
                raw["createdAt"] = FieldValue.serverTimestamp()
                raw["updatedAt"] = FieldValue.serverTimestamp()
            }
            "METER" -> {
                raw["unitId"] = j.getString("unitId")
                raw["meterNumber"] = j.getString("meterNumber")
                raw["active"] = j.optBoolean("active", true)
                raw["createdAt"] = FieldValue.serverTimestamp()
            }
            "RATE_HISTORY" -> {
                raw["propertyId"] = j.getString("propertyId")
                raw["unitId"] = j.optNonBlank("unitId")
                raw["rateType"] = j.getString("rateType")
                raw["amountPaise"] = j.getLong("amountPaise")
                raw["effectiveFrom"] = j.getString("effectiveFrom")
                raw["effectiveTo"] = j.optNonBlank("effectiveTo")
                raw["createdAt"] = FieldValue.serverTimestamp()
            }
            "METER_READING" -> {
                raw["propertyId"] = j.getString("propertyId")
                raw["unitId"] = j.getString("unitId")
                raw["tenancyId"] = j.getString("tenancyId")
                raw["previousReading"] = j.getLong("previousReading")
                raw["currentReading"] = j.getLong("currentReading")
                raw["unitsConsumed"] = j.getLong("unitsConsumed")
                raw["ratePaise"] = j.getLong("ratePaise")
                raw["electricityAmountPaise"] = j.getLong("electricityAmountPaise")
                raw["readingDate"] = j.getString("readingDate")
                raw["photoDocumentId"] = j.optNonBlank("photoDocumentId")
                raw["billId"] = j.optNonBlank("billId")
                raw["billingPeriodStart"] = j.optNonBlank("billingPeriodStart")
                raw["billingPeriodEnd"] = j.optNonBlank("billingPeriodEnd")
                raw["correctionStatus"] = j.optString("correctionStatus", "NORMAL")
                raw["createdAt"] = FieldValue.serverTimestamp()
            }
            "BILL" -> {
                raw["billNumber"] = j.getString("billNumber")
                raw["propertyId"] = j.getString("propertyId")
                raw["unitId"] = j.getString("unitId")
                raw["tenantId"] = j.getString("tenantId")
                raw["tenancyId"] = j.getString("tenancyId")
                raw["billingPeriodStart"] = j.getString("billingPeriodStart")
                raw["billingPeriodEnd"] = j.getString("billingPeriodEnd")
                raw["billDate"] = j.getString("billDate")
                raw["rentAmountPaise"] = j.getLong("rentAmountPaise")
                raw["electricityAmountPaise"] = j.getLong("electricityAmountPaise")
                raw["previousOutstandingPaise"] = j.getLong("previousOutstandingPaise")
                raw["totalCurrentChargesPaise"] = j.getLong("totalCurrentChargesPaise")
                raw["totalPayablePaise"] = j.getLong("totalPayablePaise")
                raw["totalPaidPaise"] = j.getLong("totalPaidPaise")
                raw["remainingAmountPaise"] = j.getLong("remainingAmountPaise")
                raw["status"] = j.getString("status")
                raw["calculationSnapshot"] = j.optNonBlank("calculationSnapshot")
                raw["correctionVersion"] = j.optInt("correctionVersion", 1)
                raw["createdAt"] = FieldValue.serverTimestamp()
                raw["updatedAt"] = FieldValue.serverTimestamp()
            }
            "BILL_LINE_ITEM" -> {
                raw["billId"] = j.getString("billId")
                raw["itemType"] = j.getString("itemType")
                raw["description"] = j.getString("description")
                raw["quantity"] = j.getLong("quantity")
                raw["unitRatePaise"] = j.getLong("unitRatePaise")
                raw["amountPaise"] = j.getLong("amountPaise")
                raw["referenceId"] = j.optNonBlank("referenceId")
                raw["createdAt"] = FieldValue.serverTimestamp()
            }
            "PAYMENT" -> {
                raw["paymentNumber"] = j.getString("paymentNumber")
                raw["tenantId"] = j.getString("tenantId")
                raw["unitId"] = j.getString("unitId")
                raw["billId"] = j.getString("billId")
                raw["amountPaise"] = j.getLong("amountPaise")
                raw["paymentMethod"] = j.getString("paymentMethod")
                raw["paymentDate"] = j.getString("paymentDate")
                raw["recordedAt"] = j.getString("recordedAt")
                raw["transactionReference"] = j.optNonBlank("transactionReference")
                raw["notes"] = j.optNonBlank("notes")
                raw["proofDocumentId"] = j.optNonBlank("proofDocumentId")
                raw["syncStatus"] = j.optString("syncStatus", "SYNCED")
                raw["paymentStatus"] = j.optString("paymentStatus", "ACCEPTED")
                raw["receiptId"] = j.optNonBlank("receiptId")
                raw["idempotencyKey"] = j.getString("idempotencyKey")
                raw["createdAt"] = FieldValue.serverTimestamp()
                raw["updatedAt"] = FieldValue.serverTimestamp()
            }
            "PAYMENT_ALLOCATION" -> {
                raw["paymentId"] = j.getString("paymentId")
                raw["originalBillId"] = j.getString("originalBillId")
                raw["allocatedAmountPaise"] = j.getLong("allocatedAmountPaise")
                raw["createdAt"] = FieldValue.serverTimestamp()
            }
            "DEPOSIT" -> {
                raw["tenancyId"] = j.getString("tenancyId")
                raw["tenantId"] = j.getString("tenantId")
                raw["unitId"] = j.getString("unitId")
                raw["depositAmountPaise"] = j.getLong("depositAmountPaise")
                raw["receivedDate"] = j.getString("receivedDate")
                raw["refundAmountPaise"] = j.optLong("refundAmountPaise", 0L)
                raw["refundDate"] = j.optNonBlank("refundDate")
                raw["status"] = j.optString("status", "ACTIVE")
                raw["createdAt"] = FieldValue.serverTimestamp()
                raw["updatedAt"] = FieldValue.serverTimestamp()
            }
            "DOCUMENT" -> {
                raw["propertyId"] = j.optNonBlank("propertyId")?.take(128)
                raw["unitId"] = j.optNonBlank("unitId")?.take(128)
                raw["tenantId"] = j.optNonBlank("tenantId")?.take(128)
                raw["tenancyId"] = j.optNonBlank("tenancyId")?.take(128)
                raw["billId"] = j.optNonBlank("billId")?.take(128)
                raw["paymentId"] = j.optNonBlank("paymentId")?.take(128)
                raw["documentType"] = j.getString("documentType")
                raw["fileName"] = j.getString("fileName").take(200)
                raw["storagePath"] = j.getString("storagePath").take(500)
                raw["mimeType"] = j.getString("mimeType").take(100)
                raw["fileSize"] = j.getLong("fileSize").coerceIn(0L, 10_485_760L)
                raw["uploadStatus"] = j.optString("uploadStatus", "LOCAL_ONLY")
                raw["createdAt"] = FieldValue.serverTimestamp()
            }
            "RECEIPT" -> {
                raw["receiptNumber"] = j.getString("receiptNumber").take(60)
                raw["paymentId"] = j.getString("paymentId")
                raw["tenantId"] = j.getString("tenantId")
                raw["billId"] = j.getString("billId")
                raw["amountPaise"] = j.getLong("amountPaise")
                raw["receiptDate"] = j.getString("receiptDate").take(30)
                raw["pdfStoragePath"] = j.optNonBlank("pdfStoragePath")?.take(500)
                raw["status"] = j.optString("status", "ISSUED")
                raw["createdAt"] = FieldValue.serverTimestamp()
                raw["updatedAt"] = FieldValue.serverTimestamp()
            }
            "NOTIFICATION" -> {
                raw["title"] = j.getString("title").take(140)
                raw["message"] = j.getString("message").take(500)
                raw["notificationType"] = j.getString("notificationType")
                raw["relatedEntityId"] = j.optNonBlank("relatedEntityId")?.take(128)
                raw["relatedEntityType"] = j.optNonBlank("relatedEntityType")?.take(60)
                raw["propertyId"] = j.optNonBlank("propertyId")?.take(128)
                raw["unitId"] = j.optNonBlank("unitId")?.take(128)
                raw["tenantId"] = j.optNonBlank("tenantId")?.take(128)
                raw["tenancyId"] = j.optNonBlank("tenancyId")?.take(128)
                raw["billId"] = j.optNonBlank("billId")?.take(128)
                raw["paymentId"] = j.optNonBlank("paymentId")?.take(128)
                raw["billingPeriod"] = j.optNonBlank("billingPeriod")?.take(40)
                raw["read"] = j.optBoolean("read", false)
                raw["resolved"] = j.optBoolean("resolved", false)
                raw["createdAt"] = FieldValue.serverTimestamp()
            }
            "AUDIT_LOG" -> {
                raw["entityType"] = j.getString("entityType").take(60)
                raw["entityId"] = j.getString("entityId").take(128)
                raw["actionType"] = j.getString("actionType").take(60)
                raw["previousValues"] = j.optNonBlank("previousValues")?.take(4000)
                raw["newValues"] = j.optNonBlank("newValues")?.take(4000)
                raw["performedBy"] = landlordId
                raw["deviceId"] = j.getString("deviceId").take(128)
                raw["createdAt"] = FieldValue.serverTimestamp()
            }
            "TENANCY_REMINDER" -> {
                raw["tenancyId"] = j.getString("tenancyId")
                raw["propertyId"] = j.getString("propertyId")
                raw["unitId"] = j.getString("unitId")
                raw["tenantId"] = j.getString("tenantId")
                raw["cycleKey"] = j.getString("cycleKey").take(16)
                raw["billingPeriodStart"] = j.getString("billingPeriodStart").take(30)
                raw["billingPeriodEnd"] = j.getString("billingPeriodEnd").take(30)
                raw["dueDate"] = j.getString("dueDate").take(30)
                raw["stage"] = j.optString("stage", "READING_PENDING")
                raw["readingCompleted"] = j.optBoolean("readingCompleted", false)
                raw["billCompleted"] = j.optBoolean("billCompleted", false)
                raw["readingId"] = j.optNonBlank("readingId")
                raw["billId"] = j.optNonBlank("billId")
                raw["lastNotifiedSlotKey"] = j.optNonBlank("lastNotifiedSlotKey")?.take(64)
                raw["lastNotifiedDate"] = j.optNonBlank("lastNotifiedDate")?.take(30)
                raw["dailySentCount"] = j.optInt("dailySentCount", 0).coerceIn(0, 2)
                raw["lastNotifiedDeviceId"] = j.optNonBlank("lastNotifiedDeviceId")?.take(128)
                raw["createdAt"] = FieldValue.serverTimestamp()
                raw["updatedAt"] = FieldValue.serverTimestamp()
            }
        }
        @Suppress("UNCHECKED_CAST")
        return raw.filterValues { it != null } as Map<String, Any>
    }

    private fun buildUpdateMap(entityType: String, j: JSONObject): Map<String, Any> {
        val raw = mutableMapOf<String, Any?>()
        when (entityType) {
            "LANDLORD" -> {
                raw["fullName"] = j.optNonBlank("fullName")
                raw["phone"] = j.optNonBlank("phone")
                raw["profilePhotoPath"] = j.optNonBlank("profilePhotoPath")
                if (j.has("paymentOwnerName")) {
                    raw["paymentOwnerName"] = j.optNonBlank("paymentOwnerName")?.take(120) ?: FieldValue.delete()
                }
                if (j.has("paymentUpiId")) {
                    raw["paymentUpiId"] = j.optNonBlank("paymentUpiId")?.take(120) ?: FieldValue.delete()
                }
                if (j.has("paymentInstructions")) {
                    raw["paymentInstructions"] = j.optNonBlank("paymentInstructions")?.take(300) ?: FieldValue.delete()
                }
                if (j.has("paymentQrFileName")) {
                    raw["paymentQrFileName"] = j.optNonBlank("paymentQrFileName")?.take(260) ?: FieldValue.delete()
                }
                if (j.has("paymentQrMimeType")) {
                    raw["paymentQrMimeType"] = j.optNonBlank("paymentQrMimeType")?.take(60) ?: FieldValue.delete()
                }
                if (j.has("paymentQrFileSize")) {
                    raw["paymentQrFileSize"] = if (j.isNull("paymentQrFileSize")) {
                        FieldValue.delete()
                    } else {
                        j.optLong("paymentQrFileSize", 0L).coerceAtLeast(0L)
                    }
                }
                if (j.has("paymentQrSha256")) {
                    raw["paymentQrSha256"] = j.optNonBlank("paymentQrSha256")?.take(128) ?: FieldValue.delete()
                }
                raw["preferredLanguage"] = j.optNonBlank("preferredLanguage")
                raw["accountStatus"] = j.optNonBlank("accountStatus")
                raw["updatedAt"] = FieldValue.serverTimestamp()
            }
            "DEVICE" -> {
                raw["deviceName"] = j.optNonBlank("deviceName")
                raw["status"] = j.optNonBlank("status")
                raw["lastActiveAt"] = FieldValue.serverTimestamp()
                raw["updatedAt"] = FieldValue.serverTimestamp()
            }
            "PROPERTY" -> {
                raw["propertyName"] = j.optNonBlank("propertyName")
                raw["address"] = j.optNonBlank("address")
                raw["propertyType"] = j.optNonBlank("propertyType")
                if (j.has("totalUnits")) raw["totalUnits"] = j.getInt("totalUnits")
                if (j.has("floorCount") && !j.isNull("floorCount")) raw["floorCount"] = j.getInt("floorCount")
                if (j.has("defaultElectricityRatePaise")) raw["defaultElectricityRatePaise"] = j.getLong("defaultElectricityRatePaise").coerceAtLeast(0L)
                raw["photoPath"] = j.optNonBlank("photoPath")
                raw["notes"] = j.optNonBlank("notes")
                if (j.has("active")) raw["active"] = j.getBoolean("active")
                raw["updatedAt"] = FieldValue.serverTimestamp()
            }
            "UNIT" -> {
                raw["unitName"] = j.optNonBlank("unitName")
                raw["unitType"] = j.optNonBlank("unitType")
                raw["floor"] = j.optNonBlank("floor")
                if (j.has("monthlyRentPaise")) raw["monthlyRentPaise"] = j.getLong("monthlyRentPaise")
                if (j.has("electricityRatePaise")) raw["electricityRatePaise"] = j.getLong("electricityRatePaise")
                if (j.has("meterApplicable")) raw["meterApplicable"] = j.getBoolean("meterApplicable")
                raw["meterNumber"] = j.optNonBlank("meterNumber")
                raw["occupancyStatus"] = j.optNonBlank("occupancyStatus")
                raw["notes"] = j.optNonBlank("notes")
                if (j.has("active")) raw["active"] = j.getBoolean("active")
                raw["updatedAt"] = FieldValue.serverTimestamp()
            }
            "TENANT" -> {
                raw["fullName"] = j.optNonBlank("fullName")
                raw["mobileNumber"] = j.optNonBlank("mobileNumber")
                raw["tenantType"] = j.optNonBlank("tenantType")
                if (j.has("memberCount")) raw["memberCount"] = j.getInt("memberCount")
                raw["profilePhotoPath"] = j.optNonBlank("profilePhotoPath")
                raw["notes"] = j.optNonBlank("notes")
                if (j.has("active")) raw["active"] = j.getBoolean("active")
                raw["updatedAt"] = FieldValue.serverTimestamp()
            }
            "TENANCY" -> {
                raw["propertyId"] = j.optNonBlank("propertyId")
                raw["unitId"] = j.optNonBlank("unitId")
                raw["tenantId"] = j.optNonBlank("tenantId")
                raw["moveInDate"] = j.optNonBlank("moveInDate")
                raw["moveOutDate"] = j.optNonBlank("moveOutDate")
                if (j.has("monthlyRentPaise")) raw["monthlyRentPaise"] = j.getLong("monthlyRentPaise")
                if (j.has("electricityRatePaise")) raw["electricityRatePaise"] = j.getLong("electricityRatePaise")
                if (j.has("initialMeterReading")) raw["initialMeterReading"] = j.getLong("initialMeterReading")
                if (j.has("depositAmountPaise")) raw["depositAmountPaise"] = j.getLong("depositAmountPaise")
                if (j.optBoolean("clearDepositReceivedDate", false)) {
                    raw["depositReceivedDate"] = FieldValue.delete()
                } else {
                    raw["depositReceivedDate"] = j.optNonBlank("depositReceivedDate")
                }
                raw["depositStatus"] = j.optNonBlank("depositStatus")
                raw["tenancyStatus"] = j.optNonBlank("tenancyStatus")
                raw["notes"] = j.optNonBlank("notes")?.take(1000)
                raw["updatedAt"] = FieldValue.serverTimestamp()
            }
            "METER_READING" -> {
                if (j.optBoolean("clearBillId", false)) {
                    raw["billId"] = FieldValue.delete()
                } else {
                    raw["billId"] = j.optNonBlank("billId")
                }
                raw["photoDocumentId"] = j.optNonBlank("photoDocumentId")
                if (j.optBoolean("isEdit", false)) {
                    if (j.has("previousReading")) raw["previousReading"] = j.getLong("previousReading")
                    if (j.has("currentReading")) raw["currentReading"] = j.getLong("currentReading")
                    if (j.has("unitsConsumed")) raw["unitsConsumed"] = j.getLong("unitsConsumed")
                    if (j.has("ratePaise")) raw["ratePaise"] = j.getLong("ratePaise")
                    if (j.has("electricityAmountPaise")) raw["electricityAmountPaise"] = j.getLong("electricityAmountPaise")
                    raw["readingDate"] = j.optNonBlank("readingDate")
                    raw["billingPeriodStart"] = j.optNonBlank("billingPeriodStart")
                    raw["billingPeriodEnd"] = j.optNonBlank("billingPeriodEnd")
                    raw["correctionStatus"] = j.optNonBlank("correctionStatus")
                }
            }
            "BILL" -> {
                if (j.optBoolean("isTenantReassignment", false)) {
                    raw["tenantId"] = j.optNonBlank("tenantId")
                } else if (j.optBoolean("isCorrection", false)) {
                    raw["rentAmountPaise"] = j.getLong("rentAmountPaise")
                    raw["electricityAmountPaise"] = j.getLong("electricityAmountPaise")
                    raw["previousOutstandingPaise"] = j.getLong("previousOutstandingPaise")
                    raw["totalCurrentChargesPaise"] = j.getLong("totalCurrentChargesPaise")
                    raw["totalPayablePaise"] = j.getLong("totalPayablePaise")
                    raw["remainingAmountPaise"] = j.getLong("remainingAmountPaise")
                    raw["calculationSnapshot"] = j.optNonBlank("calculationSnapshot")
                    raw["correctionVersion"] = j.getInt("correctionVersion")
                } else {
                    raw["totalPaidPaise"] = j.getLong("totalPaidPaise")
                    raw["remainingAmountPaise"] = j.getLong("remainingAmountPaise")
                    raw["status"] = j.getString("status")
                }
                raw["updatedAt"] = FieldValue.serverTimestamp()
            }
            "PAYMENT" -> {
                raw["tenantId"] = j.optNonBlank("tenantId")
                raw["paymentMethod"] = j.optNonBlank("paymentMethod")
                raw["paymentDate"] = j.optNonBlank("paymentDate")
                raw["proofDocumentId"] = j.optNonBlank("proofDocumentId")
                raw["receiptId"] = j.optNonBlank("receiptId")
                raw["syncStatus"] = j.optNonBlank("syncStatus")
                raw["paymentStatus"] = j.optNonBlank("paymentStatus")
                raw["notes"] = j.optNonBlank("notes")
                raw["updatedAt"] = FieldValue.serverTimestamp()
            }
            "DEPOSIT" -> {
                raw["tenantId"] = j.optNonBlank("tenantId")
                raw["unitId"] = j.optNonBlank("unitId")
                if (j.has("depositAmountPaise")) raw["depositAmountPaise"] = j.getLong("depositAmountPaise")
                raw["receivedDate"] = j.optNonBlank("receivedDate")
                if (j.has("refundAmountPaise")) raw["refundAmountPaise"] = j.getLong("refundAmountPaise")
                raw["refundDate"] = j.optNonBlank("refundDate")
                raw["status"] = j.optNonBlank("status")
                raw["updatedAt"] = FieldValue.serverTimestamp()
            }
            "DOCUMENT" -> {
                raw["tenantId"] = j.optNonBlank("tenantId")?.take(128)
                raw["uploadStatus"] = j.optNonBlank("uploadStatus")
                raw["storagePath"] = j.optNonBlank("storagePath")?.take(500)
            }
            "RECEIPT" -> {
                raw["tenantId"] = j.optNonBlank("tenantId")
                raw["pdfStoragePath"] = j.optNonBlank("pdfStoragePath")?.take(500)
                raw["status"] = j.optNonBlank("status")
                raw["updatedAt"] = FieldValue.serverTimestamp()
            }
            "NOTIFICATION" -> {
                if (j.has("read")) raw["read"] = j.getBoolean("read")
                if (j.has("resolved")) raw["resolved"] = j.getBoolean("resolved")
                raw["message"] = j.optNonBlank("message")?.take(500)
            }
            "TENANCY_REMINDER" -> {
                raw["propertyId"] = j.optNonBlank("propertyId")
                raw["unitId"] = j.optNonBlank("unitId")
                raw["tenantId"] = j.optNonBlank("tenantId")
                raw["billingPeriodStart"] = j.optNonBlank("billingPeriodStart")?.take(30)
                raw["billingPeriodEnd"] = j.optNonBlank("billingPeriodEnd")?.take(30)
                raw["dueDate"] = j.optNonBlank("dueDate")?.take(30)
                raw["stage"] = j.optNonBlank("stage")
                if (j.has("readingCompleted")) raw["readingCompleted"] = j.getBoolean("readingCompleted")
                if (j.has("billCompleted")) raw["billCompleted"] = j.getBoolean("billCompleted")
                raw["readingId"] = j.optNonBlank("readingId")
                raw["billId"] = j.optNonBlank("billId")
                raw["lastNotifiedSlotKey"] = j.optNonBlank("lastNotifiedSlotKey")?.take(64)
                raw["lastNotifiedDate"] = j.optNonBlank("lastNotifiedDate")?.take(30)
                if (j.has("dailySentCount")) raw["dailySentCount"] = j.getInt("dailySentCount").coerceIn(0, 2)
                raw["lastNotifiedDeviceId"] = j.optNonBlank("lastNotifiedDeviceId")?.take(128)
                raw["updatedAt"] = FieldValue.serverTimestamp()
            }
        }
        @Suppress("UNCHECKED_CAST")
        return raw.filterValues { it != null } as Map<String, Any>
    }

    private fun RemoteDocument.tsMillis(field: String): Long = getTimestampMillis(field)

    /**
     * Pulls remote Firestore collections for [landlordId] and merges into local Room database
     * so multiple registered devices stay automatically synchronized without clobbering
     * unsynced local payments or their locally computed bill balances.
     */
    private suspend fun pullRemoteChanges(landlordId: String) {
        try {
            val lSnap = gateway.getDoc(landlordId, null, landlordId)
            if (lSnap.exists) {
                val existingLocal = localDb.landlordDao().getLandlord(landlordId)
                val remoteQrFileName = lSnap.getString("paymentQrFileName")
                val preservedLocalQrPath = if (remoteQrFileName.isNullOrBlank()) {
                    null
                } else {
                    existingLocal?.paymentQrImagePath
                }
                localDb.landlordDao().upsert(
                    LandlordEntity(
                        landlordId = landlordId,
                        fullName = lSnap.getString("fullName") ?: "Landlord",
                        email = lSnap.getString("email") ?: "",
                        phone = lSnap.getString("phone"),
                        profilePhotoPath = lSnap.getString("profilePhotoPath") ?: existingLocal?.profilePhotoPath,
                        preferredLanguage = lSnap.getString("preferredLanguage") ?: "en",
                        createdAt = lSnap.tsMillis("createdAt"),
                        updatedAt = lSnap.tsMillis("updatedAt"),
                        accountStatus = lSnap.getString("accountStatus") ?: "ACTIVE",
                        paymentOwnerName = lSnap.getString("paymentOwnerName"),
                        paymentUpiId = lSnap.getString("paymentUpiId"),
                        paymentInstructions = lSnap.getString("paymentInstructions"),
                        paymentQrImagePath = preservedLocalQrPath,
                        paymentQrFileName = remoteQrFileName,
                        paymentQrMimeType = lSnap.getString("paymentQrMimeType"),
                        paymentQrFileSize = lSnap.getLong("paymentQrFileSize"),
                        paymentQrSha256 = lSnap.getString("paymentQrSha256")
                    )
                )
            }

            gateway.listCollection(landlordId, "devices").forEach { d ->
                localDb.landlordDao().upsertDevice(
                    UserDeviceEntity(
                        deviceId = d.id,
                        landlordId = landlordId,
                        deviceName = d.getString("deviceName") ?: "Android Device",
                        platform = d.getString("platform") ?: "ANDROID",
                        registeredAt = d.tsMillis("registeredAt"),
                        lastActiveAt = d.tsMillis("lastActiveAt"),
                        lastSuccessfulSyncAt = d.tsMillis("lastSuccessfulSyncAt"),
                        status = d.getString("status") ?: "ACTIVE"
                    )
                )
            }

            gateway.listCollection(landlordId, "properties").forEach { d ->
                localDb.propertyUnitDao().upsertProperty(
                    PropertyEntity(
                        propertyId = d.id,
                        landlordId = landlordId,
                        propertyName = d.getString("propertyName") ?: "",
                        address = d.getString("address") ?: "",
                        propertyType = d.getString("propertyType") ?: "Residential Building",
                        totalUnits = (d.getLong("totalUnits") ?: 0L).toInt(),
                        floorCount = d.getLong("floorCount")?.toInt(),
                        defaultElectricityRatePaise = d.getLong("defaultElectricityRatePaise") ?: 0L,
                        photoPath = d.getString("photoPath"),
                        notes = d.getString("notes"),
                        createdAt = d.tsMillis("createdAt"),
                        updatedAt = d.tsMillis("updatedAt"),
                        isActive = d.getBoolean("active") ?: true
                    )
                )
            }

            gateway.listCollection(landlordId, "units").forEach { d ->
                localDb.propertyUnitDao().upsertUnit(
                    UnitEntity(
                        unitId = d.id,
                        landlordId = landlordId,
                        propertyId = d.getString("propertyId") ?: "",
                        unitName = d.getString("unitName") ?: "",
                        unitType = d.getString("unitType") ?: "ROOM",
                        floor = d.getString("floor"),
                        monthlyRentPaise = d.getLong("monthlyRentPaise") ?: 0L,
                        electricityRatePaise = d.getLong("electricityRatePaise") ?: 0L,
                        meterApplicable = d.getBoolean("meterApplicable") ?: true,
                        meterNumber = d.getString("meterNumber"),
                        occupancyStatus = d.getString("occupancyStatus") ?: "VACANT",
                        notes = d.getString("notes"),
                        createdAt = d.tsMillis("createdAt"),
                        updatedAt = d.tsMillis("updatedAt"),
                        isActive = d.getBoolean("active") ?: true
                    )
                )
            }

            gateway.listCollection(landlordId, "tenants").forEach { d ->
                localDb.tenantTenancyDao().upsertTenant(
                    TenantEntity(
                        tenantId = d.id,
                        landlordId = landlordId,
                        fullName = d.getString("fullName") ?: "",
                        mobileNumber = d.getString("mobileNumber") ?: "",
                        tenantType = d.getString("tenantType") ?: "INDIVIDUAL",
                        memberCount = (d.getLong("memberCount") ?: 1L).toInt(),
                        profilePhotoPath = d.getString("profilePhotoPath"),
                        notes = d.getString("notes"),
                        createdAt = d.tsMillis("createdAt"),
                        updatedAt = d.tsMillis("updatedAt"),
                        isActive = d.getBoolean("active") ?: true
                    )
                )
            }

            gateway.listCollection(landlordId, "tenancies").forEach { d ->
                localDb.tenantTenancyDao().upsertTenancy(
                    TenancyEntity(
                        tenancyId = d.id,
                        landlordId = landlordId,
                        propertyId = d.getString("propertyId") ?: "",
                        unitId = d.getString("unitId") ?: "",
                        tenantId = d.getString("tenantId") ?: "",
                        moveInDate = d.getString("moveInDate") ?: "",
                        moveOutDate = d.getString("moveOutDate"),
                        monthlyRentPaise = d.getLong("monthlyRentPaise") ?: 0L,
                        electricityRatePaise = d.getLong("electricityRatePaise") ?: 0L,
                        initialMeterReading = d.getLong("initialMeterReading") ?: 0L,
                        initialReadingDocumentId = d.getString("initialReadingDocumentId"),
                        depositAmountPaise = d.getLong("depositAmountPaise") ?: 0L,
                        depositReceivedDate = d.getString("depositReceivedDate"),
                        depositStatus = d.getString("depositStatus")
                            ?: if ((d.getLong("depositAmountPaise") ?: 0L) > 0L) "PAID" else "UNPAID",
                        tenancyStatus = d.getString("tenancyStatus") ?: "ACTIVE",
                        notes = d.getString("notes"),
                        createdAt = d.tsMillis("createdAt"),
                        updatedAt = d.tsMillis("updatedAt")
                    )
                )
            }

            gateway.listCollection(landlordId, "rateHistory").forEach { d ->
                localDb.electricityDao().upsertRate(
                    RateHistoryEntity(
                        rateId = d.id,
                        landlordId = landlordId,
                        propertyId = d.getString("propertyId") ?: "",
                        unitId = d.getString("unitId"),
                        rateType = d.getString("rateType") ?: "PROPERTY_DEFAULT",
                        amountPaise = d.getLong("amountPaise") ?: 0L,
                        effectiveFrom = d.getString("effectiveFrom") ?: "",
                        effectiveTo = d.getString("effectiveTo"),
                        createdAt = d.tsMillis("createdAt")
                    )
                )
            }

            gateway.listCollection(landlordId, "meterReadings").forEach { d ->
                localDb.electricityDao().upsertReading(
                    MeterReadingEntity(
                        readingId = d.id,
                        landlordId = landlordId,
                        propertyId = d.getString("propertyId") ?: "",
                        unitId = d.getString("unitId") ?: "",
                        tenancyId = d.getString("tenancyId") ?: "",
                        previousReading = d.getLong("previousReading") ?: 0L,
                        currentReading = d.getLong("currentReading") ?: 0L,
                        unitsConsumed = d.getLong("unitsConsumed") ?: 0L,
                        ratePaise = d.getLong("ratePaise") ?: 0L,
                        electricityAmountPaise = d.getLong("electricityAmountPaise") ?: 0L,
                        readingDate = d.getString("readingDate") ?: "",
                        photoDocumentId = d.getString("photoDocumentId"),
                        billId = d.getString("billId"),
                        createdAt = d.tsMillis("createdAt"),
                        correctionStatus = d.getString("correctionStatus") ?: "NORMAL",
                        billingPeriodStart = d.getString("billingPeriodStart"),
                        billingPeriodEnd = d.getString("billingPeriodEnd")
                    )
                )
            }

            // Identify tenants that still have unsynced local payments so pull never regresses
            // their locally reconciled bill totals before those payments finish uploading.
            val syncDao = localDb.documentNotificationSyncDao()
            val unsyncedPaymentIds = syncDao.getReconcilableSyncItems(landlordId)
                .filter { it.entityType == "PAYMENT" }
                .mapTo(HashSet()) { it.entityId }
            val localPaymentsById = localDb.billingPaymentDao().getPayments(landlordId)
                .associateBy { it.paymentId }
            val tenantsWithUnsyncedPayments = unsyncedPaymentIds
                .mapNotNull { localPaymentsById[it]?.tenantId }
                .toHashSet()
            val existingLocalBills = localDb.billingPaymentDao().getBills(landlordId)
                .associateBy { it.billId }

            gateway.listCollection(landlordId, "bills").forEach { d ->
                val tenantId = d.getString("tenantId") ?: ""
                val localBill = existingLocalBills[d.id]
                val preserveLocalPaidSnapshot = localBill != null && tenantId in tenantsWithUnsyncedPayments
                localDb.billingPaymentDao().upsertBill(
                    BillEntity(
                        billId = d.id,
                        landlordId = landlordId,
                        billNumber = d.getString("billNumber") ?: "",
                        propertyId = d.getString("propertyId") ?: "",
                        unitId = d.getString("unitId") ?: "",
                        tenantId = tenantId,
                        tenancyId = d.getString("tenancyId") ?: "",
                        billingPeriodStart = d.getString("billingPeriodStart") ?: "",
                        billingPeriodEnd = d.getString("billingPeriodEnd") ?: "",
                        billDate = d.getString("billDate") ?: "",
                        rentAmountPaise = d.getLong("rentAmountPaise") ?: 0L,
                        electricityAmountPaise = d.getLong("electricityAmountPaise") ?: 0L,
                        previousOutstandingPaise = d.getLong("previousOutstandingPaise") ?: 0L,
                        totalCurrentChargesPaise = d.getLong("totalCurrentChargesPaise") ?: 0L,
                        totalPayablePaise = d.getLong("totalPayablePaise") ?: 0L,
                        totalPaidPaise = if (preserveLocalPaidSnapshot) localBill.totalPaidPaise else (d.getLong("totalPaidPaise") ?: 0L),
                        remainingAmountPaise = if (preserveLocalPaidSnapshot) localBill.remainingAmountPaise else (d.getLong("remainingAmountPaise") ?: 0L),
                        status = if (preserveLocalPaidSnapshot) localBill.status else (d.getString("status") ?: "NOT_PAID"),
                        calculationSnapshot = d.getString("calculationSnapshot"),
                        correctionVersion = (d.getLong("correctionVersion") ?: 1L).toInt(),
                        createdAt = d.tsMillis("createdAt"),
                        updatedAt = d.tsMillis("updatedAt")
                    )
                )
            }

            val remoteLineItems = gateway.listCollection(landlordId, "billLineItems").map { d ->
                BillLineItemEntity(
                    lineItemId = d.id,
                    landlordId = landlordId,
                    billId = d.getString("billId") ?: "",
                    itemType = d.getString("itemType") ?: "RENT",
                    description = d.getString("description") ?: "",
                    quantity = d.getLong("quantity") ?: 1L,
                    unitRatePaise = d.getLong("unitRatePaise") ?: 0L,
                    amountPaise = d.getLong("amountPaise") ?: 0L,
                    referenceId = d.getString("referenceId")
                )
            }
            if (remoteLineItems.isNotEmpty()) {
                localDb.billingPaymentDao().upsertLineItems(remoteLineItems)
            }

            val remoteAllocs = gateway.listCollection(landlordId, "paymentAllocations")
            val remoteAllocIdsByPayment = remoteAllocs.groupBy { it.getString("paymentId") ?: "" }

            gateway.listCollection(landlordId, "payments").forEach { d ->
                localDb.billingPaymentDao().upsertPayment(
                    PaymentEntity(
                        paymentId = d.id,
                        landlordId = landlordId,
                        paymentNumber = d.getString("paymentNumber") ?: "",
                        tenantId = d.getString("tenantId") ?: "",
                        unitId = d.getString("unitId") ?: "",
                        billId = d.getString("billId") ?: "",
                        amountPaise = d.getLong("amountPaise") ?: 0L,
                        paymentMethod = d.getString("paymentMethod") ?: "CASH",
                        paymentDate = d.getString("paymentDate") ?: "",
                        recordedAt = d.getString("recordedAt") ?: "",
                        transactionReference = d.getString("transactionReference"),
                        notes = d.getString("notes"),
                        proofDocumentId = d.getString("proofDocumentId"),
                        syncStatus = "SYNCED",
                        paymentStatus = d.getString("paymentStatus") ?: "ACCEPTED",
                        receiptId = d.getString("receiptId"),
                        idempotencyKey = d.getString("idempotencyKey") ?: d.id,
                        createdAt = d.tsMillis("createdAt")
                    )
                )
                if (d.id in unsyncedPaymentIds && remoteAllocIdsByPayment[d.id].orEmpty().isNotEmpty()) {
                    syncDao.markEntityQueueSynced(landlordId, "PAYMENT", d.id)
                }
            }

            if (remoteAllocs.isNotEmpty()) {
                localDb.billingPaymentDao().upsertAllocations(
                    remoteAllocs.map { d ->
                        PaymentAllocationEntity(
                            allocationId = d.id,
                            landlordId = landlordId,
                            paymentId = d.getString("paymentId") ?: "",
                            originalBillId = d.getString("originalBillId") ?: "",
                            allocatedAmountPaise = d.getLong("allocatedAmountPaise") ?: 0L,
                            createdAt = d.tsMillis("createdAt")
                        )
                    }
                )
                remoteAllocs.forEach { d ->
                    syncDao.markEntityQueueSynced(landlordId, "PAYMENT_ALLOCATION", d.id)
                }
            }

            gateway.listCollection(landlordId, "deposits").forEach { d ->
                localDb.tenantTenancyDao().upsertDeposit(
                    DepositEntity(
                        depositId = d.id,
                        landlordId = landlordId,
                        tenancyId = d.getString("tenancyId") ?: "",
                        tenantId = d.getString("tenantId") ?: "",
                        unitId = d.getString("unitId") ?: "",
                        depositAmountPaise = d.getLong("depositAmountPaise") ?: 0L,
                        receivedDate = d.getString("receivedDate") ?: "",
                        refundAmountPaise = d.getLong("refundAmountPaise") ?: 0L,
                        refundDate = d.getString("refundDate"),
                        status = d.getString("status") ?: "ACTIVE",
                        createdAt = d.tsMillis("createdAt"),
                        updatedAt = d.tsMillis("updatedAt")
                    )
                )
            }

            gateway.listCollection(landlordId, "receipts").forEach { d ->
                localDb.billingPaymentDao().upsertReceipt(
                    ReceiptEntity(
                        receiptId = d.id,
                        landlordId = landlordId,
                        receiptNumber = d.getString("receiptNumber") ?: "",
                        paymentId = d.getString("paymentId") ?: "",
                        tenantId = d.getString("tenantId") ?: "",
                        billId = d.getString("billId") ?: "",
                        amountPaise = d.getLong("amountPaise") ?: 0L,
                        receiptDate = d.getString("receiptDate") ?: "",
                        pdfStoragePath = d.getString("pdfStoragePath"),
                        status = d.getString("status") ?: "ISSUED"
                    )
                )
            }

            val existingDocsById = localDb.documentNotificationSyncDao().getDocuments(landlordId)
                .associateBy { it.documentId }
            gateway.listCollection(landlordId, "documents").forEach { d ->
                val remotePath = d.getString("storagePath") ?: ""
                val localExisting = existingDocsById[d.id]
                // Attachments are stored locally on-device; preserve this device's local path if present.
                val resolvedPath = if (localExisting != null && localExisting.storagePath.isNotBlank() &&
                    !localExisting.storagePath.startsWith("landlords/")
                ) {
                    localExisting.storagePath
                } else {
                    remotePath
                }
                localDb.documentNotificationSyncDao().upsertDocument(
                    DocumentEntity(
                        documentId = d.id,
                        landlordId = landlordId,
                        propertyId = d.getString("propertyId"),
                        unitId = d.getString("unitId"),
                        tenantId = d.getString("tenantId"),
                        tenancyId = d.getString("tenancyId"),
                        billId = d.getString("billId"),
                        paymentId = d.getString("paymentId"),
                        documentType = d.getString("documentType") ?: "OTHER",
                        fileName = d.getString("fileName") ?: "document",
                        storagePath = resolvedPath,
                        mimeType = d.getString("mimeType") ?: "application/octet-stream",
                        fileSize = d.getLong("fileSize") ?: 0L,
                        uploadedAt = d.tsMillis("createdAt"),
                        uploadStatus = "LOCAL_ONLY"
                    )
                )
            }

            gateway.listCollection(landlordId, "notifications").forEach { d ->
                val type = d.getString("notificationType")
                if (!NotificationTypes.isAllowed(type)) return@forEach
                val existing = localDb.documentNotificationSyncDao().getNotification(landlordId, d.id)
                val remoteRead = d.getBoolean("read") ?: false
                val remoteResolved = d.getBoolean("resolved") ?: false
                localDb.documentNotificationSyncDao().upsertNotification(
                    NotificationEntity(
                        notificationId = d.id,
                        landlordId = landlordId,
                        title = d.getString("title") ?: "",
                        message = d.getString("message") ?: "",
                        notificationType = type!!,
                        relatedEntityId = d.getString("relatedEntityId"),
                        isRead = remoteRead || (existing?.isRead == true && remoteResolved),
                        createdAt = d.tsMillis("createdAt"),
                        relatedEntityType = d.getString("relatedEntityType"),
                        propertyId = d.getString("propertyId"),
                        unitId = d.getString("unitId"),
                        tenantId = d.getString("tenantId"),
                        tenancyId = d.getString("tenancyId"),
                        billId = d.getString("billId"),
                        paymentId = d.getString("paymentId"),
                        billingPeriod = d.getString("billingPeriod"),
                        isResolved = remoteResolved || (existing?.isResolved == true)
                    )
                )
            }

            gateway.listCollection(landlordId, "tenancyReminders").forEach { d ->
                val remote = TenancyReminderEntity(
                    reminderId = d.id,
                    landlordId = landlordId,
                    tenancyId = d.getString("tenancyId") ?: "",
                    propertyId = d.getString("propertyId") ?: "",
                    unitId = d.getString("unitId") ?: "",
                    tenantId = d.getString("tenantId") ?: "",
                    cycleKey = d.getString("cycleKey") ?: "",
                    billingPeriodStart = d.getString("billingPeriodStart") ?: "",
                    billingPeriodEnd = d.getString("billingPeriodEnd") ?: "",
                    dueDate = d.getString("dueDate") ?: "",
                    stage = d.getString("stage") ?: "READING_PENDING",
                    readingCompleted = d.getBoolean("readingCompleted") ?: false,
                    billCompleted = d.getBoolean("billCompleted") ?: false,
                    readingId = d.getString("readingId"),
                    billId = d.getString("billId"),
                    lastNotifiedSlotKey = d.getString("lastNotifiedSlotKey"),
                    lastNotifiedDate = d.getString("lastNotifiedDate"),
                    dailySentCount = (d.getLong("dailySentCount") ?: 0L).toInt().coerceIn(0, 2),
                    lastNotifiedDeviceId = d.getString("lastNotifiedDeviceId"),
                    createdAt = d.tsMillis("createdAt"),
                    updatedAt = d.tsMillis("updatedAt")
                )
                val existing = localDb.reminderDao().getReminder(landlordId, remote.reminderId)
                val merged = if (existing == null) {
                    remote
                } else {
                    val readingDone = existing.readingCompleted || remote.readingCompleted
                    val billDone = existing.billCompleted || remote.billCompleted
                    val stage = when {
                        existing.stage == "CANCELLED" || remote.stage == "CANCELLED" -> "CANCELLED"
                        billDone -> "COMPLETED"
                        readingDone -> "BILL_PENDING"
                        else -> "READING_PENDING"
                    }
                    val useRemoteSlot = (remote.lastNotifiedSlotKey ?: "") >= (existing.lastNotifiedSlotKey ?: "")
                    val mergedDate = maxOf(existing.lastNotifiedDate ?: "", remote.lastNotifiedDate ?: "").ifBlank { null }
                    val mergedDailyCount = when {
                        existing.lastNotifiedDate == mergedDate && remote.lastNotifiedDate == mergedDate ->
                            maxOf(existing.dailySentCount, remote.dailySentCount)
                        remote.lastNotifiedDate == mergedDate -> remote.dailySentCount
                        existing.lastNotifiedDate == mergedDate -> existing.dailySentCount
                        else -> 0
                    }.coerceIn(0, 2)
                    remote.copy(
                        stage = stage,
                        readingCompleted = readingDone,
                        billCompleted = billDone,
                        readingId = remote.readingId ?: existing.readingId,
                        billId = remote.billId ?: existing.billId,
                        lastNotifiedSlotKey = if (useRemoteSlot) remote.lastNotifiedSlotKey else existing.lastNotifiedSlotKey,
                        lastNotifiedDate = mergedDate,
                        dailySentCount = mergedDailyCount,
                        lastNotifiedDeviceId = if (useRemoteSlot) remote.lastNotifiedDeviceId else existing.lastNotifiedDeviceId,
                        updatedAt = maxOf(existing.updatedAt, remote.updatedAt)
                    )
                }
                localDb.reminderDao().upsertReminder(merged)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "landlords/$landlordId")
        }
    }

    /**
     * Deletes ONLY the authenticated landlord's business subcollections in Firestore,
     * preserving the landlord root document, devices subcollection, and authentication state.
     */
    suspend fun clearAllLandlordBusinessData(landlordId: String): Result<Unit> = syncMutex.withLock {
        clearAllLandlordBusinessDataInternal(landlordId)
    }

    private suspend fun clearAllLandlordBusinessDataInternal(landlordId: String): Result<Unit> {
        var rootExists = false
        return try {
            requireLandlordUid(landlordId)
            val rootSnap = gateway.getDoc(landlordId, null, landlordId)
            rootExists = rootSnap.exists
            if (rootExists) {
                gateway.updateDoc(
                    landlordId,
                    null,
                    landlordId,
                    mapOf(
                        "accountStatus" to "CLEARING",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val businessCollections = listOf(
                "billLineItems",
                "paymentAllocations",
                "receipts",
                "payments",
                "bills",
                "meterReadings",
                "rateHistory",
                "meters",
                "deposits",
                "tenancyReminders",
                "tenancies",
                "tenants",
                "units",
                "properties",
                "documents",
                "notifications",
                "auditLogs"
            )

            for (collectionName in businessCollections) {
                gateway.deleteCollectionBatch(landlordId, collectionName)
            }

            if (rootExists) {
                gateway.updateDoc(
                    landlordId,
                    null,
                    landlordId,
                    mapOf(
                        "accountStatus" to "ACTIVE",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            if (rootExists) {
                runCatching {
                    gateway.updateDoc(
                        landlordId,
                        null,
                        landlordId,
                        mapOf(
                            "accountStatus" to "ACTIVE",
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            throw e
        } catch (e: Exception) {
            if (rootExists) {
                runCatching {
                    gateway.updateDoc(
                        landlordId,
                        null,
                        landlordId,
                        mapOf(
                            "accountStatus" to "ACTIVE",
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            handleFirestoreError(e, OperationType.DELETE, "landlords/$landlordId")
            Result.failure(e)
        }
    }
}
