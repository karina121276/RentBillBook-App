package com.thecorporatedeveloper.rentbillbook.domain.usecase

import com.thecorporatedeveloper.rentbillbook.core.common.DateUtils
import com.thecorporatedeveloper.rentbillbook.core.reminder.ReminderEngine
import com.thecorporatedeveloper.rentbillbook.core.database.BillEntity
import com.thecorporatedeveloper.rentbillbook.core.database.MeterReadingEntity
import com.thecorporatedeveloper.rentbillbook.core.database.PaymentAllocationEntity
import com.thecorporatedeveloper.rentbillbook.core.database.PaymentEntity
import com.thecorporatedeveloper.rentbillbook.core.database.PropertyEntity
import com.thecorporatedeveloper.rentbillbook.core.database.RateHistoryEntity
import com.thecorporatedeveloper.rentbillbook.core.database.TenancyEntity
import com.thecorporatedeveloper.rentbillbook.core.database.TenantEntity
import com.thecorporatedeveloper.rentbillbook.core.database.UnitEntity
import com.thecorporatedeveloper.rentbillbook.domain.model.BillingPeriod
import com.thecorporatedeveloper.rentbillbook.domain.model.BulkBillPreview
import com.thecorporatedeveloper.rentbillbook.domain.model.BulkEligibilityStatus
import com.thecorporatedeveloper.rentbillbook.domain.model.BulkUnitPreview
import com.thecorporatedeveloper.rentbillbook.domain.model.BulkUnitPreviewRow
import com.thecorporatedeveloper.rentbillbook.domain.model.CustomPeriodRentBreakdown
import com.thecorporatedeveloper.rentbillbook.domain.model.FinancialReportSummary
import com.thecorporatedeveloper.rentbillbook.domain.model.FinancialReportTab
import com.thecorporatedeveloper.rentbillbook.domain.model.MonthlyCollectionReport
import com.thecorporatedeveloper.rentbillbook.domain.model.YearlyCollectionReport
import com.thecorporatedeveloper.rentbillbook.domain.model.YearlyMonthBucket
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.roundToLong

/**
 * Pure integer-paise financial engine implementing every mandatory RentBillBook accounting rule:
 * - Zero floating-point monetary arithmetic.
 * - Deterministic month-end billing anniversary.
 * - Effective-dated electricity rate resolution (unit overrides property; historical bills untouched).
 * - Carry-forward previous outstanding WITHOUT double counting.
 * - Oldest-first payment allocation with overpayment rejection.
 * - Security deposits excluded from rent & electricity collection reports.
 */
object BillingEngine {

    data class ElectricityCalculation(
        val unitsConsumed: Long,
        val ratePaise: Long,
        val amountPaise: Long
    )

    fun calculateElectricity(
        previousReading: Long,
        currentReading: Long,
        ratePaise: Long,
        allowMeterReset: Boolean = false
    ): Result<ElectricityCalculation> {
        if (ratePaise < 0L) return Result.failure(IllegalArgumentException("Electricity rate cannot be negative."))
        if (currentReading < 0L || previousReading < 0L) {
            return Result.failure(IllegalArgumentException("Meter readings cannot be negative."))
        }
        if (currentReading < previousReading && !allowMeterReset) {
            return Result.failure(
                IllegalArgumentException(
                    "Current reading ($currentReading) cannot be lower than previous reading ($previousReading) unless Meter Reset correction is authorized."
                )
            )
        }
        val consumed = if (currentReading >= previousReading) {
            currentReading - previousReading
        } else {
            currentReading // After meter reset to 0, consumed equals new meter reading
        }
        val amount = consumed * ratePaise
        return Result.success(
            ElectricityCalculation(
                unitsConsumed = consumed,
                ratePaise = ratePaise,
                amountPaise = amount
            )
        )
    }

    /**
     * Resolves the current applicable property-level electricity rate (paise per unit) as of [asOfDateIso].
     * Respects effective-dated `PROPERTY_DEFAULT` entries in [rateHistory], falling back to
     * [PropertyEntity.defaultElectricityRatePaise].
     */
    fun resolvePropertyCurrentRatePaise(
        property: PropertyEntity?,
        rateHistory: List<RateHistoryEntity>,
        asOfDateIso: String = DateUtils.todayIso()
    ): Long {
        if (property == null) return 0L
        val propertyRate = rateHistory
            .filter {
                it.rateType == "PROPERTY_DEFAULT" &&
                    it.propertyId == property.propertyId &&
                    it.unitId == null &&
                    it.effectiveFrom <= asOfDateIso &&
                    (it.effectiveTo == null || it.effectiveTo >= asOfDateIso)
            }
            .maxWithOrNull(compareBy<RateHistoryEntity> { it.effectiveFrom }.thenBy { it.createdAt })
        return propertyRate?.amountPaise ?: property.defaultElectricityRatePaise
    }

    /**
     * Resolves the effective electricity rate (paise per unit) on [asOfDateIso] ("YYYY-MM-DD").
     * Priority:
     * 1. Most recent effective-dated rate as of [asOfDateIso] between `PROPERTY_DEFAULT` and
     *    `UNIT_SPECIFIC` (if a newer `PROPERTY_DEFAULT` update was saved after an older unit snapshot,
     *    the property rate wins as the single source of truth; an explicit newer `UNIT_SPECIFIC`
     *    override still applies for that unit).
     * 2. Explicit [propertyDefaultRatePaise] on PropertyEntity (> 0)
     * 3. Legacy [unitFallbackRatePaise]
     * Historical bills and readings always retain their own immutable rate snapshot.
     */
    fun resolveEffectiveRatePaise(
        propertyId: String,
        unitId: String,
        asOfDateIso: String,
        rateHistory: List<RateHistoryEntity>,
        unitFallbackRatePaise: Long,
        propertyDefaultRatePaise: Long = 0L
    ): Long {
        val unitRate = rateHistory
            .filter {
                it.rateType == "UNIT_SPECIFIC" &&
                    it.propertyId == propertyId &&
                    it.unitId == unitId &&
                    it.effectiveFrom <= asOfDateIso &&
                    (it.effectiveTo == null || it.effectiveTo >= asOfDateIso)
            }
            .maxWithOrNull(compareBy<RateHistoryEntity> { it.effectiveFrom }.thenBy { it.createdAt })

        val propertyRate = rateHistory
            .filter {
                it.rateType == "PROPERTY_DEFAULT" &&
                    it.propertyId == propertyId &&
                    it.unitId == null &&
                    it.effectiveFrom <= asOfDateIso &&
                    (it.effectiveTo == null || it.effectiveTo >= asOfDateIso)
            }
            .maxWithOrNull(compareBy<RateHistoryEntity> { it.effectiveFrom }.thenBy { it.createdAt })

        if (unitRate != null && propertyRate != null) {
            val propertyIsNewer = propertyRate.effectiveFrom > unitRate.effectiveFrom ||
                (propertyRate.effectiveFrom == unitRate.effectiveFrom && propertyRate.createdAt > unitRate.createdAt)
            return if (propertyIsNewer) propertyRate.amountPaise else unitRate.amountPaise
        }
        if (propertyRate != null) return propertyRate.amountPaise
        if (unitRate != null) {
            if (unitRate.amountPaise == 0L && propertyDefaultRatePaise > 0L) return propertyDefaultRatePaise
            return unitRate.amountPaise
        }

        if (propertyDefaultRatePaise > 0L) return propertyDefaultRatePaise

        return unitFallbackRatePaise
    }

