package com.thecorporatedeveloper.rentbillbook.core.firebase

import com.thecorporatedeveloper.rentbillbook.core.common.MoneyFormatter
import com.thecorporatedeveloper.rentbillbook.core.database.BillEntity
import com.thecorporatedeveloper.rentbillbook.core.database.PaymentAllocationEntity
import com.thecorporatedeveloper.rentbillbook.core.database.PaymentEntity
import com.thecorporatedeveloper.rentbillbook.core.database.SyncQueueEntity
import com.thecorporatedeveloper.rentbillbook.core.database.TenantEntity
import com.thecorporatedeveloper.rentbillbook.domain.usecase.BillingEngine
import org.json.JSONObject

class MissingParentDependencyException(message: String) : Exception(message)

/**
 * Pure-Kotlin snapshot of a Firestore bill document used for authoritative server-side balance validation.
 */
data class ServerBillSnapshot(
    val billId: String,
    val tenantId: String,
    val billDate: String,
    val billingPeriodStart: String,
    val rentAmountPaise: Long,
    val electricityAmountPaise: Long,
    val previousOutstandingPaise: Long,
    val totalCurrentChargesPaise: Long,
    val totalPayablePaise: Long,
    val totalPaidPaise: Long,
    val remainingAmountPaise: Long,
    val status: String,
    val createdAtMs: Long
)

data class ServerPaymentSnapshot(
    val paymentId: String,
    val tenantId: String,
    val billId: String,
    val amountPaise: Long,
    val paymentStatus: String,
    val idempotencyKey: String,
    val paymentDate: String,
    val createdAtMs: Long
)

data class ServerAllocationSnapshot(
    val allocationId: String,
    val paymentId: String,
    val originalBillId: String,
    val allocatedAmountPaise: Long
)

data class AllocationToWrite(
    val allocationId: String,
    val paymentId: String,
    val originalBillId: String,
    val allocatedAmountPaise: Long
)

data class BillBalanceUpdate(
    val billId: String,
    val totalPaidPaise: Long,
    val remainingAmountPaise: Long,
    val status: String
)

sealed class PaymentSyncDecision {
    data class MissingDependency(val reason: String) : PaymentSyncDecision()
    data class Conflict(val reason: String) : PaymentSyncDecision()
    data class AlreadyOnServer(
        val existingPaymentId: String,
        val serverPaymentStatus: String,
        val missingAllocationsToWrite: List<AllocationToWrite>,
        val billUpdates: List<BillBalanceUpdate>
    ) : PaymentSyncDecision()
    data class WritePaymentAndReconcileBills(
        val resolvedPaymentStatus: String,
        val allocationsToWrite: List<AllocationToWrite>,
        val billUpdates: List<BillBalanceUpdate>
    ) : PaymentSyncDecision()
}

data class BackupReconciliationReport(
    val totalBillsRestored: Int = 0,
    val totalPaymentsRestored: Int = 0,
    val totalAllocationsRestored: Int = 0,
    val totalPaymentAmountPaise: Long = 0L,
    val totalAllocatedAmountPaise: Long = 0L,
    val totalOutstandingPaise: Long = 0L,
    val pendingSyncPayments: Int = 0,
    val syncedPayments: Int = 0,
    val conflictPayments: Int = 0,
    val missingDependencies: List<String> = emptyList(),
    val integrityWarnings: List<String> = emptyList()
) {
    val isFinanciallyConsistent: Boolean
        get() = missingDependencies.isEmpty() && integrityWarnings.isEmpty()
}

/**
 * Authoritative, integer-paise synchronization ordering, payment/allocation validation,
 * bill-balance recomputation, and post-restore financial integrity verification.
 */
object SyncReconciliationEngine {

    /**
     * Canonical dependency-first sync order ensuring parents exist on Firestore before children:
     * LANDLORD -> DEVICE -> PROPERTY -> UNIT -> METER -> TENANT -> TENANCY -> RATE_HISTORY ->
     * METER_READING -> BILL (CREATE) -> BILL_LINE_ITEM -> PAYMENT -> PAYMENT_ALLOCATION ->
     * BILL (UPDATE) -> RECEIPT -> DEPOSIT -> DOCUMENT -> NOTIFICATION -> TENANCY_REMINDER -> AUDIT_LOG.
     */
    fun queuePriority(entityType: String, operationType: String): Int {
        if (operationType == "DELETE") {
            return 500 - baseEntityPriority(entityType)
        }
        if (entityType == "BILL" && operationType == "UPDATE") {
            // Non-create bill updates run after payments & allocations so they never race ahead
            return 97
        }
        return baseEntityPriority(entityType)
    }

