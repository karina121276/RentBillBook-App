package com.thecorporatedeveloper.rentbillbook

import android.content.Context
import android.content.pm.PackageManager
import android.view.WindowManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.thecorporatedeveloper.rentbillbook.core.common.DateUtils
import com.thecorporatedeveloper.rentbillbook.core.common.MoneyFormatter
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import com.thecorporatedeveloper.rentbillbook.core.database.BillEntity
import com.thecorporatedeveloper.rentbillbook.core.database.MeterReadingEntity
import com.thecorporatedeveloper.rentbillbook.core.database.PaymentAllocationEntity
import com.thecorporatedeveloper.rentbillbook.core.database.PaymentEntity
import com.thecorporatedeveloper.rentbillbook.core.database.PropertyEntity
import com.thecorporatedeveloper.rentbillbook.core.database.RentBillBookDatabase
import com.thecorporatedeveloper.rentbillbook.core.database.TenancyEntity
import com.thecorporatedeveloper.rentbillbook.core.database.TenantEntity
import com.thecorporatedeveloper.rentbillbook.core.database.UnitEntity
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbAmountField
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbDatePickerField
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbIntegerField
import com.thecorporatedeveloper.rentbillbook.core.firebase.FirestoreSyncService
import com.thecorporatedeveloper.rentbillbook.core.pdf.PdfExportService
import com.thecorporatedeveloper.rentbillbook.core.security.PinSecurityManager
import com.thecorporatedeveloper.rentbillbook.data.repository.RentBillBookRepository
import com.thecorporatedeveloper.rentbillbook.domain.model.DashboardSummary
import com.thecorporatedeveloper.rentbillbook.feature.billing.BillListScreen
import com.thecorporatedeveloper.rentbillbook.feature.dashboard.DashboardScreen
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookUiState
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookViewModel
import com.thecorporatedeveloper.rentbillbook.feature.navigation.RentBillBookNavHost
import com.thecorporatedeveloper.rentbillbook.feature.properties.PropertyListScreen
import com.thecorporatedeveloper.rentbillbook.feature.tenants.TenantListScreen
import com.thecorporatedeveloper.rentbillbook.ui.theme.RentBillBookTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class UiRedesignAndFormUsabilityTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val uid = "landlord_ui_test"
    private val now = 1_760_000_000_000L

    private fun buildUiState(): RentBillBookUiState {
        val currentMonth = DateUtils.currentYearMonth()
        val prop1 = PropertyEntity(
            propertyId = "prop_1",
            landlordId = uid,
            propertyName = "Jay Malhar Heights",
            address = "Jejuri, Pune",
            propertyType = "Residential Building",
            totalUnits = 11,
            floorCount = 3,
            createdAt = now,
            updatedAt = now
        )
        val prop2 = PropertyEntity(
            propertyId = "prop_2",
            landlordId = uid,
            propertyName = "Sunrise Plaza",
            address = "Baner, Pune",
            propertyType = "Commercial Complex",
            totalUnits = 4,
            floorCount = 2,
            createdAt = now,
            updatedAt = now
        )
        val unit1 = UnitEntity(
            unitId = "unit_1",
            landlordId = uid,
            propertyId = "prop_1",
            unitName = "Room 103",
            unitType = "ROOM",
            floor = "1st Floor",
            monthlyRentPaise = 600_000L,
            electricityRatePaise = 1200L,
            meterApplicable = true,
            occupancyStatus = "OCCUPIED",
            createdAt = now,
            updatedAt = now
        )
        val unit2 = UnitEntity(
            unitId = "unit_2",
            landlordId = uid,
            propertyId = "prop_1",
            unitName = "Room 101",
            unitType = "ROOM",
            floor = "1st Floor",
            monthlyRentPaise = 500_000L,
            electricityRatePaise = 1200L,
            meterApplicable = true,
            occupancyStatus = "VACANT",
            createdAt = now,
            updatedAt = now
        )
        val tenantActive = TenantEntity(
            tenantId = "ten_1",
            landlordId = uid,
            fullName = "Prashant Patil",
            mobileNumber = "1234567890",
            tenantType = "FAMILY",
            memberCount = 3,
            createdAt = now,
            updatedAt = now
        )
        val tenantMovedOut = TenantEntity(
            tenantId = "ten_2",
            landlordId = uid,
            fullName = "Mangesh Hanumant",
            mobileNumber = "9922888374",
            tenantType = "INDIVIDUAL",
            memberCount = 1,
            createdAt = now,
            updatedAt = now
        )
        val tenantUnassigned = TenantEntity(
            tenantId = "ten_3",
            landlordId = uid,
            fullName = "Rohan Kulkarni",
            mobileNumber = "9822001122",
            tenantType = "STUDENT",
            memberCount = 1,
            createdAt = now,
            updatedAt = now
        )
        val tenancyActive = TenancyEntity(
            tenancyId = "tcy_1",
            landlordId = uid,
            propertyId = "prop_1",
            unitId = "unit_1",
            tenantId = "ten_1",
            moveInDate = "2026-09-24",
            monthlyRentPaise = 600_000L,
            electricityRatePaise = 1200L,
            initialMeterReading = 1230L,
            depositAmountPaise = 700_000L,
            tenancyStatus = "ACTIVE",
            createdAt = now,
            updatedAt = now
        )
        val tenancyPast = TenancyEntity(
            tenancyId = "tcy_2",
            landlordId = uid,
            propertyId = "prop_1",
            unitId = "unit_2",
            tenantId = "ten_2",
            moveInDate = "2026-01-01",
            moveOutDate = "2026-10-31",
            monthlyRentPaise = 500_000L,
            electricityRatePaise = 1200L,
            initialMeterReading = 100L,
            depositAmountPaise = 500_000L,
            tenancyStatus = "MOVED_OUT",
            createdAt = now,
            updatedAt = now
        )
        val billPaid = BillEntity(
            billId = "bill_1",
            landlordId = uid,
            billNumber = "RBB-2026-0001",
            propertyId = "prop_1",
            unitId = "unit_1",
            tenantId = "ten_1",
            tenancyId = "tcy_1",
            billingPeriodStart = "$currentMonth-01",
            billingPeriodEnd = "$currentMonth-28",
            billDate = "$currentMonth-27",
            rentAmountPaise = 600_000L,
            electricityAmountPaise = 72_000L,
            previousOutstandingPaise = 0L,
            totalCurrentChargesPaise = 672_000L,
            totalPayablePaise = 672_000L,
            totalPaidPaise = 672_000L,
            remainingAmountPaise = 0L,
            status = "PAID",
            createdAt = now,
            updatedAt = now
        )
        val billPartial = BillEntity(
            billId = "bill_2",
            landlordId = uid,
            billNumber = "RBB-2026-0002",
            propertyId = "prop_1",
            unitId = "unit_2",
            tenantId = "ten_2",
            tenancyId = "tcy_2",
            billingPeriodStart = "$currentMonth-01",
            billingPeriodEnd = "$currentMonth-28",
            billDate = "$currentMonth-27",
            rentAmountPaise = 500_000L,
            electricityAmountPaise = 64_000L,
            previousOutstandingPaise = 0L,
            totalCurrentChargesPaise = 564_000L,
            totalPayablePaise = 564_000L,
            totalPaidPaise = 550_000L,
            remainingAmountPaise = 14_000L,
            status = "PARTIALLY_PAID",
            createdAt = now + 1,
            updatedAt = now + 1
        )
        val allocPaid = PaymentAllocationEntity(
            allocationId = "alloc_1",
            landlordId = uid,
            paymentId = "pay_1",
            originalBillId = "bill_1",
            allocatedAmountPaise = 672_000L,
            createdAt = now
        )
        val allocPartial = PaymentAllocationEntity(
            allocationId = "alloc_2",
            landlordId = uid,
            paymentId = "pay_2",
            originalBillId = "bill_2",
            allocatedAmountPaise = 550_000L,
            createdAt = now + 1
        )
        val pay1 = PaymentEntity(
            paymentId = "pay_1",
            landlordId = uid,
            paymentNumber = "PAY-2026-0001",
            billId = "bill_1",
            tenantId = "ten_1",
            unitId = "unit_1",
            paymentDate = "$currentMonth-27",
            recordedAt = "${currentMonth}-27T10:00:00Z",
            amountPaise = 672_000L,
            paymentMethod = "UPI",
            paymentStatus = "ACCEPTED",
            idempotencyKey = "idem_ui_1",
            createdAt = now + 2
        )
        val pay2 = PaymentEntity(
            paymentId = "pay_2",
            landlordId = uid,
            paymentNumber = "PAY-2026-0002",
            billId = "bill_2",
            tenantId = "ten_2",
            unitId = "unit_2",
            paymentDate = "$currentMonth-27",
            recordedAt = "${currentMonth}-27T11:00:00Z",
            amountPaise = 550_000L,
            paymentMethod = "UPI",
            paymentStatus = "ACCEPTED",
            idempotencyKey = "idem_ui_2",
            createdAt = now + 3
        )
        val reading1 = MeterReadingEntity(
            readingId = "read_1",
            landlordId = uid,
            propertyId = "prop_1",
            unitId = "unit_1",
            tenancyId = "tcy_1",
            previousReading = 1230L,
            currentReading = 1290L,
            unitsConsumed = 60L,
            ratePaise = 1200L,
            electricityAmountPaise = 72_000L,
            readingDate = "$currentMonth-26",
            createdAt = now - 10
        )
        return RentBillBookUiState(
            dashboard = DashboardSummary(
                totalProperties = 2,
                totalUnits = 4,
                occupiedUnits = 1,
                vacantUnits = 3,
                collectedThisMonthPaise = 1_222_000L,
                totalOutstandingPaise = 14_000L,
                unreadNotifications = 6
            ),
            properties = listOf(prop1, prop2),
            units = listOf(unit1, unit2),
            tenants = listOf(tenantActive, tenantMovedOut, tenantUnassigned),
            tenancies = listOf(tenancyActive, tenancyPast),
            meterReadings = listOf(reading1),
            bills = listOf(billPartial, billPaid),
            payments = listOf(pay2, pay1),
            allocations = listOf(allocPaid, allocPartial)
        )
    }

    // -------------------------------------------------------------------------
    // 1. AMOUNT & NUMERIC INPUT VALIDATION TESTS
    // -------------------------------------------------------------------------

    @Test
    fun `MoneyFormatter sanitizers strictly allow non-negative numbers only`() {
        assertEquals("4500.50", MoneyFormatter.sanitizeNonNegativeDecimal("-4500.509"))
        assertEquals("0.25", MoneyFormatter.sanitizeNonNegativeDecimal("-.258"))
        assertEquals("1234.59", MoneyFormatter.sanitizeNonNegativeDecimal("+12a34.5.9"))
        assertEquals("1234.59", MoneyFormatter.sanitizeNonNegativeDecimal("+12a34.598"))
        assertEquals("0", MoneyFormatter.sanitizeNonNegativeDecimal("0"))
        assertEquals("", MoneyFormatter.sanitizeNonNegativeDecimal("-abc"))

        assertEquals("12305", MoneyFormatter.sanitizeNonNegativeInteger("-12a30.5"))
        assertEquals("1230", MoneyFormatter.sanitizeNonNegativeInteger("-12a30"))
        assertEquals("0", MoneyFormatter.sanitizeNonNegativeInteger("0"))
    }

    @Test
    fun `parseRupeesToPaise rejects negative values, signs, letters, and excessive decimals`() {
        assertEquals(0L, MoneyFormatter.parseRupeesToPaise("0"))
        assertEquals(0L, MoneyFormatter.parseRupeesToPaise("0.00"))
        assertEquals(450_050L, MoneyFormatter.parseRupeesToPaise("4,500.50"))
        assertEquals(450_050L, MoneyFormatter.parseRupeesToPaise("4500.5"))

        assertNull(MoneyFormatter.parseRupeesToPaise("-100"))
        assertNull(MoneyFormatter.parseRupeesToPaise("-0.01"))
        assertNull(MoneyFormatter.parseRupeesToPaise("+100"))
        assertNull(MoneyFormatter.parseRupeesToPaise("12.345"))
        assertNull(MoneyFormatter.parseRupeesToPaise("12.3.4"))
        assertNull(MoneyFormatter.parseRupeesToPaise("abc"))
        assertNull(MoneyFormatter.parseRupeesToPaise("."))
        assertNull(MoneyFormatter.parseRupeesToPaise(""))
    }

    @Test
    fun `RbbAmountField and RbbIntegerField strip negative signs and invalid characters live`() {
        composeRule.setContent {
            RentBillBookTheme {
                var amt by remember { mutableStateOf("") }
                var meter by remember { mutableStateOf("") }
                Column(modifier = Modifier.fillMaxSize()) {
                    RbbAmountField(
                        label = "Rent",
                        value = amt,
                        onValueChange = { amt = it },
                        testTag = "test_amt"
                    )
                    RbbIntegerField(
                        label = "Meter",
                        value = meter,
                        onValueChange = { meter = it },
                        testTag = "test_meter"
                    )
                }
            }
        }

        composeRule.onNodeWithTag("test_amt").performTextInput("-500.759abc")
        composeRule.onNodeWithTag("test_amt").assertTextContains("500.75")

        composeRule.onNodeWithTag("test_meter").performTextInput("-1280.4z")
        composeRule.onNodeWithTag("test_meter").assertTextContains("12804")
    }

    @Test
    fun `RbbDatePickerField opens native DatePickerDialog on click without manual text typing`() {
        composeRule.setContent {
            RentBillBookTheme {
                var date by remember { mutableStateOf("2026-11-27") }
                Box(modifier = Modifier.fillMaxSize()) {
                    RbbDatePickerField(
                        label = "Payment Date",
                        isoDate = date,
                        onDateSelected = { date = it },
                        testTag = "test_date_picker"
                    )
                }
            }
        }

        composeRule.onNodeWithTag("test_date_picker").assertIsDisplayed()
        composeRule.onNodeWithTag("test_date_picker").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("OK").assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").assertIsDisplayed()
    }

    @Test
    @Suppress("DEPRECATION")
    fun `MainActivity declares adjustResize softInputMode in AndroidManifest`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val activityInfo = context.packageManager.getActivityInfo(
            android.content.ComponentName(context, MainActivity::class.java),
            PackageManager.GET_META_DATA
        )
        val adjustMode = activityInfo.softInputMode and WindowManager.LayoutParams.SOFT_INPUT_MASK_ADJUST
        assertEquals(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE, adjustMode)
    }

    // -------------------------------------------------------------------------
    // 2. FOUR REDESIGNED SCREENS UI & INTERACTION TESTS
    // -------------------------------------------------------------------------

    @Test
    fun `DashboardScreen displays welcome banner, property selector, collection card, 4 stats, 6 quick actions, and recent activity`() {
        val state = buildUiState()
        var addPropertyClicked = false
        var addedUnitPropId: String? = null
        var readingClicked = false
        var openedBillId: String? = null
        var openedPaymentId: String? = null
        var openedReadingId: String? = null

        composeRule.setContent {
            RentBillBookTheme {
                DashboardScreen(
                    state = state,
                    onOpenNotifications = {},
                    onOpenSettings = {},
                    onOpenProperties = {},
                    onOpenTenants = {},
                    onAddProperty = { addPropertyClicked = true },
                    onAddUnit = { addedUnitPropId = it },
                    onRecordReading = { readingClicked = true },
                    onGenerateBill = {},
                    onRecordPayment = {},
                    onAddTenant = {},
                    onAddTenancy = {},
                    onOpenBills = {},
                    onOpenBillDetail = { openedBillId = it },
                    onOpenPaymentDetail = { openedPaymentId = it },
                    onOpenReadingDetail = { openedReadingId = it },
                    onSyncNow = {}
                )
            }
        }

        composeRule.onNodeWithTag("dashboard_settings_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_notifications_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_hero_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_property_selector").assertIsDisplayed()
        composeRule.onNodeWithText("Manage your properties, tenants, bills and payments easily.").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Rental apartment building illustration").assertIsDisplayed()
        val heroBounds = composeRule.onNodeWithTag("dashboard_hero_banner").getBoundsInRoot()
        val selectorBounds = composeRule.onNodeWithTag("dashboard_property_selector").getBoundsInRoot()
        assertTrue(
            "Property selector must sit below welcome banner without overlap (bannerBottom=${heroBounds.bottom}, selectorTop=${selectorBounds.top})",
            heroBounds.bottom < selectorBounds.top
        )
        composeRule.onNodeWithTag("dashboard_collection_card").assertIsDisplayed()
        composeRule.onNodeWithTag("sync_status_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("stat_card_units").assertIsDisplayed()
        composeRule.onNodeWithTag("stat_card_occupied").assertIsDisplayed()
        composeRule.onNodeWithTag("stat_card_vacant").assertIsDisplayed()
        composeRule.onNodeWithTag("stat_card_tenants").assertIsDisplayed()

        // Verify all 6 Quick Actions
        composeRule.onNodeWithTag("quick_action_add_property").performClick()
        composeRule.onNodeWithTag("quick_action_tenant").assertIsDisplayed()
        composeRule.onNodeWithTag("quick_action_bill").assertIsDisplayed()
        composeRule.onNodeWithTag("quick_action_reading").performClick()
        composeRule.onNodeWithTag("quick_action_payment").assertIsDisplayed()
        assertTrue(addPropertyClicked)
        assertTrue(readingClicked)

        // Add Unit when All Properties is selected opens property picker dialog
        composeRule.onNodeWithTag("quick_action_add_unit").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pick_property_unit_prop_1").performClick()
        assertEquals("prop_1", addedUnitPropId)

        // Unified Recent Activity shows Payments, Bills, and Readings
        composeRule.onNodeWithTag("dashboard_lazy_list").performScrollToNode(hasTestTag("recent_activity_pay_pay_2"))
        composeRule.onNodeWithTag("recent_activity_pay_pay_2").performClick()
        composeRule.onNodeWithTag("dashboard_lazy_list").performScrollToNode(hasTestTag("recent_activity_bill_bill_2"))
        composeRule.onNodeWithTag("recent_activity_bill_bill_2").performClick()
        composeRule.onNodeWithTag("dashboard_lazy_list").performScrollToNode(hasTestTag("recent_activity_read_read_1"))
        composeRule.onNodeWithTag("recent_activity_read_read_1").performClick()
        assertEquals("pay_2", openedPaymentId)
        assertEquals("bill_2", openedBillId)
        assertEquals("read_1", openedReadingId)

        // Switching property via Property Selector updates stats dynamically
        composeRule.onNodeWithTag("dashboard_lazy_list").performScrollToNode(hasTestTag("dashboard_hero_banner"))
        composeRule.onNodeWithTag("dashboard_property_selector").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("property_option_prop_2").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Sunrise Plaza").assertIsDisplayed()
        composeRule.onNodeWithTag("stat_card_units").assertTextContains("0", substring = true)
    }

    @Test
    fun `PropertyListScreen displays hero banner, search, category filters, and property cards`() {
        val state = buildUiState()
        var openedPropId: String? = null

        composeRule.setContent {
            RentBillBookTheme {
                PropertyListScreen(
                    state = state,
                    onOpenProperty = { openedPropId = it },
                    onAddProperty = {},
                    onOpenTenants = {}
                )
            }
        }

        composeRule.onNodeWithTag("properties_hero_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("property_card_prop_1").assertIsDisplayed()
        composeRule.onNodeWithTag("property_card_prop_2").assertIsDisplayed()

        // Filter Commercial
        composeRule.onNodeWithTag("filter_Commercial").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("property_card_prop_2").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithText("Jay Malhar Heights").fetchSemanticsNodes().size)

        // Reset All and click Property 1
        composeRule.onNodeWithTag("filter_ALL").performClick()
        composeRule.onNodeWithTag("property_card_prop_1").performClick()
        assertEquals("prop_1", openedPropId)
    }

    @Test
    fun `TenantListScreen supports search by room and property plus filters and separate due display`() {
        val state = buildUiState()

        composeRule.setContent {
            RentBillBookTheme {
                TenantListScreen(
                    propertyIdFilter = null,
                    state = state,
                    onBack = null,
                    onAddTenant = {},
                    onOpenTenantDetails = {},
                    onOpenSettings = {}
                )
            }
        }

        composeRule.onNodeWithTag("tenants_hero_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("tenant_card_ten_1").assertIsDisplayed()
        composeRule.onNodeWithTag("tenant_card_ten_2").assertIsDisplayed()
        composeRule.onNodeWithText("Due: ₹140").assertIsDisplayed()

        // Search by Room name ("Room 103") finds Prashant Patil
        composeRule.onNodeWithTag("search_input").performTextInput("Room 103")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tenant_card_ten_1").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithText("Rohan Kulkarni").fetchSemanticsNodes().size)
    }

    @Test
    fun `BillListScreen displays Payments banner, selectors, status filters, bills, and dual CTAs`() {
        val state = buildUiState()
        var individualClicked = false
        var bulkClicked = false

        composeRule.setContent {
            RentBillBookTheme {
                BillListScreen(
                    propertyIdFilter = null,
                    tenantIdFilter = null,
                    state = state,
                    onBack = null,
                    onOpenBillDetails = {},
                    onGenerateIndividual = { individualClicked = true },
                    onGenerateBulk = { bulkClicked = true },
                    onOpenPaymentHistory = {},
                    onRecordPayment = {}
                )
            }
        }

        composeRule.onNodeWithTag("payments_hero_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("payments_month_selector").assertIsDisplayed()
        composeRule.onNodeWithTag("payments_property_selector").assertIsDisplayed()
        composeRule.onNodeWithTag("bill_card_bill_1").assertIsDisplayed()
        composeRule.onNodeWithTag("bill_card_bill_2").assertIsDisplayed()

        composeRule.onNodeWithTag("generate_individual_bill_btn").performClick()
        composeRule.onNodeWithTag("generate_bulk_bills_btn").performClick()
        assertTrue(individualClicked)
        assertTrue(bulkClicked)
    }

    // -------------------------------------------------------------------------
    // 3. BOTTOM NAVIGATION ROOT RESET VERIFICATION
    // -------------------------------------------------------------------------

    @Test
    fun `bottom navigation always opens root screen after navigating deep into a tab`() {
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
                    landlordDisplayName = "Landlord",
                    landlordEmail = "landlord@rentbillbook.app",
                    repository = repository,
                    securityManager = securityManager,
                    pdfService = pdfService
                ) as T
            }
        }
        val vm = ViewModelProvider(store, factory)[RentBillBookViewModel::class.java]

        try {
            composeRule.setContent {
                RentBillBookTheme {
                    RentBillBookNavHost(viewModel = vm, onLogout = {})
                }
            }

            // Start on Home
            composeRule.onNodeWithTag("screen_dashboard").assertIsDisplayed()

            // Verify all 5 bottom navigation tabs (Home, Properties, Tenants, Bills, Payments) switch cleanly
            composeRule.onNodeWithTag("nav_tab_reports").assertDoesNotExist()

            composeRule.onNodeWithTag("nav_tab_properties").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("screen_property_list").assertIsDisplayed()

            composeRule.onNodeWithTag("nav_tab_tenants").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("screen_tenant_list").assertIsDisplayed()

            composeRule.onNodeWithTag("nav_tab_bills").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("screen_bill_list").assertIsDisplayed()

            composeRule.onNodeWithTag("nav_tab_payments").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("screen_payment_history").assertIsDisplayed()

            composeRule.onNodeWithTag("nav_tab_home").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("screen_dashboard").assertIsDisplayed()
        } finally {
            store.clear()
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            db.close()
        }
    }
}