    /**
     * Calculates consolidated rent in complete monthly billing cycles (no daily/pro-rata rent).
     * Examples (for ₹4,000/month):
     * - 16 Oct – 16 Nov -> 1 Billing Month = ₹4,000
     * - 5 Sep – 5 Oct   -> 1 Billing Month = ₹4,000
     * - 5 Sep – 5 Dec   -> 3 Billing Months = ₹12,000
     * - 1 Sep – 1 Dec   -> 3 Billing Months = ₹12,000
     * - 5 Sep – 4 Dec   -> 3 Billing Months = ₹12,000
     */
    fun calculateCustomPeriodRentPaise(
        monthlyRentPaise: Long,
        periodStart: String,
        periodEnd: String
    ): CustomPeriodRentBreakdown {
        val startIso = periodStart.take(10)
        val endIso = periodEnd.take(10)
        if (monthlyRentPaise <= 0L || endIso < startIso) {
            return CustomPeriodRentBreakdown(
                fullMonths = 0,
                extraDays = 0,
                daysInPartialMonth = 0,
                rentAmountPaise = 0L,
                summaryLabel = "0 Billing Months"
            )
        }
        val endExclusiveIso = DateUtils.addDays(endIso, 1)
        var completedMonths = 0
        while (completedMonths < 600) {
            val nextAnniv = DateUtils.anniversaryDate(startIso, completedMonths + 1)
            if (nextAnniv <= endExclusiveIso) {
                completedMonths++
            } else {
                break
            }
        }
        val billingMonths = maxOf(1, completedMonths)
        val totalPaise = billingMonths.toLong() * monthlyRentPaise
        val summary = if (billingMonths == 1) "1 Billing Month" else "$billingMonths Billing Months"

        return CustomPeriodRentBreakdown(
            fullMonths = billingMonths,
            extraDays = 0,
            daysInPartialMonth = 0,
            rentAmountPaise = totalPaise,
            summaryLabel = summary
        )
    }

    /**
     * Checks whether [periodStart]..[periodEnd] (inclusive) overlaps any existing bill for the same tenancy.
     */
    fun hasOverlappingBillPeriod(
        existingTenancyBills: List<BillEntity>,
        periodStart: String,
        periodEnd: String,
        excludeBillId: String? = null
    ): Boolean {
        val s = periodStart.take(10)
        val e = periodEnd.take(10)
        return existingTenancyBills.any { bill ->
            if (excludeBillId != null && bill.billId == excludeBillId) return@any false
            val bs = bill.billingPeriodStart.take(10)
            val be = bill.billingPeriodEnd.take(10)
            bs.isNotBlank() && be.isNotBlank() && s <= be && e >= bs
        }
    }

    /**
     * Generates a live preview for Bulk Unit Creation matching real landlord numbering conventions:
     * - "Room 10", start 1, count 8 -> Room 101 .. Room 108
     * - "Room 20", start 1, count 6 -> Room 201 .. Room 206
     * - "Shop 10", start 1, count 5 -> Shop 101 .. Shop 105
     * - "Flat", start 1, count 4 -> Flat 1 .. Flat 4
     */
    fun generateBulkUnitPreview(
        unitType: String,
        prefix: String,
        startingNumber: Int,
        count: Int,
        defaultMonthlyRentPaise: Long,
        propertyElectricityRatePaise: Long,
        existingUnitNames: Set<String>
    ): List<BulkUnitPreviewRow> {
        val cleanPrefix = prefix.trim()
        val safeCount = count.coerceIn(0, 200)
        if (cleanPrefix.isEmpty() || safeCount == 0) return emptyList()
        val normalizedExisting = existingUnitNames.map { it.trim().lowercase() }.toSet()
        val endsWithDigit = cleanPrefix.last().isDigit()
        val seenInBatch = HashSet<String>()

        return (0 until safeCount).map { idx ->
            val num = startingNumber + idx
            val name = if (endsWithDigit) {
                "$cleanPrefix$num"
            } else {
                "$cleanPrefix $num"
            }
            val key = name.trim().lowercase()
            val isDup = key in normalizedExisting || !seenInBatch.add(key)
            BulkUnitPreviewRow(
                unitName = name,
                unitType = unitType,
                monthlyRentPaise = maxOf(0L, defaultMonthlyRentPaise),
                electricityRatePaise = maxOf(0L, propertyElectricityRatePaise),
                isDuplicate = isDup
            )
        }
    }

    /**
     * Authoritative per-tenancy outstanding balance calculation ensuring multiple rooms occupied
     * by the same tenant NEVER share or combine financial balances.
     */
    fun computeTenancyOutstandingPaise(
        tenancyBills: List<BillEntity>,
        allocations: List<PaymentAllocationEntity>,
        activePaymentIds: Set<String>? = null
    ): Long {
        val validAllocs = if (activePaymentIds == null) {
            allocations
        } else {
            allocations.filter { it.paymentId in activePaymentIds }
        }
        return tenancyBills.sumOf { bill -> computeBillOwnRemainingPaise(bill, validAllocs) }
    }