    fun baseEntityPriority(entityType: String): Int = when (entityType) {
        "LANDLORD" -> 10
        "DEVICE" -> 20
        "PROPERTY" -> 30
        "UNIT" -> 40
        "METER" -> 45
        "TENANT" -> 50
        "TENANCY" -> 60
        "RATE_HISTORY" -> 65
        "METER_READING" -> 70
        "BILL" -> 80
        "BILL_LINE_ITEM" -> 85
        "PAYMENT" -> 90
        "PAYMENT_ALLOCATION" -> 95
        "RECEIPT" -> 100
        "DEPOSIT" -> 110
        "DOCUMENT" -> 120
        "NOTIFICATION" -> 130
        "TENANCY_REMINDER" -> 140
        "AUDIT_LOG" -> 150
        else -> 400
    }

    private fun operationRank(operationType: String): Int = when (operationType) {
        "CREATE" -> 0
        "UPDATE" -> 1
        "DELETE" -> 2
        else -> 3
    }

    /**
     * Extracts chronological sort key from a sync payload (e.g. paymentDate or billDate)
     * so restored historical bills and payments always replay oldest-first.
     */
    private fun extractChronologicalKey(item: SyncQueueEntity): String {
        return try {
            val json = JSONObject(item.payload)
            when (item.entityType) {
                "PAYMENT" -> json.optString("paymentDate", "")
                "BILL" -> json.optString("billingPeriodStart", json.optString("billDate", ""))
                "METER_READING" -> json.optString("readingDate", "")
                else -> ""
            }
        } catch (_: Exception) {
            ""
        }
    }

    fun sortQueueForSync(items: List<SyncQueueEntity>): List<SyncQueueEntity> {
        return items.sortedWith(
            compareBy<SyncQueueEntity> { queuePriority(it.entityType, it.operationType) }
                .thenBy { operationRank(it.operationType) }
                .thenBy { extractChronologicalKey(it) }
                .thenBy { it.createdAt }
                .thenBy { it.operationId }
        )
    }

