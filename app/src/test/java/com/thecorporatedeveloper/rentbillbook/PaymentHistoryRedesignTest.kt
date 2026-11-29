package com.thecorporatedeveloper.rentbillbook

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.thecorporatedeveloper.rentbillbook.core.database.PaymentEntity
import com.thecorporatedeveloper.rentbillbook.core.database.PropertyEntity
import com.thecorporatedeveloper.rentbillbook.core.database.SyncQueueEntity
import com.thecorporatedeveloper.rentbillbook.core.database.TenantEntity
import com.thecorporatedeveloper.rentbillbook.core.database.UnitEntity
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbBottomNavigationBar
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookUiState
import com.thecorporatedeveloper.rentbillbook.feature.payments.PaymentHistoryFilters
import com.thecorporatedeveloper.rentbillbook.feature.payments.PaymentHistoryScreen
import com.thecorporatedeveloper.rentbillbook.feature.payments.PaymentHistoryStatusDisplay
import com.thecorporatedeveloper.rentbillbook.ui.theme.RentBillBookTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class PaymentHistoryRedesignTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val uid = "landlord_pay_test"
    private val baseNow = 1_764_326_940_000L // 28 Nov 2026

    private fun sampleState(): RentBillBookUiState {
        val prop1 = PropertyEntity(
            propertyId = "prop_1",
            landlordId = uid,
            propertyName = "Jay Malhar Heights",
            address = "Jejuri, Pune",
            propertyType = "Residential Building",
            totalUnits = 0,
            createdAt = baseNow,
            updatedAt = baseNow
        )
        val prop2 = PropertyEntity(
            propertyId = "prop_2",
            landlordId = uid,
            propertyName = "Shree Complex",
            address = "Hadapsar, Pune",
            propertyType = "Commercial Complex",
            totalUnits = 0,
            createdAt = baseNow,
            updatedAt = baseNow
        )
        val unit101 = UnitEntity(
            unitId = "u_101",
            landlordId = uid,
            propertyId = "prop_1",
            unitName = "Room 101",
            unitType = "ROOM",
            monthlyRentPaise = 400_000L,
            electricityRatePaise = 1200L,
            occupancyStatus = "OCCUPIED",
            createdAt = baseNow,
            updatedAt = baseNow
        )
        val unitShop1 = UnitEntity(
            unitId = "u_s1",
            landlordId = uid,
            propertyId = "prop_2",
            unitName = "Shop 1",
            unitType = "SHOP",
            monthlyRentPaise = 750_000L,
            electricityRatePaise = 1400L,
            occupancyStatus = "OCCUPIED",
            createdAt = baseNow,
            updatedAt = baseNow
        )
        val tenant1 = TenantEntity(
            tenantId = "t_1",
            landlordId = uid,
            fullName = "Mangesh",
            mobileNumber = "9876543210",
            createdAt = baseNow,
            updatedAt = baseNow
        )
        val tenant2 = TenantEntity(
            tenantId = "t_2",
            landlordId = uid,
            fullName = "Rajesh",
            mobileNumber = "9123456789",
            createdAt = baseNow,
            updatedAt = baseNow
        )

        val payments = listOf(
            // Nov 2026 synced accepted payment (2,000)
            PaymentEntity(
                paymentId = "pay_nov_accepted",
                landlordId = uid,
                paymentNumber = "PAY-01",
                tenantId = "t_1",
                unitId = "u_101",
                billId = "b_1",
                amountPaise = 200_000L,
                paymentMethod = "UPI",
                paymentDate = "2026-11-20",
                recordedAt = "2026-11-20T10:00:00Z",
                syncStatus = "SYNCED",
                paymentStatus = "ACCEPTED",
                idempotencyKey = "idem_1",
                createdAt = baseNow - 10_000L
            ),
            // Oct 2026 offline payment recorded on 28 Nov (createdAt in Nov, paymentDate in Oct!)
            PaymentEntity(
                paymentId = "pay_oct_pending_sync",
                landlordId = uid,
                paymentNumber = "PAY-02",
                tenantId = "t_2",
                unitId = "u_s1",
                billId = "b_2",
                amountPaise = 400_000L,
                paymentMethod = "CASH",
                paymentDate = "2026-10-15",
                recordedAt = "2026-11-28T09:00:00Z",
                syncStatus = "PENDING_SYNC",
                paymentStatus = "PENDING",
                idempotencyKey = "idem_2",
                createdAt = baseNow // Nov timestamp, must STILL filter under 2026-10!
            ),
            // Oct 2026 reversed payment (should NEVER count toward Total Payments or Received)
            PaymentEntity(
                paymentId = "pay_oct_reversed",
                landlordId = uid,
                paymentNumber = "PAY-03",
                tenantId = "t_1",
                unitId = "u_101",
                billId = "b_3",
                amountPaise = 500_000L,
                paymentMethod = "BANK_TRANSFER",
                paymentDate = "2026-10-05",
                recordedAt = "2026-10-05T11:00:00Z",
                syncStatus = "SYNCED",
                paymentStatus = "REVERSED",
                idempotencyKey = "idem_3",
                createdAt = baseNow - 500_000L
            ),
            // Sep 2026 accepted payment synced via payment entity, but queued in SyncQueue
            PaymentEntity(
                paymentId = "pay_sep_queued",
                landlordId = uid,
                paymentNumber = "PAY-04",
                tenantId = "t_1",
                unitId = "u_101",
                billId = "b_4",
                amountPaise = 468_000L,
                paymentMethod = "UPI",
                paymentDate = "2026-09-05",
                recordedAt = "2026-09-05T12:00:00Z",
                syncStatus = "SYNCED",
                paymentStatus = "ACCEPTED",
                idempotencyKey = "idem_4",
                createdAt = baseNow - 900_000L
            )
        )

        val syncQueue = listOf(
            SyncQueueEntity(
                operationId = "sq_1",
                landlordId = uid,
                entityType = "PAYMENT",
                entityId = "pay_oct_pending_sync",
                operationType = "CREATE",
                payload = "{}",
                createdAt = baseNow,
                syncStatus = "PENDING_SYNC"
            ),
            SyncQueueEntity(
                operationId = "sq_2",
                landlordId = uid,
                entityType = "PAYMENT",
                entityId = "pay_sep_queued",
                operationType = "UPDATE",
                payload = "{}",
                createdAt = baseNow - 5_000L,
                syncStatus = "PENDING_SYNC"
            )
        )

        return RentBillBookUiState(
            properties = listOf(prop1, prop2),
            units = listOf(unit101, unitShop1),
            tenants = listOf(tenant1, tenant2),
            payments = payments,
            syncQueue = syncQueue
        )
    }

    @Test
    fun `summary calculation excludes reversed payments and respects SyncQueue and paymentDate months`() {
        val state = sampleState()
        val pendingIds = PaymentHistoryFilters.pendingSyncPaymentIds(state.syncQueue)
        assertEquals(setOf("pay_oct_pending_sync", "pay_sep_queued"), pendingIds)

        val allMonths = PaymentHistoryFilters.availableMonths(state.payments)
        assertTrue(allMonths.first() == "ALL")
        assertTrue(allMonths.containsAll(listOf("2026-11", "2026-10", "2026-09")))

        val scopedAll = PaymentHistoryFilters.scopePayments(
            payments = state.payments,
            selectedMonth = "ALL",
            propertyIdFilter = null,
            tenantIdFilter = null,
            unitsById = state.units.associateBy { it.unitId }
        )
        val summaryAll = PaymentHistoryFilters.buildSummary(scopedAll, pendingIds)
        // Received: 2,000 (Nov) + 4,000 (Oct) + 4,680 (Sep) = 10,680 (1,068,000 paise); reversed 5,000 excluded
        assertEquals(1_068_000L, summaryAll.totalReceivedPaise)
        assertEquals(4, summaryAll.totalCount)
        assertEquals(3, summaryAll.receivedCount)
        assertEquals(2, summaryAll.pendingSyncCount)
        assertEquals(1, summaryAll.reversedCount)

        // Oct filter must use paymentDate (including pay_oct_pending_sync whose createdAt is Nov!)
        val scopedOct = PaymentHistoryFilters.scopePayments(
            payments = state.payments,
            selectedMonth = "2026-10",
            propertyIdFilter = null,
            tenantIdFilter = null,
            unitsById = state.units.associateBy { it.unitId }
        )
        assertEquals(listOf("pay_oct_pending_sync", "pay_oct_reversed"), scopedOct.map { it.paymentId })
        val summaryOct = PaymentHistoryFilters.buildSummary(scopedOct, pendingIds)
        assertEquals(400_000L, summaryOct.totalReceivedPaise)
        assertEquals(2, summaryOct.totalCount)
        assertEquals(1, summaryOct.receivedCount)
        assertEquals(1, summaryOct.pendingSyncCount)
        assertEquals(1, summaryOct.reversedCount)

        assertEquals(
            PaymentHistoryStatusDisplay.PENDING_SYNC,
            PaymentHistoryFilters.cardStatus(state.payments[3], pendingIds)
        )
    }

    @Test
    fun `header summary cards status chips month filter and actions render and update dynamically`() {
        val state = sampleState()
        var openedPaymentId: String? = null
        var recordClicked = false

        composeRule.setContent {
            RentBillBookTheme {
                PaymentHistoryScreen(
                    propertyIdFilter = null,
                    tenantIdFilter = null,
                    state = state,
                    onBack = null,
                    onOpenPaymentDetails = { openedPaymentId = it },
                    onRecordPayment = { recordClicked = true }
                )
            }
        }
        composeRule.waitForIdle()

        // Header checks (no back button on root Payments tab)
        composeRule.onNodeWithText("Payment History").assertIsDisplayed()
        composeRule.onNodeWithText("Record and track all tenant payments").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithTag("top_bar_back").fetchSemanticsNodes().size)

        // Summary card values
        composeRule.onNodeWithText("Total Payments").assertIsDisplayed()
        composeRule.onNodeWithText("₹10,680").assertIsDisplayed()
        composeRule.onNodeWithText("3 Payments").assertIsDisplayed()
        composeRule.onNodeWithText("2 Payments").assertIsDisplayed()

        // Month selector default and 4 filter chips with dynamic counts
        composeRule.onNodeWithText("All Months").assertIsDisplayed()
        composeRule.onNodeWithText("All (4)").assertIsDisplayed()
        composeRule.onNodeWithText("Received (3)").assertIsDisplayed()
        composeRule.onNodeWithText("Pending Sync (2)").assertIsDisplayed()
        composeRule.onNodeWithText("Reversed (1)").assertIsDisplayed()

        // Status filters: Pending Sync
        composeRule.onNodeWithTag("filter_PENDING_SYNC").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("payment_card_pay_oct_pending_sync").assertIsDisplayed()
        composeRule.onNodeWithTag("payment_card_pay_sep_queued").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithTag("payment_card_pay_nov_accepted").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("payment_card_pay_oct_reversed").fetchSemanticsNodes().size)

        // Status filters: Reversed
        composeRule.onNodeWithTag("filter_REVERSED").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("payment_card_pay_oct_reversed").assertIsDisplayed()
        composeRule.onNodeWithText("Reversed").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithTag("payment_card_pay_oct_pending_sync").fetchSemanticsNodes().size)

        // Status filters: Received (accepted + non-reversed pending sync)
        composeRule.onNodeWithTag("filter_RECEIVED").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("payment_card_pay_nov_accepted").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithTag("payment_card_pay_oct_reversed").fetchSemanticsNodes().size)

        // Back to All and select October 2026 via month selector
        composeRule.onNodeWithTag("filter_ALL").performClick()
        composeRule.onNodeWithTag("payment_month_selector").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("payment_month_option_2026-10").performClick()
        composeRule.waitForIdle()

        // Summary and chip counts update dynamically for October 2026
        composeRule.onNodeWithText("₹4,000").assertIsDisplayed()
        composeRule.onNodeWithText("All (2)").assertIsDisplayed()
        composeRule.onNodeWithText("Received (1)").assertIsDisplayed()
        composeRule.onNodeWithText("Pending Sync (1)").assertIsDisplayed()
        composeRule.onNodeWithText("Reversed (1)").assertIsDisplayed()
        composeRule.onNodeWithTag("payment_card_pay_oct_pending_sync").assertIsDisplayed()
        composeRule.onNodeWithTag("payment_card_pay_oct_reversed").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithTag("payment_card_pay_nov_accepted").fetchSemanticsNodes().size)

        // Tapping a payment card triggers PaymentDetails navigation callback
        composeRule.onNodeWithTag("payment_card_pay_oct_pending_sync").performClick()
        assertEquals("pay_oct_pending_sync", openedPaymentId)

        // Bottom + Record Payment button triggers record payment flow
        composeRule.onNodeWithTag("record_payment_bottom_btn").assertIsDisplayed()
        composeRule.onNodeWithText("+ Record Payment").assertIsDisplayed()
        composeRule.onNodeWithTag("record_payment_bottom_btn").performClick()
        assertTrue(recordClicked)
    }

    @Test
    fun `bottom navigation bar keeps all 5 tabs visible with Payments selected`() {
        var selectedTab: String? = null
        composeRule.setContent {
            RentBillBookTheme {
                RbbBottomNavigationBar(
                    currentTab = "payments",
                    onSelectTab = { selectedTab = it }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("nav_tab_home").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_properties").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_tenants").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_bills").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_payments").assertIsDisplayed().assertIsSelected()

        composeRule.onNodeWithTag("nav_tab_bills").performClick()
        assertEquals("bills", selectedTab)
    }
}
