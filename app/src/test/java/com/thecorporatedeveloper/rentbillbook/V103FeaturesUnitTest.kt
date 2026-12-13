package com.thecorporatedeveloper.rentbillbook

import com.thecorporatedeveloper.rentbillbook.core.database.BillEntity
import com.thecorporatedeveloper.rentbillbook.core.database.PropertyEntity
import com.thecorporatedeveloper.rentbillbook.core.database.TenancyEntity
import com.thecorporatedeveloper.rentbillbook.core.database.TenantEntity
import com.thecorporatedeveloper.rentbillbook.core.database.UnitEntity
import com.thecorporatedeveloper.rentbillbook.domain.model.BulkTenantRowError
import com.thecorporatedeveloper.rentbillbook.domain.model.BulkTenantRowInput
import com.thecorporatedeveloper.rentbillbook.domain.usecase.BillingEngine
import com.thecorporatedeveloper.rentbillbook.domain.usecase.BulkTenantValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Comprehensive JVM unit test suite for RentBillBook v1.0.3:
 * 1. Tenancy monthly rent <-> Room default monthly rent synchronization
 * 2. Bulk Add Tenants validation, Indian mobile normalization, and duplicate rejection
 */
class V103FeaturesUnitTest {

    private val landlordId = "landlord_test"
    private val property = PropertyEntity(
        propertyId = "prop_1",
        landlordId = landlordId,
        propertyName = "Sunrise Residency",
        propertyType = "RESIDENTIAL",
        address = "Pune, MH",
        totalUnits = 2,
        defaultElectricityRatePaise = 1200L, // ₹12/unit
        createdAt = 1000L,
        updatedAt = 1000L
    )
    private val room101 = UnitEntity(
        unitId = "unit_101",
        landlordId = landlordId,
        propertyId = property.propertyId,
        unitName = "Room 101",
        unitType = "ROOM",
        floor = "1st Floor",
        monthlyRentPaise = 400000L, // ₹4,000
        electricityRatePaise = 1200L,
        meterApplicable = true,
        meterNumber = "M-101",
        occupancyStatus = "OCCUPIED",
        notes = null,
        createdAt = 1000L,
        updatedAt = 1000L
    )
    private val room102 = UnitEntity(
        unitId = "unit_102",
        landlordId = landlordId,
        propertyId = property.propertyId,
        unitName = "Room 102",
        unitType = "ROOM",
        floor = "1st Floor",
        monthlyRentPaise = 500000L, // ₹5,000
        electricityRatePaise = 1200L,
        meterApplicable = true,
        meterNumber = "M-102",
        occupancyStatus = "OCCUPIED",
        notes = null,
        createdAt = 1000L,
        updatedAt = 1000L
    )
    private val tenantMangesh = TenantEntity(
        tenantId = "ten_1",
        landlordId = landlordId,
        fullName = "Mangesh Patil",
        mobileNumber = "9823045123",
        tenantType = "INDIVIDUAL",
        memberCount = 1,
        profilePhotoPath = null,
        notes = null,
        createdAt = 1000L,
        updatedAt = 1000L
    )
    private val tenancy101 = TenancyEntity(
        tenancyId = "tcy_101",
        landlordId = landlordId,
        propertyId = property.propertyId,
        unitId = room101.unitId,
        tenantId = tenantMangesh.tenantId,
        moveInDate = "2026-08-01",
        moveOutDate = null,
        monthlyRentPaise = 400000L, // ₹4,000
        electricityRatePaise = 1200L,
        initialMeterReading = 100L,
        initialReadingDocumentId = null,
        depositAmountPaise = 1000000L,
        depositReceivedDate = "2026-08-01",
        depositStatus = "PAID",
        tenancyStatus = "ACTIVE",
        notes = null,
        createdAt = 1000L,
        updatedAt = 1000L
    )
    private val tenancy102 = TenancyEntity(
        tenancyId = "tcy_102",
        landlordId = landlordId,
        propertyId = property.propertyId,
        unitId = room102.unitId,
        tenantId = tenantMangesh.tenantId,
        moveInDate = "2026-08-01",
        moveOutDate = null,
        monthlyRentPaise = 500000L,
        electricityRatePaise = 1200L,
        initialMeterReading = 200L,
        initialReadingDocumentId = null,
        depositAmountPaise = 1000000L,
        depositReceivedDate = "2026-08-01",
        depositStatus = "PAID",
        tenancyStatus = "ACTIVE",
        notes = null,
        createdAt = 1000L,
        updatedAt = 1000L
    )

    // --- FEATURE 1: RENT SYNCHRONIZATION TESTS ---

