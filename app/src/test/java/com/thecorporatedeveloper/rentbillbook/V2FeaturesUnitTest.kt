package com.thecorporatedeveloper.rentbillbook

import com.thecorporatedeveloper.rentbillbook.core.common.TenantCommunicationHelper
import com.thecorporatedeveloper.rentbillbook.core.database.BillEntity
import com.thecorporatedeveloper.rentbillbook.core.database.PaymentAllocationEntity
import com.thecorporatedeveloper.rentbillbook.core.database.RateHistoryEntity
import com.thecorporatedeveloper.rentbillbook.core.database.TenancyEntity
import com.thecorporatedeveloper.rentbillbook.domain.usecase.BillingEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Comprehensive unit test suite verifying RentBillBook V2 business logic:
 * 1. WhatsApp +91 normalization & message formatting.
 * 2. Multi-room tenant financial independence (strict per-tenancy balances & allocations).
 * 3. Custom billing period rent calculation & overlap prevention.
 * 4. Automatic Bulk Room & Shop creation preview & duplicate skipping.
 * 5. Property-level effective-dated electricity rate resolution without mutating history.
 * 6. Payment reversal recalculation across tenancy bills.
 */
class V2FeaturesUnitTest {

    // -------------------------------------------------------------------------
    // Part 1: WhatsApp Direct Sharing & Phone Normalization
    // -------------------------------------------------------------------------

    @Test
    fun whatsappNormalization_addsIndiaCountryCodeAndValidates() {
        assertEquals("919876543210", TenantCommunicationHelper.formatForWhatsAppInternational("9876543210"))
        assertEquals("919876543210", TenantCommunicationHelper.formatForWhatsAppInternational("+91 98765-43210"))
        assertEquals("919876543210", TenantCommunicationHelper.formatForWhatsAppInternational("09876543210"))
        assertEquals("919876543210", TenantCommunicationHelper.formatForWhatsAppInternational("0091 9876543210"))
        assertEquals("+91 9876543210", TenantCommunicationHelper.formatDisplayPhone("9876543210"))
        assertNull(TenantCommunicationHelper.formatForWhatsAppInternational("12345"))
        assertNull(TenantCommunicationHelper.formatForWhatsAppInternational(""))
        assertNull(TenantCommunicationHelper.formatForWhatsAppInternational("0000000000"))
    }

    @Test
    fun whatsappMessages_includeBillAndReceiptSummaryDetails() {
        val billMsg = TenantCommunicationHelper.buildBillShareMessage(
            billNumber = "BILL-2026-001",
            unitName = "Room 202",
            propertyName = "Sunrise Residency",
            tenantName = "Ramesh Sharma",
            periodLabel = "5 Sep 2026 – 4 Dec 2026",
            totalPayableText = "₹16,500",
            remainingText = "₹16,500"
        )
        assertTrue(billMsg.contains("Ramesh Sharma"))
        assertTrue(billMsg.contains("BILL-2026-001"))
        assertTrue(billMsg.contains("Room 202 (Sunrise Residency)"))
        assertTrue(billMsg.contains("₹16,500"))

        val receiptMsg = TenantCommunicationHelper.buildReceiptShareMessage(
            receiptNumber = "RCPT-2026-009",
            unitName = "Room 204",
            propertyName = "Sunrise Residency",
            tenantName = "Ramesh Sharma",
            amountText = "₹5,000",
            paymentDateText = "5 Dec 2026",
            paymentMethod = "UPI"
        )
        assertTrue(receiptMsg.contains("RCPT-2026-009"))
        assertTrue(receiptMsg.contains("Room 204 (Sunrise Residency)"))
        assertTrue(receiptMsg.contains("₹5,000"))
        assertTrue(receiptMsg.contains("UPI"))
    }

    // -------------------------------------------------------------------------
    // Part 2: Multi-Room Tenant Financial Independence
    // -------------------------------------------------------------------------

