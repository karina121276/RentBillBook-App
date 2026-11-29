package com.thecorporatedeveloper.rentbillbook

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Looper
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.thecorporatedeveloper.rentbillbook.core.common.OcrConfidence
import com.thecorporatedeveloper.rentbillbook.core.common.PaymentDuplicateDetector
import com.thecorporatedeveloper.rentbillbook.core.common.PaymentOcrResult
import com.thecorporatedeveloper.rentbillbook.core.common.PaymentScreenshotOcrExtractor
import com.thecorporatedeveloper.rentbillbook.core.common.SharedPaymentImage
import com.thecorporatedeveloper.rentbillbook.core.common.SharedPaymentIntake
import com.thecorporatedeveloper.rentbillbook.core.common.SharedPaymentIntentHandler
import com.thecorporatedeveloper.rentbillbook.core.database.BillEntity
import com.thecorporatedeveloper.rentbillbook.core.database.DepositEntity
import com.thecorporatedeveloper.rentbillbook.core.database.DocumentEntity
import com.thecorporatedeveloper.rentbillbook.core.database.LandlordEntity
import com.thecorporatedeveloper.rentbillbook.core.database.MeterReadingEntity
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
import com.thecorporatedeveloper.rentbillbook.domain.usecase.BillingEngine
import com.thecorporatedeveloper.rentbillbook.feature.billing.BillPdfPreviewScreen
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookUiState
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookViewModel
import com.thecorporatedeveloper.rentbillbook.feature.payments.PaymentReceiptScreen
import com.thecorporatedeveloper.rentbillbook.feature.payments.RecordPaymentScreen
import com.thecorporatedeveloper.rentbillbook.feature.tenants.TenantDetailsScreen
import com.thecorporatedeveloper.rentbillbook.ui.theme.RentBillBookTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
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
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class AllFourUpdatesVerificationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val uid = "landlord_verify_4"
    private val now = 1_764_300_000_000L

    @Before
    fun setUp() {
        runCatching {
            val field = androidx.core.content.FileProvider::class.java.getDeclaredField("sCache")
            field.isAccessible = true
            (field.get(null) as? MutableMap<*, *>)?.clear()
        }
    }

    @After
    fun tearDown() {
        PaymentScreenshotOcrExtractor.testExtractorOverride = null
    }

    private fun createHarness(): Triple<RentBillBookDatabase, ViewModelStore, RentBillBookViewModel> {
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
                    landlordDisplayName = "Raj Landlord",
                    landlordEmail = "raj@rentbillbook.app",
                    repository = repository,
                    securityManager = securityManager,
                    pdfService = pdfService
                ) as T
            }
        }
        val vm = ViewModelProvider(store, factory)[RentBillBookViewModel::class.java]
        return Triple(db, store, vm)
    }

    // =========================================================================
    // PART 1: BILL PDF & PAYMENT RECEIPT NAMING LOGIC
    // =========================================================================

    @Test
    fun part1_billPdfNaming_usesActualBillingPeriodAndUnitType_notCreationDate() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pdfService = PdfExportService(context)
        pdfService.clearCachedExports()

        val landlord = LandlordEntity(
            landlordId = uid,
            fullName = "Raj Landlord",
            email = "raj@rentbillbook.app",
            createdAt = now,
            updatedAt = now
        )
        val prop = PropertyEntity(
            propertyId = "p1",
            landlordId = uid,
            propertyName = "Jay Malhar Heights",
            propertyType = "Residential Building",
            address = "Pune",
            totalUnits = 4,
            createdAt = now,
            updatedAt = now
        )
        val room101 = UnitEntity(
            unitId = "u101",
            landlordId = uid,
            propertyId = "p1",
            unitName = "Room 101",
            unitType = "ROOM",
            floor = "1st",
            monthlyRentPaise = 420_000L,
            electricityRatePaise = 1200L,
            meterApplicable = true,
            occupancyStatus = "OCCUPIED",
            createdAt = now,
            updatedAt = now
        )
        val room104 = room101.copy(
            unitId = "u104",
            unitName = "Room 104"
        )
        val shop1 = UnitEntity(
            unitId = "us1",
            landlordId = uid,
            propertyId = "p1",
            unitName = "Shop 1",
            unitType = "SHOP",
            floor = "Ground",
            monthlyRentPaise = 800_000L,
            electricityRatePaise = 0L,
            meterApplicable = false,
            occupancyStatus = "OCCUPIED",
            createdAt = now,
            updatedAt = now
        )
        val tenant = TenantEntity(
            tenantId = "t1",
            landlordId = uid,
            fullName = "Mangesh",
            mobileNumber = "9876543210",
            tenantType = "FAMILY",
            memberCount = 3,
            createdAt = now,
            updatedAt = now
        )
        val allUnits = listOf(room101, room104, shop1)
        val allProps = listOf(prop)

        // Scenario 1 & 6: Room 101 billing period 1 Aug - 1 Sep 2026 (generated in Nov 2026) -> Bill_Room-101_Sep-2026.pdf
        val sepRoom101Bill = BillEntity(
            billId = "b_sep_101",
            landlordId = uid,
            propertyId = "p1",
            unitId = "u101",
            tenancyId = "ten_1",
            tenantId = "t1",
            billNumber = "RBB-2026-0001",
            billingPeriodStart = "2026-08-01",
            billingPeriodEnd = "2026-08-31",
            billDate = "2026-11-28",
            rentAmountPaise = 420_000L,
            electricityAmountPaise = 72_000L,
            previousOutstandingPaise = 0L,
            totalCurrentChargesPaise = 492_000L,
            totalPayablePaise = 492_000L,
            totalPaidPaise = 0L,
            remainingAmountPaise = 492_000L,
            status = "NOT_PAID",
            createdAt = now,
            updatedAt = now
        )
        assertEquals(
            "Bill_Room-101_Sep-2026.pdf",
            PdfExportService.buildBillPdfFileName(sepRoom101Bill, room101, prop, allUnits, allProps)
        )

        // Generate actual PDF and verify filename on disk, Downloads export, and Share URI
        val generatedBillFile = pdfService.generateBillPdf(
            landlord = landlord,
            property = prop,
            unit = room101,
            tenant = tenant,
            bill = sepRoom101Bill,
            lineItems = emptyList(),
            allUnits = allUnits,
            allProperties = allProps,
            allBills = listOf(sepRoom101Bill)
        )
        assertTrue(generatedBillFile.exists())
        assertTrue(generatedBillFile.length() > 0L)
        assertEquals("Bill_Room-101_Sep-2026.pdf", generatedBillFile.name)
        assertEquals("RBB-2026-0001", sepRoom101Bill.billNumber)
        assertTrue(pdfService.getShareUri(generatedBillFile).toString().endsWith("Bill_Room-101_Sep-2026.pdf"))
        assertEquals("Bill_Room-101_Sep-2026.pdf", pdfService.savePdfToDownloads(generatedBillFile).getOrThrow())

        // Scenario 2 & 6: Room 104 billing period 1 Sep - 1 Oct 2026 (generated in Nov 2026) -> Bill_Room-104_Oct-2026.pdf
        val octRoom104Bill = sepRoom101Bill.copy(
            billId = "b_oct_104",
            unitId = "u104",
            billNumber = "RBB-2026-0002",
            billingPeriodStart = "2026-09-01",
            billingPeriodEnd = "2026-09-30",
            billDate = "2026-11-28"
        )
        assertEquals(
            "Bill_Room-104_Oct-2026.pdf",
            PdfExportService.buildBillPdfFileName(octRoom104Bill, room104, prop, allUnits, allProps)
        )

        // Scenario 3: Shop 1 billing period 1 Sep - 1 Oct 2026 -> Bill_Shop-1_Oct-2026.pdf
        val octShopBill = sepRoom101Bill.copy(
            billId = "b_shop1",
            unitId = "us1",
            billNumber = "RBB-2026-0003",
            billingPeriodStart = "2026-09-01",
            billingPeriodEnd = "2026-09-30",
            billDate = "2026-11-28"
        )
        assertEquals(
            "Bill_Shop-1_Oct-2026.pdf",
            PdfExportService.buildBillPdfFileName(octShopBill, shop1, prop, allUnits, allProps)
        )

        // Cross-year period 15 Dec 2026 - 15 Jan 2027 uses ending month Jan-2027
        val crossYearBill = sepRoom101Bill.copy(
            billId = "b_cross_year",
            billingPeriodStart = "2026-12-15",
            billingPeriodEnd = "2027-01-14",
            billDate = "2027-02-05"
        )
        assertEquals(
            "Bill_Room-101_Jan-2027.pdf",
            PdfExportService.buildBillPdfFileName(crossYearBill, room101, prop, allUnits, allProps)
        )

        // Scenario 7: BillPdfPreviewScreen displays the exact same filename and preserves Bill No
        val (db, store, vm) = createHarness()
        try {
            val uiState = RentBillBookUiState(
                landlord = landlord,
                properties = allProps,
                units = allUnits,
                tenants = listOf(tenant),
                bills = listOf(sepRoom101Bill, octRoom104Bill, octShopBill)
            )
            composeRule.setContent {
                RentBillBookTheme {
                    BillPdfPreviewScreen(
                        billId = sepRoom101Bill.billId,
                        state = uiState,
                        viewModel = vm,
                        onBack = {}
                    )
                }
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithText("Bill_Room-101_Sep-2026.pdf").assertIsDisplayed()
            composeRule.onNodeWithText("Bill No: RBB-2026-0001").assertIsDisplayed()
        } finally {
            store.clear()
            db.close()
        }
    }

    @Test
    fun part1_receiptPdfNaming_partialSequenceAndFinalPaidWithoutOverwritingEarlierReceipts() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pdfService = PdfExportService(context)
        pdfService.clearCachedExports()

        val prop = PropertyEntity(
            propertyId = "p1",
            landlordId = uid,
            propertyName = "Jay Malhar Heights",
            propertyType = "Residential Building",
            address = "Pune",
            totalUnits = 4,
            createdAt = now,
            updatedAt = now
        )
        val room101 = UnitEntity(
            unitId = "u101",
            landlordId = uid,
            propertyId = "p1",
            unitName = "Room 101",
            unitType = "ROOM",
            floor = "1st",
            monthlyRentPaise = 420_000L,
            electricityRatePaise = 1200L,
            meterApplicable = true,
            occupancyStatus = "OCCUPIED",
            createdAt = now,
            updatedAt = now
        )
        val shop1 = room101.copy(
            unitId = "us1",
            unitName = "Shop 1",
            unitType = "SHOP",
            floor = "Ground",
            meterApplicable = false,
            electricityRatePaise = 0L
        )
        val tenant = TenantEntity(
            tenantId = "t1",
            landlordId = uid,
            fullName = "Mangesh",
            mobileNumber = "9876543210",
            tenantType = "FAMILY",
            memberCount = 3,
            createdAt = now,
            updatedAt = now
        )
        val allUnits = listOf(room101, shop1)
        val allProps = listOf(prop)

        // Billing period 1 Aug - 1 Sep 2026 -> Sep-2026 (even though payments recorded in Nov 2026)
        val partialBill = BillEntity(
            billId = "b_sep_101",
            landlordId = uid,
            propertyId = "p1",
            unitId = "u101",
            tenancyId = "ten_1",
            tenantId = "t1",
            billNumber = "RBB-2026-0001",
            billingPeriodStart = "2026-08-01",
            billingPeriodEnd = "2026-08-31",
            billDate = "2026-09-02",
            rentAmountPaise = 420_000L,
            electricityAmountPaise = 72_000L,
            previousOutstandingPaise = 0L,
            totalCurrentChargesPaise = 492_000L,
            totalPayablePaise = 492_000L,
            totalPaidPaise = 300_000L,
            remainingAmountPaise = 192_000L,
            status = "PARTIALLY_PAID",
            createdAt = now,
            updatedAt = now
        )
        val shopOctBill = partialBill.copy(
            billId = "b_oct_shop1",
            unitId = "us1",
            billNumber = "RBB-2026-0002",
            billingPeriodStart = "2026-09-01",
            billingPeriodEnd = "2026-09-30",
            billDate = "2026-10-02",
            totalPaidPaise = 492_000L,
            remainingAmountPaise = 0L,
            status = "PAID"
        )

        val pay1 = PaymentEntity(
            paymentId = "pay_1",
            landlordId = uid,
            billId = partialBill.billId,
            tenantId = "t1",
            unitId = "u101",
            paymentNumber = "PAY-2026-0001",
            amountPaise = 150_000L,
            paymentDate = "2026-11-16",
            recordedAt = "2026-11-16T10:00:00Z",
            paymentMethod = "UPI",
            transactionReference = "UTR111111111111",
            paymentStatus = "ACCEPTED",
            syncStatus = "SYNCED",
            idempotencyKey = "idem_v1",
            createdAt = now + 1000L
        )
        val pay2 = pay1.copy(
            paymentId = "pay_2",
            paymentNumber = "PAY-2026-0002",
            amountPaise = 150_000L,
            paymentDate = "2026-11-20",
            recordedAt = "2026-11-20T10:00:00Z",
            transactionReference = "UTR222222222222",
            idempotencyKey = "idem_v2",
            createdAt = now + 2000L
        )
        val pay3Final = pay1.copy(
            paymentId = "pay_3",
            paymentNumber = "PAY-2026-0003",
            amountPaise = 192_000L,
            paymentDate = "2026-11-28",
            recordedAt = "2026-11-28T10:00:00Z",
            transactionReference = "UTR333333333333",
            idempotencyKey = "idem_v3",
            createdAt = now + 3000L
        )
        val payShop = pay1.copy(
            paymentId = "pay_shop1",
            billId = shopOctBill.billId,
            unitId = "us1",
            paymentNumber = "PAY-2026-0004",
            amountPaise = 492_000L,
            paymentDate = "2026-11-29",
            recordedAt = "2026-11-29T10:00:00Z",
            transactionReference = "UTR444444444444",
            idempotencyKey = "idem_v4",
            createdAt = now + 4000L
        )

        val r1 = ReceiptEntity(
            receiptId = "rec_1",
            landlordId = uid,
            receiptNumber = "RBR-2026-0001",
            paymentId = "pay_1",
            tenantId = "t1",
            billId = partialBill.billId,
            amountPaise = 150_000L,
            receiptDate = "2026-11-16",
            status = "ISSUED"
        )
        val r2 = r1.copy(
            receiptId = "rec_2",
            receiptNumber = "RBR-2026-0002",
            paymentId = "pay_2",
            receiptDate = "2026-11-20"
        )
        val r3 = r1.copy(
            receiptId = "rec_3",
            receiptNumber = "RBR-2026-0003",
            paymentId = "pay_3",
            amountPaise = 192_000L,
            receiptDate = "2026-11-28"
        )
        val rShop = r1.copy(
            receiptId = "rec_shop1",
            receiptNumber = "RBR-2026-0004",
            paymentId = "pay_shop1",
            billId = shopOctBill.billId,
            amountPaise = 492_000L,
            receiptDate = "2026-11-29"
        )

        // Scenario 4: Generate 1st, 2nd, and 3rd partial receipts against Room 101 Sep-2026 bill
        val f1 = pdfService.generateReceiptPdf(
            landlord = null,
            property = prop,
            unit = room101,
            tenant = tenant,
            bill = partialBill,
            payment = pay1,
            receipt = r1,
            allPayments = listOf(pay1),
            allBills = listOf(partialBill),
            allUnits = allUnits,
            allProperties = allProps
        )
        assertEquals("Receipt_Room-101_Sep-2026_01.pdf", f1.name)

        val f2 = pdfService.generateReceiptPdf(
            landlord = null,
            property = prop,
            unit = room101,
            tenant = tenant,
            bill = partialBill,
            payment = pay2,
            receipt = r2,
            allPayments = listOf(pay1, pay2),
            allBills = listOf(partialBill),
            allUnits = allUnits,
            allProperties = allProps
        )
        assertEquals("Receipt_Room-101_Sep-2026_02.pdf", f2.name)

        // 3rd partial payment settles remaining balance -> _03.pdf (and internal IDs stay unchanged)
        val paidBill = partialBill.copy(
            totalPaidPaise = 492_000L,
            remainingAmountPaise = 0L,
            status = "PAID"
        )
        val allPayments = listOf(pay1, pay2, pay3Final, payShop)
        val allBills = listOf(paidBill, shopOctBill)

        val f3 = pdfService.generateReceiptPdf(
            landlord = null,
            property = prop,
            unit = room101,
            tenant = tenant,
            bill = paidBill,
            payment = pay3Final,
            receipt = r3,
            allPayments = allPayments,
            allBills = allBills,
            allUnits = allUnits,
            allProperties = allProps
        )
        assertEquals("Receipt_Room-101_Sep-2026_03.pdf", f3.name)
        assertEquals("PAY-2026-0003", pay3Final.paymentNumber)
        assertEquals("RBR-2026-0003", r3.receiptNumber)

        // Scenario 5: New bill (Shop 1 Oct-2026) starts receipt sequence fresh at _01.pdf
        val fShop = pdfService.generateReceiptPdf(
            landlord = null,
            property = prop,
            unit = shop1,
            tenant = tenant,
            bill = shopOctBill,
            payment = payShop,
            receipt = rShop,
            allPayments = allPayments,
            allBills = allBills,
            allUnits = allUnits,
            allProperties = allProps
        )
        assertEquals("Receipt_Shop-1_Oct-2026_01.pdf", fShop.name)

        // All receipts exist intact on disk, and re-exporting pay1 still resolves to _01.pdf
        assertTrue(f1.exists() && f2.exists() && f3.exists() && fShop.exists())
        val f1Again = pdfService.generateReceiptPdf(
            landlord = null,
            property = prop,
            unit = room101,
            tenant = tenant,
            bill = paidBill,
            payment = pay1,
            receipt = r1,
            allPayments = allPayments,
            allBills = allBills,
            allUnits = allUnits,
            allProperties = allProps
        )
        assertEquals("Receipt_Room-101_Sep-2026_01.pdf", f1Again.name)
        assertTrue(pdfService.getShareUri(f1Again).toString().endsWith("Receipt_Room-101_Sep-2026_01.pdf"))
        assertEquals("Receipt_Room-101_Sep-2026_01.pdf", pdfService.savePdfToDownloads(f1Again).getOrThrow())

        // Scenario 7: PaymentReceiptPreviewScreen displays the exact same filename
        val (db, store, vm) = createHarness()
        try {
            val uiState = RentBillBookUiState(
                properties = allProps,
                units = allUnits,
                tenants = listOf(tenant),
                bills = allBills,
                payments = allPayments,
                receipts = listOf(r1, r2, r3, rShop)
            )
            composeRule.setContent {
                RentBillBookTheme {
                    PaymentReceiptScreen(
                        paymentId = pay2.paymentId,
                        state = uiState,
                        viewModel = vm,
                        onBack = {}
                    )
                }
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("receipt_pdf_filename_preview")
                .assertTextContains("Receipt_Room-101_Sep-2026_02.pdf", substring = true)
        } finally {
            store.clear()
            db.close()
        }
    }

    // =========================================================================
    // PART 2: SHARE PAYMENT SCREENSHOT + OCR + DUPLICATE PROTECTION
    // =========================================================================

    @Test
    fun part2_ocrParser_extractsGooglePayPhonePePaytmBhimBankTransferAndFlagsMissing() {
        // 1. Google Pay
        val gpayText = """
            Google Pay
            Paid to Raj Landlord
            ₹4,920.00
            Completed
            28 Nov 2026, 10:42 AM
            UPI transaction ID
            633219847561
            From: Mangesh Patil (mangesh@okhdfcbank)
        """.trimIndent()
        val gpay = PaymentScreenshotOcrExtractor.parsePaymentText(gpayText)
        assertEquals(492_000L, gpay.amountPaise)
        assertEquals("2026-11-28", gpay.paymentDateIso)
        assertEquals("633219847561", gpay.transactionReference)
        assertEquals("UPI", gpay.paymentMethod)
        assertEquals("Google Pay", gpay.detectedApp)
        assertTrue(gpay.missingFields.isEmpty())

        // 2. PhonePe
        val phonePeText = """
            PhonePe
            Transaction Successful
            15 Oct 2026 at 06:15 PM
            Paid to
            Raj Properties
            ₹2,000
            UTR: 428910293847
            Debited from: HDFC Bank
        """.trimIndent()
        val phonePe = PaymentScreenshotOcrExtractor.parsePaymentText(phonePeText)
        assertEquals(200_000L, phonePe.amountPaise)
        assertEquals("2026-10-15", phonePe.paymentDateIso)
        assertEquals("428910293847", phonePe.transactionReference)
        assertEquals("UPI", phonePe.paymentMethod)
        assertEquals("PhonePe", phonePe.detectedApp)

        // 3. Paytm
        val paytmText = """
            Paytm
            Paid Successfully
            Rs. 4,200
            05 Nov 2026, 09:05 AM
            UPI Ref No: 530918273645
            To: Jay Malhar Heights
        """.trimIndent()
        val paytm = PaymentScreenshotOcrExtractor.parsePaymentText(paytmText)
        assertEquals(420_000L, paytm.amountPaise)
        assertEquals("2026-11-05", paytm.paymentDateIso)
        assertEquals("530918273645", paytm.transactionReference)
        assertEquals("UPI", paytm.paymentMethod)

        // 4. BHIM UPI
        val bhimText = """
            BHIM
            Payment Successful
            INR 3,500.50
            12/11/2026
            RRN: 918273645512
        """.trimIndent()
        val bhim = PaymentScreenshotOcrExtractor.parsePaymentText(bhimText)
        assertEquals(350_050L, bhim.amountPaise)
        assertEquals("2026-11-12", bhim.paymentDateIso)
        assertEquals("918273645512", bhim.transactionReference)
        assertEquals("UPI", bhim.paymentMethod)

        // 5. Bank Transfer (IMPS/NEFT)
        val bankText = """
            IMPS Fund Transfer Confirmation
            Beneficiary: Raj Landlord
            Amount: ₹12,500.00
            Date: 2026-11-22
            Reference No: IMPS261122998877
            IFSC: HDFC0001234 Account: XXXX4321
        """.trimIndent()
        val bank = PaymentScreenshotOcrExtractor.parsePaymentText(bankText)
        assertEquals(1_250_000L, bank.amountPaise)
        assertEquals("2026-11-22", bank.paymentDateIso)
        assertEquals("IMPS261122998877", bank.transactionReference)
        assertEquals("BANK_TRANSFER", bank.paymentMethod)

        // 6. Unclear / Blank text -> missing fields flagged, nothing guessed
        val empty = PaymentScreenshotOcrExtractor.parsePaymentText("   ")
        assertNull(empty.amountPaise)
        assertNull(empty.paymentDateIso)
        assertNull(empty.transactionReference)
        assertNull(empty.paymentMethod)
        assertEquals(4, empty.missingFields.size)
    }

    @Test
    fun part2_shareIntentHandler_persistsValidImagesComputesSha256AndRejectsInvalidFiles() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val cacheDir = context.cacheDir

        val pngFile = File(cacheDir, "test_gpay_shot.png").apply {
            writeBytes(
                byteArrayOf(
                    0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
                    0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52,
                    0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x01
                )
            )
        }
        val jpgFile = File(cacheDir, "test_phonepe_shot.jpg").apply {
            writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0x00, 0x10, 0x4A, 0x46))
        }
        val textFile = File(cacheDir, "not_an_image.txt").apply {
            writeText("This is plain text, not an image")
        }

        // ACTION_SEND valid PNG
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, Uri.fromFile(pngFile))
        }
        val singleIntake = SharedPaymentIntentHandler.extractAndPersistSharedImages(context, sendIntent)
        assertNotNull(singleIntake)
        assertEquals(1, singleIntake!!.images.size)
        assertEquals("image/png", singleIntake.images.first().mimeType)
        assertTrue(File(singleIntake.images.first().localFilePath).exists())
        assertEquals(64, singleIntake.images.first().sha256Fingerprint.length)
        assertEquals(0, singleIntake.skippedCount)

        // ACTION_SEND_MULTIPLE with valid PNG, valid JPEG, and invalid text file
        val multiIntent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "image/*"
            putParcelableArrayListExtra(
                Intent.EXTRA_STREAM,
                arrayListOf(Uri.fromFile(pngFile), Uri.fromFile(jpgFile), Uri.fromFile(textFile))
            )
        }
        val multiIntake = SharedPaymentIntentHandler.extractAndPersistSharedImages(context, multiIntent)
        assertNotNull(multiIntake)
        assertEquals(2, multiIntake!!.images.size)
        assertEquals(1, multiIntake.skippedCount)
        assertNull(multiIntake.errorMessage)

        // ACTION_SEND with only invalid file -> rejected gracefully
        val badIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/*"
            putExtra(Intent.EXTRA_STREAM, Uri.fromFile(textFile))
        }
        val badIntake = SharedPaymentIntentHandler.extractAndPersistSharedImages(context, badIntent)
        assertNotNull(badIntake)
        assertTrue(badIntake!!.images.isEmpty())
        assertEquals(1, badIntake.skippedCount)
        assertNotNull(badIntake.errorMessage)
    }

    @Test
    fun part2_recordPaymentFromSharedScreenshot_prefillsNeverAutoSavesAndWarnsOnDuplicate() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val (db, store, vm) = createHarness()

        try {
            val prop = PropertyEntity(
                propertyId = "p1",
                landlordId = uid,
                propertyName = "Jay Malhar Heights",
                propertyType = "Residential Building",
                address = "Pune",
                totalUnits = 4,
                floorCount = 2,
                createdAt = now,
                updatedAt = now
            )
            val unit = UnitEntity(
                unitId = "u101",
                landlordId = uid,
                propertyId = "p1",
                unitName = "Room 101",
                unitType = "ROOM",
                floor = "1st",
                monthlyRentPaise = 420_000L,
                electricityRatePaise = 1200L,
                meterApplicable = true,
                occupancyStatus = "OCCUPIED",
                createdAt = now,
                updatedAt = now
            )
            val tenant = TenantEntity(
                tenantId = "t1",
                landlordId = uid,
                fullName = "Mangesh",
                mobileNumber = "9876543210",
                tenantType = "FAMILY",
                memberCount = 3,
                createdAt = now,
                updatedAt = now
            )
            val tenancy = TenancyEntity(
                tenancyId = "ten1",
                landlordId = uid,
                propertyId = "p1",
                unitId = "u101",
                tenantId = "t1",
                moveInDate = "2026-07-15",
                monthlyRentPaise = 420_000L,
                electricityRatePaise = 1200L,
                initialMeterReading = 900L,
                depositAmountPaise = 840_000L,
                tenancyStatus = "ACTIVE",
                createdAt = now,
                updatedAt = now
            )
            val bill = BillEntity(
                billId = "b1",
                landlordId = uid,
                propertyId = "p1",
                unitId = "u101",
                tenancyId = "ten1",
                tenantId = "t1",
                billNumber = "RBB-2026-0001",
                billingPeriodStart = "2026-10-15",
                billingPeriodEnd = "2026-11-14",
                billDate = "2026-11-15",
                rentAmountPaise = 420_000L,
                electricityAmountPaise = 72_000L,
                previousOutstandingPaise = 0L,
                totalCurrentChargesPaise = 492_000L,
                totalPayablePaise = 492_000L,
                totalPaidPaise = 0L,
                remainingAmountPaise = 492_000L,
                status = "NOT_PAID",
                createdAt = now,
                updatedAt = now
            )

            runBlocking {
                db.propertyUnitDao().upsertProperty(prop)
                db.propertyUnitDao().upsertUnit(unit)
                db.tenantTenancyDao().upsertTenant(tenant)
                db.tenantTenancyDao().upsertTenancy(tenancy)
                db.billingPaymentDao().upsertBill(bill)
            }

            // Create a valid shared PNG file
            val photosDir = File(context.filesDir, "photos").apply { mkdirs() }
            val sharedPng = File(photosDir, "shared_gpay_test.png").apply {
                writeBytes(
                    byteArrayOf(
                        0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
                        0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52,
                        0x01, 0x02, 0x03, 0x04
                    )
                )
            }
            val sha = SharedPaymentIntentHandler.computeSha256ForLocalFile(sharedPng.absolutePath)!!

            PaymentScreenshotOcrExtractor.testExtractorOverride = { _, _ ->
                PaymentOcrResult(
                    amountPaise = 200_000L,
                    amountConfidence = OcrConfidence.HIGH,
                    paymentDateIso = "2026-11-28",
                    dateConfidence = OcrConfidence.HIGH,
                    transactionReference = "633298765432",
                    referenceConfidence = OcrConfidence.HIGH,
                    paymentMethod = "UPI",
                    methodConfidence = OcrConfidence.HIGH,
                    detectedApp = "Google Pay",
                    payerInfo = "Mangesh",
                    payeeInfo = "Raj Landlord",
                    upiIds = listOf("mangesh@okhdfcbank"),
                    rawText = "Google Pay ₹2,000 28 Nov 2026 UTR 633298765432",
                    missingFields = emptyList(),
                    warnings = emptyList()
                )
            }

            val intake = SharedPaymentIntake(
                images = listOf(
                    SharedPaymentImage(
                        localFilePath = sharedPng.absolutePath,
                        fileName = "gpay_2000.png",
                        mimeType = "image/png",
                        fileSizeBytes = sharedPng.length(),
                        sha256Fingerprint = sha
                    )
                )
            )
            vm.setPendingSharedPaymentIntake(intake)

            var savedPaymentId: String? = null
            composeRule.setContent {
                RentBillBookTheme {
                    val state by vm.uiState.collectAsState()
                    RecordPaymentScreen(
                        preselectedBillId = null,
                        preselectedTenantId = null,
                        state = state,
                        viewModel = vm,
                        onBack = {},
                        onSavedOpenReceipt = { savedPaymentId = it },
                        fromSharedOcr = true
                    )
                }
            }

            composeRule.waitForIdle()
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            composeRule.waitForIdle()

            // Verify OCR prefilled fields & auto-attached screenshot, and NEVER auto-saved
            composeRule.onNodeWithTag("ocr_review_card").assertIsDisplayed()
            composeRule.onNodeWithTag("payment_amount_input").performScrollTo().assertTextContains("2000", substring = true)
            composeRule.onNodeWithTag("payment_date_input").performScrollTo().assertTextContains("2026-11-28", substring = true)
            composeRule.onNodeWithTag("payment_ref_input").performScrollTo().assertTextContains("633298765432", substring = true)
            composeRule.onNodeWithTag("staged_attachment_row_0").performScrollTo().assertIsDisplayed()

            // Confirm no payment auto-saved in Room before user action
            assertEquals(0, runBlocking { db.billingPaymentDao().getPayments(uid) }.size)

            // Select tenant and bill manually
            composeRule.onNodeWithTag("select_tenant_for_payment_card").performScrollTo().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("tenant_option_t1").performClick()
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("select_bill_for_payment_card").performScrollTo().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("bill_option_b1").performClick()
            composeRule.waitForIdle()

            // OCR amount (2000) is preserved even though bill remaining is 4920
            composeRule.onNodeWithTag("payment_amount_input").performScrollTo().assertTextContains("2000", substring = true)

            // Save payment
            composeRule.onNodeWithTag("save_payment_btn").performClick()
            composeRule.waitForIdle()
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            composeRule.waitForIdle()

            assertNotNull("Expected payment to be saved", savedPaymentId)
            val savedPayments = runBlocking { db.billingPaymentDao().getPayments(uid) }
            assertEquals(1, savedPayments.size)
            assertEquals(200_000L, savedPayments.first().amountPaise)
            assertEquals("633298765432", savedPayments.first().transactionReference)

            val updatedBill = runBlocking { db.billingPaymentDao().getBill(uid, "b1") }!!
            assertEquals(200_000L, updatedBill.totalPaidPaise)
            assertEquals(292_000L, updatedBill.remainingAmountPaise)
            assertEquals("PARTIALLY_PAID", updatedBill.status)

            val savedDocs = runBlocking { db.documentNotificationSyncDao().getDocuments(uid) }
            assertEquals(1, savedDocs.size)
            assertEquals(savedPayments.first().paymentId, savedDocs.first().paymentId)

            // Duplicate detector confirms both UTR & screenshot SHA-256 trigger STRONG duplicate warnings
            val dupMatches = PaymentDuplicateDetector.findPotentialDuplicates(
                candidateAmountPaise = 200_000L,
                candidateDateIso = "2026-11-28",
                candidateReference = "633298765432",
                candidateBillId = "b1",
                candidateTenantId = "t1",
                candidateImageFingerprints = setOf(sha),
                existingPayments = savedPayments,
                existingDocuments = savedDocs
            )
            assertTrue(dupMatches.isNotEmpty())
            assertEquals("STRONG", dupMatches.first().matchStrength)

            // Re-sharing the same screenshot into RecordPaymentScreen triggers duplicate warning + confirmation dialog
            vm.setPendingSharedPaymentIntake(intake.copy(receivedAtMs = System.currentTimeMillis() + 10))
            composeRule.waitForIdle()
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("duplicate_payment_warning_card").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("select_tenant_for_payment_card").performScrollTo().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("tenant_option_t1").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("select_bill_for_payment_card").performScrollTo().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("bill_option_b1").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("save_payment_btn").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("duplicate_payment_confirm_dialog").assertIsDisplayed()
            // Still only 1 payment saved until explicitly confirmed
            assertEquals(1, runBlocking { db.billingPaymentDao().getPayments(uid) }.size)
        } finally {
            store.clear()
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            db.close()
        }
    }

    // =========================================================================
    // PART 3: TENANT DETAILS HORIZONTAL SWIPE NAVIGATION ACROSS ALL 5 TABS
    // =========================================================================

    @Test
    fun part3_tenantDetails_swipeAndTapNavigationSynchronizedAcrossAllFiveTabs() {
        val (db, store, vm) = createHarness()
        try {
            val prop = PropertyEntity(
                propertyId = "p1",
                landlordId = uid,
                propertyName = "Jay Malhar Heights",
                propertyType = "Residential Building",
                address = "Pune",
                totalUnits = 4,
                floorCount = 2,
                createdAt = now,
                updatedAt = now
            )
            val unit = UnitEntity(
                unitId = "u101",
                landlordId = uid,
                propertyId = "p1",
                unitName = "Room 101",
                unitType = "ROOM",
                floor = "1st",
                monthlyRentPaise = 420_000L,
                electricityRatePaise = 1200L,
                meterApplicable = true,
                occupancyStatus = "OCCUPIED",
                createdAt = now,
                updatedAt = now
            )
            val tenant = TenantEntity(
                tenantId = "t1",
                landlordId = uid,
                fullName = "Mangesh",
                mobileNumber = "9876543210",
                tenantType = "FAMILY",
                memberCount = 3,
                createdAt = now,
                updatedAt = now
            )
            val tenancy = TenancyEntity(
                tenancyId = "ten1",
                landlordId = uid,
                propertyId = "p1",
                unitId = "u101",
                tenantId = "t1",
                moveInDate = "2026-08-01",
                monthlyRentPaise = 420_000L,
                electricityRatePaise = 1200L,
                initialMeterReading = 900L,
                depositAmountPaise = 840_000L,
                tenancyStatus = "ACTIVE",
                createdAt = now,
                updatedAt = now
            )
            val bill = BillEntity(
                billId = "b1",
                landlordId = uid,
                billNumber = "RBB-2026-0001",
                propertyId = "p1",
                unitId = "u101",
                tenantId = "t1",
                tenancyId = "ten1",
                billingPeriodStart = "2026-10-01",
                billingPeriodEnd = "2026-10-31",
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
            val payment = PaymentEntity(
                paymentId = "pay1",
                landlordId = uid,
                paymentNumber = "RBP-2026-0001",
                tenantId = "t1",
                unitId = "u101",
                billId = "b1",
                amountPaise = 200_000L,
                paymentMethod = "UPI",
                paymentDate = "2026-11-05",
                recordedAt = "2026-11-05T10:00:00Z",
                transactionReference = "UTR998877665544",
                paymentStatus = "ACCEPTED",
                syncStatus = "SYNCED",
                idempotencyKey = "idem_td_swipe_1",
                createdAt = now
            )
            val reading = MeterReadingEntity(
                readingId = "mr1",
                landlordId = uid,
                propertyId = "p1",
                unitId = "u101",
                tenancyId = "ten1",
                previousReading = 900L,
                currentReading = 960L,
                unitsConsumed = 60L,
                ratePaise = 1200L,
                electricityAmountPaise = 72_000L,
                readingDate = "2026-11-01",
                createdAt = now
            )
            val doc = DocumentEntity(
                documentId = "doc1",
                landlordId = uid,
                propertyId = "p1",
                unitId = "u101",
                tenantId = "t1",
                tenancyId = "ten1",
                documentType = "ID_PROOF",
                fileName = "aadhaar.jpg",
                storagePath = "/tmp/aadhaar.jpg",
                mimeType = "image/jpeg",
                fileSize = 204_800L,
                uploadedAt = now,
                uploadStatus = "LOCAL_ONLY"
            )
            val deposit = DepositEntity(
                depositId = "dep1",
                landlordId = uid,
                tenancyId = "ten1",
                tenantId = "t1",
                unitId = "u101",
                depositAmountPaise = 840_000L,
                receivedDate = "2026-08-01",
                status = "ACTIVE",
                createdAt = now,
                updatedAt = now
            )

            val state = RentBillBookUiState(
                properties = listOf(prop),
                units = listOf(unit),
                tenants = listOf(tenant),
                tenancies = listOf(tenancy),
                bills = listOf(bill),
                payments = listOf(payment),
                meterReadings = listOf(reading),
                documents = listOf(doc),
                deposits = listOf(deposit)
            )

            composeRule.setContent {
                RentBillBookTheme {
                    TenantDetailsScreen(
                        tenantId = "t1",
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
            composeRule.waitForIdle()

            // Initial state: Bills tab selected
            composeRule.onNodeWithTag("tab_bills").assertIsSelected()
            composeRule.onNodeWithTag("tenant_tab_bills_content").performScrollTo().assertIsDisplayed()

            // Swipe left through all 5 tabs: Bills -> Payments -> Electricity -> Documents -> Deposit
            val forwardTabs = listOf(
                "tab_payments" to "tenant_tab_payments_content",
                "tab_electricity" to "tenant_tab_electricity_content",
                "tab_documents" to "tenant_tab_documents_content",
                "tab_deposit" to "tenant_tab_deposit_content"
            )
            for ((tabTag, contentTag) in forwardTabs) {
                composeRule.onNodeWithTag("tenant_details_pager").performScrollTo().performTouchInput { swipeLeft() }
                composeRule.waitForIdle()
                composeRule.onNodeWithTag(tabTag).assertIsSelected()
                composeRule.onNodeWithTag(contentTag).assertIsDisplayed()
            }

            // Swipe right all the way back: Deposit -> Documents -> Electricity -> Payments -> Bills
            val backwardTabs = listOf(
                "tab_documents" to "tenant_tab_documents_content",
                "tab_electricity" to "tenant_tab_electricity_content",
                "tab_payments" to "tenant_tab_payments_content",
                "tab_bills" to "tenant_tab_bills_content"
            )
            for ((tabTag, contentTag) in backwardTabs) {
                composeRule.onNodeWithTag("tenant_details_pager").performTouchInput { swipeRight() }
                composeRule.waitForIdle()
                composeRule.onNodeWithTag(tabTag).assertIsSelected()
                composeRule.onNodeWithTag(contentTag).assertIsDisplayed()
            }

            // Direct tab tap jump (Bills -> Deposit) stays synchronized
            composeRule.onNodeWithTag("tab_deposit").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("tab_deposit").assertIsSelected()
            composeRule.onNodeWithTag("tenant_tab_deposit_content").assertIsDisplayed()

            // Vertical scroll works without unexpectedly changing selected tab
            composeRule.onNodeWithTag("tenant_details_scroll").performTouchInput { swipeUp() }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("tab_deposit").assertIsSelected()
        } finally {
            store.clear()
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            db.close()
        }
    }

    // =========================================================================
    // PART 4: REPORTS BILLING-PERIOD ATTRIBUTION FIX
    // =========================================================================

    @Test
    fun part4_reportsAttribution_usesBillingPeriodStartNeverGenerationDate_andCollectionsUsePaymentDate() {
        val prop1 = PropertyEntity(
            propertyId = "p1",
            landlordId = uid,
            propertyName = "Jay Malhar Heights",
            propertyType = "Residential Building",
            address = "Pune",
            totalUnits = 4,
            floorCount = 2,
            createdAt = now,
            updatedAt = now
        )
        val unit101 = UnitEntity(
            unitId = "u101",
            landlordId = uid,
            propertyId = "p1",
            unitName = "Room 101",
            unitType = "ROOM",
            floor = "1st",
            monthlyRentPaise = 420_000L,
            electricityRatePaise = 1200L,
            meterApplicable = true,
            occupancyStatus = "OCCUPIED",
            createdAt = now,
            updatedAt = now
        )
        val unit104 = UnitEntity(
            unitId = "u104",
            landlordId = uid,
            propertyId = "p1",
            unitName = "Room 104",
            unitType = "ROOM",
            floor = "1st",
            monthlyRentPaise = 400_000L,
            electricityRatePaise = 1200L,
            meterApplicable = true,
            occupancyStatus = "OCCUPIED",
            createdAt = now,
            updatedAt = now
        )
        val mangesh = TenantEntity(
            tenantId = "t1",
            landlordId = uid,
            fullName = "Mangesh",
            mobileNumber = "9876543210",
            tenantType = "FAMILY",
            memberCount = 3,
            createdAt = now,
            updatedAt = now
        )

        // Bill 1: Billing period 10 Oct - 10 Nov 2026, generated LATE on 28 Nov 2026
        val octBillGeneratedInNov = BillEntity(
            billId = "b_oct_late",
            landlordId = uid,
            propertyId = "p1",
            unitId = "u101",
            tenancyId = "ten1",
            tenantId = "t1",
            billNumber = "RBB-2026-0010",
            billingPeriodStart = "2026-10-10",
            billingPeriodEnd = "2026-11-09",
            billDate = "2026-11-28",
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

        // Bill 2: Billing period 01 Sep - 01 Oct 2026, generated LATE on 27 Nov 2026
        val sepBillGeneratedInNov = BillEntity(
            billId = "b_sep_late",
            landlordId = uid,
            propertyId = "p1",
            unitId = "u104",
            tenancyId = "ten2",
            tenantId = "t2",
            billNumber = "RBB-2026-0011",
            billingPeriodStart = "2026-09-01",
            billingPeriodEnd = "2026-09-30",
            billDate = "2026-11-27",
            rentAmountPaise = 400_000L,
            electricityAmountPaise = 50_000L,
            previousOutstandingPaise = 0L,
            totalCurrentChargesPaise = 450_000L,
            totalPayablePaise = 450_000L,
            totalPaidPaise = 0L,
            remainingAmountPaise = 450_000L,
            status = "NOT_PAID",
            createdAt = now,
            updatedAt = now
        )

        // Bill 3: Cross-year period 15 Dec 2025 - 15 Jan 2026, generated on 05 Jan 2026
        val dec2025BillGeneratedInJan2026 = BillEntity(
            billId = "b_dec_2025",
            landlordId = uid,
            propertyId = "p1",
            unitId = "u101",
            tenancyId = "ten1",
            tenantId = "t1",
            billNumber = "RBB-2026-0001",
            billingPeriodStart = "2025-12-15",
            billingPeriodEnd = "2026-01-14",
            billDate = "2026-01-05",
            rentAmountPaise = 420_000L,
            electricityAmountPaise = 30_000L,
            previousOutstandingPaise = 0L,
            totalCurrentChargesPaise = 450_000L,
            totalPayablePaise = 450_000L,
            totalPaidPaise = 450_000L,
            remainingAmountPaise = 0L,
            status = "PAID",
            createdAt = now - 5_000_000L,
            updatedAt = now - 5_000_000L
        )

        // Payment received on 28 Nov 2026 towards the Oct 2026 bill
        val novPaymentForOctBill = PaymentEntity(
            paymentId = "pay_nov_28",
            landlordId = uid,
            billId = "b_oct_late",
            tenantId = "t1",
            unitId = "u101",
            paymentNumber = "RBP-2026-0010",
            amountPaise = 200_000L,
            paymentDate = "2026-11-28",
            recordedAt = "2026-11-28T10:00:00Z",
            paymentMethod = "UPI",
            paymentStatus = "ACCEPTED",
            syncStatus = "SYNCED",
            idempotencyKey = "idem_rep_1",
            createdAt = now
        )
        // Payment received on 06 Jan 2026 towards the Dec 2025 bill
        val jan2026PaymentForDec2025Bill = PaymentEntity(
            paymentId = "pay_jan_06",
            landlordId = uid,
            billId = "b_dec_2025",
            tenantId = "t1",
            unitId = "u101",
            paymentNumber = "RBP-2026-0001",
            amountPaise = 450_000L,
            paymentDate = "2026-01-06",
            recordedAt = "2026-01-06T10:00:00Z",
            paymentMethod = "UPI",
            paymentStatus = "ACCEPTED",
            syncStatus = "SYNCED",
            idempotencyKey = "idem_rep_2",
            createdAt = now - 4_000_000L
        )

        val allocations = listOf(
            PaymentAllocationEntity("al1", uid, "pay_nov_28", "b_oct_late", 200_000L, now),
            PaymentAllocationEntity("al2", uid, "pay_jan_06", "b_dec_2025", 450_000L, now - 4_000_000L)
        )
        val bills = listOf(octBillGeneratedInNov, sepBillGeneratedInNov, dec2025BillGeneratedInJan2026)
        val payments = listOf(novPaymentForOctBill, jan2026PaymentForDec2025Bill)

        // 1. October 2026 Monthly Report: includes 10 Oct - 10 Nov bill (4,920 billed, 2,920 pending)
        val octReport = BillingEngine.buildMonthlyFinancialSummary("2026-10", bills, payments, allocations)
        assertEquals(492_000L, octReport.totalBilledPaise)
        assertEquals(292_000L, octReport.totalPendingPaise)
        assertEquals(0L, octReport.totalCollectionPaise) // Payment was made in Nov, not Oct
        assertEquals(1, octReport.billCount)

        // 2. September 2026 Monthly Report: includes 01 Sep - 01 Oct bill (4,500 billed, 4,500 pending)
        val sepReport = BillingEngine.buildMonthlyFinancialSummary("2026-09", bills, payments, allocations)
        assertEquals(450_000L, sepReport.totalBilledPaise)
        assertEquals(450_000L, sepReport.totalPendingPaise)
        assertEquals(0L, sepReport.totalCollectionPaise)
        assertEquals(1, sepReport.billCount)

        // 3. November 2026 Monthly Report: 0 billed (neither Oct nor Sep bill belongs to Nov!), 2,000 collected on 28 Nov
        val novReport = BillingEngine.buildMonthlyFinancialSummary("2026-11", bills, payments, allocations)
        assertEquals(0L, novReport.totalBilledPaise)
        assertEquals(0L, novReport.totalPendingPaise)
        assertEquals(200_000L, novReport.totalCollectionPaise)
        assertEquals(0, novReport.billCount)
        assertEquals(1, novReport.paymentCount)

        // 4. Yearly 2025 Report: includes 15 Dec 2025 - 15 Jan 2026 bill (4,500 billed, 0 pending)
        val year2025 = BillingEngine.buildYearlyFinancialSummary(2025, bills, payments, allocations)
        assertEquals(450_000L, year2025.totalBilledPaise)
        assertEquals(0L, year2025.totalPendingPaise)
        assertEquals(1, year2025.billCount)

        // 5. Yearly 2026 Report: includes ONLY Oct + Sep 2026 bills (9,420 billed), NOT Dec 2025 bill;
        //    Collections in 2026 = 2,000 (Nov) + 4,500 (Jan) = 6,500
        val year2026 = BillingEngine.buildYearlyFinancialSummary(2026, bills, payments, allocations)
        assertEquals(942_000L, year2026.totalBilledPaise)
        assertEquals(742_000L, year2026.totalPendingPaise)
        assertEquals(650_000L, year2026.totalCollectionPaise)
        assertEquals(2, year2026.billCount)

        // 6. Tenant-wise, Unit-wise, and Property-wise summaries with period filters match cleanly
        val mangeshOct = BillingEngine.buildTenantFinancialSummary(
            tenant = mangesh,
            unitLabel = "Room 101",
            bills = bills,
            payments = payments,
            allocations = allocations,
            yearMonth = "2026-10"
        )
        assertEquals(492_000L, mangeshOct.totalBilledPaise)
        assertEquals(292_000L, mangeshOct.totalPendingPaise)

        val unit104Sep = BillingEngine.buildUnitFinancialSummary(
            unit = unit104,
            property = prop1,
            bills = bills,
            payments = payments,
            allocations = allocations,
            yearMonth = "2026-09"
        )
        assertEquals(450_000L, unit104Sep.totalBilledPaise)
        assertEquals(450_000L, unit104Sep.totalPendingPaise)

        val prop2026 = BillingEngine.buildPropertyFinancialSummary(
            property = prop1,
            bills = bills,
            payments = payments,
            allocations = allocations,
            units = listOf(unit101, unit104),
            year = 2026
        )
        assertEquals(942_000L, prop2026.totalBilledPaise)
        assertEquals(742_000L, prop2026.totalPendingPaise)
        assertEquals(650_000L, prop2026.totalCollectionPaise)
    }
}
