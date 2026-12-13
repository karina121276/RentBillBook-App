package com.thecorporatedeveloper.rentbillbook.domain.model

import com.thecorporatedeveloper.rentbillbook.core.database.BillEntity
import com.thecorporatedeveloper.rentbillbook.core.database.MeterReadingEntity
import com.thecorporatedeveloper.rentbillbook.core.database.PaymentEntity
import com.thecorporatedeveloper.rentbillbook.core.database.PropertyEntity
import com.thecorporatedeveloper.rentbillbook.core.database.TenancyEntity
import com.thecorporatedeveloper.rentbillbook.core.database.TenantEntity
import com.thecorporatedeveloper.rentbillbook.core.database.UnitEntity

enum class UnitType(val label: String) {
    ROOM("Room"),
    FLAT("Flat"),
    SHOP("Shop"),
    OFFICE("Office");

    companion object {
        fun fromString(raw: String?): UnitType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ROOM
    }
}

enum class TenantType(val label: String) {
    INDIVIDUAL("Individual"),
    FAMILY("Family"),
    BACHELORS("Bachelors"),
    OFFICIALS("Officials"),
    BUSINESS("Business");

    companion object {
        fun fromString(raw: String?): TenantType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: INDIVIDUAL
    }
}

enum class DepositStatus(val label: String) {
    PAID("Paid"),
    UNPAID("Unpaid");

    companion object {
        fun fromString(raw: String?, amountPaise: Long = 0L): DepositStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
                ?: if (amountPaise > 0L) PAID else UNPAID
    }
}

data class BillingPeriod(
    val cycleIndex: Int,
    val startDate: String, // YYYY-MM-DD
    val endAnniversaryDate: String, // YYYY-MM-DD (inclusive end displayed, e.g. 15 Aug)
    val billingPeriodEnd: String, // YYYY-MM-DD (endAnniversaryDate - 1, stored on BillEntity)
    val yearMonth: String, // YYYY-MM of startDate
    val displayLabel: String, // e.g., "15 Jul – 15 Aug 2026"
    val hasExistingReading: Boolean = false,
    val existingReadingId: String? = null,
    val existingBillId: String? = null,
    val isMovedOutCycle: Boolean = false
)

enum class PaymentMethod(val label: String) {
    UPI("UPI"),
    CASH("Cash"),
    BANK_TRANSFER("Bank Transfer"),
    CHEQUE("Cheque"),
    OTHER("Other");

    companion object {
        fun fromString(raw: String?): PaymentMethod =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: UPI
    }
}

