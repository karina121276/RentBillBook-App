package com.thecorporatedeveloper.rentbillbook

import android.content.Context
import android.os.Looper
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.thecorporatedeveloper.rentbillbook.core.common.NotificationCategoryFilter
import com.thecorporatedeveloper.rentbillbook.core.common.NotificationContract
import com.thecorporatedeveloper.rentbillbook.core.common.NotificationHelper
import com.thecorporatedeveloper.rentbillbook.core.common.NotificationTypes
import com.thecorporatedeveloper.rentbillbook.core.database.NotificationEntity
import com.thecorporatedeveloper.rentbillbook.core.database.RentBillBookDatabase
import com.thecorporatedeveloper.rentbillbook.core.firebase.FirestoreSyncService
import com.thecorporatedeveloper.rentbillbook.core.pdf.PdfExportService
import com.thecorporatedeveloper.rentbillbook.core.reminder.MonthlyReminderScheduler
import com.thecorporatedeveloper.rentbillbook.core.security.PinSecurityManager
import com.thecorporatedeveloper.rentbillbook.data.repository.RentBillBookRepository
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookViewModel
import com.thecorporatedeveloper.rentbillbook.feature.navigation.RentBillBookNavHost
import com.thecorporatedeveloper.rentbillbook.feature.notifications.NotificationsScreen
import com.thecorporatedeveloper.rentbillbook.ui.theme.RentBillBookTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.util.Calendar
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class NotificationRedesignAndLogicTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: RentBillBookDatabase
    private lateinit var securityManager: PinSecurityManager
    private lateinit var repository: RentBillBookRepository
    private lateinit var pdfService: PdfExportService
    private lateinit var store: ViewModelStore
    private lateinit var viewModel: RentBillBookViewModel

    private val uid = "landlord_notif_redesign_1"
    private val istZone = TimeZone.getTimeZone("Asia/Kolkata")

    @Before
    fun setUp() {
        MonthlyReminderScheduler.testWorkEnqueueHook = { _, _, _ -> }
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, RentBillBookDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
            .build()
        securityManager = PinSecurityManager(context)
        runBlocking {
            securityManager.clearPin()
            securityManager.setLanguageCode("en")
        }
        val syncService = FirestoreSyncService(context, db)
        repository = RentBillBookRepository(context, db, syncService, securityManager)
        pdfService = PdfExportService(context)

        store = ViewModelStore()
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return RentBillBookViewModel(
                    landlordId = uid,
                    landlordDisplayName = "Rajesh",
                    landlordEmail = "rajesh@rentbillbook.app",
                    repository = repository,
                    securityManager = securityManager,
                    pdfService = pdfService
                ) as T
            }
        }
        viewModel = ViewModelProvider(store, factory)[RentBillBookViewModel::class.java]
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    @After
    fun tearDown() {
        MonthlyReminderScheduler.testWorkEnqueueHook = null
        store.clear()
        db.close()
    }

    private fun istMillis(year: Int, month1Based: Int, day: Int, hour: Int, minute: Int): Long {
        return Calendar.getInstance(istZone).apply {
            set(year, month1Based - 1, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun `prohibited activities never generate notifications and only the 4 allowed lifecycle types are created and resolved`() = runBlocking {
        // 1. Adding Property, Occupied Unit, Vacant Unit, Tenant, Tenancy + Deposit must create ZERO notifications
        val prop = repository.saveProperty(uid, null, "Shree Heights", "Pune", "Residential", 4, 2, null, null).getOrThrow()
        val room101 = repository.saveUnit(uid, null, prop.propertyId, "Room 101", "ROOM", "1st", 400_000L, 1_200L, true, "M101", null).getOrThrow()
        val vacantRoom = repository.saveUnit(uid, null, prop.propertyId, "Room 102", "ROOM", "1st", 400_000L, 1_200L, true, "M102", null).getOrThrow()
        val tenant = repository.saveTenant(uid, null, "Mangesh Patil", "9876543210", "INDIVIDUAL", 1, null, null).getOrThrow()
        val tenancy = repository.createTenancy(
            landlordId = uid,
            propertyId = prop.propertyId,
            unitId = room101.unitId,
            tenantId = tenant.tenantId,
            moveInDate = "2026-08-01",
            monthlyRentPaise = 400_000L,
            electricityRatePaise = 1_200L,
            initialMeterReading = 1000L,
            depositAmountPaise = 500_000L,
            depositReceivedDate = "2026-08-01"
        ).getOrThrow()

        assertTrue(
            "Creating property/unit/tenant/tenancy/deposit must not emit prohibited notifications",
            db.documentNotificationSyncDao().getNotifications(uid).isEmpty()
        )

        // 2. On 2026-09-01 11:00 IST -> READING_REMINDER generated for occupied Room 101, NOT for vacant Room 102
        val sep1ElevenAm = istMillis(2026, 9, 1, 11, 0)
        repository.reconcileAndProcessReminders(uid, nowMillis = sep1ElevenAm, timeZone = istZone, emitDueNotifications = false, scheduleWork = false)
        // Repeat reconciliation -> must NOT duplicate
        repository.reconcileAndProcessReminders(uid, nowMillis = sep1ElevenAm + 60_000L, timeZone = istZone, emitDueNotifications = false, scheduleWork = false)

        val afterReadingEval = db.documentNotificationSyncDao().getNotifications(uid).filter { !it.isResolved }
        assertEquals(1, afterReadingEval.size)
        val readingNotif = afterReadingEval.first()
        assertEquals(NotificationTypes.READING_REMINDER, readingNotif.notificationType)
        assertEquals(room101.unitId, readingNotif.unitId)
        assertEquals(prop.propertyId, readingNotif.propertyId)
        assertFalse(afterReadingEval.any { it.unitId == vacantRoom.unitId })

        // 3. Recording electricity reading resolves READING_REMINDER and transitions to BILL_REMINDER (no auto bill generation!)
        repository.recordMeterReading(
            landlordId = uid,
            propertyId = prop.propertyId,
            unitId = room101.unitId,
            currentReading = 1050L,
            readingDate = "2026-09-01"
        ).getOrThrow()
        repository.reconcileAndProcessReminders(uid, nowMillis = istMillis(2026, 9, 1, 17, 0), timeZone = istZone, emitDueNotifications = false, scheduleWork = false)
        // Re-running reconciliation must NOT duplicate BILL_REMINDER
        repository.reconcileAndProcessReminders(uid, nowMillis = istMillis(2026, 9, 1, 17, 5), timeZone = istZone, emitDueNotifications = false, scheduleWork = false)

        assertTrue("Bills must NEVER be auto-generated by reminders", db.billingPaymentDao().getBills(uid).isEmpty())
        val activeAfterReading = db.documentNotificationSyncDao().getNotifications(uid).filter { !it.isResolved }
        assertEquals(1, activeAfterReading.size)
        val billReminderNotif = activeAfterReading.first()
        assertEquals(NotificationTypes.BILL_REMINDER, billReminderNotif.notificationType)
        assertEquals(tenancy.tenancyId, billReminderNotif.tenancyId)
        assertEquals("2026-08", billReminderNotif.billingPeriod)

        // 4. Generating individual bill resolves BILL_REMINDER and creates PENDING_PAYMENT_REMINDER (total = Rs 4,000 + 50*12 = Rs 4,600)
        val bill = repository.generateIndividualBill(uid, tenancy.tenancyId, "2026-08").getOrThrow()
        assertEquals(460_000L, bill.totalPayablePaise)
        repository.reconcileAndProcessReminders(uid, nowMillis = istMillis(2026, 9, 2, 11, 0), timeZone = istZone, emitDueNotifications = false, scheduleWork = false)
        // Re-running must NOT duplicate pending payment reminder
        repository.reconcileAndProcessReminders(uid, nowMillis = istMillis(2026, 9, 2, 11, 10), timeZone = istZone, emitDueNotifications = false, scheduleWork = false)

        val activeAfterBill = db.documentNotificationSyncDao().getNotifications(uid).filter { !it.isResolved }
        assertEquals(1, activeAfterBill.size)
        val pendingNotif = activeAfterBill.first()
        assertEquals(NotificationTypes.PENDING_PAYMENT_REMINDER, pendingNotif.notificationType)
        assertEquals(bill.billId, pendingNotif.billId)
        assertTrue(pendingNotif.message.contains("4,600"))
        assertFalse("Pending payment copy must not invent overdue status", pendingNotif.message.contains("overdue", ignoreCase = true))

        // 5. Partial payment of Rs 2,000 -> creates exactly 1 PAYMENT_RECEIVED (idempotent) + updates PENDING_PAYMENT_REMINDER to Rs 2,600
        val idemKey = "idem_partial_pay_1"
        val (partialPay, _) = repository.recordPayment(
            landlordId = uid,
            billId = bill.billId,
            amountPaise = 200_000L,
            paymentMethod = "UPI",
            paymentDate = "2026-09-03",
            transactionReference = "UTR123",
            notes = null,
            idempotencyKey = idemKey
        ).getOrThrow()
        // Retry with same idempotency key -> no duplicate notification
        repository.recordPayment(
            landlordId = uid,
            billId = bill.billId,
            amountPaise = 200_000L,
            paymentMethod = "UPI",
            paymentDate = "2026-09-03",
            transactionReference = "UTR123",
            notes = null,
            idempotencyKey = idemKey
        ).getOrThrow()

        val activeAfterPartial = db.documentNotificationSyncDao().getNotifications(uid).filter { !it.isResolved }
        assertEquals(2, activeAfterPartial.size)
        val payNotifs = activeAfterPartial.filter { it.notificationType == NotificationTypes.PAYMENT_RECEIVED }
        assertEquals(1, payNotifs.size)
        assertEquals(partialPay.paymentId, payNotifs.first().paymentId)
        assertTrue(payNotifs.first().message.contains("2,000"))

        val updatedPending = activeAfterPartial.first { it.notificationType == NotificationTypes.PENDING_PAYMENT_REMINDER }
        assertTrue("Partial payment must update remaining balance to ₹2,600", updatedPending.message.contains("2,600"))

        // 6. Full remaining payment of Rs 2,600 -> resolves PENDING_PAYMENT_REMINDER and emits second PAYMENT_RECEIVED
        val (finalPay, _) = repository.recordPayment(
            landlordId = uid,
            billId = bill.billId,
            amountPaise = 260_000L,
            paymentMethod = "CASH",
            paymentDate = "2026-09-04",
            transactionReference = null,
            notes = null
        ).getOrThrow()

        val activeAfterFull = db.documentNotificationSyncDao().getNotifications(uid).filter { !it.isResolved }
        assertFalse(
            "Fully paid bill must resolve pending payment reminder",
            activeAfterFull.any { it.notificationType == NotificationTypes.PENDING_PAYMENT_REMINDER }
        )
        assertEquals(2, activeAfterFull.count { it.notificationType == NotificationTypes.PAYMENT_RECEIVED })

        // 7. Reversing the final payment removes its PAYMENT_RECEIVED notification and restores PENDING_PAYMENT_REMINDER
        repository.reversePayment(uid, finalPay.paymentId, "Entered by mistake").getOrThrow()
        val activeAfterReverse = db.documentNotificationSyncDao().getNotifications(uid).filter { !it.isResolved }
        assertFalse(
            "Reversed payment notification must be removed",
            activeAfterReverse.any { it.paymentId == finalPay.paymentId }
        )
        assertEquals(1, activeAfterReverse.count { it.notificationType == NotificationTypes.PAYMENT_RECEIVED })
        val restoredPending = activeAfterReverse.firstOrNull { it.notificationType == NotificationTypes.PENDING_PAYMENT_REMINDER }
        assertNotNull("Pending payment reminder must reappear after reversal", restoredPending)
        assertTrue(restoredPending!!.message.contains("2,600"))

        // Verify ALL persisted notifications strictly belong to the 4 allowed types
        val allPersisted = db.documentNotificationSyncDao().getNotifications(uid)
        assertTrue(allPersisted.all { NotificationTypes.isAllowed(it.notificationType) })
    }

    @Test
    fun `NotificationsScreen filters All Unread Reminders Payments, groups dates, updates counts, marks all read, and filters out legacy prohibited types`() = runBlocking {
        val now = System.currentTimeMillis()
        val yesterdayMs = now - 26L * 60L * 60L * 1000L
        val earlierMs = now - 4L * 24L * 60L * 60L * 1000L

        val dao = db.documentNotificationSyncDao()
        // Insert all 4 allowed types + 1 legacy prohibited type (must be invisible)
        dao.upsertNotification(
            NotificationEntity(
                notificationId = "n_reading",
                landlordId = uid,
                title = "Reading Reminder",
                message = "Please record December electricity reading for Room 101 – Mangesh.",
                notificationType = NotificationTypes.READING_REMINDER,
                relatedEntityId = "rem_1",
                relatedEntityType = "REMINDER",
                propertyId = "prop_1",
                unitId = "unit_101",
                isRead = false,
                createdAt = now
            )
        )
        dao.upsertNotification(
            NotificationEntity(
                notificationId = "n_bill",
                landlordId = uid,
                title = "Bill Ready to Generate",
                message = "November bill is ready to generate for Room 104 – Upendar.",
                notificationType = NotificationTypes.BILL_REMINDER,
                relatedEntityId = "rem_2",
                relatedEntityType = "REMINDER",
                propertyId = "prop_1",
                tenancyId = "tenancy_2",
                billingPeriod = "2026-11",
                isRead = false,
                createdAt = now - 5 * 60_000L
            )
        )
        dao.upsertNotification(
            NotificationEntity(
                notificationId = "n_pay",
                landlordId = uid,
                title = "Payment Received",
                message = "₹4,960 received from Mangesh (Room 101).",
                notificationType = NotificationTypes.PAYMENT_RECEIVED,
                relatedEntityId = "pay_1",
                relatedEntityType = "PAYMENT",
                paymentId = "pay_1",
                isRead = false,
                createdAt = yesterdayMs
            )
        )
        dao.upsertNotification(
            NotificationEntity(
                notificationId = "n_pending",
                landlordId = uid,
                title = "Pending Payment Reminder",
                message = "Amit (Room 102) has an outstanding balance of ₹3,200.",
                notificationType = NotificationTypes.PENDING_PAYMENT_REMINDER,
                relatedEntityId = "bill_99",
                relatedEntityType = "BILL",
                billId = "bill_99",
                isRead = true,
                createdAt = earlierMs
            )
        )
        // Legacy prohibited record should NEVER appear
        dao.upsertNotification(
            NotificationEntity(
                notificationId = "n_legacy_prohibited",
                landlordId = uid,
                title = "New Tenant Added",
                message = "Should never be displayed",
                notificationType = "NEW_TENANT",
                relatedEntityId = "ten_99",
                isRead = false,
                createdAt = now
            )
        )

        var backPressed = false
        val tappedTypes = mutableListOf<String>()

        composeRule.setContent {
            RentBillBookTheme {
                val liveState by viewModel.uiState.collectAsState()
                NotificationsScreen(
                    state = liveState,
                    viewModel = viewModel,
                    onBack = { backPressed = true },
                    onOpenRelatedEntity = { tappedTypes.add(it.notificationType) }
                )
            }
        }
        composeRule.waitUntil(timeoutMillis = 3_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            composeRule.onAllNodesWithTag("notification_card_n_reading").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()

        // Verify Stay Updated banner & filter counts (4 allowed, 3 unread; legacy prohibited excluded)
        composeRule.onNodeWithTag("notifications_hero_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("notif_filter_all").assertTextContains("All (4)")
        composeRule.onNodeWithTag("notif_filter_unread").assertTextContains("Unread (3)")
        composeRule.onNodeWithTag("notif_filter_unread_dot").assertIsDisplayed()
        composeRule.onNodeWithTag("notifications_header_today").assertIsDisplayed()
        composeRule.onNodeWithTag("notifications_today_new_badge").assertTextContains("2 New")
        assertTrue(
            "Prohibited NEW_TENANT notification must never render",
            composeRule.onAllNodesWithTag("notification_card_n_legacy_prohibited").fetchSemanticsNodes().isEmpty()
        )

        // Filter: Payments -> only PAYMENT_RECEIVED visible
        composeRule.onNodeWithTag("notif_filter_payments").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("notification_card_n_pay").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithTag("notification_card_n_reading").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("notification_card_n_pending").fetchSemanticsNodes().isEmpty())

        // Filter: Reminders -> READING_REMINDER, BILL_REMINDER, PENDING_PAYMENT_REMINDER (NOT PAYMENT_RECEIVED)
        composeRule.onNodeWithTag("notif_filter_reminders").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("notification_card_n_reading").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithTag("notification_card_n_pay").fetchSemanticsNodes().isEmpty())

        // Tap card -> marks read and emits callback
        composeRule.onNodeWithTag("notification_card_n_reading").performClick()
        composeRule.waitForIdle()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertEquals(listOf(NotificationTypes.READING_REMINDER), tappedTypes)
        composeRule.waitUntil(timeoutMillis = 3_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            viewModel.uiState.value.notifications.firstOrNull { it.notificationId == "n_reading" }?.isRead == true
        }
        composeRule.onNodeWithTag("notif_filter_unread").assertTextContains("Unread (2)")

        // Filter: Unread -> shows remaining 2 unread, then tap Mark All Read -> Empty unread state & Unread (0)
        composeRule.onNodeWithTag("notif_filter_unread").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("notification_card_n_bill").assertIsDisplayed()
        composeRule.onNodeWithTag("notifications_mark_all_read").performClick()
        composeRule.waitUntil(timeoutMillis = 3_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            viewModel.uiState.value.notifications.all { it.isRead }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("notif_filter_unread").assertTextContains("Unread (0)")
        composeRule.onNodeWithTag("notifications_empty_state").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithTag("notif_filter_unread_dot").fetchSemanticsNodes().isEmpty())

        // Back button callback
        composeRule.onNodeWithTag("notifications_back_button").performClick()
        assertTrue(backPressed)
    }

    @Test
    fun `navigating from Dashboard to Notifications screen hides main bottom navigation bar`() {
        composeRule.setContent {
            RentBillBookTheme {
                RentBillBookNavHost(
                    viewModel = viewModel,
                    onLogout = {}
                )
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            composeRule.onAllNodesWithTag("nav_notifications").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()

        // Home screen has bottom navigation bar
        assertTrue(composeRule.onAllNodesWithTag("bottom_nav_bar").fetchSemanticsNodes().isNotEmpty())

        // Navigate to Notifications screen
        composeRule.onNodeWithTag("nav_notifications").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            composeRule.onAllNodesWithTag("screen_notifications").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("screen_notifications").assertIsDisplayed()
        composeRule.onNodeWithTag("notifications_empty_state").assertIsDisplayed()
        // CRITICAL: Bottom navigation bar must NOT exist on Notification Screen
        assertTrue(
            "Main bottom navigation bar must be hidden on Notification Screen",
            composeRule.onAllNodesWithTag("bottom_nav_bar").fetchSemanticsNodes().isEmpty()
        )
    }

    @Test
    fun `NotificationHelper intent deep-links, daily pending-payment dedupe guard, and Room MIGRATION_4_5 work reliably`() {
        // 1. Intent round-trip for all 4 notification actions
        val readingTarget = NotificationHelper.extractReminderTarget(
            NotificationHelper.buildReminderIntent(
                context = context,
                action = NotificationHelper.ACTION_RECORD_READING,
                propertyId = "prop_1",
                unitId = "unit_101",
                tenancyId = "tenancy_1",
                yearMonth = "2026-11",
                notificationId = "ntf_rdg_1"
            )
        )
        assertNotNull(readingTarget)
        assertEquals(NotificationHelper.ACTION_RECORD_READING, readingTarget?.action)
        assertEquals("prop_1", readingTarget?.propertyId)
        assertEquals("unit_101", readingTarget?.unitId)
        assertEquals("ntf_rdg_1", readingTarget?.notificationId)

        val billGenTarget = NotificationHelper.extractReminderTarget(
            NotificationHelper.buildReminderIntent(
                context = context,
                action = NotificationHelper.ACTION_GENERATE_BILL,
                propertyId = "prop_1",
                unitId = "unit_101",
                tenancyId = "tenancy_1",
                yearMonth = "2026-11",
                notificationId = "ntf_bill_1"
            )
        )
        assertEquals(NotificationHelper.ACTION_GENERATE_BILL, billGenTarget?.action)
        assertEquals("tenancy_1", billGenTarget?.tenancyId)
        assertEquals("2026-11", billGenTarget?.yearMonth)

        val payTarget = NotificationHelper.extractReminderTarget(
            NotificationHelper.buildPaymentDetailsIntent(context, "pay_77", "ntf_pay_77")
        )
        assertEquals(NotificationHelper.ACTION_PAYMENT_DETAILS, payTarget?.action)
        assertEquals("pay_77", payTarget?.paymentId)
        assertEquals("ntf_pay_77", payTarget?.notificationId)

        val pendingTarget = NotificationHelper.extractReminderTarget(
            NotificationHelper.buildBillDetailsIntent(context, "bill_88", "ntf_due_88")
        )
        assertEquals(NotificationHelper.ACTION_BILL_DETAILS, pendingTarget?.action)
        assertEquals("bill_88", pendingTarget?.billId)
        assertEquals("ntf_due_88", pendingTarget?.notificationId)

        // 2. Conservative daily pending-payment tray dedupe guard
        NotificationHelper.clearPendingPaymentTrayAlert(context, "bill_88")
        assertTrue(NotificationHelper.shouldSendPendingPaymentTrayAlert(context, "bill_88", "2026-12-01"))
        NotificationHelper.markPendingPaymentTrayAlertSent(context, "bill_88", "2026-12-01")
        assertFalse(NotificationHelper.shouldSendPendingPaymentTrayAlert(context, "bill_88", "2026-12-01"))
        assertTrue(NotificationHelper.shouldSendPendingPaymentTrayAlert(context, "bill_88", "2026-12-02"))
        NotificationHelper.clearPendingPaymentTrayAlert(context, "bill_88")

        // 3. Room MIGRATION_4_5 preserves allowed notifications, adds new columns, and prunes prohibited legacy types
        val dbName = "migration_4_5_test_${System.nanoTime()}.db"
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(4) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `notifications` (
                            `notificationId` TEXT NOT NULL,
                            `landlordId` TEXT NOT NULL,
                            `title` TEXT NOT NULL,
                            `message` TEXT NOT NULL,
                            `notificationType` TEXT NOT NULL,
                            `relatedEntityId` TEXT,
                            `isRead` INTEGER NOT NULL,
                            `createdAt` INTEGER NOT NULL,
                            PRIMARY KEY(`notificationId`)
                        )
                        """.trimIndent()
                    )
                    db.execSQL("INSERT INTO notifications VALUES ('n_keep', 'l1', 'Payment Received', '₹4,000', 'PAYMENT_RECEIVED', 'pay_1', 0, 1000)")
                    db.execSQL("INSERT INTO notifications VALUES ('n_drop', 'l1', 'New Tenant Added', 'Removed on v5', 'NEW_TENANT', 'ten_1', 0, 2000)")
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()

        val helper = FrameworkSQLiteOpenHelperFactory().create(config)
        val sqliteDb = helper.writableDatabase
        RentBillBookDatabase.MIGRATION_4_5.migrate(sqliteDb)

        val cursor = sqliteDb.query("SELECT notificationId, notificationType, isResolved, billId, paymentId FROM notifications")
        val ids = mutableListOf<String>()
        while (cursor.moveToNext()) {
            ids.add(cursor.getString(0))
            assertEquals("PAYMENT_RECEIVED", cursor.getString(1))
            assertEquals(0, cursor.getInt(2))
        }
        cursor.close()
        sqliteDb.close()
        helper.close()
        context.deleteDatabase(dbName)

        assertEquals(listOf("n_keep"), ids)
    }

    @Test
    fun `NotificationContract computeCounts and filterByCategory stay strictly consistent`() {
        val list = listOf(
            NotificationEntity("1", uid, "Payment Received", "m", NotificationTypes.PAYMENT_RECEIVED, "p1", false, 400L),
            NotificationEntity("2", uid, "Reading Reminder", "m", NotificationTypes.READING_REMINDER, "r1", false, 300L),
            NotificationEntity("3", uid, "Bill Ready to Generate", "m", NotificationTypes.BILL_REMINDER, "r2", true, 200L),
            NotificationEntity("4", uid, "Pending Payment Reminder", "m", NotificationTypes.PENDING_PAYMENT_REMINDER, "b1", false, 100L)
        )
        val counts = NotificationContract.computeCounts(list)
        assertEquals(4, counts.all)
        assertEquals(3, counts.unread)
        assertEquals(3, counts.reminders)
        assertEquals(1, counts.payments)

        assertEquals(4, NotificationContract.filterByCategory(list, NotificationCategoryFilter.ALL).size)
        assertEquals(3, NotificationContract.filterByCategory(list, NotificationCategoryFilter.UNREAD).size)
        assertEquals(3, NotificationContract.filterByCategory(list, NotificationCategoryFilter.REMINDERS).size)
        assertEquals(1, NotificationContract.filterByCategory(list, NotificationCategoryFilter.PAYMENTS).size)
    }
}
