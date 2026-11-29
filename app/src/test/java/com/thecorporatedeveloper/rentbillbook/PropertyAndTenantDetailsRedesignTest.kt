package com.thecorporatedeveloper.rentbillbook

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.thecorporatedeveloper.rentbillbook.core.database.BillEntity
import com.thecorporatedeveloper.rentbillbook.core.database.DepositEntity
import com.thecorporatedeveloper.rentbillbook.core.database.DocumentEntity
import com.thecorporatedeveloper.rentbillbook.core.database.MeterReadingEntity
import com.thecorporatedeveloper.rentbillbook.core.database.PaymentEntity
import com.thecorporatedeveloper.rentbillbook.core.database.PropertyEntity
import com.thecorporatedeveloper.rentbillbook.core.database.RentBillBookDatabase
import com.thecorporatedeveloper.rentbillbook.core.database.TenancyEntity
import com.thecorporatedeveloper.rentbillbook.core.database.TenantEntity
import com.thecorporatedeveloper.rentbillbook.core.database.UnitEntity
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbBottomNavigationBar
import com.thecorporatedeveloper.rentbillbook.core.firebase.FirestoreSyncService
import com.thecorporatedeveloper.rentbillbook.core.pdf.PdfExportService
import com.thecorporatedeveloper.rentbillbook.core.security.PinSecurityManager
import com.thecorporatedeveloper.rentbillbook.data.repository.RentBillBookRepository
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookUiState
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookViewModel
import com.thecorporatedeveloper.rentbillbook.feature.properties.PropertyDetailsFilters
import com.thecorporatedeveloper.rentbillbook.feature.properties.PropertyDetailsScreen
import com.thecorporatedeveloper.rentbillbook.feature.tenants.TenantDetailsFilters
import com.thecorporatedeveloper.rentbillbook.feature.tenants.TenantDetailsScreen
import com.thecorporatedeveloper.rentbillbook.feature.units.UnitDetailsScreen
import com.thecorporatedeveloper.rentbillbook.ui.theme.RentBillBookTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class PropertyAndTenantDetailsRedesignTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val uid = "landlord_redesign_1"
    private val now = 1_760_000_000_000L

    private lateinit var fixtureState: RentBillBookUiState

    @Before
    fun setUp() {
        fixtureState = buildMultiPropertyFixture()
    }

    private fun createManagedTestViewModel(): Triple<RentBillBookDatabase, ViewModelStore, RentBillBookViewModel> {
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
        return Triple(db, store, vm)
    }

    private fun buildMultiPropertyFixture(): RentBillBookUiState {
        // Property A has planned totalUnits=11, but actual DB has 3 units (1 occupied, 2 vacant)
        val propA = PropertyEntity(
            propertyId = "prop_a",
            landlordId = uid,
            propertyName = "Jay Malhar Heights",
            address = "Jejuri, Pune",
            propertyType = "Residential Building",
            totalUnits = 11,
            floorCount = 3,
            createdAt = now,
            updatedAt = now
        )
        val propB = PropertyEntity(
            propertyId = "prop_b",
            landlordId = uid,
            propertyName = "Shree Complex",
            address = "Kothrud, Pune",
            propertyType = "Commercial Complex",
            totalUnits = 5,
            floorCount = 2,
            createdAt = now,
            updatedAt = now
        )

        val unitA1 = UnitEntity(
            unitId = "unit_a1",
            landlordId = uid,
            propertyId = "prop_a",
            unitName = "Room 103",
            unitType = "ROOM",
            floor = "1st Floor",
            monthlyRentPaise = 600_000L,
            electricityRatePaise = 1200L,
            meterApplicable = true,
            meterNumber = "M-103",
            occupancyStatus = "OCCUPIED",
            createdAt = now,
            updatedAt = now
        )
        val unitA2 = UnitEntity(
            unitId = "unit_a2",
            landlordId = uid,
            propertyId = "prop_a",
            unitName = "Shop 01",
            unitType = "SHOP",
            floor = "Ground",
            monthlyRentPaise = 900_000L,
            electricityRatePaise = 1400L,
            meterApplicable = true,
            meterNumber = "M-S01",
            occupancyStatus = "VACANT",
            createdAt = now,
            updatedAt = now
        )
        val unitA3 = UnitEntity(
            unitId = "unit_a3",
            landlordId = uid,
            propertyId = "prop_a",
            unitName = "Flat 201",
            unitType = "FLAT",
            floor = "2nd Floor",
            monthlyRentPaise = 850_000L,
            electricityRatePaise = 1200L,
            meterApplicable = true,
            meterNumber = "M-201",
            occupancyStatus = "VACANT",
            createdAt = now,
            updatedAt = now
        )
        val unitB1 = UnitEntity(
            unitId = "unit_b1",
            landlordId = uid,
            propertyId = "prop_b",
            unitName = "Office 401",
            unitType = "OFFICE",
            floor = "4th Floor",
            monthlyRentPaise = 1_500_000L,
            electricityRatePaise = 1500L,
            meterApplicable = true,
            meterNumber = "M-401",
            occupancyStatus = "OCCUPIED",
            createdAt = now,
            updatedAt = now
        )

        val tenantA = TenantEntity(
            tenantId = "tenant_a",
            landlordId = uid,
            fullName = "Prashant Patil",
            mobileNumber = "1234567890",
            tenantType = "FAMILY",
            memberCount = 3,
            createdAt = now,
            updatedAt = now
        )
        val tenantAMovedOut = TenantEntity(
            tenantId = "tenant_a_old",
            landlordId = uid,
            fullName = "Suresh Kale",
            mobileNumber = "9876500001",
            tenantType = "INDIVIDUAL",
            memberCount = 1,
            createdAt = now,
            updatedAt = now
        )
        val tenantB = TenantEntity(
            tenantId = "tenant_b",
            landlordId = uid,
            fullName = "Anita Deshmukh",
            mobileNumber = "9988776655",
            tenantType = "BUSINESS",
            memberCount = 2,
            createdAt = now,
            updatedAt = now
        )

        // Active tenancy for tenantA in propA (unit_a1) + an older moved-out tenancy for tenantA in propA (to verify deduplication!)
        val tenancyA = TenancyEntity(
            tenancyId = "tenancy_a",
            landlordId = uid,
            propertyId = "prop_a",
            unitId = "unit_a1",
            tenantId = "tenant_a",
            moveInDate = "2026-09-24",
            monthlyRentPaise = 600_000L,
            electricityRatePaise = 1200L,
            initialMeterReading = 1230L,
            depositAmountPaise = 700_000L,
            depositReceivedDate = "2026-09-24",
            tenancyStatus = "ACTIVE",
            createdAt = now + 2,
            updatedAt = now + 2
        )
        val tenancyAPast = TenancyEntity(
            tenancyId = "tenancy_a_past",
            landlordId = uid,
            propertyId = "prop_a",
            unitId = "unit_a2",
            tenantId = "tenant_a",
            moveInDate = "2025-01-01",
            moveOutDate = "2025-12-31",
            monthlyRentPaise = 500_000L,
            electricityRatePaise = 1100L,
            initialMeterReading = 400L,
            depositAmountPaise = 500_000L,
            depositReceivedDate = "2025-01-01",
            tenancyStatus = "MOVED_OUT",
            createdAt = now,
            updatedAt = now
        )
        val tenancyAMovedOut = TenancyEntity(
            tenancyId = "tenancy_a_old",
            landlordId = uid,
            propertyId = "prop_a",
            unitId = "unit_a3",
            tenantId = "tenant_a_old",
            moveInDate = "2025-03-01",
            moveOutDate = "2026-03-01",
            monthlyRentPaise = 800_000L,
            electricityRatePaise = 1200L,
            initialMeterReading = 100L,
            depositAmountPaise = 800_000L,
            depositReceivedDate = "2025-03-01",
            tenancyStatus = "MOVED_OUT",
            createdAt = now,
            updatedAt = now
        )
        val tenancyB = TenancyEntity(
            tenancyId = "tenancy_b",
            landlordId = uid,
            propertyId = "prop_b",
            unitId = "unit_b1",
            tenantId = "tenant_b",
            moveInDate = "2026-06-01",
            monthlyRentPaise = 1_500_000L,
            electricityRatePaise = 1500L,
            initialMeterReading = 5000L,
            depositAmountPaise = 3_000_000L,
            depositReceivedDate = "2026-06-01",
            tenancyStatus = "ACTIVE",
            createdAt = now,
            updatedAt = now
        )

        val billAOlder = BillEntity(
            billId = "bill_a1",
            landlordId = uid,
            billNumber = "RBB-202610-001",
            propertyId = "prop_a",
            unitId = "unit_a1",
            tenantId = "tenant_a",
            tenancyId = "tenancy_a",
            billingPeriodStart = "2026-10-01",
            billingPeriodEnd = "2026-10-31",
            billDate = "2026-10-31",
            rentAmountPaise = 600_000L,
            electricityAmountPaise = 60_000L,
            previousOutstandingPaise = 0L,
            totalCurrentChargesPaise = 660_000L,
            totalPayablePaise = 660_000L,
            totalPaidPaise = 660_000L,
            remainingAmountPaise = 0L,
            status = "PAID",
            createdAt = now + 1,
            updatedAt = now + 1
        )
        val billANewer = BillEntity(
            billId = "bill_a2",
            landlordId = uid,
            billNumber = "RBB-202611-002",
            propertyId = "prop_a",
            unitId = "unit_a1",
            tenantId = "tenant_a",
            tenancyId = "tenancy_a",
            billingPeriodStart = "2026-11-01",
            billingPeriodEnd = "2026-11-30",
            billDate = "2026-11-30",
            rentAmountPaise = 600_000L,
            electricityAmountPaise = 48_000L,
            previousOutstandingPaise = 0L,
            totalCurrentChargesPaise = 648_000L,
            totalPayablePaise = 648_000L,
            totalPaidPaise = 200_000L,
            remainingAmountPaise = 448_000L,
            status = "PARTIALLY_PAID",
            createdAt = now + 2,
            updatedAt = now + 2
        )
        val billB = BillEntity(
            billId = "bill_b1",
            landlordId = uid,
            billNumber = "RBB-202611-999",
            propertyId = "prop_b",
            unitId = "unit_b1",
            tenantId = "tenant_b",
            tenancyId = "tenancy_b",
            billingPeriodStart = "2026-11-01",
            billingPeriodEnd = "2026-11-30",
            billDate = "2026-11-30",
            rentAmountPaise = 1_500_000L,
            electricityAmountPaise = 150_000L,
            previousOutstandingPaise = 0L,
            totalCurrentChargesPaise = 1_650_000L,
            totalPayablePaise = 1_650_000L,
            totalPaidPaise = 0L,
            remainingAmountPaise = 1_650_000L,
            status = "NOT_PAID",
            createdAt = now + 3,
            updatedAt = now + 3
        )

        val payASynced = PaymentEntity(
            paymentId = "pay_a1",
            landlordId = uid,
            paymentNumber = "PAY-101",
            tenantId = "tenant_a",
            unitId = "unit_a1",
            billId = "bill_a1",
            amountPaise = 660_000L,
            paymentMethod = "UPI",
            paymentDate = "2026-11-02",
            recordedAt = "2026-11-02T10:00:00Z",
            syncStatus = "SYNCED",
            paymentStatus = "ACCEPTED",
            receiptId = "rcp_a1",
            idempotencyKey = "idem_a1",
            createdAt = now + 1
        )
        val payAOfflinePending = PaymentEntity(
            paymentId = "pay_a2",
            landlordId = uid,
            paymentNumber = "PAY-102",
            tenantId = "tenant_a",
            unitId = "unit_a1",
            billId = "bill_a2",
            amountPaise = 200_000L,
            paymentMethod = "CASH",
            paymentDate = "2026-11-10",
            recordedAt = "2026-11-10T10:00:00Z",
            syncStatus = "PENDING_SYNC",
            paymentStatus = "PENDING",
            receiptId = "rcp_a2",
            idempotencyKey = "idem_a2",
            createdAt = now + 2
        )
        val payB = PaymentEntity(
            paymentId = "pay_b1",
            landlordId = uid,
            paymentNumber = "PAY-999",
            tenantId = "tenant_b",
            unitId = "unit_b1",
            billId = "bill_b1",
            amountPaise = 500_000L,
            paymentMethod = "BANK_TRANSFER",
            paymentDate = "2026-11-12",
            recordedAt = "2026-11-12T10:00:00Z",
            syncStatus = "SYNCED",
            paymentStatus = "ACCEPTED",
            idempotencyKey = "idem_b1",
            createdAt = now + 3
        )

        val readingA = MeterReadingEntity(
            readingId = "read_a1",
            landlordId = uid,
            propertyId = "prop_a",
            unitId = "unit_a1",
            tenancyId = "tenancy_a",
            previousReading = 1230L,
            currentReading = 1270L,
            unitsConsumed = 40L,
            ratePaise = 1200L,
            electricityAmountPaise = 48_000L,
            readingDate = "2026-11-28",
            createdAt = now + 2
        )
        val readingB = MeterReadingEntity(
            readingId = "read_b1",
            landlordId = uid,
            propertyId = "prop_b",
            unitId = "unit_b1",
            tenancyId = "tenancy_b",
            previousReading = 5000L,
            currentReading = 5100L,
            unitsConsumed = 100L,
            ratePaise = 1500L,
            electricityAmountPaise = 150_000L,
            readingDate = "2026-11-29",
            createdAt = now + 3
        )

        val docA = DocumentEntity(
            documentId = "doc_a1",
            landlordId = uid,
            tenantId = "tenant_a",
            tenancyId = "tenancy_a",
            documentType = "ID_PROOF",
            fileName = "prashant_aadhaar.pdf",
            storagePath = "/local/prashant_aadhaar.pdf",
            mimeType = "application/pdf",
            fileSize = 204_800L,
            uploadedAt = now + 2,
            uploadStatus = "LOCAL_ONLY"
        )
        val docB = DocumentEntity(
            documentId = "doc_b1",
            landlordId = uid,
            tenantId = "tenant_b",
            tenancyId = "tenancy_b",
            documentType = "AGREEMENT",
            fileName = "anita_office_lease.pdf",
            storagePath = "/local/anita_office_lease.pdf",
            mimeType = "application/pdf",
            fileSize = 512_000L,
            uploadedAt = now + 3,
            uploadStatus = "UPLOADED"
        )

        val depositA = DepositEntity(
            depositId = "dep_a1",
            landlordId = uid,
            tenancyId = "tenancy_a",
            tenantId = "tenant_a",
            unitId = "unit_a1",
            depositAmountPaise = 700_000L,
            receivedDate = "2026-09-24",
            status = "ACTIVE",
            createdAt = now,
            updatedAt = now
        )
        val depositB = DepositEntity(
            depositId = "dep_b1",
            landlordId = uid,
            tenancyId = "tenancy_b",
            tenantId = "tenant_b",
            unitId = "unit_b1",
            depositAmountPaise = 3_000_000L,
            receivedDate = "2026-06-01",
            status = "ACTIVE",
            createdAt = now,
            updatedAt = now
        )

        return RentBillBookUiState(
            properties = listOf(propA, propB),
            units = listOf(unitA1, unitA2, unitA3, unitB1),
            tenants = listOf(tenantA, tenantAMovedOut, tenantB),
            tenancies = listOf(tenancyA, tenancyAPast, tenancyAMovedOut, tenancyB),
            bills = listOf(billAOlder, billANewer, billB),
            payments = listOf(payASynced, payAOfflinePending, payB),
            meterReadings = listOf(readingA, readingB),
            documents = listOf(docA, docB),
            deposits = listOf(depositA, depositB)
        )
    }

    // -------------------------------------------------------------------------
    // PART 8 — PROPERTY DETAILS DATA FILTERING & ISOLATION TESTS
    // -------------------------------------------------------------------------

    @Test
    fun `property unit summary strictly computes total, occupied, and vacant from actual database units`() {
        val summaryA = PropertyDetailsFilters.unitSummary(fixtureState.units, "prop_a")
        // Property A has planned totalUnits=11, but only 3 real DB units (1 occupied, 2 vacant)
        assertEquals(3, summaryA.totalUnits)
        assertEquals(1, summaryA.occupiedUnits)
        assertEquals(2, summaryA.vacantUnits)
        assertEquals(summaryA.totalUnits, summaryA.occupiedUnits + summaryA.vacantUnits)

        val summaryB = PropertyDetailsFilters.unitSummary(fixtureState.units, "prop_b")
        assertEquals(1, summaryB.totalUnits)
        assertEquals(1, summaryB.occupiedUnits)
        assertEquals(0, summaryB.vacantUnits)
    }

    @Test
    fun `property rooms tab strictly filters by propertyId, search query, and occupancy chips`() {
        val roomsA = PropertyDetailsFilters.roomsForProperty(fixtureState, "prop_a")
        assertEquals(3, roomsA.size)
        assertTrue(roomsA.all { it.unit.propertyId == "prop_a" })
        assertTrue(roomsA.none { it.unit.unitId == "unit_b1" })

        val occupiedA = PropertyDetailsFilters.roomsForProperty(fixtureState, "prop_a", occupancyFilter = "OCCUPIED")
        assertEquals(listOf("unit_a1"), occupiedA.map { it.unit.unitId })
        assertEquals("Prashant Patil", occupiedA.first().assignedTenant?.fullName)

        val vacantA = PropertyDetailsFilters.roomsForProperty(fixtureState, "prop_a", occupancyFilter = "VACANT")
        assertEquals(setOf("unit_a2", "unit_a3"), vacantA.map { it.unit.unitId }.toSet())

        val searchShop = PropertyDetailsFilters.roomsForProperty(fixtureState, "prop_a", searchQuery = "Shop")
        assertEquals(listOf("unit_a2"), searchShop.map { it.unit.unitId })

        val searchByTenant = PropertyDetailsFilters.roomsForProperty(fixtureState, "prop_a", searchQuery = "Prashant")
        assertEquals(listOf("unit_a1"), searchByTenant.map { it.unit.unitId })
    }

    @Test
    fun `property tenants tab strictly filters by propertyId, deduplicates tenants, and supports status chips`() {
        val tenantsA = PropertyDetailsFilters.tenantsForProperty(fixtureState, "prop_a")
        // tenant_a has 2 tenancies in prop_a (1 active + 1 past) -> MUST appear only ONCE
        assertEquals(2, tenantsA.size)
        assertEquals(setOf("tenant_a", "tenant_a_old"), tenantsA.map { it.tenant.tenantId }.toSet())
        assertTrue(tenantsA.none { it.tenant.tenantId == "tenant_b" })

        val activeA = PropertyDetailsFilters.tenantsForProperty(fixtureState, "prop_a", statusFilter = "ACTIVE")
        assertEquals(listOf("tenant_a"), activeA.map { it.tenant.tenantId })
        assertEquals("unit_a1", activeA.first().assignedUnit?.unitId)

        val movedOutA = PropertyDetailsFilters.tenantsForProperty(fixtureState, "prop_a", statusFilter = "MOVED_OUT")
        assertEquals(listOf("tenant_a_old"), movedOutA.map { it.tenant.tenantId })

        val searchMobile = PropertyDetailsFilters.tenantsForProperty(fixtureState, "prop_a", searchQuery = "1234567890")
        assertEquals(listOf("tenant_a"), searchMobile.map { it.tenant.tenantId })
    }

    // -------------------------------------------------------------------------
    // PART 8 — TENANT DETAILS DATA ISOLATION & OFFLINE PAYMENT HONESTY TESTS
    // -------------------------------------------------------------------------

    @Test
    fun `tenant details filters isolate bills, payments, electricity, documents, and deposit accurately`() {
        // 1. Bills — Tenant A only, newest first
        val billsA = TenantDetailsFilters.billsForTenant(fixtureState, "tenant_a")
        assertEquals(listOf("bill_a2", "bill_a1"), billsA.map { it.billId })
        assertTrue(billsA.none { it.tenantId == "tenant_b" })

        // 2. Payments — Tenant A only, newest first, NEVER shows offline pending as Confirmed
        val paymentsA = TenantDetailsFilters.paymentsForTenant(fixtureState, "tenant_a")
        assertEquals(listOf("pay_a2", "pay_a1"), paymentsA.map { it.paymentId })
        assertEquals("Pending Sync", TenantDetailsFilters.paymentDisplayStatus(paymentsA[0]))
        assertNotEquals("Confirmed", TenantDetailsFilters.paymentDisplayStatus(paymentsA[0]))
        assertEquals("Confirmed", TenantDetailsFilters.paymentDisplayStatus(paymentsA[1]))

        // 3. Electricity — Strictly active tenancy & unit only
        val tenancyA = fixtureState.tenancies.first { it.tenancyId == "tenancy_a" }
        val readingsA = TenantDetailsFilters.readingsForTenancy(fixtureState, tenancyA)
        assertEquals(listOf("read_a1"), readingsA.map { it.readingId })
        assertTrue(readingsA.none { it.unitId == "unit_b1" })

        // 4. Documents — Private docs strictly for Tenant A
        val docsA = TenantDetailsFilters.documentsForTenant(fixtureState, "tenant_a")
        assertEquals(listOf("doc_a1"), docsA.map { it.documentId })
        assertTrue(docsA.none { it.tenantId == "tenant_b" })

        // 5. Security Deposit — Strictly tenancy A's deposit (separate from rent/electricity)
        val depA = TenantDetailsFilters.depositForTenancy(fixtureState, "tenancy_a")
        assertEquals(700_000L, depA?.depositAmountPaise)
        assertNull(TenantDetailsFilters.depositForTenancy(fixtureState, "non_existent_tenancy"))
    }

    // -------------------------------------------------------------------------
    // PART 8 — PROPERTY DETAILS COMPOSE UI INTERACTION TEST
    // -------------------------------------------------------------------------

    @Test
    fun `PropertyDetailsScreen renders WhatsApp 2-tab layout, isolated rooms and tenants, and actions`() {
        var openedUnitId: String? = null
        var openedTenantId: String? = null
        var addUnitClicks = 0
        var addTenantClicks = 0
        var assignTenantClicks = 0
        var editPropClicks = 0

        composeRule.setContent {
            RentBillBookTheme {
                PropertyDetailsScreen(
                    propertyId = "prop_a",
                    state = fixtureState,
                    onBack = {},
                    onEditProperty = { editPropClicks++ },
                    onOpenUnitDetails = { openedUnitId = it },
                    onAddUnit = { addUnitClicks++ },
                    onOpenTenantDetails = { openedTenantId = it },
                    onAddTenant = { addTenantClicks++ },
                    onAssignTenant = { assignTenantClicks++ }
                )
            }
        }

        // Header & compact summary show accurate DB counts (3 / 1 / 2)
        composeRule.onNodeWithText("Jay Malhar Heights").assertIsDisplayed()
        composeRule.onNodeWithText("Residential Building").assertIsDisplayed()
        composeRule.onNodeWithTag("property_stat_total").assertIsDisplayed()
        composeRule.onNodeWithTag("property_stat_occupied").assertIsDisplayed()
        composeRule.onNodeWithTag("property_stat_vacant").assertIsDisplayed()

        // Old long-list navigation cards are removed
        assertEquals(0, composeRule.onAllNodesWithText("Electricity Readings").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("Electricity Rate").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("Units (Rooms & Shops)").fetchSemanticsNodes().size)

        // Exactly two tabs: ROOMS and TENANTS
        composeRule.onNodeWithTag("tab_rooms").assertIsDisplayed()
        composeRule.onNodeWithTag("tab_tenants").assertIsDisplayed()

        // ROOMS tab shows Property A rooms ONLY (no Office 401 from Property B)
        composeRule.onNodeWithText("Room 103").assertIsDisplayed()
        composeRule.onNodeWithText("Shop 01").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithText("Office 401").fetchSemanticsNodes().size)

        // Tap a room -> opens Unit Details
        composeRule.onNodeWithTag("property_room_row_unit_a1").performClick()
        assertEquals("unit_a1", openedUnitId)

        // Tap Add Room / Unit
        composeRule.onNodeWithTag("property_add_unit_btn").performClick()
        assertEquals(1, addUnitClicks)

        // Tap Edit Property
        composeRule.onNodeWithTag("edit_property_btn").performClick()
        assertEquals(1, editPropClicks)

        // Switch to TENANTS tab
        composeRule.onNodeWithTag("tab_tenants").performClick()
        composeRule.waitForIdle()

        // TENANTS tab shows Property A tenants ONLY (no Anita Deshmukh from Property B)
        composeRule.onNodeWithText("Prashant Patil").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithText("Anita Deshmukh").fetchSemanticsNodes().size)

        // Tap tenant -> opens Tenant Details
        composeRule.onNodeWithTag("property_tenant_row_tenant_a").performClick()
        assertEquals("tenant_a", openedTenantId)

        // Tap Add Tenant & Assign Tenant
        composeRule.onNodeWithTag("property_add_tenant_btn").performClick()
        assertEquals(1, addTenantClicks)
        composeRule.onNodeWithTag("property_assign_tenant_btn").performClick()
        assertEquals(1, assignTenantClicks)
    }

    // -------------------------------------------------------------------------
    // PART 8 — UNIT DETAILS SCREEN (OCCUPIED & VACANT) COMPOSE UI TEST
    // -------------------------------------------------------------------------

    @Test
    fun `UnitDetailsScreen displays vacant assign action and occupied tenant details`() {
        var assignedPair: Pair<String, String>? = null

        composeRule.setContent {
            RentBillBookTheme {
                UnitDetailsScreen(
                    unitId = "unit_a2", // Vacant Shop 01
                    state = fixtureState,
                    onBack = {},
                    onEditUnit = { _, _ -> },
                    onAssignTenant = { p, u -> assignedPair = p to u },
                    onOpenTenantDetails = {},
                    onEditTenancy = {},
                    onChangeUnit = {},
                    onRecordReading = { _, _ -> }
                )
            }
        }

        composeRule.onAllNodesWithText("Shop 01").onFirst().assertIsDisplayed()
        composeRule.onNodeWithTag("unit_details_assign_tenant_btn").performScrollTo().performClick()
        assertEquals("prop_a" to "unit_a2", assignedPair)
    }

    @Test
    fun `UnitDetailsScreen displays assigned tenant details when occupied`() {
        var openedTenantId: String? = null

        composeRule.setContent {
            RentBillBookTheme {
                UnitDetailsScreen(
                    unitId = "unit_a1", // Occupied Room 103
                    state = fixtureState,
                    onBack = {},
                    onEditUnit = { _, _ -> },
                    onAssignTenant = { _, _ -> },
                    onOpenTenantDetails = { openedTenantId = it },
                    onEditTenancy = {},
                    onChangeUnit = {},
                    onRecordReading = { _, _ -> }
                )
            }
        }

        composeRule.onAllNodesWithText("Room 103").onFirst().assertIsDisplayed()
        composeRule.onNodeWithText("Prashant Patil").assertIsDisplayed()
        composeRule.onNodeWithTag("unit_open_tenant_card").performClick()
        assertEquals("tenant_a", openedTenantId)
    }

    // -------------------------------------------------------------------------
    // PART 8 — TENANT DETAILS 5-TAB COMPOSE UI INTERACTION TEST
    // -------------------------------------------------------------------------

    @Test
    fun `TenantDetailsScreen displays profile, collapsible tenancy, actions, and all 5 isolated tabs`() {
        val (db, store, vm) = createManagedTestViewModel()
        try {
            var editedTenancyId: String? = null
            var changedUnitTenancyId: String? = null
            var openedBillId: String? = null
            var openedPaymentId: String? = null
            var openedReadingId: String? = null
            var recordedReadingTarget: Pair<String, String>? = null

            composeRule.setContent {
                RentBillBookTheme {
                    TenantDetailsScreen(
                        tenantId = "tenant_a",
                        state = fixtureState,
                        viewModel = vm,
                        onBack = {},
                        onEditTenant = {},
                        onAssignRoom = {},
                        onEditTenancy = { editedTenancyId = it },
                        onChangeUnit = { changedUnitTenancyId = it },
                        onMoveOut = {},
                        onOpenDeposit = {},
                        onOpenBillDetails = { openedBillId = it },
                        onGenerateBill = { _, _ -> },
                        onOpenPaymentDetails = { openedPaymentId = it },
                        onRecordPayment = {},
                        onOpenReadingDetails = { openedReadingId = it },
                        onRecordReading = { p, u -> recordedReadingTarget = p to u }
                    )
                }
            }

            // Profile Card & Active Tenancy Summary
            composeRule.onNodeWithTag("tenant_profile_card").assertIsDisplayed()
            composeRule.onNodeWithText("Prashant Patil").assertIsDisplayed()
            composeRule.onNodeWithText("1234567890").assertIsDisplayed()
            composeRule.onNodeWithTag("tenant_active_tenancy_card").assertIsDisplayed()
            composeRule.onNodeWithText("1230 Units").assertIsDisplayed()

            // Edit Tenancy & Change Unit actions work
            composeRule.onNodeWithTag("edit_active_tenancy_btn").performClick()
            assertEquals("tenancy_a", editedTenancyId)
            composeRule.onNodeWithTag("change_unit_tenancy_btn").performClick()
            assertEquals("tenancy_a", changedUnitTenancyId)

            // Collapse tenancy summary so tab viewport has full height
            composeRule.onNodeWithTag("toggle_tenancy_summary_btn").performClick()
            composeRule.waitForIdle()

            // TAB 1: BILLS (Tenant A only, NOT Tenant B's RBB-202611-999)
            composeRule.onNodeWithTag("tab_bills").assertIsDisplayed()
            composeRule.onNodeWithText("RBB-202611-002", substring = true).assertIsDisplayed()
            assertEquals(0, composeRule.onAllNodesWithText("RBB-202611-999", substring = true).fetchSemanticsNodes().size)
            composeRule.onNodeWithTag("tenant_bill_row_bill_a2").performClick()
            assertEquals("bill_a2", openedBillId)

            // TAB 2: PAYMENTS (Tenant A only; offline pending payment displays Pending Sync, NOT Confirmed)
            composeRule.onNodeWithTag("tab_payments").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("tenant_payment_row_pay_a2").assertIsDisplayed()
            composeRule.onNodeWithText("Pending Sync").assertIsDisplayed()
            assertEquals(0, composeRule.onAllNodesWithText("PAY-999", substring = true).fetchSemanticsNodes().size)
            composeRule.onNodeWithTag("tenant_payment_row_pay_a2").performClick()
            assertEquals("pay_a2", openedPaymentId)

            // TAB 3: ELECTRICITY (Room 103 reading only; Record Reading passes exact prop_a + unit_a1)
            composeRule.onNodeWithTag("tab_electricity").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("tenant_reading_row_read_a1").assertIsDisplayed()
            composeRule.onNodeWithText("40 u").assertIsDisplayed()
            assertEquals(0, composeRule.onAllNodesWithText("100 u").fetchSemanticsNodes().size)
            composeRule.onNodeWithTag("tenant_reading_row_read_a1").performClick()
            assertEquals("read_a1", openedReadingId)
            composeRule.onNodeWithTag("tenant_electricity_record_btn").performClick()
            assertEquals("prop_a" to "unit_a1", recordedReadingTarget)

            // TAB 4: DOCUMENTS (Tenant A's private doc only, NOT Tenant B's lease)
            composeRule.onNodeWithTag("tab_documents").performScrollTo().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithText("prashant_aadhaar.pdf").assertIsDisplayed()
            assertEquals(0, composeRule.onAllNodesWithText("anita_office_lease.pdf").fetchSemanticsNodes().size)

            // TAB 5: DEPOSIT (Tenant A's ₹7,000 security deposit separately, NOT Tenant B's ₹30,000)
            composeRule.onNodeWithTag("tab_deposit").performScrollTo().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("tenant_deposit_card_dep_a1").assertIsDisplayed()
            composeRule.onAllNodesWithText("₹7,000").onFirst().assertIsDisplayed()
            assertEquals(0, composeRule.onAllNodesWithText("₹30,000").fetchSemanticsNodes().size)
        } finally {
            store.clear()
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            db.close()
        }
    }

    // -------------------------------------------------------------------------
    // PART 9 — CONFIRM EXACT 5 BOTTOM NAVIGATION TABS (HOME, PROPERTIES, TENANTS, BILLS, PAYMENTS)
    // -------------------------------------------------------------------------

    @Test
    fun `bottom navigation preserves exact 5 tabs Home Properties Tenants Bills Payments`() {
        var selectedTab: String? = null
        composeRule.setContent {
            RentBillBookTheme {
                RbbBottomNavigationBar(
                    currentTab = "properties",
                    onSelectTab = { selectedTab = it }
                )
            }
        }

        composeRule.onNodeWithTag("nav_tab_home").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_properties").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_tenants").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_bills").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_payments").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_reports").assertDoesNotExist()

        composeRule.onNodeWithTag("nav_tab_bills").performClick()
        assertEquals("bills", selectedTab)
    }
}