    /**
     * Validates a payment upload against authoritative Firestore bills, existing payments, and
     * existing payment allocations using strictly integer paise (Long) arithmetic.
     *
     * Key guarantees:
     * - Never relies on a stale/denormalized bill.remainingAmountPaise=0 when no server payment
     *   or allocation exists (fixes restored paid-bill false conflicts).
     * - Still catches genuine multi-device duplicate/overpayment conflicts using authoritative
     *   allocations (plus any legacy accepted server payments lacking allocation docs).
     * - Preserves original paymentId and allocationIds deterministically with zero duplication.
     * - Defers cleanly when parent tenant or referenced bills do not yet exist on Firestore.
     */
    fun validateAndPlanPaymentSync(
        paymentId: String,
        tenantId: String,
        primaryBillId: String,
        amountPaise: Long,
        idempotencyKey: String,
        requestedPaymentStatus: String,
        tenantExistsOnServer: Boolean,
        serverBills: List<ServerBillSnapshot>,
        serverPayments: List<ServerPaymentSnapshot>,
        serverAllocations: List<ServerAllocationSnapshot>,
        localAllocationsForPayment: List<PaymentAllocationEntity>
    ): PaymentSyncDecision {
        if (amountPaise <= 0L) {
            return PaymentSyncDecision.Conflict(
                "Invalid payment amount ${MoneyFormatter.formatRupees(amountPaise)} for payment $paymentId."
            )
        }
        if (!tenantExistsOnServer) {
            return PaymentSyncDecision.MissingDependency(
                "Waiting for tenant record to sync before syncing payment $paymentId."
            )
        }

        val sortedBills = serverBills.sortedWith(
            compareBy<ServerBillSnapshot> { it.billDate }
                .thenBy { it.billingPeriodStart }
                .thenBy { it.createdAtMs }
                .thenBy { it.billId }
        )
        val billsById = sortedBills.associateBy { it.billId }

        if (primaryBillId !in billsById) {
            return PaymentSyncDecision.MissingDependency(
                "Waiting for bill $primaryBillId to sync before syncing payment $paymentId."
            )
        }

        // Verify all referenced allocation target bills exist on Firestore
        val missingAllocBill = localAllocationsForPayment.firstOrNull { it.originalBillId !in billsById }
        if (missingAllocBill != null) {
            return PaymentSyncDecision.MissingDependency(
                "Waiting for bill ${missingAllocBill.originalBillId} to sync before syncing allocations for payment $paymentId."
            )
        }

        val serverPaymentsById = serverPayments.associateBy { it.paymentId }

        // 1. Idempotency check: by exact paymentId OR matching idempotencyKey
        val existingSamePayment = serverPaymentsById[paymentId]
            ?: serverPayments.firstOrNull {
                idempotencyKey.isNotBlank() &&
                    it.idempotencyKey == idempotencyKey &&
                    it.paymentStatus != "REJECTED"
            }

        if (existingSamePayment != null) {
            val serverAllocIds = serverAllocations.mapTo(HashSet()) { it.allocationId }
            val existingAllocsForThisPay = serverAllocations.filter { it.paymentId == existingSamePayment.paymentId }

            val missingAllocs = if (localAllocationsForPayment.isNotEmpty() && existingAllocsForThisPay.isEmpty()) {
                localAllocationsForPayment
                    .filter { it.allocationId !in serverAllocIds && it.allocatedAmountPaise > 0L }
                    .map {
                        AllocationToWrite(
                            allocationId = it.allocationId,
                            paymentId = existingSamePayment.paymentId,
                            originalBillId = it.originalBillId,
                            allocatedAmountPaise = it.allocatedAmountPaise
                        )
                    }
            } else {
                localAllocationsForPayment
                    .filter { it.paymentId == existingSamePayment.paymentId && it.allocationId !in serverAllocIds && it.allocatedAmountPaise > 0L }
                    .map {
                        AllocationToWrite(
                            allocationId = it.allocationId,
                            paymentId = existingSamePayment.paymentId,
                            originalBillId = it.originalBillId,
                            allocatedAmountPaise = it.allocatedAmountPaise
                        )
                    }
            }

            val combinedAllocs = serverAllocations + missingAllocs.map {
                ServerAllocationSnapshot(it.allocationId, it.paymentId, it.originalBillId, it.allocatedAmountPaise)
            }
            val billUpdates = recomputeBillUpdates(
                sortedBills = sortedBills,
                allServerPayments = serverPayments,
                allAllocations = combinedAllocs
            )
            return PaymentSyncDecision.AlreadyOnServer(
                existingPaymentId = existingSamePayment.paymentId,
                serverPaymentStatus = existingSamePayment.paymentStatus,
                missingAllocationsToWrite = missingAllocs,
                billUpdates = billUpdates
            )
        }

        // 2. Historical reversed/rejected payment restoration — preserve record on server without deducting balance
        if (requestedPaymentStatus.equals("REVERSED", ignoreCase = true) ||
            requestedPaymentStatus.equals("REJECTED", ignoreCase = true)
        ) {
            val existingAllocIds = serverAllocations.mapTo(HashSet()) { it.allocationId }
            val allocsToWrite = localAllocationsForPayment
                .filter { it.allocationId !in existingAllocIds && it.allocatedAmountPaise > 0L }
                .map {
                    AllocationToWrite(
                        allocationId = it.allocationId,
                        paymentId = paymentId,
                        originalBillId = it.originalBillId,
                        allocatedAmountPaise = it.allocatedAmountPaise
                    )
                }
            return PaymentSyncDecision.WritePaymentAndReconcileBills(
                resolvedPaymentStatus = requestedPaymentStatus.uppercase(),
                allocationsToWrite = allocsToWrite,
                billUpdates = emptyList()
            )
        }

        // 3. Authoritative server-side remaining obligation calculation (strict integer paise)
        // Exclude allocations belonging to reversed/rejected payments or to this paymentId itself.
        val inactivePaymentIds = serverPayments
            .filter {
                it.paymentStatus.equals("REVERSED", ignoreCase = true) ||
                    it.paymentStatus.equals("REJECTED", ignoreCase = true)
            }
            .mapTo(HashSet()) { it.paymentId }

        val activeServerAllocations = serverAllocations.filter {
            it.paymentId != paymentId && it.paymentId !in inactivePaymentIds
        }

        val allocatedPerBill = computeEffectiveAllocatedPerBill(
            sortedBills = sortedBills,
            activeServerPayments = serverPayments.filter {
                it.paymentId != paymentId && it.paymentId !in inactivePaymentIds
            },
            activeAllocations = activeServerAllocations
        )

        val authoritativeOwnRemainingByBill = sortedBills.associate { b ->
            val alreadyAllocated = allocatedPerBill[b.billId] ?: 0L
            b.billId to maxOf(0L, b.totalCurrentChargesPaise - alreadyAllocated)
        }
        val totalAuthoritativeRemainingPaise = authoritativeOwnRemainingByBill.values.sum()

        // 4. Validate allocations against authoritative remaining obligations
        val plannedAllocations: List<AllocationToWrite>
        if (localAllocationsForPayment.isNotEmpty()) {
            val validLocal = localAllocationsForPayment.filter { it.allocatedAmountPaise > 0L }
            val sumLocal = validLocal.sumOf { it.allocatedAmountPaise }
            if (sumLocal != amountPaise) {
                return PaymentSyncDecision.Conflict(
                    "Payment allocation mismatch: Payment ${MoneyFormatter.formatRupees(amountPaise)} does not match allocated total ${MoneyFormatter.formatRupees(sumLocal)}."
                )
            }
            // Group by billId in case multiple allocation rows target the same bill
            val requestedPerBill = validLocal.groupBy { it.originalBillId }
                .mapValues { (_, list) -> list.sumOf { it.allocatedAmountPaise } }

            for ((targetBillId, requestedPaise) in requestedPerBill) {
                val billRemaining = authoritativeOwnRemainingByBill[targetBillId] ?: 0L
                if (requestedPaise > billRemaining) {
                    return PaymentSyncDecision.Conflict(
                        "Multi-device conflict: Payment of ${MoneyFormatter.formatRupees(amountPaise)} exceeds remaining server balance of ${MoneyFormatter.formatRupees(totalAuthoritativeRemainingPaise)}."
                    )
                }
            }

            plannedAllocations = validLocal.map {
                AllocationToWrite(
                    allocationId = it.allocationId,
                    paymentId = paymentId,
                    originalBillId = it.originalBillId,
                    allocatedAmountPaise = it.allocatedAmountPaise
                )
            }
        } else {
            // Legacy/fallback payment with no local allocation rows: allocate oldest-first against authoritative remaining
            if (amountPaise > totalAuthoritativeRemainingPaise) {
                return PaymentSyncDecision.Conflict(
                    "Multi-device conflict: Payment of ${MoneyFormatter.formatRupees(amountPaise)} exceeds remaining server balance of ${MoneyFormatter.formatRupees(totalAuthoritativeRemainingPaise)}."
                )
            }
            var remainingToAllocate = amountPaise
            val synthesized = mutableListOf<AllocationToWrite>()
            for (bill in sortedBills) {
                if (remainingToAllocate <= 0L) break
                val ownRem = authoritativeOwnRemainingByBill[bill.billId] ?: 0L
                if (ownRem <= 0L) continue
                val take = minOf(remainingToAllocate, ownRem)
                remainingToAllocate -= take
                synthesized.add(
                    AllocationToWrite(
                        allocationId = "alc_${paymentId.take(24)}_${bill.billId.take(24)}",
                        paymentId = paymentId,
                        originalBillId = bill.billId,
                        allocatedAmountPaise = take
                    )
                )
            }
            if (remainingToAllocate > 0L) {
                return PaymentSyncDecision.Conflict(
                    "Multi-device conflict: Payment of ${MoneyFormatter.formatRupees(amountPaise)} exceeds remaining server balance of ${MoneyFormatter.formatRupees(totalAuthoritativeRemainingPaise)}."
                )
            }
            plannedAllocations = synthesized
        }

        // 5. Recompute authoritative bill balances across all tenant bills after applying this payment
        val nextPayments = serverPayments + ServerPaymentSnapshot(
            paymentId = paymentId,
            tenantId = tenantId,
            billId = primaryBillId,
            amountPaise = amountPaise,
            paymentStatus = "ACCEPTED",
            idempotencyKey = idempotencyKey,
            paymentDate = "",
            createdAtMs = 0L
        )
        val nextAllocations = serverAllocations.filter { it.paymentId != paymentId } + plannedAllocations.map {
            ServerAllocationSnapshot(it.allocationId, it.paymentId, it.originalBillId, it.allocatedAmountPaise)
        }

        val billUpdates = recomputeBillUpdates(
            sortedBills = sortedBills,
            allServerPayments = nextPayments,
            allAllocations = nextAllocations
        )

        return PaymentSyncDecision.WritePaymentAndReconcileBills(
            resolvedPaymentStatus = "ACCEPTED",
            allocationsToWrite = plannedAllocations,
            billUpdates = billUpdates
        )
    }

