package com.thecorporatedeveloper.rentbillbook

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.thecorporatedeveloper.rentbillbook.core.common.DateUtils
import com.thecorporatedeveloper.rentbillbook.core.database.BillEntity
import com.thecorporatedeveloper.rentbillbook.core.database.DepositEntity
import com.thecorporatedeveloper.rentbillbook.core.database.MeterReadingEntity
import com.thecorporatedeveloper.rentbillbook.core.database.RentBillBookDatabase
import com.thecorporatedeveloper.rentbillbook.core.database.TenancyEntity
import com.thecorporatedeveloper.rentbillbook.core.firebase.FirestoreSyncService
import com.thecorporatedeveloper.rentbillbook.core.pdf.PdfExportService
import com.thecorporatedeveloper.rentbillbook.core.reminder.MonthlyReminderScheduler
import com.thecorporatedeveloper.rentbillbook.core.reminder.ReminderEngine
import com.thecorporatedeveloper.rentbillbook.core.security.PinSecurityManager
import com.thecorporatedeveloper.rentbillbook.data.repository.RentBillBookRepository
import com.thecorporatedeveloper.rentbillbook.domain.model.BulkEligibilityStatus
import com.thecorporatedeveloper.rentbillbook.domain.model.DepositStatus
import com.thecorporatedeveloper.rentbillbook.domain.model.TenantType
import com.thecorporatedeveloper.rentbillbook.domain.usecase.BillingEngine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FeatureUpdate7VerificationTest {

    private lateinit var context: Context
    private lateinit var db: RentBillBookDatabase
    private lateinit var securityManager: PinSecurityManager
    private lateinit var repository: RentBillBookRepository
    private lateinit var pdfService: PdfExportService

    @Before
    fun setUp() {
        MonthlyReminderScheduler.testWorkEnqueueHook = { _, _, _ -> }
        context = ApplicationProvider.getApplicationContext()
        File(context.cacheDir, "exports").deleteRecursively()
        db = Room.inMemoryDatabaseBuilder(context, RentBillBookDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        securityManager = PinSecurityManager(context)
        val syncService = FirestoreSyncService(context, db)
        repository = RentBillBookRepository(context, db, syncService, securityManager)
        pdfService = PdfExportService(context)
    }

    @After
    fun tearDown() {
        MonthlyReminderScheduler.testWorkEnqueueHook = null
        runBlocking {
            securityManager.clearPin()
            securityManager.setPendingCloudWipeLandlord(null)
        }
        db.close()
        File(context.cacheDir, "exports").deleteRecursively()
    }

    // -------------------------------------------------------------------------
    // FEATURE 1: MOVE-IN-DATE-BASED BILLING PERIOD SELECTION (INDIVIDUAL & BULK)
    // -------------------------------------------------------------------------

    @Test
    fun `move-in-date billing periods generate exact anniversary cycles, clamp month-end, hide future periods, and preserve moved-out history`() {
        // Example 1: Move-in 15 July 2026, cutoff 28 Nov 2026 -> 4 completed periods
        val mangeshPeriods = DateUtils.generateEligibleBillingPeriods(
            moveInIso = "2026-07-15",
            cutoffDateIso = "2026-11-28"
        )
        assertEquals(4, mangeshPeriods.size)
        assertEquals("2026-07-15" to "2026-08-14", mangeshPeriods[0].startDate to mangeshPeriods[0].billingPeriodEnd)
        assertEquals("15 Jul – 15 Aug 2026", mangeshPeriods[0].displayLabel)
        assertEquals("2026-08-15" to "2026-09-14", mangeshPeriods[1].startDate to mangeshPeriods[1].billingPeriodEnd)
        assertEquals("2026-09-15" to "2026-10-14", mangeshPeriods[2].startDate to mangeshPeriods[2].billingPeriodEnd)
        assertEquals("2026-10-15" to "2026-11-14", mangeshPeriods[3].startDate to mangeshPeriods[3].billingPeriodEnd)
        assertEquals("15 Oct – 15 Nov 2026", mangeshPeriods[3].displayLabel)

        // Example 2: Move-in 5 September 2026, cutoff 28 Nov 2026 -> 2 completed periods
        val upendarPeriods = DateUtils.generateEligibleBillingPeriods(
            moveInIso = "2026-09-05",
            cutoffDateIso = "2026-11-28"
        )
        assertEquals(2, upendarPeriods.size)
        assertEquals("2026-09-05" to "2026-10-04", upendarPeriods[0].startDate to upendarPeriods[0].billingPeriodEnd)
        assertEquals("5 Sep – 5 Oct 2026", upendarPeriods[0].displayLabel)
        assertEquals("2026-10-05" to "2026-11-04", upendarPeriods[1].startDate to upendarPeriods[1].billingPeriodEnd)
        assertEquals("5 Oct – 5 Nov 2026", upendarPeriods[1].displayLabel)

        // Before first anniversary date -> zero periods; exact anniversary date -> 1 period
        assertTrue(DateUtils.generateEligibleBillingPeriods("2026-07-15", "2026-08-14").isEmpty())
        assertEquals(1, DateUtils.generateEligibleBillingPeriods("2026-07-15", "2026-08-15").size)

        // Month-end clamping: 31 Jan -> 28 Feb -> 31 Mar -> 30 Apr (non-leap) and 29 Feb (leap 2028)
        val nonLeapMonthEnd = DateUtils.generateEligibleBillingPeriods("2026-01-31", "2026-05-01")
        assertEquals("2026-01-31" to "2026-02-27", nonLeapMonthEnd[0].startDate to nonLeapMonthEnd[0].billingPeriodEnd)
        assertEquals("2026-02-28" to "2026-03-30", nonLeapMonthEnd[1].startDate to nonLeapMonthEnd[1].billingPeriodEnd)
        assertEquals("2026-03-31" to "2026-04-29", nonLeapMonthEnd[2].startDate to nonLeapMonthEnd[2].billingPeriodEnd)
        assertEquals("2028-02-29", DateUtils.anniversaryDate("2028-01-31", 1))
        assertEquals("2028-03-31", DateUtils.anniversaryDate("2028-01-31", 2))

        // Historical billing period preservation for MOVED_OUT tenancy (including partial exit bill)
        val closedTenancy = TenancyEntity(
            tenancyId = "tcy_closed",
            landlordId = "uid1",
            propertyId = "prop1",
            unitId = "u1",
            tenantId = "ten1",
            moveInDate = "2026-07-15",
            moveOutDate = "2026-09-02",
            monthlyRentPaise = 500_000L,
            electricityRatePaise = 1000L,
            initialMeterReading = 100L,
            depositAmountPaise = 0L,
            depositStatus = "UNPAID",
            tenancyStatus = "MOVED_OUT",
            createdAt = 1000L,
            updatedAt = 1000L
        )
        val partialFinalBill = BillEntity(
            billId = "bill_partial",
            landlordId = "uid1",
            billNumber = "RBB-2026-0099",
            propertyId = "prop1",
            unitId = "u1",
            tenantId = "ten1",
            tenancyId = "tcy_closed",
            billingPeriodStart = "2026-08-15",
            billingPeriodEnd = "2026-09-01",
            billDate = "2026-09-02",
            rentAmountPaise = 300_000L,
            electricityAmountPaise = 0L,
            previousOutstandingPaise = 0L,
            totalCurrentChargesPaise = 300_000L,
            totalPayablePaise = 300_000L,
            totalPaidPaise = 0L,
            remainingAmountPaise = 300_000L,
            createdAt = 2000L,
            updatedAt = 2000L
        )
        val historicalPeriods = BillingEngine.eligiblePeriodsForTenancy(
            tenancy = closedTenancy,
            bills = listOf(partialFinalBill),
            readings = emptyList(),
            cutoffDateIso = "2026-11-28"
        )
        assertEquals(2, historicalPeriods.size)
        assertTrue(historicalPeriods.all { it.isMovedOutCycle })
        assertEquals("2026-07-15", historicalPeriods[0].startDate)
        assertEquals("2026-08-15", historicalPeriods[1].startDate)
        assertEquals("bill_partial", historicalPeriods[1].existingBillId)
    }

    @Test
    fun `bulk bill generation evaluates independent anniversary periods per occupied unit`() = runBlocking {
        val uid = "landlord_bulk_periods"
        val prop = repository.saveProperty(uid, null, "Malhar Arcade", "Pune", "Residential", 4, 2, null, null).getOrThrow()
        val u101 = repository.saveUnit(uid, null, prop.propertyId, "Room 101", "ROOM", "1st", 500_000L, 1200L, true, "M101", null).getOrThrow()
        val u102 = repository.saveUnit(uid, null, prop.propertyId, "Room 102", "ROOM", "1st", 600_000L, 1200L, true, "M102", null).getOrThrow()
        val u103 = repository.saveUnit(uid, null, prop.propertyId, "Room 103", "ROOM", "1st", 450_000L, 1200L, true, "M103", null).getOrThrow()

        val t1 = repository.saveTenant(uid, null, "Mangesh", "9800000001", "INDIVIDUAL", 1, null, null).getOrThrow()
        val t2 = repository.saveTenant(uid, null, "Upendar", "9800000002", "BACHELORS", 2, null, null).getOrThrow()
        val t3 = repository.saveTenant(uid, null, "Suresh", "9800000003", "OFFICIALS", 1, null, null).getOrThrow()

        // Room 101 moved in 15 Jul; Room 102 moved in 5 Sep; Room 103 moved in 20 Nov (no completed period as of 28 Nov)
        val tcy1 = repository.createTenancy(uid, prop.propertyId, u101.unitId, t1.tenantId, "2026-07-15", 500_000L, 1200L, 100L, 0L, null, depositStatus = "UNPAID").getOrThrow()
        val tcy2 = repository.createTenancy(uid, prop.propertyId, u102.unitId, t2.tenantId, "2026-09-05", 600_000L, 1200L, 200L, 0L, null, depositStatus = "UNPAID").getOrThrow()
        repository.createTenancy(uid, prop.propertyId, u103.unitId, t3.tenantId, "2026-11-20", 450_000L, 1200L, 300L, 0L, null, depositStatus = "UNPAID").getOrThrow()

        // Record first completed period reading ONLY for Room 101 (15 Jul – 15 Aug); omit Room 102 reading
        repository.recordMeterReadingForPeriod(
            landlordId = uid,
            propertyId = prop.propertyId,
            unitId = u101.unitId,
            tenancyId = tcy1.tenancyId,
            periodStart = "2026-07-15",
            periodEnd = "2026-08-14",
            currentReading = 150L,
            readingDate = "2026-08-15"
        ).getOrThrow()

        val summary = repository.generateBulkBillsForEligiblePeriods(uid, prop.propertyId, cutoffDateIso = "2026-11-28")
        assertEquals(1, summary.createdBills.size)
        val createdBill = summary.createdBills.first()
        assertEquals(u101.unitId, createdBill.unitId)
        assertEquals("2026-07-15", createdBill.billingPeriodStart)
        assertEquals("2026-08-14", createdBill.billingPeriodEnd)
        assertEquals(560_000L, createdBill.totalPayablePaise) // 5000 rent + 50*12 electricity

        // Record Room 102 reading for 5 Sep – 5 Oct and verify preview picks up Room 102's 5 Sep period while Room 101 advances to 15 Aug – 15 Sep
        repository.recordMeterReadingForPeriod(
            landlordId = uid,
            propertyId = prop.propertyId,
            unitId = u102.unitId,
            tenancyId = tcy2.tenancyId,
            periodStart = "2026-09-05",
            periodEnd = "2026-10-04",
            currentReading = 225L,
            readingDate = "2026-10-05"
        ).getOrThrow()

        val preview = BillingEngine.buildBulkBillPreviewForEligiblePeriods(
            propertyId = prop.propertyId,
            units = db.propertyUnitDao().getAllUnits(uid),
            tenants = db.tenantTenancyDao().getTenants(uid).associateBy { it.tenantId },
            tenancies = db.tenantTenancyDao().getTenancies(uid),
            readings = db.electricityDao().getMeterReadings(uid),
            bills = db.billingPaymentDao().getBills(uid),
            allocations = db.billingPaymentDao().getAllocations(uid),
            cutoffDateIso = "2026-11-28"
        )
        val byUnit = preview.items.associateBy { it.unit.unitId }
        assertEquals(BulkEligibilityStatus.MISSING_READING, byUnit[u101.unitId]?.status)
        assertEquals("2026-08-15", byUnit[u101.unitId]?.periodStart)
        assertEquals(BulkEligibilityStatus.ELIGIBLE, byUnit[u102.unitId]?.status)
        assertEquals("2026-09-05", byUnit[u102.unitId]?.periodStart)
        assertEquals(BulkEligibilityStatus.VACANT_OR_INELIGIBLE, byUnit[u103.unitId]?.status)
    }

    // -------------------------------------------------------------------------
    // FEATURES 2, 3, 4: PERIOD READINGS, EDIT/DELETE READINGS & BILLS + GUARDS
    // -------------------------------------------------------------------------

    @Test
    fun `period readings, edit and delete readings, bill edit and delete, and linked-dependency guards behave safely`() = runBlocking {
        val uid = "landlord_edit_del"
        val prop = repository.saveProperty(uid, null, "Sai Krupa", "Pune", "Residential", 2, 1, null, null).getOrThrow()
        val unit = repository.saveUnit(uid, null, prop.propertyId, "Room 101", "ROOM", "1st", 500_000L, 1000L, true, "M1", null).getOrThrow()
        val tenant = repository.saveTenant(uid, null, "Ramesh", "9876543210", "FAMILY", 3, null, null).getOrThrow()
        val tenancy = repository.createTenancy(uid, prop.propertyId, unit.unitId, tenant.tenantId, "2026-07-15", 500_000L, 1000L, 1000L, 0L, null, depositStatus = "UNPAID").getOrThrow()

        // Rate change effective from 2026-09-01 (₹10 -> ₹15)
        repository.saveElectricityRate(uid, prop.propertyId, unit.unitId, 1500L, "2026-09-01").getOrThrow()

        // Period 1 (15 Jul – 15 Aug) at ₹10/unit
        val r1 = repository.recordMeterReadingForPeriod(
            landlordId = uid,
            propertyId = prop.propertyId,
            unitId = unit.unitId,
            tenancyId = tenancy.tenancyId,
            periodStart = "2026-07-15",
            periodEnd = "2026-08-14",
            currentReading = 1040L,
            readingDate = "2026-08-15"
        ).getOrThrow()
        assertEquals(1000L, r1.previousReading)
        assertEquals(40L, r1.unitsConsumed)
        assertEquals(1000L, r1.ratePaise)
        assertEquals(40_000L, r1.electricityAmountPaise)
        assertEquals("2026-07-15", r1.billingPeriodStart)
        assertEquals("2026-08-14", r1.billingPeriodEnd)

        // Duplicate reading in same cycle rejected unless allowMeterReset = true
        val dupReading = repository.recordMeterReadingForPeriod(
            uid, prop.propertyId, unit.unitId, tenancy.tenancyId,
            "2026-07-15", "2026-08-14", 1045L, "2026-08-16", allowMeterReset = false
        )
        assertTrue(dupReading.isFailure)

        // Edit unbilled reading -> recalculates units, amount & audit log
        val editedR1 = repository.updateMeterReading(
            landlordId = uid,
            readingId = r1.readingId,
            newCurrentReading = 1060L,
            newReadingDate = "2026-08-16",
            allowMeterReset = false
        ).getOrThrow()
        assertEquals(60L, editedR1.unitsConsumed)
        assertEquals(60_000L, editedR1.electricityAmountPaise)
        assertEquals("CORRECTED", editedR1.correctionStatus)
        assertTrue(db.documentNotificationSyncDao().getAuditLogs(uid).any { it.entityType == "METER_READING" && it.actionType == "UPDATE" })

        // Period 2 resolves prior reading = 1060 and rate = ₹15 (effective 2026-09-01)
        val priorForP2 = ReminderEngine.resolvePreviousReadingForPeriod(
            tenancy = tenancy,
            periodStart = "2026-08-15",
            existingReadings = db.electricityDao().getMeterReadings(uid)
        )
        assertEquals(1060L, priorForP2)
        val r2 = repository.recordMeterReadingForPeriod(
            uid, prop.propertyId, unit.unitId, tenancy.tenancyId,
            "2026-08-15", "2026-09-14", 1080L, "2026-09-15"
        ).getOrThrow()
        assertEquals(20L, r2.unitsConsumed)
        assertEquals(1500L, r2.ratePaise)
        assertEquals(30_000L, r2.electricityAmountPaise)

        // Delete unbilled r2 succeeds
        assertTrue(repository.deleteMeterReading(uid, r2.readingId).isSuccess)
        assertNull(db.electricityDao().getReading(uid, r2.readingId))
        assertTrue(db.documentNotificationSyncDao().getAuditLogs(uid).any { it.entityType == "METER_READING" && it.actionType == "DELETE" })

        // Generate bill for Period 1 -> links r1.billId
        val bill1 = repository.generateIndividualBillForPeriod(uid, tenancy.tenancyId, "2026-07-15", "2026-08-14").getOrThrow()
        assertEquals(560_000L, bill1.totalPayablePaise)
        assertEquals(bill1.billId, db.electricityDao().getReading(uid, r1.readingId)?.billId)

        // Linked reading CANNOT be edited or deleted while tied to bill
        assertTrue(repository.updateMeterReading(uid, r1.readingId, 1070L, "2026-08-16", false).isFailure)
        assertTrue(repository.deleteMeterReading(uid, r1.readingId).isFailure)

        // Edit unpaid bill -> updates totals, line items & version
        val editedBill = repository.correctUnpaidBill(uid, bill1.billId, 520_000L, 60_000L, "Rent adjustment").getOrThrow()
        assertEquals(580_000L, editedBill.totalPayablePaise)
        assertEquals(2, editedBill.correctionVersion)
        assertEquals(580_000L, db.billingPaymentDao().getLineItemsForBill(uid, bill1.billId).sumOf { it.amountPaise })

        // Delete unpaid bill -> unlinks reading, removes bill & line items, logs audit
        assertTrue(repository.deleteUnpaidBill(uid, bill1.billId).isSuccess)
        assertNull(db.billingPaymentDao().getBill(uid, bill1.billId))
        assertTrue(db.billingPaymentDao().getLineItemsForBill(uid, bill1.billId).isEmpty())
        val unlinkedReading = db.electricityDao().getReading(uid, r1.readingId)
        assertNotNull(unlinkedReading)
        assertNull(unlinkedReading?.billId)

        // Now that the bill is deleted, reading CAN be edited and then re-billed cleanly
        val r1ReEdited = repository.updateMeterReading(uid, r1.readingId, 1050L, "2026-08-15", false).getOrThrow()
        assertEquals(50_000L, r1ReEdited.electricityAmountPaise)
        val reBilled = repository.generateIndividualBillForPeriod(uid, tenancy.tenancyId, "2026-07-15", "2026-08-14").getOrThrow()
        assertEquals(550_000L, reBilled.totalPayablePaise)

        // Record partial payment -> bill edit AND delete MUST be blocked!
        repository.recordPayment(uid, reBilled.billId, 200_000L, "UPI", "2026-08-20", "TXN01", null).getOrThrow()
        assertTrue(repository.correctUnpaidBill(uid, reBilled.billId, 500_000L, 50_000L, "Blocked").isFailure)
        assertTrue(repository.deleteUnpaidBill(uid, reBilled.billId).isFailure)
    }

    // -------------------------------------------------------------------------
    // FEATURE 5: CLEAR ALL DATA IN SETTINGS (PER-LANDLORD ISOLATION & PRESERVATION)
    // -------------------------------------------------------------------------

    @Test
    fun `clearAllBusinessData wipes only signed-in landlord business tables and exports while preserving profile, device, PIN, and other landlords`() = runBlocking {
        val uidA = "landlord_clear_a"
        val uidB = "landlord_clear_b"

        repository.ensureLandlordProfileAndDevice(uidA, "Prakash", "prakash@example.com").getOrThrow()
        db.landlordDao().upsert(
            com.thecorporatedeveloper.rentbillbook.core.database.LandlordEntity(
                landlordId = uidB,
                fullName = "Vikram",
                email = "vikram@example.com",
                createdAt = 1000L,
                updatedAt = 1000L
            )
        )
        securityManager.savePin("2468")

        // Landlord A business records
        val propA = repository.saveProperty(uidA, null, "A Building", "Pune", "Residential", 2, 1, null, null).getOrThrow()
        val unitA = repository.saveUnit(uidA, null, propA.propertyId, "Room 101", "ROOM", "1st", 500_000L, 1000L, true, "M1", null).getOrThrow()
        val tenA = repository.saveTenant(uidA, null, "Tenant A", "9111111111", "INDIVIDUAL", 1, null, null).getOrThrow()
        val tcyA = repository.createTenancy(uidA, propA.propertyId, unitA.unitId, tenA.tenantId, "2026-08-01", 500_000L, 1000L, 100L, 500_000L, "2026-08-01", depositStatus = "PAID").getOrThrow()
        repository.recordMeterReadingForPeriod(uidA, propA.propertyId, unitA.unitId, tcyA.tenancyId, "2026-08-01", "2026-08-31", 120L, "2026-09-01").getOrThrow()
        val billA = repository.generateIndividualBillForPeriod(uidA, tcyA.tenancyId, "2026-08-01", "2026-08-31").getOrThrow()
        repository.recordPayment(uidA, billA.billId, 100_000L, "CASH", "2026-09-02", null, null).getOrThrow()

        // Landlord B business records (must remain completely untouched!)
        val propB = repository.saveProperty(uidB, null, "B Building", "Mumbai", "Commercial", 1, 1, null, null).getOrThrow()
        val unitB = repository.saveUnit(uidB, null, propB.propertyId, "Shop 1", "SHOP", "Ground", 800_000L, 1200L, false, null, null).getOrThrow()
        val tenB = repository.saveTenant(uidB, null, "Tenant B", "9222222222", "BUSINESS", 1, null, null).getOrThrow()
        repository.createTenancy(uidB, propB.propertyId, unitB.unitId, tenB.tenantId, "2026-09-01", 800_000L, 1200L, 0L, 0L, null, depositStatus = "UNPAID").getOrThrow()

        // Cached PDF export file
        val cachedPdf = File(pdfService.exportsDir(), "Bill_Room-101_Aug-2026.pdf").apply {
            writeBytes("%PDF-1.4\n%%EOF\n".toByteArray())
        }
        assertTrue(cachedPdf.exists())

        // Execute offline wipe for Landlord A (checkConnectivity=true in Robolectric has no active network -> queues pendingCloudWipeLandlord)
        val clearResult = repository.clearAllBusinessData(uidA, checkConnectivity = true).getOrThrow()
        assertTrue(clearResult.localCleared)
        assertTrue(clearResult.pendingCloudWipe)
        assertEquals(uidA, securityManager.getPendingCloudWipeLandlord())

        // All business tables for Landlord A are empty
        assertTrue(db.propertyUnitDao().getProperties(uidA).isEmpty())
        assertTrue(db.propertyUnitDao().getAllUnits(uidA).isEmpty())
        assertTrue(db.propertyUnitDao().getMeters(uidA).isEmpty())
        assertTrue(db.tenantTenancyDao().getTenants(uidA).isEmpty())
        assertTrue(db.tenantTenancyDao().getTenancies(uidA).isEmpty())
        assertTrue(db.tenantTenancyDao().getDeposits(uidA).isEmpty())
        assertTrue(db.electricityDao().getRateHistory(uidA).isEmpty())
        assertTrue(db.electricityDao().getMeterReadings(uidA).isEmpty())
        assertTrue(db.billingPaymentDao().getBills(uidA).isEmpty())
        assertTrue(db.billingPaymentDao().getAllLineItems(uidA).isEmpty())
        assertTrue(db.billingPaymentDao().getPayments(uidA).isEmpty())
        assertTrue(db.billingPaymentDao().getAllocations(uidA).isEmpty())
        assertTrue(db.billingPaymentDao().getReceipts(uidA).isEmpty())
        assertTrue(db.documentNotificationSyncDao().getDocuments(uidA).isEmpty())
        assertTrue(db.documentNotificationSyncDao().getNotifications(uidA).isEmpty())
        assertTrue(db.documentNotificationSyncDao().getAuditLogs(uidA).isEmpty())
        assertTrue(repository.observeSyncQueue(uidA).first().isEmpty())
        assertTrue(db.reminderDao().getReminders(uidA).isEmpty())
        assertFalse(cachedPdf.exists())

        // Landlord A profile, device registration, and PIN preferences are preserved
        assertNotNull(db.landlordDao().getLandlord(uidA))
        assertEquals(1, db.landlordDao().getDevices(uidA).size)
        assertTrue(securityManager.hasPin())
        assertEquals(PinSecurityManager.PinVerifyResult.Success, securityManager.verifyPin("2468"))

        // Landlord B data is 100% isolated & untouched
        assertEquals(1, db.propertyUnitDao().getProperties(uidB).size)
        assertEquals(1, db.propertyUnitDao().getAllUnits(uidB).size)
        assertEquals(1, db.tenantTenancyDao().getTenants(uidB).size)
        assertEquals(1, db.tenantTenancyDao().getTenancies(uidB).size)
    }

    // -------------------------------------------------------------------------
    // FEATURE 6: NEW TENANT TYPES (BACHELORS & OFFICIALS)
    // -------------------------------------------------------------------------

    @Test
    fun `all 5 TenantType values including Bachelors and Officials map and persist accurately`() = runBlocking {
        assertEquals(
            listOf("Individual", "Family", "Bachelors", "Officials", "Business"),
            TenantType.entries.map { it.label }
        )
        assertEquals(TenantType.BACHELORS, TenantType.fromString("bachelors"))
        assertEquals(TenantType.OFFICIALS, TenantType.fromString("OFFICIALS"))

        val uid = "landlord_tenant_types"
        val bach = repository.saveTenant(uid, null, "Arjun Rao", "9876501111", TenantType.BACHELORS.name, 3, null, null).getOrThrow()
        val off = repository.saveTenant(uid, null, "Dr. Meera Iyer", "9876502222", TenantType.OFFICIALS.name, 1, null, null).getOrThrow()

        assertEquals("BACHELORS", db.tenantTenancyDao().getTenant(uid, bach.tenantId)?.tenantType)
        assertEquals("OFFICIALS", db.tenantTenancyDao().getTenant(uid, off.tenantId)?.tenantType)
    }

    // -------------------------------------------------------------------------
    // FEATURE 7: SECURITY DEPOSIT PAID / UNPAID OPTION & ROOM MIGRATION 3->4
    // -------------------------------------------------------------------------

    @Test
    fun `security deposit Paid vs Unpaid option validates, toggles safely, and blocks Paid-to-Unpaid after refund`() = runBlocking {
        val uid = "landlord_deposit_status"
        val prop = repository.saveProperty(uid, null, "Emerald Homes", "Pune", "Residential", 2, 1, null, null).getOrThrow()
        val u1 = repository.saveUnit(uid, null, prop.propertyId, "Room 101", "ROOM", "1st", 500_000L, 1000L, true, null, null).getOrThrow()
        val t1 = repository.saveTenant(uid, null, "Karan", "9000011111", "INDIVIDUAL", 1, null, null).getOrThrow()

        // 1. UNPAID deposit hides/clears amount & date and creates zero DepositEntity
        val tcyUnpaid = repository.createTenancy(
            landlordId = uid,
            propertyId = prop.propertyId,
            unitId = u1.unitId,
            tenantId = t1.tenantId,
            moveInDate = "2026-10-01",
            monthlyRentPaise = 500_000L,
            electricityRatePaise = 1000L,
            initialMeterReading = 100L,
            depositAmountPaise = 999_000L, // ignored when UNPAID
            depositReceivedDate = "2026-10-01",
            depositStatus = "UNPAID"
        ).getOrThrow()
        assertEquals("UNPAID", tcyUnpaid.depositStatus)
        assertEquals(0L, tcyUnpaid.depositAmountPaise)
        assertNull(tcyUnpaid.depositReceivedDate)
        assertNull(db.tenantTenancyDao().getDepositForTenancy(uid, tcyUnpaid.tenancyId))

        // 2. PAID deposit validates >0 amount & received date
        assertTrue(
            repository.updateTenancy(
                uid, tcyUnpaid.tenancyId, prop.propertyId, u1.unitId, "2026-10-01",
                500_000L, 1000L, 100L, 0L, "2026-10-01", null, depositStatus = "PAID"
            ).isFailure
        )
        assertTrue(
            repository.updateTenancy(
                uid, tcyUnpaid.tenancyId, prop.propertyId, u1.unitId, "2026-10-01",
                500_000L, 1000L, 100L, 1_000_000L, null, null, depositStatus = "PAID"
            ).isFailure
        )

        // 3. Toggle UNPAID -> PAID creates active DepositEntity
        val tcyPaid = repository.updateTenancy(
            uid, tcyUnpaid.tenancyId, prop.propertyId, u1.unitId, "2026-10-01",
            500_000L, 1000L, 100L, 1_000_000L, "2026-10-01", null, depositStatus = "PAID"
        ).getOrThrow()
        assertEquals("PAID", tcyPaid.depositStatus)
        assertEquals(1_000_000L, tcyPaid.depositAmountPaise)
        assertEquals("2026-10-01", tcyPaid.depositReceivedDate)
        val createdDep = db.tenantTenancyDao().getDepositForTenancy(uid, tcyPaid.tenancyId)
        assertNotNull(createdDep)
        assertEquals("ACTIVE", createdDep?.status)

        // 4. Toggle PAID -> UNPAID removes unrefunded DepositEntity and clears fields
        val backToUnpaid = repository.updateTenancy(
            uid, tcyPaid.tenancyId, prop.propertyId, u1.unitId, "2026-10-01",
            500_000L, 1000L, 100L, 0L, null, null, depositStatus = "UNPAID"
        ).getOrThrow()
        assertEquals("UNPAID", backToUnpaid.depositStatus)
        assertEquals(0L, backToUnpaid.depositAmountPaise)
        assertNull(backToUnpaid.depositReceivedDate)
        assertNull(db.tenantTenancyDao().getDepositForTenancy(uid, tcyPaid.tenancyId))

        // 5. Re-mark Paid then record refund -> PAID -> UNPAID must be BLOCKED
        repository.updateTenancy(
            uid, tcyPaid.tenancyId, prop.propertyId, u1.unitId, "2026-10-01",
            500_000L, 1000L, 100L, 1_000_000L, "2026-10-01", null, depositStatus = "PAID"
        ).getOrThrow()
        val depToRefund = db.tenantTenancyDao().getDepositForTenancy(uid, tcyPaid.tenancyId)!!
        db.tenantTenancyDao().upsertDeposit(
            depToRefund.copy(refundAmountPaise = 400_000L, refundDate = "2026-10-20", status = "PARTIALLY_REFUNDED")
        )
        val blockedToggle = repository.updateTenancy(
            uid, tcyPaid.tenancyId, prop.propertyId, u1.unitId, "2026-10-01",
            500_000L, 1000L, 100L, 0L, null, null, depositStatus = "UNPAID"
        )
        assertTrue(blockedToggle.isFailure)
        assertEquals(DepositStatus.UNPAID, DepositStatus.fromString(null, 0L))
        assertEquals(DepositStatus.PAID, DepositStatus.fromString(null, 500_000L))
    }

    @Test
    fun `Room MIGRATION_3_4 backfills depositStatus and adds billingPeriod columns on meter_readings`() {
        val dbName = "migration_3_4_test.db"
        context.deleteDatabase(dbName)
        try {
            val helper = FrameworkSQLiteOpenHelperFactory().create(
                SupportSQLiteOpenHelper.Configuration.builder(context)
                    .name(dbName)
                    .callback(object : SupportSQLiteOpenHelper.Callback(3) {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            db.execSQL(
                                """
                                CREATE TABLE IF NOT EXISTS `tenancies` (
                                    `tenancyId` TEXT NOT NULL PRIMARY KEY,
                                    `landlordId` TEXT NOT NULL,
                                    `propertyId` TEXT NOT NULL,
                                    `unitId` TEXT NOT NULL,
                                    `tenantId` TEXT NOT NULL,
                                    `moveInDate` TEXT NOT NULL,
                                    `moveOutDate` TEXT,
                                    `monthlyRentPaise` INTEGER NOT NULL,
                                    `electricityRatePaise` INTEGER NOT NULL,
                                    `initialMeterReading` INTEGER NOT NULL,
                                    `initialReadingDocumentId` TEXT,
                                    `depositAmountPaise` INTEGER NOT NULL,
                                    `depositReceivedDate` TEXT,
                                    `tenancyStatus` TEXT NOT NULL,
                                    `notes` TEXT,
                                    `createdAt` INTEGER NOT NULL,
                                    `updatedAt` INTEGER NOT NULL
                                )
                                """.trimIndent()
                            )
                            db.execSQL(
                                """
                                CREATE TABLE IF NOT EXISTS `meter_readings` (
                                    `readingId` TEXT NOT NULL PRIMARY KEY,
                                    `landlordId` TEXT NOT NULL,
                                    `propertyId` TEXT NOT NULL,
                                    `unitId` TEXT NOT NULL,
                                    `tenancyId` TEXT NOT NULL,
                                    `previousReading` INTEGER NOT NULL,
                                    `currentReading` INTEGER NOT NULL,
                                    `unitsConsumed` INTEGER NOT NULL,
                                    `ratePaise` INTEGER NOT NULL,
                                    `electricityAmountPaise` INTEGER NOT NULL,
                                    `readingDate` TEXT NOT NULL,
                                    `photoDocumentId` TEXT,
                                    `billId` TEXT,
                                    `createdAt` INTEGER NOT NULL,
                                    `correctionStatus` TEXT NOT NULL
                                )
                                """.trimIndent()
                            )
                            db.execSQL(
                                "INSERT INTO tenancies VALUES ('t_paid','u1','p1','un1','ten1','2026-08-01',NULL,500000,1000,0,NULL,1000000,'2026-08-01','ACTIVE',NULL,1000,1000)"
                            )
                            db.execSQL(
                                "INSERT INTO tenancies VALUES ('t_unpaid','u1','p1','un2','ten2','2026-08-01',NULL,500000,1000,0,NULL,0,NULL,'ACTIVE',NULL,1000,1000)"
                            )
                            db.execSQL(
                                "INSERT INTO meter_readings VALUES ('rdg1','u1','p1','un1','t_paid',100,150,50,1000,50000,'2026-09-01',NULL,NULL,1000,'NORMAL')"
                            )
                        }

                        override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                    })
                    .build()
            )
            val sqlite = helper.writableDatabase
            RentBillBookDatabase.MIGRATION_3_4.migrate(sqlite)

            sqlite.query("SELECT depositStatus FROM tenancies WHERE tenancyId = 't_paid'").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("PAID", c.getString(0))
            }
            sqlite.query("SELECT depositStatus FROM tenancies WHERE tenancyId = 't_unpaid'").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("UNPAID", c.getString(0))
            }
            sqlite.execSQL(
                "UPDATE meter_readings SET billingPeriodStart = '2026-08-01', billingPeriodEnd = '2026-08-31' WHERE readingId = 'rdg1'"
            )
            sqlite.query("SELECT billingPeriodStart, billingPeriodEnd FROM meter_readings WHERE readingId = 'rdg1'").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("2026-08-01", c.getString(0))
                assertEquals("2026-08-31", c.getString(1))
            }
            helper.close()
        } finally {
            context.deleteDatabase(dbName)
        }
    }
}