    @Test
    fun multiRoomTenant_maintainsStrictlyIndependentRoomBalancesAndCarryForward() {
        val tenancyRoom202 = sampleTenancy(
            tenancyId = "tcy_202",
            unitId = "unit_202",
            tenantId = "tenant_ramesh",
            moveInDate = "2026-01-05",
            monthlyRentPaise = 500_000L // ₹5,000
        )
        val tenancyRoom204 = sampleTenancy(
            tenancyId = "tcy_204",
            unitId = "unit_204",
            tenantId = "tenant_ramesh",
            moveInDate = "2026-02-10",
            monthlyRentPaise = 600_000L // ₹6,000
        )

        val billRoom202 = sampleBill(
            billId = "bill_202_1",
            tenancyId = "tcy_202",
            unitId = "unit_202",
            tenantId = "tenant_ramesh",
            periodStart = "2026-01-05",
            periodEnd = "2026-02-04",
            rentPaise = 500_000L,
            electricityPaise = 40_000L,
            previousOutstandingPaise = 0L
        )
        val billRoom204 = sampleBill(
            billId = "bill_204_1",
            tenancyId = "tcy_204",
            unitId = "unit_204",
            tenantId = "tenant_ramesh",
            periodStart = "2026-02-10",
            periodEnd = "2026-03-09",
            rentPaise = 600_000L,
            electricityPaise = 50_000L,
            previousOutstandingPaise = 0L
        )

        // Pay ₹5,400 fully for Room 202 only
        val allocRoom202 = listOf(
            PaymentAllocationEntity(
                allocationId = "alloc_1",
                landlordId = "landlord_1",
                paymentId = "pay_202",
                originalBillId = "bill_202_1",
                allocatedAmountPaise = 540_000L,
                createdAt = 1000L
            )
        )

        // Room 202 has ₹0 outstanding; Room 204 still has ₹6,500 outstanding
        assertEquals(0L, BillingEngine.computeTenancyOutstandingPaise(listOf(billRoom202), allocRoom202))
        assertEquals(650_000L, BillingEngine.computeTenancyOutstandingPaise(listOf(billRoom204), allocRoom202))

        // Next bill draft for Room 202 must carry ₹0 even when both rooms' bills are passed in!
        val nextDraft202 = BillingEngine.draftBillForPeriod(
            tenancy = tenancyRoom202,
            periodStart = "2026-02-05",
            periodEnd = "2026-03-04",
            electricityAmountPaise = 30_000L,
            existingTenancyBills = listOf(billRoom202, billRoom204),
            allocations = allocRoom202
        )
        assertEquals(0L, nextDraft202.previousOutstandingPaise)
        assertEquals(530_000L, nextDraft202.totalPayablePaise)

        // Next bill draft for Room 204 must carry ₹6,500 (Room 204's unpaid balance only)
        val nextDraft204 = BillingEngine.draftBillForPeriod(
            tenancy = tenancyRoom204,
            periodStart = "2026-03-10",
            periodEnd = "2026-04-09",
            electricityAmountPaise = 20_000L,
            existingTenancyBills = listOf(billRoom202, billRoom204),
            allocations = allocRoom202
        )
        assertEquals(650_000L, nextDraft204.previousOutstandingPaise)
        assertEquals(1_270_000L, nextDraft204.totalPayablePaise)
    }

    // -------------------------------------------------------------------------
    // Part 5: Custom Billing Period & Overlap Prevention
    // -------------------------------------------------------------------------

