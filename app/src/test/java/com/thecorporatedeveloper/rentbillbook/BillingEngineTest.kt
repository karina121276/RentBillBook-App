package com.thecorporatedeveloper.rentbillbook

import com.thecorporatedeveloper.rentbillbook.core.common.DateUtils
import com.thecorporatedeveloper.rentbillbook.core.common.MoneyFormatter
import com.thecorporatedeveloper.rentbillbook.core.database.BillEntity
import com.thecorporatedeveloper.rentbillbook.core.database.DepositEntity
import com.thecorporatedeveloper.rentbillbook.core.database.PaymentAllocationEntity
import com.thecorporatedeveloper.rentbillbook.core.database.PaymentEntity
import com.thecorporatedeveloper.rentbillbook.core.database.RateHistoryEntity
import com.thecorporatedeveloper.rentbillbook.core.database.TenancyEntity
import com.thecorporatedeveloper.rentbillbook.core.database.TenantEntity
import com.thecorporatedeveloper.rentbillbook.core.database.UnitEntity
import com.thecorporatedeveloper.rentbillbook.domain.usecase.BillingEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Comprehensive verification of all 15 mandatory RentBillBook financial and accounting rules.
 */
class BillingEngineTest {

    private fun sampleTenancy(
        moveInDate: String = "2026-01-01",
        rentPaise: Long = 400_000L, // ₹4,000
        ratePaise: Long = 1_200L    // ₹12/unit
    ) = TenancyEntity(
        tenancyId = "tcy_1",
        landlordId = "uid_1",
        propertyId = "prop_1",
        unitId = "unit_1",
        tenantId = "ten_1",
        moveInDate = moveInDate,
        monthlyRentPaise = rentPaise,
        electricityRatePaise = ratePaise,
        initialMeterReading = 1000L,
        depositAmountPaise = 1_000_000L, // ₹10,000
        depositReceivedDate = moveInDate,
        tenancyStatus = "ACTIVE",
        createdAt = 1000L,
        updatedAt = 1000L
    )

    private fun sampleBill(
        id: String,
        date: String,
        rentPaise: Long,
        elecPaise: Long,
        prevOutstandingPaise: Long = 0L,
        createdAt: Long = 1000L
    ): BillEntity {
        val current = rentPaise + elecPaise
        val total = current + prevOutstandingPaise
        return BillEntity(
            billId = id,
            landlordId = "uid_1",
            billNumber = "RBB-$id",
            propertyId = "prop_1",
            unitId = "unit_1",
            tenantId = "ten_1",
            tenancyId = "tcy_1",
            billingPeriodStart = date,
            billingPeriodEnd = date,
            billDate = date,
            rentAmountPaise = rentPaise,
            electricityAmountPaise = elecPaise,
            previousOutstandingPaise = prevOutstandingPaise,
            totalCurrentChargesPaise = current,
            totalPayablePaise = total,
            totalPaidPaise = 0L,
            remainingAmountPaise = total,
            status = "NOT_PAID",
            createdAt = createdAt,
            updatedAt = createdAt
        )
    }

    @Test
    fun `01 electricity unit consumption and amount calculated in exact paise`() {
        val res = BillingEngine.calculateElectricity(1200L, 1240L, 1200L).getOrThrow()
        assertEquals(40L, res.unitsConsumed)
        assertEquals(48_000L, res.amountPaise) // ₹480
        assertEquals("₹480", MoneyFormatter.formatRupees(res.amountPaise))
    }

    @Test
    fun `02 lower meter reading rejected unless meter reset authorized`() {
        val rejected = BillingEngine.calculateElectricity(1200L, 1150L, 1200L, allowMeterReset = false)
        assertTrue(rejected.isFailure)

        val resetAllowed = BillingEngine.calculateElectricity(1200L, 45L, 1200L, allowMeterReset = true).getOrThrow()
        assertEquals(45L, resetAllowed.unitsConsumed)
        assertEquals(54_000L, resetAllowed.amountPaise)
    }

