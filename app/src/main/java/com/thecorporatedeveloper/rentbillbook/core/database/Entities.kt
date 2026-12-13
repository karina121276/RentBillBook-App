package com.thecorporatedeveloper.rentbillbook.core.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "landlords")
data class LandlordEntity(
    @PrimaryKey val landlordId: String,
    val fullName: String,
    val email: String,
    val phone: String? = null,
    val profilePhotoPath: String? = null,
    val preferredLanguage: String = "en",
    val createdAt: Long,
    val updatedAt: Long,
    val accountStatus: String = "ACTIVE",
    val paymentOwnerName: String? = null,
    val paymentUpiId: String? = null,
    val paymentInstructions: String? = null,
    val paymentQrImagePath: String? = null,
    val paymentQrFileName: String? = null,
    val paymentQrMimeType: String? = null,
    val paymentQrFileSize: Long? = null,
    val paymentQrSha256: String? = null
)

@Entity(
    tableName = "user_devices",
    indices = [Index("landlordId")]
)
data class UserDeviceEntity(
    @PrimaryKey val deviceId: String,
    val landlordId: String,
    val deviceName: String,
    val platform: String = "ANDROID",
    val registeredAt: Long,
    val lastActiveAt: Long,
    val lastSuccessfulSyncAt: Long,
    val status: String = "ACTIVE"
)

@Entity(
    tableName = "properties",
    indices = [Index("landlordId")]
)
data class PropertyEntity(
    @PrimaryKey val propertyId: String,
    val landlordId: String,
    val propertyName: String,
    val address: String,
    val propertyType: String,
    val totalUnits: Int,
    val floorCount: Int? = null,
    val photoPath: String? = null,
    val notes: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val isActive: Boolean = true,
    val defaultElectricityRatePaise: Long = 0L
)

@Entity(
    tableName = "units",
    indices = [Index("landlordId"), Index("propertyId")]
)
data class UnitEntity(
    @PrimaryKey val unitId: String,
    val landlordId: String,
    val propertyId: String,
    val unitName: String,
    val unitType: String, // ROOM, FLAT, SHOP, OFFICE
    val floor: String? = null,
    val monthlyRentPaise: Long,
    val electricityRatePaise: Long,
    val meterApplicable: Boolean = true,
    val meterNumber: String? = null,
    val occupancyStatus: String = "VACANT", // VACANT, OCCUPIED
    val notes: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val isActive: Boolean = true
)

@Entity(
    tableName = "tenants",
    indices = [Index("landlordId")]
)
data class TenantEntity(
    @PrimaryKey val tenantId: String,
    val landlordId: String,
    val fullName: String,
    val mobileNumber: String,
    val tenantType: String = "INDIVIDUAL", // INDIVIDUAL, FAMILY, BACHELORS, OFFICIALS, BUSINESS
    val memberCount: Int = 1,
    val profilePhotoPath: String? = null,
    val notes: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val isActive: Boolean = true
)