    /**
     * Computes effective allocated amount per bill from authoritative [activeAllocations], plus
     * oldest-first fallback attribution for any legacy accepted server payment that has zero
     * allocation documents on Firestore (preventing overpayments even against older app builds).
     */
    internal fun computeEffectiveAllocatedPerBill(
        sortedBills: List<ServerBillSnapshot>,
        activeServerPayments: List<ServerPaymentSnapshot>,
        activeAllocations: List<ServerAllocationSnapshot>
    ): Map<String, Long> {
        val allocatedPerBill = mutableMapOf<String, Long>()
        val paymentIdsWithAllocs = HashSet<String>()

        for (alc in activeAllocations) {
            if (alc.allocatedAmountPaise <= 0L) continue
            allocatedPerBill[alc.originalBillId] =
                (allocatedPerBill[alc.originalBillId] ?: 0L) + alc.allocatedAmountPaise
            paymentIdsWithAllocs.add(alc.paymentId)
        }

        // Handle any legacy accepted server payment that was written without paymentAllocation docs
        val legacyPayments = activeServerPayments
            .filter {
                it.paymentId !in paymentIdsWithAllocs &&
                    it.amountPaise > 0L &&
                    !it.paymentStatus.equals("REVERSED", ignoreCase = true) &&
                    !it.paymentStatus.equals("REJECTED", ignoreCase = true)
            }
            .sortedWith(compareBy<ServerPaymentSnapshot> { it.paymentDate }.thenBy { it.createdAtMs })

        for (pay in legacyPayments) {
            var remaining = pay.amountPaise
            for (bill in sortedBills) {
                if (remaining <= 0L) break
                val already = allocatedPerBill[bill.billId] ?: 0L
                val ownRem = maxOf(0L, bill.totalCurrentChargesPaise - already)
                if (ownRem <= 0L) continue
                val take = minOf(remaining, ownRem)
                allocatedPerBill[bill.billId] = already + take
                remaining -= take
            }
        }
        return allocatedPerBill
    }

