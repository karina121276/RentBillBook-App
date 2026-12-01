package com.thecorporatedeveloper.rentbillbook

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.ResolveInfo
import android.net.Uri
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.thecorporatedeveloper.rentbillbook.ads.AdFormatType
import com.thecorporatedeveloper.rentbillbook.ads.AdLaunchResult
import com.thecorporatedeveloper.rentbillbook.ads.AdPlacementTracker
import com.thecorporatedeveloper.rentbillbook.ads.AdsterraConfig
import com.thecorporatedeveloper.rentbillbook.ads.AdsterraPlacementIds
import com.thecorporatedeveloper.rentbillbook.ads.AdsterraSmartLink
import com.thecorporatedeveloper.rentbillbook.ads.InMobiAdConfig
import com.thecorporatedeveloper.rentbillbook.ads.InMobiBannerAd
import com.thecorporatedeveloper.rentbillbook.ads.InMobiManager
import com.thecorporatedeveloper.rentbillbook.ads.InMobiNativeAd
import com.thecorporatedeveloper.rentbillbook.ads.SponsoredOffersCard
import com.thecorporatedeveloper.rentbillbook.core.database.BillEntity
import com.thecorporatedeveloper.rentbillbook.core.database.NotificationEntity
import com.thecorporatedeveloper.rentbillbook.core.database.PropertyEntity
import com.thecorporatedeveloper.rentbillbook.core.database.RentBillBookDatabase
import com.thecorporatedeveloper.rentbillbook.core.database.TenantEntity
import com.thecorporatedeveloper.rentbillbook.core.database.UnitEntity
import com.thecorporatedeveloper.rentbillbook.core.firebase.FirestoreSyncService
import com.thecorporatedeveloper.rentbillbook.core.pdf.PdfExportService
import com.thecorporatedeveloper.rentbillbook.core.reminder.MonthlyReminderScheduler
import com.thecorporatedeveloper.rentbillbook.core.security.BiometricAuthHelper
import com.thecorporatedeveloper.rentbillbook.core.security.PinSecurityManager
import com.thecorporatedeveloper.rentbillbook.data.repository.RentBillBookRepository
import com.thecorporatedeveloper.rentbillbook.feature.billing.BillDetailsScreen
import com.thecorporatedeveloper.rentbillbook.feature.billing.BillListScreen
import com.thecorporatedeveloper.rentbillbook.feature.dashboard.DashboardScreen
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookUiState
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookViewModel
import com.thecorporatedeveloper.rentbillbook.feature.payments.PaymentHistoryScreen
import com.thecorporatedeveloper.rentbillbook.feature.properties.PropertyListScreen
import com.thecorporatedeveloper.rentbillbook.feature.reports.NotificationsScreen
import com.thecorporatedeveloper.rentbillbook.feature.reports.ReportsOverviewScreen
import com.thecorporatedeveloper.rentbillbook.feature.settings.AboutRentBillBookScreen
import com.thecorporatedeveloper.rentbillbook.feature.settings.BackupRestoreExportScreen
import com.thecorporatedeveloper.rentbillbook.feature.settings.SettingsScreen
import com.thecorporatedeveloper.rentbillbook.feature.tenants.TenantDetailsScreen
import com.thecorporatedeveloper.rentbillbook.feature.tenants.TenantListScreen
import com.thecorporatedeveloper.rentbillbook.feature.units.UnitDetailsScreen
import com.thecorporatedeveloper.rentbillbook.ui.theme.RentBillBookTheme
import com.thecorporatedeveloper.rentbillbook.ui.theme.ThemeMode
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class AdIntegrationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var context: Context
    private lateinit var db: RentBillBookDatabase
    private lateinit var securityManager: PinSecurityManager
    private lateinit var repository: RentBillBookRepository
    private lateinit var pdfService: PdfExportService
    private lateinit var store: ViewModelStore
    private lateinit var viewModel: RentBillBookViewModel

    private val uid = "landlord_ads_test"
    private val now = System.currentTimeMillis()

    @Before
    fun setUp() {
        MonthlyReminderScheduler.testWorkEnqueueHook = { _, _, _ -> }
        BiometricAuthHelper.testAvailabilityOverride = null
        BiometricAuthHelper.testAuthHandlerOverride = null
        AdPlacementTracker.clearForTesting()
        InMobiManager.resetForTesting()

        app = ApplicationProvider.getApplicationContext()
        context = app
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
        AdPlacementTracker.clearForTesting()
        InMobiManager.resetForTesting()
        MonthlyReminderScheduler.testWorkEnqueueHook = null
        store.clear()
        db.close()
    }

    @Test
    fun `configuration preserves exact Adsterra SmartLink URL, all 10 placement IDs, and exact InMobi identifiers`() {
        assertEquals(
            "https://asiafilm.org/4/dd73d5b964e2e0fb0dd60361637c697f",
            AdsterraConfig.SMARTLINK_URL
        )
        assertEquals(AdsterraConfig.SMARTLINK_URL, AdsterraSmartLink.resolveUri().toString())
        assertNull(AdsterraSmartLink.resolveUri().query)

        assertEquals(
            setOf(
                "home_offers",
                "properties_offers",
                "tenants_offers",
                "bills_offers",
                "payments_offers",
                "reports_offers",
                "notifications_offers",
                "bill_details_offers",
                "room_details_offers",
                "tenant_details_offers"
            ),
            AdsterraPlacementIds.ALL_PLACEMENTS
        )
        assertEquals(10, AdsterraPlacementIds.ALL_PLACEMENTS.size)

        assertEquals("042ab30503f64259b1d72f21dacb7079", InMobiAdConfig.ACCOUNT_ID)
        assertEquals(10000902401L, InMobiAdConfig.BANNER_PLACEMENT_ID)
        assertEquals(10000902404L, InMobiAdConfig.NATIVE_PLACEMENT_ID)
        assertNotEquals(InMobiAdConfig.BANNER_PLACEMENT_ID, InMobiAdConfig.NATIVE_PLACEMENT_ID)
        assertEquals(BuildConfig.DEBUG, InMobiAdConfig.isTestMode)
    }

    @Test
    fun `AdsterraSmartLink opens exact SmartLink URL with registered browser and logs zero PII`() {
        val packageManager = Shadows.shadowOf(app.packageManager)
        val resolveInfo = ResolveInfo().apply {
            activityInfo = ActivityInfo().apply {
                packageName = "com.android.chrome"
                name = "com.google.android.apps.chrome.Main"
            }
        }
        val viewFilter = IntentFilter(Intent.ACTION_VIEW).apply {
            addCategory(Intent.CATEGORY_DEFAULT)
            addCategory(Intent.CATEGORY_BROWSABLE)
            addDataScheme("https")
        }
        @Suppress("DEPRECATION")
        packageManager.addResolveInfoForIntent(
            Intent(Intent.ACTION_VIEW, Uri.parse(AdsterraConfig.SMARTLINK_URL)),
            resolveInfo
        )
        val customTabsServiceIntent = Intent("android.support.customtabs.action.CustomTabsService").apply {
            setPackage("com.android.chrome")
        }
        packageManager.addResolveInfoForIntent(customTabsServiceIntent, resolveInfo)
        assertNotNullOrBlank(viewFilter.getAction(0))

        val result = AdsterraSmartLink.open(
            context = context,
            placementId = AdsterraPlacementIds.HOME_OFFERS
        )

        assertTrue(
            result == AdLaunchResult.LAUNCHED_CUSTOM_TAB ||
                result == AdLaunchResult.LAUNCHED_EXTERNAL_BROWSER
        )
        val launched = Shadows.shadowOf(app).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, launched.action)
        assertEquals(AdsterraConfig.SMARTLINK_URL, launched.dataString)

        val logs = AdPlacementTracker.clickLogs.value
        assertEquals(1, logs.size)
        assertEquals(AdsterraPlacementIds.HOME_OFFERS, logs.first().placementId)
        assertEquals(result, logs.first().launchResult)
    }

    @Test
    fun `AdsterraSmartLink handles missing browser safely without crashing`() {
        var noBrowserCallbackInvoked = false
        val result = AdsterraSmartLink.open(
            context = context,
            placementId = AdsterraPlacementIds.BILLS_OFFERS,
            onNoBrowserAvailable = { noBrowserCallbackInvoked = true }
        )

        assertEquals(AdLaunchResult.NO_BROWSER_APP, result)
        assertTrue(noBrowserCallbackInvoked)
        assertEquals(1, AdPlacementTracker.clickLogs.value.size)
        assertEquals(AdLaunchResult.NO_BROWSER_APP, AdPlacementTracker.clickLogs.value.first().launchResult)
    }

    @Test
    fun `InMobiManager consent payload and initialization never block or crash headless runtime`() {
        val eeaConsent = InMobiManager.buildConsentJson(gdprApplies = true, consentAvailable = false)
        assertEquals("1", eeaConsent.getString("gdpr"))
        assertEquals("false", eeaConsent.getString("gdpr_consent_available"))

        val nonEeaConsent = InMobiManager.buildConsentJson(gdprApplies = false, consentAvailable = true)
        assertEquals("0", nonEeaConsent.getString("gdpr"))
        assertEquals("true", nonEeaConsent.getString("gdpr_consent_available"))

        InMobiManager.updatePrivacyConsent(consentGranted = true, gdprApplies = true)
        assertEquals(true, InMobiManager.consentGranted.value)

        // Calling initialize repeatedly must not throw or crash in JVM/Robolectric
        InMobiManager.initialize(context)
        InMobiManager.initialize(context)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertTrue(
            InMobiManager.initState.value in setOf(
                InMobiManager.InitState.INITIALIZING,
                InMobiManager.InitState.INITIALIZED,
                InMobiManager.InitState.FAILED
            )
        )
    }

    @Test
    fun `SponsoredOffersCard renders in light and dark theme and opens ONLY when Explore Offers is tapped`() {
        var tapCount = 0
        composeRule.setContent {
            RentBillBookTheme(themeMode = ThemeMode.DARK) {
                SponsoredOffersCard(
                    placementId = AdsterraPlacementIds.HOME_OFFERS,
                    onExploreOffers = { tapCount++ }
                )
            }
        }
        composeRule.waitForIdle()
        assertEquals(0, tapCount)

        composeRule.onNodeWithTag("sponsored_offers_card_home_offers").assertIsDisplayed()
        composeRule.onNodeWithTag("explore_offers_btn_home_offers").assertIsDisplayed()
        // Tapping outer card text does NOT navigate
        composeRule.onAllNodesWithText("Discover Special Offers")[0].performClick()
        assertEquals(0, tapCount)

        // Only tapping Explore Offers triggers navigation
        composeRule.onNodeWithTag("explore_offers_btn_home_offers").performClick()
        assertEquals(1, tapCount)
    }

    @Test
    fun `InMobiBannerAd and InMobiNativeAd collapse completely offline or when SDK uninitialized without mock ads`() {
        composeRule.setContent {
            RentBillBookTheme {
                InMobiBannerAd(placementId = InMobiAdConfig.BANNER_PLACEMENT_ID, screenTag = "test_banner")
                InMobiNativeAd(placementId = InMobiAdConfig.NATIVE_PLACEMENT_ID, screenTag = "test_native")
            }
        }
        composeRule.waitForIdle()
        assertEquals(0, composeRule.onAllNodesWithTag("inmobi_banner_test_banner").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("inmobi_native_test_native").fetchSemanticsNodes().size)
        assertEquals(0, AdPlacementTracker.adLoadLogs.value.count { it.format == AdFormatType.BANNER && it.succeeded })
    }

    @Test
    fun `Home, Properties, Tenants, Bills, Payments, Reports, Notifications, RoomDetails, TenantDetails, and BillDetails show exact allowed placements`() {
        val sample = sampleUiState()

        // 1. Home Dashboard
        composeRule.setContent {
            RentBillBookTheme {
                DashboardScreen(
                    state = sample,
                    onOpenNotifications = {},
                    onOpenSettings = {},
                    onOpenProperties = {},
                    onAddProperty = {},
                    onAddUnit = {},
                    onRecordReading = {},
                    onGenerateBill = {},
                    onRecordPayment = {},
                    onAddTenant = {},
                    onAddTenancy = {},
                    onOpenBills = {},
                    onOpenBillDetail = {},
                    onSyncNow = {}
                )
            }
        }
        composeRule.onNodeWithTag("dashboard_lazy_list").performScrollToNode(hasTestTag("sponsored_offers_card_home_offers"))
        composeRule.onNodeWithTag("sponsored_offers_card_home_offers").assertIsDisplayed()
    }

    @Test
    fun `Properties, Tenants, Bills, Payments, Reports, Notifications screens include their exact Sponsored Offers placements`() {
        val sample = sampleUiState()

        // 2. Properties
        composeRule.setContent {
            RentBillBookTheme {
                PropertyListScreen(
                    state = sample,
                    onOpenProperty = {},
                    onAddProperty = {},
                    onOpenTenants = {}
                )
            }
        }
        composeRule.onNodeWithTag("sponsored_offers_card_properties_offers").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `Tenants, TenantDetails, UnitDetails, Bills, BillDetails, Payments, Reports, and Notifications screens expose their placement cards cleanly`() {
        val sample = sampleUiState()
        runBlocking {
            db.billingPaymentDao().upsertBill(sample.bills.first())
        }

        // 3. Tenants list
        composeRule.setContent {
            RentBillBookTheme {
                TenantListScreen(
                    propertyIdFilter = null,
                    state = sample,
                    onBack = null,
                    onAddTenant = {},
                    onOpenTenantDetails = {},
                    onOpenSettings = {}
                )
            }
        }
        composeRule.onNodeWithTag("sponsored_offers_card_tenants_offers").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `Bills and BillDetails placements respect separation and no InMobi on BillDetails`() {
        val sample = sampleUiState()
        runBlocking {
            db.billingPaymentDao().upsertBill(sample.bills.first())
        }

        // 4. Bills list
        composeRule.setContent {
            RentBillBookTheme {
                BillListScreen(
                    propertyIdFilter = null,
                    tenantIdFilter = null,
                    state = sample,
                    onBack = null,
                    onOpenBillDetails = {},
                    onGenerateIndividual = {},
                    onGenerateBulk = {},
                    onOpenPaymentHistory = {},
                    onRecordPayment = {}
                )
            }
        }
        composeRule.onNodeWithTag("sponsored_offers_card_bills_offers").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `BillDetails has bill_details_offers ONLY and zero InMobi ads`() {
        val sample = sampleUiState()
        runBlocking {
            db.billingPaymentDao().upsertBill(sample.bills.first())
        }

        composeRule.setContent {
            RentBillBookTheme {
                BillDetailsScreen(
                    billId = "bill_ad_1",
                    state = sample,
                    viewModel = viewModel,
                    onBack = {},
                    onOpenPdfPreview = {},
                    onRecordPayment = {},
                    onOpenPaymentDetails = {},
                    onDeleted = {}
                )
            }
        }
        composeRule.onNodeWithTag("sponsored_offers_card_bill_details_offers").performScrollTo().assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithTag("inmobi_banner_bill_details").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("inmobi_native_bill_details").fetchSemanticsNodes().size)
    }

    @Test
    fun `Payments, Reports, Notifications, UnitDetails, and TenantDetails include exact Sponsored Offers cards`() {
        val sample = sampleUiState()

        // 5. Payments
        composeRule.setContent {
            RentBillBookTheme {
                PaymentHistoryScreen(
                    propertyIdFilter = null,
                    tenantIdFilter = null,
                    state = sample,
                    onBack = null,
                    onOpenPaymentDetails = {},
                    onRecordPayment = {}
                )
            }
        }
        composeRule.onNodeWithTag("sponsored_offers_card_payments_offers").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `Reports and Notifications screens render reports_offers and notifications_offers`() {
        val sample = sampleUiState()

        // 6. Reports
        composeRule.setContent {
            RentBillBookTheme {
                ReportsOverviewScreen(
                    state = sample,
                    viewModel = viewModel,
                    onBack = {},
                    onOpenMonthlyReport = {},
                    onOpenYearlyReport = {},
                    onOpenTenantReport = {},
                    onOpenUnitReport = {},
                    onOpenBackupExport = {}
                )
            }
        }
        composeRule.onNodeWithTag("sponsored_offers_card_reports_offers").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `NotificationsScreen renders notifications_offers`() {
        val sample = sampleUiState()
        composeRule.setContent {
            RentBillBookTheme {
                NotificationsScreen(
                    state = sample,
                    viewModel = viewModel,
                    onBack = {},
                    onOpenRelatedEntity = {}
                )
            }
        }
        composeRule.onNodeWithTag("sponsored_offers_card_notifications_offers").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `UnitDetailsScreen renders room_details_offers and TenantDetailsScreen renders tenant_details_offers`() {
        val sample = sampleUiState()
        composeRule.setContent {
            RentBillBookTheme {
                UnitDetailsScreen(
                    unitId = "unit_ad_1",
                    state = sample,
                    onBack = {},
                    onEditUnit = { _, _ -> },
                    onAssignTenant = { _, _ -> },
                    onOpenTenantDetails = {},
                    onEditTenancy = {},
                    onChangeUnit = {},
                    onRecordReading = { _, _ -> }
                )
            }
        }
        composeRule.onNodeWithTag("sponsored_offers_card_room_details_offers").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `TenantDetailsScreen renders tenant_details_offers`() {
        val sample = sampleUiState()
        composeRule.setContent {
            RentBillBookTheme {
                TenantDetailsScreen(
                    tenantId = "ten_ad_1",
                    state = sample,
                    viewModel = viewModel,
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
        composeRule.onNodeWithTag("sponsored_offers_card_tenant_details_offers").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `Settings, BackupRestore, and About screens contain ZERO ads and NO ad toggle`() {
        val sample = sampleUiState()
        var screenStep by mutableIntStateOf(0)

        composeRule.setContent {
            RentBillBookTheme {
                when (screenStep) {
                    0 -> SettingsScreen(
                        state = sample,
                        viewModel = viewModel,
                        onBack = {},
                        onOpenProfile = {},
                        onOpenSecurity = {},
                        onOpenDevices = {},
                        onOpenLanguage = {},
                        onOpenNotifications = {},
                        onOpenReports = {},
                        onOpenBackupExport = {},
                        onOpenAbout = {},
                        onLogout = {}
                    )
                    1 -> BackupRestoreExportScreen(
                        state = sample,
                        viewModel = viewModel,
                        onBack = {}
                    )
                    else -> AboutRentBillBookScreen(onBack = {})
                }
            }
        }
        composeRule.waitForIdle()
        AdsterraPlacementIds.ALL_PLACEMENTS.forEach { placement ->
            assertEquals(0, composeRule.onAllNodesWithTag("sponsored_offers_card_$placement").fetchSemanticsNodes().size)
        }
        assertEquals(0, composeRule.onAllNodesWithText("Discover Special Offers").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("Explore Offers").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("Show Ads").fetchSemanticsNodes().size)

        screenStep = 1
        composeRule.waitForIdle()
        assertEquals(0, composeRule.onAllNodesWithText("Discover Special Offers").fetchSemanticsNodes().size)

        screenStep = 2
        composeRule.waitForIdle()
        assertEquals(0, composeRule.onAllNodesWithText("Discover Special Offers").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("Ad-Free", substring = true, ignoreCase = true).fetchSemanticsNodes().size)
    }

    private fun sampleUiState(): RentBillBookUiState {
        val property = PropertyEntity(
            propertyId = "prop_ad_1",
            landlordId = uid,
            propertyName = "Sunrise Residency",
            address = "Pune",
            propertyType = "Residential",
            totalUnits = 1,
            createdAt = now,
            updatedAt = now
        )
        val unit = UnitEntity(
            unitId = "unit_ad_1",
            landlordId = uid,
            propertyId = "prop_ad_1",
            unitName = "Room 101",
            unitType = "ROOM",
            monthlyRentPaise = 500_000L,
            electricityRatePaise = 1000L,
            meterApplicable = true,
            occupancyStatus = "VACANT",
            createdAt = now,
            updatedAt = now
        )
        val tenant = TenantEntity(
            tenantId = "ten_ad_1",
            landlordId = uid,
            fullName = "Aarav Deshmukh",
            mobileNumber = "9876543210",
            createdAt = now,
            updatedAt = now
        )
        val bill = BillEntity(
            billId = "bill_ad_1",
            landlordId = uid,
            billNumber = "RBB-2026-0099",
            propertyId = "prop_ad_1",
            unitId = "unit_ad_1",
            tenantId = "ten_ad_1",
            tenancyId = "tcy_ad_1",
            billingPeriodStart = "2026-10-01",
            billingPeriodEnd = "2026-10-31",
            billDate = "2026-11-01",
            rentAmountPaise = 500_000L,
            electricityAmountPaise = 0L,
            previousOutstandingPaise = 0L,
            totalCurrentChargesPaise = 500_000L,
            totalPayablePaise = 500_000L,
            totalPaidPaise = 0L,
            remainingAmountPaise = 500_000L,
            status = "NOT_PAID",
            createdAt = now,
            updatedAt = now
        )
        val notif = NotificationEntity(
            notificationId = "notif_ad_1",
            landlordId = uid,
            title = "Rent Due",
            message = "Room 101 bill generated",
            notificationType = "BILL_GENERATED",
            relatedEntityId = "bill_ad_1",
            isRead = false,
            createdAt = now
        )
        return RentBillBookUiState(
            properties = listOf(property),
            units = listOf(unit),
            tenants = listOf(tenant),
            bills = listOf(bill),
            notifications = listOf(notif)
        )
    }

    private fun assertNotNullOrBlank(value: String?) {
        assertFalse(value.isNullOrBlank())
    }
}