    @Test
    fun `03 monthly bill total equals rent plus electricity plus previous outstanding`() {
        val tenancy = sampleTenancy(rentPaise = 400_000L)
        val draft = BillingEngine.draftBill(
            tenancy = tenancy,
            targetYearMonth = "2026-11",
            electricityAmountPaise = 48_000L,
            existingTenantBills = emptyList(),
            allocations = emptyList()
        )
        assertEquals(400_000L, draft.rentAmountPaise)
        assertEquals(48_000L, draft.electricityAmountPaise)
        assertEquals(0L, draft.previousOutstandingPaise)
        assertEquals(448_000L, draft.totalPayablePaise) // ₹4,480
    }

    @Test
    fun `04 partial payment updates status to PARTIALLY_PAID and remaining balance accurately`() {
        val bill = sampleBill("b1", "2026-10-01", 400_000L, 48_000L)
        val alloc = BillingEngine.allocatePaymentOldestFirst(200_000L, listOf(bill), emptyList(), 2000L).getOrThrow()
        val updated = alloc.updatedBills.first()
        assertEquals("PARTIALLY_PAID", updated.status)
        assertEquals(200_000L, updated.totalPaidPaise)
        assertEquals(248_000L, updated.remainingAmountPaise)
    }

    @Test
    fun `05 full payment marks bill PAID with zero remaining`() {
        val bill = sampleBill("b1", "2026-10-01", 400_000L, 48_000L)
        val alloc = BillingEngine.allocatePaymentOldestFirst(448_000L, listOf(bill), emptyList(), 2000L).getOrThrow()
        val updated = alloc.updatedBills.first()
        assertEquals("PAID", updated.status)
        assertEquals(448_000L, updated.totalPaidPaise)
        assertEquals(0L, updated.remainingAmountPaise)
    }

    @Test
    fun `06 multiple partial payments sum cleanly to PAID`() {
        val bill = sampleBill("b1", "2026-10-01", 400_000L, 0L)
        val p1 = BillingEngine.allocatePaymentOldestFirst(150_000L, listOf(bill), emptyList(), 2000L).getOrThrow()
        val a1 = PaymentAllocationEntity("a1", "uid_1", "pay1", "b1", 150_000L, 2000L)

        val p2 = BillingEngine.allocatePaymentOldestFirst(250_000L, p1.updatedBills, listOf(a1), 3000L).getOrThrow()
        assertEquals("PAID", p2.updatedBills.first().status)
        assertEquals(0L, p2.updatedBills.first().remainingAmountPaise)
    }

    @Test
    fun `07 overpayment and zero or negative payments are strictly rejected`() {
        val bill = sampleBill("b1", "2026-10-01", 400_000L, 0L)
        assertTrue(BillingEngine.allocatePaymentOldestFirst(400_001L, listOf(bill), emptyList(), 2000L).isFailure)
        assertTrue(BillingEngine.allocatePaymentOldestFirst(0L, listOf(bill), emptyList(), 2000L).isFailure)
        assertTrue(BillingEngine.allocatePaymentOldestFirst(-100L, listOf(bill), emptyList(), 2000L).isFailure)
    }

    @Test
    fun `08 carry forward previous outstanding NEVER double counts across multiple months`() {
        val octBill = sampleBill("oct", "2026-10-01", 400_000L, 50_000L, prevOutstandingPaise = 0L, createdAt = 1000L)
        // Nov bill carries forward Oct ₹4,500
        val novDraft = BillingEngine.draftBill(sampleTenancy(), "2026-11", 50_000L, listOf(octBill), emptyList())
        assertEquals(450_000L, novDraft.previousOutstandingPaise)
        assertEquals(900_000L, novDraft.totalPayablePaise)

        val novBill = sampleBill("nov", "2026-11-01", 400_000L, 50_000L, prevOutstandingPaise = 450_000L, createdAt = 2000L)
        // Dec draft MUST show ₹9,000 previous outstanding, NOT ₹13,500!
        val decDraft = BillingEngine.draftBill(sampleTenancy(), "2026-12", 50_000L, listOf(octBill, novBill), emptyList())
        assertEquals(900_000L, decDraft.previousOutstandingPaise)
        assertEquals(1_350_000L, decDraft.totalPayablePaise)
    }

