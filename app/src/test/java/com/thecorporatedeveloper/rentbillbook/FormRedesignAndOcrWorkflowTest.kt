package com.thecorporatedeveloper.rentbillbook

import android.content.Context
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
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
import com.thecorporatedeveloper.rentbillbook.core.common.MeterOcrExtractor
import com.thecorporatedeveloper.rentbillbook.core.common.MeterOcrResult
import com.thecorporatedeveloper.rentbillbook.core.database.DocumentEntity
import com.thecorporatedeveloper.rentbillbook.core.database.MeterReadingEntity
import com.thecorporatedeveloper.rentbillbook.core.database.PropertyEntity
import com.thecorporatedeveloper.rentbillbook.core.database.RentBillBookDatabase
import com.thecorporatedeveloper.rentbillbook.core.database.TenancyEntity
import com.thecorporatedeveloper.rentbillbook.core.database.TenantEntity
import com.thecorporatedeveloper.rentbillbook.core.database.UnitEntity
import com.thecorporatedeveloper.rentbillbook.core.firebase.FirestoreSyncService
import com.thecorporatedeveloper.rentbillbook.core.pdf.PdfExportService
import com.thecorporatedeveloper.rentbillbook.core.reminder.MonthlyReminderScheduler
import com.thecorporatedeveloper.rentbillbook.core.security.PinSecurityManager
import com.thecorporatedeveloper.rentbillbook.data.repository.RentBillBookRepository
import com.thecorporatedeveloper.rentbillbook.feature.billing.GenerateIndividualBillScreen
import com.thecorporatedeveloper.rentbillbook.feature.electricity.MeterReadingDetailsScreen
import com.thecorporatedeveloper.rentbillbook.feature.electricity.RecordReadingScreen
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookUiState
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookViewModel
import com.thecorporatedeveloper.rentbillbook.feature.payments.RecordPaymentScreen
import com.thecorporatedeveloper.rentbillbook.feature.tenants.AddEditTenancyScreen
import com.thecorporatedeveloper.rentbillbook.feature.tenants.AddEditTenantScreen
import com.thecorporatedeveloper.rentbillbook.ui.theme.RentBillBookTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
class FormRedesignAndOcrWorkflowTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val landlordId = "landlord_workflow_test"
    private val now = 1_760_000_000_000L

    private lateinit var context: Context
    private lateinit var db: RentBillBookDatabase
    private lateinit var store: ViewModelStore
    private lateinit var securityManager: PinSecurityManager
    private lateinit var repository: RentBillBookRepository
    private lateinit var pdfService: PdfExportService
    private lateinit var viewModel: RentBillBookViewModel

    @Before
    fun setUp() {
        MonthlyReminderScheduler.testWorkEnqueueHook = { _, _, _ -> }
        MeterOcrExtractor.testExtractorOverride = null
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, RentBillBookDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
            .build()
        securityManager = PinSecurityManager(context)
        val syncService = FirestoreSyncService(context, db)
        repository = RentBillBookRepository(context, db, syncService, securityManager)
        pdfService = PdfExportService(context)
        store = ViewModelStore()
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return RentBillBookViewModel(
                    landlordId = landlordId,
                    landlordDisplayName = "Landlord Test",
                    landlordEmail = "landlord@rentbillbook.app",
                    repository = repository,
                    securityManager = securityManager,
                    pdfService = pdfService
                ) as T
            }
        }
        viewModel = ViewModelProvider(store, factory)[RentBillBookViewModel::class.java]
    }

    @After
    fun tearDown() {
        MonthlyReminderScheduler.testWorkEnqueueHook = null
        MeterOcrExtractor.testExtractorOverride = null
        composeRule.runOnUiThread {
            store.clear()
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            db.close()
        }
    }

    // -------------------------------------------------------------------------
    // 1. OCR TEXT PARSER & RECORD READING WORKFLOW (+ LINKED METER PHOTO)
    // -------------------------------------------------------------------------

    @Test
    fun `MeterOcrExtractor parses electric meter digits, ignores ratings and dates, and ranks candidates above previousReading`() {
        val rawMeterText = """
            L&T SINGLE PHASE METER
            240V 50Hz 10-60A
            Date: 27/11/2026
            CUM kWh: 01278.4
            SR NO 984512
        """.trimIndent()

        val parsed = MeterOcrExtractor.parseMeterReadingFromText(
            rawText = rawMeterText,
            previousReading = 1230L
        )
        assertEquals(1278L, parsed.suggestedReading)
        assertTrue(parsed.candidates.contains(1278L))
        assertFalse(parsed.candidates.contains(240L))
        assertFalse(parsed.candidates.contains(50L))

        val empty = MeterOcrExtractor.parseMeterReadingFromText("   ", previousReading = 100L)
        assertNull(empty.suggestedReading)
        assertTrue(empty.candidates.isEmpty())

        // Override hook works deterministically for JVM tests
        MeterOcrExtractor.testExtractorOverride = { _, _, prev ->
            MeterOcrResult(
                suggestedReading = (prev ?: 1000L) + 45L,
                rawText = "CUM kWh ${(prev ?: 1000L) + 45L}",
                candidates = listOf((prev ?: 1000L) + 45L, (prev ?: 1000L) + 50L)
            )
        }
        val hooked = runBlocking {
            MeterOcrExtractor.extractFromUri(context, Uri.parse("file:///tmp/meter.jpg"), 1200L).getOrThrow()
        }
        assertEquals(1245L, hooked.suggestedReading)
    }

    @Test
    fun `RecordReadingScreen renders redesigned header and OCR options, enforces previous reading validation, and persists linked METER_PHOTO document`() {
        val prop = runBlocking {
            repository.saveProperty(landlordId, null, "Jay Malhar Heights", "Pune", "Residential Building", 2, 1, null, null).getOrThrow()
        }
        val unit = runBlocking {
            repository.saveUnit(landlordId, null, prop.propertyId, "Room 101", "ROOM", "1st", 500_000L, 1200L, true, null, null).getOrThrow()
        }
        val tenant = runBlocking {
            repository.saveTenant(landlordId, null, "Mangesh Patil", "9823011223", "FAMILY", 3, null, null).getOrThrow()
        }
        val tenancy = runBlocking {
            repository.createTenancy(
                landlordId = landlordId,
                propertyId = prop.propertyId,
                unitId = unit.unitId,
                tenantId = tenant.tenantId,
                moveInDate = "2026-07-15",
                monthlyRentPaise = 500_000L,
                electricityRatePaise = 1200L,
                initialMeterReading = 1230L,
                depositAmountPaise = 0L,
                depositReceivedDate = null,
                notes = null,
                depositStatus = "UNPAID"
            ).getOrThrow()
        }

        val state = RentBillBookUiState(
            properties = listOf(prop),
            units = listOf(unit.copy(occupancyStatus = "OCCUPIED")),
            tenants = listOf(tenant),
            tenancies = listOf(tenancy)
        )

        var savedCallbackCount = 0
        composeRule.setContent {
            RentBillBookTheme {
                RecordReadingScreen(
                    preselectedPropertyId = prop.propertyId,
                    preselectedUnitId = unit.unitId,
                    state = state,
                    viewModel = viewModel,
                    onBack = {},
                    onSaved = { savedCallbackCount++ }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("record_reading_hero_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("record_reading_period_selector").assertIsDisplayed()
        composeRule.onNodeWithTag("ocr_capture_meter_btn").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("manual_reading_mode_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("attach_meter_photo_btn").performScrollTo().assertIsDisplayed()

        // Entering a reading lower than previousReading (1230) must show validation error and not save
        composeRule.onNodeWithTag("current_meter_reading_input").performScrollTo().performTextInput("1200")
        composeRule.onNodeWithTag("save_reading_btn").performClick()
        composeRule.waitForIdle()
        assertEquals(0, savedCallbackCount)
        assertTrue(
            composeRule.onAllNodesWithText("cannot be less than previous reading", substring = true, ignoreCase = true)
                .fetchSemanticsNodes().isNotEmpty()
        )

        // Entering valid reading 1275 calculates 45 units * ₹12 = ₹540
        composeRule.onNodeWithTag("current_meter_reading_input").performTextClearance()
        composeRule.onNodeWithTag("current_meter_reading_input").performTextInput("1275")
        composeRule.waitForIdle()
        assertTrue(
            composeRule.onAllNodesWithText("45 Units", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        )

        // Verify ViewModel recordMeterReadingForPeriodWithPhoto saves METER_PHOTO DocumentEntity & links photoDocumentId
        var savedReading: MeterReadingEntity? = null
        var readingErr: Throwable? = null
        composeRule.runOnUiThread {
            viewModel.recordMeterReadingForPeriodWithPhoto(
                propertyId = prop.propertyId,
                unitId = unit.unitId,
                tenancyId = tenancy.tenancyId,
                periodStart = "2026-07-15",
                periodEnd = "2026-08-14",
                currentReading = 1275L,
                readingDate = "2026-08-15",
                allowMeterReset = false,
                photoUriString = "file:///storage/emulated/0/meter_101.jpg",
                photoFileName = "meter_101.jpg",
                photoMimeType = "image/jpeg",
                photoFileSize = 18_432L
            ) { res ->
                res.onSuccess { savedReading = it }
                    .onFailure { readingErr = it }
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            savedReading != null || readingErr != null
        }
        readingErr?.let { throw it }

        assertNotNull(savedReading)
        assertNotNull(savedReading?.photoDocumentId)
        val allDocs = runBlocking { db.documentNotificationSyncDao().getDocuments(landlordId) }
        val meterDoc = allDocs.firstOrNull { it.documentId == savedReading?.photoDocumentId }
        assertNotNull(meterDoc)
        assertEquals("METER_PHOTO", meterDoc?.documentType)
        assertEquals("meter_101.jpg", meterDoc?.fileName)
    }

    @Test
    fun `MeterReadingDetailsScreen displays linked meter photo preview card when photoDocumentId exists`() {
        val doc = DocumentEntity(
            documentId = "doc_meter_1",
            landlordId = landlordId,
            propertyId = "prop_1",
            unitId = "unit_1",
            tenancyId = "tcy_1",
            documentType = "METER_PHOTO",
            fileName = "meter_capture_nov.jpg",
            storagePath = "file:///tmp/meter_capture_nov.jpg",
            mimeType = "image/jpeg",
            fileSize = 42_000L,
            uploadedAt = now
        )
        val reading = MeterReadingEntity(
            readingId = "read_1",
            landlordId = landlordId,
            propertyId = "prop_1",
            unitId = "unit_1",
            tenancyId = "tcy_1",
            billingPeriodStart = "2026-10-15",
            billingPeriodEnd = "2026-11-14",
            previousReading = 1230L,
            currentReading = 1275L,
            unitsConsumed = 45L,
            ratePaise = 1200L,
            electricityAmountPaise = 54_000L,
            readingDate = "2026-11-15",
            photoDocumentId = doc.documentId,
            createdAt = now
        )
        val state = RentBillBookUiState(
            meterReadings = listOf(reading),
            documents = listOf(doc)
        )
        composeRule.setContent {
            RentBillBookTheme {
                MeterReadingDetailsScreen(
                    readingId = reading.readingId,
                    state = state,
                    viewModel = viewModel,
                    onBack = {},
                    onOpenBill = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reading_attached_photo_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("meter_capture_nov.jpg", substring = true).assertIsDisplayed()
    }

    // -------------------------------------------------------------------------
    // 2. GENERATE BILL (INDIVIDUAL & ALL BILLS 2-TAB SCREEN)
    // -------------------------------------------------------------------------

    @Test
    fun `GenerateIndividualBillScreen renders unified 2-tab header and enforces move-in periods and tab switching`() {
        val prop = PropertyEntity(
            propertyId = "prop_1",
            landlordId = landlordId,
            propertyName = "Jay Malhar Heights",
            address = "Pune",
            propertyType = "Residential Building",
            totalUnits = 2,
            floorCount = 1,
            createdAt = now,
            updatedAt = now
        )
        val unit1 = UnitEntity(
            unitId = "unit_1",
            landlordId = landlordId,
            propertyId = "prop_1",
            unitName = "Room 101",
            unitType = "ROOM",
            floor = "1st",
            monthlyRentPaise = 500_000L,
            electricityRatePaise = 1200L,
            meterApplicable = true,
            occupancyStatus = "OCCUPIED",
            createdAt = now,
            updatedAt = now
        )
        val tenant1 = TenantEntity(
            tenantId = "ten_1",
            landlordId = landlordId,
            fullName = "Mangesh Patil",
            mobileNumber = "9823011223",
            tenantType = "FAMILY",
            memberCount = 2,
            createdAt = now,
            updatedAt = now
        )
        val tenancy1 = TenancyEntity(
            tenancyId = "tcy_1",
            landlordId = landlordId,
            propertyId = "prop_1",
            unitId = "unit_1",
            tenantId = "ten_1",
            moveInDate = "2026-09-15",
            monthlyRentPaise = 500_000L,
            electricityRatePaise = 1200L,
            initialMeterReading = 1000L,
            depositAmountPaise = 0L,
            tenancyStatus = "ACTIVE",
            createdAt = now,
            updatedAt = now
        )
        val reading1 = MeterReadingEntity(
            readingId = "read_p1",
            landlordId = landlordId,
            propertyId = "prop_1",
            unitId = "unit_1",
            tenancyId = "tcy_1",
            billingPeriodStart = "2026-09-15",
            billingPeriodEnd = "2026-10-14",
            previousReading = 1000L,
            currentReading = 1050L,
            unitsConsumed = 50L,
            ratePaise = 1200L,
            electricityAmountPaise = 60_000L,
            readingDate = "2026-10-15",
            createdAt = now
        )
        val state = RentBillBookUiState(
            properties = listOf(prop),
            units = listOf(unit1),
            tenants = listOf(tenant1),
            tenancies = listOf(tenancy1),
            meterReadings = listOf(reading1)
        )

        var switchedToAllBills = false
        composeRule.setContent {
            RentBillBookTheme {
                GenerateIndividualBillScreen(
                    initialPropertyId = prop.propertyId,
                    initialTenancyId = tenancy1.tenancyId,
                    state = state,
                    viewModel = viewModel,
                    onBack = {},
                    onSwitchToBulk = { switchedToAllBills = true },
                    onGenerated = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("generate_bill_hero_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("tab_individual_bill").assertIsDisplayed()
        composeRule.onNodeWithTag("tab_all_bills").assertIsDisplayed()
        composeRule.onNodeWithTag("bill_period_selector").assertIsDisplayed()
        composeRule.onNodeWithTag("confirm_generate_individual_bill_btn").assertIsDisplayed()

        // Tap All Bills tab
        composeRule.onNodeWithTag("tab_all_bills").performClick()
        composeRule.waitForIdle()
        assertTrue(switchedToAllBills)
    }

    // -------------------------------------------------------------------------
    // 3. RECORD PAYMENT (+ STAGED ATTACHMENTS & OVERPAYMENT REJECTION)
    // -------------------------------------------------------------------------

    @Test
    fun `RecordPaymentScreen rejects overpayment and recordPaymentWithAttachments persists PAYMENT_PROOF documents linked to paymentId`() {
        val prop = runBlocking {
            repository.saveProperty(landlordId, null, "Jay Malhar Heights", "Pune", "Residential Building", 2, 1, null, null).getOrThrow()
        }
        val unit = runBlocking {
            repository.saveUnit(landlordId, null, prop.propertyId, "Room 101", "ROOM", "1st", 500_000L, 1200L, false, null, null).getOrThrow()
        }
        val tenant = runBlocking {
            repository.saveTenant(landlordId, null, "Mangesh Patil", "9823011223", "FAMILY", 2, null, null).getOrThrow()
        }
        val tenancy = runBlocking {
            repository.createTenancy(
                landlordId = landlordId,
                propertyId = prop.propertyId,
                unitId = unit.unitId,
                tenantId = tenant.tenantId,
                moveInDate = "2026-09-15",
                monthlyRentPaise = 500_000L,
                electricityRatePaise = 1200L,
                initialMeterReading = 100L,
                depositAmountPaise = 0L,
                depositReceivedDate = null,
                notes = null,
                depositStatus = "UNPAID"
            ).getOrThrow()
        }
        val bill = runBlocking {
            repository.generateIndividualBillForPeriod(
                landlordId = landlordId,
                tenancyId = tenancy.tenancyId,
                periodStart = "2026-09-15",
                periodEnd = "2026-10-14"
            ).getOrThrow()
        }

        val state = RentBillBookUiState(
            properties = listOf(prop),
            units = listOf(unit),
            tenants = listOf(tenant),
            tenancies = listOf(tenancy),
            bills = listOf(bill)
        )

        var recordedPaymentId: String? = null
        composeRule.setContent {
            RentBillBookTheme {
                RecordPaymentScreen(
                    preselectedBillId = bill.billId,
                    preselectedTenantId = tenant.tenantId,
                    state = state,
                    viewModel = viewModel,
                    onBack = {},
                    onSavedOpenReceipt = { recordedPaymentId = it }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("record_payment_hero_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("payment_attachments_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("payment_capture_photo_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("payment_pick_file_btn").assertIsDisplayed()

        // Overpayment (e.g. ₹6,000 on a ₹5,000 bill) must be rejected
        composeRule.onNodeWithTag("payment_amount_input").performScrollTo().performTextClearance()
        composeRule.onNodeWithTag("payment_amount_input").performTextInput("6000")
        composeRule.onNodeWithTag("save_payment_btn").performClick()
        composeRule.waitForIdle()
        assertNull(recordedPaymentId)
        assertTrue(
            composeRule.onAllNodesWithText("Overpayment is not allowed", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        )

        // Test partial payment with staged attachment via ViewModel
        var paymentDoneId: String? = null
        var paymentError: Throwable? = null
        composeRule.runOnUiThread {
            viewModel.recordPaymentWithAttachments(
                billId = bill.billId,
                amountPaise = 200_000L,
                paymentMethod = "UPI",
                paymentDate = "2026-10-16",
                transactionReference = "UPI123456",
                notes = "Partial UPI",
                attachments = listOf(
                    RentBillBookViewModel.StagedAttachment(
                        uriString = "file:///storage/emulated/0/upi_receipt.jpg",
                        fileName = "upi_receipt.jpg",
                        mimeType = "image/jpeg",
                        fileSize = 24_500L
                    )
                )
            ) { res ->
                res.onSuccess { (p, _) -> paymentDoneId = p.paymentId }
                    .onFailure { paymentError = it }
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            paymentDoneId != null || paymentError != null
        }
        paymentError?.let { throw it }

        assertNotNull(paymentDoneId)
        val updatedBill = runBlocking { db.billingPaymentDao().getBill(landlordId, bill.billId) }
        assertEquals("PARTIALLY_PAID", updatedBill?.status)
        assertEquals(200_000L, updatedBill?.totalPaidPaise)
        assertEquals(300_000L, updatedBill?.remainingAmountPaise)

        val paymentDocs = runBlocking { db.documentNotificationSyncDao().getDocuments(landlordId) }
            .filter { it.paymentId == paymentDoneId }
        assertEquals(1, paymentDocs.size)
        assertEquals("PAYMENT_PROOF", paymentDocs[0].documentType)
        assertEquals("upi_receipt.jpg", paymentDocs[0].fileName)
        assertEquals(bill.billId, paymentDocs[0].billId)
    }

    // -------------------------------------------------------------------------
    // 4. ADD TENANT (CAMERA/GALLERY + DUPLICATE NORMALIZED MOBILE REJECTION)
    // -------------------------------------------------------------------------

    @Test
    fun `AddEditTenantScreen and repository prevent duplicate normalized mobile numbers while allowing editing existing tenant`() {
        val existingTenant = runBlocking {
            repository.saveTenant(
                landlordId = landlordId,
                tenantId = null,
                fullName = "Prashant Patil",
                mobileNumber = "+91 98230 45123",
                tenantType = "FAMILY",
                memberCount = 3,
                profilePhotoPath = null,
                notes = null
            ).getOrThrow()
        }

        // Duplicate mobile with different formatting ("98230-45123") must fail
        val dupRes = runBlocking {
            repository.saveTenant(
                landlordId = landlordId,
                tenantId = null,
                fullName = "Another Person",
                mobileNumber = "98230-45123",
                tenantType = "INDIVIDUAL",
                memberCount = 1,
                profilePhotoPath = null,
                notes = null
            )
        }
        assertTrue(dupRes.isFailure)
        assertTrue(dupRes.exceptionOrNull()?.message?.contains("already registered") == true)

        // Updating the same tenant with their own mobile number must succeed
        val selfUpdate = runBlocking {
            repository.saveTenant(
                landlordId = landlordId,
                tenantId = existingTenant.tenantId,
                fullName = "Prashant S. Patil",
                mobileNumber = "9823045123",
                tenantType = "FAMILY",
                memberCount = 4,
                profilePhotoPath = null,
                notes = "Updated"
            )
        }
        assertTrue(selfUpdate.isSuccess)

        // Verify AddEditTenantScreen UI elements and duplicate mobile error feedback
        val state = RentBillBookUiState(tenants = listOf(existingTenant))
        composeRule.setContent {
            RentBillBookTheme {
                AddEditTenantScreen(
                    tenantId = null,
                    state = state,
                    viewModel = viewModel,
                    onBack = {},
                    onSaved = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("add_tenant_hero_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("capture_tenant_photo_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("pick_tenant_photo_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("tenant_name_input").performScrollTo().performTextInput("Rohan Duplicate")
        composeRule.onNodeWithTag("tenant_mobile_input").performScrollTo().performTextInput("9823045123")
        composeRule.onNodeWithTag("save_tenant_btn").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithText("already registered", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    // -------------------------------------------------------------------------
    // 5. CREATE TENANCY (+ QUICK ADD TENANT OVERLAY & DEPOSIT PAID/UNPAID)
    // -------------------------------------------------------------------------

    @Test
    fun `AddEditTenancyScreen renders hero banner, opens QuickAddTenantOverlay without hang, and toggles Paid and Unpaid deposit fields`() {
        val prop = runBlocking {
            repository.saveProperty(landlordId, null, "Jay Malhar Heights", "Pune", "Residential Building", 2, 1, null, null).getOrThrow()
        }
        val unit = runBlocking {
            repository.saveUnit(landlordId, null, prop.propertyId, "Room 102", "ROOM", "1st", 550_000L, 1200L, true, null, null).getOrThrow()
        }
        val state = RentBillBookUiState(
            properties = listOf(prop),
            units = listOf(unit)
        )

        var createdTenantId: String? = null
        composeRule.setContent {
            RentBillBookTheme {
                AddEditTenancyScreen(
                    preselectedTenantId = null,
                    preselectedUnitId = unit.unitId,
                    preselectedPropertyId = prop.propertyId,
                    state = state,
                    viewModel = viewModel,
                    onBack = {},
                    onSaved = { createdTenantId = it }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("create_tenancy_hero_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("tenancy_select_tenant_card").assertIsDisplayed()
        composeRule.onNodeWithTag("tenancy_select_unit_card").assertIsDisplayed()

        // Open Quick Add Tenant overlay first (while at top of screen), create a tenant, and verify overlay closes cleanly
        composeRule.onNodeWithTag("quick_add_tenant_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("quick_add_tenant_overlay").assertIsDisplayed()
        composeRule.onNodeWithTag("quick_tenant_name_input").performTextInput("Upendar Rao")
        composeRule.onNodeWithTag("quick_tenant_mobile_input").performTextInput("9765432109")
        composeRule.onNodeWithTag("quick_tenant_save_btn").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            runBlocking { db.tenantTenancyDao().getTenants(landlordId).size == 1 }
        }

        // Scroll to deposit status toggle and verify Paid/Unpaid conditional fields
        composeRule.onNodeWithTag("deposit_status_paid_btn").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("deposit_status_unpaid_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("deposit_status_paid_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tenancy_deposit_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("tenancy_deposit_date_input").performScrollTo().assertIsDisplayed()

        val savedTenants = runBlocking { db.tenantTenancyDao().getTenants(landlordId) }
        assertEquals(1, savedTenants.size)
        assertEquals("Upendar Rao", savedTenants[0].fullName)
        assertNull(createdTenantId)
    }
}