    /**
     * Recomputes exact bill `totalPaidPaise`, `remainingAmountPaise`, and `status` matching
     * [BillingEngine.allocatePaymentOldestFirst] and all `firestore.rules` invariants:
     * - `totalPaidPaise <= totalPayablePaise`
     * - `remainingAmountPaise == totalPayablePaise - totalPaidPaise`
     * - `status in ['NOT_PAID', 'PARTIALLY_PAID', 'PAID']`
     *
     * Returns only bills whose computed fields differ from their current Firestore values.
     */
    fun recomputeBillUpdates(
        sortedBills: List<ServerBillSnapshot>,
        allServerPayments: List<ServerPaymentSnapshot>,
        allAllocations: List<ServerAllocationSnapshot>
    ): List<BillBalanceUpdate> {
        val inactivePaymentIds = allServerPayments
            .filter {
                it.paymentStatus.equals("REVERSED", ignoreCase = true) ||
                    it.paymentStatus.equals("REJECTED", ignoreCase = true)
            }
            .mapTo(HashSet()) { it.paymentId }

        val activeAllocations = allAllocations.filter { it.paymentId !in inactivePaymentIds }
        val activePayments = allServerPayments.filter { it.paymentId !in inactivePaymentIds }

        val allocTotals = computeEffectiveAllocatedPerBill(
            sortedBills = sortedBills,
            activeServerPayments = activePayments,
            activeAllocations = activeAllocations
        )

        var runningPriorRemaining = 0L
        val updates = mutableListOf<BillBalanceUpdate>()
        for (bill in sortedBills) {
            val allocated = allocTotals[bill.billId] ?: 0L
            val ownRemaining = maxOf(0L, bill.totalCurrentChargesPaise - allocated)
            val effectiveBillRemaining = minOf(
                bill.totalPayablePaise,
                ownRemaining + minOf(bill.previousOutstandingPaise, runningPriorRemaining)
            )
            val effectivePaid = bill.totalPayablePaise - effectiveBillRemaining
            val status = when {
                effectiveBillRemaining == 0L -> "PAID"
                effectivePaid > 0L -> "PARTIALLY_PAID"
                else -> "NOT_PAID"
            }
            if (bill.totalPaidPaise != effectivePaid ||
                bill.remainingAmountPaise != effectiveBillRemaining ||
                bill.status != status
            ) {
                updates.add(
                    BillBalanceUpdate(
                        billId = bill.billId,
                        totalPaidPaise = effectivePaid,
                        remainingAmountPaise = effectiveBillRemaining,
                        status = status
                    )
                )
            }
            runningPriorRemaining += ownRemaining
        }
        return updates
    }

