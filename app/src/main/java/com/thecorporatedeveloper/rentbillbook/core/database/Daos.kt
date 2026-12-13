package com.thecorporatedeveloper.rentbillbook.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface LandlordDao {
    @Query("SELECT * FROM landlords WHERE landlordId = :landlordId LIMIT 1")
    fun observeLandlord(landlordId: String): Flow<LandlordEntity?>

    @Query("SELECT * FROM landlords WHERE landlordId = :landlordId LIMIT 1")
    suspend fun getLandlord(landlordId: String): LandlordEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(landlord: LandlordEntity)

    @Query("SELECT * FROM user_devices WHERE landlordId = :landlordId ORDER BY lastActiveAt DESC")
    fun observeDevices(landlordId: String): Flow<List<UserDeviceEntity>>

    @Query("SELECT * FROM user_devices WHERE landlordId = :landlordId")
    suspend fun getDevices(landlordId: String): List<UserDeviceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDevice(device: UserDeviceEntity)

    @Query("UPDATE user_devices SET status = 'REVOKED' WHERE deviceId = :deviceId AND landlordId = :landlordId")
    suspend fun revokeDevice(landlordId: String, deviceId: String)
}

@Dao
interface PropertyUnitDao {
    @Query("SELECT * FROM properties WHERE landlordId = :landlordId AND isActive = 1 ORDER BY createdAt DESC")
    fun observeProperties(landlordId: String): Flow<List<PropertyEntity>>

    @Query("SELECT * FROM properties WHERE landlordId = :landlordId AND isActive = 1")
    suspend fun getProperties(landlordId: String): List<PropertyEntity>

    @Query("SELECT * FROM properties WHERE landlordId = :landlordId AND propertyId = :propertyId LIMIT 1")
    suspend fun getProperty(landlordId: String, propertyId: String): PropertyEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProperty(property: PropertyEntity)

    @Query("DELETE FROM properties WHERE landlordId = :landlordId AND propertyId = :propertyId")
    suspend fun deleteProperty(landlordId: String, propertyId: String)

    @Query("SELECT * FROM units WHERE landlordId = :landlordId AND isActive = 1 ORDER BY unitName ASC")
    fun observeAllUnits(landlordId: String): Flow<List<UnitEntity>>

    @Query("SELECT * FROM units WHERE landlordId = :landlordId AND propertyId = :propertyId AND isActive = 1 ORDER BY unitName ASC")
    fun observeUnitsForProperty(landlordId: String, propertyId: String): Flow<List<UnitEntity>>

    @Query("SELECT * FROM units WHERE landlordId = :landlordId AND isActive = 1")
    suspend fun getAllUnits(landlordId: String): List<UnitEntity>

    @Query("SELECT * FROM units WHERE landlordId = :landlordId")
    suspend fun getAllUnitsIncludingArchived(landlordId: String): List<UnitEntity>