@Entity(
    tableName = "tenancies",
    indices = [Index("landlordId"), Index("propertyId"), Index("unitId"), Index("tenantId")]
)
data class TenancyEntity(
    @PrimaryKey val tenancyId: String,
    val landlordId: String,
    val propertyId: String,
    val unitId: String,
    val tenantId: String,
    val moveInDate: String, // YYYY-MM-DD
    val moveOutDate: String? = null,
    val monthlyRentPaise: Long,
    val electricityRatePaise: Long,
    val initialMeterReading: Long,
    val initialReadingDocumentId: String? = null,
    val depositAmountPaise: Long,
    val depositReceivedDate: String? = null,
    val depositStatus: String = if (depositAmountPaise > 0L) "PAID" else "UNPAID", // PAID, UNPAID
    val tenancyStatus: String = "ACTIVE", // ACTIVE, MOVED_OUT
    val notes: String? = null,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(
    tableName = "meters",
    indices = [Index("landlordId"), Index("unitId")]
)
data class MeterEntity(
    @PrimaryKey val meterId: String,
    val landlordId: String,
    val unitId: String,
    val meterNumber: String,
    val isActive: Boolean = true,
    val createdAt: Long
)

@Entity(
    tableName = "rate_history",
    indices = [Index("landlordId"), Index("propertyId"), Index("unitId")]
)
data class RateHistoryEntity(
    @PrimaryKey val rateId: String,
    val landlordId: String,
    val propertyId: String,
    val unitId: String? = null,
    val rateType: String, // PROPERTY_DEFAULT, UNIT_SPECIFIC
    val amountPaise: Long,
    val effectiveFrom: String, // YYYY-MM-DD
    val effectiveTo: String? = null,
    val createdAt: Long
)

@Entity(
    tableName = "meter_readings",
    indices = [Index("landlordId"), Index("propertyId"), Index("unitId"), Index("tenancyId")]
)
data class MeterReadingEntity(
    @PrimaryKey val readingId: String,
    val landlordId: String,
    val propertyId: String,
    val unitId: String,
    val tenancyId: String,
    val previousReading: Long,
    val currentReading: Long,
    val unitsConsumed: Long,
    val ratePaise: Long,
    val electricityAmountPaise: Long,
    val readingDate: String, // YYYY-MM-DD
    val photoDocumentId: String? = null,
    val billId: String? = null,
    val createdAt: Long,
    val correctionStatus: String = "NORMAL", // NORMAL, METER_RESET, CORRECTED
    val billingPeriodStart: String? = null, // YYYY-MM-DD
    val billingPeriodEnd: String? = null // YYYY-MM-DD
)

@Entity(
    tableName = "bills",
    indices = [
        Index("landlordId"),
        Index("propertyId"),
        Index("unitId"),
        Index("tenantId"),
        Index("tenancyId"),
        Index(value = ["landlordId", "tenancyId", "billingPeriodStart", "billingPeriodEnd"], unique = true)
    ]
)
data class BillEntity(
    @PrimaryKey val billId: String,
    val landlordId: String,
    val billNumber: String,
    val propertyId: String,
    val unitId: String,
    val tenantId: String,
    val tenancyId: String,
    val billingPeriodStart: String, // YYYY-MM-DD
    val billingPeriodEnd: String, // YYYY-MM-DD
    val billDate: String, // YYYY-MM-DD
    val rentAmountPaise: Long,
    val electricityAmountPaise: Long,
    val previousOutstandingPaise: Long,
    val totalCurrentChargesPaise: Long,
    val totalPayablePaise: Long,
    val totalPaidPaise: Long,
    val remainingAmountPaise: Long,
    val status: String = "NOT_PAID", // NOT_PAID, PARTIALLY_PAID, PAID
    val calculationSnapshot: String? = null,
    val correctionVersion: Int = 1,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(
    tableName = "bill_line_items",
    indices = [Index("landlordId"), Index("billId")]
)
data class BillLineItemEntity(
    @PrimaryKey val lineItemId: String,
    val landlordId: String,
    val billId: String,
    val itemType: String, // RENT, ELECTRICITY, PREVIOUS_OUTSTANDING, ADJUSTMENT
    val description: String,
    val quantity: Long,
    val unitRatePaise: Long,
    val amountPaise: Long,
    val referenceId: String? = null
)

@Entity(
    tableName = "payments",
    indices = [
        Index("landlordId"),
        Index("tenantId"),
        Index("unitId"),
        Index("billId"),
        Index(value = ["landlordId", "idempotencyKey"], unique = true)
    ]
)
data class PaymentEntity(
    @PrimaryKey val paymentId: String,
    val landlordId: String,
    val paymentNumber: String,
    val tenantId: String,
    val unitId: String,
    val billId: String,
    val amountPaise: Long,
    val paymentMethod: String, // CASH, UPI, BANK_TRANSFER, CHEQUE, OTHER
    val paymentDate: String, // YYYY-MM-DD
    val recordedAt: String, // UTC ISO-8601
    val transactionReference: String? = null,
    val notes: String? = null,
    val proofDocumentId: String? = null,
    val syncStatus: String = "PENDING_SYNC", // SYNCED, PENDING_SYNC, SYNC_FAILED, NEEDS_ATTENTION
    val paymentStatus: String = "PENDING", // ACCEPTED, PENDING, REVERSED, REJECTED
    val receiptId: String? = null,
    val idempotencyKey: String,
    val createdAt: Long
)

@Entity(
    tableName = "payment_allocations",
    indices = [Index("landlordId"), Index("paymentId"), Index("originalBillId")]
)
data class PaymentAllocationEntity(
    @PrimaryKey val allocationId: String,
    val landlordId: String,
    val paymentId: String,
    val originalBillId: String,
    val allocatedAmountPaise: Long,
    val createdAt: Long
)

@Entity(
    tableName = "deposits",
    indices = [Index("landlordId"), Index("tenancyId"), Index("tenantId")]
)
data class DepositEntity(
    @PrimaryKey val depositId: String,
    val landlordId: String,
    val tenancyId: String,
    val tenantId: String,
    val unitId: String,
    val depositAmountPaise: Long,
    val receivedDate: String,
    val refundAmountPaise: Long = 0L,
    val refundDate: String? = null,
    val status: String = "ACTIVE", // ACTIVE, REFUNDED, PARTIALLY_REFUNDED
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(
    tableName = "documents",
    indices = [Index("landlordId"), Index("tenantId"), Index("paymentId")]
)
data class DocumentEntity(
    @PrimaryKey val documentId: String,
    val landlordId: String,
    val propertyId: String? = null,
    val unitId: String? = null,
    val tenantId: String? = null,
    val tenancyId: String? = null,
    val billId: String? = null,
    val paymentId: String? = null,
    val documentType: String, // ID_PROOF, AGREEMENT, METER_PHOTO, PAYMENT_PROOF, PROPERTY_PHOTO, OTHER
    val fileName: String,
    val storagePath: String,
    val mimeType: String,
    val fileSize: Long,
    val uploadedAt: Long,
    val uploadStatus: String = "LOCAL_ONLY" // LOCAL_ONLY, PENDING_UPLOAD, UPLOADED, FAILED
)

@Entity(
    tableName = "receipts",
    indices = [Index("landlordId"), Index("paymentId"), Index("billId")]
)
data class ReceiptEntity(
    @PrimaryKey val receiptId: String,
    val landlordId: String,
    val receiptNumber: String,
    val paymentId: String,
    val tenantId: String,
    val billId: String,
    val amountPaise: Long,
    val receiptDate: String,
    val pdfStoragePath: String? = null,
    val status: String = "PROVISIONAL" // PROVISIONAL, ISSUED, VOIDED
)

@Entity(
    tableName = "notifications",
    indices = [Index("landlordId"), Index("notificationType"), Index("isRead")]
)
data class NotificationEntity(
    @PrimaryKey val notificationId: String,
    val landlordId: String,
    val title: String,
    val message: String,
    val notificationType: String, // PAYMENT_RECEIVED, READING_REMINDER, BILL_REMINDER, PENDING_PAYMENT_REMINDER
    val relatedEntityId: String? = null,
    val isRead: Boolean = false,
    val createdAt: Long,
    val relatedEntityType: String? = null, // PAYMENT, TENANCY_REMINDER, BILL, UNIT
    val propertyId: String? = null,
    val unitId: String? = null,
    val tenantId: String? = null,
    val tenancyId: String? = null,
    val billId: String? = null,
    val paymentId: String? = null,
    val billingPeriod: String? = null,
    val isResolved: Boolean = false
)

@Entity(
    tableName = "audit_logs",
    indices = [Index("landlordId"), Index("entityId")]
)
data class AuditLogEntity(
    @PrimaryKey val auditId: String,
    val landlordId: String,
    val entityType: String,
    val entityId: String,
    val actionType: String,
    val previousValues: String? = null,
    val newValues: String? = null,
    val performedBy: String,
    val deviceId: String,
    val createdAt: Long
)

@Entity(
    tableName = "sync_queue",
    indices = [Index("landlordId"), Index("syncStatus")]
)
data class SyncQueueEntity(
    @PrimaryKey val operationId: String,
    val landlordId: String,
    val entityType: String,
    val entityId: String,
    val operationType: String, // CREATE, UPDATE, DELETE
    val payload: String,
    val createdAt: Long,
    val retryCount: Int = 0,
    val syncStatus: String = "PENDING_SYNC", // PENDING_SYNC, SYNCED, SYNC_FAILED, NEEDS_ATTENTION
    val lastError: String? = null
)

@Entity(
    tableName = "tenancy_reminders",
    indices = [Index("landlordId"), Index("tenancyId"), Index("stage")]
)
data class TenancyReminderEntity(
    @PrimaryKey val reminderId: String, // Deterministic: rem_<tenancyId>_<cycleKey>
    val landlordId: String,
    val tenancyId: String,
    val propertyId: String,
    val unitId: String,
    val tenantId: String,
    val cycleKey: String, // YYYY-MM of the due anniversary date (e.g. 2026-09)
    val billingPeriodStart: String, // YYYY-MM-DD (e.g. 2026-08-12)
    val billingPeriodEnd: String, // YYYY-MM-DD (e.g. 2026-09-11)
    val dueDate: String, // YYYY-MM-DD anniversary date (e.g. 2026-09-12)
    val stage: String, // READING_PENDING, BILL_PENDING, COMPLETED, CANCELLED
    val readingCompleted: Boolean = false,
    val billCompleted: Boolean = false,
    val readingId: String? = null,
    val billId: String? = null,
    val lastNotifiedSlotKey: String? = null, // e.g. 2026-09-12_11 or 2026-09-12_17
    val lastNotifiedDate: String? = null, // YYYY-MM-DD
    val dailySentCount: Int = 0, // 0, 1, or 2
    val lastNotifiedDeviceId: String? = null,
    val createdAt: Long,
    val updatedAt: Long
)