    @Test
    fun customPeriodRent_usesCompleteMonthlyCyclesWithoutDailyProration() {
        val rent4000Paise = 400_000L // ₹4,000

        // 16 Oct – 16 Nov -> 1 Billing Month = ₹4,000
        val octNov = BillingEngine.calculateCustomPeriodRentPaise(
            monthlyRentPaise = rent4000Paise,
            periodStart = "2026-10-16",
            periodEnd = "2026-11-16"
        )
        assertEquals(1, octNov.fullMonths)
        assertEquals(0, octNov.extraDays)
        assertEquals(400_000L, octNov.rentAmountPaise)
        assertEquals("1 Billing Month", octNov.summaryLabel)

        // 5 Sep – 5 Oct -> 1 Billing Month = ₹4,000
        val sepOct = BillingEngine.calculateCustomPeriodRentPaise(
            monthlyRentPaise = rent4000Paise,
            periodStart = "2026-09-05",
            periodEnd = "2026-10-05"
        )
        assertEquals(1, sepOct.fullMonths)
        assertEquals(0, sepOct.extraDays)
        assertEquals(400_000L, sepOct.rentAmountPaise)
        assertEquals("1 Billing Month", sepOct.summaryLabel)

        // 5 Sep – 5 Dec -> 3 Billing Months = ₹12,000
        val sepDec = BillingEngine.calculateCustomPeriodRentPaise(
            monthlyRentPaise = rent4000Paise,
            periodStart = "2026-09-05",
            periodEnd = "2026-12-05"
        )
        assertEquals(3, sepDec.fullMonths)
        assertEquals(0, sepDec.extraDays)
        assertEquals(1_200_000L, sepDec.rentAmountPaise)
        assertEquals("3 Billing Months", sepDec.summaryLabel)

        // 1 Sep – 1 Dec -> 3 Billing Months = ₹12,000
        val firstSepDec = BillingEngine.calculateCustomPeriodRentPaise(
            monthlyRentPaise = rent4000Paise,
            periodStart = "2026-09-01",
            periodEnd = "2026-12-01"
        )
        assertEquals(3, firstSepDec.fullMonths)
        assertEquals(0, firstSepDec.extraDays)
        assertEquals(1_200_000L, firstSepDec.rentAmountPaise)
        assertEquals("3 Billing Months", firstSepDec.summaryLabel)

        // Anniversary-minus-1 inclusive cycle: 5 Sep – 4 Dec -> 3 Billing Months = ₹12,000
        val sepDecMinusOne = BillingEngine.calculateCustomPeriodRentPaise(
            monthlyRentPaise = rent4000Paise,
            periodStart = "2026-09-05",
            periodEnd = "2026-12-04"
        )
        assertEquals(3, sepDecMinusOne.fullMonths)
        assertEquals(0, sepDecMinusOne.extraDays)
        assertEquals(1_200_000L, sepDecMinusOne.rentAmountPaise)

        // Short range (< 1 full month) still bills 1 complete billing month (zero daily prorating)
        val shortRange = BillingEngine.calculateCustomPeriodRentPaise(
            monthlyRentPaise = rent4000Paise,
            periodStart = "2026-09-05",
            periodEnd = "2026-09-19"
        )
        assertEquals(1, shortRange.fullMonths)
        assertEquals(0, shortRange.extraDays)
        assertEquals(400_000L, shortRange.rentAmountPaise)
        assertEquals("1 Billing Month", shortRange.summaryLabel)
    }

    @Test
    fun recalculateTenancyBills_clearsCarryForwardAfterEarlierBillCascadeDelete() {
        val remainingBill = sampleBill(
            billId = "b2",
            tenancyId = "t1",
            unitId = "u1",
            tenantId = "ten1",
            periodStart = "2026-02-01",
            periodEnd = "2026-02-28",
            rentPaise = 400_000L,
            electricityPaise = 50_000L,
            previousOutstandingPaise = 400_000L // carried from deleted b1
        )
        val recalculated = BillingEngine.recalculateTenancyBills(
            tenancyBills = listOf(remainingBill),
            allocations = emptyList(),
            nowMs = 9999L
        )
        val updatedB2 = recalculated.first { it.billId == "b2" }
        assertEquals(0L, updatedB2.previousOutstandingPaise)
        assertEquals(450_000L, updatedB2.totalPayablePaise)
        assertEquals(450_000L, updatedB2.remainingAmountPaise)
        assertEquals("NOT_PAID", updatedB2.status)
    }