enum class SyncStateLabel {
    SYNCED,
    PENDING_SYNC,
    SYNC_PAUSED,
    SYNC_FAILED,
    NEEDS_ATTENTION
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class DashboardSummary(
    val totalProperties: Int = 0,
    val totalUnits: Int = 0,
    val occupiedUnits: Int = 0,
    val vacantUnits: Int = 0,
    val collectedThisMonthPaise: Long = 0L,
    val totalOutstandingPaise: Long = 0L,
    val unreadNotifications: Int = 0
)

data class SyncSummary(
    val state: SyncStateLabel = SyncStateLabel.SYNCED,
    val autoSyncEnabled: Boolean = true,
    val pendingCount: Int = 0,
    val failedCount: Int = 0,
    val attentionCount: Int = 0,
    val lastSyncEpochMs: Long = 0L,
    val lastError: String? = null
)

enum class BulkEligibilityStatus {
    ELIGIBLE,
    ALREADY_GENERATED,
    MISSING_READING,
    VACANT_OR_INELIGIBLE
}

data class BulkUnitPreview(
    val unit: UnitEntity,
    val tenant: TenantEntity?,
    val tenancy: TenancyEntity?,
    val reading: MeterReadingEntity?,
    val status: BulkEligibilityStatus,
    val reason: String,
    val estimatedTotalPaise: Long = 0L,
    val periodLabel: String? = null,
    val periodStart: String? = null,
    val periodEnd: String? = null,
    val cycleYearMonth: String? = null
)

data class BulkBillPreview(
    val propertyId: String,
    val yearMonth: String,
    val totalUnits: Int,
    val occupiedUnits: Int,
    val alreadyGeneratedCount: Int,
    val missingReadingCount: Int,
    val excludedCount: Int,
    val billsToGenerateCount: Int,
    val items: List<BulkUnitPreview>
)

data class BulkGenerationSummary(
    val createdBills: List<BillEntity>,
    val skippedUnits: List<Pair<String, String>>,
    val failedUnits: List<Pair<String, String>>
)

data class MonthlyCollectionReport(
    val yearMonth: String,
    val rentCollectedPaise: Long,
    val electricityCollectedPaise: Long,
    val totalCollectedPaise: Long,
    val outstandingPaise: Long,
    val totalUnits: Int,
    val occupiedUnits: Int,
    val paymentMethodBreakdown: Map<String, Long>
)

data class YearlyMonthBucket(
    val monthIndex: Int, // 1..12
    val monthLabel: String,
    val rentPaise: Long,
    val electricityPaise: Long
) {
    val totalPaise: Long get() = rentPaise + electricityPaise
}

data class YearlyCollectionReport(
    val year: Int,
    val buckets: List<YearlyMonthBucket>,
    val totalRentPaise: Long,
    val totalElectricityPaise: Long,
    val totalCollectionPaise: Long,
    val totalUnits: Int,
    val avgOccupiedUnits: Int
)

data class TenantReportRow(
    val tenantId: String,
    val tenantName: String,
    val unitLabel: String,
    val collectedPaise: Long,
    val outstandingPaise: Long,
    val paymentCount: Int
)

data class UnitReportRow(
    val unitId: String,
    val unitName: String,
    val propertyName: String,
    val occupancyStatus: String,
    val collectedPaise: Long,
    val outstandingPaise: Long
)

enum class FinancialReportTab(val label: String) {
    MONTHLY("Monthly"),
    YEARLY("Yearly"),
    TENANT_WISE("Tenant-wise"),
    UNIT_WISE("Unit-wise")
}

data class FinancialReportSummary(
    val reportType: FinancialReportTab,
    val periodOrSubjectLabel: String,
    val fileTag: String,
    val totalCollectionPaise: Long,
    val totalBilledPaise: Long,
    val totalPendingPaise: Long,
    val collectedPercent: Double,
    val pendingPercent: Double,
    val billCount: Int,
    val paymentCount: Int
)

// --- V2 DOMAIN MODELS ---

data class BulkUnitPreviewRow(
    val unitName: String,
    val unitType: String,
    val monthlyRentPaise: Long,
    val electricityRatePaise: Long,
    val isDuplicate: Boolean = false,
    val selected: Boolean = !isDuplicate
)

data class BulkUnitCreationResult(
    val createdUnits: List<UnitEntity>,
    val skippedDuplicates: List<String>
) {
    val createdCount: Int
        get() = createdUnits.size
}

data class CustomPeriodRentBreakdown(
    val fullMonths: Int,
    val extraDays: Int,
    val daysInPartialMonth: Int,
    val rentAmountPaise: Long,
    val summaryLabel: String
) {
    val computedRentPaise: Long
        get() = rentAmountPaise
    val durationLabel: String
        get() = summaryLabel
}

data class MonthlySplitReadingEntry(
    val periodStart: String,
    val periodEnd: String,
    val previousReading: Long,
    val currentReading: Long,
    val readingDate: String
)

data class TenancyImpactSummary(
    val tenancy: TenancyEntity,
    val tenant: TenantEntity?,
    val property: PropertyEntity?,
    val unit: UnitEntity?,
    val readingCount: Int,
    val billCount: Int,
    val paymentCount: Int,
    val depositCount: Int,
    val totalPaidPaise: Long,
    val outstandingPaise: Long
) {
    val hasFinancialHistory: Boolean
        get() = billCount > 0 || paymentCount > 0 || readingCount > 0 || depositCount > 0
    val tenantName: String
        get() = tenant?.fullName ?: "Unknown Tenant"
    val propertyName: String
        get() = property?.propertyName ?: "Unknown Property"
    val unitName: String
        get() = unit?.unitName ?: "Unknown Room"
    val moveInDate: String
        get() = tenancy.moveInDate
    val monthlyRentPaise: Long
        get() = tenancy.monthlyRentPaise
    val activePaymentCount: Int
        get() = paymentCount
}

data class EntityDeleteImpact(
    val entityName: String,
    val activeTenanciesCount: Int = 0,
    val totalTenanciesCount: Int = activeTenanciesCount,
    val unitCount: Int = 0,
    val billCount: Int = 0,
    val paymentCount: Int = 0,
    val allocationCount: Int = 0,
    val readingCount: Int = 0,
    val depositCount: Int = 0,
    val documentCount: Int = 0,
    val canPermanentlyDelete: Boolean = true,
    val canArchive: Boolean = false,
    val blockReason: String? = null
) {
    val hasActiveTenancy: Boolean
        get() = activeTenanciesCount > 0
    val shouldArchiveInsteadOfDelete: Boolean
        get() = false
    val tenancyCount: Int
        get() = maxOf(totalTenanciesCount, activeTenanciesCount)
    val totalLinkedRecords: Int
        get() = unitCount + tenancyCount + billCount + paymentCount + readingCount + depositCount + documentCount
}

data class LinkedPaymentWarning(
    val payment: PaymentEntity,
    val receiptNumber: String?,
    val allocatedPaise: Long
)

data class BillDeleteCheckResult(
    val canDeleteDirectly: Boolean,
    val linkedPayments: List<LinkedPaymentWarning> = emptyList()
)

// --- V1.0.3 BULK ADD TENANTS MODELS ---

data class BulkTenantRowInput(
    val rowId: String,
    val fullName: String,
    val mobileNumber: String
)

enum class BulkTenantRowError {
    NONE,
    EMPTY_NAME,
    EMPTY_MOBILE,
    INVALID_MOBILE,
    DUPLICATE_IN_BATCH,
    DUPLICATE_EXISTING
}

data class BulkTenantValidatedRow(
    val input: BulkTenantRowInput,
    val trimmedName: String,
    val normalizedPhoneKey: String,
    val formattedMobile: String,
    val error: BulkTenantRowError,
    val duplicateWithName: String? = null
) {
    val isValid: Boolean
        get() = error == BulkTenantRowError.NONE
}

data class BulkTenantCreationResult(
    val createdTenants: List<TenantEntity>,
    val rejectedRows: List<BulkTenantValidatedRow>
) {
    val createdCount: Int
        get() = createdTenants.size
    val rejectedCount: Int
        get() = rejectedRows.size
}


