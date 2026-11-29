package com.thecorporatedeveloper.rentbillbook

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.thecorporatedeveloper.rentbillbook.core.database.PropertyEntity
import com.thecorporatedeveloper.rentbillbook.core.database.RentBillBookDatabase
import com.thecorporatedeveloper.rentbillbook.core.database.TenancyEntity
import com.thecorporatedeveloper.rentbillbook.core.database.TenantEntity
import com.thecorporatedeveloper.rentbillbook.core.database.UnitEntity
import com.thecorporatedeveloper.rentbillbook.core.firebase.FirestoreSyncService
import com.thecorporatedeveloper.rentbillbook.core.security.PinSecurityManager
import com.thecorporatedeveloper.rentbillbook.data.repository.RentBillBookRepository
import com.thecorporatedeveloper.rentbillbook.feature.auth.GoogleSignInScreen
import com.thecorporatedeveloper.rentbillbook.feature.auth.SplashScreen
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookUiState
import com.thecorporatedeveloper.rentbillbook.feature.properties.PropertyDetailsFilters
import com.thecorporatedeveloper.rentbillbook.feature.properties.PropertyDetailsScreen
import com.thecorporatedeveloper.rentbillbook.ui.theme.RentBillBookTheme
import kotlinx.coroutines.flow.first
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
class SplashAuthPropertyDetailsRedesignTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val uid = "landlord_ui_test_1"
    private val now = 1_760_000_000_000L

    private fun buildPropertyFixture(): RentBillBookUiState {
        val prop = PropertyEntity(
            propertyId = "prop_1",
            landlordId = uid,
            propertyName = "Jay Malhar Heights",
            address = "Jejuri Pune",
            propertyType = "Residential Building",
            totalUnits = 10, // Planned units != actual 4 DB units
            floorCount = 3,
            createdAt = now,
            updatedAt = now
        )
        val unit101 = UnitEntity(
            unitId = "u101",
            landlordId = uid,
            propertyId = "prop_1",
            unitName = "Room 101",
            unitType = "ROOM",
            floor = "1st Floor",
            monthlyRentPaise = 420_000L,
            electricityRatePaise = 1200L,
            occupancyStatus = "OCCUPIED",
            createdAt = now,
            updatedAt = now
        )
        val unit102 = UnitEntity(
            unitId = "u102",
            landlordId = uid,
            propertyId = "prop_1",
            unitName = "Room 102",
            unitType = "ROOM",
            floor = "1st Floor",
            monthlyRentPaise = 420_000L,
            electricityRatePaise = 1200L,
            occupancyStatus = "VACANT",
            createdAt = now,
            updatedAt = now
        )
        val unit103 = UnitEntity(
            unitId = "u103",
            landlordId = uid,
            propertyId = "prop_1",
            unitName = "Room 103",
            unitType = "ROOM",
            floor = "2nd Floor",
            monthlyRentPaise = 450_000L,
            electricityRatePaise = 1200L,
            occupancyStatus = "OCCUPIED",
            createdAt = now,
            updatedAt = now
        )
        val unit104 = UnitEntity(
            unitId = "u104",
            landlordId = uid,
            propertyId = "prop_1",
            unitName = "Room 104",
            unitType = "ROOM",
            floor = "2nd Floor",
            monthlyRentPaise = 450_000L,
            electricityRatePaise = 1200L,
            occupancyStatus = "OCCUPIED",
            createdAt = now,
            updatedAt = now
        )

        val tMangesh = TenantEntity(
            tenantId = "t_mangesh",
            landlordId = uid,
            fullName = "Mangesh",
            mobileNumber = "1234567890",
            tenantType = "FAMILY",
            memberCount = 3,
            createdAt = now,
            updatedAt = now
        )
        val tPatil = TenantEntity(
            tenantId = "t_patil",
            landlordId = uid,
            fullName = "Patil",
            mobileNumber = "9876543210",
            tenantType = "INDIVIDUAL",
            memberCount = 1,
            createdAt = now,
            updatedAt = now
        )
        val tUpendar = TenantEntity(
            tenantId = "t_upendar",
            landlordId = uid,
            fullName = "Upendar",
            mobileNumber = "6543217890",
            tenantType = "INDIVIDUAL",
            memberCount = 1,
            createdAt = now,
            updatedAt = now
        )
        val tFormer = TenantEntity(
            tenantId = "t_former",
            landlordId = uid,
            fullName = "Ramesh Joshi",
            mobileNumber = "9000011111",
            tenantType = "INDIVIDUAL",
            memberCount = 1,
            createdAt = now,
            updatedAt = now
        )

        val ten1 = TenancyEntity(
            tenancyId = "ten_1",
            landlordId = uid,
            propertyId = "prop_1",
            unitId = "u101",
            tenantId = "t_mangesh",
            moveInDate = "2026-07-15",
            monthlyRentPaise = 420_000L,
            electricityRatePaise = 1200L,
            initialMeterReading = 900L,
            depositAmountPaise = 840_000L,
            tenancyStatus = "ACTIVE",
            createdAt = now,
            updatedAt = now
        )
        val ten2 = TenancyEntity(
            tenancyId = "ten_2",
            landlordId = uid,
            propertyId = "prop_1",
            unitId = "u103",
            tenantId = "t_patil",
            moveInDate = "2026-08-01",
            monthlyRentPaise = 450_000L,
            electricityRatePaise = 1200L,
            initialMeterReading = 500L,
            depositAmountPaise = 900_000L,
            tenancyStatus = "ACTIVE",
            createdAt = now,
            updatedAt = now
        )
        val ten3 = TenancyEntity(
            tenancyId = "ten_3",
            landlordId = uid,
            propertyId = "prop_1",
            unitId = "u104",
            tenantId = "t_upendar",
            moveInDate = "2026-09-05",
            monthlyRentPaise = 450_000L,
            electricityRatePaise = 1200L,
            initialMeterReading = 250L,
            depositAmountPaise = 900_000L,
            tenancyStatus = "ACTIVE",
            createdAt = now,
            updatedAt = now
        )
        // Historical moved-out tenancy for Mangesh (verifies deduplication) + former tenant
        val ten1Past = TenancyEntity(
            tenancyId = "ten_1_old",
            landlordId = uid,
            propertyId = "prop_1",
            unitId = "u102",
            tenantId = "t_mangesh",
            moveInDate = "2025-01-01",
            moveOutDate = "2026-06-30",
            monthlyRentPaise = 400_000L,
            electricityRatePaise = 1200L,
            initialMeterReading = 100L,
            depositAmountPaise = 800_000L,
            tenancyStatus = "MOVED_OUT",
            createdAt = now - 10,
            updatedAt = now - 10
        )
        val tenFormer = TenancyEntity(
            tenancyId = "ten_former",
            landlordId = uid,
            propertyId = "prop_1",
            unitId = "u102",
            tenantId = "t_former",
            moveInDate = "2025-04-01",
            moveOutDate = "2026-04-01",
            monthlyRentPaise = 420_000L,
            electricityRatePaise = 1200L,
            initialMeterReading = 50L,
            depositAmountPaise = 840_000L,
            tenancyStatus = "MOVED_OUT",
            createdAt = now - 5,
            updatedAt = now - 5
        )

        return RentBillBookUiState(
            properties = listOf(prop),
            units = listOf(unit101, unit102, unit103, unit104),
            tenants = listOf(tMangesh, tPatil, tUpendar, tFormer),
            tenancies = listOf(ten1, ten2, ten3, ten1Past, tenFormer)
        )
    }

    // -------------------------------------------------------------------------
    // 1. SPLASH SCREEN REDESIGN TESTS
    // -------------------------------------------------------------------------

    @Test
    fun `SplashScreen renders brand logo, 3 feature cards, version, developer footer, and waits until ready`() {
        var isReady by mutableStateOf(false)
        var finishCount = 0

        composeRule.setContent {
            RentBillBookTheme {
                SplashScreen(
                    isReady = isReady,
                    minDisplayMs = 150L,
                    onFinished = { finishCount++ }
                )
            }
        }

        // Advance past minDisplayMs while isReady is still false -> must NOT navigate yet
        composeRule.mainClock.advanceTimeBy(400L)
        composeRule.waitForIdle()
        assertEquals(0, finishCount)

        // Verify all required visual elements from reference image
        composeRule.onNodeWithTag("screen_splash").assertIsDisplayed()
        composeRule.onNodeWithTag("splash_logo").assertIsDisplayed()
        composeRule.onNodeWithTag("splash_title").assertIsDisplayed()
        composeRule.onNodeWithText("RentBillBook").assertIsDisplayed()
        composeRule.onNodeWithText("Rental Property Management").assertIsDisplayed()
        composeRule.onNodeWithTag("splash_card_properties").assertIsDisplayed()
        composeRule.onNodeWithTag("splash_card_tenants").assertIsDisplayed()
        composeRule.onNodeWithTag("splash_card_bills_payments").assertIsDisplayed()
        composeRule.onNodeWithTag("splash_buildings_artwork").assertIsDisplayed()
        composeRule.onNodeWithTag("splash_loading_indicator").assertIsDisplayed()
        composeRule.onNodeWithText("Loading…").assertIsDisplayed()
        composeRule.onNodeWithText("v${BuildConfig.VERSION_NAME}").assertIsDisplayed()
        composeRule.onNodeWithText("Developed by The Corporate Developer").assertIsDisplayed()

        // Mark initialization ready -> onFinished fires exactly once
        isReady = true
        composeRule.waitForIdle()
        assertEquals(1, finishCount)
    }

    // -------------------------------------------------------------------------
    // 2. AUTHENTICATION SCREEN REDESIGN TESTS
    // -------------------------------------------------------------------------

    @Test
    fun `GoogleSignInScreen renders redesigned branding, handles cancellation and error cleanly`() {
        var simulateMode by mutableStateOf("CANCEL")

        composeRule.setContent {
            RentBillBookTheme {
                GoogleSignInScreen(
                    onSignedIn = {},
                    signInActionOverride = { _, onError, onCancelled ->
                        when (simulateMode) {
                            "CANCEL" -> onCancelled()
                            "ERROR" -> onError("Network error while signing in. Please check your internet connection.")
                        }
                    }
                )
            }
        }

        // Verify redesigned layout elements
        composeRule.onNodeWithTag("screen_google_sign_in").assertIsDisplayed()
        composeRule.onNodeWithTag("auth_brand_header").assertIsDisplayed()
        composeRule.onNodeWithText("RentBillBook").assertIsDisplayed()
        composeRule.onNodeWithTag("auth_buildings_artwork").assertIsDisplayed()
        composeRule.onNodeWithText("Sign in to continue").assertIsDisplayed()
        composeRule.onNodeWithText("Continue with Google").assertIsDisplayed()
        composeRule.onNodeWithText("Your data is safe and secure").assertIsDisplayed()
        composeRule.onNodeWithText("v${BuildConfig.VERSION_NAME}").assertIsDisplayed()
        composeRule.onNodeWithText("Developed by The Corporate Developer").assertIsDisplayed()

        // Tap Continue with Google -> Cancelled message appears cleanly
        composeRule.onNodeWithTag("google_sign_in_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("auth_error_banner").assertIsDisplayed()
        composeRule.onNodeWithText("Sign-in was cancelled", substring = true).assertIsDisplayed()

        // Retry with network error -> displays clear network error message
        simulateMode = "ERROR"
        composeRule.onNodeWithTag("google_sign_in_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Network error while signing in", substring = true).assertIsDisplayed()
    }

    @Test
    fun `ensureLandlordProfileAndDevice preserves existing landlord without creating duplicate accounts`() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val db = Room.inMemoryDatabaseBuilder(context, RentBillBookDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
            .build()
        try {
            val securityManager = PinSecurityManager(context)
            val syncService = FirestoreSyncService(context, db)
            val repo = RentBillBookRepository(context, db, syncService, securityManager)

            runBlocking {
                repo.ensureLandlordProfileAndDevice("uid_same", "Raj Landlord", "raj@example.com")
                // Repeat login should update / preserve existing record rather than duplicating
                repo.ensureLandlordProfileAndDevice("uid_same", "Raj Landlord", "raj@example.com")

                val profile = db.landlordDao().observeLandlord("uid_same").first()
                assertEquals("uid_same", profile?.landlordId)
                assertEquals("raj@example.com", profile?.email)
            }
        } finally {
            db.close()
        }
    }

    // -------------------------------------------------------------------------
    // 3. PROPERTY DETAILS REDESIGN — DYNAMIC COUNTS, 2 TABS, SEARCH & FILTERS
    // -------------------------------------------------------------------------

    @Test
    fun `unitSummary dynamically derives occupied and vacant counts from active tenancies`() {
        val base = buildPropertyFixture()
        // Even if unit101's cached occupancyStatus were stale ("VACANT"), active tenancy marks it occupied!
        val staleUnits = base.units.map {
            if (it.unitId == "u101") it.copy(occupancyStatus = "VACANT") else it
        }
        val summary = PropertyDetailsFilters.unitSummary(staleUnits, base.tenancies, "prop_1")
        assertEquals(4, summary.totalUnits)
        assertEquals(3, summary.occupiedUnits)
        assertEquals(1, summary.vacantUnits)

        // When ten_3 moves out, occupied drops to 2 and vacant rises to 2 immediately
        val updatedTenancies = base.tenancies.map {
            if (it.tenancyId == "ten_3") it.copy(tenancyStatus = "MOVED_OUT", moveOutDate = "2026-11-28") else it
        }
        val afterMoveOut = PropertyDetailsFilters.unitSummary(base.units, updatedTenancies, "prop_1")
        assertEquals(4, afterMoveOut.totalUnits)
        assertEquals(2, afterMoveOut.occupiedUnits)
        assertEquals(2, afterMoveOut.vacantUnits)
    }

    @Test
    fun `PropertyDetailsScreen supports single scroll, segmented Rooms and Tenants tabs, independent search and filters, and live count updates`() {
        var uiState by mutableStateOf(buildPropertyFixture())
        var backClicks = 0
        var editClicks = 0
        var openedUnit: String? = null
        var openedTenant: String? = null
        var addUnitClicks = 0
        var assignTenantClicks = 0
        var addTenantClicks = 0

        composeRule.setContent {
            RentBillBookTheme {
                PropertyDetailsScreen(
                    propertyId = "prop_1",
                    state = uiState,
                    onBack = { backClicks++ },
                    onEditProperty = { editClicks++ },
                    onOpenUnitDetails = { openedUnit = it },
                    onAddUnit = { addUnitClicks++ },
                    onOpenTenantDetails = { openedTenant = it },
                    onAddTenant = { addTenantClicks++ },
                    onAssignTenant = { assignTenantClicks++ }
                )
            }
        }

        // Verify redesigned gradient header, artwork, info card, 3-stat card, segmented tabs
        composeRule.onNodeWithTag("property_header_artwork").assertIsDisplayed()
        composeRule.onNodeWithText("Jay Malhar Heights").assertIsDisplayed()
        composeRule.onNodeWithTag("property_info_card").assertIsDisplayed()
        composeRule.onNodeWithText("Residential Building").assertIsDisplayed()
        composeRule.onNodeWithTag("property_stat_total").assertIsDisplayed()
        composeRule.onNodeWithTag("property_stat_occupied").assertIsDisplayed()
        composeRule.onNodeWithTag("property_stat_vacant").assertIsDisplayed()
        composeRule.onNodeWithText("Rooms (4)").assertIsDisplayed()
        composeRule.onNodeWithText("Tenants (4)").assertIsDisplayed()

        // Filter Rooms to Vacant -> only Room 102 remains
        composeRule.onNodeWithTag("rooms_filter_VACANT").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("property_room_row_u102").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithText("Room 101").fetchSemanticsNodes().size)

        // Switch to Tenants tab -> independent state shows All (4) tenants (Mangesh deduplicated!)
        composeRule.onNodeWithTag("tab_tenants").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("property_tenant_row_t_mangesh").assertIsDisplayed()
        composeRule.onNodeWithTag("property_tenant_row_t_patil").assertIsDisplayed()

        // Filter Tenants to Moved Out -> only Ramesh Joshi visible
        composeRule.onNodeWithTag("tenants_filter_MOVED_OUT").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Ramesh Joshi").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithText("Mangesh").fetchSemanticsNodes().size)

        // Reset to Active and search by mobile number
        composeRule.onNodeWithTag("tenants_filter_ACTIVE").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("property_tenants_search").performTextInput("987654")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("property_tenant_row_t_patil").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithText("Upendar").fetchSemanticsNodes().size)

        // Click tenant card and both bottom buttons
        composeRule.onNodeWithTag("property_tenant_row_t_patil").performClick()
        assertEquals("t_patil", openedTenant)
        composeRule.onNodeWithTag("property_assign_tenant_btn").performClick()
        assertEquals(1, assignTenantClicks)
        composeRule.onNodeWithTag("property_add_tenant_btn").performClick()
        assertEquals(1, addTenantClicks)

        // Switch back to Rooms tab -> Rooms filter ("VACANT") was independently preserved!
        composeRule.onNodeWithTag("tab_rooms").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("property_room_row_u102").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithText("Room 101").fetchSemanticsNodes().size)

        // Switch Rooms filter back to ALL, open Room 101, tap Add Room / Unit, Back & Edit
        composeRule.onNodeWithTag("rooms_filter_ALL").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("property_room_row_u101").performClick()
        assertEquals("u101", openedUnit)
        composeRule.onNodeWithTag("property_add_unit_btn").performClick()
        assertEquals(1, addUnitClicks)
        composeRule.onNodeWithTag("property_details_back_btn").performClick()
        assertEquals(1, backClicks)
        composeRule.onNodeWithTag("edit_property_btn").performClick()
        assertEquals(1, editClicks)

        // Dynamic reactivity: adding a 5th vacant unit updates Rooms (5) and Vacant (2)
        val unit105 = UnitEntity(
            unitId = "u105",
            landlordId = uid,
            propertyId = "prop_1",
            unitName = "Room 105",
            unitType = "ROOM",
            floor = "3rd Floor",
            monthlyRentPaise = 460_000L,
            electricityRatePaise = 1200L,
            occupancyStatus = "VACANT",
            createdAt = now,
            updatedAt = now
        )
        uiState = uiState.copy(units = uiState.units + unit105)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Rooms (5)").assertIsDisplayed()
        composeRule.onNodeWithText("Vacant (2)").assertIsDisplayed()
    }
}