    @Test
    fun overlappingBillPeriodDetection_preventsDuplicateBilling() {
        val existing = listOf(
            sampleBill(
                billId = "b1",
                tenancyId = "t1",
                unitId = "u1",
                tenantId = "ten1",
                periodStart = "2026-09-05",
                periodEnd = "2026-12-04",
                rentPaise = 1_500_000L,
                electricityPaise = 100_000L,
                previousOutstandingPaise = 0L
            )
        )
        // Exact match overlaps
        assertTrue(BillingEngine.hasOverlappingBillPeriod(existing, "2026-09-05", "2026-12-04"))
        // Partial overlap at start or end overlaps
        assertTrue(BillingEngine.hasOverlappingBillPeriod(existing, "2026-10-05", "2026-11-04"))
        assertTrue(BillingEngine.hasOverlappingBillPeriod(existing, "2026-12-04", "2027-01-03"))
        // Adjacent non-overlapping period is valid
        assertFalse(BillingEngine.hasOverlappingBillPeriod(existing, "2026-12-05", "2027-01-04"))
        assertFalse(BillingEngine.hasOverlappingBillPeriod(existing, "2026-08-05", "2026-09-04"))
        // Excluding self allows editing
        assertFalse(BillingEngine.hasOverlappingBillPeriod(existing, "2026-09-05", "2026-12-04", excludeBillId = "b1"))
    }

    // -------------------------------------------------------------------------
    // Part 7: Automatic Bulk Room & Shop Creation
    // -------------------------------------------------------------------------

    @Test
    fun bulkUnitPreview_generatesLandlordPatternsAndMarksDuplicates() {
        val roomRows = BillingEngine.generateBulkUnitPreview(
            unitType = "ROOM",
            prefix = "Room 10",
            startingNumber = 1,
            count = 8,
            defaultMonthlyRentPaise = 500_000L,
            propertyElectricityRatePaise = 1_000L,
            existingUnitNames = setOf("Room 102", "room 105")
        )
        assertEquals(8, roomRows.size)
        assertEquals("Room 101", roomRows.first().unitName)
        assertEquals("Room 108", roomRows.last().unitName)
        assertTrue(roomRows[1].isDuplicate) // Room 102
        assertTrue(roomRows[4].isDuplicate) // Room 105 (case-insensitive)
        assertFalse(roomRows[0].isDuplicate)
        assertEquals(1_000L, roomRows[0].electricityRatePaise)

        val shopRows = BillingEngine.generateBulkUnitPreview(
            unitType = "SHOP",
            prefix = "Shop 10",
            startingNumber = 1,
            count = 5,
            defaultMonthlyRentPaise = 1_200_000L,
            propertyElectricityRatePaise = 1_200L,
            existingUnitNames = emptySet()
        )
        assertEquals(listOf("Shop 101", "Shop 102", "Shop 103", "Shop 104", "Shop 105"), shopRows.map { it.unitName })
    }

    // -------------------------------------------------------------------------
    // Part 11: Property-Level Effective-Dated Electricity Rate
    // -------------------------------------------------------------------------

    @Test
    fun propertyElectricityRate_resolvesEffectiveDatedWithoutMutatingPast() {
        val history = listOf(
            RateHistoryEntity(
                rateId = "r1",
                landlordId = "landlord_1",
                propertyId = "prop_1",
                unitId = null,
                rateType = "PROPERTY_DEFAULT",
                amountPaise = 900L, // ₹9/unit from Jan 1
                effectiveFrom = "2026-01-01",
                effectiveTo = "2026-05-31",
                createdAt = 1000L
            ),
            RateHistoryEntity(
                rateId = "r2",
                landlordId = "landlord_1",
                propertyId = "prop_1",
                unitId = null,
                rateType = "PROPERTY_DEFAULT",
                amountPaise = 1_100L, // ₹11/unit from Jun 1
                effectiveFrom = "2026-06-01",
                effectiveTo = null,
                createdAt = 2000L
            )
        )

        // Past reading in March resolves ₹9/unit
        val marchRate = BillingEngine.resolveEffectiveRatePaise(
            propertyId = "prop_1",
            unitId = "unit_101",
            asOfDateIso = "2026-03-15",
            rateHistory = history,
            unitFallbackRatePaise = 800L,
            propertyDefaultRatePaise = 1_100L
        )
        assertEquals(900L, marchRate)

        // Future reading in July resolves ₹11/unit
        val julyRate = BillingEngine.resolveEffectiveRatePaise(
            propertyId = "prop_1",
            unitId = "unit_101",
            asOfDateIso = "2026-07-05",
            rateHistory = history,
            unitFallbackRatePaise = 800L,
            propertyDefaultRatePaise = 1_100L
        )
        assertEquals(1_100L, julyRate)
    }

