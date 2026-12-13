package com.thecorporatedeveloper.rentbillbook

import com.thecorporatedeveloper.rentbillbook.core.common.DateUtils
import com.thecorporatedeveloper.rentbillbook.core.common.MoneyFormatter
import com.thecorporatedeveloper.rentbillbook.core.common.TenantCommunicationHelper
import com.thecorporatedeveloper.rentbillbook.core.database.BillEntity
import com.thecorporatedeveloper.rentbillbook.core.database.MeterReadingEntity
import com.thecorporatedeveloper.rentbillbook.core.database.PaymentEntity
import com.thecorporatedeveloper.rentbillbook.core.database.PropertyEntity
import com.thecorporatedeveloper.rentbillbook.core.database.RateHistoryEntity
import com.thecorporatedeveloper.rentbillbook.core.database.TenancyEntity
import com.thecorporatedeveloper.rentbillbook.core.database.TenantEntity
import com.thecorporatedeveloper.rentbillbook.core.database.UnitEntity
import com.thecorporatedeveloper.rentbillbook.core.pdf.PdfExportService
import com.thecorporatedeveloper.rentbillbook.domain.usecase.BillingEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class BillingPeriodAndRateSyncTest {

    // -------------------------------------------------------------------------
    // TEST A: CUSTOM BILLING PERIOD DISPLAY & BILL PDF FILENAME
    // -------------------------------------------------------------------------

    @Test
    fun `testA_customPeriodDisplaysFullDateRangeAndGeneratesCustomBillPdfFilename`() {
        val uid = "landlord_a"
        val prop = sampleProperty(uid, "prop_1", "Jay Malhar Heights", defaultRatePaise = 1200L)
        val room101 = sampleUnit(uid, "u_101", prop.propertyId, "Room 101", "ROOM", ratePaise = 1200L)
        val shop01 = sampleUnit(uid, "u_s01", prop.propertyId, "Shop 01", "SHOP", ratePaise = 1200L)
        val dirtyUnit = sampleUnit(uid, "u_dirty", prop.propertyId, "Room 101/A:*?<>|", "ROOM", ratePaise = 1200L)

        // 3 Sep 2026 to 3 Dec 2026 (multi-month custom period)
        val customBill = sampleBill(
            uid = uid,
            id = "bill_custom_1",
            propId = prop.propertyId,
            unitId = room101.unitId,
            periodStart = "2026-09-03",
            periodEnd = "2026-12-03",
            billDate = "2026-12-10"
        )
        val customReading = sampleReading(
            uid = uid,
            id = "rd_custom_1",
            propId = prop.propertyId,
            unitId = room101.unitId,
            tenancyId = customBill.tenancyId,
            prev = 1000L,
            curr = 1120L,
            ratePaise = 1200L,
            readingDate = "2026-12-10",
            periodStart = "2026-09-03",
            periodEnd = "2026-12-03",
            billId = customBill.billId
        )

        // Must NOT be treated as a single regular monthly cycle
        assertFalse(DateUtils.isRegularMonthlyPeriod(customBill.billingPeriodStart, customBill.billingPeriodEnd))

        // Full billing period display across Bills tab, Electricity tab, Bill Details, PDFs, etc.
        assertEquals(
            "3 Sep 2026 – 3 Dec 2026",
            DateUtils.formatStoredBillPeriodLabel(customBill.billingPeriodStart, customBill.billingPeriodEnd, Locale.ENGLISH)
        )
        assertEquals(
            "3 Sep 2026 – 3 Dec 2026",
            DateUtils.formatBillPeriodSummaryLabel(
                billingPeriodStart = customBill.billingPeriodStart,
                billingPeriodEnd = customBill.billingPeriodEnd,
                fallbackDateIso = customBill.billDate,
                locale = Locale.ENGLISH
            )
        )
        assertEquals(
            "3 Sep 2026 – 3 Dec 2026",
            DateUtils.formatBillPeriodSummaryLabel(
                billingPeriodStart = customReading.billingPeriodStart,
                billingPeriodEnd = customReading.billingPeriodEnd,
                fallbackDateIso = customReading.readingDate,
                locale = Locale.ENGLISH
            )
        )

        // Bill PDF filename for 3 Sep 2026 - 3 Dec 2026
        assertEquals(
            "Bill_Room-101_3Sep-to-3Dec-2026.pdf",
            PdfExportService.buildBillPdfFileName(customBill, room101, prop, listOf(room101, shop01), listOf(prop))
        )

        // Quarterly custom period for Shop 01: 1 Jan 2027 - 31 Mar 2027
        val shopCustomBill = sampleBill(
            uid = uid,
            id = "bill_custom_shop",
            propId = prop.propertyId,
            unitId = shop01.unitId,
            periodStart = "2027-01-01",
            periodEnd = "2027-03-31",
            billDate = "2027-04-02"
        )
        assertEquals(
            "1 Jan 2027 – 31 Mar 2027",
            DateUtils.formatStoredBillPeriodLabel(shopCustomBill.billingPeriodStart, shopCustomBill.billingPeriodEnd, Locale.ENGLISH)
        )
        assertEquals(
            "Bill_Shop-01_1Jan-to-31Mar-2027.pdf",
            PdfExportService.buildBillPdfFileName(shopCustomBill, shop01, prop, listOf(room101, shop01), listOf(prop))
        )

        // Cross-year custom period: 3 Nov 2026 - 3 Feb 2027
        val crossYearBill = sampleBill(
            uid = uid,
            id = "bill_cross_year",
            propId = prop.propertyId,
            unitId = room101.unitId,
            periodStart = "2026-11-03",
            periodEnd = "2027-02-03",
            billDate = "2027-02-05"
        )
        assertEquals(
            "3 Nov 2026 – 3 Feb 2027",
            DateUtils.formatStoredBillPeriodLabel(crossYearBill.billingPeriodStart, crossYearBill.billingPeriodEnd, Locale.ENGLISH)
        )
        assertEquals(
            "Bill_Room-101_3Nov-2026-to-3Feb-2027.pdf",
            PdfExportService.buildBillPdfFileName(crossYearBill, room101, prop, listOf(room101), listOf(prop))
        )

        // Special characters in unit name are sanitized cleanly
        val dirtyBill = customBill.copy(billId = "bill_dirty", unitId = dirtyUnit.unitId)
        val sanitizedFileName = PdfExportService.buildBillPdfFileName(dirtyBill, dirtyUnit, prop, listOf(dirtyUnit), listOf(prop))
        assertEquals("Bill_Room-101-A_3Sep-to-3Dec-2026.pdf", sanitizedFileName)
        assertFalse(sanitizedFileName.contains("/"))
        assertFalse(sanitizedFileName.contains(":"))
        assertFalse(sanitizedFileName.contains("*"))

        // WhatsApp bill share caption includes the complete custom period
        val billMessage = TenantCommunicationHelper.buildBillShareMessage(
            billNumber = customBill.billNumber,
            unitName = room101.unitName,
            propertyName = prop.propertyName,
            tenantName = "Mangesh Patil",
            periodLabel = DateUtils.formatStoredBillPeriodLabel(customBill.billingPeriodStart, customBill.billingPeriodEnd, Locale.ENGLISH),
            totalPayableText = MoneyFormatter.formatRupees(customBill.totalPayablePaise),
            remainingText = MoneyFormatter.formatRupees(customBill.remainingAmountPaise)
        )
        assertTrue(billMessage.contains("Billing Period: 3 Sep 2026 – 3 Dec 2026"))
    }

    // -------------------------------------------------------------------------
    // TEST B: RECEIPT PDF FILENAME (BILL PERIOD + SEQUENTIAL NUMBERING) & CAPTION
    // -------------------------------------------------------------------------

    @Test
    fun `testB_receiptFilenameUsesAssociatedCustomBillPeriodNotPaymentDateAndSupportsSequentialReceipts`() {
        val uid = "landlord_b"
        val prop = sampleProperty(uid, "prop_1", "Jay Malhar Heights", defaultRatePaise = 1200L)
        val room101 = sampleUnit(uid, "u_101", prop.propertyId, "Room 101", "ROOM", ratePaise = 1200L)
        val customBill = sampleBill(
            uid = uid,
            id = "bill_custom_1",
            propId = prop.propertyId,
            unitId = room101.unitId,
            periodStart = "2026-09-03",
            periodEnd = "2026-12-03",
            billDate = "2026-12-04"
        )

        // Payments recorded in January 2027 (different month/year from bill period!)
        val p1 = samplePayment(uid, "pay_1", customBill.billId, room101.unitId, 500_000L, "2027-01-05", 1000L)
        val p2 = samplePayment(uid, "pay_2", customBill.billId, room101.unitId, 700_000L, "2027-01-18", 2000L)
        val allPayments = listOf(p1, p2)
        val allBills = listOf(customBill)

        val seq1 = PdfExportService.computeReceiptSequenceForBill(p1, customBill, allPayments, allBills)
        val seq2 = PdfExportService.computeReceiptSequenceForBill(p2, customBill, allPayments, allBills)
        assertEquals(1, seq1)
        assertEquals(2, seq2)

        val receipt1Name = PdfExportService.buildReceiptPdfFileName(
            payment = p1,
            bill = customBill,
            unit = room101,
            property = prop,
            sequenceNumber = seq1,
            allUnits = listOf(room101),
            allProperties = listOf(prop)
        )
        val receipt2Name = PdfExportService.buildReceiptPdfFileName(
            payment = p2,
            bill = customBill,
            unit = room101,
            property = prop,
            sequenceNumber = seq2,
            allUnits = listOf(room101),
            allProperties = listOf(prop)
        )

        // Must use bill period (3Sep-to-3Dec-2026), NEVER payment date (Jan-2027)
        assertEquals("Receipt_Room-101_3Sep-to-3Dec-2026_01.pdf", receipt1Name)
        assertEquals("Receipt_Room-101_3Sep-to-3Dec-2026_02.pdf", receipt2Name)
        assertNotEquals(receipt1Name, receipt2Name)

        // WhatsApp receipt share message includes the associated custom billing period
        val receiptMsg = TenantCommunicationHelper.buildReceiptShareMessage(
            receiptNumber = "RBR-2027-0001",
            unitName = room101.unitName,
            propertyName = prop.propertyName,
            tenantName = "Mangesh Patil",
            amountText = MoneyFormatter.formatRupees(p1.amountPaise),
            paymentDateText = DateUtils.formatDisplayDate(p1.paymentDate, Locale.ENGLISH),
            paymentMethod = p1.paymentMethod,
            periodLabel = DateUtils.formatStoredBillPeriodLabel(customBill.billingPeriodStart, customBill.billingPeriodEnd, Locale.ENGLISH)
        )
        assertTrue(receiptMsg.contains("Billing Period: 3 Sep 2026 – 3 Dec 2026"))
    }

    // -------------------------------------------------------------------------
    // TEST C: ELECTRICITY RATE SYNCHRONIZATION ACROSS PROPERTY, ROOMS & TENANTS
    // -------------------------------------------------------------------------

    @Test
    fun `testC_updatingPropertyElectricityRateFromZeroToTwelvePropagatesToAllRoomsShopsAndActiveTenants`() {
        val uid = "landlord_c"
        val propA = sampleProperty(uid, "prop_a", "Jay Malhar Heights", defaultRatePaise = 1200L)
        val propB = sampleProperty(uid, "prop_b", "Other Plaza", defaultRatePaise = 900L)

        // Simulate rooms/shops created when property rate was ₹0/unit (including a stale 0L unit-specific history entry)
        val staleUnitRate = RateHistoryEntity(
            rateId = "rate_unit_old",
            landlordId = uid,
            propertyId = propA.propertyId,
            unitId = "u_101",
            rateType = "UNIT_SPECIFIC",
            amountPaise = 0L,
            effectiveFrom = "2026-08-01",
            createdAt = 1000L
        )
        val updatedPropertyRate = RateHistoryEntity(
            rateId = "rate_prop_new",
            landlordId = uid,
            propertyId = propA.propertyId,
            unitId = null,
            rateType = "PROPERTY_DEFAULT",
            amountPaise = 1200L,
            effectiveFrom = "2026-12-01",
            createdAt = 5000L
        )
        val otherPropertyRate = RateHistoryEntity(
            rateId = "rate_prop_b",
            landlordId = uid,
            propertyId = propB.propertyId,
            unitId = null,
            rateType = "PROPERTY_DEFAULT",
            amountPaise = 900L,
            effectiveFrom = "2026-08-01",
            createdAt = 1500L
        )
        val history = listOf(staleUnitRate, updatedPropertyRate, otherPropertyRate)

        // Property details current rate resolves to ₹12/unit
        assertEquals(1200L, BillingEngine.resolvePropertyCurrentRatePaise(propA, history, "2026-12-10"))

        // Room 101 (even with stale 0L unit fallback & older 0L unit history) resolves ₹12/unit
        assertEquals(
            1200L,
            BillingEngine.resolveEffectiveRatePaise(
                propertyId = propA.propertyId,
                unitId = "u_101",
                asOfDateIso = "2026-12-10",
                rateHistory = history,
                unitFallbackRatePaise = 0L,
                propertyDefaultRatePaise = propA.defaultElectricityRatePaise
            )
        )

        // Room 102 and Shop 01 under the same property also immediately resolve ₹12/unit
        listOf("u_102", "u_shop_01").forEach { unitId ->
            assertEquals(
                1200L,
                BillingEngine.resolveEffectiveRatePaise(
                    propertyId = propA.propertyId,
                    unitId = unitId,
                    asOfDateIso = "2026-12-10",
                    rateHistory = history,
                    unitFallbackRatePaise = 0L,
                    propertyDefaultRatePaise = propA.defaultElectricityRatePaise
                )
            )
        }

        // Another property remains completely isolated at ₹9/unit
        assertEquals(
            900L,
            BillingEngine.resolveEffectiveRatePaise(
                propertyId = propB.propertyId,
                unitId = "u_b1",
                asOfDateIso = "2026-12-10",
                rateHistory = history,
                unitFallbackRatePaise = 900L,
                propertyDefaultRatePaise = propB.defaultElectricityRatePaise
            )
        )

        // Even when no RateHistory entry exists yet (legacy DB), PropertyEntity.defaultElectricityRatePaise propagates over 0L fallback
        assertEquals(
            1200L,
            BillingEngine.resolveEffectiveRatePaise(
                propertyId = propA.propertyId,
                unitId = "u_101",
                asOfDateIso = "2026-12-10",
                rateHistory = emptyList(),
                unitFallbackRatePaise = 0L,
                propertyDefaultRatePaise = 1200L
            )
        )
    }

    // -------------------------------------------------------------------------
    // TEST D: HISTORICAL BILL PROTECTION & FUTURE EFFECTIVE-DATED RATES
    // -------------------------------------------------------------------------

    @Test
    fun `testD_historicalBillsAndReadingsRetainOriginalRateWhileFutureReadingsUseNewRate`() {
        val uid = "landlord_d"
        val prop = sampleProperty(uid, "prop_1", "Jay Malhar Heights", defaultRatePaise = 1200L)
        val history = listOf(
            RateHistoryEntity(
                rateId = "r_old",
                landlordId = uid,
                propertyId = prop.propertyId,
                unitId = null,
                rateType = "PROPERTY_DEFAULT",
                amountPaise = 0L,
                effectiveFrom = "2026-08-01",
                createdAt = 1000L
            ),
            RateHistoryEntity(
                rateId = "r_dec",
                landlordId = uid,
                propertyId = prop.propertyId,
                unitId = null,
                rateType = "PROPERTY_DEFAULT",
                amountPaise = 1200L,
                effectiveFrom = "2026-12-01",
                createdAt = 2000L
            ),
            RateHistoryEntity(
                rateId = "r_future",
                landlordId = uid,
                propertyId = prop.propertyId,
                unitId = null,
                rateType = "PROPERTY_DEFAULT",
                amountPaise = 1500L,
                effectiveFrom = "2027-01-01",
                createdAt = 3000L
            )
        )

        // Historical reading & bill created in November 2026 at ₹0/unit stay immutable
        val historicalRate = BillingEngine.resolveEffectiveRatePaise(
            propertyId = prop.propertyId,
            unitId = "u_101",
            asOfDateIso = "2026-11-15",
            rateHistory = history,
            unitFallbackRatePaise = 0L,
            propertyDefaultRatePaise = prop.defaultElectricityRatePaise
        )
        assertEquals(0L, historicalRate)
        val historicalCalc = BillingEngine.calculateElectricity(1000L, 1080L, historicalRate).getOrThrow()
        assertEquals(80L, historicalCalc.unitsConsumed)
        assertEquals(0L, historicalCalc.amountPaise)

        // Current reading in December 2026 uses ₹12/unit (does NOT prematurely use Jan 2027 ₹15/unit!)
        val decRate = BillingEngine.resolveEffectiveRatePaise(
            propertyId = prop.propertyId,
            unitId = "u_101",
            asOfDateIso = "2026-12-15",
            rateHistory = history,
            unitFallbackRatePaise = 0L,
            propertyDefaultRatePaise = prop.defaultElectricityRatePaise
        )
        assertEquals(1200L, decRate)
        val decCalc = BillingEngine.calculateElectricity(1080L, 1130L, decRate).getOrThrow()
        assertEquals(50L, decCalc.unitsConsumed)
        assertEquals(60_000L, decCalc.amountPaise) // 50 * ₹12 = ₹600

        // Future reading in January 2027 picks up scheduled ₹15/unit
        val janRate = BillingEngine.resolveEffectiveRatePaise(
            propertyId = prop.propertyId,
            unitId = "u_101",
            asOfDateIso = "2027-01-05",
            rateHistory = history,
            unitFallbackRatePaise = 1200L,
            propertyDefaultRatePaise = prop.defaultElectricityRatePaise
        )
        assertEquals(1500L, janRate)
    }

    // -------------------------------------------------------------------------
    // TEST E: REGRESSION — REGULAR MONTHLY BILLS, RECEIPTS & BULK BILL PREVIEW
    // -------------------------------------------------------------------------

    @Test
    fun `testE_regularMonthlyBillsKeepExistingFormatAndBulkBillingUsesSyncedPropertyRate`() {
        val uid = "landlord_e"
        val prop = sampleProperty(uid, "prop_1", "Jay Malhar Heights", defaultRatePaise = 1200L)
        val room101 = sampleUnit(uid, "u_101", prop.propertyId, "Room 101", "ROOM", ratePaise = 1200L)
        val shop01 = sampleUnit(uid, "u_s01", prop.propertyId, "Shop 1", "SHOP", ratePaise = 1200L)

        // Single calendar month bill: 2026-11-01 to 2026-11-30 (stored inclusive of Nov 1..Dec 1 cycle)
        val monthlyCalBill = sampleBill(
            uid = uid,
            id = "bill_m1",
            propId = prop.propertyId,
            unitId = room101.unitId,
            periodStart = "2026-11-01",
            periodEnd = "2026-11-30",
            billDate = "2026-12-01"
        )
        assertTrue(DateUtils.isRegularMonthlyPeriod(monthlyCalBill.billingPeriodStart, monthlyCalBill.billingPeriodEnd))
        assertEquals(
            "Nov 2026",
            DateUtils.formatBillPeriodSummaryLabel(monthlyCalBill.billingPeriodStart, monthlyCalBill.billingPeriodEnd, locale = Locale.ENGLISH)
        )
        assertEquals(
            "Bill_Room-101_Dec-2026.pdf",
            PdfExportService.buildBillPdfFileName(monthlyCalBill, room101, prop, listOf(room101, shop01), listOf(prop))
        )

        val monthlyPay = samplePayment(uid, "pay_m1", monthlyCalBill.billId, room101.unitId, 600_000L, "2026-12-05", 1000L)
        assertEquals(
            "Receipt_Room-101_Dec-2026_01.pdf",
            PdfExportService.buildReceiptPdfFileName(monthlyPay, monthlyCalBill, room101, prop, 1, listOf(room101, shop01), listOf(prop))
        )

        // Regular mid-month anniversary bill: 2026-10-15 to 2026-11-14
        val annivBill = sampleBill(
            uid = uid,
            id = "bill_m2",
            propId = prop.propertyId,
            unitId = room101.unitId,
            periodStart = "2026-10-15",
            periodEnd = "2026-11-14",
            billDate = "2026-11-15"
        )
        assertTrue(DateUtils.isRegularMonthlyPeriod(annivBill.billingPeriodStart, annivBill.billingPeriodEnd))
        assertEquals(
            "15 Oct – 15 Nov 2026",
            DateUtils.formatStoredBillPeriodLabel(annivBill.billingPeriodStart, annivBill.billingPeriodEnd, Locale.ENGLISH)
        )
        assertEquals(
            "Bill_Room-101_Nov-2026.pdf",
            PdfExportService.buildBillPdfFileName(annivBill, room101, prop, listOf(room101, shop01), listOf(prop))
        )

        // Bulk bill preview across Room 101 + Shop 1 uses readings recorded at synced ₹12/unit
        val t1 = sampleTenant(uid, "ten_1", "Mangesh Patil")
        val t2 = sampleTenant(uid, "ten_2", "Suresh Kulkarni")
        val tcy1 = sampleTenancy(uid, "tcy_1", prop.propertyId, room101.unitId, t1.tenantId, "2026-08-01", 600_000L, 1200L)
        val tcy2 = sampleTenancy(uid, "tcy_2", prop.propertyId, shop01.unitId, t2.tenantId, "2026-08-01", 900_000L, 1200L)
        val r1 = sampleReading(uid, "rd_1", prop.propertyId, room101.unitId, tcy1.tenancyId, 100L, 150L, 1200L, "2026-12-01", "2026-11-01", "2026-11-30", null)
        val r2 = sampleReading(uid, "rd_2", prop.propertyId, shop01.unitId, tcy2.tenancyId, 500L, 600L, 1200L, "2026-12-01", "2026-11-01", "2026-11-30", null)

        val preview = BillingEngine.buildBulkBillPreview(
            propertyId = prop.propertyId,
            yearMonth = "2026-11",
            units = listOf(room101, shop01),
            tenants = mapOf(t1.tenantId to t1, t2.tenantId to t2),
            tenancies = listOf(tcy1, tcy2),
            readings = listOf(r1, r2),
            bills = emptyList(),
            allocations = emptyList()
        )
        assertEquals(2, preview.billsToGenerateCount)
        val byUnit = preview.items.associateBy { it.unit.unitId }
        assertEquals(660_000L, byUnit[room101.unitId]?.estimatedTotalPaise) // ₹6,000 rent + 50*₹12 = ₹6,600
        assertEquals(1_020_000L, byUnit[shop01.unitId]?.estimatedTotalPaise) // ₹9,000 rent + 100*₹12 = ₹10,200
    }

    // -------------------------------------------------------------------------
    // HELPERS
    // -------------------------------------------------------------------------

    private fun sampleProperty(uid: String, id: String, name: String, defaultRatePaise: Long) = PropertyEntity(
        propertyId = id,
        landlordId = uid,
        propertyName = name,
        address = "Pune",
        propertyType = "Residential",
        totalUnits = 4,
        floorCount = 2,
        defaultElectricityRatePaise = defaultRatePaise,
        photoPath = null,
        notes = null,
        createdAt = 1000L,
        updatedAt = 1000L,
        isActive = true
    )

    private fun sampleUnit(uid: String, id: String, propId: String, name: String, type: String, ratePaise: Long) = UnitEntity(
        unitId = id,
        landlordId = uid,
        propertyId = propId,
        unitName = name,
        unitType = type,
        floor = "1st",
        monthlyRentPaise = 600_000L,
        electricityRatePaise = ratePaise,
        meterApplicable = true,
        meterNumber = "M-$id",
        occupancyStatus = "OCCUPIED",
        notes = null,
        createdAt = 1000L,
        updatedAt = 1000L
    )

    private fun sampleTenant(uid: String, id: String, name: String) = TenantEntity(
        tenantId = id,
        landlordId = uid,
        fullName = name,
        mobileNumber = "9876543210",
        tenantType = "INDIVIDUAL",
        memberCount = 1,
        profilePhotoPath = null,
        notes = null,
        createdAt = 1000L,
        updatedAt = 1000L
    )

    private fun sampleTenancy(
        uid: String,
        id: String,
        propId: String,
        unitId: String,
        tenantId: String,
        moveInDate: String,
        rentPaise: Long,
        ratePaise: Long
    ) = TenancyEntity(
        tenancyId = id,
        landlordId = uid,
        propertyId = propId,
        unitId = unitId,
        tenantId = tenantId,
        moveInDate = moveInDate,
        monthlyRentPaise = rentPaise,
        electricityRatePaise = ratePaise,
        initialMeterReading = 100L,
        depositAmountPaise = 0L,
        tenancyStatus = "ACTIVE",
        createdAt = 1000L,
        updatedAt = 1000L
    )

    private fun sampleReading(
        uid: String,
        id: String,
        propId: String,
        unitId: String,
        tenancyId: String,
        prev: Long,
        curr: Long,
        ratePaise: Long,
        readingDate: String,
        periodStart: String?,
        periodEnd: String?,
        billId: String?
    ) = MeterReadingEntity(
        readingId = id,
        landlordId = uid,
        propertyId = propId,
        unitId = unitId,
        tenancyId = tenancyId,
        previousReading = prev,
        currentReading = curr,
        unitsConsumed = curr - prev,
        ratePaise = ratePaise,
        electricityAmountPaise = (curr - prev) * ratePaise,
        readingDate = readingDate,
        billId = billId,
        createdAt = 1000L,
        billingPeriodStart = periodStart,
        billingPeriodEnd = periodEnd
    )

    private fun sampleBill(
        uid: String,
        id: String,
        propId: String,
        unitId: String,
        periodStart: String,
        periodEnd: String,
        billDate: String
    ) = BillEntity(
        billId = id,
        landlordId = uid,
        billNumber = "RBB-2026-0001",
        propertyId = propId,
        unitId = unitId,
        tenantId = "ten_1",
        tenancyId = "tcy_1",
        billingPeriodStart = periodStart,
        billingPeriodEnd = periodEnd,
        billDate = billDate,
        rentAmountPaise = 1_200_000L,
        electricityAmountPaise = 144_000L,
        previousOutstandingPaise = 0L,
        totalCurrentChargesPaise = 1_344_000L,
        totalPayablePaise = 1_344_000L,
        totalPaidPaise = 0L,
        remainingAmountPaise = 1_344_000L,
        status = "NOT_PAID",
        calculationSnapshot = null,
        correctionVersion = 1,
        createdAt = 1000L,
        updatedAt = 1000L
    )

    private fun samplePayment(
        uid: String,
        id: String,
        billId: String,
        unitId: String,
        amountPaise: Long,
        paymentDate: String,
        createdAt: Long
    ) = PaymentEntity(
        paymentId = id,
        landlordId = uid,
        paymentNumber = "PAY-$id",
        tenantId = "ten_1",
        unitId = unitId,
        billId = billId,
        amountPaise = amountPaise,
        paymentMethod = "UPI",
        paymentDate = paymentDate,
        recordedAt = "${paymentDate}T10:00:00Z",
        transactionReference = "TXN-$id",
        notes = null,
        proofDocumentId = null,
        syncStatus = "SYNCED",
        paymentStatus = "ACCEPTED",
        receiptId = "rcp_$id",
        idempotencyKey = "idem_$id",
        createdAt = createdAt
    )
}
