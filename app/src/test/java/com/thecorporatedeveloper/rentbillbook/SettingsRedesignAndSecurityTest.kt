package com.thecorporatedeveloper.rentbillbook

import android.content.Context
import android.os.Looper
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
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
import com.thecorporatedeveloper.rentbillbook.core.common.DateUtils
import com.thecorporatedeveloper.rentbillbook.core.database.LandlordEntity
import com.thecorporatedeveloper.rentbillbook.core.database.NotificationEntity
import com.thecorporatedeveloper.rentbillbook.core.database.RentBillBookDatabase
import com.thecorporatedeveloper.rentbillbook.core.database.UserDeviceEntity
import com.thecorporatedeveloper.rentbillbook.core.firebase.FirestoreSyncService
import com.thecorporatedeveloper.rentbillbook.core.pdf.PdfExportService
import com.thecorporatedeveloper.rentbillbook.core.reminder.MonthlyReminderScheduler
import com.thecorporatedeveloper.rentbillbook.core.security.BiometricAuthHelper
import com.thecorporatedeveloper.rentbillbook.core.security.BiometricAvailability
import com.thecorporatedeveloper.rentbillbook.core.security.PinSecurityManager
import com.thecorporatedeveloper.rentbillbook.core.security.SecurityPreferences
import com.thecorporatedeveloper.rentbillbook.data.repository.RentBillBookRepository
import com.thecorporatedeveloper.rentbillbook.feature.auth.CreatePinScreen
import com.thecorporatedeveloper.rentbillbook.feature.auth.VerifyPinScreen
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookUiState
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookViewModel
import com.thecorporatedeveloper.rentbillbook.feature.notifications.NotificationsScreen
import com.thecorporatedeveloper.rentbillbook.feature.settings.AboutRentBillBookScreen
import com.thecorporatedeveloper.rentbillbook.feature.settings.AppLanguageScreen
import com.thecorporatedeveloper.rentbillbook.feature.settings.BackupRestoreExportScreen
import com.thecorporatedeveloper.rentbillbook.feature.settings.DeviceManagementScreen
import com.thecorporatedeveloper.rentbillbook.feature.settings.LandlordProfileScreen
import com.thecorporatedeveloper.rentbillbook.feature.settings.SecurityPinSettingsScreen
import com.thecorporatedeveloper.rentbillbook.feature.settings.SettingsScreen
import com.thecorporatedeveloper.rentbillbook.ui.theme.RentBillBookTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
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
import java.io.File
import java.util.Calendar
import java.util.TimeZone
import java.util.zip.ZipFile

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class SettingsRedesignAndSecurityTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: RentBillBookDatabase
    private lateinit var securityManager: PinSecurityManager
    private lateinit var repository: RentBillBookRepository
    private lateinit var pdfService: PdfExportService
    private lateinit var store: ViewModelStore
    private lateinit var viewModel: RentBillBookViewModel

    private val uid = "landlord_settings_1"
    private val otherUid = "landlord_settings_other"

    @Before
    fun setUp() {
        MonthlyReminderScheduler.testWorkEnqueueHook = { _, _, _ -> }
        BiometricAuthHelper.testAvailabilityOverride = null
        BiometricAuthHelper.testAuthHandlerOverride = null

        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, RentBillBookDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
            .build()
        securityManager = PinSecurityManager(context)
        runBlocking {
            securityManager.clearPin()
            securityManager.setBiometricEnabled(false)
            securityManager.setAutoLockMinutes(1)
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
                    landlordDisplayName = "Raj",
                    landlordEmail = "raj@rentbillbook.app",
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
        BiometricAuthHelper.testAvailabilityOverride = null
        BiometricAuthHelper.testAuthHandlerOverride = null
        MonthlyReminderScheduler.testWorkEnqueueHook = null
        store.clear()
        db.close()
    }

    @Test
    fun `SettingsScreen renders brand card, all 7 navigation cards, Danger Zone, and routes cleanly`() {
        val now = System.currentTimeMillis()
        val device1 = UserDeviceEntity(
            deviceId = "dev_1",
            landlordId = uid,
            deviceName = "Pixel 9",
            platform = "ANDROID",
            registeredAt = now,
            lastActiveAt = now,
            lastSuccessfulSyncAt = now,
            status = "ACTIVE"
        )
        val notif1 = NotificationEntity(
            notificationId = "n_1",
            landlordId = uid,
            title = "Bill Ready to Generate",
            message = "Room 101 bill ready",
            notificationType = "BILL_REMINDER",
            relatedEntityId = "bill_1",
            isRead = false,
            createdAt = now
        )
        val uiState = RentBillBookUiState(
            landlord = LandlordEntity(
                landlordId = uid,
                fullName = "Raj",
                email = "raj@rentbillbook.app",
                phone = "9876543210",
                createdAt = now,
                updatedAt = now
            ),
            devices = listOf(device1),
            notifications = listOf(notif1),
            securityPrefs = SecurityPreferences(
                hasPin = false,
                appLockEnabled = false,
                languageCode = "en",
                notificationsEnabled = true
            )
        )

        val opened = mutableListOf<String>()
        var loggedOut = false

        composeRule.setContent {
            RentBillBookTheme {
                SettingsScreen(
                    state = uiState,
                    viewModel = viewModel,
                    onBack = { opened.add("back") },
                    onOpenProfile = { opened.add("profile") },
                    onOpenSecurity = { opened.add("security") },
                    onOpenDevices = { opened.add("devices") },
                    onOpenLanguage = { opened.add("language") },
                    onOpenNotifications = { opened.add("notifications") },
                    onOpenReports = { opened.add("reports") },
                    onOpenBackupExport = { opened.add("backup") },
                    onOpenAbout = { opened.add("about") },
                    onLogout = { loggedOut = true }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("settings_brand_card").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_landlord_profile").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("settings_security_pin").performScrollTo().performClick()
        composeRule.onNodeWithTag("settings_device_management").performScrollTo().performClick()
        composeRule.onNodeWithTag("settings_app_language").performScrollTo().performClick()
        composeRule.onNodeWithTag("settings_notifications").performScrollTo().performClick()
        composeRule.onNodeWithTag("settings_reports").performScrollTo().performClick()
        composeRule.onNodeWithTag("settings_backup_restore").performScrollTo().performClick()
        composeRule.onNodeWithTag("settings_about").performScrollTo().performClick()

        assertEquals(
            listOf("profile", "security", "devices", "language", "notifications", "reports", "backup", "about"),
            opened
        )

        // Verify Danger Zone & Logout confirmation dialog
        composeRule.onNodeWithTag("settings_danger_zone").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings_clear_all_data").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings_logout_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("logout_confirm_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertTrue(loggedOut)
    }

    @Test
    fun `AboutRentBillBookScreen displays real BuildConfig version and navigates back`() {
        var backClicked = false
        composeRule.setContent {
            RentBillBookTheme {
                AboutRentBillBookScreen(onBack = { backClicked = true })
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("screen_about_rentbillbook").assertIsDisplayed()
        composeRule.onNodeWithTag("about_version_badge")
            .assertIsDisplayed()
            .assertTextContains(BuildConfig.VERSION_NAME, substring = true)
        composeRule.onNodeWithTag("about_back_button").performClick()
        assertTrue(backClicked)
    }

    @Test
    fun `LandlordProfileScreen keeps email read-only and persists edited name, phone, and photo path to Room and SyncQueue`() = runBlocking {
        val now = System.currentTimeMillis()
        db.landlordDao().upsert(
            LandlordEntity(
                landlordId = uid,
                fullName = "Raj",
                email = "raj@rentbillbook.app",
                phone = null,
                createdAt = now,
                updatedAt = now
            )
        )
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        composeRule.setContent {
            RentBillBookTheme {
                val liveState by viewModel.uiState.collectAsState()
                LandlordProfileScreen(
                    state = liveState,
                    viewModel = viewModel,
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("profile_email_value").assertTextContains("raj@rentbillbook.app")
        composeRule.onNodeWithTag("profile_edit_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("profile_email_readonly").assertIsNotEnabled()
        composeRule.onNodeWithTag("profile_name_input").performTextClearance()
        composeRule.onNodeWithTag("profile_name_input").performTextInput("Rajesh Kulkarni")
        composeRule.onNodeWithTag("profile_phone_input").performTextInput("+919822001122")
        composeRule.onNodeWithTag("profile_save_button").performClick()
        composeRule.waitForIdle()
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        val updated = db.landlordDao().getLandlord(uid)
        assertNotNull(updated)
        assertEquals("Rajesh Kulkarni", updated?.fullName)
        assertEquals("raj@rentbillbook.app", updated?.email)
        assertEquals("+919822001122", updated?.phone)

        // Also test persisting profilePhotoPath via repository & SyncQueue
        repository.updateLandlordProfile(
            landlordId = uid,
            fullName = "Rajesh Kulkarni",
            phone = "+919822001122",
            profilePhotoPath = "/tmp/landlord_avatar_1.jpg"
        ).getOrThrow()
        val withPhoto = db.landlordDao().getLandlord(uid)
        assertEquals("/tmp/landlord_avatar_1.jpg", withPhoto?.profilePhotoPath)
        val queue = repository.observeSyncQueue(uid).first()
        assertTrue(queue.any { it.entityType == "LANDLORD" && it.payload.contains("landlord_avatar_1.jpg") })
    }

    @Test
    fun `SecurityPinSettingsScreen requires current PIN to disable App Lock and handles biometric availability and Auto-Lock timeout`() {
        runBlocking {
            securityManager.savePin("2468")
            securityManager.setAppLockEnabled(true)
        }
        BiometricAuthHelper.testAvailabilityOverride = BiometricAvailability.NOT_SUPPORTED

        composeRule.setContent {
            RentBillBookTheme {
                val liveState by viewModel.uiState.collectAsState()
                SecurityPinSettingsScreen(
                    state = liveState,
                    viewModel = viewModel,
                    onBack = {},
                    onChangePin = {}
                )
            }
        }
        composeRule.waitUntil(timeoutMillis = 3_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            viewModel.uiState.value.securityPrefs.hasPin && viewModel.uiState.value.securityPrefs.appLockEnabled
        }
        composeRule.waitForIdle()

        // Biometric switch must be disabled when device does not support biometrics
        composeRule.onNodeWithTag("security_biometric_switch").assertIsNotEnabled()

        // Selecting Auto-Lock Timeout 10 min persists to DataStore
        composeRule.onNodeWithTag("auto_lock_option_10").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 3_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            viewModel.uiState.value.securityPrefs.autoLockMinutes == 10
        }
        composeRule.waitForIdle()
        assertEquals(10, runBlocking { securityManager.preferencesFlow.first().autoLockMinutes })

        // Turning off App Lock must open current PIN confirmation dialog
        composeRule.onNodeWithTag("security_app_lock_switch").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("disable_lock_pin_input").assertIsDisplayed()

        // Wrong PIN is rejected and App Lock remains enabled
        composeRule.onNodeWithTag("disable_lock_pin_input").performTextInput("9999")
        composeRule.onNodeWithTag("disable_lock_confirm_button").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            composeRule.onAllNodes(androidx.compose.ui.test.hasText("Incorrect PIN", substring = true))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()
        assertTrue(runBlocking { securityManager.preferencesFlow.first().appLockEnabled })

        // Correct PIN disables App Lock
        composeRule.onNodeWithTag("disable_lock_pin_input").performTextInput("2468")
        composeRule.onNodeWithTag("disable_lock_confirm_button").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            !viewModel.uiState.value.securityPrefs.appLockEnabled
        }
        composeRule.waitForIdle()
        assertFalse(runBlocking { securityManager.preferencesFlow.first().appLockEnabled })
    }

    @Test
    fun `Biometric Unlock prompts via BiometricAuthHelper on enable`() = runBlocking {
        securityManager.savePin("1357")
        securityManager.setAppLockEnabled(true)
        BiometricAuthHelper.testAvailabilityOverride = BiometricAvailability.AVAILABLE

        var promptInvokedCount = 0
        var shouldSucceed = false
        BiometricAuthHelper.testAuthHandlerOverride = { _, _, onSuccess, _, onCancelled ->
            promptInvokedCount++
            if (shouldSucceed) onSuccess() else onCancelled()
        }

        composeRule.setContent {
            RentBillBookTheme {
                val liveState by viewModel.uiState.collectAsState()
                SecurityPinSettingsScreen(
                    state = liveState,
                    viewModel = viewModel,
                    onBack = {},
                    onChangePin = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Cancelled prompt leaves biometric disabled
        composeRule.onNodeWithTag("security_biometric_switch").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(1, promptInvokedCount)
        assertFalse(securityManager.preferencesFlow.first().biometricEnabled)

        // Successful prompt enables biometric unlock
        shouldSucceed = true
        composeRule.onNodeWithTag("security_biometric_switch").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(2, promptInvokedCount)
        assertTrue(securityManager.preferencesFlow.first().biometricEnabled)
    }

    @Test
    fun `VerifyPinScreen unlocks with BiometricPrompt when enabled and available`() = runBlocking {
        securityManager.savePin("1357")
        securityManager.setBiometricEnabled(true)
        BiometricAuthHelper.testAvailabilityOverride = BiometricAvailability.AVAILABLE
        BiometricAuthHelper.testAuthHandlerOverride = { _, _, onSuccess, _, _ ->
            onSuccess()
        }

        var unlocked = false
        composeRule.setContent {
            RentBillBookTheme {
                VerifyPinScreen(
                    securityManager = securityManager,
                    expectedPinLength = 4,
                    biometricEnabled = true,
                    onUnlocked = { unlocked = true },
                    onRecoverWithGoogle = {}
                )
            }
        }
        composeRule.waitForIdle()
        assertTrue(unlocked)
    }

    @Test
    fun `CreatePinScreen with requireCurrentPinVerification requires current PIN before accepting new PIN`() {
        runBlocking { securityManager.savePin("1234") }
        var pinChanged = false

        composeRule.setContent {
            RentBillBookTheme {
                CreatePinScreen(
                    securityManager = securityManager,
                    requireCurrentPinVerification = true,
                    currentPinLength = 4,
                    onPinCreated = { pinChanged = true }
                )
            }
        }
        composeRule.waitForIdle()

        // Enter wrong current PIN -> stays on step 0, does not change PIN
        listOf("9", "9", "9", "9").forEach { composeRule.onNodeWithTag("pin_key_$it").performClick() }
        composeRule.onNodeWithTag("create_pin_submit").performClick()
        composeRule.waitUntil(timeoutMillis = 3_000L) {
            composeRule.onAllNodes(androidx.compose.ui.test.hasText("Incorrect", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()
        assertFalse(pinChanged)

        // Enter correct current PIN 1234 -> advances to step 1 (Enter New PIN)
        listOf("1", "2", "3", "4").forEach { composeRule.onNodeWithTag("pin_key_$it").performClick() }
        composeRule.onNodeWithTag("create_pin_submit").performClick()
        composeRule.waitUntil(timeoutMillis = 3_000L) {
            composeRule.onAllNodes(androidx.compose.ui.test.hasTestTag("pin_length_4")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()

        // Enter new PIN 5678
        listOf("5", "6", "7", "8").forEach { composeRule.onNodeWithTag("pin_key_$it").performClick() }
        composeRule.onNodeWithTag("create_pin_submit").performClick()
        composeRule.waitForIdle()

        // Confirm new PIN 5678
        listOf("5", "6", "7", "8").forEach { composeRule.onNodeWithTag("pin_key_$it").performClick() }
        composeRule.onNodeWithTag("create_pin_submit").performClick()
        composeRule.waitUntil(timeoutMillis = 3_000L) { pinChanged }

        assertTrue(pinChanged)
        assertEquals(
            PinSecurityManager.PinVerifyResult.Success,
            runBlocking { securityManager.verifyPin("5678") }
        )
    }

    @Test
    fun `PinSecurityManager shouldAutoLock enforces Immediate and minute-based timeout thresholds`() {
        val base = 1_764_300_000_000L
        assertFalse(PinSecurityManager.shouldAutoLock(0L, base, 0))
        assertTrue(PinSecurityManager.shouldAutoLock(base, base + 500L, 0))
        assertFalse(PinSecurityManager.shouldAutoLock(base, base + 59_000L, 1))
        assertTrue(PinSecurityManager.shouldAutoLock(base, base + 60_000L, 1))
        assertFalse(PinSecurityManager.shouldAutoLock(base, base + 599_000L, 10))
        assertTrue(PinSecurityManager.shouldAutoLock(base, base + 600_000L, 10))
    }

    @Test
    fun `DeviceManagementScreen displays real devices, prevents revoking current device, and revokes remote device with SyncQueue entry`() = runBlocking {
        val currentDevId = securityManager.getOrCreateDeviceId()
        val now = System.currentTimeMillis()
        db.landlordDao().upsertDevice(
            UserDeviceEntity(
                deviceId = currentDevId,
                landlordId = uid,
                deviceName = "Vivo V2168",
                platform = "ANDROID",
                registeredAt = now,
                lastActiveAt = now,
                lastSuccessfulSyncAt = now,
                status = "ACTIVE"
            )
        )
        db.landlordDao().upsertDevice(
            UserDeviceEntity(
                deviceId = "dev_remote_2",
                landlordId = uid,
                deviceName = "Samsung Galaxy S24",
                platform = "ANDROID",
                registeredAt = now - 86_400_000L,
                lastActiveAt = now - 3_600_000L,
                lastSuccessfulSyncAt = now - 3_600_000L,
                status = "ACTIVE"
            )
        )

        // Direct guard: revoking missing or current device must fail
        val missingRevoke = repository.revokeDevice(uid, "dev_missing")
        assertTrue(missingRevoke.isFailure)
        val currentRevoke = repository.revokeDevice(uid, currentDevId)
        assertTrue(currentRevoke.isFailure)

        composeRule.setContent {
            RentBillBookTheme {
                val liveState by viewModel.uiState.collectAsState()
                DeviceManagementScreen(
                    state = liveState,
                    viewModel = viewModel,
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("device_card_$currentDevId").assertIsDisplayed()
        composeRule.onNodeWithText("This Device").assertIsDisplayed()
        composeRule.onNodeWithTag("device_card_dev_remote_2").assertIsDisplayed()

        // Tap Remove on remote device and confirm
        composeRule.onNodeWithTag("revoke_device_dev_remote_2").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_revoke_device_button").performClick()
        composeRule.waitForIdle()
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        val revoked = db.landlordDao().getDevices(uid).firstOrNull { it.deviceId == "dev_remote_2" }
        assertEquals("REVOKED", revoked?.status)
        val queue = repository.observeSyncQueue(uid).first()
        assertTrue(queue.any { it.entityType == "DEVICE" && it.entityId == "dev_remote_2" && it.payload.contains("REVOKED") })
    }

    @Test
    fun `AppLanguageScreen switches between English, Hindi, and Marathi without losing business data`() = runBlocking {
        repository.saveProperty(uid, null, "Shree Heights", "Pune", "Residential", 5, 2, null, null).getOrThrow()

        composeRule.setContent {
            RentBillBookTheme {
                val liveState by viewModel.uiState.collectAsState()
                AppLanguageScreen(
                    state = liveState,
                    viewModel = viewModel,
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("lang_option_hi").performClick()
        composeRule.waitForIdle()
        assertEquals("hi", securityManager.preferencesFlow.first().languageCode)

        composeRule.onNodeWithTag("lang_option_mr").performClick()
        composeRule.waitForIdle()
        assertEquals("mr", securityManager.preferencesFlow.first().languageCode)

        composeRule.onNodeWithTag("lang_option_en").performClick()
        composeRule.waitForIdle()
        assertEquals("en", securityManager.preferencesFlow.first().languageCode)

        val props = db.propertyUnitDao().getProperties(uid)
        assertEquals(1, props.size)
        assertEquals("Shree Heights", props.first().propertyName)
    }

    @Test
    fun `NotificationsScreen groups by real calendar day boundaries and Mark All Read syncs unread records`() = runBlocking {
        val tz = TimeZone.getTimeZone("Asia/Kolkata")
        val cal = Calendar.getInstance(tz).apply {
            set(2026, Calendar.NOVEMBER, 28, 10, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val todayMs = cal.timeInMillis
        val yesterdayLateMs = Calendar.getInstance(tz).apply {
            set(2026, Calendar.NOVEMBER, 27, 23, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val earlierMs = Calendar.getInstance(tz).apply {
            set(2026, Calendar.NOVEMBER, 25, 14, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        assertEquals(DateUtils.NotificationDayBucket.TODAY, DateUtils.classifyNotificationDayBucket(todayMs, todayMs, tz))
        assertEquals(DateUtils.NotificationDayBucket.YESTERDAY, DateUtils.classifyNotificationDayBucket(yesterdayLateMs, todayMs, tz))
        assertEquals(DateUtils.NotificationDayBucket.EARLIER, DateUtils.classifyNotificationDayBucket(earlierMs, todayMs, tz))

        val now = System.currentTimeMillis()
        val oneDayAgo = now - 26L * 60L * 60L * 1000L
        val fourDaysAgo = now - 4L * 24L * 60L * 60L * 1000L

        db.documentNotificationSyncDao().upsertNotification(
            NotificationEntity("n_today", uid, "Monthly Bill Reminder", "Room 103 reading recorded", "BILL_REMINDER", "bill_1", false, now)
        )
        db.documentNotificationSyncDao().upsertNotification(
            NotificationEntity("n_yest", uid, "Payment Received", "₹2,000 from Mangesh", "PAYMENT_RECEIVED", "pay_1", false, oneDayAgo)
        )
        db.documentNotificationSyncDao().upsertNotification(
            NotificationEntity("n_old", uid, "Reading Reminder", "Please record reading for Room 101.", "READING_REMINDER", "rem_old", true, fourDaysAgo)
        )

        var openedEntityId: String? = null
        composeRule.setContent {
            RentBillBookTheme {
                val liveState by viewModel.uiState.collectAsState()
                NotificationsScreen(
                    state = liveState,
                    viewModel = viewModel,
                    onBack = {},
                    onOpenRelatedEntity = { openedEntityId = it.relatedEntityId }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("notifications_header_today").assertIsDisplayed()
        composeRule.onNodeWithTag("notification_card_n_today").performClick()
        composeRule.waitForIdle()
        assertEquals("bill_1", openedEntityId)

        // Tap Mark All Read and verify DB + SyncQueue
        composeRule.onNodeWithTag("notifications_mark_all_read").performClick()
        composeRule.waitForIdle()
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        val allNotifs = db.documentNotificationSyncDao().getNotifications(uid)
        assertTrue(allNotifs.all { it.isRead })
        val queue = repository.observeSyncQueue(uid).first()
        assertTrue(queue.any { it.entityType == "NOTIFICATION" && it.entityId == "n_yest" && it.payload.contains("\"read\":true") })
    }

    @Test
    fun `Backup v2 exports all tables without PIN secrets, validates landlord ownership, restores safely, and generates 6-sheet xlsx and PDF`() = runBlocking {
        val prop = repository.saveProperty(uid, null, "Jay Malhar & Co <Heights>", "Pune", "Residential", 4, 2, null, null).getOrThrow()
        val unit = repository.saveUnit(uid, null, prop.propertyId, "Room 101", "ROOM", "1st", 420_000L, 1200L, true, "M101", null).getOrThrow()
        val tenant = repository.saveTenant(uid, null, "Mangesh", "9876543210", "FAMILY", 3, null, null).getOrThrow()
        val tenancy = repository.createTenancy(
            landlordId = uid,
            propertyId = prop.propertyId,
            unitId = unit.unitId,
            tenantId = tenant.tenantId,
            moveInDate = "2026-08-01",
            monthlyRentPaise = 420_000L,
            electricityRatePaise = 1200L,
            initialMeterReading = 900L,
            depositAmountPaise = 840_000L,
            depositReceivedDate = "2026-08-01"
        ).getOrThrow()
        repository.recordMeterReading(uid, prop.propertyId, unit.unitId, 940L, "2026-09-01", null, false).getOrThrow()
        val bill = repository.generateIndividualBill(uid, tenancy.tenancyId, "2026-08").getOrThrow()
        repository.recordPayment(uid, bill.billId, 200_000L, "UPI", "2026-09-05", "UPI999", null).getOrThrow()

        // Create PIN and confirm PIN material is NEVER exported
        securityManager.savePin("7788")

        // Create v2 backup with recordTimestamp = false -> must NOT prematurely update lastBackupEpochMs
        val backupJson = repository.createJsonBackup(uid, recordTimestamp = false)
        assertEquals(0L, securityManager.preferencesFlow.first().lastBackupEpochMs)
        assertFalse(backupJson.contains("7788"))
        assertFalse(backupJson.contains("pinHash"))
        assertFalse(backupJson.contains("pinSalt"))

        val root = JSONObject(backupJson)
        assertEquals(2, root.getInt("backupVersion"))
        assertEquals(1, root.getJSONArray("properties").length())
        assertEquals(1, root.getJSONArray("units").length())
        assertEquals(1, root.getJSONArray("tenants").length())
        assertEquals(1, root.getJSONArray("tenancies").length())
        assertEquals(1, root.getJSONArray("meterReadings").length())
        assertEquals(1, root.getJSONArray("bills").length())
        assertEquals(1, root.getJSONArray("payments").length())
        assertEquals(1, root.getJSONArray("deposits").length())
        assertEquals(1, root.getJSONArray("receipts").length())

        // Inspect rejects corrupted JSON and wrong landlord ownership
        assertTrue(repository.inspectJsonBackup(uid, "{ not valid json").isFailure)
        val crossTenantCheck = repository.inspectJsonBackup(otherUid, backupJson)
        assertTrue(crossTenantCheck.isFailure)
        assertTrue(crossTenantCheck.exceptionOrNull() is SecurityException)

        // Inspect succeeds for owner with accurate counts
        val summary = repository.inspectJsonBackup(uid, backupJson).getOrThrow()
        assertEquals(2, summary.backupVersion)
        assertEquals(1, summary.propertiesCount)
        assertEquals(1, summary.billsCount)
        assertEquals(1, summary.paymentsCount)
        assertEquals(1, summary.depositsCount)

        // Wipe landlord data, then restore from JSON and verify complete restoration
        repository.clearAllBusinessData(uid).getOrThrow()
        assertEquals(0, db.propertyUnitDao().getProperties(uid).size)
        assertEquals(0, db.billingPaymentDao().getBills(uid).size)

        val restoreSummary = repository.restoreFromJsonBackup(uid, backupJson).getOrThrow()
        assertTrue(restoreSummary.contains("1 properties"))
        assertEquals(1, db.propertyUnitDao().getProperties(uid).size)
        assertEquals(1, db.propertyUnitDao().getAllUnits(uid).size)
        assertEquals(1, db.tenantTenancyDao().getTenants(uid).size)
        assertEquals(1, db.billingPaymentDao().getBills(uid).size)
        assertEquals(1, db.billingPaymentDao().getPayments(uid).size)
        assertEquals(1, db.tenantTenancyDao().observeDeposits(uid).first().size)

        // Re-restoring same backup does not duplicate existing IDs
        repository.restoreFromJsonBackup(uid, backupJson).getOrThrow()
        assertEquals(1, db.propertyUnitDao().getProperties(uid).size)
        assertEquals(1, db.billingPaymentDao().getBills(uid).size)

        // Verify genuine 6-sheet .xlsx export with XML escaping
        val xlsxFile = pdfService.generateExcelExport(
            bills = db.billingPaymentDao().getBills(uid),
            tenantsById = db.tenantTenancyDao().getTenants(uid).associateBy { it.tenantId },
            unitsById = db.propertyUnitDao().getAllUnits(uid).associateBy { it.unitId },
            properties = db.propertyUnitDao().getProperties(uid),
            tenancies = db.tenantTenancyDao().getTenancies(uid),
            payments = db.billingPaymentDao().getPayments(uid),
            deposits = db.tenantTenancyDao().observeDeposits(uid).first()
        )
        assertTrue(xlsxFile.exists() && xlsxFile.name.endsWith(".xlsx"))
        ZipFile(xlsxFile).use { zip ->
            assertNotNull(zip.getEntry("xl/workbook.xml"))
            assertNotNull(zip.getEntry("xl/worksheets/sheet1.xml"))
            assertNotNull(zip.getEntry("xl/worksheets/sheet2.xml"))
            assertNotNull(zip.getEntry("xl/worksheets/sheet3.xml"))
            assertNotNull(zip.getEntry("xl/worksheets/sheet4.xml"))
            assertNotNull(zip.getEntry("xl/worksheets/sheet5.xml"))
            assertNotNull(zip.getEntry("xl/worksheets/sheet6.xml"))
            val sheet3Xml = zip.getInputStream(zip.getEntry("xl/worksheets/sheet3.xml")).bufferedReader().readText()
            assertTrue(sheet3Xml.contains("Jay Malhar &amp; Co &lt;Heights&gt;"))
        }

        // Verify Financial Report PDF export creates a valid PDF file
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        val reportSummary = viewModel.monthlyFinancialSummary("2026-08")
        val pdfFile: File = pdfService.generateFinancialReportPdf(reportSummary, "Raj")
        assertTrue(pdfFile.exists() && pdfFile.length() > 100)
        val header = pdfFile.inputStream().use { it.readNBytes(5).decodeToString() }
        assertEquals("%PDF-", header)
    }

    @Test
    fun `BackupRestoreExportScreen renders all 3 cards and lets user switch export formats`() {
        composeRule.setContent {
            RentBillBookTheme {
                val liveState by viewModel.uiState.collectAsState()
                BackupRestoreExportScreen(
                    state = liveState,
                    viewModel = viewModel,
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("backup_data_card").assertIsDisplayed()
        composeRule.onNodeWithTag("restore_data_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("restore_data_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("export_data_card").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("export_format_excel").performScrollTo().performClick()
        composeRule.onNodeWithTag("export_format_json").performScrollTo().performClick()
        composeRule.onNodeWithTag("export_format_pdf").performScrollTo().performClick()
        composeRule.onNodeWithTag("export_selected_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `Clear All Data wipes only current landlord business tables and preserves other landlords and profile`() = runBlocking {
        val now = System.currentTimeMillis()
        db.landlordDao().upsert(LandlordEntity(uid, "Raj", "raj@rentbillbook.app", null, createdAt = now, updatedAt = now))
        db.landlordDao().upsert(LandlordEntity(otherUid, "Other", "other@rentbillbook.app", null, createdAt = now, updatedAt = now))
        repository.saveProperty(uid, null, "Owner Building", "Pune", "Residential", 2, 1, null, null).getOrThrow()
        repository.saveProperty(otherUid, null, "Other Building", "Mumbai", "Residential", 2, 1, null, null).getOrThrow()

        repository.clearAllBusinessData(uid).getOrThrow()

        assertEquals(0, db.propertyUnitDao().getProperties(uid).size)
        assertEquals(1, db.propertyUnitDao().getProperties(otherUid).size)
        assertNotNull(db.landlordDao().getLandlord(uid))
    }
}