    @Query("SELECT * FROM units WHERE landlordId = :landlordId AND unitId = :unitId LIMIT 1")
    suspend fun getUnit(landlordId: String, unitId: String): UnitEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertUnit(unit: UnitEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertUnits(units: List<UnitEntity>)

    @Query("DELETE FROM units WHERE landlordId = :landlordId AND unitId = :unitId")
    suspend fun deleteUnit(landlordId: String, unitId: String)

    @Query("UPDATE units SET occupancyStatus = :status, updatedAt = :updatedAt WHERE landlordId = :landlordId AND unitId = :unitId")
    suspend fun updateUnitOccupancy(landlordId: String, unitId: String, status: String, updatedAt: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMeter(meter: MeterEntity)

    @Query("SELECT * FROM meters WHERE landlordId = :landlordId")
    suspend fun getMeters(landlordId: String): List<MeterEntity>

    @Query("DELETE FROM meters WHERE landlordId = :landlordId AND meterId = :meterId")
    suspend fun deleteMeter(landlordId: String, meterId: String)

    @Query("DELETE FROM properties WHERE landlordId = :landlordId")
    suspend fun clearProperties(landlordId: String)

    @Query("DELETE FROM units WHERE landlordId = :landlordId")
    suspend fun clearUnits(landlordId: String)

    @Query("DELETE FROM meters WHERE landlordId = :landlordId")
    suspend fun clearMeters(landlordId: String)
}

@Dao
interface TenantTenancyDao {
    @Query("SELECT * FROM tenants WHERE landlordId = :landlordId AND isActive = 1 ORDER BY fullName ASC")
    fun observeTenants(landlordId: String): Flow<List<TenantEntity>>

    @Query("SELECT * FROM tenants WHERE landlordId = :landlordId AND isActive = 1")
    suspend fun getTenants(landlordId: String): List<TenantEntity>

    @Query("SELECT * FROM tenants WHERE landlordId = :landlordId")
    suspend fun getAllTenantsIncludingArchived(landlordId: String): List<TenantEntity>

    @Query("SELECT * FROM tenants WHERE landlordId = :landlordId AND tenantId = :tenantId LIMIT 1")
    suspend fun getTenant(landlordId: String, tenantId: String): TenantEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTenant(tenant: TenantEntity)

    @Query("DELETE FROM tenants WHERE landlordId = :landlordId AND tenantId = :tenantId")
    suspend fun deleteTenant(landlordId: String, tenantId: String)

    @Query("SELECT * FROM tenancies WHERE landlordId = :landlordId ORDER BY createdAt DESC")
    fun observeTenancies(landlordId: String): Flow<List<TenancyEntity>>

    @Query("SELECT * FROM tenancies WHERE landlordId = :landlordId")
    suspend fun getTenancies(landlordId: String): List<TenancyEntity>

    @Query("SELECT * FROM tenancies WHERE landlordId = :landlordId AND unitId = :unitId AND tenancyStatus = 'ACTIVE' LIMIT 1")
    suspend fun getActiveTenancyForUnit(landlordId: String, unitId: String): TenancyEntity?

    @Query("SELECT * FROM tenancies WHERE landlordId = :landlordId AND tenantId = :tenantId AND tenancyStatus = 'ACTIVE' LIMIT 1")
    suspend fun getActiveTenancyForTenant(landlordId: String, tenantId: String): TenancyEntity?

    @Query("SELECT * FROM tenancies WHERE landlordId = :landlordId AND tenantId = :tenantId AND tenancyStatus = 'ACTIVE' ORDER BY moveInDate ASC")
    suspend fun getActiveTenanciesForTenant(landlordId: String, tenantId: String): List<TenancyEntity>

    @Query("SELECT * FROM tenancies WHERE landlordId = :landlordId AND tenancyId = :tenancyId LIMIT 1")
    suspend fun getTenancy(landlordId: String, tenancyId: String): TenancyEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTenancy(tenancy: TenancyEntity)

    @Query("DELETE FROM tenancies WHERE landlordId = :landlordId AND tenancyId = :tenancyId")
    suspend fun deleteTenancy(landlordId: String, tenancyId: String)

    @Query("SELECT * FROM deposits WHERE landlordId = :landlordId ORDER BY createdAt DESC")
    fun observeDeposits(landlordId: String): Flow<List<DepositEntity>>

    @Query("SELECT * FROM deposits WHERE landlordId = :landlordId")
    suspend fun getDeposits(landlordId: String): List<DepositEntity>

    @Query("SELECT * FROM deposits WHERE landlordId = :landlordId AND tenancyId = :tenancyId LIMIT 1")
    suspend fun getDepositForTenancy(landlordId: String, tenancyId: String): DepositEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDeposit(deposit: DepositEntity)

    @Query("DELETE FROM deposits WHERE landlordId = :landlordId AND depositId = :depositId")
    suspend fun deleteDeposit(landlordId: String, depositId: String)

    @Query("DELETE FROM tenants WHERE landlordId = :landlordId")
    suspend fun clearTenants(landlordId: String)

    @Query("DELETE FROM tenancies WHERE landlordId = :landlordId")
    suspend fun clearTenancies(landlordId: String)

    @Query("DELETE FROM deposits WHERE landlordId = :landlordId")
    suspend fun clearDeposits(landlordId: String)
}

@Dao
interface ElectricityDao {
    @Query("SELECT * FROM rate_history WHERE landlordId = :landlordId ORDER BY effectiveFrom DESC, createdAt DESC")
    fun observeRateHistory(landlordId: String): Flow<List<RateHistoryEntity>>

    @Query("SELECT * FROM rate_history WHERE landlordId = :landlordId")
    suspend fun getRateHistory(landlordId: String): List<RateHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRate(rate: RateHistoryEntity)

    @Query("DELETE FROM rate_history WHERE landlordId = :landlordId AND rateId = :rateId")
    suspend fun deleteRateHistory(landlordId: String, rateId: String)

    @Query("SELECT * FROM meter_readings WHERE landlordId = :landlordId ORDER BY readingDate DESC, createdAt DESC")
    fun observeMeterReadings(landlordId: String): Flow<List<MeterReadingEntity>>

    @Query("SELECT * FROM meter_readings WHERE landlordId = :landlordId")
    suspend fun getMeterReadings(landlordId: String): List<MeterReadingEntity>

    @Query("SELECT * FROM meter_readings WHERE landlordId = :landlordId AND unitId = :unitId ORDER BY readingDate DESC, createdAt DESC LIMIT 1")
    suspend fun getLatestReadingForUnit(landlordId: String, unitId: String): MeterReadingEntity?

    @Query("SELECT * FROM meter_readings WHERE landlordId = :landlordId AND readingId = :readingId LIMIT 1")
    suspend fun getReading(landlordId: String, readingId: String): MeterReadingEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReading(reading: MeterReadingEntity)

    @Query("DELETE FROM meter_readings WHERE landlordId = :landlordId AND readingId = :readingId")
    suspend fun deleteReading(landlordId: String, readingId: String)

    @Query("DELETE FROM meter_readings WHERE landlordId = :landlordId")
    suspend fun clearReadings(landlordId: String)

    @Query("DELETE FROM rate_history WHERE landlordId = :landlordId")
    suspend fun clearRateHistory(landlordId: String)
}

@Dao
interface BillingPaymentDao {
    @Query("SELECT * FROM bills WHERE landlordId = :landlordId ORDER BY billingPeriodStart DESC, createdAt DESC")
    fun observeBills(landlordId: String): Flow<List<BillEntity>>

    @Query("SELECT * FROM bills WHERE landlordId = :landlordId")
    suspend fun getBills(landlordId: String): List<BillEntity>

    @Query("SELECT * FROM bills WHERE landlordId = :landlordId AND billId = :billId LIMIT 1")
    suspend fun getBill(landlordId: String, billId: String): BillEntity?

    @Query("SELECT * FROM bills WHERE landlordId = :landlordId AND tenancyId = :tenancyId AND billingPeriodStart = :periodStart AND billingPeriodEnd = :periodEnd LIMIT 1")
    suspend fun findBillForPeriod(landlordId: String, tenancyId: String, periodStart: String, periodEnd: String): BillEntity?

    @Query("SELECT * FROM bills WHERE landlordId = :landlordId AND tenantId = :tenantId ORDER BY billingPeriodStart ASC, createdAt ASC")
    suspend fun getBillsForTenantAsc(landlordId: String, tenantId: String): List<BillEntity>

    @Query("SELECT * FROM bills WHERE landlordId = :landlordId AND tenancyId = :tenancyId ORDER BY billingPeriodStart ASC, createdAt ASC")
    suspend fun getBillsForTenancyAsc(landlordId: String, tenancyId: String): List<BillEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBill(bill: BillEntity)

    @Query("DELETE FROM bills WHERE landlordId = :landlordId AND billId = :billId")
    suspend fun deleteBill(landlordId: String, billId: String)

    @Query("SELECT * FROM bill_line_items WHERE landlordId = :landlordId AND billId = :billId")
    suspend fun getLineItemsForBill(landlordId: String, billId: String): List<BillLineItemEntity>

    @Query("SELECT * FROM bill_line_items WHERE landlordId = :landlordId")
    suspend fun getAllLineItems(landlordId: String): List<BillLineItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLineItems(items: List<BillLineItemEntity>)

    @Query("DELETE FROM bill_line_items WHERE landlordId = :landlordId AND billId = :billId")
    suspend fun deleteLineItemsForBill(landlordId: String, billId: String)

    @Query("SELECT * FROM payments WHERE landlordId = :landlordId ORDER BY paymentDate DESC, createdAt DESC")
    fun observePayments(landlordId: String): Flow<List<PaymentEntity>>

    @Query("SELECT * FROM payments WHERE landlordId = :landlordId")
    suspend fun getPayments(landlordId: String): List<PaymentEntity>

    @Query("SELECT * FROM payments WHERE landlordId = :landlordId AND paymentId = :paymentId LIMIT 1")
    suspend fun getPayment(landlordId: String, paymentId: String): PaymentEntity?

    @Query("SELECT * FROM payments WHERE landlordId = :landlordId AND idempotencyKey = :key LIMIT 1")
    suspend fun getPaymentByIdempotencyKey(landlordId: String, key: String): PaymentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPayment(payment: PaymentEntity)

    @Query("DELETE FROM payments WHERE landlordId = :landlordId AND paymentId = :paymentId")
    suspend fun deletePayment(landlordId: String, paymentId: String)

    @Query("SELECT * FROM payment_allocations WHERE landlordId = :landlordId ORDER BY createdAt ASC")
    fun observeAllocations(landlordId: String): Flow<List<PaymentAllocationEntity>>

    @Query("SELECT * FROM payment_allocations WHERE landlordId = :landlordId")
    suspend fun getAllocations(landlordId: String): List<PaymentAllocationEntity>

    @Query("SELECT * FROM payment_allocations WHERE landlordId = :landlordId AND paymentId = :paymentId")
    suspend fun getAllocationsForPayment(landlordId: String, paymentId: String): List<PaymentAllocationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAllocations(allocations: List<PaymentAllocationEntity>)

    @Query("DELETE FROM payment_allocations WHERE landlordId = :landlordId AND paymentId = :paymentId")
    suspend fun deleteAllocationsForPayment(landlordId: String, paymentId: String)

    @Query("DELETE FROM payment_allocations WHERE landlordId = :landlordId AND originalBillId = :billId")
    suspend fun deleteAllocationsForBill(landlordId: String, billId: String)

    @Query("SELECT * FROM receipts WHERE landlordId = :landlordId ORDER BY receiptDate DESC")
    fun observeReceipts(landlordId: String): Flow<List<ReceiptEntity>>

    @Query("SELECT * FROM receipts WHERE landlordId = :landlordId")
    suspend fun getReceipts(landlordId: String): List<ReceiptEntity>

    @Query("SELECT * FROM receipts WHERE landlordId = :landlordId AND paymentId = :paymentId LIMIT 1")
    suspend fun getReceiptForPayment(landlordId: String, paymentId: String): ReceiptEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReceipt(receipt: ReceiptEntity)

    @Query("DELETE FROM receipts WHERE landlordId = :landlordId AND receiptId = :receiptId")
    suspend fun deleteReceipt(landlordId: String, receiptId: String)

    @Query("DELETE FROM receipts WHERE landlordId = :landlordId AND paymentId = :paymentId")
    suspend fun deleteReceiptForPayment(landlordId: String, paymentId: String)

    @Query("DELETE FROM bills WHERE landlordId = :landlordId")
    suspend fun clearBills(landlordId: String)

    @Query("DELETE FROM bill_line_items WHERE landlordId = :landlordId")
    suspend fun clearBillLineItems(landlordId: String)

    @Query("DELETE FROM payments WHERE landlordId = :landlordId")
    suspend fun clearPayments(landlordId: String)

    @Query("DELETE FROM payment_allocations WHERE landlordId = :landlordId")
    suspend fun clearAllocations(landlordId: String)

    @Query("DELETE FROM receipts WHERE landlordId = :landlordId")
    suspend fun clearReceipts(landlordId: String)
}

@Dao
interface DocumentNotificationSyncDao {
    @Query("SELECT * FROM documents WHERE landlordId = :landlordId ORDER BY uploadedAt DESC")
    fun observeDocuments(landlordId: String): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE landlordId = :landlordId")
    suspend fun getDocuments(landlordId: String): List<DocumentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDocument(document: DocumentEntity)

    @Query("DELETE FROM documents WHERE landlordId = :landlordId AND documentId = :documentId")
    suspend fun deleteDocument(landlordId: String, documentId: String)

    @Query("SELECT * FROM notifications WHERE landlordId = :landlordId ORDER BY createdAt DESC")
    fun observeNotifications(landlordId: String): Flow<List<NotificationEntity>>

    @Query("SELECT * FROM notifications WHERE landlordId = :landlordId")
    suspend fun getNotifications(landlordId: String): List<NotificationEntity>

    @Query("SELECT * FROM notifications WHERE landlordId = :landlordId AND notificationId = :notificationId LIMIT 1")
    suspend fun getNotification(landlordId: String, notificationId: String): NotificationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNotification(notification: NotificationEntity)

    @Query("UPDATE notifications SET isRead = 1 WHERE landlordId = :landlordId AND notificationId = :notificationId")
    suspend fun markNotificationRead(landlordId: String, notificationId: String)

    @Query("UPDATE notifications SET isRead = 1 WHERE landlordId = :landlordId")
    suspend fun markAllNotificationsRead(landlordId: String)

    @Query("UPDATE notifications SET isResolved = 1, isRead = 1 WHERE landlordId = :landlordId AND notificationId = :notificationId")
    suspend fun resolveNotification(landlordId: String, notificationId: String)

    @Query("DELETE FROM notifications WHERE landlordId = :landlordId AND notificationId = :notificationId")
    suspend fun deleteNotification(landlordId: String, notificationId: String)

    @Query("DELETE FROM notifications WHERE landlordId = :landlordId AND notificationType NOT IN ('PAYMENT_RECEIVED', 'READING_REMINDER', 'BILL_REMINDER', 'PENDING_PAYMENT_REMINDER')")
    suspend fun deleteUnsupportedNotifications(landlordId: String)

    @Query("SELECT * FROM audit_logs WHERE landlordId = :landlordId ORDER BY createdAt DESC")
    fun observeAuditLogs(landlordId: String): Flow<List<AuditLogEntity>>

    @Query("SELECT * FROM audit_logs WHERE landlordId = :landlordId")
    suspend fun getAuditLogs(landlordId: String): List<AuditLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAuditLog(log: AuditLogEntity)

    @Query("SELECT * FROM sync_queue WHERE landlordId = :landlordId ORDER BY createdAt ASC")
    fun observeSyncQueue(landlordId: String): Flow<List<SyncQueueEntity>>

    @Query("SELECT * FROM sync_queue WHERE landlordId = :landlordId AND syncStatus IN ('PENDING_SYNC', 'SYNC_FAILED') ORDER BY createdAt ASC")
    suspend fun getPendingSyncItems(landlordId: String): List<SyncQueueEntity>

    @Query("SELECT * FROM sync_queue WHERE landlordId = :landlordId AND syncStatus IN ('PENDING_SYNC', 'SYNC_FAILED', 'NEEDS_ATTENTION') ORDER BY createdAt ASC")
    suspend fun getReconcilableSyncItems(landlordId: String): List<SyncQueueEntity>

    @Query("SELECT * FROM sync_queue WHERE landlordId = :landlordId ORDER BY createdAt ASC")
    suspend fun getAllSyncQueueItems(landlordId: String): List<SyncQueueEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueueSync(item: SyncQueueEntity)

    @Query("UPDATE sync_queue SET syncStatus = :status, retryCount = :retryCount, lastError = :lastError WHERE operationId = :operationId")
    suspend fun updateSyncItemStatus(operationId: String, status: String, retryCount: Int, lastError: String?)

    @Query("UPDATE sync_queue SET syncStatus = 'SYNCED', lastError = NULL WHERE landlordId = :landlordId AND entityType = :entityType AND entityId = :entityId AND syncStatus != 'SYNCED'")
    suspend fun markEntityQueueSynced(landlordId: String, entityType: String, entityId: String)

    @Query("DELETE FROM sync_queue WHERE syncStatus = 'SYNCED' AND createdAt < :olderThanMs")
    suspend fun pruneSyncedQueue(olderThanMs: Long)

    @Query("DELETE FROM sync_queue WHERE landlordId = :landlordId AND entityType = :entityType AND entityId = :entityId")
    suspend fun deleteSyncItemsForEntity(landlordId: String, entityType: String, entityId: String)

    @Query("DELETE FROM documents WHERE landlordId = :landlordId")
    suspend fun clearDocuments(landlordId: String)

    @Query("DELETE FROM notifications WHERE landlordId = :landlordId")
    suspend fun clearNotifications(landlordId: String)

    @Query("DELETE FROM audit_logs WHERE landlordId = :landlordId")
    suspend fun clearAuditLogs(landlordId: String)

    @Query("DELETE FROM sync_queue WHERE landlordId = :landlordId")
    suspend fun clearSyncQueue(landlordId: String)
}

@Dao
interface ReminderDao {
    @Query("SELECT * FROM tenancy_reminders WHERE landlordId = :landlordId ORDER BY dueDate DESC, updatedAt DESC")
    fun observeReminders(landlordId: String): Flow<List<TenancyReminderEntity>>

    @Query("SELECT * FROM tenancy_reminders WHERE landlordId = :landlordId")
    suspend fun getReminders(landlordId: String): List<TenancyReminderEntity>

    @Query("SELECT * FROM tenancy_reminders WHERE landlordId = :landlordId AND tenancyId = :tenancyId")
    suspend fun getRemindersForTenancy(landlordId: String, tenancyId: String): List<TenancyReminderEntity>

    @Query("SELECT * FROM tenancy_reminders WHERE landlordId = :landlordId AND reminderId = :reminderId LIMIT 1")
    suspend fun getReminder(landlordId: String, reminderId: String): TenancyReminderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReminder(reminder: TenancyReminderEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReminders(reminders: List<TenancyReminderEntity>)

    @Query("DELETE FROM tenancy_reminders WHERE landlordId = :landlordId AND reminderId = :reminderId")
    suspend fun deleteReminder(landlordId: String, reminderId: String)

    @Query("DELETE FROM tenancy_reminders WHERE landlordId = :landlordId AND tenancyId = :tenancyId")
    suspend fun deleteRemindersForTenancy(landlordId: String, tenancyId: String)

    @Query("DELETE FROM tenancy_reminders WHERE landlordId = :landlordId")
    suspend fun clearReminders(landlordId: String)
}