    /**
     * Recalculates every bill's totalPaidPaise, remainingAmountPaise, and status within a single tenancy
     * using authoritative remaining PaymentAllocations (e.g. after payment reversal or bill correction).
     */
    fun recalculateTenancyBills(
        tenancyBills: List<BillEntity>,
        allocations: List<PaymentAllocationEntity>,
        nowMs: Long
    ): List<BillEntity> {
        val sortedBills = tenancyBills.sortedWith(compareBy<BillEntity> { it.billDate }.thenBy { it.createdAt })
        val allocTotals = allocations
            .groupBy { it.originalBillId }
            .mapValues { (_, list) -> list.sumOf { it.allocatedAmountPaise } }
        var runningPriorCharges = 0L
        var runningPriorRemaining = 0L
        return sortedBills.map { bill ->
            val allocated = allocTotals[bill.billId] ?: 0L
            val ownRemaining = maxOf(0L, bill.totalCurrentChargesPaise - allocated)
            val effectivePrevOutstanding = minOf(bill.previousOutstandingPaise, runningPriorCharges)
            val effectiveTotalPayable = bill.totalCurrentChargesPaise + effectivePrevOutstanding
            val effectiveRemaining = minOf(
                effectiveTotalPayable,
                ownRemaining + minOf(effectivePrevOutstanding, runningPriorRemaining)
            )
            val effectivePaid = maxOf(0L, effectiveTotalPayable - effectiveRemaining)
            val status = when {
                effectiveRemaining == 0L -> "PAID"
                effectivePaid > 0L -> "PARTIALLY_PAID"
                else -> "NOT_PAID"
            }
            runningPriorCharges += bill.totalCurrentChargesPaise
            runningPriorRemaining += ownRemaining
            bill.copy(
                previousOutstandingPaise = effectivePrevOutstanding,
                totalPayablePaise = effectiveTotalPayable,
                totalPaidPaise = effectivePaid,
                remainingAmountPaise = effectiveRemaining,
                status = status,
                updatedAt = nowMs
            )
        }
    }

    /**
     * Computes a bill's OWN remaining current-period obligation using authoritative PaymentAllocations.
     * This guarantees carried-forward previousOutstanding is NEVER counted twice!
     */
    fun computeBillOwnRemainingPaise(
        bill: BillEntity,
        allocations: List<PaymentAllocationEntity>
    ): Long {
        val allocated = allocations
            .filter { it.originalBillId == bill.billId }
            .sumOf { it.allocatedAmountPaise }
        return maxOf(0L, bill.totalCurrentChargesPaise - allocated)
    }

    /**
     * Computes total authoritative outstanding balance for a tenant across all their bills
     * without double-counting any carried-forward balance.
     */
    fun computeTenantOutstandingPaise(
        tenantBills: List<BillEntity>,
        allocations: List<PaymentAllocationEntity>
    ): Long {
        return tenantBills.sumOf { bill -> computeBillOwnRemainingPaise(bill, allocations) }
    }

    data class BillDraft(
        val billingPeriodStart: String,
        val billingPeriodEnd: String,
        val rentAmountPaise: Long,
        val electricityAmountPaise: Long,
        val previousOutstandingPaise: Long,
        val totalCurrentChargesPaise: Long,
        val totalPayablePaise: Long
    )

    fun draftBillForPeriod(
        tenancy: TenancyEntity,
        periodStart: String,
        periodEnd: String,
        electricityAmountPaise: Long,
        existingTenancyBills: List<BillEntity>,
        allocations: List<PaymentAllocationEntity>,
        rentAmountOverridePaise: Long? = null
    ): BillDraft {
        val scopedBills = existingTenancyBills.filter { it.tenancyId == tenancy.tenancyId || it.tenancyId.isBlank() }
        val previousOutstanding = computeTenantOutstandingPaise(scopedBills, allocations)
        val rentPaise = rentAmountOverridePaise ?: tenancy.monthlyRentPaise
        val currentCharges = rentPaise + electricityAmountPaise
        val totalPayable = currentCharges + previousOutstanding
        return BillDraft(
            billingPeriodStart = periodStart,
            billingPeriodEnd = periodEnd,
            rentAmountPaise = rentPaise,
            electricityAmountPaise = electricityAmountPaise,
            previousOutstandingPaise = previousOutstanding,
            totalCurrentChargesPaise = currentCharges,
            totalPayablePaise = totalPayable
        )
    }

    fun draftBill(
        tenancy: TenancyEntity,
        targetYearMonth: String,
        electricityAmountPaise: Long,
        existingTenantBills: List<BillEntity>,
        allocations: List<PaymentAllocationEntity>
    ): BillDraft {
        val (periodStart, periodEnd) = DateUtils.billingPeriodForMonth(tenancy.moveInDate, targetYearMonth)
        return draftBillForPeriod(
            tenancy = tenancy,
            periodStart = periodStart,
            periodEnd = periodEnd,
            electricityAmountPaise = electricityAmountPaise,
            existingTenancyBills = existingTenantBills,
            allocations = allocations
        )
    }

    data class AllocationPlanItem(
        val bill: BillEntity,
        val allocatedPaise: Long,
        val updatedBill: BillEntity
    )

    data class PaymentAllocationResult(
        val items: List<AllocationPlanItem>,
        val updatedBills: List<BillEntity>
    )

