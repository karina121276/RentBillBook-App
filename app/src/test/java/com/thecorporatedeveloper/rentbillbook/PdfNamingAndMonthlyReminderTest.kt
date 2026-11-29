package com.thecorporatedeveloper.rentbillbook

import android.content.Context
import android.content.Intent
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.thecorporatedeveloper.rentbillbook.core.common.NotificationHelper
import com.thecorporatedeveloper.rentbillbook.core.database.BillEntity
import com.thecorporatedeveloper.rentbillbook.core.database.BillLineItemEntity
import com.thecorporatedeveloper.rentbillbook.core.database.LandlordEntity
import com.thecorporatedeveloper.rentbillbook.core.database.PaymentEntity
import com.thecorporatedeveloper.rentbillbook.core.database.PropertyEntity
import com.thecorporatedeveloper.rentbillbook.core.database.ReceiptEntity
import com.thecorporatedeveloper.rentbillbook.core.database.RentBillBookDatabase
import com.thecorporatedeveloper.rentbillbook.core.database.TenantEntity
import com.thecorporatedeveloper.rentbillbook.core.database.UnitEntity
import com.thecorporatedeveloper.rentbillbook.core.firebase.FirestoreSyncService
import com.thecorporatedeveloper.rentbillbook.core.pdf.PdfExportService
import com.thecorporatedeveloper.rentbillbook.core.reminder.MonthlyReminderScheduler
import com.thecorporatedeveloper.rentbillbook.core.reminder.ReminderBootReceiver
import com.thecorporatedeveloper.rentbillbook.core.reminder.ReminderEngine
import com.thecorporatedeveloper.rentbillbook.core.security.PinSecurityManager
import com.thecorporatedeveloper.rentbillbook.data.repository.RentBillBookRepository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PdfNamingAndMonthlyReminderTest {

    private lateinit var context: Context
    private lateinit var db: RentBillBookDatabase
    private lateinit var securityManager: PinSecurityManager
    private lateinit var repository: RentBillBookRepository
    private lateinit var pdfService: PdfExportService

    private val istZone: TimeZone = TimeZone.getTimeZone("Asia/Kolkata")

    private val scheduledCalls = mutableListOf<Triple<String, String, Long?>>()

    @Before
    fun setUp() {
        scheduledCalls.clear()
        MonthlyReminderScheduler.testWorkEnqueueHook = { action, landlordId, triggerAt ->
            scheduledCalls.add(Triple(action, landlordId, triggerAt))
        }
        // Clear AndroidX FileProvider's static path cache since Robolectric creates a unique temp cacheDir per test
        runCatching {
            val field = androidx.core.content.FileProvider::class.java.getDeclaredField("sCache")
            field.isAccessible = true
            (field.get(null) as? MutableMap<*, *>)?.clear()
        }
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
        MonthlyReminderScheduler.saveActiveLandlordId(context, null)
        db.close()
        File(context.cacheDir, "exports").deleteRecursively()
    }

    // -------------------------------------------------------------------------
    // PART 1: BILL & PAYMENT RECEIPT PDF NAMING, SANITIZATION, COLLISIONS & EXPORT
    // -------------------------------------------------------------------------

    @Test
    fun `bill PDF filename uses Room 101 and billing ending month while preserving internal billNumber`() {
        val uid = "landlord_pdf_1"
        val prop = sampleProperty(uid, "prop_1", "Jay Malhar Heights")
        val room101 = sampleUnit(uid, "unit_101", prop.propertyId, "Room 101", "ROOM")
        val tenant = sampleTenant(uid, "ten_1", "Mangesh Patil")
        val bill = sampleBill(uid, "bill_1", prop.propertyId, room101.unitId, tenant.tenantId, "tcy_1", "RBB-2026-0001", "2026-10-15")

        val fileName = PdfExportService.buildBillPdfFileName(
            bill = bill,
            unit = room101,
            property = prop,
            allUnits = listOf(room101),
            allProperties = listOf(prop)
        )
        assertEquals("Bill_Room-101_Nov-2026.pdf", fileName)
        assertEquals("RBB-2026-0001", bill.billNumber)

        val pdfFile = File(pdfService.exportsDir(), fileName).apply {
            writeBytes("%PDF-1.4\n% Bill No: ${bill.billNumber}\n%%EOF\n".toByteArray())
        }
        assertEquals("Bill_Room-101_Nov-2026.pdf", pdfFile.name)
        assertTrue(pdfFile.exists() && pdfFile.length() > 10L)

        // FileProvider URI works cleanly with updated filename
        val uri = pdfService.getShareUri(pdfFile)
        assertTrue(uri.toString().endsWith("Bill_Room-101_Nov-2026.pdf"))

        // Download / export keeps the exact same filename without broad storage permissions
        val savedName = pdfService.savePdfToDownloads(pdfFile).getOrThrow()
        assertEquals("Bill_Room-101_Nov-2026.pdf", savedName)
    }

    @Test
    fun `bill PDF filename handles Shop 1, sanitizes invalid characters, and disambiguates duplicate unit names across properties`() {
        val uid = "landlord_pdf_2"
        val otherUid = "landlord_other"
        val propA = sampleProperty(uid, "prop_a", "Sunrise Heights")
        val propB = sampleProperty(uid, "prop_b", "Palm Residency")
        val otherProp = sampleProperty(otherUid, "prop_other", "Other Plaza")

        val shop1 = sampleUnit(uid, "unit_shop1", propA.propertyId, "1", "SHOP")
        val room101A = sampleUnit(uid, "unit_101a", propA.propertyId, "Room 101", "ROOM")
        val room101B = sampleUnit(uid, "unit_101b", propB.propertyId, "Room 101", "ROOM")
        val dirtyUnit = sampleUnit(uid, "unit_dirty", propA.propertyId, "Room 102/A:*?<>|\"\\", "ROOM")
        val otherLandlordShop1 = sampleUnit(otherUid, "unit_shop1_other", otherProp.propertyId, "Shop 1", "SHOP")

        val allUnits = listOf(shop1, room101A, room101B, dirtyUnit, otherLandlordShop1)
        val allProps = listOf(propA, propB, otherProp)

        // Shop 1 for 01 Sep – 01 Oct 2026 -> Oct-2026 (ignores same unit name in a DIFFERENT landlord account)
        val shopBill = sampleBill(uid, "b_shop", propA.propertyId, shop1.unitId, "t1", "tcy1", "RBB-2026-0010", "2026-09-01")
        assertEquals(
            "Bill_Shop-1_Oct-2026.pdf",
            PdfExportService.buildBillPdfFileName(shopBill, shop1, propA, allUnits, allProps)
        )

        // Duplicate "Room 101" across two properties of the SAME landlord appends property identifier
        val billA = sampleBill(uid, "b_a", propA.propertyId, room101A.unitId, "t1", "tcyA", "RBB-2026-0011", "2026-11-01")
        val billB = sampleBill(uid, "b_b", propB.propertyId, room101B.unitId, "t2", "tcyB", "RBB-2026-0012", "2026-11-01")
        val nameA = PdfExportService.buildBillPdfFileName(billA, room101A, propA, allUnits, allProps)
        val nameB = PdfExportService.buildBillPdfFileName(billB, room101B, propB, allUnits, allProps)
        assertEquals("Bill_Room-101_Sunrise-Heights_Dec-2026.pdf", nameA)
        assertEquals("Bill_Room-101_Palm-Residency_Dec-2026.pdf", nameB)
        assertNotEquals(nameA, nameB)

        // Invalid filesystem characters are sanitized
        val dirtyBill = sampleBill(uid, "b_dirty", propA.propertyId, dirtyUnit.unitId, "t3", "tcyD", "RBB-2026-0013", "2026-11-01")
        val sanitized = PdfExportService.buildBillPdfFileName(dirtyBill, dirtyUnit, propA, allUnits, allProps)
        assertFalse(sanitized.contains("/"))
        assertFalse(sanitized.contains(":"))
        assertFalse(sanitized.contains("*"))
        assertFalse(sanitized.contains("?"))
        assertFalse(sanitized.contains("<"))
        assertFalse(sanitized.contains(">"))
        assertFalse(sanitized.contains("|"))
        assertFalse(sanitized.contains("\\"))
        assertEquals("Bill_Room-102-A_Dec-2026.pdf", sanitized)
    }

    @Test
    fun `multiple payments for same unit and billing month produce sequential non-overwriting receipt PDFs`() {
        val uid = "landlord_rcp_1"
        val prop = sampleProperty(uid, "prop_1", "Jay Malhar Heights")
        val room101 = sampleUnit(uid, "unit_101", prop.propertyId, "Room 101", "ROOM")
        val shop1 = sampleUnit(uid, "unit_shop1", prop.propertyId, "Shop 1", "SHOP")
        val tenant = sampleTenant(uid, "ten_1", "Mangesh")
        val sepBill = sampleBill(uid, "bill_sep", prop.propertyId, room101.unitId, tenant.tenantId, "tcy_1", "RBB-2026-0001", "2026-08-01")
        val octShopBill = sampleBill(uid, "bill_oct", prop.propertyId, shop1.unitId, tenant.tenantId, "tcy_2", "RBB-2026-0002", "2026-09-01")

        val p1 = samplePayment(uid, "pay_1", sepBill.billId, prop.propertyId, room101.unitId, tenant.tenantId, 200_000L, "2026-09-05", 1000L)
        val p2 = samplePayment(uid, "pay_2", sepBill.billId, prop.propertyId, room101.unitId, tenant.tenantId, 200_000L, "2026-09-10", 2000L)
        val p3 = samplePayment(uid, "pay_3", sepBill.billId, prop.propertyId, room101.unitId, tenant.tenantId, 200_000L, "2026-09-15", 3000L)
        val pShop = samplePayment(uid, "pay_s1", octShopBill.billId, prop.propertyId, shop1.unitId, tenant.tenantId, 500_000L, "2026-10-08", 1500L)

        val r1 = sampleReceipt(uid, "rcp_1", p1.paymentId, sepBill.billId, "RBR-2026-0001")
        val r2 = sampleReceipt(uid, "rcp_2", p2.paymentId, sepBill.billId, "RBR-2026-0002")
        val r3 = sampleReceipt(uid, "rcp_3", p3.paymentId, sepBill.billId, "RBR-2026-0003")
        val rShop = sampleReceipt(uid, "rcp_s1", pShop.paymentId, octShopBill.billId, "RBR-2026-0004")

        val allPayments = listOf(p1, p2, p3, pShop)
        val allBills = listOf(sepBill, octShopBill)
        val allUnits = listOf(room101, shop1)
        val allProps = listOf(prop)

        val dir = pdfService.exportsDir()
        fun resolveAndWrite(
            payment: PaymentEntity,
            receipt: ReceiptEntity,
            bill: BillEntity,
            unit: UnitEntity,
            paymentsScope: List<PaymentEntity> = allPayments
        ): File {
            val seq = PdfExportService.computeReceiptSequenceForBill(payment, bill, paymentsScope, allBills)
            return pdfService.resolveNonOverwritingReceiptFile(
                dir = dir,
                payment = payment,
                receipt = receipt,
                bill = bill,
                unit = unit,
                property = prop,
                initialSequence = seq,
                allUnits = allUnits,
                allProperties = allProps
            ).apply {
                writeBytes("%PDF-1.4\n% Receipt No: ${receipt.receiptNumber}\n%%EOF\n".toByteArray())
            }
        }

        val f1 = resolveAndWrite(p1, r1, sepBill, room101)
        val f2 = resolveAndWrite(p2, r2, sepBill, room101)
        val f3 = resolveAndWrite(p3, r3, sepBill, room101)
        val fShop = resolveAndWrite(pShop, rShop, octShopBill, shop1)

        assertEquals("Receipt_Room-101_Sep-2026_01.pdf", f1.name)
        assertEquals("Receipt_Room-101_Sep-2026_02.pdf", f2.name)
        assertEquals("Receipt_Room-101_Sep-2026_03.pdf", f3.name)
        assertEquals("Receipt_Shop-1_Oct-2026_01.pdf", fShop.name)

        // Internal receipt numbers, payment IDs and bill IDs remain unchanged
        assertEquals("RBR-2026-0001", r1.receiptNumber)
        assertEquals("RBR-2026-0002", r2.receiptNumber)
        assertEquals("pay_2", r2.paymentId)
        assertEquals("bill_sep", r2.billId)

        // All files coexist on disk — none overwritten
        assertTrue(f1.exists() && f2.exists() && f3.exists() && fShop.exists())

        // FileProvider sharing and Downloads export preserve receipt filename
        assertTrue(pdfService.getShareUri(f2).toString().endsWith("Receipt_Room-101_Sep-2026_02.pdf"))
        assertEquals("Receipt_Room-101_Sep-2026_02.pdf", pdfService.savePdfToDownloads(f2).getOrThrow())

        // Re-exporting r2 deterministically reuses its own filename
        val f2Again = resolveAndWrite(p2, r2, sepBill, room101)
        assertEquals("Receipt_Room-101_Sep-2026_02.pdf", f2Again.name)

        // Even if an unknown payment is exported with an empty allPayments list, it NEVER overwrites _01.._03
        val p4 = samplePayment(uid, "pay_4", sepBill.billId, prop.propertyId, room101.unitId, tenant.tenantId, 10_000L, "2026-09-20", 4000L)
        val r4 = sampleReceipt(uid, "rcp_4", p4.paymentId, sepBill.billId, "RBR-2026-0005")
        val f4 = resolveAndWrite(p4, r4, sepBill, room101, paymentsScope = emptyList())
        assertEquals("Receipt_Room-101_Sep-2026_04.pdf", f4.name)
    }

    // -------------------------------------------------------------------------
    // PART 2: MOVE-IN ANNIVERSARY, MONTH-END CLAMPING & DAILY 11 AM / 5 PM SLOTS
    // -------------------------------------------------------------------------

    @Test
    fun `anniversary calculation handles regular move-in date and month-end clamping including leap years`() {
        // Regular move-in: 12 August 2026 -> 12 September 2026
        val augCycle1 = ReminderEngine.cycleWindowForIndex("2026-08-12", 1)
        assertEquals("2026-08-12", augCycle1.billingPeriodStart)
        assertEquals("2026-09-11", augCycle1.billingPeriodEnd)
        assertEquals("2026-09-12", augCycle1.dueDate)
        assertEquals("2026-10-12", augCycle1.nextDueDate)
        assertEquals("2026-09", augCycle1.cycleKey)
        assertEquals("2026-08", augCycle1.billYearMonth)

        // Not due before 12 September 2026
        assertNull(ReminderEngine.activeDueCycle("2026-08-12", "2026-09-11"))
        assertEquals("2026-09-12", ReminderEngine.activeDueCycle("2026-08-12", "2026-09-12")?.dueDate)

        // Month-end clamping (non-leap year 2026): Jan 31 -> Feb 28 -> Mar 31 -> Apr 30
        assertEquals("2026-02-28", ReminderEngine.cycleWindowForIndex("2026-01-31", 1).dueDate)
        assertEquals("2026-03-31", ReminderEngine.cycleWindowForIndex("2026-01-31", 2).dueDate)
        assertEquals("2026-04-30", ReminderEngine.cycleWindowForIndex("2026-01-31", 3).dueDate)

        // Month-end clamping (leap year 2028): Jan 31 -> Feb 29 -> Mar 31
        assertEquals("2028-02-29", ReminderEngine.cycleWindowForIndex("2028-01-31", 1).dueDate)
        assertEquals("2028-03-31", ReminderEngine.cycleWindowForIndex("2028-01-31", 2).dueDate)
    }

    @Test
    fun `full two-stage monthly workflow - 11 AM and 5 PM schedule, max 2 per day, reading stops reading reminders and switches to bill reminder, bill stops all reminders`() = runBlocking {
        val uid = "landlord_rem_1"
        val prop = repository.saveProperty(uid, null, "Jay Malhar Heights", "Pune", "Residential", 10, 3, null, null).getOrThrow()
        val room101 = repository.saveUnit(uid, null, prop.propertyId, "Room 101", "ROOM", "1st", 600_000L, 1200L, true, "M101", null).getOrThrow()
        val mangesh = repository.saveTenant(uid, null, "Mangesh", "9922888374", "INDIVIDUAL", 1, null, null).getOrThrow()
        val tenancy = repository.createTenancy(
            landlordId = uid,
            propertyId = prop.propertyId,
            unitId = room101.unitId,
            tenantId = mangesh.tenantId,
            moveInDate = "2026-08-12",
            monthlyRentPaise = 600_000L,
            electricityRatePaise = 1200L,
            initialMeterReading = 1000L,
            depositAmountPaise = 1_000_000L,
            depositReceivedDate = "2026-08-12"
        ).getOrThrow()

        // 1) Before 11:00 AM on anniversary (2026-09-12 09:30 IST): no reminder dispatched yet
        val res930 = repository.reconcileAndProcessReminders(
            landlordId = uid,
            nowMillis = ReminderEngine.epochMillisForLocalDateTime("2026-09-12", 9, 30, istZone),
            timeZone = istZone,
            emitDueNotifications = true,
            scheduleWork = false
        )
        assertEquals(0, res930.dispatches.size)
        assertEquals(
            ReminderEngine.epochMillisForLocalDateTime("2026-09-12", 11, 0, istZone),
            res930.nextTriggerAtMillis
        )

        // 2) At 11:00 AM on 2026-09-12: Stage 1 READING_PENDING fires with exact prompt copy
        val res1100 = repository.reconcileAndProcessReminders(
            landlordId = uid,
            nowMillis = ReminderEngine.epochMillisForLocalDateTime("2026-09-12", 11, 0, istZone),
            timeZone = istZone,
            emitDueNotifications = true,
            scheduleWork = false
        )
        assertEquals(1, res1100.dispatches.size)
        val d1 = res1100.dispatches.first()
        assertEquals(ReminderEngine.STAGE_READING_PENDING, d1.stage)
        assertEquals("Please record September reading for Room 101.", d1.message)
        assertEquals("2026-09-12_11", d1.slotKey)
        assertEquals(1, d1.reminder.dailySentCount)
        assertEquals(
            ReminderEngine.epochMillisForLocalDateTime("2026-09-12", 17, 0, istZone),
            res1100.nextTriggerAtMillis
        )

        // 3) Re-evaluating at 12:30 PM on same day MUST NOT send a duplicate for the 11 AM slot
        val res1230 = repository.reconcileAndProcessReminders(
            landlordId = uid,
            nowMillis = ReminderEngine.epochMillisForLocalDateTime("2026-09-12", 12, 30, istZone),
            timeZone = istZone,
            emitDueNotifications = true,
            scheduleWork = false
        )
        assertEquals(0, res1230.dispatches.size)

        // 4) Record electricity reading on 2026-09-12 -> stops reading reminders & transitions to BILL_PENDING
        val reading = repository.recordMeterReading(uid, prop.propertyId, room101.unitId, 1050L, "2026-09-12", null, false).getOrThrow()
        assertEquals(50L, reading.unitsConsumed)

        // Duplicate meter reading for the SAME tenancy & billing period must be prevented
        val dupReading = repository.recordMeterReading(uid, prop.propertyId, room101.unitId, 1060L, "2026-09-14", null, false)
        assertTrue("Duplicate reading in same billing period must fail", dupReading.isFailure)

        // Reminder NEVER auto-generates bills
        assertTrue(db.billingPaymentDao().getBills(uid).isEmpty())

        // 5) At 5:00 PM on 2026-09-12: Stage 2 BILL_PENDING fires (reading reminder stopped!)
        val res1700 = repository.reconcileAndProcessReminders(
            landlordId = uid,
            nowMillis = ReminderEngine.epochMillisForLocalDateTime("2026-09-12", 17, 0, istZone),
            timeZone = istZone,
            emitDueNotifications = true,
            scheduleWork = false
        )
        assertEquals(1, res1700.dispatches.size)
        val d2 = res1700.dispatches.first()
        assertEquals(ReminderEngine.STAGE_BILL_PENDING, d2.stage)
        assertEquals("Electricity reading recorded for Room 101. Please generate the Aug-Sep bill.", d2.message)
        assertEquals("2026-09-12_17", d2.slotKey)
        assertEquals(2, d2.reminder.dailySentCount)

        // 6) At 8:00 PM same day: max 2 reminders/day reached -> zero dispatches
        val res2000 = repository.reconcileAndProcessReminders(
            landlordId = uid,
            nowMillis = ReminderEngine.epochMillisForLocalDateTime("2026-09-12", 20, 0, istZone),
            timeZone = istZone,
            emitDueNotifications = true,
            scheduleWork = false
        )
        assertEquals(0, res2000.dispatches.size)

        // 7) Next day (2026-09-13 11:00 AM) while bill is STILL not generated -> continues reminding!
        val resNextDay11 = repository.reconcileAndProcessReminders(
            landlordId = uid,
            nowMillis = ReminderEngine.epochMillisForLocalDateTime("2026-09-13", 11, 0, istZone),
            timeZone = istZone,
            emitDueNotifications = true,
            scheduleWork = false
        )
        assertEquals(1, resNextDay11.dispatches.size)
        assertEquals(ReminderEngine.STAGE_BILL_PENDING, resNextDay11.dispatches.first().stage)
        assertEquals(1, resNextDay11.dispatches.first().reminder.dailySentCount)

        // 8) Landlord generates the monthly bill (2026-08 cycle, using the Sep 12 anniversary reading!)
        val bill = repository.generateIndividualBill(uid, tenancy.tenancyId, "2026-08").getOrThrow()
        assertEquals(60_000L, bill.electricityAmountPaise)
        assertEquals(660_000L, bill.totalPayablePaise)

        // Duplicate bill for same period is prevented
        val dupBill = repository.generateIndividualBill(uid, tenancy.tenancyId, "2026-08")
        assertTrue("Duplicate bill for same period must fail", dupBill.isFailure)

        // 9) At 5:00 PM on 2026-09-13 after bill generation -> zero reminders; next trigger is Oct 12 11:00 AM
        val resAfterBill = repository.reconcileAndProcessReminders(
            landlordId = uid,
            nowMillis = ReminderEngine.epochMillisForLocalDateTime("2026-09-13", 17, 0, istZone),
            timeZone = istZone,
            emitDueNotifications = true,
            scheduleWork = false
        )
        assertEquals(0, resAfterBill.dispatches.size)
        val storedRem = db.reminderDao().getReminder(uid, ReminderEngine.reminderIdFor(tenancy.tenancyId, "2026-09"))
        assertNotNull(storedRem)
        assertEquals(ReminderEngine.STAGE_COMPLETED, storedRem!!.stage)
        assertTrue(storedRem.readingCompleted && storedRem.billCompleted)
        assertEquals(
            ReminderEngine.epochMillisForLocalDateTime("2026-10-12", 11, 0, istZone),
            resAfterBill.nextTriggerAtMillis
        )
    }

    @Test
    fun `incomplete reading continues reminding across subsequent days until completed`() = runBlocking {
        val uid = "landlord_rem_days"
        val prop = repository.saveProperty(uid, null, "Sunrise", "Pune", "Residential", 5, 3, null, null).getOrThrow()
        val room = repository.saveUnit(uid, null, prop.propertyId, "Room 201", "ROOM", "2nd", 500_000L, 1000L, true, null, null).getOrThrow()
        val tenant = repository.saveTenant(uid, null, "Ramesh", "9999000011", "INDIVIDUAL", 1, null, null).getOrThrow()
        repository.createTenancy(uid, prop.propertyId, room.unitId, tenant.tenantId, "2026-08-12", 500_000L, 1000L, 100L, 0L, null).getOrThrow()

        // Day 1 (Sep 12): 11 AM & 5 PM
        assertEquals(1, repository.reconcileAndProcessReminders(uid, ReminderEngine.epochMillisForLocalDateTime("2026-09-12", 11, 0, istZone), istZone, true, false).dispatches.size)
        assertEquals(1, repository.reconcileAndProcessReminders(uid, ReminderEngine.epochMillisForLocalDateTime("2026-09-12", 17, 0, istZone), istZone, true, false).dispatches.size)
        // Day 2 (Sep 13): 11 AM & 5 PM
        assertEquals(1, repository.reconcileAndProcessReminders(uid, ReminderEngine.epochMillisForLocalDateTime("2026-09-13", 11, 0, istZone), istZone, true, false).dispatches.size)
        assertEquals(1, repository.reconcileAndProcessReminders(uid, ReminderEngine.epochMillisForLocalDateTime("2026-09-13", 17, 0, istZone), istZone, true, false).dispatches.size)
        // Day 3 (Sep 14): 11 AM still STAGE_READING_PENDING
        val day3 = repository.reconcileAndProcessReminders(uid, ReminderEngine.epochMillisForLocalDateTime("2026-09-14", 11, 0, istZone), istZone, true, false)
        assertEquals(1, day3.dispatches.size)
        assertEquals(ReminderEngine.STAGE_READING_PENDING, day3.dispatches.first().stage)
    }

    // -------------------------------------------------------------------------
    // PART 3: VACANT, MOVED-OUT, EDITED TENANCY, MULTI-TENANT & NON-METERED
    // -------------------------------------------------------------------------

    @Test
    fun `moved-out tenancy and vacant unit receive zero reminders and move-out cancels active reminders`() = runBlocking {
        val uid = "landlord_rem_vacant"
        val prop = repository.saveProperty(uid, null, "Shree Villa", "Pune", "Residential", 5, 3, null, null).getOrThrow()
        val occupiedUnit = repository.saveUnit(uid, null, prop.propertyId, "Room 101", "ROOM", "1st", 500_000L, 1000L, true, null, null).getOrThrow()
        // Vacant unit (no tenancy)
        repository.saveUnit(uid, null, prop.propertyId, "Room 102", "ROOM", "1st", 500_000L, 1000L, true, null, null).getOrThrow()
        val tenant = repository.saveTenant(uid, null, "Suresh", "9876543210", "INDIVIDUAL", 1, null, null).getOrThrow()
        val tenancy = repository.createTenancy(uid, prop.propertyId, occupiedUnit.unitId, tenant.tenantId, "2026-08-12", 500_000L, 1000L, 100L, 500_000L, "2026-08-12").getOrThrow()

        // Only Room 101 receives reminder (vacant Room 102 gets none)
        val beforeMoveOut = repository.reconcileAndProcessReminders(uid, ReminderEngine.epochMillisForLocalDateTime("2026-09-12", 11, 0, istZone), istZone, true, false)
        assertEquals(1, beforeMoveOut.dispatches.size)
        assertEquals(occupiedUnit.unitId, beforeMoveOut.dispatches.first().unitId)

        // Complete move-out -> pending reminder is immediately cancelled
        repository.completeMoveOut(
            landlordId = uid,
            tenancyId = tenancy.tenancyId,
            moveOutDate = "2026-09-12",
            finalMeterReading = 120L,
            refundAmountPaise = 500_000L,
            refundDate = "2026-09-12",
            generateFinalBill = false
        ).getOrThrow()

        val afterMoveOut = repository.reconcileAndProcessReminders(uid, ReminderEngine.epochMillisForLocalDateTime("2026-09-12", 17, 0, istZone), istZone, true, false)
        assertEquals(0, afterMoveOut.dispatches.size)
        assertNull(afterMoveOut.nextTriggerAtMillis)
        val rem = db.reminderDao().getReminder(uid, ReminderEngine.reminderIdFor(tenancy.tenancyId, "2026-09"))
        assertEquals(ReminderEngine.STAGE_CANCELLED, rem?.stage)
    }

    @Test
    fun `editing moveInDate or changing unit reschedules reminders and cancels obsolete cycles`() = runBlocking {
        val uid = "landlord_rem_edit"
        val prop = repository.saveProperty(uid, null, "Green Park", "Pune", "Residential", 5, 3, null, null).getOrThrow()
        val unit1 = repository.saveUnit(uid, null, prop.propertyId, "Room 101", "ROOM", "1st", 500_000L, 1000L, true, null, null).getOrThrow()
        val unit2 = repository.saveUnit(uid, null, prop.propertyId, "Room 105", "ROOM", "1st", 550_000L, 1000L, true, null, null).getOrThrow()
        val tenant = repository.saveTenant(uid, null, "Kiran", "9876500001", "INDIVIDUAL", 1, null, null).getOrThrow()
        val tenancy = repository.createTenancy(uid, prop.propertyId, unit1.unitId, tenant.tenantId, "2026-08-10", 500_000L, 1000L, 100L, 0L, null).getOrThrow()

        // On Sep 10 11:00 AM, Room 101 reminder is due
        val initial = repository.reconcileAndProcessReminders(uid, ReminderEngine.epochMillisForLocalDateTime("2026-09-10", 11, 0, istZone), istZone, true, false)
        assertEquals(1, initial.dispatches.size)
        assertEquals("Room 101", initial.dispatches.first().unitName)

        // Landlord edits tenancy: shifts moveInDate to 2026-08-20 AND reassigns to Room 105
        repository.updateTenancy(
            landlordId = uid,
            tenancyId = tenancy.tenancyId,
            newPropertyId = prop.propertyId,
            newUnitId = unit2.unitId,
            moveInDate = "2026-08-20",
            monthlyRentPaise = 550_000L,
            electricityRatePaise = 1000L,
            initialMeterReading = 200L,
            depositAmountPaise = 0L,
            depositReceivedDate = null,
            notes = null
        ).getOrThrow()

        // On Sep 10 5:00 PM: no longer due (new anniversary is Sep 20); stale reminder cancelled!
        val sep10Evening = repository.reconcileAndProcessReminders(uid, ReminderEngine.epochMillisForLocalDateTime("2026-09-10", 17, 0, istZone), istZone, true, false)
        assertEquals(0, sep10Evening.dispatches.size)
        assertEquals(
            ReminderEngine.epochMillisForLocalDateTime("2026-09-20", 11, 0, istZone),
            sep10Evening.nextTriggerAtMillis
        )

        // On Sep 20 11:00 AM: reminder fires for reassigned Room 105
        val sep20Morning = repository.reconcileAndProcessReminders(uid, ReminderEngine.epochMillisForLocalDateTime("2026-09-20", 11, 0, istZone), istZone, true, false)
        assertEquals(1, sep20Morning.dispatches.size)
        assertEquals(unit2.unitId, sep20Morning.dispatches.first().unitId)
        assertEquals("Please record September reading for Room 105.", sep20Morning.dispatches.first().message)
    }

    @Test
    fun `multiple active tenants with different move-in dates run independent schedules and non-metered unit skips reading stage`() = runBlocking {
        val uid = "landlord_rem_multi"
        val prop = repository.saveProperty(uid, null, "Metro Heights", "Pune", "Mixed", 10, 3, null, null).getOrThrow()
        val u5 = repository.saveUnit(uid, null, prop.propertyId, "Room 101", "ROOM", "1st", 500_000L, 1000L, true, null, null).getOrThrow()
        val u12 = repository.saveUnit(uid, null, prop.propertyId, "Room 102", "ROOM", "1st", 500_000L, 1000L, true, null, null).getOrThrow()
        val uShopNoMeter = repository.saveUnit(uid, null, prop.propertyId, "Shop 1", "SHOP", "Ground", 800_000L, 0L, false, null, null).getOrThrow()

        val t1 = repository.saveTenant(uid, null, "Amit", "9000000001", "INDIVIDUAL", 1, null, null).getOrThrow()
        val t2 = repository.saveTenant(uid, null, "Neha", "9000000002", "INDIVIDUAL", 1, null, null).getOrThrow()
        val t3 = repository.saveTenant(uid, null, "Vikas", "9000000003", "COMMERCIAL", 1, null, null).getOrThrow()

        repository.createTenancy(uid, prop.propertyId, u5.unitId, t1.tenantId, "2026-08-05", 500_000L, 1000L, 100L, 0L, null).getOrThrow()
        repository.createTenancy(uid, prop.propertyId, u12.unitId, t2.tenantId, "2026-08-12", 500_000L, 1000L, 200L, 0L, null).getOrThrow()
        repository.createTenancy(uid, prop.propertyId, uShopNoMeter.unitId, t3.tenantId, "2026-08-12", 800_000L, 0L, 0L, 0L, null).getOrThrow()

        // Sep 5 11:00 AM -> ONLY Amit (Room 101) fires
        val sep5 = repository.reconcileAndProcessReminders(uid, ReminderEngine.epochMillisForLocalDateTime("2026-09-05", 11, 0, istZone), istZone, true, false)
        assertEquals(1, sep5.dispatches.size)
        assertEquals(u5.unitId, sep5.dispatches.first().unitId)
        assertEquals(ReminderEngine.STAGE_READING_PENDING, sep5.dispatches.first().stage)

        // Sep 12 11:00 AM -> Amit (still incomplete) + Neha (READING_PENDING) + Vikas non-metered Shop 1 (BILL_PENDING directly!)
        val sep12 = repository.reconcileAndProcessReminders(uid, ReminderEngine.epochMillisForLocalDateTime("2026-09-12", 11, 0, istZone), istZone, true, false)
        assertEquals(3, sep12.dispatches.size)
        val byUnit = sep12.dispatches.associateBy { it.unitId }
        assertEquals(ReminderEngine.STAGE_READING_PENDING, byUnit[u5.unitId]?.stage)
        assertEquals(ReminderEngine.STAGE_READING_PENDING, byUnit[u12.unitId]?.stage)
        assertEquals(ReminderEngine.STAGE_BILL_PENDING, byUnit[uShopNoMeter.unitId]?.stage)
    }

    // -------------------------------------------------------------------------
    // PART 4: OFFLINE REBOOT RECOVERY, DEEP-LINK NAVIGATION & DB MIGRATION 2->3
    // -------------------------------------------------------------------------

    @Test
    fun `notification deep-link intents and boot receiver offline recovery work cleanly`() {
        val readingIntent = NotificationHelper.buildReminderIntent(
            context = context,
            action = NotificationHelper.ACTION_RECORD_READING,
            propertyId = "prop_1",
            unitId = "unit_101",
            tenancyId = "tcy_1",
            yearMonth = "2026-08"
        )
        val parsedReading = NotificationHelper.extractReminderTarget(readingIntent)
        assertNotNull(parsedReading)
        assertEquals(NotificationHelper.ACTION_RECORD_READING, parsedReading!!.action)
        assertEquals("prop_1", parsedReading.propertyId)
        assertEquals("unit_101", parsedReading.unitId)
        assertEquals("tcy_1", parsedReading.tenancyId)
        assertEquals("2026-08", parsedReading.yearMonth)

        NotificationHelper.clearReminderExtras(readingIntent)
        assertNull(NotificationHelper.extractReminderTarget(readingIntent))

        val billIntent = NotificationHelper.buildReminderIntent(
            context = context,
            action = NotificationHelper.ACTION_GENERATE_BILL,
            propertyId = "prop_1",
            unitId = "unit_101",
            tenancyId = "tcy_1",
            yearMonth = "2026-08"
        )
        val parsedBill = NotificationHelper.extractReminderTarget(billIntent)
        assertEquals(NotificationHelper.ACTION_GENERATE_BILL, parsedBill?.action)
        assertEquals("2026-08", parsedBill?.yearMonth)

        // Boot / update / timezone / clock receiver schedules immediate reconciliation for all 4 supported actions offline
        scheduledCalls.clear()
        MonthlyReminderScheduler.saveActiveLandlordId(context, "landlord_boot_1")
        assertEquals("landlord_boot_1", MonthlyReminderScheduler.getActiveLandlordId(context))
        val receiver = ReminderBootReceiver()
        ReminderBootReceiver.SUPPORTED_ACTIONS.forEach { action ->
            receiver.onReceive(context, Intent(action))
        }
        assertEquals(4, scheduledCalls.count { it.first == "ENQUEUE_IMMEDIATE" && it.second == "landlord_boot_1" })
        // Unsupported action is ignored cleanly
        receiver.onReceive(context, Intent("com.example.UNRELATED_ACTION"))
        assertEquals(4, scheduledCalls.size)
    }

    @Test
    fun `Room MIGRATION_2_3 creates tenancy_reminders table without losing existing data`() {
        val dbName = "migration_2_3_test.db"
        context.deleteDatabase(dbName)
        try {
            val helper = FrameworkSQLiteOpenHelperFactory().create(
                SupportSQLiteOpenHelper.Configuration.builder(context)
                    .name(dbName)
                    .callback(object : SupportSQLiteOpenHelper.Callback(2) {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            db.execSQL("CREATE TABLE IF NOT EXISTS sample_existing (id TEXT PRIMARY KEY NOT NULL, name TEXT NOT NULL)")
                            db.execSQL("INSERT INTO sample_existing (id, name) VALUES ('p1', 'Jay Malhar Heights')")
                        }

                        override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                    })
                    .build()
            )
            val sqlite = helper.writableDatabase
            RentBillBookDatabase.MIGRATION_2_3.migrate(sqlite)

            // Existing data preserved
            sqlite.query("SELECT name FROM sample_existing WHERE id = 'p1'").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("Jay Malhar Heights", c.getString(0))
            }

            // New tenancy_reminders table exists and accepts inserts
            sqlite.execSQL(
                """
                INSERT INTO tenancy_reminders (
                    reminderId, landlordId, tenancyId, propertyId, unitId, tenantId,
                    cycleKey, billingPeriodStart, billingPeriodEnd, dueDate,
                    stage, readingCompleted, billCompleted, readingId, billId,
                    lastNotifiedSlotKey, lastNotifiedDate, dailySentCount,
                    lastNotifiedDeviceId, createdAt, updatedAt
                ) VALUES (
                    'rem_t1_2026_09', 'uid1', 't1', 'p1', 'u1', 'ten1',
                    '2026-09', '2026-08-12', '2026-09-11', '2026-09-12',
                    'READING_PENDING', 0, 0, NULL, NULL,
                    NULL, NULL, 0, NULL, 1000, 1000
                )
                """.trimIndent()
            )
            sqlite.query("SELECT stage FROM tenancy_reminders WHERE reminderId = 'rem_t1_2026_09'").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("READING_PENDING", c.getString(0))
            }
            helper.close()
        } finally {
            context.deleteDatabase(dbName)
        }
    }

    // -------------------------------------------------------------------------
    // HELPERS
    // -------------------------------------------------------------------------

    private fun sampleLandlord(uid: String) = LandlordEntity(
        landlordId = uid,
        fullName = "Prakash Patil",
        email = "prakash@example.com",
        phone = "9823045123",
        profilePhotoPath = null,
        preferredLanguage = "en",
        accountStatus = "ACTIVE",
        createdAt = 1000L,
        updatedAt = 1000L
    )

    private fun sampleProperty(uid: String, id: String, name: String) = PropertyEntity(
        propertyId = id,
        landlordId = uid,
        propertyName = name,
        address = "Jejuri, Pune",
        propertyType = "Residential",
        totalUnits = 10,
        floorCount = 3,
        photoPath = null,
        notes = null,
        createdAt = 1000L,
        updatedAt = 1000L,
        isActive = true
    )

    private fun sampleUnit(uid: String, id: String, propId: String, name: String, type: String) = UnitEntity(
        unitId = id,
        landlordId = uid,
        propertyId = propId,
        unitName = name,
        unitType = type,
        floor = "1st",
        monthlyRentPaise = 600_000L,
        electricityRatePaise = 1200L,
        meterApplicable = true,
        meterNumber = "M1",
        occupancyStatus = "OCCUPIED",
        notes = null,
        createdAt = 1000L,
        updatedAt = 1000L
    )

    private fun sampleTenant(uid: String, id: String, name: String) = TenantEntity(
        tenantId = id,
        landlordId = uid,
        fullName = name,
        mobileNumber = "9922888374",
        tenantType = "INDIVIDUAL",
        memberCount = 1,
        profilePhotoPath = null,
        notes = null,
        createdAt = 1000L,
        updatedAt = 1000L
    )

    private fun sampleBill(
        uid: String,
        id: String,
        propId: String,
        unitId: String,
        tenantId: String,
        tenancyId: String,
        billNumber: String,
        periodStart: String
    ) = BillEntity(
        billId = id,
        landlordId = uid,
        billNumber = billNumber,
        propertyId = propId,
        unitId = unitId,
        tenantId = tenantId,
        tenancyId = tenancyId,
        billingPeriodStart = periodStart,
        billingPeriodEnd = com.thecorporatedeveloper.rentbillbook.core.common.DateUtils.addDays(
            com.thecorporatedeveloper.rentbillbook.core.common.DateUtils.anniversaryDate(periodStart, 1),
            -1
        ),
        billDate = periodStart,
        rentAmountPaise = 600_000L,
        electricityAmountPaise = 0L,
        previousOutstandingPaise = 0L,
        totalCurrentChargesPaise = 600_000L,
        totalPayablePaise = 600_000L,
        totalPaidPaise = 0L,
        remainingAmountPaise = 600_000L,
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
        propId: String,
        unitId: String,
        tenantId: String,
        amountPaise: Long,
        date: String,
        createdAt: Long
    ) = PaymentEntity(
        paymentId = id,
        landlordId = uid,
        paymentNumber = "PAY_$id",
        tenantId = tenantId,
        unitId = unitId,
        billId = billId,
        amountPaise = amountPaise,
        paymentMethod = "UPI",
        paymentDate = date,
        recordedAt = "2026-11-05T10:00:00Z",
        transactionReference = "TXN_$id",
        notes = null,
        proofDocumentId = null,
        syncStatus = "SYNCED",
        paymentStatus = "ACCEPTED",
        receiptId = null,
        idempotencyKey = "idem_$id",
        createdAt = createdAt
    )

    private fun sampleReceipt(uid: String, id: String, paymentId: String, billId: String, number: String) = ReceiptEntity(
        receiptId = id,
        landlordId = uid,
        receiptNumber = number,
        paymentId = paymentId,
        tenantId = "ten_1",
        billId = billId,
        amountPaise = 200_000L,
        receiptDate = "2026-11-05",
        pdfStoragePath = null,
        status = "ISSUED"
    )
}