    @Test
    fun `active tenancy rent update from 4000 to 7000 synchronizes room default monthly rent`() {
        val updatedTenancy = tenancy101.copy(monthlyRentPaise = 700000L, updatedAt = 2000L)
        val syncedRent = BillingEngine.resolveSynchronizedUnitRentPaise(
            targetUnit = room101,
            updatedTenancy = updatedTenancy,
            currentActiveTenancyForUnit = tenancy101
        )
        assertEquals(700000L, syncedRent)

        // Next bill drafted after rent update uses ₹7,000 without modifying historical bills
        val historicalBill = BillEntity(
            billId = "bill_old",
            landlordId = landlordId,
            billNumber = "RBB-2026-0001",
            propertyId = property.propertyId,
            unitId = room101.unitId,
            tenancyId = tenancy101.tenancyId,
            tenantId = tenantMangesh.tenantId,
            billingPeriodStart = "2026-08-01",
            billingPeriodEnd = "2026-08-31",
            billDate = "2026-09-01",
            rentAmountPaise = 400000L,
            electricityAmountPaise = 0L,
            previousOutstandingPaise = 0L,
            totalCurrentChargesPaise = 400000L,
            totalPayablePaise = 400000L,
            totalPaidPaise = 400000L,
            remainingAmountPaise = 0L,
            status = "PAID",
            createdAt = 1500L,
            updatedAt = 1500L
        )
        val nextDraft = BillingEngine.draftBillForPeriod(
            tenancy = updatedTenancy,
            periodStart = "2026-09-01",
            periodEnd = "2026-09-30",
            electricityAmountPaise = 0L,
            existingTenancyBills = listOf(historicalBill),
            allocations = emptyList()
        )
        assertEquals(700000L, nextDraft.rentAmountPaise)
        assertEquals(400000L, historicalBill.rentAmountPaise)
    }

    @Test
    fun `moved out or non-authoritative tenancy never overwrites room default rent or other rooms`() {
        val movedOutTenancy = tenancy101.copy(tenancyStatus = "MOVED_OUT", monthlyRentPaise = 300000L)
        assertNull(
            BillingEngine.resolveSynchronizedUnitRentPaise(
                targetUnit = room101,
                updatedTenancy = movedOutTenancy,
                currentActiveTenancyForUnit = tenancy101
            )
        )

        // Older tenancy for room101 must NOT overwrite if a newer active tenancy owns room101
        val newerActiveTenancy = tenancy101.copy(tenancyId = "tcy_newer", monthlyRentPaise = 800000L)
        assertNull(
            BillingEngine.resolveSynchronizedUnitRentPaise(
                targetUnit = room101,
                updatedTenancy = tenancy101.copy(monthlyRentPaise = 450000L),
                currentActiveTenancyForUnit = newerActiveTenancy
            )
        )

        // Room 101 tenancy must NEVER sync to Room 102
        assertNull(
            BillingEngine.resolveSynchronizedUnitRentPaise(
                targetUnit = room102,
                updatedTenancy = tenancy101.copy(monthlyRentPaise = 700000L),
                currentActiveTenancyForUnit = tenancy102
            )
        )
    }

    // --- FEATURE 2: BULK ADD TENANTS TESTS ---

    @Test
    fun `bulk add tenants validates 10 valid tenants and normalizes Indian mobile formats`() {
        val rows = (0 until 10).map { i ->
            val mobile = when (i % 3) {
                0 -> "+91 98230 1000$i"
                1 -> "0982301000$i"
                else -> "982301000$i"
            }
            BulkTenantRowInput(
                rowId = "row_$i",
                fullName = "Tenant ${i + 1}",
                mobileNumber = mobile
            )
        }
        val validated = BulkTenantValidator.validateBatch(rows, existingTenants = emptyList())
        assertEquals(10, validated.size)
        assertTrue(validated.all { it.isValid })
        assertEquals("9823010000", validated[0].formattedMobile)
        assertEquals("9823010001", validated[1].formattedMobile)
        assertEquals("9823010002", validated[2].formattedMobile)
    }

    @Test
    fun `bulk add tenants rejects invalid mobiles, intra-batch duplicates, and existing DB duplicates`() {
        val rows = listOf(
            BulkTenantRowInput("r1", "Valid One", "9876543210"),
            BulkTenantRowInput("r2", "Dup In Batch", "+91 98765 43210"),
            BulkTenantRowInput("r3", "Dup Existing DB", "09823045123"),
            BulkTenantRowInput("r4", "Invalid Short", "98765"),
            BulkTenantRowInput("r5", "Invalid Prefix", "4123456789"),
            BulkTenantRowInput("r6", "   ", "9811122233"),
            BulkTenantRowInput("r7", "No Mobile", "")
        )
        val validated = BulkTenantValidator.validateBatch(rows, existingTenants = listOf(tenantMangesh))
        assertEquals(BulkTenantRowError.NONE, validated[0].error)
        assertEquals(BulkTenantRowError.DUPLICATE_IN_BATCH, validated[1].error)
        assertEquals("Valid One", validated[1].duplicateWithName)
        assertEquals(BulkTenantRowError.DUPLICATE_EXISTING, validated[2].error)
        assertEquals("Mangesh Patil", validated[2].duplicateWithName)
        assertEquals(BulkTenantRowError.INVALID_MOBILE, validated[3].error)
        assertEquals(BulkTenantRowError.INVALID_MOBILE, validated[4].error)
        assertEquals(BulkTenantRowError.EMPTY_NAME, validated[5].error)
        assertEquals(BulkTenantRowError.EMPTY_MOBILE, validated[6].error)
    }
}