    /**
     * Allocates a payment amount (paise) oldest-first across the tenant's open bills.
     * Rejects payments <= 0 or payments exceeding the authoritative tenant outstanding balance.
     */
    fun allocatePaymentOldestFirst(
        paymentAmountPaise: Long,
        tenantBills: List<BillEntity>,
        existingAllocations: List<PaymentAllocationEntity>,
        nowMs: Long
    ): Result<PaymentAllocationResult> {
        if (paymentAmountPaise <= 0L) {
            return Result.failure(IllegalArgumentException("Payment amount must be greater than zero."))
        }
        val totalOutstanding = computeTenantOutstandingPaise(tenantBills, existingAllocations)
        if (totalOutstanding <= 0L) {
            return Result.failure(IllegalArgumentException("No outstanding balance remaining for this tenant."))
        }
        if (paymentAmountPaise > totalOutstanding) {
            return Result.failure(
                IllegalArgumentException(
                    "Payment exceeds outstanding balance. Maximum allowed: ${totalOutstanding / 100.0} INR."
                )
            )
        }

        val sortedBills = tenantBills.sortedWith(compareBy<BillEntity> { it.billDate }.thenBy { it.createdAt })
        var remainingToAllocate = paymentAmountPaise
        val planItems = mutableListOf<AllocationPlanItem>()
        val updatedBillsById = sortedBills.associateBy { it.billId }.toMutableMap()

        // Track cumulative allocations per bill including this new payment
        val allocTotals = existingAllocations
            .groupBy { it.originalBillId }
            .mapValues { (_, list) -> list.sumOf { it.allocatedAmountPaise } }
            .toMutableMap()

        for (bill in sortedBills) {
            if (remainingToAllocate <= 0L) break
            val alreadyAllocated = allocTotals[bill.billId] ?: 0L
            val ownRemaining = maxOf(0L, bill.totalCurrentChargesPaise - alreadyAllocated)
            if (ownRemaining <= 0L) continue

            val toAllocate = minOf(remainingToAllocate, ownRemaining)
            remainingToAllocate -= toAllocate
            val newAllocated = alreadyAllocated + toAllocate
            allocTotals[bill.billId] = newAllocated

            planItems.add(
                AllocationPlanItem(
                    bill = bill,
                    allocatedPaise = toAllocate,
                    updatedBill = bill
                )
            )
        }

        // Reconcile every bill's display remainingAmountPaise, totalPaidPaise, and status
        // ensuring firestore.rules invariants: totalPaid <= totalPayable && remaining == totalPayable - totalPaid
        var runningPriorRemaining = 0L
        val finalUpdatedBills = mutableListOf<BillEntity>()
        for (bill in sortedBills) {
            val allocated = allocTotals[bill.billId] ?: 0L
            val ownRemaining = maxOf(0L, bill.totalCurrentChargesPaise - allocated)
            val effectiveBillRemaining = minOf(bill.totalPayablePaise, ownRemaining + minOf(bill.previousOutstandingPaise, runningPriorRemaining))
            val effectivePaid = bill.totalPayablePaise - effectiveBillRemaining
            val status = when {
                effectiveBillRemaining == 0L -> "PAID"
                effectivePaid > 0L -> "PARTIALLY_PAID"
                else -> "NOT_PAID"
            }
            val updated = bill.copy(
                totalPaidPaise = effectivePaid,
                remainingAmountPaise = effectiveBillRemaining,
                status = status,
                updatedAt = nowMs
            )
            updatedBillsById[bill.billId] = updated
            finalUpdatedBills.add(updated)
            runningPriorRemaining += ownRemaining
        }

        val reconciledPlan = planItems.map { item ->
            item.copy(updatedBill = updatedBillsById[item.bill.billId] ?: item.bill)
        }

        return Result.success(
            PaymentAllocationResult(
                items = reconciledPlan,
                updatedBills = finalUpdatedBills
            )
        )
    }

    /**
     * Builds the preview for Bulk Bill Generation (Screen 23), identifying eligible units,
     * already generated bills, missing readings, and vacant/excluded units.
     */
    fun buildBulkBillPreview(
        propertyId: String,
        yearMonth: String,
        units: List<UnitEntity>,
        tenants: Map<String, TenantEntity>,
        tenancies: List<TenancyEntity>,
        readings: List<MeterReadingEntity>,
        bills: List<BillEntity>,
        allocations: List<PaymentAllocationEntity>
    ): BulkBillPreview {
        val propertyUnits = units.filter { it.propertyId == propertyId }
        val activeTenanciesByUnit = tenancies
            .filter { it.propertyId == propertyId && it.tenancyStatus == "ACTIVE" }
            .associateBy { it.unitId }

        val items = propertyUnits.map { unit ->
            val tenancy = activeTenanciesByUnit[unit.unitId]
            val tenant = tenancy?.let { tenants[it.tenantId] }
            if (tenancy == null || tenant == null) {
                BulkUnitPreview(
                    unit = unit,
                    tenant = null,
                    tenancy = null,
                    reading = null,
                    status = BulkEligibilityStatus.VACANT_OR_INELIGIBLE,
                    reason = "Unit is vacant"
                )
            } else {
                val (periodStart, periodEnd) = DateUtils.billingPeriodForMonth(tenancy.moveInDate, yearMonth)
                val existingBill = bills.firstOrNull {
                    it.tenancyId == tenancy.tenancyId &&
                        it.billingPeriodStart == periodStart &&
                        it.billingPeriodEnd == periodEnd
                }
                if (existingBill != null) {
                    BulkUnitPreview(
                        unit = unit,
                        tenant = tenant,
                        tenancy = tenancy,
                        reading = null,
                        status = BulkEligibilityStatus.ALREADY_GENERATED,
                        reason = "Bill ${existingBill.billNumber} already generated",
                        estimatedTotalPaise = existingBill.totalPayablePaise
                    )
                } else {
                    val monthReading = ReminderEngine.findReadingForBillingCycle(
                        tenancy = tenancy,
                        yearMonth = yearMonth,
                        readings = readings,
                        onlyUnbilled = true
                    )
                    if (unit.meterApplicable && monthReading == null) {
                        BulkUnitPreview(
                            unit = unit,
                            tenant = tenant,
                            tenancy = tenancy,
                            reading = null,
                            status = BulkEligibilityStatus.MISSING_READING,
                            reason = "Electricity meter reading missing for ${DateUtils.formatMonthLabel(yearMonth)}"
                        )
                    } else {
                        val elecPaise = monthReading?.electricityAmountPaise ?: 0L
                        val tenancyBills = bills.filter { it.tenancyId == tenancy.tenancyId }
                        val draft = draftBill(tenancy, yearMonth, elecPaise, tenancyBills, allocations)
                        BulkUnitPreview(
                            unit = unit,
                            tenant = tenant,
                            tenancy = tenancy,
                            reading = monthReading,
                            status = BulkEligibilityStatus.ELIGIBLE,
                            reason = "Ready to generate",
                            estimatedTotalPaise = draft.totalPayablePaise
                        )
                    }
                }
            }
        }

        return BulkBillPreview(
            propertyId = propertyId,
            yearMonth = yearMonth,
            totalUnits = propertyUnits.size,
            occupiedUnits = activeTenanciesByUnit.size,
            alreadyGeneratedCount = items.count { it.status == BulkEligibilityStatus.ALREADY_GENERATED },
            missingReadingCount = items.count { it.status == BulkEligibilityStatus.MISSING_READING },
            excludedCount = items.count { it.status == BulkEligibilityStatus.VACANT_OR_INELIGIBLE },
            billsToGenerateCount = items.count { it.status == BulkEligibilityStatus.ELIGIBLE },
            items = items
        )
    }

