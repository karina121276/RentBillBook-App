package com.thecorporatedeveloper.rentbillbook

import android.app.Application
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Looper
import android.os.PatternMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.thecorporatedeveloper.rentbillbook.core.common.TenantCommunicationHelper
import com.thecorporatedeveloper.rentbillbook.core.common.WhatsAppLaunchResult
import com.thecorporatedeveloper.rentbillbook.core.database.BillEntity
import com.thecorporatedeveloper.rentbillbook.core.database.PropertyEntity
import com.thecorporatedeveloper.rentbillbook.core.database.RentBillBookDatabase
import com.thecorporatedeveloper.rentbillbook.core.database.TenancyEntity
import com.thecorporatedeveloper.rentbillbook.core.database.TenantEntity
import com.thecorporatedeveloper.rentbillbook.core.database.UnitEntity
import com.thecorporatedeveloper.rentbillbook.core.firebase.FirestoreSyncService
import com.thecorporatedeveloper.rentbillbook.core.pdf.PdfExportService
import com.thecorporatedeveloper.rentbillbook.core.security.PinSecurityManager
import com.thecorporatedeveloper.rentbillbook.data.repository.RentBillBookRepository
import com.thecorporatedeveloper.rentbillbook.feature.billing.BillListScreen
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookUiState
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookViewModel
import com.thecorporatedeveloper.rentbillbook.feature.properties.AddEditPropertyScreen
import com.thecorporatedeveloper.rentbillbook.feature.properties.PropertyListScreen
import com.thecorporatedeveloper.rentbillbook.feature.tenants.TenantDetailsScreen
import com.thecorporatedeveloper.rentbillbook.feature.tenants.TenantListScreen
import com.thecorporatedeveloper.rentbillbook.ui.theme.RentBillBookTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class UpdatesBatch10VerificationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val uid = "landlord_batch10"
    private val now = 1_764_326_940_000L // 28 Nov 2026

    private data class Harness(
        val context: Context,
        val db: RentBillBookDatabase,
        val repo: RentBillBookRepository,
        val store: ViewModelStore,
        val vm: RentBillBookViewModel
    ) {
        fun close() {
            store.clear()
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            db.close()
        }
    }

    private fun createHarness(): Harness {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, RentBillBookDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
            .build()
        val securityManager = PinSecurityManager(context)
        val syncService = FirestoreSyncService(context, db)
        val repo = RentBillBookRepository(context, db, syncService, securityManager)
        val pdfService = PdfExportService(context)
        val store = ViewModelStore()
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return RentBillBookViewModel(
                    landlordId = uid,
                    landlordDisplayName = "Owner",
                    landlordEmail = "owner@rentbillbook.app",
                    repository = repo,
                    securityManager = securityManager,
                    pdfService = pdfService
                ) as T
            }
        }
        val vm = ViewModelProvider(store, factory)[RentBillBookViewModel::class.java]
        return Harness(context, db, repo, store, vm)
    }

    // -------------------------------------------------------------------------
    // TEST 1 & 2: Add/Edit Property without Total Units/Floors & Dynamic Counts
    // -------------------------------------------------------------------------

    @Test
    fun `Add Property saves cleanly without Total Units or Floors fields`() {
        val harness = createHarness()
        try {
            var savedPropId: String? = null
            composeRule.setContent {
                RentBillBookTheme {
                    AddEditPropertyScreen(
                        propertyId = null,
                        state = RentBillBookUiState(),
                        viewModel = harness.vm,
                        onBack = {},
                        onSaved = { savedPropId = it }
                    )
                }
            }

            assertEquals(0, composeRule.onAllNodesWithTag("input_property_units").fetchSemanticsNodes().size)
            assertEquals(0, composeRule.onAllNodesWithTag("input_property_floors").fetchSemanticsNodes().size)
            assertEquals(0, composeRule.onAllNodesWithText("Total Units").fetchSemanticsNodes().size)
            assertEquals(0, composeRule.onAllNodesWithText("Floors (Optional)").fetchSemanticsNodes().size)

            composeRule.onNodeWithTag("input_property_name").performTextInput("Ganga Residency")
            composeRule.onNodeWithTag("input_property_address").performTextInput("Kothrud, Pune")
            composeRule.onNodeWithTag("property_type_chip_commercial_complex").performClick()
            composeRule.onNodeWithTag("save_property_button").performClick()
            composeRule.waitForIdle()
            Shadows.shadowOf(Looper.getMainLooper()).idle()

            assertNotNull(savedPropId)
            val saved = runBlocking { harness.db.propertyUnitDao().getProperty(uid, savedPropId!!) }
            assertEquals("Ganga Residency", saved?.propertyName)
            assertEquals("Kothrud, Pune", saved?.address)
            assertEquals("Commercial Complex", saved?.propertyType)
            assertEquals(0, saved?.totalUnits)
            assertNull(saved?.floorCount)
        } finally {
            harness.close()
        }
    }

    @Test
    fun `Edit Property and PropertyList calculate unit counts dynamically from actual units and tenancies`() {
        val harness = createHarness()
        try {
            val prop = PropertyEntity(
                propertyId = "prop_dyn",
                landlordId = uid,
                propertyName = "Malhar Plaza",
                address = "Jejuri, Pune",
                propertyType = "Residential Building",
                totalUnits = 25, // Stale planned count should be ignored in favor of actual 3 units
                floorCount = 4,
                createdAt = now,
                updatedAt = now
            )
            val units = listOf(
                UnitEntity(
                    unitId = "u_1",
                    landlordId = uid,
                    propertyId = "prop_dyn",
                    unitName = "Room 101",
                    unitType = "ROOM",
                    monthlyRentPaise = 420_000L,
                    electricityRatePaise = 1200L,
                    occupancyStatus = "OCCUPIED",
                    createdAt = now,
                    updatedAt = now
                ),
                UnitEntity(
                    unitId = "u_2",
                    landlordId = uid,
                    propertyId = "prop_dyn",
                    unitName = "Room 102",
                    unitType = "ROOM",
                    monthlyRentPaise = 420_000L,
                    electricityRatePaise = 1200L,
                    occupancyStatus = "VACANT",
                    createdAt = now,
                    updatedAt = now
                ),
                UnitEntity(
                    unitId = "u_3",
                    landlordId = uid,
                    propertyId = "prop_dyn",
                    unitName = "Shop 1",
                    unitType = "SHOP",
                    monthlyRentPaise = 650_000L,
                    electricityRatePaise = 1400L,
                    occupancyStatus = "OCCUPIED", // Actual tenancy check: only u_1 has ACTIVE tenancy
                    createdAt = now,
                    updatedAt = now
                )
            )
            val tenancies = listOf(
                TenancyEntity(
                    tenancyId = "tcy_active",
                    landlordId = uid,
                    propertyId = "prop_dyn",
                    unitId = "u_1",
                    tenantId = "ten_1",
                    moveInDate = "2026-08-01",
                    monthlyRentPaise = 420_000L,
                    electricityRatePaise = 1200L,
                    initialMeterReading = 100L,
                    depositAmountPaise = 800_000L,
                    tenancyStatus = "ACTIVE",
                    createdAt = now,
                    updatedAt = now
                )
            )

            runBlocking {
                harness.db.propertyUnitDao().upsertProperty(prop)
                units.forEach { harness.db.propertyUnitDao().upsertUnit(it) }
                tenancies.forEach { harness.db.tenantTenancyDao().upsertTenancy(it) }
            }

            val uiState = RentBillBookUiState(
                properties = listOf(prop),
                units = units,
                tenancies = tenancies
            )

            // Verify PropertyListScreen shows "3 Units" and "1 Occupied" (derived dynamically)
            composeRule.setContent {
                RentBillBookTheme {
                    PropertyListScreen(
                        state = uiState,
                        onOpenProperty = {},
                        onAddProperty = {},
                        onOpenTenants = {}
                    )
                }
            }
            composeRule.onNodeWithTag("property_card_prop_dyn").assertTextContains("3 Units", substring = true)
            composeRule.onNodeWithTag("property_card_prop_dyn").assertTextContains("1 Occupied", substring = true)

            // Now verify Edit Property screen shows dynamic 3 Total / 1 Occupied / 2 Vacant and saves without unit/floor inputs
            var savedId: String? = null
            composeRule.setContent {
                RentBillBookTheme {
                    AddEditPropertyScreen(
                        propertyId = "prop_dyn",
                        state = uiState,
                        viewModel = harness.vm,
                        onBack = {},
                        onSaved = { savedId = it }
                    )
                }
            }
            assertEquals(0, composeRule.onAllNodesWithTag("input_property_units").fetchSemanticsNodes().size)
            assertEquals(0, composeRule.onAllNodesWithTag("input_property_floors").fetchSemanticsNodes().size)
            composeRule.onNodeWithTag("edit_property_stat_total").assertTextContains("3", substring = true)
            composeRule.onNodeWithTag("edit_property_stat_occupied").assertTextContains("1", substring = true)
            composeRule.onNodeWithTag("edit_property_stat_vacant").assertTextContains("2", substring = true)

            composeRule.onNodeWithTag("input_property_address").performScrollTo().performTextClearance()
            composeRule.onNodeWithTag("input_property_address").performTextInput("Station Road, Jejuri")
            composeRule.onNodeWithTag("save_property_button").performClick()
            composeRule.waitForIdle()
            Shadows.shadowOf(Looper.getMainLooper()).idle()

            assertEquals("prop_dyn", savedId)
            val savedProp = runBlocking { harness.db.propertyUnitDao().getProperty(uid, "prop_dyn") }
            assertEquals("Station Road, Jejuri", savedProp?.address)
            assertEquals(3, savedProp?.totalUnits)
            assertEquals(4, savedProp?.floorCount) // Existing floor metadata preserved untouched
            assertEquals(3, runBlocking { harness.db.propertyUnitDao().getAllUnits(uid) }.size)
        } finally {
            harness.close()
        }
    }

    // -------------------------------------------------------------------------
    // TEST 3, 4, 5, 6: Tenant Communication (WhatsApp, Call, SMS) & Long-Press Copy
    // -------------------------------------------------------------------------

    @Test
    fun `TenantCommunicationHelper validates and formats WhatsApp international, dial, and SMS intents`() {
        assertEquals("919876543210", TenantCommunicationHelper.formatForWhatsAppInternational("9876543210"))
        assertEquals("919876543210", TenantCommunicationHelper.formatForWhatsAppInternational("09876543210"))
        assertEquals("919876543210", TenantCommunicationHelper.formatForWhatsAppInternational("+91 98765-43210"))
        assertEquals("447911123456", TenantCommunicationHelper.formatForWhatsAppInternational("+44 7911 123456"))
        assertNull(TenantCommunicationHelper.formatForWhatsAppInternational("123"))
        assertNull(TenantCommunicationHelper.formatForWhatsAppInternational("0000000000"))

        val dialIntent = TenantCommunicationHelper.buildDialIntent("+91 98765 43210")
        assertNotNull(dialIntent)
        assertEquals(Intent.ACTION_DIAL, dialIntent?.action)
        assertEquals("tel:+919876543210", dialIntent?.dataString)

        val smsIntent = TenantCommunicationHelper.buildSmsIntent("9876543210")
        assertNotNull(smsIntent)
        assertEquals(Intent.ACTION_SENDTO, smsIntent?.action)
        assertEquals("smsto:9876543210", smsIntent?.dataString)
    }

    @Test
    fun `TenantDetailsScreen Call, SMS, WhatsApp (installed & unavailable), and long-press copy mobile work end-to-end`() {
        val harness = createHarness()
        try {
            val app = ApplicationProvider.getApplicationContext<Application>()
            val shadowPm = Shadows.shadowOf(app.packageManager)

            // Register dialer & SMS handlers in Robolectric PackageManager
            val dialComp = ComponentName("com.android.dialer", "com.android.dialer.DialtactsActivity")
            shadowPm.addActivityIfNotPresent(dialComp)
            shadowPm.addIntentFilterForActivity(
                dialComp,
                IntentFilter(Intent.ACTION_DIAL).apply {
                    addCategory(Intent.CATEGORY_DEFAULT)
                    addDataScheme("tel")
                }
            )
            val smsComp = ComponentName("com.android.messaging", "com.android.messaging.SmsActivity")
            shadowPm.addActivityIfNotPresent(smsComp)
            shadowPm.addIntentFilterForActivity(
                smsComp,
                IntentFilter(Intent.ACTION_SENDTO).apply {
                    addCategory(Intent.CATEGORY_DEFAULT)
                    addDataScheme("smsto")
                }
            )

            val tenant = TenantEntity(
                tenantId = "ten_comm",
                landlordId = uid,
                fullName = "Mangesh Patil",
                mobileNumber = "9876543210",
                tenantType = "FAMILY",
                memberCount = 3,
                createdAt = now,
                updatedAt = now
            )
            val state = RentBillBookUiState(tenants = listOf(tenant))

            composeRule.setContent {
                RentBillBookTheme {
                    TenantDetailsScreen(
                        tenantId = "ten_comm",
                        state = state,
                        viewModel = harness.vm,
                        onBack = {},
                        onEditTenant = {},
                        onAssignRoom = {},
                        onEditTenancy = {},
                        onChangeUnit = {},
                        onMoveOut = {},
                        onOpenDeposit = {},
                        onOpenBillDetails = {},
                        onGenerateBill = { _, _ -> },
                        onOpenPaymentDetails = {},
                        onRecordPayment = {},
                        onOpenReadingDetails = {},
                        onRecordReading = { _, _ -> }
                    )
                }
            }

            // 3. Call button opens ACTION_DIAL tel:9876543210
            composeRule.onNodeWithTag("tenant_action_call_btn").assertIsDisplayed().performClick()
            val dialStarted = Shadows.shadowOf(app).nextStartedActivity
            assertNotNull(dialStarted)
            assertEquals(Intent.ACTION_DIAL, dialStarted.action)
            assertEquals("tel:9876543210", dialStarted.dataString)

            // 5. SMS button opens ACTION_SENDTO smsto:9876543210
            composeRule.onNodeWithTag("tenant_action_sms_btn").assertIsDisplayed().performClick()
            val smsStarted = Shadows.shadowOf(app).nextStartedActivity
            assertNotNull(smsStarted)
            assertEquals(Intent.ACTION_SENDTO, smsStarted.action)
            assertEquals("smsto:9876543210", smsStarted.dataString)

            // 4a. WhatsApp NOT installed -> shows clean unavailable fallback dialog offering Call / SMS
            assertTrue(
                TenantCommunicationHelper.buildWhatsAppIntent(harness.context, "9876543210") is WhatsAppLaunchResult.WhatsAppUnavailable
            )
            composeRule.onNodeWithTag("tenant_action_whatsapp_btn").assertIsDisplayed().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("whatsapp_unavailable_dialog").assertIsDisplayed()
            composeRule.onNodeWithTag("whatsapp_fallback_sms_btn").assertIsDisplayed()
            composeRule.onNodeWithTag("whatsapp_fallback_call_btn").assertIsDisplayed()
            composeRule.onNodeWithText("Close").performClick()
            composeRule.waitForIdle()

            // 4b. Register WhatsApp package -> clicking WhatsApp launches https://wa.me/919876543210
            val waComp = ComponentName("com.whatsapp", "com.whatsapp.HomeActivity")
            shadowPm.addActivityIfNotPresent(waComp)
            shadowPm.addIntentFilterForActivity(
                waComp,
                IntentFilter(Intent.ACTION_VIEW).apply {
                    addCategory(Intent.CATEGORY_DEFAULT)
                    addDataScheme("https")
                    addDataAuthority("wa.me", null)
                    addDataPath("/.*", PatternMatcher.PATTERN_SIMPLE_GLOB)
                }
            )
            composeRule.onNodeWithTag("tenant_action_whatsapp_btn").performClick()
            val waStarted = Shadows.shadowOf(app).nextStartedActivity
            assertNotNull(waStarted)
            assertEquals(Intent.ACTION_VIEW, waStarted.action)
            assertEquals("com.whatsapp", waStarted.`package`)
            assertEquals(Uri.parse("https://wa.me/919876543210"), waStarted.data)

            // 6. Long-press tenant mobile number copies it to clipboard and triggers "Mobile number copied"
            composeRule.onNodeWithTag("tenant_mobile_number_row").performTouchInput { longClick() }
            composeRule.waitForIdle()
            val clipboard = harness.context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            assertEquals("9876543210", clipboard.primaryClip?.getItemAt(0)?.text?.toString())
            assertEquals("Mobile number copied", harness.vm.snackbarMessage.value)
        } finally {
            harness.close()
        }
    }

    // -------------------------------------------------------------------------
    // TEST 7: Tenants Screen Search Placeholder & Search Filtering
    // -------------------------------------------------------------------------

    @Test
    fun `TenantListScreen uses exact search placeholder and searches by name, mobile, and room without property`() {
        val prop = PropertyEntity(
            propertyId = "prop_alpha",
            landlordId = uid,
            propertyName = "Emerald Towers",
            address = "Pune",
            propertyType = "Residential Building",
            totalUnits = 2,
            createdAt = now,
            updatedAt = now
        )
        val unit101 = UnitEntity(
            unitId = "u_101",
            landlordId = uid,
            propertyId = "prop_alpha",
            unitName = "Room 101",
            unitType = "ROOM",
            monthlyRentPaise = 400_000L,
            electricityRatePaise = 1200L,
            occupancyStatus = "OCCUPIED",
            createdAt = now,
            updatedAt = now
        )
        val unitShop2 = UnitEntity(
            unitId = "u_s2",
            landlordId = uid,
            propertyId = "prop_alpha",
            unitName = "Shop 2",
            unitType = "SHOP",
            monthlyRentPaise = 800_000L,
            electricityRatePaise = 1200L,
            occupancyStatus = "OCCUPIED",
            createdAt = now,
            updatedAt = now
        )
        val t1 = TenantEntity(
            tenantId = "t_1",
            landlordId = uid,
            fullName = "Mangesh Shinde",
            mobileNumber = "9876543210",
            tenantType = "FAMILY",
            memberCount = 3,
            createdAt = now,
            updatedAt = now
        )
        val t2 = TenantEntity(
            tenantId = "t_2",
            landlordId = uid,
            fullName = "Upendar Kumar",
            mobileNumber = "9123456789",
            tenantType = "INDIVIDUAL",
            memberCount = 1,
            createdAt = now,
            updatedAt = now
        )
        val tenancies = listOf(
            TenancyEntity(
                tenancyId = "tcy_1",
                landlordId = uid,
                propertyId = "prop_alpha",
                unitId = "u_101",
                tenantId = "t_1",
                moveInDate = "2026-08-01",
                monthlyRentPaise = 400_000L,
                electricityRatePaise = 1200L,
                initialMeterReading = 100L,
                depositAmountPaise = 800_000L,
                tenancyStatus = "ACTIVE",
                createdAt = now,
                updatedAt = now
            ),
            TenancyEntity(
                tenancyId = "tcy_2",
                landlordId = uid,
                propertyId = "prop_alpha",
                unitId = "u_s2",
                tenantId = "t_2",
                moveInDate = "2026-08-01",
                monthlyRentPaise = 800_000L,
                electricityRatePaise = 1200L,
                initialMeterReading = 200L,
                depositAmountPaise = 1_600_000L,
                tenancyStatus = "ACTIVE",
                createdAt = now,
                updatedAt = now
            )
        )
        val uiState = RentBillBookUiState(
            properties = listOf(prop),
            units = listOf(unit101, unitShop2),
            tenants = listOf(t1, t2),
            tenancies = tenancies
        )

        composeRule.setContent {
            RentBillBookTheme {
                TenantListScreen(
                    propertyIdFilter = null,
                    state = uiState,
                    onBack = null,
                    onAddTenant = {},
                    onOpenTenantDetails = {},
                    onOpenSettings = {}
                )
            }
        }

        // Exact placeholder check
        composeRule.onNodeWithText("Search by name, mobile or room").assertIsDisplayed()

        // Search by name
        composeRule.onNodeWithTag("search_input").performTextInput("Upendar")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tenant_card_t_2").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithTag("tenant_card_t_1").fetchSemanticsNodes().size)

        // Search by mobile number
        composeRule.onNodeWithTag("search_input").performTextClearance()
        composeRule.onNodeWithTag("search_input").performTextInput("987654")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tenant_card_t_1").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithTag("tenant_card_t_2").fetchSemanticsNodes().size)

        // Search by room / shop
        composeRule.onNodeWithTag("search_input").performTextClearance()
        composeRule.onNodeWithTag("search_input").performTextInput("Shop 2")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tenant_card_t_2").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithTag("tenant_card_t_1").fetchSemanticsNodes().size)

        // Property name should NOT match in tenant search
        composeRule.onNodeWithTag("search_input").performTextClearance()
        composeRule.onNodeWithTag("search_input").performTextInput("Emerald Towers")
        composeRule.waitForIdle()
        assertEquals(0, composeRule.onAllNodesWithTag("tenant_card_t_1").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("tenant_card_t_2").fetchSemanticsNodes().size)
    }

    // -------------------------------------------------------------------------
    // TEST 8, 9, 10: Bills Screen Month Filtering by Billing Period & Status Filters
    // -------------------------------------------------------------------------

    @Test
    fun `BillListScreen groups and filters bills strictly by billingPeriodStart and preserves status filters`() {
        val prop = PropertyEntity(
            propertyId = "prop_b",
            landlordId = uid,
            propertyName = "Jay Malhar Heights",
            address = "Pune",
            propertyType = "Residential Building",
            totalUnits = 2,
            createdAt = now,
            updatedAt = now
        )
        val unit101 = UnitEntity(
            unitId = "u_101",
            landlordId = uid,
            propertyId = "prop_b",
            unitName = "Room 101",
            unitType = "ROOM",
            monthlyRentPaise = 420_000L,
            electricityRatePaise = 1200L,
            occupancyStatus = "OCCUPIED",
            createdAt = now,
            updatedAt = now
        )
        val unit104 = UnitEntity(
            unitId = "u_104",
            landlordId = uid,
            propertyId = "prop_b",
            unitName = "Room 104",
            unitType = "ROOM",
            monthlyRentPaise = 400_000L,
            electricityRatePaise = 1200L,
            occupancyStatus = "OCCUPIED",
            createdAt = now,
            updatedAt = now
        )
        val t1 = TenantEntity(
            tenantId = "t_1",
            landlordId = uid,
            fullName = "Mangesh",
            mobileNumber = "9876543210",
            tenantType = "FAMILY",
            memberCount = 3,
            createdAt = now,
            updatedAt = now
        )
        val t2 = TenantEntity(
            tenantId = "t_2",
            landlordId = uid,
            fullName = "Upendar",
            mobileNumber = "9123456789",
            tenantType = "INDIVIDUAL",
            memberCount = 1,
            createdAt = now,
            updatedAt = now
        )

        // Scenario 8: Billing Period 10 Oct - 10 Nov 2026, generated on 28 Nov 2026 -> MUST appear under October 2026
        val octBillGeneratedInNov = BillEntity(
            billId = "bill_oct_late",
            landlordId = uid,
            billNumber = "RBB-2026-0101",
            propertyId = "prop_b",
            unitId = "u_101",
            tenancyId = "tcy_1",
            tenantId = "t_1",
            billingPeriodStart = "2026-10-10",
            billingPeriodEnd = "2026-11-10",
            billDate = "2026-11-28",
            rentAmountPaise = 420_000L,
            electricityAmountPaise = 54_000L,
            previousOutstandingPaise = 0L,
            totalCurrentChargesPaise = 474_000L,
            totalPayablePaise = 474_000L,
            totalPaidPaise = 200_000L,
            remainingAmountPaise = 274_000L,
            status = "PARTIALLY_PAID",
            createdAt = now,
            updatedAt = now
        )

        // Additional Oct 2026 bill (PAID) to verify status filter inside Oct 2026
        val octBillPaid = BillEntity(
            billId = "bill_oct_paid",
            landlordId = uid,
            billNumber = "RBB-2026-0102",
            propertyId = "prop_b",
            unitId = "u_104",
            tenancyId = "tcy_2",
            tenantId = "t_2",
            billingPeriodStart = "2026-10-01",
            billingPeriodEnd = "2026-10-31",
            billDate = "2026-11-28",
            rentAmountPaise = 400_000L,
            electricityAmountPaise = 30_000L,
            previousOutstandingPaise = 0L,
            totalCurrentChargesPaise = 430_000L,
            totalPayablePaise = 430_000L,
            totalPaidPaise = 430_000L,
            remainingAmountPaise = 0L,
            status = "PAID",
            createdAt = now + 1,
            updatedAt = now + 1
        )

        // Scenario 9: Billing Period 1 Sep - 1 Oct 2026, generated on 27 Nov 2026 -> MUST appear under September 2026
        val sepBillGeneratedInNov = BillEntity(
            billId = "bill_sep_late",
            landlordId = uid,
            billNumber = "RBB-2026-0103",
            propertyId = "prop_b",
            unitId = "u_104",
            tenancyId = "tcy_2",
            tenantId = "t_2",
            billingPeriodStart = "2026-09-01",
            billingPeriodEnd = "2026-10-01",
            billDate = "2026-11-27",
            rentAmountPaise = 400_000L,
            electricityAmountPaise = 50_000L,
            previousOutstandingPaise = 0L,
            totalCurrentChargesPaise = 450_000L,
            totalPayablePaise = 450_000L,
            totalPaidPaise = 0L,
            remainingAmountPaise = 450_000L,
            status = "NOT_PAID",
            createdAt = now + 2,
            updatedAt = now + 2
        )

        val state = RentBillBookUiState(
            properties = listOf(prop),
            units = listOf(unit101, unit104),
            tenants = listOf(t1, t2),
            bills = listOf(octBillGeneratedInNov, octBillPaid, sepBillGeneratedInNov)
        )

        composeRule.setContent {
            RentBillBookTheme {
                BillListScreen(
                    propertyIdFilter = null,
                    tenantIdFilter = null,
                    state = state,
                    onBack = null,
                    onOpenBillDetails = {},
                    onGenerateIndividual = {},
                    onGenerateBulk = {},
                    onOpenPaymentHistory = {},
                    onRecordPayment = {}
                )
            }
        }

        // Select November 2026 -> NONE of the Sep/Oct bills generated in Nov appear under Nov 2026
        composeRule.onNodeWithTag("payments_month_selector").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("bill_month_option_2026-11").performClick()
        composeRule.waitForIdle()
        assertEquals(0, composeRule.onAllNodesWithTag("bill_card_bill_oct_late").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("bill_card_bill_oct_paid").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("bill_card_bill_sep_late").fetchSemanticsNodes().size)

        // Select October 2026 -> Oct bills (both generated Nov 28) appear under Oct 2026; Sep bill does not
        composeRule.onNodeWithTag("payments_month_selector").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("bill_month_option_2026-10").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("bill_card_bill_oct_late").assertIsDisplayed()
        composeRule.onNodeWithTag("bill_card_bill_oct_paid").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithTag("bill_card_bill_sep_late").fetchSemanticsNodes().size)

        // Scenario 10: Status filters inside October 2026 work cleanly (Partial vs Paid vs All)
        composeRule.onNodeWithTag("filter_PARTIALLY_PAID").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("bill_card_bill_oct_late").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithTag("bill_card_bill_oct_paid").fetchSemanticsNodes().size)

        composeRule.onNodeWithTag("filter_PAID").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("bill_card_bill_oct_paid").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithTag("bill_card_bill_oct_late").fetchSemanticsNodes().size)

        composeRule.onNodeWithTag("filter_ALL").performClick()
        composeRule.waitForIdle()

        // Select September 2026 -> Sep bill generated Nov 27 appears under Sep 2026; Oct bills do not
        composeRule.onNodeWithTag("payments_month_selector").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("bill_month_option_2026-09").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("bill_card_bill_sep_late").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithTag("bill_card_bill_oct_late").fetchSemanticsNodes().size)

        // Unpaid status filter inside September 2026 shows Sep bill
        composeRule.onNodeWithTag("filter_NOT_PAID").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("bill_card_bill_sep_late").assertIsDisplayed()
    }
}