    @Test
    fun `09 payment allocates oldest-first and reconciles newer carried-forward bill`() {
        val octBill = sampleBill("oct", "2026-10-01", 400_000L, 0L, prevOutstandingPaise = 0L, createdAt = 1000L)
        val novBill = sampleBill("nov", "2026-11-01", 400_000L, 0L, prevOutstandingPaise = 400_000L, createdAt = 2000L)
        // Pay ₹5,000 -> ₹4,000 clears Oct completely, ₹1,000 pays part of Nov -> total remaining is ₹3,000
        val result = BillingEngine.allocatePaymentOldestFirst(500_000L, listOf(octBill, novBill), emptyList(), 3000L).getOrThrow()
        assertEquals(2, result.items.size)
        assertEquals("oct", result.items[0].bill.billId)
        assertEquals(400_000L, result.items[0].allocatedPaise)
        assertEquals("nov", result.items[1].bill.billId)
        assertEquals(100_000L, result.items[1].allocatedPaise)

        val updatedOct = result.updatedBills.first { it.billId == "oct" }
        val updatedNov = result.updatedBills.first { it.billId == "nov" }
        assertEquals("PAID", updatedOct.status)
        assertEquals(0L, updatedOct.remainingAmountPaise)
        assertEquals("PARTIALLY_PAID", updatedNov.status)
        assertEquals(300_000L, updatedNov.remainingAmountPaise)
    }

    @Test
    fun `10 electricity rate change respects effectiveFrom date and unit override without altering past rates`() {
        val history = listOf(
            RateHistoryEntity("r1", "uid_1", "prop_1", null, "PROPERTY_DEFAULT", 1000L, "2026-01-01", null, 1L),
            RateHistoryEntity("r2", "uid_1", "prop_1", null, "PROPERTY_DEFAULT", 1200L, "2026-06-01", null, 2L),
            RateHistoryEntity("r3", "uid_1", "prop_1", "unit_shop", "UNIT_SPECIFIC", 1500L, "2026-06-01", null, 3L)
        )
        // Before June: ₹10 for both
        assertEquals(1000L, BillingEngine.resolveEffectiveRatePaise("prop_1", "unit_room", "2026-05-15", history, 800L))
        assertEquals(1000L, BillingEngine.resolveEffectiveRatePaise("prop_1", "unit_shop", "2026-05-15", history, 800L))
        // After June: ₹12 property default for room, ₹15 unit-specific for shop
        assertEquals(1200L, BillingEngine.resolveEffectiveRatePaise("prop_1", "unit_room", "2026-06-15", history, 800L))
        assertEquals(1500L, BillingEngine.resolveEffectiveRatePaise("prop_1", "unit_shop", "2026-06-15", history, 800L))
    }

    @Test
    fun `11 month-end billing anniversary clamps Feb 28 then restores Mar 31`() {
        assertEquals("2026-01-31", DateUtils.anniversaryDate("2026-01-31", 0))
        assertEquals("2026-02-28", DateUtils.anniversaryDate("2026-01-31", 1))
        assertEquals("2026-03-31", DateUtils.anniversaryDate("2026-01-31", 2))
        assertEquals("2026-04-30", DateUtils.anniversaryDate("2026-01-31", 3))
        assertEquals("2026-05-31", DateUtils.anniversaryDate("2026-01-31", 4))
    }

    @Test
    fun `12 bulk bill preview detects eligible, already generated, missing reading, and vacant units`() {
        val units = listOf(
            UnitEntity("u1", "uid_1", "p1", "Room 101", "ROOM", null, 400_000L, 1200L, true, null, "OCCUPIED", null, 1L, 1L),
            UnitEntity("u2", "uid_1", "p1", "Room 102", "ROOM", null, 400_000L, 1200L, false, null, "OCCUPIED", null, 1L, 1L),
            UnitEntity("u3", "uid_1", "p1", "Room 103", "ROOM", null, 400_000L, 1200L, true, null, "VACANT", null, 1L, 1L)
        )
        val tenancies = listOf(
            sampleTenancy().copy(tenancyId = "t1", propertyId = "p1", unitId = "u1", tenantId = "ten1"),
            sampleTenancy().copy(tenancyId = "t2", propertyId = "p1", unitId = "u2", tenantId = "ten2")
        )
        val tenants = mapOf(
            "ten1" to TenantEntity("ten1", "uid_1", "A", "9999999991", "INDIVIDUAL", 1, null, null, 1L, 1L),
            "ten2" to TenantEntity("ten2", "uid_1", "B", "9999999992", "INDIVIDUAL", 1, null, null, 1L, 1L)
        )
        val preview = BillingEngine.buildBulkBillPreview("p1", "2026-11", units, tenants, tenancies, emptyList(), emptyList(), emptyList())
        assertEquals(3, preview.totalUnits)
        assertEquals(2, preview.occupiedUnits)
        assertEquals(1, preview.missingReadingCount) // u1 has meterApplicable=true and no reading
        assertEquals(1, preview.billsToGenerateCount) // u2 has meterApplicable=false so eligible
        assertEquals(1, preview.excludedCount) // u3 is vacant
    }

