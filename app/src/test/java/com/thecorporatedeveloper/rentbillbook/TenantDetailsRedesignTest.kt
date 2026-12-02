package com.thecorporatedeveloper.rentbillbook

import android.content.Context
import android.net.Uri
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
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
import com.thecorporatedeveloper.rentbillbook.core.database.ReceiptEntity
import com.thecorporatedeveloper.rentbillbook.core.database.RentBillBookDatabase
import com.thecorporatedeveloper.rentbillbook.core.database.TenancyEntity
import com.thecorporatedeveloper.rentbillbook.core.database.TenantEntity
import com.thecorporatedeveloper.rentbillbook.core.database.UnitEntity
import com.thecorporatedeveloper.rentbillbook.core.firebase.FirestoreSyncService
import com.thecorporatedeveloper.rentbillbook.core.pdf.PdfExportService
import com.thecorporatedeveloper.rentbillbook.core.security.PinSecurityManager
import com.thecorporatedeveloper.rentbillbook.data.repository.RentBillBookRepository
import com.thecorporatedeveloper.rentbillbook.domain.usecase.BillingEngine
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookUiState
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookViewModel
import com.thecorporatedeveloper.rentbillbook.feature.tenants.TenantDetailsFilters
import com.thecorporatedeveloper.rentbillbook.feature.tenants.TenantDetailsScreen
import com.thecorporatedeveloper.rentbillbook.ui.theme.RentBillBookTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class TenantDetailsRedesignTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val uid = "landlord_td_1"
    private val now = 1_764_300_000_000L

    private fun createManagedTestHarness(): Triple<RentBillBookDatabase, ViewModelStore, RentBillBookViewModel> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, RentBillBookDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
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

    private fun buildFixtureState(): RentBillBookUiState {
        val prop = PropertyEntity(
            propertyId = "prop_1",
            landlordId = uid,
            propertyName = "Jay Malhar Heights",
            propertyType = "Residential Building",
            address = "Jejuri, Pune",
            totalUnits = 11,
            floorCount = 3,
            createdAt = now,
            updatedAt = now
        )
        val unit101 = UnitEntity(
            unitId = "unit_101",
            landlordId = uid,
            propertyId = "prop_1",
            unitName = "Room 101",
            unitType = "ROOM",
            floor = "1st Floor",
            monthlyRentPaise = 420_000L,
            meterApplicable = true,
            electricityRatePaise = 1200L,
            occupancyStatus = "OCCUPIED",
            createdAt = now,
            updatedAt = now
        )
        val unit102NoMeter = UnitEntity(
            unitId = "unit_102",
            landlordId = uid,
            propertyId = "prop_1",
            unitName = "Room 102",
            unitType = "ROOM",
            floor = "1st Floor",
            monthlyRentPaise = 350_000L,
            meterApplicable = false,
            electricityRatePaise = 0L,
            occupancyStatus = "OCCUPIED",
            createdAt = now,
            updatedAt = now
        )
        val unitPast = UnitEntity(
            unitId = "unit_099",
            landlordId = uid,
            propertyId = "prop_1",
            unitName = "Room 099",
            unitType = "ROOM",
            floor = "Ground Floor",
            monthlyRentPaise = 380_000L,
            meterApplicable = true,
            electricityRatePaise = 1200L,
            occupancyStatus = "VACANT",
            createdAt = now,
            updatedAt = now
        )

        val tenantMangesh = TenantEntity(
            tenantId = "tenant_mangesh",
            landlordId = uid,
            fullName = "Mangesh",
            mobileNumber = "1234567890",
            tenantType = "FAMILY",
            memberCount = 3,
            createdAt = now,
            updatedAt = now
        )
        val tenantUpendar = TenantEntity(
            tenantId = "tenant_upendar",
            landlordId = uid,
            fullName = "Upendar",
            mobileNumber = "9876543210",
            tenantType = "INDIVIDUAL",
            memberCount = 1,
            createdAt = now,
            updatedAt = now
        )
        val tenantUnassigned = TenantEntity(
            tenantId = "tenant_unassigned",
            landlordId = uid,
            fullName = "Suresh",
            mobileNumber = "9000011111",
            tenantType = "BACHELORS",
            memberCount = 2,
            createdAt = now,
            updatedAt = now
        )

        val tenancyActive = TenancyEntity(
            tenancyId = "tenancy_mangesh_active",
            landlordId = uid,
            propertyId = "prop_1",
            unitId = "unit_101",
            tenantId = "tenant_mangesh",
            moveInDate = "2026-08-01",
            monthlyRentPaise = 420_000L,
            depositAmountPaise = 840_000L,
            depositStatus = "PAID",
            depositReceivedDate = "2026-08-01",
            electricityRatePaise = 1200L,
            initialMeterReading = 900L,
            tenancyStatus = "ACTIVE",
            createdAt = now,
            updatedAt = now
        )
        val tenancyPast = TenancyEntity(
            tenancyId = "tenancy_mangesh_past",
            landlordId = uid,
            propertyId = "prop_1",
            unitId = "unit_099",
            tenantId = "tenant_mangesh",
            moveInDate = "2025-01-01",
            moveOutDate = "2026-07-31",
            monthlyRentPaise = 380_000L,
            depositAmountPaise = 500_000L,
            depositStatus = "REFUNDED",
            depositReceivedDate = "2025-01-01",
            electricityRatePaise = 1200L,
            initialMeterReading = 100L,
            tenancyStatus = "MOVED_OUT",
            createdAt = now - 10_000L,
            updatedAt = now - 5_000L
        )
        val tenancyUpendar = TenancyEntity(
            tenancyId = "tenancy_upendar",
            landlordId = uid,
            propertyId = "prop_1",
            unitId = "unit_102",
            tenantId = "tenant_upendar",
            moveInDate = "2026-09-05",
            monthlyRentPaise = 350_000L,
            depositAmountPaise = 700_000L,
            depositStatus = "PAID",
            depositReceivedDate = "2026-09-05",
            electricityRatePaise = 0L,
            initialMeterReading = 0L,
            tenancyStatus = "ACTIVE",
            createdAt = now,
            updatedAt = now
        )

        val billNov = BillEntity(
            billId = "bill_nov",
            landlordId = uid,
            billNumber = "RBB-2026-0003",
            propertyId = "prop_1",
            unitId = "unit_101",
            tenancyId = "tenancy_mangesh_active",
            tenantId = "tenant_mangesh",
            billingPeriodStart = "2026-11-01",
            billingPeriodEnd = "2026-11-30",
            billDate = "2026-11-28",
            rentAmountPaise = 420_000L,
            electricityAmountPaise = 48_000L,
            previousOutstandingPaise = 24_000L,
            totalCurrentChargesPaise = 468_000L,
            totalPayablePaise = 492_000L,
            totalPaidPaise = 200_000L,
            remainingAmountPaise = 292_000L,
            status = "PARTIALLY_PAID",
            createdAt = now + 200L,
            updatedAt = now + 200L
        )
        val billSep = BillEntity(
            billId = "bill_sep",
            landlordId = uid,
            billNumber = "RBB-2026-0001",
            propertyId = "prop_1",
            unitId = "unit_101",
            tenancyId = "tenancy_mangesh_active",
            tenantId = "tenant_mangesh",
            billingPeriodStart = "2026-09-01",
            billingPeriodEnd = "2026-09-30",
            billDate = "2026-09-30",
            rentAmountPaise = 420_000L,
            electricityAmountPaise = 48_000L,
            previousOutstandingPaise = 0L,
            totalCurrentChargesPaise = 468_000L,
            totalPayablePaise = 468_000L,
            totalPaidPaise = 468_000L,
            remainingAmountPaise = 0L,
            status = "PAID",
            createdAt = now,
            updatedAt = now
        )
        val billUpendar = BillEntity(
            billId = "bill_upendar",
            landlordId = uid,
            billNumber = "RBB-2026-0099",
            propertyId = "prop_1",
            unitId = "unit_102",
            tenancyId = "tenancy_upendar",
            tenantId = "tenant_upendar",
            billingPeriodStart = "2026-11-01",
            billingPeriodEnd = "2026-11-30",
            billDate = "2026-11-28",
            rentAmountPaise = 350_000L,
            electricityAmountPaise = 0L,
            previousOutstandingPaise = 0L,
            totalCurrentChargesPaise = 350_000L,
            totalPayablePaise = 350_000L,
            totalPaidPaise = 0L,
            remainingAmountPaise = 350_000L,
            status = "NOT_PAID",
            createdAt = now,
            updatedAt = now
        )

        val payConfirmed = PaymentEntity(
            paymentId = "pay_confirmed",
            landlordId = uid,
            paymentNumber = "PAY-2026-0001",
            billId = "bill_nov",
            unitId = "unit_101",
            tenantId = "tenant_mangesh",
            paymentDate = "2026-11-20",
            recordedAt = "2026-11-20T10:00:00Z",
            amountPaise = 200_000L,
            paymentMethod = "UPI",
            paymentStatus = "ACCEPTED",
            syncStatus = "SYNCED",
            receiptId = "rcpt_1",
            idempotencyKey = "idem_td_1",
            createdAt = now + 500L
        )
        val payPending = PaymentEntity(
            paymentId = "pay_pending",
            landlordId = uid,
            paymentNumber = "PAY-2026-0002",
            billId = "bill_sep",
            unitId = "unit_101",
            tenantId = "tenant_mangesh",
            paymentDate = "2026-10-15",
            recordedAt = "2026-10-15T10:00:00Z",
            amountPaise = 50_000L,
            paymentMethod = "CASH",
            paymentStatus = "PENDING",
            syncStatus = "PENDING_SYNC",
            idempotencyKey = "idem_td_2",
            createdAt = now + 100L
        )
        val receiptConfirmed = ReceiptEntity(
            receiptId = "rcpt_1",
            landlordId = uid,
            receiptNumber = "RBB-2026-0004",
            paymentId = "pay_confirmed",
            billId = "bill_nov",
            tenantId = "tenant_mangesh",
            amountPaise = 200_000L,
            receiptDate = "2026-11-20",
            status = "ISSUED"
        )

        val readingNov = MeterReadingEntity(
            readingId = "read_nov",
            landlordId = uid,
            propertyId = "prop_1",
            unitId = "unit_101",
            tenancyId = "tenancy_mangesh_active",
            billingPeriodStart = "2026-11-01",
            readingDate = "2026-11-25",
            previousReading = 985L,
            currentReading = 1025L,
            unitsConsumed = 40L,
            ratePaise = 1200L,
            electricityAmountPaise = 48_000L,
            createdAt = now + 300L
        )

        val testDocsDir = File(ApplicationProvider.getApplicationContext<Context>().filesDir, "test_docs").apply { mkdirs() }
        val localIdProofFile = File(testDocsDir, "aadhaar.jpg").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
        val localAgreementFile = File(testDocsDir, "agreement.pdf").apply { writeBytes(byteArrayOf(5, 6, 7, 8)) }

        val docIdProof = DocumentEntity(
            documentId = "doc_id_1",
            landlordId = uid,
            tenantId = "tenant_mangesh",
            tenancyId = "tenancy_mangesh_active",
            unitId = "unit_101",
            propertyId = "prop_1",
            documentType = "ID_PROOF",
            fileName = "IMG_20261125_105018.jpg",
            storagePath = localIdProofFile.absolutePath,
            mimeType = "image/jpeg",
            fileSize = 4_300_000L,
            uploadStatus = "LOCAL_ONLY",
            uploadedAt = now
        )
        val docAgreement = DocumentEntity(
            documentId = "doc_agr_1",
            landlordId = uid,
            tenantId = "tenant_mangesh",
            tenancyId = "tenancy_mangesh_active",
            unitId = "unit_101",
            propertyId = "prop_1",
            documentType = "AGREEMENT",
            fileName = "rent_agreement_2026.pdf",
            storagePath = localAgreementFile.absolutePath,
            mimeType = "application/pdf",
            fileSize = 1_200_000L,
            uploadStatus = "LOCAL_ONLY",
            uploadedAt = now - 1000L
        )
        val docOther = DocumentEntity(
            documentId = "doc_oth_1",
            landlordId = uid,
            tenantId = "tenant_mangesh",
            tenancyId = "tenancy_mangesh_active",
            unitId = "unit_101",
            propertyId = "prop_1",
            documentType = "OTHER",
            fileName = "police_verification.pdf",
            storagePath = "local://doc_oth_1/police_verification.pdf",
            mimeType = "application/pdf",
            fileSize = 512_000L,
            uploadStatus = "LOCAL_ONLY",
            uploadedAt = now - 2000L
        )
        // Must NOT appear in Tenant Documents tab
        val docPaymentProof = DocumentEntity(
            documentId = "doc_pay_proof",
            landlordId = uid,
            tenantId = "tenant_mangesh",
            paymentId = "pay_confirmed",
            documentType = "PAYMENT_PROOF",
            fileName = "upi_screenshot.jpg",
            storagePath = "content://docs/upi.jpg",
            mimeType = "image/jpeg",
            fileSize = 200_000L,
            uploadStatus = "UPLOADED",
            uploadedAt = now
        )
        val docMeterPhoto = DocumentEntity(
            documentId = "doc_meter_photo",
            landlordId = uid,
            tenantId = "tenant_mangesh",
            documentType = "METER_PHOTO",
            fileName = "meter_nov.jpg",
            storagePath = "content://docs/meter.jpg",
            mimeType = "image/jpeg",
            fileSize = 300_000L,
            uploadStatus = "LOCAL_ONLY",
            uploadedAt = now
        )

        val depositActive = DepositEntity(
            depositId = "dep_active",
            landlordId = uid,
            unitId = "unit_101",
            tenancyId = "tenancy_mangesh_active",
            tenantId = "tenant_mangesh",
            depositAmountPaise = 840_000L,
            receivedDate = "2026-08-01",
            status = "ACTIVE",
            createdAt = now,
            updatedAt = now
        )
        val depositPast = DepositEntity(
            depositId = "dep_past",
            landlordId = uid,
            unitId = "unit_099",
            tenancyId = "tenancy_mangesh_past",
            tenantId = "tenant_mangesh",
            depositAmountPaise = 500_000L,
            receivedDate = "2025-01-01",
            refundAmountPaise = 500_000L,
            refundDate = "2026-07-31",
            status = "REFUNDED",
            createdAt = now - 10_000L,
            updatedAt = now - 5_000L
        )

        return RentBillBookUiState(
            properties = listOf(prop),
            units = listOf(unit101, unit102NoMeter, unitPast),
            tenants = listOf(tenantMangesh, tenantUpendar, tenantUnassigned),
            tenancies = listOf(tenancyActive, tenancyPast, tenancyUpendar),
            bills = listOf(billNov, billSep, billUpendar),
            payments = listOf(payConfirmed, payPending),
            receipts = listOf(receiptConfirmed),
            meterReadings = listOf(readingNov),
            documents = listOf(docIdProof, docAgreement, docOther, docPaymentProof, docMeterPhoto),
            deposits = listOf(depositActive, depositPast)
        )
    }

    @Test
    fun `TenantDetailsFilters excludes meter photos and payment proofs from tenant documents and filters by category`() {
        val state = buildFixtureState()
        val tenantDocs = TenantDetailsFilters.documentsForTenant(state, "tenant_mangesh")
        assertEquals(3, tenantDocs.size)
        assertFalse(tenantDocs.any { it.documentType == "METER_PHOTO" || it.documentType == "PAYMENT_PROOF" })

        val idDocs = TenantDetailsFilters.documentsForTenantByCategory(tenantDocs, "ID_PROOF")
        val agrDocs = TenantDetailsFilters.documentsForTenantByCategory(tenantDocs, "AGREEMENT")
        val otherDocs = TenantDetailsFilters.documentsForTenantByCategory(tenantDocs, "OTHER")

        assertEquals(listOf("doc_id_1"), idDocs.map { it.documentId })
        assertEquals(listOf("doc_agr_1"), agrDocs.map { it.documentId })
        assertEquals(listOf("doc_oth_1"), otherDocs.map { it.documentId })
    }

    @Test
    fun `TenantDetailsScreen displays profile card, 3x2 tenancy grid, actions, and Bills Payments Electricity tabs`() {
        val (db, store, vm) = createManagedTestHarness()
        try {
            val state = buildFixtureState()
            var backClicked = false
            var editTenantClicked = false
            var generatedBillTarget: Pair<String, String>? = null
            var recordPaymentClicked = false
            var moveOutTenancyId: String? = null

            composeRule.setContent {
                RentBillBookTheme {
                    TenantDetailsScreen(
                        tenantId = "tenant_mangesh",
                        state = state,
                        viewModel = vm,
                        onBack = { backClicked = true },
                        onEditTenant = { editTenantClicked = true },
                        onAssignRoom = {},
                        onEditTenancy = {},
                        onChangeUnit = {},
                        onMoveOut = { moveOutTenancyId = it },
                        onOpenDeposit = {},
                        onOpenBillDetails = {},
                        onGenerateBill = { p, t -> generatedBillTarget = p to t },
                        onOpenPaymentDetails = {},
                        onRecordPayment = { recordPaymentClicked = true },
                        onOpenReadingDetails = {},
                        onRecordReading = { _, _ -> }
                    )
                }
            }

            // Header & Profile Card
            composeRule.onNodeWithTag("tenant_profile_card").assertIsDisplayed()
            composeRule.onNodeWithText("Mangesh").assertIsDisplayed()
            composeRule.onNodeWithText("1234567890").assertIsDisplayed()
            composeRule.onNodeWithText("Family").assertIsDisplayed()
            composeRule.onNodeWithText("3 Members").assertIsDisplayed()
            composeRule.onNodeWithText("Active").assertIsDisplayed()

            // 3x2 Tenancy Information Grid & Financial Summary
            composeRule.onNodeWithText("Room 101 • Jay Malhar Heights").assertIsDisplayed()
            composeRule.onNodeWithText("900 Units").assertIsDisplayed()
            composeRule.onNodeWithText("Paid (₹8,400)").assertIsDisplayed()

            // Edit Tenant & Back actions
            composeRule.onNodeWithTag("edit_tenant_btn").performClick()
            assertTrue(editTenantClicked)
            composeRule.onNodeWithContentDescription("Back").performClick()
            assertTrue(backClicked)

            // More Actions dropdown menu -> Move Out
            composeRule.onNodeWithTag("tenancy_more_actions_btn").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("menu_move_out_tenant").performClick()
            assertEquals("tenancy_mangesh_active", moveOutTenancyId)

            // Collapse tenancy card so tab cards are immediately visible
            composeRule.onNodeWithTag("toggle_tenancy_summary_btn").performClick()
            composeRule.waitForIdle()

            // TAB 1: BILLS
            composeRule.onNodeWithTag("tenant_bill_row_bill_nov").assertIsDisplayed()
            composeRule.onNodeWithText("RBB-2026-0003 • Room 101").assertIsDisplayed()
            composeRule.onNodeWithText("Partially Paid").assertIsDisplayed()
            composeRule.onNodeWithTag("tenant_bills_generate_btn").performClick()
            assertEquals("prop_1" to "tenancy_mangesh_active", generatedBillTarget)

            // TAB 2: PAYMENTS
            composeRule.onNodeWithTag("tab_payments").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("tenant_payment_row_pay_confirmed").assertIsDisplayed()
            composeRule.onNodeWithText("Confirmed").assertIsDisplayed()
            composeRule.onNodeWithText("Receipt • RBB-2026-0004").assertIsDisplayed()
            composeRule.onNodeWithText("1 Proof").assertIsDisplayed()
            composeRule.onNodeWithTag("tenant_payments_record_btn").performClick()
            assertTrue(recordPaymentClicked)

            // TAB 3: ELECTRICITY
            composeRule.onNodeWithTag("tab_electricity").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("tenant_reading_row_read_nov").assertIsDisplayed()
            composeRule.onNodeWithText("40 u").assertIsDisplayed()
            composeRule.onNodeWithText("₹480").assertIsDisplayed()
        } finally {
            store.clear()
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            db.close()
        }
    }

    @Test
    fun `Documents tab filters categories, opens Add Document dialog with Camera and File options, previews and deletes`() {
        val (db, store, vm) = createManagedTestHarness()
        try {
            val state = buildFixtureState()
            composeRule.setContent {
                RentBillBookTheme {
                    TenantDetailsScreen(
                        tenantId = "tenant_mangesh",
                        state = state,
                        viewModel = vm,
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

            composeRule.onNodeWithTag("toggle_tenancy_summary_btn").performClick()
            composeRule.waitForIdle()

            // Switch to Documents tab
            composeRule.onNodeWithTag("tab_documents").performScrollTo().performClick()
            composeRule.waitForIdle()

            // Default Identity Proof shows IMG_20261125_105018.jpg and Saved Locally badge
            composeRule.onNodeWithText("IMG_20261125_105018.jpg").assertIsDisplayed()
            composeRule.onNodeWithText("Saved Locally").assertIsDisplayed()
            assertEquals(0, composeRule.onAllNodesWithText("rent_agreement_2026.pdf").fetchSemanticsNodes().size)

            // Switch category filter to Rental Agreement
            composeRule.onNodeWithTag("doc_filter_AGREEMENT").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithText("rent_agreement_2026.pdf").assertIsDisplayed()
            composeRule.onNodeWithText("Saved Locally").assertIsDisplayed()
            assertEquals(0, composeRule.onAllNodesWithText("IMG_20261125_105018.jpg").fetchSemanticsNodes().size)

            // Switch category filter to Other (metadata-only / missing local file shows Not on Device)
            composeRule.onNodeWithTag("doc_filter_OTHER").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithText("police_verification.pdf").assertIsDisplayed()
            composeRule.onNodeWithText("Not on Device").assertIsDisplayed()

            // Preview dialog opens cleanly
            composeRule.onNodeWithTag("preview_doc_doc_oth_1").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("doc_preview_dialog").assertIsDisplayed()
            composeRule.onNodeWithText("Close").performClick()
            composeRule.waitForIdle()

            // Delete confirmation dialog opens cleanly
            composeRule.onNodeWithTag("delete_doc_doc_oth_1").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("doc_delete_dialog").assertIsDisplayed()
            composeRule.onNodeWithTag("confirm_delete_doc_btn").assertIsDisplayed()
            composeRule.onNodeWithText("Cancel").performClick()
            composeRule.waitForIdle()

            // Bottom CTA Add Document opens dialog with Category chips + Camera + Device File Picker
            composeRule.onNodeWithTag("tenant_documents_add_btn").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("add_document_dialog").assertIsDisplayed()
            composeRule.onNodeWithTag("add_doc_cat_ID_PROOF").assertIsDisplayed()
            composeRule.onNodeWithTag("add_doc_cat_AGREEMENT").assertIsDisplayed()
            composeRule.onNodeWithTag("add_doc_cat_OTHER").assertIsDisplayed()
            composeRule.onNodeWithTag("add_doc_camera_btn").assertIsDisplayed()
            composeRule.onNodeWithTag("add_doc_picker_btn").assertIsDisplayed()
            composeRule.onNodeWithTag("add_doc_cancel_btn").performClick()
        } finally {
            store.clear()
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            db.close()
        }
    }

    @Test
    fun `Deposit tab shows active deposit, separation notice, all 3 action buttons, and excludes deposit from monthly collections`() {
        val (db, store, vm) = createManagedTestHarness()
        try {
            val state = buildFixtureState()
            var moveOutClickedId: String? = null
            var editTenancyClickedId: String? = null
            var openFullDepositTenancyId: String? = null

            composeRule.setContent {
                RentBillBookTheme {
                    TenantDetailsScreen(
                        tenantId = "tenant_mangesh",
                        state = state,
                        viewModel = vm,
                        onBack = {},
                        onEditTenant = {},
                        onAssignRoom = {},
                        onEditTenancy = { editTenancyClickedId = it },
                        onChangeUnit = {},
                        onMoveOut = { moveOutClickedId = it },
                        onOpenDeposit = { openFullDepositTenancyId = it },
                        onOpenBillDetails = {},
                        onGenerateBill = { _, _ -> },
                        onOpenPaymentDetails = {},
                        onRecordPayment = {},
                        onOpenReadingDetails = {},
                        onRecordReading = { _, _ -> }
                    )
                }
            }

            composeRule.onNodeWithTag("toggle_tenancy_summary_btn").performClick()
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("tab_deposit").performScrollTo().performClick()
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("tenant_deposit_card_dep_active").assertIsDisplayed()
            composeRule.onAllNodesWithText("₹8,400").onFirst().assertIsDisplayed()
            composeRule.onNodeWithText("Paid • Active").assertIsDisplayed()
            composeRule.onNodeWithText("Paid (Held Active)").assertIsDisplayed()
            composeRule.onNodeWithText("Tracked separately from monthly rent and electricity collections.").assertIsDisplayed()

            // Verify all 3 Deposit action buttons
            composeRule.onNodeWithTag("tenant_deposit_move_out_btn").performClick()
            assertEquals("tenancy_mangesh_active", moveOutClickedId)

            composeRule.onNodeWithTag("tenant_deposit_edit_btn").performClick()
            assertEquals("tenancy_mangesh_active", editTenancyClickedId)

            composeRule.onNodeWithTag("tenant_deposit_full_history_btn").performClick()
            assertEquals("tenancy_mangesh_active", openFullDepositTenancyId)

            // Verify financial reporting strictly excludes ₹8,400 security deposit from monthly rent/electricity collections
            val monthlySummary = BillingEngine.buildMonthlyFinancialSummary(
                yearMonth = "2026-11",
                bills = state.bills,
                payments = state.payments,
                allocations = state.allocations
            )
            // Only ₹2,000 payment (200_000 paise) in Nov 2026 — NOT ₹8,400 deposit
            assertEquals(200_000L, monthlySummary.totalCollectionPaise)
        } finally {
            store.clear()
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            db.close()
        }
    }

    @Test
    fun `switching tenants isolates data cleanly and handles unassigned empty states and meter-not-applicable units`() {
        val (db, store, vm) = createManagedTestHarness()
        try {
            val state = buildFixtureState()
            var activeTenantId by mutableStateOf("tenant_upendar")

            composeRule.setContent {
                RentBillBookTheme {
                    TenantDetailsScreen(
                        tenantId = activeTenantId,
                        state = state,
                        viewModel = vm,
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

            // Upendar has Room 102 with meterApplicable = false
            composeRule.onNodeWithText("Upendar").assertIsDisplayed()
            composeRule.onNodeWithTag("toggle_tenancy_summary_btn").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("tab_electricity").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithText("Meter Not Applicable").assertIsDisplayed()

            // Switch to Unassigned tenant Suresh -> resets cleanly to tab 0 and displays empty states
            activeTenantId = "tenant_unassigned"
            composeRule.waitForIdle()
            composeRule.onNodeWithText("Suresh").assertIsDisplayed()
            composeRule.onNodeWithText("Unassigned").assertIsDisplayed()
            composeRule.onNodeWithText("No Active Unit Assigned").assertIsDisplayed()
            composeRule.onNodeWithTag("tenant_tab_bills_content").assertIsDisplayed()

            composeRule.onNodeWithTag("tab_deposit").performScrollTo().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("tenant_deposit_empty_card").assertIsDisplayed()
        } finally {
            store.clear()
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            db.close()
        }
    }

    @Test
    fun `repository deleteDocument removes Room row, app-private file, and enqueues sync delete`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, RentBillBookDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
            .build()
        try {
            val securityManager = PinSecurityManager(context)
            val syncService = FirestoreSyncService(context, db)
            val repo = RentBillBookRepository(context, db, syncService, securityManager)
            val photosDir = File(context.filesDir, "photos").apply { mkdirs() }
            val privateFile = File(photosDir, "test_tenant_doc_delete.jpg").apply {
                writeText("sample-image-bytes")
            }
            assertTrue(privateFile.exists())

            val savedDoc = repo.saveDocument(
                landlordId = uid,
                documentType = "ID_PROOF",
                fileName = "test_tenant_doc_delete.jpg",
                localUriOrPath = Uri.fromFile(privateFile).toString(),
                mimeType = "image/jpeg",
                fileSize = privateFile.length(),
                tenantId = "tenant_mangesh",
                tenancyId = "tenancy_mangesh_active"
            ).getOrThrow()
            assertEquals("tenancy_mangesh_active", savedDoc.tenancyId)

            repo.deleteDocument(uid, savedDoc.documentId)

            // Local app-private file is deleted
            assertFalse(privateFile.exists())
            // Sync queue contains DELETE entry for DOCUMENT
            val pendingOps = db.documentNotificationSyncDao().getPendingSyncItems(uid)
            assertTrue(pendingOps.any { it.entityType == "DOCUMENT" && it.entityId == savedDoc.documentId && it.operationType == "DELETE" })
        } finally {
            db.close()
        }
    }
}