    /**
     * Runs a comprehensive post-restore financial integrity check on local Room records, verifying:
     * - Payment-to-bill and payment-to-tenant foreign key integrity
     * - Allocation-to-payment and allocation-to-bill foreign key integrity
     * - Total active payment sum equals total active allocation sum
     * - Authoritative outstanding balance computed cleanly without double counting
     * - Sync queue status breakdown (pending / synced / conflict)
     */
    fun verifyLocalFinancialIntegrity(
        tenants: List<TenantEntity>,
        bills: List<BillEntity>,
        payments: List<PaymentEntity>,
        allocations: List<PaymentAllocationEntity>,
        syncQueue: List<SyncQueueEntity>
    ): BackupReconciliationReport {
        val tenantIds = tenants.mapTo(HashSet()) { it.tenantId }
        val billIds = bills.mapTo(HashSet()) { it.billId }
        val paymentIds = payments.mapTo(HashSet()) { it.paymentId }

        val missingDeps = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        val activePayments = payments.filter {
            !it.paymentStatus.equals("REVERSED", ignoreCase = true) &&
                !it.paymentStatus.equals("REJECTED", ignoreCase = true)
        }
        val activePaymentIds = activePayments.mapTo(HashSet()) { it.paymentId }

        for (p in payments) {
            if (p.tenantId !in tenantIds) {
                missingDeps.add("Payment ${p.paymentNumber} references missing tenant ${p.tenantId}.")
            }
            if (p.billId !in billIds) {
                missingDeps.add("Payment ${p.paymentNumber} references missing bill ${p.billId}.")
            }
        }

        for (a in allocations) {
            if (a.paymentId !in paymentIds) {
                missingDeps.add("Allocation ${a.allocationId} references missing payment ${a.paymentId}.")
            }
            if (a.originalBillId !in billIds) {
                missingDeps.add("Allocation ${a.allocationId} references missing bill ${a.originalBillId}.")
            }
        }

        val activeAllocations = allocations.filter { it.paymentId in activePaymentIds }
        val totalPaymentAmount = activePayments.sumOf { it.amountPaise }
        val totalAllocatedAmount = activeAllocations.sumOf { it.allocatedAmountPaise }

        if (activePayments.isNotEmpty() && totalPaymentAmount != totalAllocatedAmount) {
            warnings.add(
                "Active payments total (${MoneyFormatter.formatRupees(totalPaymentAmount)}) differs from allocated total (${MoneyFormatter.formatRupees(totalAllocatedAmount)})."
            )
        }

        // Check per-payment allocation parity
        val allocsByPayment = activeAllocations.groupBy { it.paymentId }
        for (p in activePayments) {
            val payAllocSum = allocsByPayment[p.paymentId]?.sumOf { it.allocatedAmountPaise } ?: 0L
            if (payAllocSum != p.amountPaise) {
                warnings.add(
                    "Payment ${p.paymentNumber} (${MoneyFormatter.formatRupees(p.amountPaise)}) has ${MoneyFormatter.formatRupees(payAllocSum)} allocated."
                )
            }
        }

        val totalOutstanding = BillingEngine.computeTenantOutstandingPaise(bills, activeAllocations)

        val paymentQueueByEntity = syncQueue
            .filter { it.entityType == "PAYMENT" }
            .groupBy { it.entityId }

        var pendingPayments = 0
        var syncedPayments = 0
        var conflictPayments = 0
        for (p in activePayments) {
            val qItems = paymentQueueByEntity[p.paymentId].orEmpty()
            val hasConflict = qItems.any { it.syncStatus == "NEEDS_ATTENTION" }
            val hasPending = qItems.any { it.syncStatus == "PENDING_SYNC" || it.syncStatus == "SYNC_FAILED" }
            when {
                hasConflict -> conflictPayments++
                p.syncStatus != "SYNCED" || hasPending -> pendingPayments++
                else -> syncedPayments++
            }
        }

        return BackupReconciliationReport(
            totalBillsRestored = bills.size,
            totalPaymentsRestored = payments.size,
            totalAllocationsRestored = allocations.size,
            totalPaymentAmountPaise = totalPaymentAmount,
            totalAllocatedAmountPaise = totalAllocatedAmount,
            totalOutstandingPaise = totalOutstanding,
            pendingSyncPayments = pendingPayments,
            syncedPayments = syncedPayments,
            conflictPayments = conflictPayments,
            missingDependencies = missingDeps,
            integrityWarnings = warnings
        )
    }
}