    @Test
    fun `13 security deposits are excluded from monthly and yearly rent and electricity reports`() {
        val unit = UnitEntity("unit_1", "uid_1", "prop_1", "Room 101", "ROOM", null, 400_000L, 1200L, true, null, "OCCUPIED", null, 1L, 1L)
        val bill = sampleBill("b1", "2026-11-01", 400_000L, 48_000L)
        val payment = PaymentEntity(
            paymentId = "pay1", landlordId = "uid_1", paymentNumber = "PAY-1", tenantId = "ten_1",
            unitId = "unit_1", billId = "b1", amountPaise = 448_000L, paymentMethod = "UPI",
            paymentDate = "2026-11-05", recordedAt = "2026-11-05T10:00:00Z",
            syncStatus = "SYNCED", paymentStatus = "ACCEPTED", idempotencyKey = "idem1", createdAt = 2000L
        )
        val alloc = PaymentAllocationEntity("a1", "uid_1", "pay1", "b1", 448_000L, 2000L)
        // Note: DepositEntity of ₹10,000 is intentionally never passed into rent/electricity report totals
        val deposit = DepositEntity("d1", "uid_1", "tcy_1", "ten_1", "unit_1", 1_000_000L, "2026-01-01", 0L, null, "ACTIVE", 1L, 1L)
        assertEquals(1_000_000L, deposit.depositAmountPaise)

        val monthly = BillingEngine.buildMonthlyReport("2026-11", listOf(unit), listOf(bill), listOf(payment), listOf(alloc))
        assertEquals(400_000L, monthly.rentCollectedPaise)
        assertEquals(48_000L, monthly.electricityCollectedPaise)
        assertEquals(448_000L, monthly.totalCollectedPaise)

        val yearly = BillingEngine.buildYearlyReport(2026, listOf(unit), listOf(bill), listOf(payment), listOf(alloc))
        assertEquals(448_000L, yearly.totalCollectionPaise)
    }

    @Test
    fun `14 reversed payments are excluded from collection reports`() {
        val unit = UnitEntity("unit_1", "uid_1", "prop_1", "Room 101", "ROOM", null, 400_000L, 1200L, true, null, "OCCUPIED", null, 1L, 1L)
        val bill = sampleBill("b1", "2026-11-01", 400_000L, 0L)
        val reversedPayment = PaymentEntity(
            paymentId = "pay1", landlordId = "uid_1", paymentNumber = "PAY-1", tenantId = "ten_1",
            unitId = "unit_1", billId = "b1", amountPaise = 400_000L, paymentMethod = "CASH",
            paymentDate = "2026-11-05", recordedAt = "2026-11-05T10:00:00Z",
            syncStatus = "SYNCED", paymentStatus = "REVERSED", idempotencyKey = "idem1", createdAt = 2000L
        )
        val alloc = PaymentAllocationEntity("a1", "uid_1", "pay1", "b1", 400_000L, 2000L)
        val report = BillingEngine.buildMonthlyReport("2026-11", listOf(unit), listOf(bill), listOf(reversedPayment), listOf(alloc))
        assertEquals(0L, report.totalCollectedPaise)
    }

    @Test
    fun `15 Indian currency formatting formats lakhs and decimals accurately`() {
        assertEquals("₹4,480", MoneyFormatter.formatRupees(448_000L))
        assertEquals("₹5,40,000", MoneyFormatter.formatRupees(54_000_000L))
        assertEquals("₹4,480.50", MoneyFormatter.formatRupees(448_050L))
        assertEquals(448_050L, MoneyFormatter.parseRupeesToPaise("4,480.50"))
    }
}