    /**
     * Returns all completed monthly anniversary-to-anniversary billing periods for [tenancy]
     * as of [cutoffDateIso], enriched with existing reading and bill linkage, plus any
     * preserved historical bills when [tenancy] is MOVED_OUT.
     */
    fun eligiblePeriodsForTenancy(
        tenancy: TenancyEntity,
        bills: List<BillEntity>,
        readings: List<MeterReadingEntity>,
        cutoffDateIso: String = DateUtils.todayIso()
    ): List<BillingPeriod> {
        val moveOutBound = if (tenancy.tenancyStatus == "MOVED_OUT") tenancy.moveOutDate else null
        val generated = DateUtils.generateEligibleBillingPeriods(
            moveInIso = tenancy.moveInDate,
            cutoffDateIso = cutoffDateIso,
            moveOutIso = moveOutBound
        ).toMutableList()

        val tenancyBills = bills.filter { it.tenancyId == tenancy.tenancyId }
        val knownKeys = generated.map { it.startDate to it.billingPeriodEnd }.toMutableSet()

        // Preserve any historical bills (e.g., partial move-out bill) for moved-out tenancies
        if (tenancy.tenancyStatus == "MOVED_OUT") {
            tenancyBills.sortedBy { it.billingPeriodStart }.forEach { b ->
                val key = b.billingPeriodStart to b.billingPeriodEnd
                if (key !in knownKeys && b.billingPeriodStart >= tenancy.moveInDate) {
                    knownKeys.add(key)
                    val endAnniv = DateUtils.addDays(b.billingPeriodEnd, 1)
                    generated.add(
                        BillingPeriod(
                            cycleIndex = generated.size + 1,
                            startDate = b.billingPeriodStart,
                            endAnniversaryDate = endAnniv,
                            billingPeriodEnd = b.billingPeriodEnd,
                            yearMonth = b.billingPeriodStart.take(7),
                            displayLabel = DateUtils.formatBillingPeriodLabel(b.billingPeriodStart, endAnniv),
                            isMovedOutCycle = true
                        )
                    )
                }
            }
        }

        return generated
            .sortedBy { it.startDate }
            .map { period ->
                val bill = tenancyBills.firstOrNull {
                    it.billingPeriodStart == period.startDate && it.billingPeriodEnd == period.billingPeriodEnd
                }
                val reading = if (bill != null) {
                    readings.firstOrNull { it.billId == bill.billId }
                        ?: ReminderEngine.findReadingForBillingPeriod(
                            tenancy = tenancy,
                            periodStart = period.startDate,
                            periodEnd = period.billingPeriodEnd,
                            readings = readings,
                            onlyUnbilled = false
                        )
                } else {
                    ReminderEngine.findReadingForBillingPeriod(
                        tenancy = tenancy,
                        periodStart = period.startDate,
                        periodEnd = period.billingPeriodEnd,
                        readings = readings,
                        onlyUnbilled = true
                    )
                }
                val duplicateCheckReading = reading ?: ReminderEngine.findDuplicateReadingForPeriod(
                    tenancy = tenancy,
                    periodStart = period.startDate,
                    periodEnd = period.billingPeriodEnd,
                    existingReadings = readings
                )
                period.copy(
                    hasExistingReading = duplicateCheckReading != null,
                    existingReadingId = duplicateCheckReading?.readingId,
                    existingBillId = bill?.billId
                )
            }
    }

