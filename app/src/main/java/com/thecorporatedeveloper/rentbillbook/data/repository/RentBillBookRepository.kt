package com.thecorporatedeveloper.rentbillbook.data.repository

import android.content.Context
import com.thecorporatedeveloper.rentbillbook.core.common.DateUtils
import com.thecorporatedeveloper.rentbillbook.core.common.MoneyFormatter
import com.thecorporatedeveloper.rentbillbook.core.common.NotificationContract
import com.thecorporatedeveloper.rentbillbook.core.common.NotificationHelper
import com.thecorporatedeveloper.rentbillbook.core.common.NotificationTypes
import com.thecorporatedeveloper.rentbillbook.core.database.AuditLogEntity
import com.thecorporatedeveloper.rentbillbook.core.database.BillEntity
import com.thecorporatedeveloper.rentbillbook.core.database.BillLineItemEntity
import com.thecorporatedeveloper.rentbillbook.core.database.DepositEntity
import com.thecorporatedeveloper.rentbillbook.core.database.DocumentEntity
import com.thecorporatedeveloper.rentbillbook.core.database.LandlordEntity
import com.thecorporatedeveloper.rentbillbook.core.database.MeterEntity
import com.thecorporatedeveloper.rentbillbook.core.database.MeterReadingEntity
import com.thecorporatedeveloper.rentbillbook.core.database.NotificationEntity
import com.thecorporatedeveloper.rentbillbook.core.database.PaymentAllocationEntity
import com.thecorporatedeveloper.rentbillbook.core.database.PaymentEntity
import com.thecorporatedeveloper.rentbillbook.core.database.PropertyEntity
import com.thecorporatedeveloper.rentbillbook.core.database.RateHistoryEntity
import com.thecorporatedeveloper.rentbillbook.core.database.ReceiptEntity
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import com.thecorporatedeveloper.rentbillbook.core.backup.BackupOperationProgress
import com.thecorporatedeveloper.rentbillbook.core.backup.BackupZipManager
import com.thecorporatedeveloper.rentbillbook.core.backup.CompleteBackupReport
import com.thecorporatedeveloper.rentbillbook.core.backup.CompleteRestoreReport
import com.thecorporatedeveloper.rentbillbook.core.backup.RestoreMode
import com.thecorporatedeveloper.rentbillbook.core.backup.UnifiedBackupInspectionSummary
import com.thecorporatedeveloper.rentbillbook.core.common.AttachmentStorageManager
import com.thecorporatedeveloper.rentbillbook.core.pdf.PdfExportService
import com.thecorporatedeveloper.rentbillbook.core.database.RentBillBookDatabase
import com.thecorporatedeveloper.rentbillbook.core.database.SyncQueueEntity
import com.thecorporatedeveloper.rentbillbook.core.database.TenancyEntity
import com.thecorporatedeveloper.rentbillbook.core.database.TenancyReminderEntity
import com.thecorporatedeveloper.rentbillbook.core.database.TenantEntity
import com.thecorporatedeveloper.rentbillbook.core.database.UnitEntity
import com.thecorporatedeveloper.rentbillbook.core.database.UserDeviceEntity
import com.thecorporatedeveloper.rentbillbook.core.firebase.FirestoreSyncService
import com.thecorporatedeveloper.rentbillbook.core.reminder.MonthlyReminderScheduler
import com.thecorporatedeveloper.rentbillbook.core.reminder.ReminderEngine
import com.thecorporatedeveloper.rentbillbook.core.security.PinSecurityManager
import com.thecorporatedeveloper.rentbillbook.core.sync.SyncWorker
import com.thecorporatedeveloper.rentbillbook.domain.model.BulkGenerationSummary
import com.thecorporatedeveloper.rentbillbook.domain.usecase.BillingEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject
import java.util.TimeZone
import java.util.UUID

data class TenancyLinkSummary(
    val billCount: Int = 0,
    val paymentCount: Int = 0,
    val readingCount: Int = 0,
    val depositCount: Int = 0
) {
    val hasFinancialOrReadingHistory: Boolean
        get() = billCount > 0 || paymentCount > 0 || readingCount > 0

    val canPermanentlyDelete: Boolean
        get() = billCount == 0 && paymentCount == 0 && readingCount == 0 && depositCount == 0
}

data class ClearDataResult(
    val localCleared: Boolean,
    val cloudCleared: Boolean,
    val pendingCloudWipe: Boolean,
    val message: String
)

data class BackupInspectionSummary(
    val backupVersion: Int,
    val landlordId: String,
    val exportedAtUtc: String,
    val propertiesCount: Int,
    val unitsCount: Int,
    val tenantsCount: Int,
    val tenanciesCount: Int,
    val readingsCount: Int,
    val billsCount: Int,
    val paymentsCount: Int,
    val depositsCount: Int,
    val receiptsCount: Int,
    val documentsCount: Int,
    val rateHistoryCount: Int
) {
    val totalRecords: Int
        get() = propertiesCount + unitsCount + tenantsCount + tenanciesCount +
            readingsCount + billsCount + paymentsCount + depositsCount +
            receiptsCount + documentsCount + rateHistoryCount
}

/**
 * Offline-first Room + SyncQueue + Firestore Repository coordinating all 19 entities.
 * Every write validates business rules, persists locally immediately, writes an AuditLog,
 * enqueues SyncQueue, and triggers WorkManager background sync.
 */
