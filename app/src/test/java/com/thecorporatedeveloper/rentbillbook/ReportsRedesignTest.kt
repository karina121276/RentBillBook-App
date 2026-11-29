package com.thecorporatedeveloper.rentbillbook

import android.content.Context
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.thecorporatedeveloper.rentbillbook.core.common.DateUtils
import com.thecorporatedeveloper.rentbillbook.core.database.BillEntity
import com.thecorporatedeveloper.rentbillbook.core.database.DepositEntity
import com.thecorporatedeveloper.rentbillbook.core.database.PaymentAllocationEntity
import com.thecorporatedeveloper.rentbillbook.core.database.PaymentEntity
import com.thecorporatedeveloper.rentbillbook.core.database.PropertyEntity
import com.thecorporatedeveloper.rentbillbook.core.database.RentBillBookDatabase
import com.thecorporatedeveloper.rentbillbook.core.database.TenancyEntity
import com.thecorporatedeveloper.rentbillbook.core.database.TenantEntity
import com.thecorporatedeveloper.rentbillbook.core.database.UnitEntity
import com.thecorporatedeveloper.rentbillbook.core.firebase.FirestoreSyncService
import com.thecorporatedeveloper.rentbillbook.core.pdf.PdfExportService
import com.thecorporatedeveloper.rentbillbook.core.security.PinSecurityManager
import com.thecorporatedeveloper.rentbillbook.data.repository.RentBillBookRepository
import com.thecorporatedeveloper.rentbillbook.domain.model.FinancialReportTab
import com.thecorporatedeveloper.rentbillbook.domain.usecase.BillingEngine
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookViewModel
import com.thecorporatedeveloper.rentbillbook.feature.navigation.RentBillBookNavHost
import com.thecorporatedeveloper.rentbillbook.feature.reports.ReportsOverviewScreen
import com.thecorporatedeveloper.rentbillbook.ui.theme.RentBillBookTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class ReportsRedesignTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val uid = "landlord_reports_test"
    private val now = 1_760_000_000_000L

    private class TestHarness(
        val context: Context,
        val db: RentBillBookDatabase,
        val store: ViewModelStore,
        val viewModel: RentBillBookViewModel,
        val pdfService: PdfExportService
    ) {
        fun close() {
            store.clear()
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            db.close()
        }
    }

    private fun createHarness(): TestHarness {
        val context: Context = ApplicationProvider.getApplicationContext()
        val db = Room.inMemoryDatabaseBuilder(context, RentBillBookDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val securityManager = PinSecurityManager(context)
        val syncService = FirestoreSyncService(context, db)
        val repository = RentBillBookRepository(context, db, syncService, securityManager)
        val pdfService = PdfExportService(context)
        val store = ViewModelStore()
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return RentBillBookViewModel(
                    landlordId = uid,
                    landlordDisplayName = "Prashant Owner",
                    landlordEmail = "owner@rentbillbook.app",
                    repository = repository,
                    securityManager = securityManager,
                    pdfService = pdfService
                ) as T
            }
        }
        val vm = ViewModelProvider(store, factory)[RentBillBookViewModel::class.java]
        return TestHarness(context, db, store, vm, pdfService)
    }

    private fun seedStandardFixtures(db: RentBillBookDatabase) = runBlocking {
        val curMonth = DateUtils.currentYearMonth()
        val prevMonth = DateUtils.shiftYearMonth(curMonth, -1)
        val curYear = DateUtils.currentYear()
        val prevYearMonth = DateUtils.yearMonthOf(curYear - 1, 6)

        val prop = PropertyEntity(
            propertyId = "prop_1",
            landlordId = uid,
            propertyName = "Jay Malhar Heights",
            address = "Jejuri, Pune",
            propertyType = "Residential Building",
            totalUnits = 4,
            createdAt = now,
            updatedAt = now
        )
        val unit1 = UnitEntity(
            unitId = "unit_1",
            landlordId = uid,
            propertyId = "prop_1",
            unitName = "Room 101",
            unitType = "ROOM",
            monthlyRentPaise = 400_000L,
            electricityRatePaise = 1000L,
            occupancyStatus = "OCCUPIED",
            createdAt = now,
            updatedAt = now
        )
        val unit2 = UnitEntity(
            unitId = "unit_2",
            landlordId = uid,
            propertyId = "prop_1",
            unitName = "Shop 1",
            unitType = "SHOP",
            monthlyRentPaise = 600_000L,
            electricityRatePaise = 1200L,
            occupancyStatus = "OCCUPIED",
            createdAt = now,
            updatedAt = now
        )
        val tenant1 = TenantEntity(
            tenantId = "ten_1",
            landlordId = uid,
            fullName = "Aarav Kulkarni",
            mobileNumber = "9876543210",
            tenantType = "FAMILY",
            memberCount = 3,
            createdAt = now,
            updatedAt = now
        )
        val tenant2 = TenantEntity(
            tenantId = "ten_2",
            landlordId = uid,
            fullName = "Mangesh Hanumant",
            mobileNumber = "9922888374",
            tenantType = "INDIVIDUAL",
            memberCount = 1,
            createdAt = now,
            updatedAt = now
        )
        val tcy1 = TenancyEntity(
            tenancyId = "tcy_1",
            landlordId = uid,
            propertyId = "prop_1",
            unitId = "unit_1",
            tenantId = "ten_1",
            moveInDate = "$prevYearMonth-01",
            monthlyRentPaise = 400_000L,
            electricityRatePaise = 1000L,
            initialMeterReading = 100L,
            depositAmountPaise = 1_000_000L,
            tenancyStatus = "ACTIVE",
            createdAt = now,
            updatedAt = now
        )
        val tcy2 = TenancyEntity(
            tenancyId = "tcy_2",
            landlordId = uid,
            propertyId = "prop_1",
            unitId = "unit_2",
            tenantId = "ten_2",
            moveInDate = "$prevMonth-01",
            monthlyRentPaise = 600_000L,
            electricityRatePaise = 1200L,
            initialMeterReading = 200L,
            depositAmountPaise = 0L,
            tenancyStatus = "ACTIVE",
            createdAt = now,
            updatedAt = now
        )

        // Prompt example bill for current month: ₹4,920 billed, ₹2,000 collected, ₹2,920 pending (40.7% / 59.3%)
        val billCur = BillEntity(
            billId = "bill_cur",
            landlordId = uid,
            propertyId = "prop_1",
            unitId = "unit_1",
            tenancyId = "tcy_1",
            tenantId = "ten_1",
            billNumber = "RBB-$curYear-0001",
            billDate = "$curMonth-05",
            billingPeriodStart = "$curMonth-01",
            billingPeriodEnd = "$curMonth-28",
            rentAmountPaise = 400_000L,
            electricityAmountPaise = 92_000L,
            previousOutstandingPaise = 0L,
            totalCurrentChargesPaise = 492_000L,
            totalPayablePaise = 492_000L,
            totalPaidPaise = 200_000L,
            remainingAmountPaise = 292_000L,
            status = "PARTIALLY_PAID",
            createdAt = now,
            updatedAt = now
        )

        // Previous month bill on Shop 1: ₹6,000 billed, ₹6,000 collected, ₹0 pending
        val billPrevMonth = BillEntity(
            billId = "bill_prev_m",
            landlordId = uid,
            propertyId = "prop_1",
            unitId = "unit_2",
            tenancyId = "tcy_2",
            tenantId = "ten_2",
            billNumber = "RBB-$curYear-0002",
            billDate = "$prevMonth-05",
            billingPeriodStart = "$prevMonth-01",
            billingPeriodEnd = "$prevMonth-28",
            rentAmountPaise = 600_000L,
            electricityAmountPaise = 0L,
            previousOutstandingPaise = 0L,
            totalCurrentChargesPaise = 600_000L,
            totalPayablePaise = 600_000L,
            totalPaidPaise = 600_000L,
            remainingAmountPaise = 0L,
            status = "PAID",
            createdAt = now,
            updatedAt = now
        )

        // Previous year bill on Room 101: ₹3,000 billed, ₹3,000 collected
        val billPrevYear = BillEntity(
            billId = "bill_prev_y",
            landlordId = uid,
            propertyId = "prop_1",
            unitId = "unit_1",
            tenancyId = "tcy_1",
            tenantId = "ten_1",
            billNumber = "RBB-${curYear - 1}-0001",
            billDate = "$prevYearMonth-05",
            billingPeriodStart = "$prevYearMonth-01",
            billingPeriodEnd = "$prevYearMonth-28",
            rentAmountPaise = 300_000L,
            electricityAmountPaise = 0L,
            previousOutstandingPaise = 0L,
            totalCurrentChargesPaise = 300_000L,
            totalPayablePaise = 300_000L,
            totalPaidPaise = 300_000L,
            remainingAmountPaise = 0L,
            status = "PAID",
            createdAt = now,
            updatedAt = now
        )

        val payCur = PaymentEntity(
            paymentId = "pay_cur",
            landlordId = uid,
            paymentNumber = "PAY-$curYear-0001",
            billId = "bill_cur",
            tenantId = "ten_1",
            unitId = "unit_1",
            paymentDate = "$curMonth-10",
            recordedAt = "${curMonth}-10T10:00:00Z",
            amountPaise = 200_000L,
            paymentMethod = "UPI",
            paymentStatus = "ACCEPTED",
            idempotencyKey = "idem_pay_cur",
            createdAt = now
        )
        // Reversed payment in current month must NEVER be counted in Total Collection
        val payReversed = PaymentEntity(
            paymentId = "pay_rev",
            landlordId = uid,
            paymentNumber = "PAY-$curYear-0002",
            billId = "bill_cur",
            tenantId = "ten_1",
            unitId = "unit_1",
            paymentDate = "$curMonth-11",
            recordedAt = "${curMonth}-11T10:00:00Z",
            amountPaise = 100_000L,
            paymentMethod = "CASH",
            paymentStatus = "REVERSED",
            idempotencyKey = "idem_pay_rev",
            createdAt = now
        )
        val payPrevMonth = PaymentEntity(
            paymentId = "pay_prev_m",
            landlordId = uid,
            paymentNumber = "PAY-$curYear-0003",
            billId = "bill_prev_m",
            tenantId = "ten_2",
            unitId = "unit_2",
            paymentDate = "$prevMonth-10",
            recordedAt = "${prevMonth}-10T10:00:00Z",
            amountPaise = 600_000L,
            paymentMethod = "BANK_TRANSFER",
            paymentStatus = "ACCEPTED",
            idempotencyKey = "idem_pay_prev_m",
            createdAt = now
        )
        val payPrevYear = PaymentEntity(
            paymentId = "pay_prev_y",
            landlordId = uid,
            paymentNumber = "PAY-${curYear - 1}-0001",
            billId = "bill_prev_y",
            tenantId = "ten_1",
            unitId = "unit_1",
            paymentDate = "$prevYearMonth-10",
            recordedAt = "${prevYearMonth}-10T10:00:00Z",
            amountPaise = 300_000L,
            paymentMethod = "CASH",
            paymentStatus = "ACCEPTED",
            idempotencyKey = "idem_pay_prev_y",
            createdAt = now
        )

        val allocCur = PaymentAllocationEntity(
            allocationId = "alloc_cur",
            landlordId = uid,
            paymentId = "pay_cur",
            originalBillId = "bill_cur",
            allocatedAmountPaise = 200_000L,
            createdAt = now
        )
        val allocPrevM = PaymentAllocationEntity(
            allocationId = "alloc_prev_m",
            landlordId = uid,
            paymentId = "pay_prev_m",
            originalBillId = "bill_prev_m",
            allocatedAmountPaise = 600_000L,
            createdAt = now
        )
        val allocPrevY = PaymentAllocationEntity(
            allocationId = "alloc_prev_y",
            landlordId = uid,
            paymentId = "pay_prev_y",
            originalBillId = "bill_prev_y",
            allocatedAmountPaise = 300_000L,
            createdAt = now
        )
        // Security deposit must NEVER be included in Total Collection
        val deposit = DepositEntity(
            depositId = "dep_1",
            landlordId = uid,
            tenancyId = "tcy_1",
            tenantId = "ten_1",
            unitId = "unit_1",
            depositAmountPaise = 1_000_000L,
            receivedDate = "$curMonth-01",
            status = "ACTIVE",
            createdAt = now,
            updatedAt = now
        )

        db.propertyUnitDao().upsertProperty(prop)
        db.propertyUnitDao().upsertUnit(unit1)
        db.propertyUnitDao().upsertUnit(unit2)
        db.tenantTenancyDao().upsertTenant(tenant1)
        db.tenantTenancyDao().upsertTenant(tenant2)
        db.tenantTenancyDao().upsertTenancy(tcy1)
        db.tenantTenancyDao().upsertTenancy(tcy2)
        db.tenantTenancyDao().upsertDeposit(deposit)
        db.billingPaymentDao().upsertBill(billCur)
        db.billingPaymentDao().upsertBill(billPrevMonth)
        db.billingPaymentDao().upsertBill(billPrevYear)
        db.billingPaymentDao().upsertPayment(payCur)
        db.billingPaymentDao().upsertPayment(payReversed)
        db.billingPaymentDao().upsertPayment(payPrevMonth)
        db.billingPaymentDao().upsertPayment(payPrevYear)
        db.billingPaymentDao().upsertAllocations(listOf(allocCur, allocPrevM, allocPrevY))
    }

    @Test
    fun `financial calculation handles partial payments, reversed payments, carry-forward and zero billing`() {
        val bill1 = BillEntity(
            billId = "b1",
            landlordId = uid,
            propertyId = "p1",
            unitId = "u1",
            tenancyId = "tcy1",
            tenantId = "t1",
            billNumber = "RBB-2026-0001",
            billDate = "2026-10-15",
            billingPeriodStart = "2026-09-15",
            billingPeriodEnd = "2026-10-15",
            rentAmountPaise = 500_000L,
            electricityAmountPaise = 0L,
            previousOutstandingPaise = 0L,
            totalCurrentChargesPaise = 500_000L,
            totalPayablePaise = 500_000L,
            totalPaidPaise = 0L,
            remainingAmountPaise = 500_000L,
            status = "NOT_PAID",
            createdAt = now,
            updatedAt = now
        )
        // Second bill carries forward ₹5,000 previousOutstanding, own current charges = ₹4,920
        val bill2 = BillEntity(
            billId = "b2",
            landlordId = uid,
            propertyId = "p1",
            unitId = "u1",
            tenancyId = "tcy1",
            tenantId = "t1",
            billNumber = "RBB-2026-0002",
            billDate = "2026-11-15",
            billingPeriodStart = "2026-10-15",
            billingPeriodEnd = "2026-11-15",
            rentAmountPaise = 492_000L,
            electricityAmountPaise = 0L,
            previousOutstandingPaise = 500_000L,
            totalCurrentChargesPaise = 492_000L,
            totalPayablePaise = 992_000L,
            totalPaidPaise = 200_000L,
            remainingAmountPaise = 792_000L,
            status = "PARTIALLY_PAID",
            createdAt = now,
            updatedAt = now
        )
        val payNov = PaymentEntity(
            paymentId = "p_nov",
            landlordId = uid,
            paymentNumber = "PAY-2026-0001",
            billId = "b2",
            tenantId = "t1",
            unitId = "u1",
            paymentDate = "2026-11-20",
            recordedAt = "2026-11-20T10:00:00Z",
            amountPaise = 200_000L,
            paymentMethod = "UPI",
            paymentStatus = "ACCEPTED",
            idempotencyKey = "idem_p_nov",
            createdAt = now
        )
        val payReversed = PaymentEntity(
            paymentId = "p_rev",
            landlordId = uid,
            paymentNumber = "PAY-2026-0002",
            billId = "b2",
            tenantId = "t1",
            unitId = "u1",
            paymentDate = "2026-11-21",
            recordedAt = "2026-11-21T10:00:00Z",
            amountPaise = 150_000L,
            paymentMethod = "CASH",
            paymentStatus = "REVERSED",
            idempotencyKey = "idem_p_rev",
            createdAt = now
        )
        // Oldest-first allocation: ₹2,000 pays down bill1 first
        val alloc = PaymentAllocationEntity(
            allocationId = "a1",
            landlordId = uid,
            paymentId = "p_nov",
            originalBillId = "b1",
            allocatedAmountPaise = 200_000L,
            createdAt = now
        )

        // Yearly summary must NOT double count bill2's carried-forward previousOutstanding
        val yearly = BillingEngine.buildYearlyFinancialSummary(
            year = 2026,
            bills = listOf(bill1, bill2),
            payments = listOf(payNov, payNov, payReversed), // intentional duplicate + reversed
            allocations = listOf(alloc)
        )
        assertEquals(200_000L, yearly.totalCollectionPaise)
        assertEquals(992_000L, yearly.totalBilledPaise) // ₹5,000 + ₹4,920 (no carry-forward double count)
        assertEquals(792_000L, yearly.totalPendingPaise) // (5000 - 2000) + 4920 = ₹7,920

        // Prompt partial payment example: ₹4,920 billed, ₹2,000 collected, ₹2,920 pending -> 40.7% / 59.3%
        val singleBill = bill2.copy(
            billingPeriodStart = "2026-11-01",
            billingPeriodEnd = "2026-11-30",
            previousOutstandingPaise = 0L,
            totalPayablePaise = 492_000L,
            remainingAmountPaise = 292_000L
        )
        val singleAlloc = alloc.copy(originalBillId = "b2")
        val promptExample = BillingEngine.buildMonthlyFinancialSummary(
            yearMonth = "2026-11",
            bills = listOf(singleBill),
            payments = listOf(payNov, payReversed),
            allocations = listOf(singleAlloc)
        )
        assertEquals(200_000L, promptExample.totalCollectionPaise)
        assertEquals(492_000L, promptExample.totalBilledPaise)
        assertEquals(292_000L, promptExample.totalPendingPaise)
        assertEquals("40.7%", DateUtils.formatPercent(promptExample.collectedPercent))
        assertEquals("59.3%", DateUtils.formatPercent(promptExample.pendingPercent))

        // Zero-billing month produces 0.0% without NaN or division errors
        val zeroMonth = BillingEngine.buildMonthlyFinancialSummary(
            yearMonth = "2025-01",
            bills = listOf(singleBill),
            payments = listOf(payNov),
            allocations = listOf(singleAlloc)
        )
        assertEquals(0L, zeroMonth.totalCollectionPaise)
        assertEquals(0L, zeroMonth.totalBilledPaise)
        assertEquals(0L, zeroMonth.totalPendingPaise)
        assertFalse(zeroMonth.collectedPercent.isNaN())
        assertFalse(zeroMonth.pendingPercent.isNaN())
        assertEquals("0.0%", DateUtils.formatPercent(zeroMonth.collectedPercent))
        assertEquals("0.0%", DateUtils.formatPercent(zeroMonth.pendingPercent))
    }

    @Test
    fun `reports screen renders partial payment donut percentages, summary cards and prohibits extra breakdown cards`() {
        val h = createHarness()
        try {
            seedStandardFixtures(h.db)
            composeRule.setContent {
                val s by h.viewModel.uiState.collectAsStateWithLifecycle()
                RentBillBookTheme {
                    ReportsOverviewScreen(
                        state = s,
                        viewModel = h.viewModel,
                        onOpenMonthlyReport = {},
                        onOpenYearlyReport = {},
                        onOpenTenantReport = {},
                        onOpenUnitReport = {},
                        onOpenBackupExport = {}
                    )
                }
            }
            composeRule.waitUntil(5_000) {
                runCatching {
                    composeRule.onNodeWithTag("report_card_total_billed").assertTextContains("₹4,920", substring = true)
                    true
                }.getOrDefault(false)
            }

            // 3 Required Summary Cards
            composeRule.onNodeWithTag("report_card_total_collection").assertIsDisplayed().assertTextContains("₹2,000", substring = true)
            composeRule.onNodeWithTag("report_card_total_billed").assertIsDisplayed().assertTextContains("₹4,920", substring = true)
            composeRule.onNodeWithTag("report_card_total_pending").assertIsDisplayed().assertTextContains("₹2,920", substring = true)

            // Donut Chart Legends match cards & percentages (40.7% and 59.3%)
            composeRule.onNodeWithTag("donut_collected_legend")
                .assertIsDisplayed()
                .assertTextContains("₹2,000 (40.7%)", substring = true)
            composeRule.onNodeWithTag("donut_pending_legend")
                .assertIsDisplayed()
                .assertTextContains("₹2,920 (59.3%)", substring = true)

            // Prohibited separate cards must NOT exist
            composeRule.onNodeWithText("Rent Collection").assertDoesNotExist()
            composeRule.onNodeWithText("Electricity Collection").assertDoesNotExist()
            composeRule.onNodeWithText("Previous Balance Recovered").assertDoesNotExist()
        } finally {
            h.close()
        }
    }

    @Test
    fun `monthly and yearly tabs support arrow navigation and picker dialogs`() {
        val h = createHarness()
        try {
            seedStandardFixtures(h.db)
            val curMonth = DateUtils.currentYearMonth()
            val prevMonth = DateUtils.shiftYearMonth(curMonth, -1)
            val curYear = DateUtils.currentYear()

            composeRule.setContent {
                val s by h.viewModel.uiState.collectAsStateWithLifecycle()
                RentBillBookTheme {
                    ReportsOverviewScreen(
                        state = s,
                        viewModel = h.viewModel,
                        onOpenMonthlyReport = {},
                        onOpenYearlyReport = {},
                        onOpenTenantReport = {},
                        onOpenUnitReport = {},
                        onOpenBackupExport = {}
                    )
                }
            }
            composeRule.waitUntil(5_000) {
                runCatching {
                    composeRule.onNodeWithTag("report_card_total_billed").assertTextContains("₹4,920", substring = true)
                    true
                }.getOrDefault(false)
            }

            // Verify current month label and navigate previous -> next
            composeRule.onNodeWithTag("reports_month_selector")
                .assertTextContains(DateUtils.formatFullMonthLabel(curMonth), substring = true)
            composeRule.onNodeWithTag("reports_prev_month_btn").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("reports_month_selector")
                .assertTextContains(DateUtils.formatFullMonthLabel(prevMonth), substring = true)
            composeRule.onNodeWithTag("report_card_total_collection").assertTextContains("₹6,000", substring = true)
            composeRule.onNodeWithTag("report_card_total_pending").assertTextContains("₹0", substring = true)

            composeRule.onNodeWithTag("reports_next_month_btn").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("reports_month_selector")
                .assertTextContains(DateUtils.formatFullMonthLabel(curMonth), substring = true)

            // Open Month/Year Picker Dialog and pick Jan of previous year (zero-billing period)
            composeRule.onNodeWithTag("reports_month_selector").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("reports_month_picker_dialog").assertIsDisplayed()
            composeRule.onNodeWithTag("reports_picker_prev_year_btn").performClick()
            composeRule.onNodeWithTag("reports_month_option_1").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("reports_month_selector")
                .assertTextContains("January ${curYear - 1}", substring = true)
            composeRule.onNodeWithTag("report_card_total_billed").assertTextContains("₹0", substring = true)
            composeRule.onNodeWithTag("donut_collected_legend").assertTextContains("₹0 (0.0%)", substring = true)
            composeRule.onNodeWithTag("donut_pending_legend").assertTextContains("₹0 (0.0%)", substring = true)

            // Switch to Yearly Tab
            composeRule.onNodeWithTag("report_tab_yearly").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("reports_year_selector").assertTextContains(curYear.toString(), substring = true)

            // Verify prev/next year arrows & Year Picker Dialog
            composeRule.onNodeWithTag("reports_prev_year_btn").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("reports_year_selector").assertTextContains((curYear - 1).toString(), substring = true)
            composeRule.onNodeWithTag("report_card_total_collection").assertTextContains("₹3,000", substring = true)
            composeRule.onNodeWithTag("report_card_total_billed").assertTextContains("₹3,000", substring = true)

            composeRule.onNodeWithTag("reports_next_year_btn").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("reports_year_selector").assertTextContains(curYear.toString(), substring = true)

            composeRule.onNodeWithTag("reports_year_selector").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("reports_year_picker_dialog").assertIsDisplayed()
            composeRule.onNodeWithTag("reports_year_option_${curYear - 1}").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("reports_year_selector").assertTextContains((curYear - 1).toString(), substring = true)
        } finally {
            h.close()
        }
    }

    @Test
    fun `tenant-wise and unit-wise tabs allow searching and selecting entities`() {
        val h = createHarness()
        try {
            seedStandardFixtures(h.db)
            composeRule.setContent {
                val s by h.viewModel.uiState.collectAsStateWithLifecycle()
                RentBillBookTheme {
                    ReportsOverviewScreen(
                        state = s,
                        viewModel = h.viewModel,
                        onOpenMonthlyReport = {},
                        onOpenYearlyReport = {},
                        onOpenTenantReport = {},
                        onOpenUnitReport = {},
                        onOpenBackupExport = {}
                    )
                }
            }
            composeRule.waitUntil(5_000) {
                runCatching {
                    composeRule.onNodeWithTag("report_card_total_billed").assertTextContains("₹4,920", substring = true)
                    true
                }.getOrDefault(false)
            }

            // Switch to Tenant-wise tab (defaults to Aarav Kulkarni alphabetically)
            composeRule.onNodeWithTag("report_tab_tenant").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("reports_tenant_selector").assertTextContains("Aarav Kulkarni", substring = true)
            // Aarav total: ₹2,000 + ₹3,000 = ₹5,000 collected; ₹4,920 + ₹3,000 = ₹7,920 billed; ₹2,920 pending
            composeRule.onNodeWithTag("report_card_total_collection").assertTextContains("₹5,000", substring = true)
            composeRule.onNodeWithTag("report_card_total_billed").assertTextContains("₹7,920", substring = true)
            composeRule.onNodeWithTag("report_card_total_pending").assertTextContains("₹2,920", substring = true)

            // Search for Mangesh and select him
            composeRule.onNodeWithTag("reports_tenant_selector").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("reports_tenant_picker_dialog").assertIsDisplayed()
            composeRule.onNodeWithTag("reports_entity_search_input").performTextInput("Mangesh")
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("reports_tenant_option_ten_2").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("reports_tenant_selector").assertTextContains("Mangesh Hanumant", substring = true)
            composeRule.onNodeWithTag("report_card_total_collection").assertTextContains("₹6,000", substring = true)
            composeRule.onNodeWithTag("report_card_total_billed").assertTextContains("₹6,000", substring = true)
            composeRule.onNodeWithTag("report_card_total_pending").assertTextContains("₹0", substring = true)

            // Switch to Unit-wise tab, search Shop 1 and verify summary
            composeRule.onNodeWithTag("report_tab_unit").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("reports_unit_selector").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("reports_unit_picker_dialog").assertIsDisplayed()
            composeRule.onNodeWithTag("reports_entity_search_input").performTextInput("Shop")
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("reports_unit_option_unit_2").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("reports_unit_selector").assertTextContains("Shop 1", substring = true)
            composeRule.onNodeWithTag("report_card_total_collection").assertTextContains("₹6,000", substring = true)
            composeRule.onNodeWithTag("report_card_total_billed").assertTextContains("₹6,000", substring = true)
            composeRule.onNodeWithTag("report_card_total_pending").assertTextContains("₹0", substring = true)
        } finally {
            h.close()
        }
    }

    @Test
    fun `export report pdf generates valid pdf file and save action works from dialog`() {
        val h = createHarness()
        try {
            seedStandardFixtures(h.db)
            val summary = BillingEngine.buildFinancialReportSummary(
                reportType = FinancialReportTab.MONTHLY,
                periodOrSubjectLabel = "November 2026",
                fileTag = "2026-11",
                scopedBills = emptyList(),
                scopedPayments = emptyList(),
                allocations = emptyList()
            ).copy(
                totalCollectionPaise = 200_000L,
                totalBilledPaise = 492_000L,
                totalPendingPaise = 292_000L,
                collectedPercent = (200_000.0 / 492_000.0) * 100.0,
                pendingPercent = (292_000.0 / 492_000.0) * 100.0,
                billCount = 1,
                paymentCount = 1
            )
            val pdfFile = h.pdfService.generateFinancialReportPdf(summary, "Prashant Owner")
            assertTrue(pdfFile.exists())
            assertEquals("RentBillBook_Report_Monthly_2026-11.pdf", pdfFile.name)
            assertTrue(pdfFile.length() > 200L)
            val header = pdfFile.inputStream().use { it.readNBytes(4).decodeToString() }
            assertEquals("%PDF", header)

            composeRule.setContent {
                val s by h.viewModel.uiState.collectAsStateWithLifecycle()
                RentBillBookTheme {
                    ReportsOverviewScreen(
                        state = s,
                        viewModel = h.viewModel,
                        onOpenMonthlyReport = {},
                        onOpenYearlyReport = {},
                        onOpenTenantReport = {},
                        onOpenUnitReport = {},
                        onOpenBackupExport = {}
                    )
                }
            }
            composeRule.waitUntil(5_000) {
                runCatching {
                    composeRule.onNodeWithTag("export_report_pdf_btn").assertExists()
                    true
                }.getOrDefault(false)
            }

            composeRule.onNodeWithTag("export_report_pdf_btn").performScrollTo().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("report_pdf_dialog").assertIsDisplayed()
            composeRule.onNodeWithTag("report_pdf_share_btn").assertIsDisplayed()
            composeRule.onNodeWithTag("report_pdf_save_btn").assertIsDisplayed().performClick()

            composeRule.waitUntil(5_000) {
                h.viewModel.snackbarMessage.value?.contains("Saved", ignoreCase = true) == true
            }
            assertTrue(h.viewModel.snackbarMessage.value!!.contains(".pdf"))
        } finally {
            h.close()
        }
    }

    @Test
    fun `reports is accessible from settings and back navigation returns cleanly`() {
        val h = createHarness()
        var backDispatcher: OnBackPressedDispatcher? = null
        try {
            seedStandardFixtures(h.db)
            composeRule.setContent {
                backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
                RentBillBookTheme {
                    RentBillBookNavHost(viewModel = h.viewModel, onLogout = {})
                }
            }
            composeRule.onNodeWithTag("screen_dashboard").assertIsDisplayed()
            composeRule.onNodeWithTag("nav_tab_reports").assertDoesNotExist()

            // Navigate to Reports via Settings
            composeRule.onNodeWithTag("dashboard_settings_btn").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("screen_settings").assertIsDisplayed()

            composeRule.onNodeWithTag("settings_reports").performScrollTo().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("screen_reports").assertIsDisplayed()
            composeRule.onNodeWithTag("report_card_total_collection").assertIsDisplayed()

            // Back arrow returns to Settings
            composeRule.onNodeWithTag("reports_back_btn").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("screen_settings").assertIsDisplayed()

            // Re-open Reports and test Android Back stack return
            composeRule.onNodeWithTag("settings_reports").performScrollTo().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("screen_reports").assertIsDisplayed()

            composeRule.runOnUiThread {
                backDispatcher?.onBackPressed()
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("screen_settings").assertIsDisplayed()

            composeRule.runOnUiThread {
                backDispatcher?.onBackPressed()
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("screen_dashboard").assertIsDisplayed()
        } finally {
            h.close()
        }
    }
}