    /**
     * Builds the preview for Bulk Bill Generation calculating each occupied unit & tenancy's
     * own move-in-date anniversary billing period independently as of [cutoffDateIso].
     */
    fun buildBulkBillPreviewForEligiblePeriods(
        propertyId: String,
        units: List<UnitEntity>,
        tenants: Map<String, TenantEntity>,
        tenancies: List<TenancyEntity>,
        readings: List<MeterReadingEntity>,
        bills: List<BillEntity>,
        allocations: List<PaymentAllocationEntity>,
        cutoffDateIso: String = DateUtils.todayIso()
    ): BulkBillPreview {
        val propertyUnits = units.filter { it.propertyId == propertyId }
        val activeTenanciesByUnit = tenancies
            .filter { it.propertyId == propertyId && it.tenancyStatus == "ACTIVE" }
            .associateBy { it.unitId }

        val items = propertyUnits.map { unit ->
            val tenancy = activeTenanciesByUnit[unit.unitId]
            val tenant = tenancy?.let { tenants[it.tenantId] }
            if (tenancy == null || tenant == null) {
                BulkUnitPreview(
                    unit = unit,
                    tenant = null,
                    tenancy = null,
                    reading = null,
                    status = BulkEligibilityStatus.VACANT_OR_INELIGIBLE,
                    reason = "Unit is vacant"
                )
            } else {
                val periods = eligiblePeriodsForTenancy(tenancy, bills, readings, cutoffDateIso)
                if (periods.isEmpty()) {
                    val nextAnniv = DateUtils.anniversaryDate(tenancy.moveInDate, 1)
                    BulkUnitPreview(
                        unit = unit,
                        tenant = tenant,
                        tenancy = tenancy,
                        reading = null,
                        status = BulkEligibilityStatus.VACANT_OR_INELIGIBLE,
                        reason = "No completed billing period yet (first period ends ${DateUtils.formatDisplayDate(nextAnniv)})"
                    )
                } else {
                    val nextUnbilled = periods.firstOrNull { it.existingBillId == null }
                    if (nextUnbilled == null) {
                        val latest = periods.last()
                        val latestBill = bills.firstOrNull { it.billId == latest.existingBillId }
                        BulkUnitPreview(
                            unit = unit,
                            tenant = tenant,
                            tenancy = tenancy,
                            reading = null,
                            status = BulkEligibilityStatus.ALREADY_GENERATED,
                            reason = "All completed periods billed (latest: ${latest.displayLabel})",
                            estimatedTotalPaise = latestBill?.totalPayablePaise ?: 0L,
                            periodLabel = latest.displayLabel,
                            periodStart = latest.startDate,
                            periodEnd = latest.billingPeriodEnd,
                            cycleYearMonth = latest.yearMonth
                        )
                    } else {
                        val periodReading = ReminderEngine.findReadingForBillingPeriod(
                            tenancy = tenancy,
                            periodStart = nextUnbilled.startDate,
                            periodEnd = nextUnbilled.billingPeriodEnd,
                            readings = readings,
                            onlyUnbilled = true
                        )
                        if (unit.meterApplicable && periodReading == null) {
                            BulkUnitPreview(
                                unit = unit,
                                tenant = tenant,
                                tenancy = tenancy,
                                reading = null,
                                status = BulkEligibilityStatus.MISSING_READING,
                                reason = "Reading missing for ${nextUnbilled.displayLabel}",
                                periodLabel = nextUnbilled.displayLabel,
                                periodStart = nextUnbilled.startDate,
                                periodEnd = nextUnbilled.billingPeriodEnd,
                                cycleYearMonth = nextUnbilled.yearMonth
                            )
                        } else {
                            val elecPaise = periodReading?.electricityAmountPaise ?: 0L
                            val tenancyBills = bills.filter { it.tenancyId == tenancy.tenancyId }
                            val draft = draftBillForPeriod(
                                tenancy = tenancy,
                                periodStart = nextUnbilled.startDate,
                                periodEnd = nextUnbilled.billingPeriodEnd,
                                electricityAmountPaise = elecPaise,
                                existingTenancyBills = tenancyBills,
                                allocations = allocations
                            )
                            BulkUnitPreview(
                                unit = unit,
                                tenant = tenant,
                                tenancy = tenancy,
                                reading = periodReading,
                                status = BulkEligibilityStatus.ELIGIBLE,
                                reason = "Period: ${nextUnbilled.displayLabel}",
                                estimatedTotalPaise = draft.totalPayablePaise,
                                periodLabel = nextUnbilled.displayLabel,
                                periodStart = nextUnbilled.startDate,
                                periodEnd = nextUnbilled.billingPeriodEnd,
                                cycleYearMonth = nextUnbilled.yearMonth
                            )
                        }
                    }
                }
            }
        }

        return BulkBillPreview(
            propertyId = propertyId,
            yearMonth = cutoffDateIso.take(7),
            totalUnits = propertyUnits.size,
            occupiedUnits = activeTenanciesByUnit.size,
            alreadyGeneratedCount = items.count { it.status == BulkEligibilityStatus.ALREADY_GENERATED },
            missingReadingCount = items.count { it.status == BulkEligibilityStatus.MISSING_READING },
            excludedCount = items.count { it.status == BulkEligibilityStatus.VACANT_OR_INELIGIBLE },
            billsToGenerateCount = items.count { it.status == BulkEligibilityStatus.ELIGIBLE },
            items = items
        )
    }

    /**
     * Splits an allocated payment amount cleanly into Rent and Electricity components based on the original bill's
     * own charges (electricity first or proportional, capped to original bill's charges; NEVER includes deposits).
     */
    fun splitPaymentIntoRentAndElectricity(
        payments: List<PaymentEntity>,
        allocations: List<PaymentAllocationEntity>,
        billsById: Map<String, BillEntity>
    ): Pair<Long, Long> {
        val validPaymentIds = payments
            .filter { it.paymentStatus == "ACCEPTED" || it.paymentStatus == "PENDING" }
            .map { it.paymentId }
            .toSet()

        var totalRent = 0L
        var totalElectricity = 0L

        val allocsForPayments = allocations.filter { it.paymentId in validPaymentIds }
        for (alloc in allocsForPayments) {
            val bill = billsById[alloc.originalBillId] ?: continue
            val currentTotal = bill.totalCurrentChargesPaise
            if (currentTotal <= 0L) continue
            val elecShare = if (bill.electricityAmountPaise == 0L) {
                0L
            } else if (bill.rentAmountPaise == 0L) {
                alloc.allocatedAmountPaise
            } else {
                // Exact integer proportion for electricity, remainder to rent so rent + elec == allocatedAmountPaise
                (alloc.allocatedAmountPaise * bill.electricityAmountPaise) / currentTotal
            }
            val rentShare = alloc.allocatedAmountPaise - elecShare
            totalRent += rentShare
            totalElectricity += elecShare
        }
        return totalRent to totalElectricity
    }

    fun buildMonthlyReport(
        yearMonth: String,
        units: List<UnitEntity>,
        bills: List<BillEntity>,
        payments: List<PaymentEntity>,
        allocations: List<PaymentAllocationEntity>
    ): MonthlyCollectionReport {
        val monthPayments = payments.filter {
            it.paymentDate.startsWith(yearMonth) &&
                (it.paymentStatus == "ACCEPTED" || it.paymentStatus == "PENDING")
        }
        val billsById = bills.associateBy { it.billId }
        val (rentPaise, elecPaise) = splitPaymentIntoRentAndElectricity(monthPayments, allocations, billsById)
        val methodMap = monthPayments
            .groupBy { it.paymentMethod }
            .mapValues { (_, list) -> list.sumOf { it.amountPaise } }
        val totalOutstanding = computeTenantOutstandingPaise(bills, allocations)
        return MonthlyCollectionReport(
            yearMonth = yearMonth,
            rentCollectedPaise = rentPaise,
            electricityCollectedPaise = elecPaise,
            totalCollectedPaise = rentPaise + elecPaise,
            outstandingPaise = totalOutstanding,
            totalUnits = units.size,
            occupiedUnits = units.count { it.occupancyStatus == "OCCUPIED" },
            paymentMethodBreakdown = methodMap
        )
    }

