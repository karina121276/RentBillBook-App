package com.thecorporatedeveloper.rentbillbook.domain.model

import com.thecorporatedeveloper.rentbillbook.core.database.BillEntity
import com.thecorporatedeveloper.rentbillbook.core.database.MeterReadingEntity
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