    // -------------------------------------------------------------------------
    // Part 6: Financial-Safe Payment Reversal Recalculation
    // -------------------------------------------------------------------------

    @Test
    fun recalculateTenancyBills_restoresBalancesAccuratelyAfterPaymentReversal() {
        val b1 = sampleBill(
            billId = "b1",
            tenancyId = "t1",
            unitId = "u1",
            tenantId = "ten1",
            periodStart = "2026-01-01",
            periodEnd = "2026-01-31",
            rentPaise = 500_000L,
            electricityPaise = 0L,
            previousOutstandingPaise = 0L
        )
        val b2 = sampleBill(
            billId = "b2",
            tenancyId = "t1",
            unitId = "u1",
            tenantId = "ten1",
            periodStart = "2026-02-01",
            periodEnd = "2026-02-28",
            rentPaise = 500_000L,
            electricityPaise = 0L,
            previousOutstandingPaise = 500_000L
        )
        // Only ₹2,000 remains allocated to b1 after reversing another payment
        val remainingAllocs = listOf(
            PaymentAllocationEntity(
                allocationId = "a1",
                landlordId = "landlord_1",
                paymentId = "p1",
                originalBillId = "b1",
                allocatedAmountPaise = 200_000L,
                createdAt = 100L
            )
        )
        val recalculated = BillingEngine.recalculateTenancyBills(listOf(b1, b2), remainingAllocs, nowMs = 9999L)
        val updatedB1 = recalculated.first { it.billId == "b1" }
        val updatedB2 = recalculated.first { it.billId == "b2" }

        assertEquals("PARTIALLY_PAID", updatedB1.status)
        assertEquals(200_000L, updatedB1.totalPaidPaise)
        assertEquals(300_000L, updatedB1.remainingAmountPaise)

        // b2 has ₹5,000 own + ₹3,000 remaining prior = ₹8,000 remaining, ₹2,000 effective paid
        assertEquals("PARTIALLY_PAID", updatedB2.status)
        assertEquals(200_000L, updatedB2.totalPaidPaise)
        assertEquals(800_000L, updatedB2.remainingAmountPaise)
    }

    private fun sampleTenancy(
        tenancyId: String,
        unitId: String,
        tenantId: String,
        moveInDate: String,
        monthlyRentPaise: Long
    ) = TenancyEntity(
        tenancyId = tenancyId,
        landlordId = "landlord_1",
        propertyId = "prop_1",
        unitId = unitId,
        tenantId = tenantId,
        moveInDate = moveInDate,
        moveOutDate = null,
        monthlyRentPaise = monthlyRentPaise,
        electricityRatePaise = 1_000L,
        initialMeterReading = 100L,
        depositAmountPaise = 0L,
        depositStatus = "UNPAID",
        tenancyStatus = "ACTIVE",
        createdAt = 1000L,
        updatedAt = 1000L
    )

    private fun sampleBill(
        billId: String,
        tenancyId: String,
        unitId: String,
        tenantId: String,
        periodStart: String,
        periodEnd: String,
        rentPaise: Long,
        electricityPaise: Long,
        previousOutstandingPaise: Long
    ): BillEntity {
        val current = rentPaise + electricityPaise
        val total = current + previousOutstandingPaise
        return BillEntity(
            billId = billId,
            landlordId = "landlord_1",
            billNumber = "BILL-$billId",
            propertyId = "prop_1",
            unitId = unitId,
            tenantId = tenantId,
            tenancyId = tenancyId,
            billingPeriodStart = periodStart,
            billingPeriodEnd = periodEnd,
            billDate = periodEnd,
            rentAmountPaise = rentPaise,
            electricityAmountPaise = electricityPaise,
            previousOutstandingPaise = previousOutstandingPaise,
            totalCurrentChargesPaise = current,
            totalPayablePaise = total,
            totalPaidPaise = 0L,
            remainingAmountPaise = total,
            status = "NOT_PAID",
            correctionVersion = 1,
            createdAt = 1000L,
            updatedAt = 1000L
        )
    }
}