    fun buildYearlyReport(
        year: Int,
        units: List<UnitEntity>,
        bills: List<BillEntity>,
        payments: List<PaymentEntity>,
        allocations: List<PaymentAllocationEntity>
    ): YearlyCollectionReport {
        val monthLabels = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
        val billsById = bills.associateBy { it.billId }
        val buckets = (1..12).map { month ->
            val ym = String.format(java.util.Locale.US, "%04d-%02d", year, month)
            val mPayments = payments.filter {
                it.paymentDate.startsWith(ym) &&
                    (it.paymentStatus == "ACCEPTED" || it.paymentStatus == "PENDING")
            }
            val (rent, elec) = splitPaymentIntoRentAndElectricity(mPayments, allocations, billsById)
            YearlyMonthBucket(
                monthIndex = month,
                monthLabel = monthLabels[month - 1],
                rentPaise = rent,
                electricityPaise = elec
            )
        }
        val totalRent = buckets.sumOf { it.rentPaise }
        val totalElec = buckets.sumOf { it.electricityPaise }
        return YearlyCollectionReport(
            year = year,
            buckets = buckets,
            totalRentPaise = totalRent,
            totalElectricityPaise = totalElec,
            totalCollectionPaise = totalRent + totalElec,
            totalUnits = units.size,
            avgOccupiedUnits = units.count { it.occupancyStatus == "OCCUPIED" }
        )
    }

    /**
     * Canonical reporting attribution date for a bill:
     * Always uses billingPeriodStart (periodStartDate), falling back to billDate ONLY if legacy data
     * has a blank billingPeriodStart. Never uses bill creation timestamp or PDF export date.
     */
    fun billReportingDate(bill: BillEntity): String =
        bill.billingPeriodStart.trim().ifBlank { bill.billDate.trim() }

    fun billReportingYearMonth(bill: BillEntity): String =
        billReportingDate(bill).take(7)

    fun billReportingYear(bill: BillEntity): Int? =
        billReportingDate(bill).take(4).toIntOrNull()

    /**
     * Unified financial summary used by the Reports screen and PDF export:
     * - Total Collection: actual accepted/pending payments in the reporting scope (follows paymentDate; each payment counted once).
     * - Total Billed: sum of current charges (rent + electricity) of bills attributed to the reporting scope
     *   by billingPeriodStart (excludes carried-forward previousOutstanding so multi-month totals never double count).
     * - Total Pending: remaining unpaid current charges on those scoped bills after PaymentAllocations.
     */
    fun buildFinancialReportSummary(
        reportType: FinancialReportTab,
        periodOrSubjectLabel: String,
        fileTag: String,
        scopedBills: List<BillEntity>,
        scopedPayments: List<PaymentEntity>,
        allocations: List<PaymentAllocationEntity>
    ): FinancialReportSummary {
        val validPayments = scopedPayments
            .distinctBy { it.paymentId }
            .filter { it.paymentStatus == "ACCEPTED" || it.paymentStatus == "PENDING" }
        val distinctBills = scopedBills.distinctBy { it.billId }

        val totalCollectionPaise = validPayments.sumOf { it.amountPaise }
        val totalBilledPaise = distinctBills.sumOf { it.totalCurrentChargesPaise }
        val totalPendingPaise = computeTenantOutstandingPaise(distinctBills, allocations)

        val collectedPercent = if (totalBilledPaise > 0L) {
            (totalCollectionPaise.toDouble() / totalBilledPaise.toDouble()) * 100.0
        } else 0.0
        val pendingPercent = if (totalBilledPaise > 0L) {
            (totalPendingPaise.toDouble() / totalBilledPaise.toDouble()) * 100.0
        } else 0.0

        return FinancialReportSummary(
            reportType = reportType,
            periodOrSubjectLabel = periodOrSubjectLabel,
            fileTag = fileTag,
            totalCollectionPaise = totalCollectionPaise,
            totalBilledPaise = totalBilledPaise,
            totalPendingPaise = totalPendingPaise,
            collectedPercent = collectedPercent,
            pendingPercent = pendingPercent,
            billCount = distinctBills.size,
            paymentCount = validPayments.size
        )
    }

    fun buildMonthlyFinancialSummary(
        yearMonth: String,
        bills: List<BillEntity>,
        payments: List<PaymentEntity>,
        allocations: List<PaymentAllocationEntity>
    ): FinancialReportSummary {
        val scopedBills = bills.filter { billReportingYearMonth(it) == yearMonth }
        val scopedPayments = payments.filter { it.paymentDate.startsWith(yearMonth) }
        return buildFinancialReportSummary(
            reportType = FinancialReportTab.MONTHLY,
            periodOrSubjectLabel = DateUtils.formatFullMonthLabel(yearMonth),
            fileTag = yearMonth,
            scopedBills = scopedBills,
            scopedPayments = scopedPayments,
            allocations = allocations
        )
    }

    fun buildYearlyFinancialSummary(
        year: Int,
        bills: List<BillEntity>,
        payments: List<PaymentEntity>,
        allocations: List<PaymentAllocationEntity>
    ): FinancialReportSummary {
        val yearPrefix = String.format(java.util.Locale.US, "%04d-", year)
        val scopedBills = bills.filter { billReportingYear(it) == year }
        val scopedPayments = payments.filter { it.paymentDate.startsWith(yearPrefix) }
        return buildFinancialReportSummary(
            reportType = FinancialReportTab.YEARLY,
            periodOrSubjectLabel = year.toString(),
            fileTag = year.toString(),
            scopedBills = scopedBills,
            scopedPayments = scopedPayments,
            allocations = allocations
        )
    }

    fun buildTenantFinancialSummary(
        tenant: TenantEntity?,
        unitLabel: String?,
        bills: List<BillEntity>,
        payments: List<PaymentEntity>,
        allocations: List<PaymentAllocationEntity>,
        yearMonth: String? = null,
        year: Int? = null
    ): FinancialReportSummary {
        if (tenant == null) {
            return buildFinancialReportSummary(
                reportType = FinancialReportTab.TENANT_WISE,
                periodOrSubjectLabel = "No Tenant Selected",
                fileTag = "None",
                scopedBills = emptyList(),
                scopedPayments = emptyList(),
                allocations = allocations
            )
        }
        val subject = if (!unitLabel.isNullOrBlank()) "${tenant.fullName} ($unitLabel)" else tenant.fullName
        val scopedBills = bills.filter { bill ->
            bill.tenantId == tenant.tenantId &&
                (yearMonth == null || billReportingYearMonth(bill) == yearMonth) &&
                (year == null || billReportingYear(bill) == year)
        }
        val yearPrefix = year?.let { String.format(java.util.Locale.US, "%04d-", it) }
        val scopedPayments = payments.filter { payment ->
            payment.tenantId == tenant.tenantId &&
                (yearMonth == null || payment.paymentDate.startsWith(yearMonth)) &&
                (yearPrefix == null || payment.paymentDate.startsWith(yearPrefix))
        }
        return buildFinancialReportSummary(
            reportType = FinancialReportTab.TENANT_WISE,
            periodOrSubjectLabel = subject,
            fileTag = tenant.fullName,
            scopedBills = scopedBills,
            scopedPayments = scopedPayments,
            allocations = allocations
        )
    }

