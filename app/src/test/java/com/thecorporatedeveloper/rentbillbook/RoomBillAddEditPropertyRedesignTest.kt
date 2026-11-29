package com.thecorporatedeveloper.rentbillbook

import android.content.Context
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.thecorporatedeveloper.rentbillbook.core.database.AuditLogEntity
import com.thecorporatedeveloper.rentbillbook.core.database.BillEntity
import com.thecorporatedeveloper.rentbillbook.core.database.BillLineItemEntity
import com.thecorporatedeveloper.rentbillbook.core.database.PaymentAllocationEntity
import com.thecorporatedeveloper.rentbillbook.core.database.PaymentEntity
import com.thecorporatedeveloper.rentbillbook.core.database.PropertyEntity
import com.thecorporatedeveloper.rentbillbook.core.database.ReceiptEntity
import com.thecorporatedeveloper.rentbillbook.core.database.RentBillBookDatabase
import com.thecorporatedeveloper.rentbillbook.core.database.TenancyEntity
import com.thecorporatedeveloper.rentbillbook.core.database.TenantEntity
import com.thecorporatedeveloper.rentbillbook.core.database.UnitEntity
import com.thecorporatedeveloper.rentbillbook.core.firebase.FirestoreSyncService
import com.thecorporatedeveloper.rentbillbook.core.pdf.PdfExportService
import com.thecorporatedeveloper.rentbillbook.core.security.PinSecurityManager
import com.thecorporatedeveloper.rentbillbook.data.repository.RentBillBookRepository
import com.thecorporatedeveloper.rentbillbook.feature.billing.BillDetailsScreen
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookUiState
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookViewModel
import com.thecorporatedeveloper.rentbillbook.feature.properties.AddEditPropertyScreen
import com.thecorporatedeveloper.rentbillbook.feature.units.UnitDetailsScreen
import com.thecorporatedeveloper.rentbillbook.ui.theme.RentBillBookTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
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
class RoomBillAddEditPropertyRedesignTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val uid = "landlord_redesign_rba"
    private val now = 1_764_326_940_000L // 28 Nov 2026

    private data class TestHarness(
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

    private fun createHarness(): TestHarness {
        val context: Context = ApplicationProvider.getApplicationContext()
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
                    landlordDisplayName = "Raj",
                    landlordEmail = "raj@rentbillbook.app",
                    repository = repo,
                    securityManager = securityManager,
                    pdfService = pdfService
                ) as T
            }
        }
        val vm = ViewModelProvider(store, factory)[RentBillBookViewModel::class.java]
        return TestHarness(db, repo, store, vm)
    }

    // -------------------------------------------------------------------------
    // 1. ADD & EDIT PROPERTY REDESIGN TESTS
    // -------------------------------------------------------------------------

    @Test
    fun `AddEditPropertyScreen creates new property with type selection and opens photo chooser`() {
        val harness = createHarness()
        try {
            var savedPropertyId: String? = null
            composeRule.setContent {
                RentBillBookTheme {
                    AddEditPropertyScreen(
                        propertyId = null,
                        state = RentBillBookUiState(),
                        viewModel = harness.vm,
                        onBack = {},
                        onSaved = { savedPropertyId = it }
                    )
                }
            }

            composeRule.onNodeWithText("Add Property").assertIsDisplayed()
            composeRule.onNodeWithTag("add_edit_property_artwork").assertIsDisplayed()

            // Photo picker opens camera/gallery chooser
            composeRule.onNodeWithTag("property_photo_picker").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("photo_source_camera").assertIsDisplayed()
            composeRule.onNodeWithTag("photo_source_gallery").assertIsDisplayed()
            composeRule.onNodeWithText("Cancel").performClick()
            composeRule.waitForIdle()

            // Required validation triggers if saving blank form
            composeRule.onNodeWithTag("save_property_button").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("property_form_error").assertIsDisplayed()

            // Total Units and Floors fields were removed from Add Property
            assertEquals(0, composeRule.onAllNodesWithTag("input_property_units").fetchSemanticsNodes().size)
            assertEquals(0, composeRule.onAllNodesWithTag("input_property_floors").fetchSemanticsNodes().size)

            // Fill form fields & select Mixed Use (without units or floors)
            composeRule.onNodeWithTag("input_property_name").performTextInput("Shree Apartment")
            composeRule.onNodeWithTag("input_property_address").performTextInput("Nagpur, Maharashtra")
            composeRule.onNodeWithTag("property_type_chip_mixed_use").performClick()
            composeRule.onNodeWithTag("input_property_notes").performScrollTo().performTextInput("Near main market")

            composeRule.onNodeWithTag("save_property_button").performClick()
            composeRule.waitForIdle()
            Shadows.shadowOf(Looper.getMainLooper()).idle()

            assertNotNull(savedPropertyId)
            val stored = runBlocking { harness.db.propertyUnitDao().getProperty(uid, savedPropertyId!!) }
            assertEquals("Shree Apartment", stored?.propertyName)
            assertEquals("Nagpur, Maharashtra", stored?.address)
            assertEquals("Mixed Use", stored?.propertyType)
            assertEquals(0, stored?.totalUnits)
            assertEquals("Near main market", stored?.notes)
        } finally {
            harness.close()
        }
    }

    @Test
    fun `AddEditPropertyScreen edit mode prefills data, hides unit and floor fields, shows dynamic stats, and preserves existing units`() {
        val harness = createHarness()
        try {
            val prop = PropertyEntity(
                propertyId = "prop_edit_1",
                landlordId = uid,
                propertyName = "Jay Malhar Heights",
                address = "Jejuri Pune",
                propertyType = "Residential Building",
                totalUnits = 11,
                floorCount = 2,
                photoPath = "/local/prop_photo.jpg",
                createdAt = now,
                updatedAt = now
            )
            val units = listOf("u1", "u2", "u3").mapIndexed { idx, id ->
                UnitEntity(
                    unitId = id,
                    landlordId = uid,
                    propertyId = "prop_edit_1",
                    unitName = "Room 10${idx + 1}",
                    unitType = "ROOM",
                    monthlyRentPaise = 420_000L,
                    electricityRatePaise = 1200L,
                    occupancyStatus = if (idx < 2) "OCCUPIED" else "VACANT",
                    createdAt = now,
                    updatedAt = now
                )
            }
            val tenancies = listOf("u1", "u2").mapIndexed { idx, unitId ->
                TenancyEntity(
                    tenancyId = "ten_$idx",
                    landlordId = uid,
                    propertyId = "prop_edit_1",
                    unitId = unitId,
                    tenantId = "t_$idx",
                    moveInDate = "2026-08-01",
                    monthlyRentPaise = 420_000L,
                    electricityRatePaise = 1200L,
                    initialMeterReading = 100L,
                    depositAmountPaise = 840_000L,
                    tenancyStatus = "ACTIVE",
                    createdAt = now,
                    updatedAt = now
                )
            }

            runBlocking {
                harness.db.propertyUnitDao().upsertProperty(prop)
                units.forEach { harness.db.propertyUnitDao().upsertUnit(it) }
                tenancies.forEach { harness.db.tenantTenancyDao().upsertTenancy(it) }
            }

            var savedId: String? = null
            composeRule.setContent {
                RentBillBookTheme {
                    AddEditPropertyScreen(
                        propertyId = "prop_edit_1",
                        state = RentBillBookUiState(
                            properties = listOf(prop),
                            units = units,
                            tenancies = tenancies
                        ),
                        viewModel = harness.vm,
                        onBack = {},
                        onSaved = { savedId = it }
                    )
                }
            }

            // Verify Edit mode header, summary card, dynamic stats strip (3 Total, 2 Occupied, 1 Vacant)
            composeRule.onNodeWithText("Edit Property").assertIsDisplayed()
            composeRule.onNodeWithTag("edit_property_summary_card").assertIsDisplayed()
            composeRule.onNodeWithTag("edit_property_stats_strip").assertIsDisplayed()
            composeRule.onNodeWithTag("property_photo_remove_btn").assertIsDisplayed()
            assertEquals(0, composeRule.onAllNodesWithTag("input_property_units").fetchSemanticsNodes().size)
            assertEquals(0, composeRule.onAllNodesWithTag("input_property_floors").fetchSemanticsNodes().size)

            // Update property name and save -> succeeds and preserves existing units
            composeRule.onNodeWithTag("input_property_name").performScrollTo().performTextClearance()
            composeRule.onNodeWithTag("input_property_name").performTextInput("Jay Malhar Residency")
            composeRule.onNodeWithTag("save_property_button").performClick()
            composeRule.waitForIdle()
            Shadows.shadowOf(Looper.getMainLooper()).idle()

            assertEquals("prop_edit_1", savedId)
            val updated = runBlocking { harness.db.propertyUnitDao().getProperty(uid, "prop_edit_1") }
            assertEquals("Jay Malhar Residency", updated?.propertyName)
            assertEquals(3, updated?.totalUnits)

            // Existing units were NOT deleted or modified
            val unitsStillIntact = runBlocking { harness.db.propertyUnitDao().getAllUnits(uid) }
            assertEquals(3, unitsStillIntact.size)
        } finally {
            harness.close()
        }
    }

    // -------------------------------------------------------------------------
    // 2. ROOM DETAILS REDESIGN TESTS (OCCUPIED & VACANT)
    // -------------------------------------------------------------------------

    @Test
    fun `UnitDetailsScreen occupied room displays tenant info, live outstanding balance, and triggers all 4 actions`() {
        val prop = PropertyEntity(
            propertyId = "prop_r",
            landlordId = uid,
            propertyName = "Jay Malhar Heights",
            address = "Jejuri Pune",
            propertyType = "Residential Building",
            totalUnits = 4,
            createdAt = now,
            updatedAt = now
        )
        val unit = UnitEntity(
            unitId = "u_101",
            landlordId = uid,
            propertyId = "prop_r",
            unitName = "Room 101",
            unitType = "ROOM",
            monthlyRentPaise = 420_000L,
            electricityRatePaise = 1200L,
            meterApplicable = true,
            occupancyStatus = "OCCUPIED",
            createdAt = now,
            updatedAt = now
        )
        val tenant = TenantEntity(
            tenantId = "t_mangesh",
            landlordId = uid,
            fullName = "Mangesh",
            mobileNumber = "1234567890",
            tenantType = "FAMILY",
            memberCount = 3,
            createdAt = now,
            updatedAt = now
        )
        val tenancy = TenancyEntity(
            tenancyId = "ten_101",
            landlordId = uid,
            propertyId = "prop_r",
            unitId = "u_101",
            tenantId = "t_mangesh",
            moveInDate = "2026-08-01",
            monthlyRentPaise = 420_000L,
            electricityRatePaise = 1200L,
            initialMeterReading = 900L,
            depositAmountPaise = 840_000L,
            tenancyStatus = "ACTIVE",
            createdAt = now,
            updatedAt = now
        )
        // Bill total is ₹4,920, paid ₹2,000 -> actual outstanding MUST be ₹2,920 (NOT ₹4,920)
        val bill = BillEntity(
            billId = "bill_101",
            landlordId = uid,
            billNumber = "RBB-2026-0001",
            propertyId = "prop_r",
            unitId = "u_101",
            tenantId = "t_mangesh",
            tenancyId = "ten_101",
            billingPeriodStart = "2026-10-01",
            billingPeriodEnd = "2026-11-01",
            billDate = "2026-11-01",
            rentAmountPaise = 420_000L,
            electricityAmountPaise = 72_000L,
            previousOutstandingPaise = 0L,
            totalCurrentChargesPaise = 492_000L,
            totalPayablePaise = 492_000L,
            totalPaidPaise = 200_000L,
            remainingAmountPaise = 292_000L,
            status = "PARTIALLY_PAID",
            createdAt = now,
            updatedAt = now
        )
        val allocation = PaymentAllocationEntity(
            allocationId = "alloc_1",
            landlordId = uid,
            paymentId = "pay_1",
            originalBillId = "bill_101",
            allocatedAmountPaise = 200_000L,
            createdAt = now
        )

        val state = RentBillBookUiState(
            properties = listOf(prop),
            units = listOf(unit),
            tenants = listOf(tenant),
            tenancies = listOf(tenancy),
            bills = listOf(bill),
            allocations = listOf(allocation)
        )

        var openedTenantId: String? = null
        var editedTenancyId: String? = null
        var changedUnitTenancyId: String? = null
        var recordReadingTarget: Pair<String, String>? = null
        var editedUnitTarget: Pair<String, String>? = null

        composeRule.setContent {
            RentBillBookTheme {
                UnitDetailsScreen(
                    unitId = "u_101",
                    state = state,
                    onBack = {},
                    onEditUnit = { p, u -> editedUnitTarget = p to u },
                    onAssignTenant = { _, _ -> },
                    onOpenTenantDetails = { openedTenantId = it },
                    onEditTenancy = { editedTenancyId = it },
                    onChangeUnit = { changedUnitTenancyId = it },
                    onRecordReading = { p, u -> recordReadingTarget = p to u }
                )
            }
        }

        composeRule.onNodeWithTag("unit_details_hero_artwork").assertIsDisplayed()
        composeRule.onAllNodesWithText("Room 101").onFirst().assertIsDisplayed()
        composeRule.onNodeWithText("Jay Malhar Heights").assertIsDisplayed()
        composeRule.onNodeWithText("Occupied").assertIsDisplayed()
        composeRule.onNodeWithText("Enabled").assertIsDisplayed()
        composeRule.onNodeWithText("Mangesh").assertIsDisplayed()
        composeRule.onNodeWithText("900 Units").assertIsDisplayed()
        // Verifies live outstanding balance is ₹2,920 (not bill total ₹4,920)
        composeRule.onNodeWithText("₹2,920").assertIsDisplayed()

        // Test Edit Unit + all 4 bottom actions
        composeRule.onNodeWithTag("unit_details_edit_btn").performClick()
        assertEquals("prop_r" to "u_101", editedUnitTarget)

        composeRule.onNodeWithTag("unit_details_open_tenant_btn").performScrollTo().performClick()
        assertEquals("t_mangesh", openedTenantId)

        composeRule.onNodeWithTag("unit_details_edit_tenancy_btn").performScrollTo().performClick()
        assertEquals("ten_101", editedTenancyId)

        composeRule.onNodeWithTag("unit_details_change_unit_btn").performScrollTo().performClick()
        assertEquals("ten_101", changedUnitTenancyId)

        composeRule.onNodeWithTag("unit_details_record_reading_btn").performScrollTo().performClick()
        assertEquals("prop_r" to "u_101", recordReadingTarget)
    }

    @Test
    fun `UnitDetailsScreen vacant room hides outdated moved-out tenant and displays Assign Tenant action`() {
        val unit = UnitEntity(
            unitId = "u_102",
            landlordId = uid,
            propertyId = "prop_r",
            unitName = "Room 102",
            unitType = "ROOM",
            monthlyRentPaise = 420_000L,
            electricityRatePaise = 1200L,
            meterApplicable = false,
            occupancyStatus = "VACANT",
            createdAt = now,
            updatedAt = now
        )
        val formerTenant = TenantEntity(
            tenantId = "t_old",
            landlordId = uid,
            fullName = "Old Tenant",
            mobileNumber = "9000000000",
            createdAt = now,
            updatedAt = now
        )
        val closedTenancy = TenancyEntity(
            tenancyId = "ten_old",
            landlordId = uid,
            propertyId = "prop_r",
            unitId = "u_102",
            tenantId = "t_old",
            moveInDate = "2025-01-01",
            moveOutDate = "2026-01-01",
            monthlyRentPaise = 420_000L,
            electricityRatePaise = 1200L,
            initialMeterReading = 100L,
            depositAmountPaise = 420_000L,
            tenancyStatus = "MOVED_OUT",
            createdAt = now,
            updatedAt = now
        )

        var assignTarget: Pair<String, String>? = null
        composeRule.setContent {
            RentBillBookTheme {
                UnitDetailsScreen(
                    unitId = "u_102",
                    state = RentBillBookUiState(
                        units = listOf(unit),
                        tenants = listOf(formerTenant),
                        tenancies = listOf(closedTenancy)
                    ),
                    onBack = {},
                    onEditUnit = { _, _ -> },
                    onAssignTenant = { p, u -> assignTarget = p to u },
                    onOpenTenantDetails = {},
                    onEditTenancy = {},
                    onChangeUnit = {},
                    onRecordReading = { _, _ -> }
                )
            }
        }

        composeRule.onNodeWithText("Vacant").assertIsDisplayed()
        composeRule.onNodeWithText("Disabled").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithText("Old Tenant").fetchSemanticsNodes().size)
        composeRule.onNodeWithTag("unit_details_assign_tenant_btn").performScrollTo().performClick()
        assertEquals("prop_r" to "u_102", assignTarget)
    }

    // -------------------------------------------------------------------------
    // 3. BILL DETAILS REDESIGN TESTS (UNPAID, PARTIALLY PAID, PAID, EDIT/DELETE)
    // -------------------------------------------------------------------------

    @Test
    fun `BillDetailsScreen unpaid bill shows exact summary, empty payments, audit history, and supports edit and delete`() {
        val harness = createHarness()
        try {
            val unit = UnitEntity(
                unitId = "u_104",
                landlordId = uid,
                propertyId = "prop_b",
                unitName = "Room 104",
                unitType = "ROOM",
                monthlyRentPaise = 420_000L,
                electricityRatePaise = 1200L,
                occupancyStatus = "OCCUPIED",
                createdAt = now,
                updatedAt = now
            )
            val tenant = TenantEntity(
                tenantId = "t_upendar",
                landlordId = uid,
                fullName = "Upendar",
                mobileNumber = "6543217890",
                createdAt = now,
                updatedAt = now
            )
            val bill = BillEntity(
                billId = "bill_unpaid_4",
                landlordId = uid,
                billNumber = "RBB-2026-0004",
                propertyId = "prop_b",
                unitId = "u_104",
                tenantId = "t_upendar",
                tenancyId = "ten_104",
                billingPeriodStart = "2026-10-10",
                billingPeriodEnd = "2026-11-10",
                billDate = "2026-11-28",
                rentAmountPaise = 420_000L,
                electricityAmountPaise = 54_000L,
                previousOutstandingPaise = 0L,
                totalCurrentChargesPaise = 474_000L,
                totalPayablePaise = 474_000L,
                totalPaidPaise = 0L,
                remainingAmountPaise = 474_000L,
                status = "NOT_PAID",
                createdAt = now,
                updatedAt = now
            )
            val lineItems = listOf(
                BillLineItemEntity("li1", uid, "bill_unpaid_4", "RENT", "Monthly Rent", 1, 420_000L, 420_000L),
                BillLineItemEntity("li2", uid, "bill_unpaid_4", "ELECTRICITY", "Electricity", 45, 1200L, 54_000L)
            )
            val audit = AuditLogEntity(
                auditId = "aud_1",
                landlordId = uid,
                entityType = "BILL",
                entityId = "bill_unpaid_4",
                actionType = "CREATE",
                performedBy = uid,
                deviceId = "dev_1",
                createdAt = now
            )

            runBlocking {
                harness.db.billingPaymentDao().upsertBill(bill)
                harness.db.billingPaymentDao().upsertLineItems(lineItems)
                harness.db.documentNotificationSyncDao().insertAuditLog(audit)
            }

            var previewClicked = 0
            var recordPaymentClicked = 0
            var deletedCount = 0

            composeRule.setContent {
                RentBillBookTheme {
                    BillDetailsScreen(
                        billId = "bill_unpaid_4",
                        state = RentBillBookUiState(
                            units = listOf(unit),
                            tenants = listOf(tenant),
                            bills = listOf(bill),
                            auditLogs = listOf(audit)
                        ),
                        viewModel = harness.vm,
                        onBack = {},
                        onOpenPdfPreview = { previewClicked++ },
                        onRecordPayment = { recordPaymentClicked++ },
                        onOpenPaymentDetails = {},
                        onDeleted = { deletedCount++ }
                    )
                }
            }

            composeRule.waitForIdle()
            composeRule.onNodeWithTag("bill_details_hero_artwork").assertIsDisplayed()
            composeRule.onNodeWithText("Room 104").assertIsDisplayed()
            composeRule.onNodeWithText("Upendar").assertIsDisplayed()
            composeRule.onNodeWithText("RBB-2026-0004").assertIsDisplayed()
            composeRule.onNodeWithText("Not Paid").assertIsDisplayed()
            composeRule.onNodeWithText("Electricity (45 Units × ₹12)").assertIsDisplayed()
            composeRule.onNodeWithText("₹4,200").assertIsDisplayed()
            composeRule.onNodeWithText("₹540").assertIsDisplayed()
            composeRule.onAllNodesWithText("₹4,740").onFirst().assertIsDisplayed()
            composeRule.onNodeWithText("₹0").assertIsDisplayed()

            // Empty payments message & Audit history
            composeRule.onNodeWithText("No payments recorded for this bill yet.").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("bill_audit_history_card").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithText("CREATE", substring = true).assertIsDisplayed()

            // Preview/PDF and Record Payment actions work
            composeRule.onNodeWithTag("bill_preview_pdf_btn").performScrollTo().performClick()
            assertEquals(1, previewClicked)
            composeRule.onNodeWithTag("bill_record_payment_btn").performScrollTo().performClick()
            assertEquals(1, recordPaymentClicked)

            // Unpaid bill shows Edit, Delete, Share actions
            composeRule.onNodeWithTag("correct_bill_btn").assertIsDisplayed()
            composeRule.onNodeWithTag("delete_bill_btn").assertIsDisplayed()
            composeRule.onNodeWithTag("share_bill_btn").assertIsDisplayed()

            // Delete confirmation deletes unpaid bill and invokes onDeleted
            composeRule.onNodeWithTag("delete_bill_btn").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("confirm_delete_bill_btn").performClick()
            composeRule.waitForIdle()
            Shadows.shadowOf(Looper.getMainLooper()).idle()

            assertEquals(1, deletedCount)
            assertNull(runBlocking { harness.db.billingPaymentDao().getBill(uid, "bill_unpaid_4") })
        } finally {
            harness.close()
        }
    }

    @Test
    fun `BillDetailsScreen partially paid bill lists multiple partial payments, locks edit and delete, and keeps Record Payment`() {
        val harness = createHarness()
        try {
            val bill = BillEntity(
                billId = "bill_partial",
                landlordId = uid,
                billNumber = "RBB-2026-0005",
                propertyId = "prop_b",
                unitId = "u_104",
                tenantId = "t_upendar",
                tenancyId = "ten_104",
                billingPeriodStart = "2026-10-10",
                billingPeriodEnd = "2026-11-10",
                billDate = "2026-11-28",
                rentAmountPaise = 420_000L,
                electricityAmountPaise = 54_000L,
                previousOutstandingPaise = 0L,
                totalCurrentChargesPaise = 474_000L,
                totalPayablePaise = 474_000L,
                totalPaidPaise = 250_000L,
                remainingAmountPaise = 224_000L,
                status = "PARTIALLY_PAID",
                createdAt = now,
                updatedAt = now
            )
            val pay1 = PaymentEntity(
                paymentId = "p1",
                landlordId = uid,
                paymentNumber = "PAY-1",
                tenantId = "t_upendar",
                unitId = "u_104",
                billId = "bill_partial",
                amountPaise = 150_000L,
                paymentMethod = "UPI",
                paymentDate = "2026-11-28",
                recordedAt = "2026-11-28T10:00:00Z",
                syncStatus = "SYNCED",
                paymentStatus = "ACCEPTED",
                idempotencyKey = "idem_p1",
                createdAt = now
            )
            val pay2 = PaymentEntity(
                paymentId = "p2",
                landlordId = uid,
                paymentNumber = "PAY-2",
                tenantId = "t_upendar",
                unitId = "u_104",
                billId = "bill_partial",
                amountPaise = 100_000L,
                paymentMethod = "CASH",
                paymentDate = "2026-11-29",
                recordedAt = "2026-11-29T10:00:00Z",
                syncStatus = "PENDING_SYNC",
                paymentStatus = "PENDING",
                idempotencyKey = "idem_p2",
                createdAt = now + 1000
            )
            val rcp1 = ReceiptEntity(
                receiptId = "r1",
                landlordId = uid,
                receiptNumber = "RBR-2026-0001",
                paymentId = "p1",
                tenantId = "t_upendar",
                billId = "bill_partial",
                amountPaise = 150_000L,
                receiptDate = "2026-11-28",
                status = "ISSUED"
            )

            var openedPaymentId: String? = null
            composeRule.setContent {
                RentBillBookTheme {
                    BillDetailsScreen(
                        billId = "bill_partial",
                        state = RentBillBookUiState(
                            bills = listOf(bill),
                            payments = listOf(pay1, pay2),
                            receipts = listOf(rcp1)
                        ),
                        viewModel = harness.vm,
                        onBack = {},
                        onOpenPdfPreview = {},
                        onRecordPayment = {},
                        onOpenPaymentDetails = { openedPaymentId = it }
                    )
                }
            }

            // Edit & Delete MUST be hidden when payments exist; Share & Record Payment visible
            assertEquals(0, composeRule.onAllNodesWithTag("correct_bill_btn").fetchSemanticsNodes().size)
            assertEquals(0, composeRule.onAllNodesWithTag("delete_bill_btn").fetchSemanticsNodes().size)
            composeRule.onNodeWithTag("share_bill_btn").assertIsDisplayed()
            composeRule.onNodeWithText("Partially Paid").assertIsDisplayed()
            composeRule.onNodeWithText("₹2,500").assertIsDisplayed()
            composeRule.onNodeWithText("₹2,240").assertIsDisplayed()

            // Both partial payments displayed with receipt reference & honest status
            composeRule.onNodeWithTag("bill_payment_row_p1").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithText("Ref: RBR-2026-0001").assertIsDisplayed()
            composeRule.onNodeWithTag("bill_payment_row_p2").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithText("Pending Sync").assertIsDisplayed()
            composeRule.onNodeWithTag("bill_record_payment_btn").performScrollTo().assertIsDisplayed()

            composeRule.onNodeWithTag("bill_payment_row_p1").performClick()
            assertEquals("p1", openedPaymentId)
        } finally {
            harness.close()
        }
    }

    @Test
    fun `BillDetailsScreen fully paid bill hides Record Payment, Edit, and Delete while keeping Preview and Share`() {
        val harness = createHarness()
        try {
            val paidBill = BillEntity(
                billId = "bill_paid",
                landlordId = uid,
                billNumber = "RBB-2026-0006",
                propertyId = "prop_b",
                unitId = "u_104",
                tenantId = "t_upendar",
                tenancyId = "ten_104",
                billingPeriodStart = "2026-09-10",
                billingPeriodEnd = "2026-10-10",
                billDate = "2026-10-10",
                rentAmountPaise = 420_000L,
                electricityAmountPaise = 0L,
                previousOutstandingPaise = 0L,
                totalCurrentChargesPaise = 420_000L,
                totalPayablePaise = 420_000L,
                totalPaidPaise = 420_000L,
                remainingAmountPaise = 0L,
                status = "PAID",
                createdAt = now,
                updatedAt = now
            )

            composeRule.setContent {
                RentBillBookTheme {
                    BillDetailsScreen(
                        billId = "bill_paid",
                        state = RentBillBookUiState(bills = listOf(paidBill)),
                        viewModel = harness.vm,
                        onBack = {},
                        onOpenPdfPreview = {},
                        onRecordPayment = {},
                        onOpenPaymentDetails = {}
                    )
                }
            }

            composeRule.onNodeWithText("Paid").assertIsDisplayed()
            assertEquals(0, composeRule.onAllNodesWithTag("correct_bill_btn").fetchSemanticsNodes().size)
            assertEquals(0, composeRule.onAllNodesWithTag("delete_bill_btn").fetchSemanticsNodes().size)
            assertEquals(0, composeRule.onAllNodesWithTag("bill_record_payment_btn").fetchSemanticsNodes().size)
            composeRule.onNodeWithTag("share_bill_btn").assertIsDisplayed()
            composeRule.onNodeWithTag("bill_preview_pdf_btn").performScrollTo().assertIsDisplayed()
        } finally {
            harness.close()
        }
    }
}