class RentBillBookRepository(
    private val context: Context,
    private val db: RentBillBookDatabase,
    private val syncService: FirestoreSyncService,
    private val securityManager: PinSecurityManager
) {
    val backupZipManager: BackupZipManager by lazy {
        BackupZipManager(context.applicationContext, db, securityManager)
    }

    private val isoDateRegex = Regex("^\\d{4}-\\d{2}-\\d{2}$")

    private fun isValidIsoDate(date: String): Boolean = isoDateRegex.matches(date.trim())
    private fun uuid(prefix: String): String =
        "${prefix}_${UUID.randomUUID().toString().replace("-", "").take(16)}"

    // --- REACTIVE OBSERVATION FLOWS ---
    fun observeLandlord(landlordId: String): Flow<LandlordEntity?> = db.landlordDao().observeLandlord(landlordId)
    fun observeDevices(landlordId: String): Flow<List<UserDeviceEntity>> = db.landlordDao().observeDevices(landlordId)
    fun observeProperties(landlordId: String): Flow<List<PropertyEntity>> = db.propertyUnitDao().observeProperties(landlordId)
    fun observeUnits(landlordId: String): Flow<List<UnitEntity>> = db.propertyUnitDao().observeAllUnits(landlordId)
    fun observeTenants(landlordId: String): Flow<List<TenantEntity>> = db.tenantTenancyDao().observeTenants(landlordId)
    fun observeTenancies(landlordId: String): Flow<List<TenancyEntity>> = db.tenantTenancyDao().observeTenancies(landlordId)
    fun observeDeposits(landlordId: String): Flow<List<DepositEntity>> = db.tenantTenancyDao().observeDeposits(landlordId)
    fun observeRateHistory(landlordId: String): Flow<List<RateHistoryEntity>> = db.electricityDao().observeRateHistory(landlordId)
    fun observeMeterReadings(landlordId: String): Flow<List<MeterReadingEntity>> = db.electricityDao().observeMeterReadings(landlordId)
    fun observeBills(landlordId: String): Flow<List<BillEntity>> = db.billingPaymentDao().observeBills(landlordId)
    fun observePayments(landlordId: String): Flow<List<PaymentEntity>> = db.billingPaymentDao().observePayments(landlordId)
    fun observeAllocations(landlordId: String): Flow<List<PaymentAllocationEntity>> = db.billingPaymentDao().observeAllocations(landlordId)
    fun observeReceipts(landlordId: String): Flow<List<ReceiptEntity>> = db.billingPaymentDao().observeReceipts(landlordId)
    fun observeDocuments(landlordId: String): Flow<List<DocumentEntity>> = db.documentNotificationSyncDao().observeDocuments(landlordId)
    fun observeNotifications(landlordId: String): Flow<List<NotificationEntity>> = db.documentNotificationSyncDao().observeNotifications(landlordId)
    fun observeAuditLogs(landlordId: String): Flow<List<AuditLogEntity>> = db.documentNotificationSyncDao().observeAuditLogs(landlordId)
    fun observeSyncQueue(landlordId: String): Flow<List<SyncQueueEntity>> = db.documentNotificationSyncDao().observeSyncQueue(landlordId)
    fun observeReminders(landlordId: String): Flow<List<TenancyReminderEntity>> = db.reminderDao().observeReminders(landlordId)

    suspend fun getReminders(landlordId: String): List<TenancyReminderEntity> =
        db.reminderDao().getReminders(landlordId)

    suspend fun getLineItemsForBill(landlordId: String, billId: String): List<BillLineItemEntity> =
        db.billingPaymentDao().getLineItemsForBill(landlordId, billId)

    suspend fun updateReceiptPdfPath(landlordId: String, receiptId: String, pdfStoragePath: String) {
        val existing = db.billingPaymentDao().getReceipts(landlordId).firstOrNull { it.receiptId == receiptId } ?: return
        if (existing.pdfStoragePath == pdfStoragePath) return
        val trimmed = pdfStoragePath.take(500)
        db.billingPaymentDao().upsertReceipt(existing.copy(pdfStoragePath = trimmed))
        enqueue(
            landlordId,
            "RECEIPT",
            receiptId,
            "UPDATE",
            JSONObject().apply {
                put("pdfStoragePath", trimmed)
                put("status", existing.status)
            }
        )
    }

    // --- SYNC & AUDIT HELPERS ---
    private suspend fun enqueue(
        landlordId: String,
        entityType: String,
        entityId: String,
        opType: String,
        payload: JSONObject,
        triggerWorker: Boolean = true
    ) {
        val now = System.currentTimeMillis()
        db.documentNotificationSyncDao().enqueueSync(
            SyncQueueEntity(
                operationId = uuid("sync"),
                landlordId = landlordId,
                entityType = entityType,
                entityId = entityId,
                operationType = opType,
                payload = payload.toString(),
                createdAt = now,
                retryCount = 0,
                syncStatus = "PENDING_SYNC"
            )
        )
        if (triggerWorker) {
            SyncWorker.enqueueNow(context, landlordId)
        }
    }

    private suspend fun logAudit(
        landlordId: String,
        entityType: String,
        entityId: String,
        actionType: String,
        previousValues: String? = null,
        newValues: String? = null
    ) {
        val deviceId = securityManager.getOrCreateDeviceId()
        val now = System.currentTimeMillis()
        val audit = AuditLogEntity(
            auditId = uuid("aud"),
            landlordId = landlordId,
            entityType = entityType,
            entityId = entityId,
            actionType = actionType,
            previousValues = previousValues,
            newValues = newValues,
            performedBy = landlordId,
            deviceId = deviceId,
            createdAt = now
        )
        db.documentNotificationSyncDao().insertAuditLog(audit)
        enqueue(
            landlordId,
            "AUDIT_LOG",
            audit.auditId,
            "CREATE",
            JSONObject().apply {
                put("entityType", entityType)
                put("entityId", entityId)
                put("actionType", actionType)
                if (previousValues != null) put("previousValues", previousValues)
                if (newValues != null) put("newValues", newValues)
                put("deviceId", deviceId)
            }
        )
    }

    private suspend fun addNotification(
        landlordId: String,
        title: String,
        message: String,
        type: String,
        relatedEntityId: String? = null,
        notificationId: String = uuid("ntf"),
        relatedEntityType: String? = null,
        propertyId: String? = null,
        unitId: String? = null,
        tenantId: String? = null,
        tenancyId: String? = null,
        billId: String? = null,
        paymentId: String? = null,
        billingPeriod: String? = null,
        createdAt: Long = System.currentTimeMillis(),
        showSystemTray: Boolean = true
    ) {
        if (!NotificationTypes.isAllowed(type)) return
        val existing = db.documentNotificationSyncDao().getNotification(landlordId, notificationId)
        if (existing != null && !existing.isResolved && existing.notificationType == NotificationTypes.PAYMENT_RECEIVED) {
            // Strict duplicate prevention for identical payment receipts
            return
        }
        val notif = NotificationEntity(
            notificationId = notificationId,
            landlordId = landlordId,
            title = title,
            message = message,
            notificationType = type,
            relatedEntityId = relatedEntityId,
            isRead = false,
            createdAt = createdAt,
            relatedEntityType = relatedEntityType,
            propertyId = propertyId,
            unitId = unitId,
            tenantId = tenantId,
            tenancyId = tenancyId,
            billId = billId,
            paymentId = paymentId,
            billingPeriod = billingPeriod,
            isResolved = false
        )
        db.documentNotificationSyncDao().upsertNotification(notif)
        enqueue(
            landlordId,
            "NOTIFICATION",
            notif.notificationId,
            if (existing == null) "CREATE" else "UPDATE",
            buildNotificationSyncPayload(notif, isCreate = existing == null)
        )
        if (showSystemTray) {
            val prefs = securityManager.preferencesFlow.first()
            if (prefs.notificationsEnabled && type == NotificationTypes.PAYMENT_RECEIVED) {
                val targetPaymentId = paymentId ?: relatedEntityId ?: notif.notificationId
                NotificationHelper.showPaymentReceivedNotification(
                    context = context,
                    title = title,
                    message = message,
                    paymentId = targetPaymentId,
                    notificationId = notif.notificationId
                )
            }
        }
    }

    private fun buildNotificationSyncPayload(notif: NotificationEntity, isCreate: Boolean): JSONObject {
        return JSONObject().apply {
            if (isCreate) {
                put("title", notif.title)
                put("message", notif.message)
                put("notificationType", notif.notificationType)
                notif.relatedEntityId?.let { put("relatedEntityId", it) }
                notif.relatedEntityType?.let { put("relatedEntityType", it) }
                notif.propertyId?.let { put("propertyId", it) }
                notif.unitId?.let { put("unitId", it) }
                notif.tenantId?.let { put("tenantId", it) }
                notif.tenancyId?.let { put("tenancyId", it) }
                notif.billId?.let { put("billId", it) }
                notif.paymentId?.let { put("paymentId", it) }
                notif.billingPeriod?.let { put("billingPeriod", it) }
                put("read", notif.isRead)
                put("resolved", notif.isResolved)
            } else {
                put("read", notif.isRead)
                put("resolved", notif.isResolved)
                put("message", notif.message)
            }
        }
    }

    private fun formatFullMonthName(isoDate: String): String {
        return try {
            val inFmt = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
            val outFmt = java.text.SimpleDateFormat("MMMM", java.util.Locale.ENGLISH)
            val parsed = inFmt.parse(isoDate.take(10))
            if (parsed != null) outFmt.format(parsed) else isoDate.take(7)
        } catch (_: Exception) {
            isoDate.take(7)
        }
    }

    // --- 1. LANDLORD & DEVICE MANAGEMENT ---
    suspend fun ensureLandlordProfileAndDevice(landlordId: String, fullName: String, email: String): Result<LandlordEntity> {
        val now = System.currentTimeMillis()
        val safeName = fullName.trim().ifBlank { "Landlord" }.take(120)
        val safeEmail = email.trim().takeIf { it.length >= 3 }?.take(180) ?: "landlord@rentbillbook.app"
        val existing = db.landlordDao().getLandlord(landlordId)
        val profile = existing ?: LandlordEntity(
            landlordId = landlordId,
            fullName = safeName,
            email = safeEmail,
            preferredLanguage = securityManager.preferencesFlow.first().languageCode,
            createdAt = now,
            updatedAt = now,
            accountStatus = "ACTIVE"
        )
        db.landlordDao().upsert(profile)
        if (existing == null) {
            enqueue(
                landlordId = landlordId,
                entityType = "LANDLORD",
                entityId = landlordId,
                opType = "CREATE",
                payload = JSONObject().apply {
                    put("fullName", profile.fullName)
                    put("email", profile.email)
                    put("preferredLanguage", profile.preferredLanguage)
                    put("accountStatus", profile.accountStatus)
                },
                triggerWorker = false
            )
        }

        val deviceId = securityManager.getOrCreateDeviceId()
        val existingDevice = db.landlordDao().getDevices(landlordId).firstOrNull { it.deviceId == deviceId }
        val deviceName = securityManager.getDeviceName().trim().ifBlank { "Android Device" }.take(120)
        val device = existingDevice?.copy(
            deviceName = deviceName,
            lastActiveAt = now
        ) ?: UserDeviceEntity(
            deviceId = deviceId,
            landlordId = landlordId,
            deviceName = deviceName,
            platform = "ANDROID",
            registeredAt = now,
            lastActiveAt = now,
            lastSuccessfulSyncAt = 0L,
            status = "ACTIVE"
        )
        db.landlordDao().upsertDevice(device)
        if (existingDevice == null) {
            enqueue(
                landlordId = landlordId,
                entityType = "DEVICE",
                entityId = deviceId,
                opType = "CREATE",
                payload = JSONObject().apply {
                    put("deviceName", device.deviceName)
                    put("platform", device.platform)
                    put("status", device.status)
                },
                triggerWorker = false
            )
        }
        SyncWorker.schedulePeriodic(context, landlordId)
        reconcileAndProcessReminders(landlordId, emitDueNotifications = false)
        return Result.success(profile)
    }

    suspend fun updateLandlordProfile(
        landlordId: String,
        fullName: String,
        phone: String?,
        languageCode: String? = null,
        profilePhotoPath: String? = null,
        clearProfilePhoto: Boolean = false
    ): Result<Unit> {
        if (fullName.isBlank()) return Result.failure(IllegalArgumentException("Full name is required."))
        val existing = db.landlordDao().getLandlord(landlordId)
            ?: return Result.failure(IllegalStateException("Profile not found."))
        val resolvedPhotoPath = when {
            clearProfilePhoto -> null
            profilePhotoPath != null -> profilePhotoPath.trim().ifBlank { null }?.let { raw ->
                AttachmentStorageManager.persistEntityPhotoFromSource(context, "landlord_avatar", landlordId, raw)?.absolutePath
                    ?: raw
            }
            else -> existing.profilePhotoPath
        }
        val updated = existing.copy(
            fullName = fullName.trim(),
            phone = phone?.trim()?.ifBlank { null },
            profilePhotoPath = resolvedPhotoPath,
            preferredLanguage = languageCode ?: existing.preferredLanguage,
            updatedAt = System.currentTimeMillis()
        )
        db.landlordDao().upsert(updated)
        enqueue(
            landlordId,
            "LANDLORD",
            landlordId,
            "UPDATE",
            JSONObject().apply {
                put("fullName", updated.fullName)
                if (updated.phone != null) put("phone", updated.phone)
                if (updated.profilePhotoPath != null) put("profilePhotoPath", updated.profilePhotoPath)
                put("preferredLanguage", updated.preferredLanguage)
            }
        )
        return Result.success(Unit)
    }

    suspend fun revokeDevice(landlordId: String, deviceId: String): Result<Unit> {
        val currentDeviceId = securityManager.getOrCreateDeviceId()
        if (deviceId == currentDeviceId) {
            return Result.failure(IllegalStateException("You cannot revoke the currently active device."))
        }
        val target = db.landlordDao().getDevices(landlordId).firstOrNull { it.deviceId == deviceId }
            ?: return Result.failure(IllegalArgumentException("Device not found for this account."))
        if (target.status == "REVOKED") {
            return Result.success(Unit)
        }
        db.landlordDao().revokeDevice(landlordId, deviceId)
        enqueue(
            landlordId,
            "DEVICE",
            deviceId,
            "UPDATE",
            JSONObject().apply { put("status", "REVOKED") }
        )
        logAudit(landlordId, "DEVICE", deviceId, "REVOKE", newValues = "{\"status\":\"REVOKED\"}")
        return Result.success(Unit)
    }

    suspend fun setAutoSyncEnabled(landlordId: String, enabled: Boolean) {
        securityManager.setAutoSyncEnabled(enabled)
        if (enabled) {
            SyncWorker.schedulePeriodic(context, landlordId)
            SyncWorker.enqueueNow(context, landlordId)
        } else {
            SyncWorker.cancelAllScheduledSync(context)
        }
    }

    suspend fun syncNow(
        landlordId: String,
        allowWhenAutoSyncDisabled: Boolean = false
    ): Result<Int> {
        if (!allowWhenAutoSyncDisabled && !securityManager.isAutoSyncEnabled()) {
            return Result.success(0)
        }
        val deviceId = securityManager.getOrCreateDeviceId()
        val res = syncService.syncAll(
            landlordId = landlordId,
            deviceId = deviceId,
            allowWhenAutoSyncDisabled = allowWhenAutoSyncDisabled
        )
        reconcileAndProcessReminders(landlordId, emitDueNotifications = false)
        return res
    }

    /**
     * Safely repairs any stuck or unsynced payments/allocations after a backup restore by:
     * 1. Creating a local ZIP safety backup first (preserving original data before any repair).
     * 2. Re-enqueuing any locally stored bills, payments, or allocations missing from Firestore
     *    without altering amounts or original IDs.
     * 3. Running authoritative dependency-ordered Firestore reconciliation.
     */
    suspend fun repairAndReconcilePaymentSync(
        landlordId: String,
        allowWhenAutoSyncDisabled: Boolean = false
    ): Result<Int> {
        if (!allowWhenAutoSyncDisabled && !securityManager.isAutoSyncEnabled()) {
            return Result.success(0)
        }
        // Step 1: Create local safety backup prior to repairing sync state
        runCatching {
            backupZipManager.createCompleteZipBackup(
                landlordId = landlordId,
                recordTimestamp = false
            )
        }
        val deviceId = securityManager.getOrCreateDeviceId()
        val res = syncService.repairAndReconcileFinancialSync(
            landlordId = landlordId,
            deviceId = deviceId,
            allowWhenAutoSyncDisabled = allowWhenAutoSyncDisabled
        )
        reconcileAndProcessReminders(landlordId, emitDueNotifications = false)
        return res
    }

    /**
     * Reconciles all active/inactive tenancies against ReminderEngine, persists & queues synced
     * reminder state changes, cancels obsolete notifications, optionally emits due 11 AM / 5 PM
     * local notifications, and reschedules the next WorkManager trigger.
     */
    suspend fun reconcileAndProcessReminders(
        landlordId: String,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = ReminderEngine.resolveTimeZone(),
        emitDueNotifications: Boolean = false,
        scheduleWork: Boolean = true
    ): ReminderEngine.EvaluationResult {
        val tenancies = db.tenantTenancyDao().getTenancies(landlordId)
        val units = db.propertyUnitDao().getAllUnits(landlordId)
        val tenants = db.tenantTenancyDao().getTenants(landlordId)
        val readings = db.electricityDao().getMeterReadings(landlordId)
        val bills = db.billingPaymentDao().getBills(landlordId)
        val existingReminders = db.reminderDao().getReminders(landlordId)
        val existingById = existingReminders.associateBy { it.reminderId }
        val deviceId = securityManager.getOrCreateDeviceId()

        val result = ReminderEngine.evaluateAll(
            landlordId = landlordId,
            tenancies = tenancies,
            units = units,
            tenants = tenants,
            readings = readings,
            bills = bills,
            existingReminders = existingReminders,
            nowMillis = nowMillis,
            deviceId = deviceId,
            timeZone = timeZone,
            emitDueNotifications = emitDueNotifications
        )

        if (result.upserts.isNotEmpty()) {
            db.reminderDao().upsertReminders(result.upserts)
            result.upserts.forEach { rem ->
                val isNew = existingById[rem.reminderId] == null
                enqueue(
                    landlordId = landlordId,
                    entityType = "TENANCY_REMINDER",
                    entityId = rem.reminderId,
                    opType = if (isNew) "CREATE" else "UPDATE",
                    payload = JSONObject().apply {
                        put("tenancyId", rem.tenancyId)
                        put("propertyId", rem.propertyId)
                        put("unitId", rem.unitId)
                        put("tenantId", rem.tenantId)
                        put("cycleKey", rem.cycleKey)
                        put("billingPeriodStart", rem.billingPeriodStart)
                        put("billingPeriodEnd", rem.billingPeriodEnd)
                        put("dueDate", rem.dueDate)
                        put("stage", rem.stage)
                        put("readingCompleted", rem.readingCompleted)
                        put("billCompleted", rem.billCompleted)
                        rem.readingId?.let { put("readingId", it) }
                        rem.billId?.let { put("billId", it) }
                        rem.lastNotifiedSlotKey?.let { put("lastNotifiedSlotKey", it) }
                        rem.lastNotifiedDate?.let { put("lastNotifiedDate", it) }
                        put("dailySentCount", rem.dailySentCount)
                        rem.lastNotifiedDeviceId?.let { put("lastNotifiedDeviceId", it) }
                    },
                    triggerWorker = emitDueNotifications
                )
            }
        }

        result.cancelledTenancyCycles.forEach { (tenancyId, cycleKey) ->
            NotificationHelper.cancelReminderNotification(context, tenancyId, cycleKey)
        }

        // Remove any legacy unsupported notification types so only the 4 permitted categories exist
        db.documentNotificationSyncDao().deleteUnsupportedNotifications(landlordId)

        val unitsById = units.associateBy { it.unitId }
        val tenantsById = tenants.associateBy { it.tenantId }
        val currentReminders = db.reminderDao().getReminders(landlordId)
        val existingNotifs = db.documentNotificationSyncDao().getNotifications(landlordId)
        val existingNotifsById = existingNotifs.associateBy { it.notificationId }.toMutableMap()
        val prefs = securityManager.preferencesFlow.first()
        val todayIso = ReminderEngine.formatLocalIsoDate(nowMillis, timeZone)
        val activeSlot = ReminderEngine.currentDailySlot(nowMillis, timeZone)

        suspend fun resolveNotificationIfActive(notifId: String, triggerWorker: Boolean = false) {
            val existing = existingNotifsById[notifId] ?: return
            if (!existing.isResolved) {
                val resolved = existing.copy(isResolved = true, isRead = true)
                db.documentNotificationSyncDao().upsertNotification(resolved)
                existingNotifsById[notifId] = resolved
                enqueue(
                    landlordId = landlordId,
                    entityType = "NOTIFICATION",
                    entityId = notifId,
                    opType = "UPDATE",
                    payload = JSONObject().apply {
                        put("read", true)
                        put("resolved", true)
                    },
                    triggerWorker = triggerWorker
                )
            }
        }

        suspend fun ensureReminderNotification(
            notifId: String,
            type: String,
            title: String,
            message: String,
            relatedEntityId: String,
            relatedEntityType: String,
            propertyId: String?,
            unitId: String?,
            tenantId: String?,
            tenancyId: String?,
            billId: String?,
            billingPeriod: String?,
            bumpUnreadForScheduledDispatch: Boolean = false,
            triggerWorker: Boolean = false
        ) {
            val existing = existingNotifsById[notifId]
            when {
                existing == null -> {
                    val created = NotificationEntity(
                        notificationId = notifId,
                        landlordId = landlordId,
                        title = title,
                        message = message,
                        notificationType = type,
                        relatedEntityId = relatedEntityId,
                        isRead = false,
                        createdAt = nowMillis,
                        relatedEntityType = relatedEntityType,
                        propertyId = propertyId,
                        unitId = unitId,
                        tenantId = tenantId,
                        tenancyId = tenancyId,
                        billId = billId,
                        paymentId = null,
                        billingPeriod = billingPeriod,
                        isResolved = false
                    )
                    db.documentNotificationSyncDao().upsertNotification(created)
                    existingNotifsById[notifId] = created
                    enqueue(
                        landlordId = landlordId,
                        entityType = "NOTIFICATION",
                        entityId = notifId,
                        opType = "CREATE",
                        payload = buildNotificationSyncPayload(created, isCreate = true),
                        triggerWorker = triggerWorker
                    )
                }
                existing.isResolved || bumpUnreadForScheduledDispatch -> {
                    val updated = existing.copy(
                        title = title,
                        message = message,
                        isRead = false,
                        isResolved = false,
                        createdAt = nowMillis,
                        relatedEntityId = relatedEntityId,
                        relatedEntityType = relatedEntityType,
                        propertyId = propertyId,
                        unitId = unitId,
                        tenantId = tenantId,
                        tenancyId = tenancyId,
                        billId = billId,
                        billingPeriod = billingPeriod
                    )
                    db.documentNotificationSyncDao().upsertNotification(updated)
                    existingNotifsById[notifId] = updated
                    enqueue(
                        landlordId = landlordId,
                        entityType = "NOTIFICATION",
                        entityId = notifId,
                        opType = "UPDATE",
                        payload = buildNotificationSyncPayload(updated, isCreate = false),
                        triggerWorker = triggerWorker
                    )
                }
                existing.message != message || existing.title != title -> {
                    val updated = existing.copy(
                        title = title,
                        message = message,
                        propertyId = propertyId ?: existing.propertyId,
                        unitId = unitId ?: existing.unitId,
                        tenantId = tenantId ?: existing.tenantId,
                        tenancyId = tenancyId ?: existing.tenancyId,
                        billId = billId ?: existing.billId,
                        billingPeriod = billingPeriod ?: existing.billingPeriod
                    )
                    db.documentNotificationSyncDao().upsertNotification(updated)
                    existingNotifsById[notifId] = updated
                    enqueue(
                        landlordId = landlordId,
                        entityType = "NOTIFICATION",
                        entityId = notifId,
                        opType = "UPDATE",
                        payload = buildNotificationSyncPayload(updated, isCreate = false),
                        triggerWorker = triggerWorker
                    )
                }
            }
        }

        // 1) Reconcile Type 2 (Record Reading Reminder) & Type 3 (Generate Bill Reminder) in-app records
        val activeReadingNotifIds = mutableSetOf<String>()
        val activeBillNotifIds = mutableSetOf<String>()
        currentReminders.forEach { rem ->
            val unit = unitsById[rem.unitId]
            val tenant = tenantsById[rem.tenantId]
            val unitName = unit?.unitName ?: "Unit"
            val tenantSuffix = tenant?.fullName?.takeIf { it.isNotBlank() }?.let { " – $it" } ?: ""
            val readingNotifId = NotificationContract.readingReminderNotificationId(rem.tenancyId, rem.cycleKey)
            val billNotifId = NotificationContract.billReminderNotificationId(rem.tenancyId, rem.cycleKey)

            when (rem.stage) {
                ReminderEngine.STAGE_READING_PENDING -> {
                    activeReadingNotifIds.add(readingNotifId)
                    val dueMonthFull = formatFullMonthName(rem.dueDate)
                    ensureReminderNotification(
                        notifId = readingNotifId,
                        type = NotificationTypes.READING_REMINDER,
                        title = "Reading Reminder",
                        message = "Please record $dueMonthFull electricity reading for $unitName$tenantSuffix.",
                        relatedEntityId = rem.reminderId,
                        relatedEntityType = "TENANCY_REMINDER",
                        propertyId = rem.propertyId,
                        unitId = rem.unitId,
                        tenantId = rem.tenantId,
                        tenancyId = rem.tenancyId,
                        billId = null,
                        billingPeriod = rem.billingPeriodStart.take(7)
                    )
                    resolveNotificationIfActive(billNotifId)
                }
                ReminderEngine.STAGE_BILL_PENDING -> {
                    resolveNotificationIfActive(readingNotifId)
                    activeBillNotifIds.add(billNotifId)
                    val billMonthFull = formatFullMonthName(rem.billingPeriodStart)
                    ensureReminderNotification(
                        notifId = billNotifId,
                        type = NotificationTypes.BILL_REMINDER,
                        title = "Bill Ready to Generate",
                        message = "$billMonthFull bill is ready to generate for $unitName$tenantSuffix.",
                        relatedEntityId = rem.reminderId,
                        relatedEntityType = "TENANCY_REMINDER",
                        propertyId = rem.propertyId,
                        unitId = rem.unitId,
                        tenantId = rem.tenantId,
                        tenancyId = rem.tenancyId,
                        billId = null,
                        billingPeriod = rem.billingPeriodStart.take(7)
                    )
                }
                else -> {
                    resolveNotificationIfActive(readingNotifId)
                    resolveNotificationIfActive(billNotifId)
                }
            }
        }
        // Resolve any orphaned Reading / Bill reminders no longer backed by an active pending tenancy cycle
        existingNotifsById.values.toList().forEach { n ->
            if (!n.isResolved) {
                if (n.notificationType == NotificationTypes.READING_REMINDER && n.notificationId !in activeReadingNotifIds) {
                    resolveNotificationIfActive(n.notificationId)
                } else if (n.notificationType == NotificationTypes.BILL_REMINDER && n.notificationId !in activeBillNotifIds) {
                    resolveNotificationIfActive(n.notificationId)
                }
            }
        }

        // 2) Dispatch scheduled 11:00 AM / 5:00 PM Android notifications for Reading & Bill Reminders
        if (emitDueNotifications && result.dispatches.isNotEmpty()) {
            result.dispatches.forEach { directive ->
                val isReading = directive.stage == ReminderEngine.STAGE_READING_PENDING
                val notifType = if (isReading) NotificationTypes.READING_REMINDER else NotificationTypes.BILL_REMINDER
                val notifId = if (isReading) {
                    NotificationContract.readingReminderNotificationId(directive.tenancyId, directive.reminder.cycleKey)
                } else {
                    NotificationContract.billReminderNotificationId(directive.tenancyId, directive.reminder.cycleKey)
                }
                val tenantSuffix = directive.tenantName.takeIf { it.isNotBlank() && it != "Tenant" }?.let { " – $it" } ?: ""
                val cardTitle = if (isReading) "Reading Reminder" else "Bill Ready to Generate"
                val cardMessage = if (isReading) {
                    val dueMonthFull = formatFullMonthName(directive.reminder.dueDate)
                    "Please record $dueMonthFull electricity reading for ${directive.unitName}$tenantSuffix."
                } else {
                    val billMonthFull = formatFullMonthName(directive.reminder.billingPeriodStart)
                    "$billMonthFull bill is ready to generate for ${directive.unitName}$tenantSuffix."
                }
                ensureReminderNotification(
                    notifId = notifId,
                    type = notifType,
                    title = cardTitle,
                    message = cardMessage,
                    relatedEntityId = directive.reminder.reminderId,
                    relatedEntityType = "TENANCY_REMINDER",
                    propertyId = directive.propertyId,
                    unitId = directive.unitId,
                    tenantId = directive.reminder.tenantId,
                    tenancyId = directive.tenancyId,
                    billId = null,
                    billingPeriod = directive.billYearMonth,
                    bumpUnreadForScheduledDispatch = true,
                    triggerWorker = true
                )
                if (prefs.notificationsEnabled) {
                    val action = if (isReading) {
                        NotificationHelper.ACTION_RECORD_READING
                    } else {
                        NotificationHelper.ACTION_GENERATE_BILL
                    }
                    NotificationHelper.showReminderNotification(
                        context = context,
                        title = directive.title,
                        message = directive.message,
                        action = action,
                        propertyId = directive.propertyId,
                        unitId = directive.unitId,
                        tenancyId = directive.tenancyId,
                        cycleKey = directive.reminder.cycleKey,
                        billYearMonth = directive.billYearMonth,
                        notificationId = notifId
                    )
                }
            }
        }

        // 3) Reconcile Type 4 (Pending Payment Reminder) using authoritative BillingEngine allocations
        val allocations = db.billingPaymentDao().getAllocations(landlordId)
        val activePendingBillNotifIds = mutableSetOf<String>()
        bills.forEach { bill ->
            val ownRemaining = BillingEngine.computeBillOwnRemainingPaise(bill, allocations)
            val notifId = NotificationContract.pendingPaymentNotificationId(bill.billId)
            if (ownRemaining > 0L) {
                activePendingBillNotifIds.add(notifId)
                val tenantName = tenantsById[bill.tenantId]?.fullName ?: "Tenant"
                val unitName = unitsById[bill.unitId]?.unitName ?: "Unit"
                val title = "Pending Payment Reminder"
                val message = "$tenantName ($unitName) has an outstanding balance of ${MoneyFormatter.formatRupees(ownRemaining)}. Please follow up on the pending payment."
                ensureReminderNotification(
                    notifId = notifId,
                    type = NotificationTypes.PENDING_PAYMENT_REMINDER,
                    title = title,
                    message = message,
                    relatedEntityId = bill.billId,
                    relatedEntityType = "BILL",
                    propertyId = bill.propertyId,
                    unitId = bill.unitId,
                    tenantId = bill.tenantId,
                    tenancyId = bill.tenancyId,
                    billId = bill.billId,
                    billingPeriod = bill.billingPeriodStart.take(7)
                )
                if (emitDueNotifications &&
                    activeSlot != null &&
                    prefs.notificationsEnabled &&
                    NotificationHelper.shouldSendPendingPaymentTrayAlert(context, bill.billId, todayIso)
                ) {
                    val shown = NotificationHelper.showPendingPaymentNotification(
                        context = context,
                        title = title,
                        message = message,
                        billId = bill.billId,
                        notificationId = notifId
                    )
                    if (shown) {
                        NotificationHelper.markPendingPaymentTrayAlertSent(context, bill.billId, todayIso)
                    }
                }
            } else {
                resolveNotificationIfActive(notifId)
                NotificationHelper.cancelPendingPaymentNotification(context, bill.billId)
                NotificationHelper.clearPendingPaymentTrayAlert(context, bill.billId)
            }
        }
        // Resolve any orphaned Pending Payment reminders whose bill was deleted
        existingNotifsById.values.toList().forEach { n ->
            if (!n.isResolved &&
                n.notificationType == NotificationTypes.PENDING_PAYMENT_REMINDER &&
                n.notificationId !in activePendingBillNotifIds
            ) {
                resolveNotificationIfActive(n.notificationId)
                val orphanBillId = n.billId ?: n.relatedEntityId
                if (!orphanBillId.isNullOrBlank()) {
                    NotificationHelper.cancelPendingPaymentNotification(context, orphanBillId)
                    NotificationHelper.clearPendingPaymentTrayAlert(context, orphanBillId)
                }
            }
        }

        val effectiveNextTrigger = result.nextTriggerAtMillis ?: if (activePendingBillNotifIds.isNotEmpty()) {
            val morningToday = ReminderEngine.epochMillisForLocalDateTime(todayIso, ReminderEngine.SLOT_MORNING_HOUR, 0, timeZone)
            val tomorrowIso = DateUtils.addDays(todayIso, 1)
            val morningTomorrow = ReminderEngine.epochMillisForLocalDateTime(tomorrowIso, ReminderEngine.SLOT_MORNING_HOUR, 0, timeZone)
            if (nowMillis < morningToday) morningToday else morningTomorrow
        } else {
            null
        }

        if (scheduleWork) {
            MonthlyReminderScheduler.scheduleNextSlot(
                context = context,
                landlordId = landlordId,
                nextTriggerAtMillis = effectiveNextTrigger,
                nowMillis = nowMillis
            )
        }
        return result
    }

    // --- 2. PROPERTIES & UNITS ---
    suspend fun saveProperty(
        landlordId: String,
        propertyId: String?,
        name: String,
        address: String,
        propertyType: String,
        totalUnits: Int = 0,
        floorCount: Int? = null,
        photoPath: String?,
        notes: String?
    ): Result<PropertyEntity> {
        if (name.isBlank()) return Result.failure(IllegalArgumentException("Property name is required."))
        if (address.isBlank()) return Result.failure(IllegalArgumentException("Location / address is required."))
        val now = System.currentTimeMillis()
        val isNew = propertyId.isNullOrBlank()
        val id = propertyId ?: uuid("prop")
        val existing = if (!isNew) db.propertyUnitDao().getProperty(landlordId, id) else null
        val actualUnitsCount = if (!isNew) {
            db.propertyUnitDao().getAllUnits(landlordId).count { it.propertyId == id }
        } else {
            0
        }
        val resolvedPhoto = photoPath?.trim()?.ifBlank { null }?.let { raw ->
            AttachmentStorageManager.persistEntityPhotoFromSource(context, "property", id, raw)?.absolutePath ?: raw
        }
        val entity = PropertyEntity(
            propertyId = id,
            landlordId = landlordId,
            propertyName = name.trim(),
            address = address.trim(),
            propertyType = propertyType.ifBlank { "Residential Building" },
            totalUnits = actualUnitsCount,
            floorCount = floorCount ?: existing?.floorCount,
            photoPath = resolvedPhoto,
            notes = notes?.trim()?.ifBlank { null },
            createdAt = existing?.createdAt ?: now,
            updatedAt = now,
            isActive = true
        )
        db.propertyUnitDao().upsertProperty(entity)
        enqueue(
            landlordId,
            "PROPERTY",
            id,
            if (isNew) "CREATE" else "UPDATE",
            JSONObject().apply {
                put("propertyName", entity.propertyName)
                put("address", entity.address)
                put("propertyType", entity.propertyType)
                put("totalUnits", entity.totalUnits)
                if (entity.floorCount != null) put("floorCount", entity.floorCount)
                if (entity.photoPath != null) put("photoPath", entity.photoPath)
                if (entity.notes != null) put("notes", entity.notes)
                put("active", entity.isActive)
            }
        )
        return Result.success(entity)
    }

    suspend fun saveUnit(
        landlordId: String,
        unitId: String?,
        propertyId: String,
        unitName: String,
        unitType: String,
        floor: String?,
        monthlyRentPaise: Long,
        electricityRatePaise: Long,
        meterApplicable: Boolean,
        meterNumber: String?,
        notes: String?
    ): Result<UnitEntity> {
        if (unitName.isBlank()) return Result.failure(IllegalArgumentException("Unit name/number is required."))
        if (monthlyRentPaise < 0L) return Result.failure(IllegalArgumentException("Monthly rent cannot be negative."))
        val now = System.currentTimeMillis()
        val isNew = unitId.isNullOrBlank()
        val id = unitId ?: uuid("unit")
        val existing = if (!isNew) db.propertyUnitDao().getUnit(landlordId, id) else null
        val entity = UnitEntity(
            unitId = id,
            landlordId = landlordId,
            propertyId = propertyId,
            unitName = unitName.trim(),
            unitType = unitType,
            floor = floor?.trim()?.ifBlank { null },
            monthlyRentPaise = monthlyRentPaise,
            electricityRatePaise = electricityRatePaise,
            meterApplicable = meterApplicable,
            meterNumber = meterNumber?.trim()?.ifBlank { null },
            occupancyStatus = existing?.occupancyStatus ?: "VACANT",
            notes = notes?.trim()?.ifBlank { null },
            createdAt = existing?.createdAt ?: now,
            updatedAt = now
        )
        db.propertyUnitDao().upsertUnit(entity)
        enqueue(
            landlordId,
            "UNIT",
            id,
            if (isNew) "CREATE" else "UPDATE",
            JSONObject().apply {
                put("propertyId", entity.propertyId)
                put("unitName", entity.unitName)
                put("unitType", entity.unitType)
                if (entity.floor != null) put("floor", entity.floor)
                put("monthlyRentPaise", entity.monthlyRentPaise)
                put("electricityRatePaise", entity.electricityRatePaise)
                put("meterApplicable", entity.meterApplicable)
                if (entity.meterNumber != null) put("meterNumber", entity.meterNumber)
                put("occupancyStatus", entity.occupancyStatus)
                if (entity.notes != null) put("notes", entity.notes)
            }
        )
        if (meterApplicable && !entity.meterNumber.isNullOrBlank()) {
            val meter = MeterEntity(
                meterId = uuid("mtr"),
                landlordId = landlordId,
                unitId = id,
                meterNumber = entity.meterNumber,
                isActive = true,
                createdAt = now
            )
            db.propertyUnitDao().upsertMeter(meter)
            enqueue(
                landlordId,
                "METER",
                meter.meterId,
                "CREATE",
                JSONObject().apply {
                    put("unitId", id)
                    put("meterNumber", meter.meterNumber)
                    put("active", true)
                }
            )
        }
        return Result.success(entity)
    }

    // --- 3. TENANTS, DOCUMENTS & TENANCY ---
    private fun normalizePhoneKey(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        return if (digits.length > 10) digits.takeLast(10) else digits
    }

    suspend fun saveTenant(
        landlordId: String,
        tenantId: String?,
        fullName: String,
        mobileNumber: String,
        tenantType: String,
        memberCount: Int,
        profilePhotoPath: String?,
        notes: String?
    ): Result<TenantEntity> {
        if (fullName.isBlank()) return Result.failure(IllegalArgumentException("Full name is required."))
        val mobileDigits = mobileNumber.filter { it.isDigit() }
        if (mobileDigits.length !in 7..15) {
            return Result.failure(IllegalArgumentException("Please enter a valid mobile number (7–15 digits)."))
        }
        val normalizedKey = normalizePhoneKey(mobileNumber)
        val duplicateTenant = db.tenantTenancyDao().getTenants(landlordId).firstOrNull { other ->
            other.tenantId != (tenantId ?: "") && normalizePhoneKey(other.mobileNumber) == normalizedKey
        }
        if (duplicateTenant != null) {
            return Result.failure(
                IllegalStateException("Mobile number is already registered for ${duplicateTenant.fullName}.")
            )
        }
        val now = System.currentTimeMillis()
        val isNew = tenantId.isNullOrBlank()
        val id = tenantId ?: uuid("ten")
        val existing = if (!isNew) db.tenantTenancyDao().getTenant(landlordId, id) else null
        val resolvedPhoto = profilePhotoPath?.trim()?.ifBlank { null }?.let { raw ->
            AttachmentStorageManager.persistEntityPhotoFromSource(context, "tenant", id, raw)?.absolutePath ?: raw
        }
        val entity = TenantEntity(
            tenantId = id,
            landlordId = landlordId,
            fullName = fullName.trim(),
            mobileNumber = mobileNumber.trim(),
            tenantType = tenantType,
            memberCount = maxOf(1, memberCount),
            profilePhotoPath = resolvedPhoto,
            notes = notes?.trim()?.ifBlank { null },
            createdAt = existing?.createdAt ?: now,
            updatedAt = now
        )
        db.tenantTenancyDao().upsertTenant(entity)
        enqueue(
            landlordId,
            "TENANT",
            id,
            if (isNew) "CREATE" else "UPDATE",
            JSONObject().apply {
                put("fullName", entity.fullName)
                put("mobileNumber", entity.mobileNumber)
                put("tenantType", entity.tenantType)
                put("memberCount", entity.memberCount)
                if (entity.profilePhotoPath != null) put("profilePhotoPath", entity.profilePhotoPath)
                if (entity.notes != null) put("notes", entity.notes)
            }
        )
        return Result.success(entity)
    }

    suspend fun getTenancyLinkSummary(landlordId: String, tenancyId: String): TenancyLinkSummary {
        val bills = db.billingPaymentDao().getBills(landlordId).filter { it.tenancyId == tenancyId }
        val billIds = bills.map { it.billId }.toSet()
        val paymentCount = if (billIds.isEmpty()) 0 else db.billingPaymentDao().getPayments(landlordId)
            .count { it.billId in billIds }
        val readingCount = db.electricityDao().getMeterReadings(landlordId)
            .count { it.tenancyId == tenancyId }
        val depositCount = db.tenantTenancyDao().getDeposits(landlordId)
            .count { it.tenancyId == tenancyId }
        return TenancyLinkSummary(
            billCount = bills.size,
            paymentCount = paymentCount,
            readingCount = readingCount,
            depositCount = depositCount
        )
    }

    suspend fun createTenancy(
        landlordId: String,
        propertyId: String,
        unitId: String,
        tenantId: String,
        moveInDate: String,
        monthlyRentPaise: Long,
        electricityRatePaise: Long,
        initialMeterReading: Long,
        depositAmountPaise: Long,
        depositReceivedDate: String?,
        initialPhotoDocId: String? = null,
        notes: String? = null,
        depositStatus: String = if (depositAmountPaise > 0L) "PAID" else "UNPAID"
    ): Result<TenancyEntity> {
        val cleanMoveIn = moveInDate.trim()
        if (!isValidIsoDate(cleanMoveIn)) {
            return Result.failure(IllegalArgumentException("Please enter a valid move-in date (YYYY-MM-DD)."))
        }
        if (monthlyRentPaise <= 0L) {
            return Result.failure(IllegalArgumentException("Monthly rent must be greater than ₹0."))
        }
        if (electricityRatePaise < 0L) {
            return Result.failure(IllegalArgumentException("Electricity rate cannot be negative."))
        }
        if (initialMeterReading < 0L) {
            return Result.failure(IllegalArgumentException("Initial meter reading cannot be negative."))
        }
        val normalizedDepositStatus = if (depositStatus.equals("PAID", ignoreCase = true)) "PAID" else "UNPAID"
        val cleanDepositDate = depositReceivedDate?.trim()?.ifBlank { null }
        val effectiveDepositAmount: Long
        val effectiveDepositDate: String?
        if (normalizedDepositStatus == "PAID") {
            if (depositAmountPaise <= 0L) {
                return Result.failure(IllegalArgumentException("Security deposit amount must be greater than ₹0 when marked Paid."))
            }
            if (cleanDepositDate == null || !isValidIsoDate(cleanDepositDate)) {
                return Result.failure(IllegalArgumentException("Please select the security deposit received date (YYYY-MM-DD)."))
            }
            effectiveDepositAmount = depositAmountPaise
            effectiveDepositDate = cleanDepositDate
        } else {
            effectiveDepositAmount = 0L
            effectiveDepositDate = null
        }

        val existingUnitTenancy = db.tenantTenancyDao().getActiveTenancyForUnit(landlordId, unitId)
        if (existingUnitTenancy != null) {
            return Result.failure(IllegalStateException("This unit already has an active tenant. Complete move-out first."))
        }
        val existingTenantTenancy = db.tenantTenancyDao().getActiveTenancyForTenant(landlordId, tenantId)
        if (existingTenantTenancy != null) {
            return Result.failure(IllegalStateException("This tenant already has an active tenancy."))
        }
        val unit = db.propertyUnitDao().getUnit(landlordId, unitId)
            ?: return Result.failure(IllegalArgumentException("Selected unit not found."))
        val tenant = db.tenantTenancyDao().getTenant(landlordId, tenantId)
            ?: return Result.failure(IllegalArgumentException("Selected tenant not found."))

        val effectivePropertyId = unit.propertyId.ifBlank { propertyId }
        val cleanNotes = notes?.trim()?.ifBlank { null }?.take(1000)
        val now = System.currentTimeMillis()
        val tenancyId = uuid("tcy")
        val tenancy = TenancyEntity(
            tenancyId = tenancyId,
            landlordId = landlordId,
            propertyId = effectivePropertyId,
            unitId = unitId,
            tenantId = tenantId,
            moveInDate = cleanMoveIn,
            monthlyRentPaise = monthlyRentPaise,
            electricityRatePaise = electricityRatePaise,
            initialMeterReading = initialMeterReading,
            initialReadingDocumentId = initialPhotoDocId,
            depositAmountPaise = effectiveDepositAmount,
            depositReceivedDate = effectiveDepositDate,
            depositStatus = normalizedDepositStatus,
            tenancyStatus = "ACTIVE",
            notes = cleanNotes,
            createdAt = now,
            updatedAt = now
        )
        db.tenantTenancyDao().upsertTenancy(tenancy)
        db.propertyUnitDao().updateUnitOccupancy(landlordId, unitId, "OCCUPIED", now)

        enqueue(
            landlordId,
            "TENANCY",
            tenancyId,
            "CREATE",
            JSONObject().apply {
                put("propertyId", effectivePropertyId)
                put("unitId", unitId)
                put("tenantId", tenantId)
                put("moveInDate", cleanMoveIn)
                put("monthlyRentPaise", monthlyRentPaise)
                put("electricityRatePaise", electricityRatePaise)
                put("initialMeterReading", initialMeterReading)
                if (initialPhotoDocId != null) put("initialReadingDocumentId", initialPhotoDocId)
                put("depositAmountPaise", effectiveDepositAmount)
                if (effectiveDepositDate != null) put("depositReceivedDate", effectiveDepositDate)
                put("depositStatus", normalizedDepositStatus)
                put("tenancyStatus", "ACTIVE")
                if (cleanNotes != null) put("notes", cleanNotes)
            }
        )
        enqueue(
            landlordId,
            "UNIT",
            unitId,
            "UPDATE",
            JSONObject().apply { put("occupancyStatus", "OCCUPIED") }
        )

        if (normalizedDepositStatus == "PAID" && effectiveDepositAmount > 0L && effectiveDepositDate != null) {
            val deposit = DepositEntity(
                depositId = uuid("dep"),
                landlordId = landlordId,
                tenancyId = tenancyId,
                tenantId = tenantId,
                unitId = unitId,
                depositAmountPaise = effectiveDepositAmount,
                receivedDate = effectiveDepositDate,
                refundAmountPaise = 0L,
                status = "ACTIVE",
                createdAt = now,
                updatedAt = now
            )
            db.tenantTenancyDao().upsertDeposit(deposit)
            enqueue(
                landlordId,
                "DEPOSIT",
                deposit.depositId,
                "CREATE",
                JSONObject().apply {
                    put("tenancyId", tenancyId)
                    put("tenantId", tenantId)
                    put("unitId", unitId)
                    put("depositAmountPaise", effectiveDepositAmount)
                    put("receivedDate", deposit.receivedDate)
                    put("refundAmountPaise", 0L)
                    put("status", "ACTIVE")
                }
            )
        }

        logAudit(
            landlordId,
            "TENANCY",
            tenancyId,
            "CREATE",
            newValues = "{\"unit\":\"${unit.unitName}\",\"tenant\":\"${tenant.fullName}\",\"depositStatus\":\"$normalizedDepositStatus\"}"
        )
        reconcileAndProcessReminders(landlordId, emitDueNotifications = false)
        return Result.success(tenancy)
    }

    /**
     * Edits an active tenancy's details and supports safe unit reassignment.
     * - Clean unit change (zero linked bills/payments/readings): updates unitId in place and flips occupancy.
     * - Unit change with existing financial/reading history: requires [reassignWithHistoryMode] = true,
     *   which cleanly closes the previous tenancy (preserving all bills/readings/payments) and opens
     *   a corrected active tenancy on the new vacant unit.
     */
    suspend fun updateTenancy(
        landlordId: String,
        tenancyId: String,
        newPropertyId: String,
        newUnitId: String,
        moveInDate: String,
        monthlyRentPaise: Long,
        electricityRatePaise: Long,
        initialMeterReading: Long,
        depositAmountPaise: Long,
        depositReceivedDate: String?,
        notes: String?,
        reassignWithHistoryMode: Boolean = false,
        depositStatus: String = if (depositAmountPaise > 0L) "PAID" else "UNPAID"
    ): Result<TenancyEntity> {
        val existing = db.tenantTenancyDao().getTenancy(landlordId, tenancyId)
            ?: return Result.failure(IllegalArgumentException("Tenancy not found."))
        if (existing.tenancyStatus != "ACTIVE") {
            return Result.failure(IllegalStateException("Only active tenancies can be edited here. Use Edit Move-out Date for closed tenancies."))
        }
        val cleanMoveIn = moveInDate.trim()
        if (!isValidIsoDate(cleanMoveIn)) {
            return Result.failure(IllegalArgumentException("Please enter a valid move-in date (YYYY-MM-DD)."))
        }
        if (monthlyRentPaise <= 0L) {
            return Result.failure(IllegalArgumentException("Monthly rent must be greater than ₹0."))
        }
        if (electricityRatePaise < 0L) {
            return Result.failure(IllegalArgumentException("Electricity rate cannot be negative."))
        }
        if (initialMeterReading < 0L) {
            return Result.failure(IllegalArgumentException("Initial meter reading cannot be negative."))
        }
        val normalizedDepositStatus = if (depositStatus.equals("PAID", ignoreCase = true)) "PAID" else "UNPAID"
        val cleanDepositDate = depositReceivedDate?.trim()?.ifBlank { null }
        val effectiveDepositAmount: Long
        val effectiveDepositDate: String?
        if (normalizedDepositStatus == "PAID") {
            if (depositAmountPaise <= 0L) {
                return Result.failure(IllegalArgumentException("Security deposit amount must be greater than ₹0 when marked Paid."))
            }
            if (cleanDepositDate == null || !isValidIsoDate(cleanDepositDate)) {
                return Result.failure(IllegalArgumentException("Please select the security deposit received date (YYYY-MM-DD)."))
            }
            effectiveDepositAmount = depositAmountPaise
            effectiveDepositDate = cleanDepositDate
        } else {
            effectiveDepositAmount = 0L
            effectiveDepositDate = null
        }

        val existingDeposit = db.tenantTenancyDao().getDepositForTenancy(landlordId, tenancyId)
        if (normalizedDepositStatus == "UNPAID" && existingDeposit != null) {
            if (existingDeposit.refundAmountPaise > 0L || existingDeposit.refundDate != null || existingDeposit.status != "ACTIVE") {
                return Result.failure(
                    IllegalStateException("Cannot change security deposit to Unpaid because a refund has already been recorded.")
                )
            }
        }

        val targetUnit = db.propertyUnitDao().getUnit(landlordId, newUnitId)
            ?: return Result.failure(IllegalArgumentException("Selected unit not found."))
        val effectivePropertyId = targetUnit.propertyId.ifBlank { newPropertyId }
        val cleanNotes = notes?.trim()?.ifBlank { null }?.take(1000)
        val links = getTenancyLinkSummary(landlordId, tenancyId)
        val now = System.currentTimeMillis()
        val unitChanged = newUnitId != existing.unitId

        if (unitChanged) {
            val activeOnTarget = db.tenantTenancyDao().getActiveTenancyForUnit(landlordId, newUnitId)
            if (activeOnTarget != null && activeOnTarget.tenancyId != tenancyId) {
                return Result.failure(IllegalStateException("${targetUnit.unitName} already has an active tenant. Choose a vacant unit."))
            }

            // If bills/payments/readings already exist, preserve financial history via Close & Create workflow
            if (links.hasFinancialOrReadingHistory) {
                if (!reassignWithHistoryMode) {
                    return Result.failure(
                        IllegalStateException(
                            "This tenancy already has ${links.billCount} bill(s) and ${links.readingCount} meter reading(s). " +
                                "Confirm Close & Reassign to preserve history on the old unit and start the corrected tenancy on ${targetUnit.unitName}."
                        )
                    )
                }
                val today = DateUtils.todayIso()
                val closeMoveOut = if (today >= existing.moveInDate) today else existing.moveInDate
                val auditNote = listOfNotNull(
                    existing.notes,
                    "Closed via unit reassignment to ${targetUnit.unitName}"
                ).joinToString(" | ").take(1000)
                val closedOld = existing.copy(
                    moveOutDate = closeMoveOut,
                    tenancyStatus = "MOVED_OUT",
                    notes = auditNote,
                    updatedAt = now
                )
                db.tenantTenancyDao().upsertTenancy(closedOld)
                db.propertyUnitDao().updateUnitOccupancy(landlordId, existing.unitId, "VACANT", now)
                enqueue(
                    landlordId,
                    "TENANCY",
                    existing.tenancyId,
                    "UPDATE",
                    JSONObject().apply {
                        put("moveOutDate", closeMoveOut)
                        put("tenancyStatus", "MOVED_OUT")
                        put("notes", auditNote)
                    }
                )
                enqueue(
                    landlordId,
                    "UNIT",
                    existing.unitId,
                    "UPDATE",
                    JSONObject().apply { put("occupancyStatus", "VACANT") }
                )
                logAudit(
                    landlordId,
                    "TENANCY",
                    existing.tenancyId,
                    "REASSIGN_CLOSE",
                    previousValues = "{\"unitId\":\"${existing.unitId}\"}",
                    newValues = "{\"newUnitId\":\"$newUnitId\",\"moveOutDate\":\"$closeMoveOut\"}"
                )

                val newTenancyId = uuid("tcy")
                val newTenancy = TenancyEntity(
                    tenancyId = newTenancyId,
                    landlordId = landlordId,
                    propertyId = effectivePropertyId,
                    unitId = newUnitId,
                    tenantId = existing.tenantId,
                    moveInDate = cleanMoveIn,
                    monthlyRentPaise = monthlyRentPaise,
                    electricityRatePaise = electricityRatePaise,
                    initialMeterReading = initialMeterReading,
                    depositAmountPaise = effectiveDepositAmount,
                    depositReceivedDate = effectiveDepositDate,
                    depositStatus = normalizedDepositStatus,
                    tenancyStatus = "ACTIVE",
                    notes = cleanNotes,
                    createdAt = now,
                    updatedAt = now
                )
                db.tenantTenancyDao().upsertTenancy(newTenancy)
                db.propertyUnitDao().updateUnitOccupancy(landlordId, newUnitId, "OCCUPIED", now)
                enqueue(
                    landlordId,
                    "TENANCY",
                    newTenancyId,
                    "CREATE",
                    JSONObject().apply {
                        put("propertyId", effectivePropertyId)
                        put("unitId", newUnitId)
                        put("tenantId", existing.tenantId)
                        put("moveInDate", cleanMoveIn)
                        put("monthlyRentPaise", monthlyRentPaise)
                        put("electricityRatePaise", electricityRatePaise)
                        put("initialMeterReading", initialMeterReading)
                        put("depositAmountPaise", effectiveDepositAmount)
                        if (effectiveDepositDate != null) put("depositReceivedDate", effectiveDepositDate)
                        put("depositStatus", normalizedDepositStatus)
                        put("tenancyStatus", "ACTIVE")
                        if (cleanNotes != null) put("notes", cleanNotes)
                    }
                )
                enqueue(
                    landlordId,
                    "UNIT",
                    newUnitId,
                    "UPDATE",
                    JSONObject().apply { put("occupancyStatus", "OCCUPIED") }
                )
                if (normalizedDepositStatus == "PAID" && effectiveDepositAmount > 0L && effectiveDepositDate != null) {
                    val newDep = DepositEntity(
                        depositId = uuid("dep"),
                        landlordId = landlordId,
                        tenancyId = newTenancyId,
                        tenantId = existing.tenantId,
                        unitId = newUnitId,
                        depositAmountPaise = effectiveDepositAmount,
                        receivedDate = effectiveDepositDate,
                        refundAmountPaise = 0L,
                        status = "ACTIVE",
                        createdAt = now,
                        updatedAt = now
                    )
                    db.tenantTenancyDao().upsertDeposit(newDep)
                    enqueue(
                        landlordId,
                        "DEPOSIT",
                        newDep.depositId,
                        "CREATE",
                        JSONObject().apply {
                            put("tenancyId", newTenancyId)
                            put("tenantId", existing.tenantId)
                            put("unitId", newUnitId)
                            put("depositAmountPaise", effectiveDepositAmount)
                            put("receivedDate", newDep.receivedDate)
                            put("refundAmountPaise", 0L)
                            put("status", "ACTIVE")
                        }
                    )
                }
                logAudit(
                    landlordId,
                    "TENANCY",
                    newTenancyId,
                    "REASSIGN_CREATE",
                    previousValues = "{\"previousTenancyId\":\"${existing.tenancyId}\"}",
                    newValues = "{\"unitId\":\"$newUnitId\",\"unitName\":\"${targetUnit.unitName}\"}"
                )
                reconcileAndProcessReminders(landlordId, emitDueNotifications = false)
                return Result.success(newTenancy)
            }
        }

        if (links.hasFinancialOrReadingHistory && initialMeterReading != existing.initialMeterReading) {
            return Result.failure(
                IllegalStateException("Initial meter reading cannot be edited after meter readings or bills exist for this tenancy.")
            )
        }

        val updated = existing.copy(
            propertyId = effectivePropertyId,
            unitId = newUnitId,
            moveInDate = cleanMoveIn,
            monthlyRentPaise = monthlyRentPaise,
            electricityRatePaise = electricityRatePaise,
            initialMeterReading = initialMeterReading,
            depositAmountPaise = effectiveDepositAmount,
            depositReceivedDate = effectiveDepositDate,
            depositStatus = normalizedDepositStatus,
            notes = cleanNotes,
            updatedAt = now
        )
        db.tenantTenancyDao().upsertTenancy(updated)

        enqueue(
            landlordId,
            "TENANCY",
            tenancyId,
            "UPDATE",
            JSONObject().apply {
                put("propertyId", updated.propertyId)
                put("unitId", updated.unitId)
                put("moveInDate", updated.moveInDate)
                put("monthlyRentPaise", updated.monthlyRentPaise)
                put("electricityRatePaise", updated.electricityRatePaise)
                put("initialMeterReading", updated.initialMeterReading)
                put("depositAmountPaise", updated.depositAmountPaise)
                if (updated.depositReceivedDate != null) {
                    put("depositReceivedDate", updated.depositReceivedDate)
                } else if (existing.depositReceivedDate != null) {
                    put("clearDepositReceivedDate", true)
                }
                put("depositStatus", normalizedDepositStatus)
                put("tenancyStatus", updated.tenancyStatus)
                if (updated.notes != null) put("notes", updated.notes)
            }
        )

        if (unitChanged) {
            val otherActiveOnOld = db.tenantTenancyDao().getActiveTenancyForUnit(landlordId, existing.unitId)
            if (otherActiveOnOld == null) {
                db.propertyUnitDao().updateUnitOccupancy(landlordId, existing.unitId, "VACANT", now)
                enqueue(
                    landlordId,
                    "UNIT",
                    existing.unitId,
                    "UPDATE",
                    JSONObject().apply { put("occupancyStatus", "VACANT") }
                )
            }
            db.propertyUnitDao().updateUnitOccupancy(landlordId, newUnitId, "OCCUPIED", now)
            enqueue(
                landlordId,
                "UNIT",
                newUnitId,
                "UPDATE",
                JSONObject().apply { put("occupancyStatus", "OCCUPIED") }
            )
        }

        // Sync linked deposit record according to Paid / Unpaid choice
        if (normalizedDepositStatus == "UNPAID") {
            if (existingDeposit != null) {
                db.tenantTenancyDao().deleteDeposit(landlordId, existingDeposit.depositId)
                enqueue(landlordId, "DEPOSIT", existingDeposit.depositId, "DELETE", JSONObject())
            }
        } else if (existingDeposit != null && effectiveDepositDate != null) {
            val safeDepositAmt = maxOf(existingDeposit.refundAmountPaise, effectiveDepositAmount)
            val updatedDep = existingDeposit.copy(
                unitId = newUnitId,
                depositAmountPaise = safeDepositAmt,
                receivedDate = effectiveDepositDate,
                updatedAt = now
            )
            db.tenantTenancyDao().upsertDeposit(updatedDep)
            enqueue(
                landlordId,
                "DEPOSIT",
                updatedDep.depositId,
                "UPDATE",
                JSONObject().apply {
                    put("unitId", updatedDep.unitId)
                    put("depositAmountPaise", updatedDep.depositAmountPaise)
                    put("receivedDate", updatedDep.receivedDate)
                }
            )
        } else if (effectiveDepositAmount > 0L && effectiveDepositDate != null) {
            val newDep = DepositEntity(
                depositId = uuid("dep"),
                landlordId = landlordId,
                tenancyId = tenancyId,
                tenantId = existing.tenantId,
                unitId = newUnitId,
                depositAmountPaise = effectiveDepositAmount,
                receivedDate = effectiveDepositDate,
                refundAmountPaise = 0L,
                status = "ACTIVE",
                createdAt = now,
                updatedAt = now
            )
            db.tenantTenancyDao().upsertDeposit(newDep)
            enqueue(
                landlordId,
                "DEPOSIT",
                newDep.depositId,
                "CREATE",
                JSONObject().apply {
                    put("tenancyId", tenancyId)
                    put("tenantId", existing.tenantId)
                    put("unitId", newUnitId)
                    put("depositAmountPaise", effectiveDepositAmount)
                    put("receivedDate", newDep.receivedDate)
                    put("refundAmountPaise", 0L)
                    put("status", "ACTIVE")
                }
            )
        }

        // Record non-retroactive rate history when electricity rate changes
        if (electricityRatePaise != existing.electricityRatePaise) {
            saveElectricityRate(
                landlordId = landlordId,
                propertyId = effectivePropertyId,
                unitId = newUnitId,
                amountPaise = electricityRatePaise,
                effectiveFrom = DateUtils.todayIso()
            )
        }

        logAudit(
            landlordId,
            "TENANCY",
            tenancyId,
            if (unitChanged) "REASSIGN_UNIT" else "UPDATE",
            previousValues = "{\"unitId\":\"${existing.unitId}\",\"moveInDate\":\"${existing.moveInDate}\",\"rent\":${existing.monthlyRentPaise},\"depositStatus\":\"${existing.depositStatus}\",\"depositAmount\":${existing.depositAmountPaise}}",
            newValues = "{\"unitId\":\"$newUnitId\",\"moveInDate\":\"$cleanMoveIn\",\"rent\":$monthlyRentPaise,\"depositStatus\":\"$normalizedDepositStatus\",\"depositAmount\":$effectiveDepositAmount}"
        )
        reconcileAndProcessReminders(landlordId, emitDueNotifications = false)
        return Result.success(updated)
    }

    /**
     * Corrects move-out date (and optional note) on a closed tenancy with full audit logging.
     * Financial records and past bills remain untouched.
     */
    suspend fun updateTenancyMoveOutDate(
        landlordId: String,
        tenancyId: String,
        newMoveOutDate: String,
        notes: String? = null
    ): Result<TenancyEntity> {
        val existing = db.tenantTenancyDao().getTenancy(landlordId, tenancyId)
            ?: return Result.failure(IllegalArgumentException("Tenancy not found."))
        if (existing.tenancyStatus != "MOVED_OUT") {
            return Result.failure(IllegalStateException("Move-out date correction is only for past (closed) tenancies."))
        }
        val cleanMoveOut = newMoveOutDate.trim()
        if (!isValidIsoDate(cleanMoveOut)) {
            return Result.failure(IllegalArgumentException("Please enter a valid move-out date (YYYY-MM-DD)."))
        }
        if (cleanMoveOut < existing.moveInDate) {
            return Result.failure(IllegalArgumentException("Move-out date cannot be earlier than move-in date (${existing.moveInDate})."))
        }
        val now = System.currentTimeMillis()
        val updatedNotes = notes?.trim()?.ifBlank { null }?.take(1000) ?: existing.notes
        val updated = existing.copy(
            moveOutDate = cleanMoveOut,
            notes = updatedNotes,
            updatedAt = now
        )
        db.tenantTenancyDao().upsertTenancy(updated)
        enqueue(
            landlordId,
            "TENANCY",
            tenancyId,
            "UPDATE",
            JSONObject().apply {
                put("moveOutDate", cleanMoveOut)
                if (updatedNotes != null) put("notes", updatedNotes)
            }
        )
        logAudit(
            landlordId,
            "TENANCY",
            tenancyId,
            "UPDATE_MOVEOUT_DATE",
            previousValues = "{\"moveOutDate\":\"${existing.moveOutDate ?: ""}\"}",
            newValues = "{\"moveOutDate\":\"$cleanMoveOut\"}"
        )
        return Result.success(updated)
    }

    /**
     * Safely deletes a tenancy ONLY when zero bills, payments, meter readings, or deposits
     * are linked to it. Updates the unit back to VACANT while preserving tenant & property records.
     */
    suspend fun deleteTenancySafely(landlordId: String, tenancyId: String): Result<Unit> {
        val existing = db.tenantTenancyDao().getTenancy(landlordId, tenancyId)
            ?: return Result.failure(IllegalArgumentException("Tenancy not found."))
        val links = getTenancyLinkSummary(landlordId, tenancyId)
        if (!links.canPermanentlyDelete) {
            val reasons = buildList {
                if (links.billCount > 0) add("${links.billCount} bill(s)")
                if (links.paymentCount > 0) add("${links.paymentCount} payment(s)")
                if (links.readingCount > 0) add("${links.readingCount} meter reading(s)")
                if (links.depositCount > 0) add("${links.depositCount} deposit record(s)")
            }.joinToString(", ")
            return Result.failure(
                IllegalStateException(
                    "Cannot permanently delete this tenancy because it has linked financial records ($reasons). " +
                        "Use Move-out / Close Tenancy instead to preserve your accounting history."
                )
            )
        }
        val now = System.currentTimeMillis()
        db.tenantTenancyDao().deleteTenancy(landlordId, tenancyId)
        enqueue(landlordId, "TENANCY", tenancyId, "DELETE", JSONObject())

        if (existing.tenancyStatus == "ACTIVE") {
            val otherActive = db.tenantTenancyDao().getActiveTenancyForUnit(landlordId, existing.unitId)
            if (otherActive == null) {
                db.propertyUnitDao().updateUnitOccupancy(landlordId, existing.unitId, "VACANT", now)
                enqueue(
                    landlordId,
                    "UNIT",
                    existing.unitId,
                    "UPDATE",
                    JSONObject().apply { put("occupancyStatus", "VACANT") }
                )
            }
        }
        logAudit(
            landlordId,
            "TENANCY",
            tenancyId,
            "DELETE",
            previousValues = "{\"unitId\":\"${existing.unitId}\",\"tenantId\":\"${existing.tenantId}\"}",
            newValues = "{\"deleted\":true}"
        )
        reconcileAndProcessReminders(landlordId, emitDueNotifications = false)
        return Result.success(Unit)
    }

    suspend fun completeMoveOut(
        landlordId: String,
        tenancyId: String,
        moveOutDate: String,
        finalMeterReading: Long?,
        refundAmountPaise: Long,
        refundDate: String,
        generateFinalBill: Boolean = true
    ): Result<Unit> {
        val tenancy = db.tenantTenancyDao().getTenancy(landlordId, tenancyId)
            ?: return Result.failure(IllegalArgumentException("Active tenancy not found."))
        if (tenancy.tenancyStatus == "MOVED_OUT") {
            return Result.failure(IllegalStateException("Tenancy is already closed."))
        }
        val unit = db.propertyUnitDao().getUnit(landlordId, tenancy.unitId)
            ?: return Result.failure(IllegalArgumentException("Unit not found."))

        // 1. Optional final meter reading
        var finalReadingEntity: MeterReadingEntity? = null
        if (unit.meterApplicable && finalMeterReading != null) {
            val readRes = recordMeterReading(
                landlordId = landlordId,
                propertyId = tenancy.propertyId,
                unitId = tenancy.unitId,
                currentReading = finalMeterReading,
                readingDate = moveOutDate,
                photoDocumentId = null,
                allowMeterReset = false
            )
            if (readRes.isFailure) return Result.failure(readRes.exceptionOrNull()!!)
            finalReadingEntity = readRes.getOrNull()
        }

        // 2. Optional final bill
        if (generateFinalBill) {
            val ym = moveOutDate.take(7)
            generateIndividualBill(
                landlordId = landlordId,
                tenancyId = tenancyId,
                yearMonth = ym,
                readingOverride = finalReadingEntity
            )
        }

        // 3. Settle security deposit (simple received vs refund tracking)
        val now = System.currentTimeMillis()
        val deposit = db.tenantTenancyDao().getDepositForTenancy(landlordId, tenancyId)
        if (deposit != null) {
            val safeRefund = minOf(maxOf(0L, refundAmountPaise), deposit.depositAmountPaise)
            val depStatus = when {
                safeRefund >= deposit.depositAmountPaise -> "REFUNDED"
                safeRefund > 0L -> "PARTIALLY_REFUNDED"
                else -> "ACTIVE"
            }
            val updatedDep = deposit.copy(
                refundAmountPaise = safeRefund,
                refundDate = refundDate,
                status = depStatus,
                updatedAt = now
            )
            db.tenantTenancyDao().upsertDeposit(updatedDep)
            enqueue(
                landlordId,
                "DEPOSIT",
                updatedDep.depositId,
                "UPDATE",
                JSONObject().apply {
                    put("refundAmountPaise", safeRefund)
                    put("refundDate", refundDate)
                    put("status", depStatus)
                }
            )
        }

        // 4. Close tenancy & mark unit vacant (preserving all historical records!)
        val closedTenancy = tenancy.copy(
            moveOutDate = moveOutDate,
            tenancyStatus = "MOVED_OUT",
            updatedAt = now
        )
        db.tenantTenancyDao().upsertTenancy(closedTenancy)
        db.propertyUnitDao().updateUnitOccupancy(landlordId, tenancy.unitId, "VACANT", now)
        enqueue(
            landlordId,
            "TENANCY",
            tenancyId,
            "UPDATE",
            JSONObject().apply {
                put("moveOutDate", moveOutDate)
                put("tenancyStatus", "MOVED_OUT")
            }
        )
        enqueue(
            landlordId,
            "UNIT",
            tenancy.unitId,
            "UPDATE",
            JSONObject().apply { put("occupancyStatus", "VACANT") }
        )
        logAudit(landlordId, "TENANCY", tenancyId, "MOVE_OUT", newValues = "{\"moveOutDate\":\"$moveOutDate\",\"refundPaise\":$refundAmountPaise}")
        reconcileAndProcessReminders(landlordId, emitDueNotifications = false)
        return Result.success(Unit)
    }

    // --- 4. ELECTRICITY RATES & READINGS ---
    suspend fun saveElectricityRate(
        landlordId: String,
        propertyId: String,
        unitId: String?,
        amountPaise: Long,
        effectiveFrom: String
    ): Result<RateHistoryEntity> {
        if (amountPaise < 0L) return Result.failure(IllegalArgumentException("Rate cannot be negative."))
        val now = System.currentTimeMillis()
        val rateType = if (unitId.isNullOrBlank()) "PROPERTY_DEFAULT" else "UNIT_SPECIFIC"
        val entity = RateHistoryEntity(
            rateId = uuid("rate"),
            landlordId = landlordId,
            propertyId = propertyId,
            unitId = unitId?.ifBlank { null },
            rateType = rateType,
            amountPaise = amountPaise,
            effectiveFrom = effectiveFrom,
            createdAt = now
        )
        db.electricityDao().upsertRate(entity)
        enqueue(
            landlordId,
            "RATE_HISTORY",
            entity.rateId,
            "CREATE",
            JSONObject().apply {
                put("propertyId", propertyId)
                if (entity.unitId != null) put("unitId", entity.unitId)
                put("rateType", rateType)
                put("amountPaise", amountPaise)
                put("effectiveFrom", effectiveFrom)
            }
        )
        // Update unit's current default display rate (historical bills/readings are NEVER recalculated!)
        if (!unitId.isNullOrBlank()) {
            val unit = db.propertyUnitDao().getUnit(landlordId, unitId)
            if (unit != null) {
                db.propertyUnitDao().upsertUnit(unit.copy(electricityRatePaise = amountPaise, updatedAt = now))
            }
        }
        return Result.success(entity)
    }

    suspend fun getPreviousReadingForUnit(landlordId: String, unitId: String): Long {
        val latest = db.electricityDao().getLatestReadingForUnit(landlordId, unitId)
        if (latest != null) return latest.currentReading
        val tenancy = db.tenantTenancyDao().getActiveTenancyForUnit(landlordId, unitId)
        return tenancy?.initialMeterReading ?: 0L
    }

    suspend fun recordMeterReadingForPeriod(
        landlordId: String,
        propertyId: String,
        unitId: String,
        tenancyId: String,
        periodStart: String,
        periodEnd: String,
        currentReading: Long,
        readingDate: String,
        photoDocumentId: String? = null,
        allowMeterReset: Boolean = false
    ): Result<MeterReadingEntity> {
        val cleanDate = readingDate.trim()
        if (!isValidIsoDate(cleanDate)) {
            return Result.failure(IllegalArgumentException("Please enter a valid reading date (YYYY-MM-DD)."))
        }
        val unit = db.propertyUnitDao().getUnit(landlordId, unitId)
            ?: return Result.failure(IllegalArgumentException("Unit not found."))
        val tenancy = db.tenantTenancyDao().getTenancy(landlordId, tenancyId)
            ?: return Result.failure(IllegalStateException("Tenancy not found."))
        if (tenancy.unitId != unitId) {
            return Result.failure(IllegalArgumentException("Selected unit does not match tenancy."))
        }

        val existingReadings = db.electricityDao().getMeterReadings(landlordId)
        if (!allowMeterReset) {
            val duplicate = ReminderEngine.findDuplicateReadingForPeriod(
                tenancy = tenancy,
                periodStart = periodStart,
                periodEnd = periodEnd,
                existingReadings = existingReadings
            )
            if (duplicate != null) {
                val periodLabel = DateUtils.formatStoredBillPeriodLabel(periodStart, periodEnd)
                return Result.failure(
                    IllegalStateException(
                        "Electricity reading already recorded for ${unit.unitName} in $periodLabel (${DateUtils.formatDisplayDate(duplicate.readingDate)})."
                    )
                )
            }
        }

        val previousReading = ReminderEngine.resolvePreviousReadingForPeriod(
            tenancy = tenancy,
            periodStart = periodStart,
            existingReadings = existingReadings
        )
        val rates = db.electricityDao().getRateHistory(landlordId)
        val effectiveRate = BillingEngine.resolveEffectiveRatePaise(
            propertyId = propertyId,
            unitId = unitId,
            asOfDateIso = cleanDate,
            rateHistory = rates,
            unitFallbackRatePaise = tenancy.electricityRatePaise
        )

        val calcRes = BillingEngine.calculateElectricity(previousReading, currentReading, effectiveRate, allowMeterReset)
        if (calcRes.isFailure) return Result.failure(calcRes.exceptionOrNull()!!)
        val calc = calcRes.getOrThrow()

        val now = System.currentTimeMillis()
        val correctionStatus = if (currentReading < previousReading && allowMeterReset) "METER_RESET" else "NORMAL"
        val entity = MeterReadingEntity(
            readingId = uuid("rdg"),
            landlordId = landlordId,
            propertyId = propertyId,
            unitId = unitId,
            tenancyId = tenancy.tenancyId,
            previousReading = previousReading,
            currentReading = currentReading,
            unitsConsumed = calc.unitsConsumed,
            ratePaise = calc.ratePaise,
            electricityAmountPaise = calc.amountPaise,
            readingDate = cleanDate,
            photoDocumentId = photoDocumentId,
            createdAt = now,
            correctionStatus = correctionStatus,
            billingPeriodStart = periodStart,
            billingPeriodEnd = periodEnd
        )
        db.electricityDao().upsertReading(entity)
        enqueue(
            landlordId,
            "METER_READING",
            entity.readingId,
            "CREATE",
            JSONObject().apply {
                put("propertyId", propertyId)
                put("unitId", unitId)
                put("tenancyId", tenancy.tenancyId)
                put("previousReading", previousReading)
                put("currentReading", currentReading)
                put("unitsConsumed", calc.unitsConsumed)
                put("ratePaise", calc.ratePaise)
                put("electricityAmountPaise", calc.amountPaise)
                put("readingDate", cleanDate)
                if (photoDocumentId != null) put("photoDocumentId", photoDocumentId)
                put("billingPeriodStart", periodStart)
                put("billingPeriodEnd", periodEnd)
                put("correctionStatus", correctionStatus)
            }
        )
        val periodLabel = DateUtils.formatStoredBillPeriodLabel(periodStart, periodEnd)
        logAudit(
            landlordId,
            "METER_READING",
            entity.readingId,
            "CREATE",
            newValues = "{\"unit\":\"${unit.unitName}\",\"period\":\"$periodLabel\",\"current\":$currentReading,\"units\":${calc.unitsConsumed}}"
        )
        reconcileAndProcessReminders(landlordId, emitDueNotifications = false)
        return Result.success(entity)
    }

    suspend fun recordMeterReading(
        landlordId: String,
        propertyId: String,
        unitId: String,
        currentReading: Long,
        readingDate: String,
        photoDocumentId: String? = null,
        allowMeterReset: Boolean = false
    ): Result<MeterReadingEntity> {
        val unit = db.propertyUnitDao().getUnit(landlordId, unitId)
            ?: return Result.failure(IllegalArgumentException("Unit not found."))
        val tenancy = db.tenantTenancyDao().getActiveTenancyForUnit(landlordId, unitId)
            ?: return Result.failure(IllegalStateException("Unit must have an active tenancy to record a reading."))

        if (!allowMeterReset) {
            val existingReadings = db.electricityDao().getMeterReadings(landlordId)
            val duplicate = ReminderEngine.findDuplicateReadingForCycle(tenancy, readingDate, existingReadings)
            if (duplicate != null) {
                return Result.failure(
                    IllegalStateException(
                        "Electricity reading already recorded for ${unit.unitName} in this billing period (${DateUtils.formatDisplayDate(duplicate.readingDate)})."
                    )
                )
            }
        }

        val previousReading = getPreviousReadingForUnit(landlordId, unitId)
        val rates = db.electricityDao().getRateHistory(landlordId)
        val effectiveRate = BillingEngine.resolveEffectiveRatePaise(
            propertyId = propertyId,
            unitId = unitId,
            asOfDateIso = readingDate,
            rateHistory = rates,
            unitFallbackRatePaise = tenancy.electricityRatePaise
        )

        val calcRes = BillingEngine.calculateElectricity(previousReading, currentReading, effectiveRate, allowMeterReset)
        if (calcRes.isFailure) return Result.failure(calcRes.exceptionOrNull()!!)
        val calc = calcRes.getOrThrow()

        val cycle = ReminderEngine.cycleWindowForReadingDate(tenancy.moveInDate, readingDate)
        val now = System.currentTimeMillis()
        val correctionStatus = if (currentReading < previousReading && allowMeterReset) "METER_RESET" else "NORMAL"
        val entity = MeterReadingEntity(
            readingId = uuid("rdg"),
            landlordId = landlordId,
            propertyId = propertyId,
            unitId = unitId,
            tenancyId = tenancy.tenancyId,
            previousReading = previousReading,
            currentReading = currentReading,
            unitsConsumed = calc.unitsConsumed,
            ratePaise = calc.ratePaise,
            electricityAmountPaise = calc.amountPaise,
            readingDate = readingDate,
            photoDocumentId = photoDocumentId,
            createdAt = now,
            correctionStatus = correctionStatus,
            billingPeriodStart = cycle?.billingPeriodStart,
            billingPeriodEnd = cycle?.billingPeriodEnd
        )
        db.electricityDao().upsertReading(entity)
        enqueue(
            landlordId,
            "METER_READING",
            entity.readingId,
            "CREATE",
            JSONObject().apply {
                put("propertyId", propertyId)
                put("unitId", unitId)
                put("tenancyId", tenancy.tenancyId)
                put("previousReading", previousReading)
                put("currentReading", currentReading)
                put("unitsConsumed", calc.unitsConsumed)
                put("ratePaise", calc.ratePaise)
                put("electricityAmountPaise", calc.amountPaise)
                put("readingDate", readingDate)
                if (photoDocumentId != null) put("photoDocumentId", photoDocumentId)
                if (entity.billingPeriodStart != null) put("billingPeriodStart", entity.billingPeriodStart)
                if (entity.billingPeriodEnd != null) put("billingPeriodEnd", entity.billingPeriodEnd)
                put("correctionStatus", correctionStatus)
            }
        )
        reconcileAndProcessReminders(landlordId, emitDueNotifications = false)
        return Result.success(entity)
    }

    private suspend fun findLinkedBillForReading(landlordId: String, reading: MeterReadingEntity): BillEntity? {
        if (!reading.billId.isNullOrBlank()) {
            return db.billingPaymentDao().getBill(landlordId, reading.billId)
                ?: BillEntity(
                    billId = reading.billId,
                    landlordId = landlordId,
                    billNumber = reading.billId,
                    propertyId = reading.propertyId,
                    unitId = reading.unitId,
                    tenantId = "",
                    tenancyId = reading.tenancyId,
                    billingPeriodStart = "",
                    billingPeriodEnd = "",
                    billDate = "",
                    rentAmountPaise = 0L,
                    electricityAmountPaise = 0L,
                    previousOutstandingPaise = 0L,
                    totalCurrentChargesPaise = 0L,
                    totalPayablePaise = 0L,
                    totalPaidPaise = 0L,
                    remainingAmountPaise = 0L,
                    createdAt = 0L,
                    updatedAt = 0L
                )
        }
        val lineItem = db.billingPaymentDao().getAllLineItems(landlordId)
            .firstOrNull { it.referenceId == reading.readingId }
            ?: return null
        return db.billingPaymentDao().getBill(landlordId, lineItem.billId)
    }

    suspend fun updateMeterReading(
        landlordId: String,
        readingId: String,
        newCurrentReading: Long,
        newReadingDate: String,
        allowMeterReset: Boolean,
        newPhotoDocumentId: String? = null
    ): Result<MeterReadingEntity> {
        val existing = db.electricityDao().getReading(landlordId, readingId)
            ?: return Result.failure(IllegalArgumentException("Meter reading not found."))
        val linkedBill = findLinkedBillForReading(landlordId, existing)
        if (linkedBill != null) {
            val msg = if (linkedBill.totalPaidPaise > 0L) {
                "Cannot edit reading because it is linked to bill ${linkedBill.billNumber} which already has payments."
            } else {
                "This reading is linked to unpaid bill ${linkedBill.billNumber}. Please edit or delete that bill first before modifying this reading."
            }
            return Result.failure(IllegalStateException(msg))
        }
        val cleanDate = newReadingDate.trim()
        if (!isValidIsoDate(cleanDate)) {
            return Result.failure(IllegalArgumentException("Please enter a valid reading date (YYYY-MM-DD)."))
        }
        val tenancy = db.tenantTenancyDao().getTenancy(landlordId, existing.tenancyId)
        val rates = db.electricityDao().getRateHistory(landlordId)
        val effectiveRate = BillingEngine.resolveEffectiveRatePaise(
            propertyId = existing.propertyId,
            unitId = existing.unitId,
            asOfDateIso = cleanDate,
            rateHistory = rates,
            unitFallbackRatePaise = tenancy?.electricityRatePaise ?: existing.ratePaise
        )
        val calcRes = BillingEngine.calculateElectricity(
            previousReading = existing.previousReading,
            currentReading = newCurrentReading,
            ratePaise = effectiveRate,
            allowMeterReset = allowMeterReset
        )
        if (calcRes.isFailure) return Result.failure(calcRes.exceptionOrNull()!!)
        val calc = calcRes.getOrThrow()

        val newStatus = if (newCurrentReading < existing.previousReading && allowMeterReset) "METER_RESET" else "CORRECTED"
        val updated = existing.copy(
            currentReading = newCurrentReading,
            unitsConsumed = calc.unitsConsumed,
            ratePaise = calc.ratePaise,
            electricityAmountPaise = calc.amountPaise,
            readingDate = cleanDate,
            photoDocumentId = newPhotoDocumentId ?: existing.photoDocumentId,
            correctionStatus = newStatus
        )
        db.electricityDao().upsertReading(updated)
        enqueue(
            landlordId,
            "METER_READING",
            readingId,
            "UPDATE",
            JSONObject().apply {
                put("isEdit", true)
                put("previousReading", updated.previousReading)
                put("currentReading", updated.currentReading)
                put("unitsConsumed", updated.unitsConsumed)
                put("ratePaise", updated.ratePaise)
                put("electricityAmountPaise", updated.electricityAmountPaise)
                put("readingDate", updated.readingDate)
                if (updated.billingPeriodStart != null) put("billingPeriodStart", updated.billingPeriodStart)
                if (updated.billingPeriodEnd != null) put("billingPeriodEnd", updated.billingPeriodEnd)
                if (updated.photoDocumentId != null) put("photoDocumentId", updated.photoDocumentId)
                put("correctionStatus", updated.correctionStatus)
            }
        )
        logAudit(
            landlordId,
            "METER_READING",
            readingId,
            "UPDATE",
            previousValues = "{\"currentReading\":${existing.currentReading},\"units\":${existing.unitsConsumed},\"amount\":${existing.electricityAmountPaise}}",
            newValues = "{\"currentReading\":${updated.currentReading},\"units\":${updated.unitsConsumed},\"amount\":${updated.electricityAmountPaise}}"
        )
        reconcileAndProcessReminders(landlordId, emitDueNotifications = false)
        return Result.success(updated)
    }

    suspend fun deleteMeterReading(landlordId: String, readingId: String): Result<Unit> {
        val existing = db.electricityDao().getReading(landlordId, readingId)
            ?: return Result.failure(IllegalArgumentException("Meter reading not found."))
        val linkedBill = findLinkedBillForReading(landlordId, existing)
        if (linkedBill != null) {
            val msg = if (linkedBill.totalPaidPaise > 0L) {
                "Cannot delete reading because it is linked to bill ${linkedBill.billNumber} which already has payments."
            } else {
                "Cannot delete reading because it is linked to bill ${linkedBill.billNumber}. Delete the unpaid bill first."
            }
            return Result.failure(IllegalStateException(msg))
        }
        db.electricityDao().deleteReading(landlordId, readingId)
        enqueue(landlordId, "METER_READING", readingId, "DELETE", JSONObject())
        logAudit(
            landlordId,
            "METER_READING",
            readingId,
            "DELETE",
            previousValues = "{\"unitId\":\"${existing.unitId}\",\"currentReading\":${existing.currentReading},\"readingDate\":\"${existing.readingDate}\"}",
            newValues = "{\"deleted\":true}"
        )
        reconcileAndProcessReminders(landlordId, emitDueNotifications = false)
        return Result.success(Unit)
    }

    // --- 5. BILL GENERATION & CORRECTIONS ---
    suspend fun generateIndividualBillForPeriod(
        landlordId: String,
        tenancyId: String,
        periodStart: String,
        periodEnd: String,
        readingOverride: MeterReadingEntity? = null
    ): Result<BillEntity> {
        val tenancy = db.tenantTenancyDao().getTenancy(landlordId, tenancyId)
            ?: return Result.failure(IllegalArgumentException("Tenancy not found."))
        val unit = db.propertyUnitDao().getUnit(landlordId, tenancy.unitId)
            ?: return Result.failure(IllegalArgumentException("Unit not found."))
        val tenant = db.tenantTenancyDao().getTenant(landlordId, tenancy.tenantId)
            ?: return Result.failure(IllegalArgumentException("Tenant not found."))

        val existingDup = db.billingPaymentDao().findBillForPeriod(landlordId, tenancyId, periodStart, periodEnd)
        if (existingDup != null) {
            return Result.failure(IllegalStateException("Bill ${existingDup.billNumber} already exists for this billing period."))
        }

        val reading = readingOverride ?: ReminderEngine.findReadingForBillingPeriod(
            tenancy = tenancy,
            periodStart = periodStart,
            periodEnd = periodEnd,
            readings = db.electricityDao().getMeterReadings(landlordId),
            onlyUnbilled = true
        )

        if (unit.meterApplicable && reading == null) {
            val periodLabel = DateUtils.formatStoredBillPeriodLabel(periodStart, periodEnd)
            return Result.failure(
                IllegalStateException("Electricity meter reading is required for ${unit.unitName} ($periodLabel) before generating bill.")
            )
        }

        val tenantBills = db.billingPaymentDao().getBillsForTenantAsc(landlordId, tenant.tenantId)
        val allocations = db.billingPaymentDao().getAllocations(landlordId)
        val elecPaise = reading?.electricityAmountPaise ?: 0L
        val draft = BillingEngine.draftBillForPeriod(tenancy, periodStart, periodEnd, elecPaise, tenantBills, allocations)

        val allBillsCount = db.billingPaymentDao().getBills(landlordId).size + 1
        val year = periodStart.take(4).ifBlank { DateUtils.currentYear().toString() }
        val billNumber = "RBB-$year-${allBillsCount.toString().padStart(4, '0')}"
        val now = System.currentTimeMillis()
        val billId = uuid("bill")
        val billDate = DateUtils.todayIso()
        val snapshotJson = JSONObject().apply {
            put("rentPaise", draft.rentAmountPaise)
            put("unitsConsumed", reading?.unitsConsumed ?: 0L)
            put("ratePaise", reading?.ratePaise ?: 0L)
            put("electricityPaise", draft.electricityAmountPaise)
            put("previousOutstandingPaise", draft.previousOutstandingPaise)
        }.toString()

        val bill = BillEntity(
            billId = billId,
            landlordId = landlordId,
            billNumber = billNumber,
            propertyId = tenancy.propertyId,
            unitId = tenancy.unitId,
            tenantId = tenancy.tenantId,
            tenancyId = tenancyId,
            billingPeriodStart = draft.billingPeriodStart,
            billingPeriodEnd = draft.billingPeriodEnd,
            billDate = billDate,
            rentAmountPaise = draft.rentAmountPaise,
            electricityAmountPaise = draft.electricityAmountPaise,
            previousOutstandingPaise = draft.previousOutstandingPaise,
            totalCurrentChargesPaise = draft.totalCurrentChargesPaise,
            totalPayablePaise = draft.totalPayablePaise,
            totalPaidPaise = 0L,
            remainingAmountPaise = draft.totalPayablePaise,
            status = if (draft.totalPayablePaise == 0L) "PAID" else "NOT_PAID",
            calculationSnapshot = snapshotJson,
            correctionVersion = 1,
            createdAt = now,
            updatedAt = now
        )
        db.billingPaymentDao().upsertBill(bill)

        val lineItems = buildList {
            add(
                BillLineItemEntity(
                    lineItemId = uuid("li"),
                    landlordId = landlordId,
                    billId = billId,
                    itemType = "RENT",
                    description = "Monthly Rent",
                    quantity = 1,
                    unitRatePaise = draft.rentAmountPaise,
                    amountPaise = draft.rentAmountPaise
                )
            )
            if (reading != null) {
                add(
                    BillLineItemEntity(
                        lineItemId = uuid("li"),
                        landlordId = landlordId,
                        billId = billId,
                        itemType = "ELECTRICITY",
                        description = "Electricity (${reading.unitsConsumed} Units × ${MoneyFormatter.formatRupees(reading.ratePaise)})",
                        quantity = reading.unitsConsumed,
                        unitRatePaise = reading.ratePaise,
                        amountPaise = reading.electricityAmountPaise,
                        referenceId = reading.readingId
                    )
                )
            }
            if (draft.previousOutstandingPaise > 0L) {
                add(
                    BillLineItemEntity(
                        lineItemId = uuid("li"),
                        landlordId = landlordId,
                        billId = billId,
                        itemType = "PREVIOUS_OUTSTANDING",
                        description = "Previous Outstanding Balance",
                        quantity = 1,
                        unitRatePaise = draft.previousOutstandingPaise,
                        amountPaise = draft.previousOutstandingPaise
                    )
                )
            }
        }
        db.billingPaymentDao().upsertLineItems(lineItems)

        if (reading != null) {
            db.electricityDao().upsertReading(
                reading.copy(
                    billId = billId,
                    billingPeriodStart = reading.billingPeriodStart ?: periodStart,
                    billingPeriodEnd = reading.billingPeriodEnd ?: periodEnd
                )
            )
            enqueue(landlordId, "METER_READING", reading.readingId, "UPDATE", JSONObject().apply { put("billId", billId) })
        }

        enqueue(
            landlordId,
            "BILL",
            billId,
            "CREATE",
            JSONObject().apply {
                put("billNumber", bill.billNumber)
                put("propertyId", bill.propertyId)
                put("unitId", bill.unitId)
                put("tenantId", bill.tenantId)
                put("tenancyId", bill.tenancyId)
                put("billingPeriodStart", bill.billingPeriodStart)
                put("billingPeriodEnd", bill.billingPeriodEnd)
                put("billDate", bill.billDate)
                put("rentAmountPaise", bill.rentAmountPaise)
                put("electricityAmountPaise", bill.electricityAmountPaise)
                put("previousOutstandingPaise", bill.previousOutstandingPaise)
                put("totalCurrentChargesPaise", bill.totalCurrentChargesPaise)
                put("totalPayablePaise", bill.totalPayablePaise)
                put("totalPaidPaise", bill.totalPaidPaise)
                put("remainingAmountPaise", bill.remainingAmountPaise)
                put("status", bill.status)
                put("calculationSnapshot", snapshotJson)
                put("correctionVersion", bill.correctionVersion)
            }
        )
        lineItems.forEach { li ->
            enqueue(
                landlordId,
                "BILL_LINE_ITEM",
                li.lineItemId,
                "CREATE",
                JSONObject().apply {
                    put("billId", billId)
                    put("itemType", li.itemType)
                    put("description", li.description)
                    put("quantity", li.quantity)
                    put("unitRatePaise", li.unitRatePaise)
                    put("amountPaise", li.amountPaise)
                    if (li.referenceId != null) put("referenceId", li.referenceId)
                }
            )
        }

        logAudit(landlordId, "BILL", billId, "CREATE", newValues = snapshotJson)
        reconcileAndProcessReminders(landlordId, emitDueNotifications = false)
        return Result.success(bill)
    }

    suspend fun generateIndividualBill(
        landlordId: String,
        tenancyId: String,
        yearMonth: String,
        readingOverride: MeterReadingEntity? = null
    ): Result<BillEntity> {
        val tenancy = db.tenantTenancyDao().getTenancy(landlordId, tenancyId)
            ?: return Result.failure(IllegalArgumentException("Tenancy not found."))
        val (periodStart, periodEnd) = DateUtils.billingPeriodForMonth(tenancy.moveInDate, yearMonth)
        return generateIndividualBillForPeriod(
            landlordId = landlordId,
            tenancyId = tenancyId,
            periodStart = periodStart,
            periodEnd = periodEnd,
            readingOverride = readingOverride
        )
    }

    suspend fun generateBulkBillsForEligiblePeriods(
        landlordId: String,
        propertyId: String,
        cutoffDateIso: String = DateUtils.todayIso()
    ): BulkGenerationSummary {
        val units = db.propertyUnitDao().getAllUnits(landlordId)
        val tenants = db.tenantTenancyDao().getTenants(landlordId).associateBy { it.tenantId }
        val tenancies = db.tenantTenancyDao().getTenancies(landlordId)
        val readings = db.electricityDao().getMeterReadings(landlordId)
        val bills = db.billingPaymentDao().getBills(landlordId)
        val allocations = db.billingPaymentDao().getAllocations(landlordId)

        val preview = BillingEngine.buildBulkBillPreviewForEligiblePeriods(
            propertyId = propertyId,
            units = units,
            tenants = tenants,
            tenancies = tenancies,
            readings = readings,
            bills = bills,
            allocations = allocations,
            cutoffDateIso = cutoffDateIso
        )
        val created = mutableListOf<BillEntity>()
        val skipped = mutableListOf<Pair<String, String>>()
        val failed = mutableListOf<Pair<String, String>>()

        for (item in preview.items) {
            if (item.status != com.thecorporatedeveloper.rentbillbook.domain.model.BulkEligibilityStatus.ELIGIBLE ||
                item.tenancy == null ||
                item.periodStart.isNullOrBlank() ||
                item.periodEnd.isNullOrBlank()
            ) {
                skipped.add(item.unit.unitName to item.reason)
                continue
            }
            val res = generateIndividualBillForPeriod(
                landlordId = landlordId,
                tenancyId = item.tenancy.tenancyId,
                periodStart = item.periodStart,
                periodEnd = item.periodEnd,
                readingOverride = item.reading
            )
            if (res.isSuccess) {
                created.add(res.getOrThrow())
            } else {
                failed.add(item.unit.unitName to (res.exceptionOrNull()?.message ?: "Generation failed"))
            }
        }
        return BulkGenerationSummary(created, skipped, failed)
    }

    suspend fun generateBulkBills(
        landlordId: String,
        propertyId: String,
        yearMonth: String
    ): BulkGenerationSummary {
        val units = db.propertyUnitDao().getAllUnits(landlordId)
        val tenants = db.tenantTenancyDao().getTenants(landlordId).associateBy { it.tenantId }
        val tenancies = db.tenantTenancyDao().getTenancies(landlordId)
        val readings = db.electricityDao().getMeterReadings(landlordId)
        val bills = db.billingPaymentDao().getBills(landlordId)
        val allocations = db.billingPaymentDao().getAllocations(landlordId)

        val preview = BillingEngine.buildBulkBillPreview(
            propertyId, yearMonth, units, tenants, tenancies, readings, bills, allocations
        )
        val created = mutableListOf<BillEntity>()
        val skipped = mutableListOf<Pair<String, String>>()
        val failed = mutableListOf<Pair<String, String>>()

        for (item in preview.items) {
            if (item.status != com.thecorporatedeveloper.rentbillbook.domain.model.BulkEligibilityStatus.ELIGIBLE || item.tenancy == null) {
                skipped.add(item.unit.unitName to item.reason)
                continue
            }
            val res = generateIndividualBill(landlordId, item.tenancy.tenancyId, yearMonth, item.reading)
            if (res.isSuccess) {
                created.add(res.getOrThrow())
            } else {
                failed.add(item.unit.unitName to (res.exceptionOrNull()?.message ?: "Generation failed"))
            }
        }
        return BulkGenerationSummary(created, skipped, failed)
    }

    private suspend fun hasActivePaymentsForBill(landlordId: String, billId: String): Boolean {
        val payments = db.billingPaymentDao().getPayments(landlordId)
        val activePaymentIds = payments
            .filter { it.paymentStatus != "REVERSED" && it.paymentStatus != "REJECTED" }
            .map { it.paymentId }
            .toSet()
        if (payments.any { it.billId == billId && it.paymentId in activePaymentIds }) return true
        val allocations = db.billingPaymentDao().getAllocations(landlordId)
        return allocations.any { it.originalBillId == billId && it.paymentId in activePaymentIds }
    }

    suspend fun correctUnpaidBill(
        landlordId: String,
        billId: String,
        newRentPaise: Long,
        newElectricityPaise: Long,
        reason: String
    ): Result<BillEntity> {
        val bill = db.billingPaymentDao().getBill(landlordId, billId)
            ?: return Result.failure(IllegalArgumentException("Bill not found."))
        if (bill.totalPaidPaise > 0L || hasActivePaymentsForBill(landlordId, billId)) {
            return Result.failure(IllegalStateException("Cannot modify charges after payment has been applied. Use payment adjustment workflow."))
        }
        if (newRentPaise < 0L || newElectricityPaise < 0L) {
            return Result.failure(IllegalArgumentException("Amounts cannot be negative."))
        }
        val now = System.currentTimeMillis()
        val newCurrent = newRentPaise + newElectricityPaise
        val newPayable = newCurrent + bill.previousOutstandingPaise
        val cleanReason = reason.trim().ifBlank { "Manual correction" }
        val updated = bill.copy(
            rentAmountPaise = newRentPaise,
            electricityAmountPaise = newElectricityPaise,
            totalCurrentChargesPaise = newCurrent,
            totalPayablePaise = newPayable,
            remainingAmountPaise = newPayable,
            correctionVersion = bill.correctionVersion + 1,
            calculationSnapshot = JSONObject().apply {
                put("rentPaise", newRentPaise)
                put("electricityPaise", newElectricityPaise)
                put("previousOutstandingPaise", bill.previousOutstandingPaise)
                put("correctionReason", cleanReason)
            }.toString(),
            updatedAt = now
        )
        db.billingPaymentDao().upsertBill(updated)

        val oldLineItems = db.billingPaymentDao().getLineItemsForBill(landlordId, billId)
        val elecRef = oldLineItems.firstOrNull { it.itemType == "ELECTRICITY" }?.referenceId
        val linkedReading = elecRef?.let { db.electricityDao().getReading(landlordId, it) }
        db.billingPaymentDao().deleteLineItemsForBill(landlordId, billId)
        oldLineItems.forEach { oldLi ->
            enqueue(landlordId, "BILL_LINE_ITEM", oldLi.lineItemId, "DELETE", JSONObject())
        }

        val newLineItems = buildList {
            add(
                BillLineItemEntity(
                    lineItemId = uuid("li"),
                    landlordId = landlordId,
                    billId = billId,
                    itemType = "RENT",
                    description = "Monthly Rent",
                    quantity = 1,
                    unitRatePaise = newRentPaise,
                    amountPaise = newRentPaise
                )
            )
            if (newElectricityPaise > 0L || linkedReading != null) {
                add(
                    BillLineItemEntity(
                        lineItemId = uuid("li"),
                        landlordId = landlordId,
                        billId = billId,
                        itemType = "ELECTRICITY",
                        description = if (linkedReading != null && newElectricityPaise == linkedReading.electricityAmountPaise) {
                            "Electricity (${linkedReading.unitsConsumed} Units × ${MoneyFormatter.formatRupees(linkedReading.ratePaise)})"
                        } else {
                            "Electricity Charges (Adjusted)"
                        },
                        quantity = linkedReading?.unitsConsumed ?: 1L,
                        unitRatePaise = if (linkedReading != null && newElectricityPaise == linkedReading.electricityAmountPaise) {
                            linkedReading.ratePaise
                        } else {
                            newElectricityPaise
                        },
                        amountPaise = newElectricityPaise,
                        referenceId = elecRef
                    )
                )
            }
            if (bill.previousOutstandingPaise > 0L) {
                add(
                    BillLineItemEntity(
                        lineItemId = uuid("li"),
                        landlordId = landlordId,
                        billId = billId,
                        itemType = "PREVIOUS_OUTSTANDING",
                        description = "Previous Outstanding Balance",
                        quantity = 1,
                        unitRatePaise = bill.previousOutstandingPaise,
                        amountPaise = bill.previousOutstandingPaise
                    )
                )
            }
        }
        db.billingPaymentDao().upsertLineItems(newLineItems)
        newLineItems.forEach { li ->
            enqueue(
                landlordId,
                "BILL_LINE_ITEM",
                li.lineItemId,
                "CREATE",
                JSONObject().apply {
                    put("billId", billId)
                    put("itemType", li.itemType)
                    put("description", li.description)
                    put("quantity", li.quantity)
                    put("unitRatePaise", li.unitRatePaise)
                    put("amountPaise", li.amountPaise)
                    if (li.referenceId != null) put("referenceId", li.referenceId)
                }
            )
        }

        enqueue(
            landlordId,
            "BILL",
            billId,
            "UPDATE",
            JSONObject().apply {
                put("isCorrection", true)
                put("rentAmountPaise", updated.rentAmountPaise)
                put("electricityAmountPaise", updated.electricityAmountPaise)
                put("previousOutstandingPaise", updated.previousOutstandingPaise)
                put("totalCurrentChargesPaise", updated.totalCurrentChargesPaise)
                put("totalPayablePaise", updated.totalPayablePaise)
                put("remainingAmountPaise", updated.remainingAmountPaise)
                put("calculationSnapshot", updated.calculationSnapshot)
                put("correctionVersion", updated.correctionVersion)
            }
        )
        logAudit(
            landlordId, "BILL", billId, "CORRECTION",
            previousValues = "{\"totalPayablePaise\":${bill.totalPayablePaise}}",
            newValues = "{\"totalPayablePaise\":${updated.totalPayablePaise},\"reason\":\"$cleanReason\"}"
        )
        return Result.success(updated)
    }

    suspend fun deleteUnpaidBill(landlordId: String, billId: String): Result<Unit> {
        val bill = db.billingPaymentDao().getBill(landlordId, billId)
            ?: return Result.failure(IllegalArgumentException("Bill not found."))
        if (bill.totalPaidPaise > 0L || hasActivePaymentsForBill(landlordId, billId)) {
            return Result.failure(
                IllegalStateException("Cannot delete bill ${bill.billNumber} because payment(s) have already been recorded against it.")
            )
        }

        // Unlink any meter reading tied to this bill so the reading can be edited/re-billed safely
        val readings = db.electricityDao().getMeterReadings(landlordId).filter { it.billId == billId }
        readings.forEach { reading ->
            db.electricityDao().upsertReading(reading.copy(billId = null))
            enqueue(
                landlordId,
                "METER_READING",
                reading.readingId,
                "UPDATE",
                JSONObject().apply { put("clearBillId", true) }
            )
        }

        val lineItems = db.billingPaymentDao().getLineItemsForBill(landlordId, billId)
        db.billingPaymentDao().deleteLineItemsForBill(landlordId, billId)
        lineItems.forEach { li ->
            enqueue(landlordId, "BILL_LINE_ITEM", li.lineItemId, "DELETE", JSONObject())
        }

        db.billingPaymentDao().deleteBill(landlordId, billId)
        enqueue(landlordId, "BILL", billId, "DELETE", JSONObject())
        logAudit(
            landlordId,
            "BILL",
            billId,
            "DELETE",
            previousValues = "{\"billNumber\":\"${bill.billNumber}\",\"totalPayablePaise\":${bill.totalPayablePaise}}",
            newValues = "{\"deleted\":true}"
        )
        reconcileAndProcessReminders(landlordId, emitDueNotifications = false)
        return Result.success(Unit)
    }

    // --- 6. PAYMENTS, ALLOCATION & RECEIPTS ---
    suspend fun recordPayment(
        landlordId: String,
        billId: String,
        amountPaise: Long,
        paymentMethod: String,
        paymentDate: String,
        transactionReference: String?,
        notes: String?,
        idempotencyKey: String = uuid("idem")
    ): Result<Pair<PaymentEntity, ReceiptEntity>> {
        // Idempotent duplicate check
        val existingByKey = db.billingPaymentDao().getPaymentByIdempotencyKey(landlordId, idempotencyKey)
        if (existingByKey != null) {
            val existingReceipt = db.billingPaymentDao().getReceiptForPayment(landlordId, existingByKey.paymentId)
            if (existingReceipt != null) return Result.success(existingByKey to existingReceipt)
        }

        val bill = db.billingPaymentDao().getBill(landlordId, billId)
            ?: return Result.failure(IllegalArgumentException("Selected bill not found."))
        val tenant = db.tenantTenancyDao().getTenant(landlordId, bill.tenantId)
            ?: return Result.failure(IllegalArgumentException("Tenant not found."))
        val unit = db.propertyUnitDao().getUnit(landlordId, bill.unitId)
        val tenantBills = db.billingPaymentDao().getBillsForTenantAsc(landlordId, bill.tenantId)
        val existingAllocations = db.billingPaymentDao().getAllocations(landlordId)
        val now = System.currentTimeMillis()

        val allocResult = BillingEngine.allocatePaymentOldestFirst(
            paymentAmountPaise = amountPaise,
            tenantBills = tenantBills,
            existingAllocations = existingAllocations,
            nowMs = now
        )
        if (allocResult.isFailure) return Result.failure(allocResult.exceptionOrNull()!!)
        val plan = allocResult.getOrThrow()

        val paymentId = uuid("pay")
        val receiptId = uuid("rcp")
        val payCount = db.billingPaymentDao().getPayments(landlordId).size + 1
        val year = paymentDate.take(4).ifBlank { DateUtils.currentYear().toString() }
        val paymentNumber = "PAY-$year-${payCount.toString().padStart(4, '0')}"
        val receiptNumber = "RBR-$year-${payCount.toString().padStart(4, '0')}"

        // Offline-first honesty: status starts as PENDING / PENDING_SYNC and receipt as PROVISIONAL
        // until Firestore transaction verifies & promotes to ACCEPTED / ISSUED!
        val payment = PaymentEntity(
            paymentId = paymentId,
            landlordId = landlordId,
            paymentNumber = paymentNumber,
            tenantId = bill.tenantId,
            unitId = bill.unitId,
            billId = billId,
            amountPaise = amountPaise,
            paymentMethod = paymentMethod,
            paymentDate = paymentDate,
            recordedAt = DateUtils.nowUtcIso(),
            transactionReference = transactionReference?.trim()?.ifBlank { null },
            notes = notes?.trim()?.ifBlank { null },
            syncStatus = "PENDING_SYNC",
            paymentStatus = "PENDING",
            receiptId = receiptId,
            idempotencyKey = idempotencyKey,
            createdAt = now
        )
        val receipt = ReceiptEntity(
            receiptId = receiptId,
            landlordId = landlordId,
            receiptNumber = receiptNumber,
            paymentId = paymentId,
            tenantId = bill.tenantId,
            billId = billId,
            amountPaise = amountPaise,
            receiptDate = paymentDate,
            status = "PROVISIONAL"
        )
        val allocationEntities = plan.items.map { item ->
            PaymentAllocationEntity(
                allocationId = uuid("alc"),
                landlordId = landlordId,
                paymentId = paymentId,
                originalBillId = item.bill.billId,
                allocatedAmountPaise = item.allocatedPaise,
                createdAt = now
            )
        }

        db.billingPaymentDao().upsertPayment(payment)
        db.billingPaymentDao().upsertReceipt(receipt)
        db.billingPaymentDao().upsertAllocations(allocationEntities)
        plan.updatedBills.forEach { db.billingPaymentDao().upsertBill(it) }

        // Enqueue Receipt, Payment (checked transactionally), Allocations & updated Bills
        enqueue(
            landlordId,
            "RECEIPT",
            receiptId,
            "CREATE",
            JSONObject().apply {
                put("receiptNumber", receiptNumber)
                put("paymentId", paymentId)
                put("tenantId", receipt.tenantId)
                put("billId", receipt.billId)
                put("amountPaise", receipt.amountPaise)
                put("receiptDate", receipt.receiptDate)
                put("status", receipt.status)
            }
        )
        enqueue(
            landlordId,
            "PAYMENT",
            paymentId,
            "CREATE",
            JSONObject().apply {
                put("paymentNumber", paymentNumber)
                put("tenantId", payment.tenantId)
                put("unitId", payment.unitId)
                put("billId", payment.billId)
                put("amountPaise", payment.amountPaise)
                put("paymentMethod", payment.paymentMethod)
                put("paymentDate", payment.paymentDate)
                put("recordedAt", payment.recordedAt)
                if (payment.transactionReference != null) put("transactionReference", payment.transactionReference)
                if (payment.notes != null) put("notes", payment.notes)
                put("syncStatus", payment.syncStatus)
                put("paymentStatus", payment.paymentStatus)
                put("receiptId", receiptId)
                put("idempotencyKey", idempotencyKey)
            }
        )
        allocationEntities.forEach { alc ->
            enqueue(
                landlordId,
                "PAYMENT_ALLOCATION",
                alc.allocationId,
                "CREATE",
                JSONObject().apply {
                    put("paymentId", alc.paymentId)
                    put("originalBillId", alc.originalBillId)
                    put("allocatedAmountPaise", alc.allocatedAmountPaise)
                }
            )
        }
        plan.updatedBills.filter { it.billId != billId }.forEach { ub ->
            enqueue(
                landlordId,
                "BILL",
                ub.billId,
                "UPDATE",
                JSONObject().apply {
                    put("totalPaidPaise", ub.totalPaidPaise)
                    put("remainingAmountPaise", ub.remainingAmountPaise)
                    put("status", ub.status)
                }
            )
        }

        val unitLabel = unit?.unitName?.takeIf { it.isNotBlank() } ?: "Unit"
        addNotification(
            landlordId = landlordId,
            title = "Payment Received",
            message = "${MoneyFormatter.formatRupees(amountPaise)} received from ${tenant.fullName} ($unitLabel).",
            type = NotificationTypes.PAYMENT_RECEIVED,
            relatedEntityId = paymentId,
            notificationId = NotificationContract.paymentNotificationId(paymentId),
            relatedEntityType = "PAYMENT",
            propertyId = bill.propertyId,
            unitId = bill.unitId,
            tenantId = bill.tenantId,
            tenancyId = bill.tenancyId,
            billId = bill.billId,
            paymentId = paymentId,
            billingPeriod = bill.billingPeriodStart.take(7)
        )
        logAudit(
            landlordId,
            "PAYMENT",
            paymentId,
            "CREATE",
            newValues = "{\"amountPaise\":$amountPaise,\"method\":\"$paymentMethod\",\"billId\":\"$billId\"}"
        )
        reconcileAndProcessReminders(landlordId, emitDueNotifications = false)
        return Result.success(payment to receipt)
    }

    suspend fun reversePayment(landlordId: String, paymentId: String, reason: String): Result<Unit> {
        val payment = db.billingPaymentDao().getPayment(landlordId, paymentId)
            ?: return Result.failure(IllegalArgumentException("Payment not found."))
        if (payment.paymentStatus == "REVERSED") {
            return Result.failure(IllegalStateException("Payment is already reversed."))
        }
        val updated = payment.copy(
            paymentStatus = "REVERSED",
            notes = listOfNotNull(payment.notes, "Reversed: $reason").joinToString(" | ")
        )
        db.billingPaymentDao().upsertPayment(updated)
        val receipt = db.billingPaymentDao().getReceiptForPayment(landlordId, paymentId)
        if (receipt != null) {
            db.billingPaymentDao().upsertReceipt(receipt.copy(status = "VOIDED"))
            enqueue(landlordId, "RECEIPT", receipt.receiptId, "UPDATE", JSONObject().apply { put("status", "VOIDED") })
        }
        // Reversed payments must not remain represented as successful payment receipts
        val payNotifId = NotificationContract.paymentNotificationId(paymentId)
        if (db.documentNotificationSyncDao().getNotification(landlordId, payNotifId) != null) {
            db.documentNotificationSyncDao().deleteNotification(landlordId, payNotifId)
            enqueue(landlordId, "NOTIFICATION", payNotifId, "DELETE", JSONObject())
        }
        NotificationHelper.cancelPaymentNotification(context, paymentId)
        enqueue(
            landlordId,
            "PAYMENT",
            paymentId,
            "UPDATE",
            JSONObject().apply {
                put("paymentStatus", "REVERSED")
                if (updated.notes != null) put("notes", updated.notes)
            }
        )
        logAudit(landlordId, "PAYMENT", paymentId, "REVERSAL", previousValues = "{\"status\":\"${payment.paymentStatus}\"}", newValues = "{\"status\":\"REVERSED\",\"reason\":\"$reason\"}")
        reconcileAndProcessReminders(landlordId, emitDueNotifications = false)
        return Result.success(Unit)
    }

    // --- 7. DOCUMENTS & NOTIFICATIONS ---
    suspend fun saveDocument(
        landlordId: String,
        documentType: String,
        fileName: String,
        localUriOrPath: String,
        mimeType: String,
        fileSize: Long,
        propertyId: String? = null,
        unitId: String? = null,
        tenantId: String? = null,
        tenancyId: String? = null,
        billId: String? = null,
        paymentId: String? = null
    ): Result<DocumentEntity> {
        if (fileSize > 10L * 1024L * 1024L) {
            return Result.failure(IllegalArgumentException("File exceeds maximum allowed size of 10 MB."))
        }
        val docId = uuid("doc")
        val now = System.currentTimeMillis()
        val cleanName = fileName.ifBlank { "document" }.take(200)
        val cleanMime = AttachmentStorageManager.inferMimeType(cleanName, mimeType).take(100)

        // Materialize local URI / content:// stream into durable app-private attachments storage
        val directExisting = AttachmentStorageManager.resolveDirectLocalFile(context, localUriOrPath)
        val appFilesCanonical = context.filesDir.canonicalFile.path
        val persisted = AttachmentStorageManager.persistDocumentFileFromSource(
            context = context,
            documentId = docId,
            fileName = cleanName,
            sourceUriOrPath = localUriOrPath,
            mimeType = cleanMime
        )
        if (persisted == null && localUriOrPath.startsWith("content://") && directExisting == null) {
            return Result.failure(
                IllegalStateException("Could not read attachment file from device storage. Please choose the file again.")
            )
        }

        val resolvedPath = when {
            persisted != null -> persisted.file.absolutePath
            directExisting != null && directExisting.canonicalFile.path.startsWith(appFilesCanonical) -> {
                AttachmentStorageManager.indexDocumentLocalFile(context, docId, directExisting)
                directExisting.absolutePath
            }
            localUriOrPath.isNotBlank() -> localUriOrPath
            else -> "local://$docId/$cleanName"
        }.take(500)

        val resolvedSize = persisted?.fileSizeBytes ?: directExisting?.length()?.takeIf { it > 0L } ?: maxOf(1L, fileSize)
        val resolvedMime = persisted?.mimeType ?: cleanMime

        val entity = DocumentEntity(
            documentId = docId,
            landlordId = landlordId,
            propertyId = propertyId,
            unitId = unitId,
            tenantId = tenantId,
            tenancyId = tenancyId,
            billId = billId,
            paymentId = paymentId,
            documentType = documentType,
            fileName = cleanName,
            storagePath = resolvedPath,
            mimeType = resolvedMime,
            fileSize = resolvedSize,
            uploadedAt = now,
            uploadStatus = "LOCAL_ONLY"
        )
        db.documentNotificationSyncDao().upsertDocument(entity)
        enqueue(
            landlordId,
            "DOCUMENT",
            docId,
            "CREATE",
            JSONObject().apply {
                if (propertyId != null) put("propertyId", propertyId)
                if (unitId != null) put("unitId", unitId)
                if (tenantId != null) put("tenantId", tenantId)
                if (tenancyId != null) put("tenancyId", tenancyId)
                if (billId != null) put("billId", billId)
                if (paymentId != null) put("paymentId", paymentId)
                put("documentType", documentType)
                put("fileName", entity.fileName)
                put("storagePath", entity.storagePath)
                put("mimeType", entity.mimeType)
                put("fileSize", entity.fileSize)
                put("uploadStatus", entity.uploadStatus)
            }
        )
        return Result.success(entity)
    }

    suspend fun deleteDocument(landlordId: String, documentId: String) {
        val existing = db.documentNotificationSyncDao().getDocuments(landlordId)
            .firstOrNull { it.documentId == documentId }
        val appFilesPath = context.filesDir.canonicalFile.path
        existing?.let { doc ->
            AttachmentStorageManager.findReadableLocalFileForDocument(context, doc)?.let { indexedFile ->
                if (indexedFile.exists() && indexedFile.canonicalFile.path.startsWith(appFilesPath)) {
                    indexedFile.delete()
                }
            }
        }
        db.documentNotificationSyncDao().deleteDocument(landlordId, documentId)
        AttachmentStorageManager.removeDocumentIndex(context, documentId, existing?.storagePath)
        existing?.storagePath?.let { path ->
            runCatching {
                val uri = Uri.parse(path)
                val appFilesDir = context.filesDir.canonicalFile
                val candidateFile = when (uri.scheme) {
                    "file" -> uri.path?.let { java.io.File(it) }
                    "content" -> {
                        val seg = uri.lastPathSegment?.substringAfterLast('/')
                        if (!seg.isNullOrBlank()) {
                            java.io.File(java.io.File(context.filesDir, "photos"), seg)
                                .takeIf { it.exists() }
                                ?: java.io.File(AttachmentStorageManager.attachmentsDir(context), seg)
                        } else null
                    }
                    else -> java.io.File(path).takeIf { it.exists() }
                }
                if (candidateFile != null && candidateFile.exists() &&
                    candidateFile.canonicalFile.path.startsWith(appFilesDir.path)
                ) {
                    candidateFile.delete()
                }
            }
        }
        enqueue(
            landlordId,
            "DOCUMENT",
            documentId,
            "DELETE",
            JSONObject().apply {
                existing?.storagePath?.let { put("storagePath", it) }
            }
        )
        logAudit(
            landlordId,
            "DOCUMENT",
            documentId,
            "DELETE",
            previousValues = existing?.let { "{\"fileName\":\"${it.fileName}\",\"type\":\"${it.documentType}\"}" }
        )
    }

    suspend fun markNotificationRead(landlordId: String, notificationId: String) {
        db.documentNotificationSyncDao().markNotificationRead(landlordId, notificationId)
        enqueue(landlordId, "NOTIFICATION", notificationId, "UPDATE", JSONObject().apply { put("read", true) })
    }

    suspend fun markAllNotificationsRead(landlordId: String): Int {
        val unread = db.documentNotificationSyncDao().getNotifications(landlordId)
            .filter { !it.isRead && !it.isResolved && NotificationTypes.isAllowed(it.notificationType) }
        db.documentNotificationSyncDao().markAllNotificationsRead(landlordId)
        unread.forEach { n ->
            enqueue(
                landlordId,
                "NOTIFICATION",
                n.notificationId,
                "UPDATE",
                JSONObject().apply { put("read", true) }
            )
        }
        return unread.size
    }

    // --- 8. COMPLETE ZIP & LEGACY JSON BACKUP & VALIDATED RESTORE ---
    suspend fun createCompleteZipBackup(
        landlordId: String,
        recordTimestamp: Boolean = true,
        onProgress: (BackupOperationProgress) -> Unit = {}
    ): Result<CompleteBackupReport> = backupZipManager.createCompleteZipBackup(
        landlordId = landlordId,
        recordTimestamp = recordTimestamp,
        onProgress = onProgress
    )

    suspend fun inspectAnyBackup(
        landlordId: String,
        uri: Uri,
        displayName: String = "backup"
    ): Result<UnifiedBackupInspectionSummary> = backupZipManager.inspectBackupUri(landlordId, uri, displayName)

    suspend fun inspectAnyBackupBytes(
        landlordId: String,
        displayName: String,
        bytes: ByteArray
    ): Result<UnifiedBackupInspectionSummary> = backupZipManager.inspectBackupBytes(landlordId, displayName, bytes)

    suspend fun restoreFromInspectedBackup(
        landlordId: String,
        inspection: UnifiedBackupInspectionSummary,
        mode: RestoreMode,
        confirmOverwrite: Boolean,
        onProgress: (BackupOperationProgress) -> Unit = {}
    ): Result<CompleteRestoreReport> {
        return backupZipManager.restoreFromInspectedBackup(
            landlordId = landlordId,
            inspection = inspection,
            mode = mode,
            confirmOverwrite = confirmOverwrite,
            onReconcileReminders = { reconcileAndProcessReminders(landlordId, emitDueNotifications = false) },
            onProgress = onProgress
        ).onSuccess {
            if (securityManager.isAutoSyncEnabled()) {
                SyncWorker.enqueueNow(context, landlordId)
            }
        }
    }

    /**
     * Generates a complete JSON backup (v2) for [landlordId], preserving IDs and relationships
     * across all business tables while strictly excluding local device PINs or cryptographic keys.
     */
    suspend fun createJsonBackup(landlordId: String, recordTimestamp: Boolean = false): String {
        val root = JSONObject()
        root.put("backupVersion", 2)
        root.put("app", "RentBillBook")
        root.put("landlordId", landlordId)
        root.put("exportedAtUtc", DateUtils.nowUtcIso())

        val props = JSONArray()
        db.propertyUnitDao().getProperties(landlordId).forEach { p ->
            props.put(JSONObject().apply {
                put("propertyId", p.propertyId); put("propertyName", p.propertyName); put("address", p.address)
                put("propertyType", p.propertyType); put("totalUnits", p.totalUnits)
                if (p.floorCount != null) put("floorCount", p.floorCount)
                if (p.notes != null) put("notes", p.notes); put("createdAt", p.createdAt); put("updatedAt", p.updatedAt)
            })
        }
        root.put("properties", props)

        val units = JSONArray()
        db.propertyUnitDao().getAllUnits(landlordId).forEach { u ->
            units.put(JSONObject().apply {
                put("unitId", u.unitId); put("propertyId", u.propertyId); put("unitName", u.unitName)
                put("unitType", u.unitType); if (u.floor != null) put("floor", u.floor)
                put("monthlyRentPaise", u.monthlyRentPaise); put("electricityRatePaise", u.electricityRatePaise)
                put("meterApplicable", u.meterApplicable); if (u.meterNumber != null) put("meterNumber", u.meterNumber)
                put("occupancyStatus", u.occupancyStatus); if (u.notes != null) put("notes", u.notes)
                put("createdAt", u.createdAt); put("updatedAt", u.updatedAt)
            })
        }
        root.put("units", units)

        val tenants = JSONArray()
        db.tenantTenancyDao().getTenants(landlordId).forEach { t ->
            tenants.put(JSONObject().apply {
                put("tenantId", t.tenantId); put("fullName", t.fullName); put("mobileNumber", t.mobileNumber)
                put("tenantType", t.tenantType); put("memberCount", t.memberCount)
                if (t.notes != null) put("notes", t.notes); put("createdAt", t.createdAt); put("updatedAt", t.updatedAt)
            })
        }
        root.put("tenants", tenants)

        val tenancies = JSONArray()
        db.tenantTenancyDao().getTenancies(landlordId).forEach { tc ->
            tenancies.put(JSONObject().apply {
                put("tenancyId", tc.tenancyId); put("propertyId", tc.propertyId); put("unitId", tc.unitId)
                put("tenantId", tc.tenantId); put("moveInDate", tc.moveInDate)
                if (tc.moveOutDate != null) put("moveOutDate", tc.moveOutDate)
                put("monthlyRentPaise", tc.monthlyRentPaise); put("electricityRatePaise", tc.electricityRatePaise)
                put("initialMeterReading", tc.initialMeterReading); put("depositAmountPaise", tc.depositAmountPaise)
                if (tc.depositReceivedDate != null) put("depositReceivedDate", tc.depositReceivedDate)
                put("depositStatus", tc.depositStatus)
                put("tenancyStatus", tc.tenancyStatus)
                if (tc.notes != null) put("notes", tc.notes)
                put("createdAt", tc.createdAt); put("updatedAt", tc.updatedAt)
            })
        }
        root.put("tenancies", tenancies)

        val rateHistory = JSONArray()
        db.electricityDao().getRateHistory(landlordId).forEach { r ->
            rateHistory.put(JSONObject().apply {
                put("rateId", r.rateId); put("propertyId", r.propertyId)
                if (r.unitId != null) put("unitId", r.unitId)
                put("rateType", r.rateType); put("amountPaise", r.amountPaise)
                put("effectiveFrom", r.effectiveFrom)
                if (r.effectiveTo != null) put("effectiveTo", r.effectiveTo)
                put("createdAt", r.createdAt)
            })
        }
        root.put("rateHistory", rateHistory)

        val meterReadings = JSONArray()
        db.electricityDao().getMeterReadings(landlordId).forEach { mr ->
            meterReadings.put(JSONObject().apply {
                put("readingId", mr.readingId); put("propertyId", mr.propertyId); put("unitId", mr.unitId)
                put("tenancyId", mr.tenancyId); put("previousReading", mr.previousReading)
                put("currentReading", mr.currentReading); put("unitsConsumed", mr.unitsConsumed)
                put("ratePaise", mr.ratePaise); put("electricityAmountPaise", mr.electricityAmountPaise)
                put("readingDate", mr.readingDate)
                if (mr.photoDocumentId != null) put("photoDocumentId", mr.photoDocumentId)
                if (mr.billId != null) put("billId", mr.billId)
                put("createdAt", mr.createdAt); put("correctionStatus", mr.correctionStatus)
                if (mr.billingPeriodStart != null) put("billingPeriodStart", mr.billingPeriodStart)
                if (mr.billingPeriodEnd != null) put("billingPeriodEnd", mr.billingPeriodEnd)
            })
        }
        root.put("meterReadings", meterReadings)

        val bills = JSONArray()
        db.billingPaymentDao().getBills(landlordId).forEach { b ->
            bills.put(JSONObject().apply {
                put("billId", b.billId); put("billNumber", b.billNumber); put("propertyId", b.propertyId)
                put("unitId", b.unitId); put("tenantId", b.tenantId); put("tenancyId", b.tenancyId)
                put("billingPeriodStart", b.billingPeriodStart); put("billingPeriodEnd", b.billingPeriodEnd)
                put("billDate", b.billDate); put("rentAmountPaise", b.rentAmountPaise)
                put("electricityAmountPaise", b.electricityAmountPaise)
                put("previousOutstandingPaise", b.previousOutstandingPaise)
                put("totalCurrentChargesPaise", b.totalCurrentChargesPaise)
                put("totalPayablePaise", b.totalPayablePaise); put("totalPaidPaise", b.totalPaidPaise)
                put("remainingAmountPaise", b.remainingAmountPaise); put("status", b.status)
                if (b.calculationSnapshot != null) put("calculationSnapshot", b.calculationSnapshot)
                put("correctionVersion", b.correctionVersion); put("createdAt", b.createdAt); put("updatedAt", b.updatedAt)
            })
        }
        root.put("bills", bills)

        val lineItems = JSONArray()
        db.billingPaymentDao().getAllLineItems(landlordId).forEach { li ->
            lineItems.put(JSONObject().apply {
                put("lineItemId", li.lineItemId); put("billId", li.billId); put("itemType", li.itemType)
                put("description", li.description); put("quantity", li.quantity)
                put("unitRatePaise", li.unitRatePaise); put("amountPaise", li.amountPaise)
                if (li.referenceId != null) put("referenceId", li.referenceId)
            })
        }
        root.put("billLineItems", lineItems)

        val payments = JSONArray()
        db.billingPaymentDao().getPayments(landlordId).forEach { p ->
            payments.put(JSONObject().apply {
                put("paymentId", p.paymentId); put("paymentNumber", p.paymentNumber)
                put("tenantId", p.tenantId); put("unitId", p.unitId); put("billId", p.billId)
                put("amountPaise", p.amountPaise); put("paymentMethod", p.paymentMethod)
                put("paymentDate", p.paymentDate); put("recordedAt", p.recordedAt)
                if (p.transactionReference != null) put("transactionReference", p.transactionReference)
                if (p.notes != null) put("notes", p.notes)
                if (p.proofDocumentId != null) put("proofDocumentId", p.proofDocumentId)
                put("syncStatus", p.syncStatus); put("paymentStatus", p.paymentStatus)
                if (p.receiptId != null) put("receiptId", p.receiptId)
                put("idempotencyKey", p.idempotencyKey); put("createdAt", p.createdAt)
            })
        }
        root.put("payments", payments)

        val allocations = JSONArray()
        db.billingPaymentDao().getAllocations(landlordId).forEach { a ->
            allocations.put(JSONObject().apply {
                put("allocationId", a.allocationId); put("paymentId", a.paymentId)
                put("originalBillId", a.originalBillId); put("allocatedAmountPaise", a.allocatedAmountPaise)
                put("createdAt", a.createdAt)
            })
        }
        root.put("paymentAllocations", allocations)

        val deposits = JSONArray()
        db.tenantTenancyDao().getDeposits(landlordId).forEach { d ->
            deposits.put(JSONObject().apply {
                put("depositId", d.depositId); put("tenancyId", d.tenancyId)
                put("tenantId", d.tenantId); put("unitId", d.unitId)
                put("depositAmountPaise", d.depositAmountPaise); put("receivedDate", d.receivedDate)
                put("refundAmountPaise", d.refundAmountPaise)
                if (d.refundDate != null) put("refundDate", d.refundDate)
                put("status", d.status); put("createdAt", d.createdAt); put("updatedAt", d.updatedAt)
            })
        }
        root.put("deposits", deposits)

        val receipts = JSONArray()
        db.billingPaymentDao().getReceipts(landlordId).forEach { rc ->
            receipts.put(JSONObject().apply {
                put("receiptId", rc.receiptId); put("receiptNumber", rc.receiptNumber)
                put("paymentId", rc.paymentId); put("tenantId", rc.tenantId); put("billId", rc.billId)
                put("amountPaise", rc.amountPaise); put("receiptDate", rc.receiptDate)
                if (rc.pdfStoragePath != null) put("pdfStoragePath", rc.pdfStoragePath)
                put("status", rc.status)
            })
        }
        root.put("receipts", receipts)

        val documents = JSONArray()
        db.documentNotificationSyncDao().getDocuments(landlordId).forEach { doc ->
            documents.put(JSONObject().apply {
                put("documentId", doc.documentId)
                if (doc.propertyId != null) put("propertyId", doc.propertyId)
                if (doc.unitId != null) put("unitId", doc.unitId)
                if (doc.tenantId != null) put("tenantId", doc.tenantId)
                if (doc.tenancyId != null) put("tenancyId", doc.tenancyId)
                if (doc.billId != null) put("billId", doc.billId)
                if (doc.paymentId != null) put("paymentId", doc.paymentId)
                put("documentType", doc.documentType); put("fileName", doc.fileName)
                put("storagePath", doc.storagePath); put("mimeType", doc.mimeType)
                put("fileSize", doc.fileSize); put("uploadedAt", doc.uploadedAt)
                put("uploadStatus", doc.uploadStatus)
            })
        }
        root.put("documents", documents)

        if (recordTimestamp) {
            securityManager.recordLastBackup(System.currentTimeMillis())
        }
        return root.toString(2)
    }

    /**
     * Validates a JSON backup file format, version, and landlord ownership before showing the
     * restore confirmation preview to the user.
     */
    fun inspectJsonBackup(landlordId: String, jsonText: String): Result<BackupInspectionSummary> {
        return try {
            if (jsonText.isBlank()) {
                return Result.failure(IllegalArgumentException("Selected backup file is empty."))
            }
            val root = JSONObject(jsonText)
            val version = root.optInt("backupVersion", -1)
            if (version !in setOf(1, 2) || root.optString("app") != "RentBillBook") {
                return Result.failure(IllegalArgumentException("Unsupported or corrupted RentBillBook backup file."))
            }
            val owner = root.optString("landlordId", "")
            if (owner != landlordId) {
                return Result.failure(SecurityException("Backup belongs to a different landlord account and cannot be restored here."))
            }
            Result.success(
                BackupInspectionSummary(
                    backupVersion = version,
                    landlordId = owner,
                    exportedAtUtc = root.optString("exportedAtUtc", ""),
                    propertiesCount = root.optJSONArray("properties")?.length() ?: 0,
                    unitsCount = root.optJSONArray("units")?.length() ?: 0,
                    tenantsCount = root.optJSONArray("tenants")?.length() ?: 0,
                    tenanciesCount = root.optJSONArray("tenancies")?.length() ?: 0,
                    readingsCount = root.optJSONArray("meterReadings")?.length() ?: 0,
                    billsCount = root.optJSONArray("bills")?.length() ?: 0,
                    paymentsCount = root.optJSONArray("payments")?.length() ?: 0,
                    depositsCount = root.optJSONArray("deposits")?.length() ?: 0,
                    receiptsCount = root.optJSONArray("receipts")?.length() ?: 0,
                    documentsCount = root.optJSONArray("documents")?.length() ?: 0,
                    rateHistoryCount = root.optJSONArray("rateHistory")?.length() ?: 0
                )
            )
        } catch (e: Exception) {
            Result.failure(IllegalArgumentException("Invalid JSON backup file: ${e.message ?: "corrupted content"}"))
        }
    }

    suspend fun restoreFromJsonBackup(landlordId: String, jsonText: String): Result<String> {
        val inspection = inspectJsonBackup(landlordId, jsonText)
        if (inspection.isFailure) {
            return Result.failure(inspection.exceptionOrNull() ?: IllegalArgumentException("Invalid backup file."))
        }
        return try {
            val root = JSONObject(jsonText)
            var restoredCount = 0
            var restoredProps = 0
            var restoredUnits = 0
            var restoredTenants = 0
            var restoredBills = 0
            var restoredPayments = 0

            val props = root.optJSONArray("properties") ?: JSONArray()
            for (i in 0 until props.length()) {
                val p = props.getJSONObject(i)
                val id = p.getString("propertyId")
                if (db.propertyUnitDao().getProperty(landlordId, id) == null) {
                    val entity = PropertyEntity(
                        propertyId = id, landlordId = landlordId,
                        propertyName = p.getString("propertyName"), address = p.getString("address"),
                        propertyType = p.optString("propertyType", "Residential Building"),
                        totalUnits = p.optInt("totalUnits", 0),
                        floorCount = if (p.has("floorCount") && !p.isNull("floorCount")) p.getInt("floorCount") else null,
                        notes = p.optString("notes").ifBlank { null },
                        createdAt = p.optLong("createdAt", System.currentTimeMillis()),
                        updatedAt = p.optLong("updatedAt", System.currentTimeMillis())
                    )
                    db.propertyUnitDao().upsertProperty(entity)
                    enqueue(landlordId, "PROPERTY", id, "CREATE", JSONObject().apply {
                        put("propertyName", entity.propertyName); put("address", entity.address)
                        put("propertyType", entity.propertyType); put("totalUnits", entity.totalUnits)
                        if (entity.floorCount != null) put("floorCount", entity.floorCount)
                        if (entity.notes != null) put("notes", entity.notes)
                        put("isActive", entity.isActive)
                    })
                    restoredProps++
                    restoredCount++
                }
            }

            val units = root.optJSONArray("units") ?: JSONArray()
            for (i in 0 until units.length()) {
                val u = units.getJSONObject(i)
                val id = u.getString("unitId")
                if (db.propertyUnitDao().getUnit(landlordId, id) == null) {
                    val entity = UnitEntity(
                        unitId = id, landlordId = landlordId, propertyId = u.getString("propertyId"),
                        unitName = u.getString("unitName"), unitType = u.optString("unitType", "ROOM"),
                        floor = u.optString("floor").ifBlank { null },
                        monthlyRentPaise = u.getLong("monthlyRentPaise"),
                        electricityRatePaise = u.getLong("electricityRatePaise"),
                        meterApplicable = u.optBoolean("meterApplicable", true),
                        meterNumber = u.optString("meterNumber").ifBlank { null },
                        occupancyStatus = u.optString("occupancyStatus", "VACANT"),
                        notes = u.optString("notes").ifBlank { null },
                        createdAt = u.optLong("createdAt", System.currentTimeMillis()),
                        updatedAt = u.optLong("updatedAt", System.currentTimeMillis())
                    )
                    db.propertyUnitDao().upsertUnit(entity)
                    enqueue(landlordId, "UNIT", id, "CREATE", JSONObject().apply {
                        put("propertyId", entity.propertyId); put("unitName", entity.unitName)
                        put("unitType", entity.unitType); if (entity.floor != null) put("floor", entity.floor)
                        put("monthlyRentPaise", entity.monthlyRentPaise); put("electricityRatePaise", entity.electricityRatePaise)
                        put("meterApplicable", entity.meterApplicable); if (entity.meterNumber != null) put("meterNumber", entity.meterNumber)
                        put("occupancyStatus", entity.occupancyStatus)
                    })
                    restoredUnits++
                    restoredCount++
                }
            }

            val tenants = root.optJSONArray("tenants") ?: JSONArray()
            for (i in 0 until tenants.length()) {
                val t = tenants.getJSONObject(i)
                val id = t.getString("tenantId")
                if (db.tenantTenancyDao().getTenant(landlordId, id) == null) {
                    val entity = TenantEntity(
                        tenantId = id, landlordId = landlordId,
                        fullName = t.getString("fullName"), mobileNumber = t.getString("mobileNumber"),
                        tenantType = t.optString("tenantType", "INDIVIDUAL"),
                        memberCount = t.optInt("memberCount", 1),
                        notes = t.optString("notes").ifBlank { null },
                        createdAt = t.optLong("createdAt", System.currentTimeMillis()),
                        updatedAt = t.optLong("updatedAt", System.currentTimeMillis())
                    )
                    db.tenantTenancyDao().upsertTenant(entity)
                    enqueue(landlordId, "TENANT", id, "CREATE", JSONObject().apply {
                        put("fullName", entity.fullName); put("mobileNumber", entity.mobileNumber)
                        put("tenantType", entity.tenantType); put("memberCount", entity.memberCount)
                        if (entity.notes != null) put("notes", entity.notes)
                    })
                    restoredTenants++
                    restoredCount++
                }
            }

            val tenanciesArr = root.optJSONArray("tenancies") ?: JSONArray()
            for (i in 0 until tenanciesArr.length()) {
                val tc = tenanciesArr.getJSONObject(i)
                val id = tc.getString("tenancyId")
                if (db.tenantTenancyDao().getTenancy(landlordId, id) == null) {
                    val depAmt = tc.optLong("depositAmountPaise", 0L)
                    val depStatus = tc.optString("depositStatus").ifBlank { if (depAmt > 0L) "PAID" else "UNPAID" }
                    val entity = TenancyEntity(
                        tenancyId = id, landlordId = landlordId,
                        propertyId = tc.getString("propertyId"), unitId = tc.getString("unitId"),
                        tenantId = tc.getString("tenantId"), moveInDate = tc.getString("moveInDate"),
                        moveOutDate = tc.optString("moveOutDate").ifBlank { null },
                        monthlyRentPaise = tc.getLong("monthlyRentPaise"),
                        electricityRatePaise = tc.getLong("electricityRatePaise"),
                        initialMeterReading = tc.optLong("initialMeterReading", 0L),
                        depositAmountPaise = if (depStatus == "PAID") depAmt else 0L,
                        depositReceivedDate = if (depStatus == "PAID") tc.optString("depositReceivedDate").ifBlank { null } else null,
                        depositStatus = depStatus,
                        tenancyStatus = tc.optString("tenancyStatus", "ACTIVE"),
                        notes = tc.optString("notes").ifBlank { null },
                        createdAt = tc.optLong("createdAt", System.currentTimeMillis()),
                        updatedAt = tc.optLong("updatedAt", System.currentTimeMillis())
                    )
                    db.tenantTenancyDao().upsertTenancy(entity)
                    enqueue(landlordId, "TENANCY", id, "CREATE", JSONObject().apply {
                        put("propertyId", entity.propertyId); put("unitId", entity.unitId)
                        put("tenantId", entity.tenantId); put("moveInDate", entity.moveInDate)
                        if (entity.moveOutDate != null) put("moveOutDate", entity.moveOutDate)
                        put("monthlyRentPaise", entity.monthlyRentPaise); put("electricityRatePaise", entity.electricityRatePaise)
                        put("initialMeterReading", entity.initialMeterReading)
                        put("depositAmountPaise", entity.depositAmountPaise)
                        if (entity.depositReceivedDate != null) put("depositReceivedDate", entity.depositReceivedDate)
                        put("depositStatus", entity.depositStatus)
                        put("tenancyStatus", entity.tenancyStatus)
                    })
                    restoredCount++
                }
            }

            val existingRateIds = db.electricityDao().getRateHistory(landlordId).map { it.rateId }.toHashSet()
            val ratesArr = root.optJSONArray("rateHistory") ?: JSONArray()
            for (i in 0 until ratesArr.length()) {
                val r = ratesArr.getJSONObject(i)
                val id = r.getString("rateId")
                if (existingRateIds.add(id)) {
                    val entity = RateHistoryEntity(
                        rateId = id, landlordId = landlordId,
                        propertyId = r.getString("propertyId"),
                        unitId = r.optString("unitId").ifBlank { null },
                        rateType = r.optString("rateType", "PROPERTY_DEFAULT"),
                        amountPaise = r.getLong("amountPaise"),
                        effectiveFrom = r.getString("effectiveFrom"),
                        effectiveTo = r.optString("effectiveTo").ifBlank { null },
                        createdAt = r.optLong("createdAt", System.currentTimeMillis())
                    )
                    db.electricityDao().upsertRate(entity)
                    enqueue(landlordId, "RATE_HISTORY", id, "CREATE", JSONObject().apply {
                        put("propertyId", entity.propertyId); if (entity.unitId != null) put("unitId", entity.unitId)
                        put("rateType", entity.rateType); put("amountPaise", entity.amountPaise)
                        put("effectiveFrom", entity.effectiveFrom)
                    })
                    restoredCount++
                }
            }

            val readingsArr = root.optJSONArray("meterReadings") ?: JSONArray()
            for (i in 0 until readingsArr.length()) {
                val mr = readingsArr.getJSONObject(i)
                val id = mr.getString("readingId")
                if (db.electricityDao().getReading(landlordId, id) == null) {
                    val entity = MeterReadingEntity(
                        readingId = id, landlordId = landlordId,
                        propertyId = mr.getString("propertyId"), unitId = mr.getString("unitId"),
                        tenancyId = mr.getString("tenancyId"),
                        previousReading = mr.getLong("previousReading"),
                        currentReading = mr.getLong("currentReading"),
                        unitsConsumed = mr.getLong("unitsConsumed"),
                        ratePaise = mr.getLong("ratePaise"),
                        electricityAmountPaise = mr.getLong("electricityAmountPaise"),
                        readingDate = mr.getString("readingDate"),
                        photoDocumentId = mr.optString("photoDocumentId").ifBlank { null },
                        billId = mr.optString("billId").ifBlank { null },
                        createdAt = mr.optLong("createdAt", System.currentTimeMillis()),
                        correctionStatus = mr.optString("correctionStatus", "NORMAL"),
                        billingPeriodStart = mr.optString("billingPeriodStart").ifBlank { null },
                        billingPeriodEnd = mr.optString("billingPeriodEnd").ifBlank { null }
                    )
                    db.electricityDao().upsertReading(entity)
                    enqueue(landlordId, "METER_READING", id, "CREATE", JSONObject().apply {
                        put("propertyId", entity.propertyId); put("unitId", entity.unitId)
                        put("tenancyId", entity.tenancyId); put("previousReading", entity.previousReading)
                        put("currentReading", entity.currentReading); put("unitsConsumed", entity.unitsConsumed)
                        put("ratePaise", entity.ratePaise); put("electricityAmountPaise", entity.electricityAmountPaise)
                        put("readingDate", entity.readingDate); put("correctionStatus", entity.correctionStatus)
                        if (entity.billId != null) put("billId", entity.billId)
                        if (entity.billingPeriodStart != null) put("billingPeriodStart", entity.billingPeriodStart)
                        if (entity.billingPeriodEnd != null) put("billingPeriodEnd", entity.billingPeriodEnd)
                    })
                    restoredCount++
                }
            }

            val paymentsArr = root.optJSONArray("payments") ?: JSONArray()
            val tenantsWithRestoredPayments = HashSet<String>()
            for (i in 0 until paymentsArr.length()) {
                val pObj = paymentsArr.getJSONObject(i)
                val pStatus = pObj.optString("paymentStatus", "ACCEPTED")
                if (!pStatus.equals("REVERSED", ignoreCase = true) &&
                    !pStatus.equals("REJECTED", ignoreCase = true)
                ) {
                    tenantsWithRestoredPayments.add(pObj.getString("tenantId"))
                }
            }

            val billsArr = root.optJSONArray("bills") ?: JSONArray()
            for (i in 0 until billsArr.length()) {
                val b = billsArr.getJSONObject(i)
                val id = b.getString("billId")
                val tenancyId = b.getString("tenancyId")
                val periodStart = b.getString("billingPeriodStart")
                val periodEnd = b.getString("billingPeriodEnd")
                val existsById = db.billingPaymentDao().getBill(landlordId, id) != null
                val existsByPeriod = db.billingPaymentDao().findBillForPeriod(landlordId, tenancyId, periodStart, periodEnd) != null
                if (!existsById && !existsByPeriod) {
                    val entity = BillEntity(
                        billId = id, landlordId = landlordId,
                        billNumber = b.getString("billNumber"),
                        propertyId = b.getString("propertyId"), unitId = b.getString("unitId"),
                        tenantId = b.getString("tenantId"), tenancyId = tenancyId,
                        billingPeriodStart = periodStart, billingPeriodEnd = periodEnd,
                        billDate = b.getString("billDate"),
                        rentAmountPaise = b.getLong("rentAmountPaise"),
                        electricityAmountPaise = b.getLong("electricityAmountPaise"),
                        previousOutstandingPaise = b.getLong("previousOutstandingPaise"),
                        totalCurrentChargesPaise = b.getLong("totalCurrentChargesPaise"),
                        totalPayablePaise = b.getLong("totalPayablePaise"),
                        totalPaidPaise = b.getLong("totalPaidPaise"),
                        remainingAmountPaise = b.getLong("remainingAmountPaise"),
                        status = b.optString("status", "NOT_PAID"),
                        calculationSnapshot = b.optString("calculationSnapshot").ifBlank { null },
                        correctionVersion = b.optInt("correctionVersion", 1),
                        createdAt = b.optLong("createdAt", System.currentTimeMillis()),
                        updatedAt = b.optLong("updatedAt", System.currentTimeMillis())
                    )
                    db.billingPaymentDao().upsertBill(entity)
                    val replayPaymentsOnCloud = entity.tenantId in tenantsWithRestoredPayments
                    val cloudInitialPaid = if (replayPaymentsOnCloud) 0L else entity.totalPaidPaise
                    val cloudInitialRemaining = if (replayPaymentsOnCloud) entity.totalPayablePaise else entity.remainingAmountPaise
                    val cloudInitialStatus = if (replayPaymentsOnCloud) "NOT_PAID" else entity.status
                    enqueue(landlordId, "BILL", id, "CREATE", JSONObject().apply {
                        put("billNumber", entity.billNumber); put("propertyId", entity.propertyId)
                        put("unitId", entity.unitId); put("tenantId", entity.tenantId); put("tenancyId", entity.tenancyId)
                        put("billingPeriodStart", entity.billingPeriodStart); put("billingPeriodEnd", entity.billingPeriodEnd)
                        put("billDate", entity.billDate); put("rentAmountPaise", entity.rentAmountPaise)
                        put("electricityAmountPaise", entity.electricityAmountPaise)
                        put("previousOutstandingPaise", entity.previousOutstandingPaise)
                        put("totalCurrentChargesPaise", entity.totalCurrentChargesPaise)
                        put("totalPayablePaise", entity.totalPayablePaise)
                        put("totalPaidPaise", cloudInitialPaid)
                        put("remainingAmountPaise", cloudInitialRemaining)
                        put("status", cloudInitialStatus)
                        if (entity.calculationSnapshot != null) put("calculationSnapshot", entity.calculationSnapshot)
                        put("correctionVersion", entity.correctionVersion)
                    })
                    restoredBills++
                    restoredCount++
                }
            }

            val existingLineItemIds = db.billingPaymentDao().getAllLineItems(landlordId).map { it.lineItemId }.toHashSet()
            val lineItemsArr = root.optJSONArray("billLineItems") ?: JSONArray()
            val newLineItems = mutableListOf<BillLineItemEntity>()
            for (i in 0 until lineItemsArr.length()) {
                val li = lineItemsArr.getJSONObject(i)
                val id = li.getString("lineItemId")
                if (existingLineItemIds.add(id)) {
                    val entity = BillLineItemEntity(
                        lineItemId = id, landlordId = landlordId,
                        billId = li.getString("billId"),
                        itemType = li.getString("itemType"),
                        description = li.getString("description"),
                        quantity = li.optLong("quantity", 1L),
                        unitRatePaise = li.optLong("unitRatePaise", 0L),
                        amountPaise = li.getLong("amountPaise"),
                        referenceId = li.optString("referenceId").ifBlank { null }
                    )
                    newLineItems.add(entity)
                    enqueue(landlordId, "BILL_LINE_ITEM", id, "CREATE", JSONObject().apply {
                        put("billId", entity.billId)
                        put("itemType", entity.itemType)
                        put("description", entity.description)
                        put("quantity", entity.quantity)
                        put("unitRatePaise", entity.unitRatePaise)
                        put("amountPaise", entity.amountPaise)
                        if (entity.referenceId != null) put("referenceId", entity.referenceId)
                    })
                }
            }
            if (newLineItems.isNotEmpty()) {
                db.billingPaymentDao().upsertLineItems(newLineItems)
            }

            val sortedPayments = (0 until paymentsArr.length())
                .map { paymentsArr.getJSONObject(it) }
                .sortedWith(
                    compareBy<JSONObject> { it.optString("paymentDate", "") }
                        .thenBy { it.optLong("createdAt", 0L) }
                        .thenBy { it.optString("paymentId", "") }
                )
            for (p in sortedPayments) {
                val id = p.getString("paymentId")
                val idempotencyKey = p.optString("idempotencyKey").ifBlank { "restored_$id" }
                val existsById = db.billingPaymentDao().getPayment(landlordId, id) != null
                val existsByKey = db.billingPaymentDao().getPaymentByIdempotencyKey(landlordId, idempotencyKey) != null
                if (!existsById && !existsByKey) {
                    val entity = PaymentEntity(
                        paymentId = id, landlordId = landlordId,
                        paymentNumber = p.getString("paymentNumber"),
                        tenantId = p.getString("tenantId"), unitId = p.getString("unitId"),
                        billId = p.getString("billId"), amountPaise = p.getLong("amountPaise"),
                        paymentMethod = p.optString("paymentMethod", "CASH"),
                        paymentDate = p.getString("paymentDate"),
                        recordedAt = p.optString("recordedAt", DateUtils.nowUtcIso()),
                        transactionReference = p.optString("transactionReference").ifBlank { null },
                        notes = p.optString("notes").ifBlank { null },
                        proofDocumentId = p.optString("proofDocumentId").ifBlank { null },
                        syncStatus = "PENDING_SYNC",
                        paymentStatus = p.optString("paymentStatus", "ACCEPTED").ifBlank { "ACCEPTED" },
                        receiptId = p.optString("receiptId").ifBlank { null },
                        idempotencyKey = idempotencyKey,
                        createdAt = p.optLong("createdAt", System.currentTimeMillis())
                    )
                    db.billingPaymentDao().upsertPayment(entity)
                    enqueue(landlordId, "PAYMENT", id, "CREATE", JSONObject().apply {
                        put("paymentNumber", entity.paymentNumber); put("tenantId", entity.tenantId)
                        put("unitId", entity.unitId); put("billId", entity.billId)
                        put("amountPaise", entity.amountPaise); put("paymentMethod", entity.paymentMethod)
                        put("paymentDate", entity.paymentDate); put("recordedAt", entity.recordedAt)
                        if (entity.transactionReference != null) put("transactionReference", entity.transactionReference)
                        if (entity.notes != null) put("notes", entity.notes)
                        if (entity.proofDocumentId != null) put("proofDocumentId", entity.proofDocumentId)
                        put("syncStatus", "PENDING_SYNC")
                        put("paymentStatus", entity.paymentStatus)
                        if (entity.receiptId != null) put("receiptId", entity.receiptId)
                        put("idempotencyKey", entity.idempotencyKey)
                        put("isRestored", true)
                    })
                    restoredPayments++
                    restoredCount++
                }
            }

            val existingAllocIds = db.billingPaymentDao().getAllocations(landlordId).map { it.allocationId }.toHashSet()
            val allocsArr = root.optJSONArray("paymentAllocations") ?: JSONArray()
            val newAllocs = mutableListOf<PaymentAllocationEntity>()
            for (i in 0 until allocsArr.length()) {
                val a = allocsArr.getJSONObject(i)
                val id = a.getString("allocationId")
                if (existingAllocIds.add(id)) {
                    val entity = PaymentAllocationEntity(
                        allocationId = id, landlordId = landlordId,
                        paymentId = a.getString("paymentId"),
                        originalBillId = a.getString("originalBillId"),
                        allocatedAmountPaise = a.getLong("allocatedAmountPaise"),
                        createdAt = a.optLong("createdAt", System.currentTimeMillis())
                    )
                    newAllocs.add(entity)
                    enqueue(landlordId, "PAYMENT_ALLOCATION", id, "CREATE", JSONObject().apply {
                        put("paymentId", entity.paymentId)
                        put("originalBillId", entity.originalBillId)
                        put("allocatedAmountPaise", entity.allocatedAmountPaise)
                    })
                }
            }
            if (newAllocs.isNotEmpty()) {
                db.billingPaymentDao().upsertAllocations(newAllocs)
            }

            val existingDepositIds = db.tenantTenancyDao().getDeposits(landlordId).map { it.depositId }.toHashSet()
            val depositsArr = root.optJSONArray("deposits") ?: JSONArray()
            for (i in 0 until depositsArr.length()) {
                val d = depositsArr.getJSONObject(i)
                val id = d.getString("depositId")
                if (existingDepositIds.add(id)) {
                    val entity = DepositEntity(
                        depositId = id, landlordId = landlordId,
                        tenancyId = d.getString("tenancyId"), tenantId = d.getString("tenantId"),
                        unitId = d.getString("unitId"), depositAmountPaise = d.getLong("depositAmountPaise"),
                        receivedDate = d.getString("receivedDate"),
                        refundAmountPaise = d.optLong("refundAmountPaise", 0L),
                        refundDate = d.optString("refundDate").ifBlank { null },
                        status = d.optString("status", "ACTIVE"),
                        createdAt = d.optLong("createdAt", System.currentTimeMillis()),
                        updatedAt = d.optLong("updatedAt", System.currentTimeMillis())
                    )
                    db.tenantTenancyDao().upsertDeposit(entity)
                    enqueue(landlordId, "DEPOSIT", id, "CREATE", JSONObject().apply {
                        put("tenancyId", entity.tenancyId); put("tenantId", entity.tenantId)
                        put("unitId", entity.unitId); put("depositAmountPaise", entity.depositAmountPaise)
                        put("receivedDate", entity.receivedDate); put("refundAmountPaise", entity.refundAmountPaise)
                        if (entity.refundDate != null) put("refundDate", entity.refundDate)
                        put("status", entity.status)
                    })
                    restoredCount++
                }
            }

            val existingReceiptIds = db.billingPaymentDao().getReceipts(landlordId).map { it.receiptId }.toHashSet()
            val receiptsArr = root.optJSONArray("receipts") ?: JSONArray()
            for (i in 0 until receiptsArr.length()) {
                val rc = receiptsArr.getJSONObject(i)
                val id = rc.getString("receiptId")
                if (existingReceiptIds.add(id)) {
                    val entity = ReceiptEntity(
                        receiptId = id, landlordId = landlordId,
                        receiptNumber = rc.getString("receiptNumber"),
                        paymentId = rc.getString("paymentId"), tenantId = rc.getString("tenantId"),
                        billId = rc.getString("billId"), amountPaise = rc.getLong("amountPaise"),
                        receiptDate = rc.getString("receiptDate"),
                        pdfStoragePath = rc.optString("pdfStoragePath").ifBlank { null },
                        status = rc.optString("status", "ISSUED")
                    )
                    db.billingPaymentDao().upsertReceipt(entity)
                    enqueue(landlordId, "RECEIPT", id, "CREATE", JSONObject().apply {
                        put("receiptNumber", entity.receiptNumber); put("paymentId", entity.paymentId)
                        put("tenantId", entity.tenantId); put("billId", entity.billId)
                        put("amountPaise", entity.amountPaise); put("receiptDate", entity.receiptDate)
                        put("status", entity.status)
                    })
                    restoredCount++
                }
            }

            val existingDocIds = db.documentNotificationSyncDao().getDocuments(landlordId).map { it.documentId }.toHashSet()
            val docsArr = root.optJSONArray("documents") ?: JSONArray()
            for (i in 0 until docsArr.length()) {
                val doc = docsArr.getJSONObject(i)
                val id = doc.getString("documentId")
                if (existingDocIds.add(id)) {
                    val entity = DocumentEntity(
                        documentId = id, landlordId = landlordId,
                        propertyId = doc.optString("propertyId").ifBlank { null },
                        unitId = doc.optString("unitId").ifBlank { null },
                        tenantId = doc.optString("tenantId").ifBlank { null },
                        tenancyId = doc.optString("tenancyId").ifBlank { null },
                        billId = doc.optString("billId").ifBlank { null },
                        paymentId = doc.optString("paymentId").ifBlank { null },
                        documentType = doc.optString("documentType", "OTHER"),
                        fileName = doc.getString("fileName"),
                        storagePath = doc.optString("storagePath"),
                        mimeType = doc.optString("mimeType", "application/octet-stream"),
                        fileSize = doc.optLong("fileSize", 0L),
                        uploadedAt = doc.optLong("uploadedAt", System.currentTimeMillis()),
                        uploadStatus = doc.optString("uploadStatus", "LOCAL_ONLY")
                    )
                    db.documentNotificationSyncDao().upsertDocument(entity)
                    restoredCount++
                }
            }

            reconcileAndProcessReminders(landlordId, emitDueNotifications = false)
            Result.success(
                "Restored $restoredCount new records safely ($restoredProps properties, $restoredUnits units, $restoredTenants tenants, $restoredBills bills, $restoredPayments payments)."
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun isNetworkConnected(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    /**
     * Permanently deletes ONLY [landlordId]'s business records across Room, PDF export cache,
     * pending reminder jobs/notifications, Cloud Firestore subcollections, and Firebase Storage,
     * preserving the landlord profile, registered devices, and Google Sign-In session.
     */
    suspend fun clearAllBusinessData(
        landlordId: String,
        checkConnectivity: Boolean = true
    ): Result<ClearDataResult> {
        return try {
            // Persist pending cloud wipe BEFORE clearing so offline deletes never resurrect on next sync.
            securityManager.setPendingCloudWipeLandlord(landlordId)

            val existingReminders = db.reminderDao().getReminders(landlordId)
            existingReminders.forEach { rem ->
                NotificationHelper.cancelReminderNotification(context, rem.tenancyId, rem.cycleKey)
            }
            MonthlyReminderScheduler.cancelAllForLandlord(context, landlordId)

            // Clean local attachment & photo files for this landlord before wiping Room tables
            val appFilesPath = context.filesDir.canonicalFile.path
            db.documentNotificationSyncDao().getDocuments(landlordId).forEach { doc ->
                runCatching {
                    AttachmentStorageManager.findReadableLocalFileForDocument(context, doc)?.let { f ->
                        if (f.exists() && f.canonicalFile.path.startsWith(appFilesPath)) f.delete()
                    }
                    AttachmentStorageManager.removeDocumentIndex(context, doc.documentId, doc.storagePath)
                }
            }
            db.propertyUnitDao().getProperties(landlordId).forEach { prop ->
                runCatching {
                    AttachmentStorageManager.findReadableLocalFileForPath(context, prop.photoPath, "property", prop.propertyId)?.let { f ->
                        if (f.exists() && f.canonicalFile.path.startsWith(appFilesPath)) f.delete()
                    }
                }
            }
            db.tenantTenancyDao().getTenants(landlordId).forEach { tenant ->
                runCatching {
                    AttachmentStorageManager.findReadableLocalFileForPath(context, tenant.profilePhotoPath, "tenant", tenant.tenantId)?.let { f ->
                        if (f.exists() && f.canonicalFile.path.startsWith(appFilesPath)) f.delete()
                    }
                }
            }

            // Wipe local Room business tables for ONLY this landlord (keep landlords & user_devices)
            db.billingPaymentDao().clearBillLineItems(landlordId)
            db.billingPaymentDao().clearAllocations(landlordId)
            db.billingPaymentDao().clearReceipts(landlordId)
            db.billingPaymentDao().clearPayments(landlordId)
            db.billingPaymentDao().clearBills(landlordId)
            db.electricityDao().clearReadings(landlordId)
            db.electricityDao().clearRateHistory(landlordId)
            db.propertyUnitDao().clearMeters(landlordId)
            db.tenantTenancyDao().clearDeposits(landlordId)
            db.reminderDao().clearReminders(landlordId)
            db.tenantTenancyDao().clearTenancies(landlordId)
            db.tenantTenancyDao().clearTenants(landlordId)
            db.propertyUnitDao().clearUnits(landlordId)
            db.propertyUnitDao().clearProperties(landlordId)
            db.documentNotificationSyncDao().clearDocuments(landlordId)
            db.documentNotificationSyncDao().clearNotifications(landlordId)
            db.documentNotificationSyncDao().clearAuditLogs(landlordId)
            db.documentNotificationSyncDao().clearSyncQueue(landlordId)

            PdfExportService(context).clearCachedExports()

            val isOnline = if (!checkConnectivity) true else isNetworkConnected()
            if (!isOnline) {
                return Result.success(
                    ClearDataResult(
                        localCleared = true,
                        cloudCleared = false,
                        pendingCloudWipe = true,
                        message = "Local business data cleared. You are currently offline — cloud data will be wiped automatically on next sync."
                    )
                )
            }

            val cloudRes = syncService.clearAllLandlordBusinessData(landlordId)
            if (cloudRes.isSuccess) {
                securityManager.setPendingCloudWipeLandlord(null)
                Result.success(
                    ClearDataResult(
                        localCleared = true,
                        cloudCleared = true,
                        pendingCloudWipe = false,
                        message = "All properties, tenants, bills, payments, readings, and cloud records have been cleared."
                    )
                )
            } else {
                Result.success(
                    ClearDataResult(
                        localCleared = true,
                        cloudCleared = false,
                        pendingCloudWipe = true,
                        message = "Local data cleared. Cloud wipe could not finish right now and is queued for your next sync."
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