    fun buildUnitFinancialSummary(
        unit: UnitEntity?,
        property: PropertyEntity?,
        bills: List<BillEntity>,
        payments: List<PaymentEntity>,
        allocations: List<PaymentAllocationEntity>,
        yearMonth: String? = null,
        year: Int? = null
    ): FinancialReportSummary {
        if (unit == null) {
            return buildFinancialReportSummary(
                reportType = FinancialReportTab.UNIT_WISE,
                periodOrSubjectLabel = "No Unit Selected",
                fileTag = "None",
                scopedBills = emptyList(),
                scopedPayments = emptyList(),
                allocations = allocations
            )
        }
        val subject = if (property != null && property.propertyName.isNotBlank()) {
            "${unit.unitName} (${property.propertyName})"
        } else {
            unit.unitName
        }
        val scopedBills = bills.filter { bill ->
            bill.unitId == unit.unitId &&
                (yearMonth == null || billReportingYearMonth(bill) == yearMonth) &&
                (year == null || billReportingYear(bill) == year)
        }
        val yearPrefix = year?.let { String.format(java.util.Locale.US, "%04d-", it) }
        val scopedPayments = payments.filter { payment ->
            payment.unitId == unit.unitId &&
                (yearMonth == null || payment.paymentDate.startsWith(yearMonth)) &&
                (yearPrefix == null || payment.paymentDate.startsWith(yearPrefix))
        }
        return buildFinancialReportSummary(
            reportType = FinancialReportTab.UNIT_WISE,
            periodOrSubjectLabel = subject,
            fileTag = unit.unitName,
            scopedBills = scopedBills,
            scopedPayments = scopedPayments,
            allocations = allocations
        )
    }

    fun buildPropertyFinancialSummary(
        property: PropertyEntity?,
        bills: List<BillEntity>,
        payments: List<PaymentEntity>,
        allocations: List<PaymentAllocationEntity>,
        units: List<UnitEntity> = emptyList(),
        yearMonth: String? = null,
        year: Int? = null
    ): FinancialReportSummary {
        if (property == null) {
            return buildFinancialReportSummary(
                reportType = FinancialReportTab.UNIT_WISE,
                periodOrSubjectLabel = "No Property Selected",
                fileTag = "None",
                scopedBills = emptyList(),
                scopedPayments = emptyList(),
                allocations = allocations
            )
        }
        val propertyUnitIds = units.filter { it.propertyId == property.propertyId }.map { it.unitId }.toSet()
        val scopedBills = bills.filter { bill ->
            bill.propertyId == property.propertyId &&
                (yearMonth == null || billReportingYearMonth(bill) == yearMonth) &&
                (year == null || billReportingYear(bill) == year)
        }
        val billIdsForProp = scopedBills.map { it.billId }.toSet()
        val yearPrefix = year?.let { String.format(java.util.Locale.US, "%04d-", it) }
        val scopedPayments = payments.filter { payment ->
            val belongsToProp = payment.unitId in propertyUnitIds || payment.billId in billIdsForProp
            belongsToProp &&
                (yearMonth == null || payment.paymentDate.startsWith(yearMonth)) &&
                (yearPrefix == null || payment.paymentDate.startsWith(yearPrefix))
        }
        return buildFinancialReportSummary(
            reportType = FinancialReportTab.UNIT_WISE,
            periodOrSubjectLabel = property.propertyName,
            fileTag = property.propertyName,
            scopedBills = scopedBills,
            scopedPayments = scopedPayments,
            allocations = allocations
        )
    }

    /**
     * Authoritative rent synchronization policy between an active tenancy and its room/unit:
     * - Only syncs when [updatedTenancy] is ACTIVE and has a positive monthly rent.
     * - Only syncs when [updatedTenancy] belongs to [targetUnit] and is the authoritative active tenancy
     *   for that room (never allows a moved-out or older inactive tenancy to overwrite room default rent).
     * - Guards against stale/older tenancy updates overwriting a newer room configuration when another
     *   active tenancy with a newer timestamp already owns the unit.
     */
    fun resolveSynchronizedUnitRentPaise(
        targetUnit: UnitEntity,
        updatedTenancy: TenancyEntity,
        currentActiveTenancyForUnit: TenancyEntity?
    ): Long? {
        if (updatedTenancy.tenancyStatus != "ACTIVE") return null
        if (updatedTenancy.unitId != targetUnit.unitId) return null
        if (updatedTenancy.monthlyRentPaise <= 0L) return null
        if (currentActiveTenancyForUnit != null && currentActiveTenancyForUnit.tenancyId != updatedTenancy.tenancyId) {
            return null
        }
        return updatedTenancy.monthlyRentPaise
    }

    /**
     * Resolves the next unbilled complete monthly anniversary period for [tenancy] as of [todayIso].
     * Returns pair (periodStartIso, periodEndIso) inclusive, aligned with RentBillBook's monthly cycle.
     */
    fun suggestNextBillPeriod(
        tenancy: TenancyEntity,
        existingTenancyBills: List<BillEntity>,
        todayIso: String = DateUtils.todayIso()
    ): Pair<String, String> {
        val eligible = eligiblePeriodsForTenancy(
            tenancy = tenancy,
            bills = existingTenancyBills,
            readings = emptyList(),
            cutoffDateIso = todayIso
        )
        val firstUnbilled = eligible.firstOrNull { it.existingBillId == null }
        if (firstUnbilled != null) {
            return firstUnbilled.startDate to firstUnbilled.billingPeriodEnd
        }
        val latestEnd = existingTenancyBills
            .filter { it.tenancyId == tenancy.tenancyId && it.billingPeriodEnd.isNotBlank() }
            .maxOfOrNull { it.billingPeriodEnd.take(10) }
        val start = if (latestEnd != null) {
            DateUtils.addDays(latestEnd, 1)
        } else {
            tenancy.moveInDate.take(10)
        }
        val nextAnniv = DateUtils.anniversaryDate(start, 1)
        val end = DateUtils.addDays(nextAnniv, -1)
        return start to end
    }
}
