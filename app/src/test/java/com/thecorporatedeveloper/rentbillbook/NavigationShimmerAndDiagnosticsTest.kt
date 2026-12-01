package com.thecorporatedeveloper.rentbillbook

import android.app.Application
import android.content.Context
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.thecorporatedeveloper.rentbillbook.ads.AdDiagnosticEventType
import com.thecorporatedeveloper.rentbillbook.ads.AdDiagnosticsScreen
import com.thecorporatedeveloper.rentbillbook.ads.AdFormatType
import com.thecorporatedeveloper.rentbillbook.ads.AdPlacementTracker
import com.thecorporatedeveloper.rentbillbook.ads.InMobiAdConfig
import com.thecorporatedeveloper.rentbillbook.ads.InMobiManager
import com.thecorporatedeveloper.rentbillbook.core.database.RentBillBookDatabase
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
import com.thecorporatedeveloper.rentbillbook.feature.navigation.RentBillBookNavHost
import com.thecorporatedeveloper.rentbillbook.feature.payments.PaymentHistoryScreen
import com.thecorporatedeveloper.rentbillbook.feature.properties.PropertyListScreen
import com.thecorporatedeveloper.rentbillbook.feature.reports.NotificationsScreen
import com.thecorporatedeveloper.rentbillbook.feature.reports.ReportsOverviewScreen
import com.thecorporatedeveloper.rentbillbook.feature.settings.AboutRentBillBookScreen
import com.thecorporatedeveloper.rentbillbook.feature.tenants.TenantDetailsScreen
import com.thecorporatedeveloper.rentbillbook.feature.tenants.TenantListScreen
import com.thecorporatedeveloper.rentbillbook.feature.units.UnitDetailsScreen
import com.thecorporatedeveloper.rentbillbook.ui.theme.RentBillBookTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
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
class NavigationShimmerAndDiagnosticsTest {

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

    private val uid = "landlord_nav_shimmer_test"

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
    fun `shimmer displays ONLY during initial loading and vanishes immediately once Room emits empty or loaded state`() {
        val loadingState = RentBillBookUiState(isInitialLoading = true)
        val emptyLoadedState = RentBillBookUiState(isInitialLoading = false)
        var currentDashboardState by mutableStateOf(loadingState)
        var screenIndex by mutableIntStateOf(-1)

        val screenShimmers: List<Pair<String, @Composable () -> Unit>> = listOf(
            "shimmer_properties" to { PropertyListScreen(loadingState, {}, {}, {}) },
            "shimmer_tenants" to { TenantListScreen(null, loadingState, null, {}, {}, {}) },
            "shimmer_bills" to { BillListScreen(null, null, loadingState, null, {}, {}, {}, {}, {}) },
            "shimmer_payments" to { PaymentHistoryScreen(null, null, loadingState, null, {}, {}) },
            "shimmer_reports" to { ReportsOverviewScreen(loadingState, viewModel, {}, {}, {}, {}, {}, {}) },
            "shimmer_notifications" to { NotificationsScreen(loadingState, viewModel, {}, {}) },
            "shimmer_bill_details" to { BillDetailsScreen("b1", loadingState, viewModel, {}, {}, {}, {}, {}) },
            "shimmer_room_details" to { UnitDetailsScreen("u1", loadingState, {}, { _, _ -> }, { _, _ -> }, {}, {}, {}, { _, _ -> }) },
            "shimmer_tenant_details" to { TenantDetailsScreen("t1", loadingState, viewModel, {}, {}, {}, {}, {}, {}, {}, {}, { _, _ -> }, {}, {}, {}, { _, _ -> }) }
        )

        composeRule.setContent {
            RentBillBookTheme {
                if (screenIndex < 0) {
                    DashboardScreen(
                        state = currentDashboardState,
                        onOpenNotifications = {},
                        onOpenSettings = {},
                        onOpenProperties = {},
                        onRecordReading = {},
                        onGenerateBill = {},
                        onRecordPayment = {},
                        onAddTenant = {},
                        onAddTenancy = {},
                        onOpenBills = {},
                        onOpenBillDetail = {},
                        onSyncNow = {}
                    )
                } else {
                    screenShimmers[screenIndex].second()
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("shimmer_dashboard").assertIsDisplayed()

        // Empty loaded state immediately removes shimmer without blocking
        currentDashboardState = emptyLoadedState
        composeRule.waitForIdle()
        assertEquals(0, composeRule.onAllNodesWithTag("shimmer_dashboard").fetchSemanticsNodes().size)
        composeRule.onNodeWithTag("dashboard_lazy_list").assertIsDisplayed()

        // 2-10. Verify remaining 9 screens show their dedicated shimmer when isInitialLoading = true
        screenShimmers.forEachIndexed { idx, (tag, _) ->
            screenIndex = idx
            composeRule.waitForIdle()
            composeRule.onNodeWithTag(tag).assertIsDisplayed()
        }
    }

    @Test
    fun `error state renders gracefully with retry option when loadError is present`() {
        val errorState = RentBillBookUiState(
            isInitialLoading = false,
            loadError = "Database read error"
        )
        composeRule.setContent {
            RentBillBookTheme {
                DashboardScreen(
                    state = errorState,
                    onOpenNotifications = {},
                    onOpenSettings = {},
                    onOpenProperties = {},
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
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("error_dashboard").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("Database read error").fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun `bottom navigation switches smoothly across all 5 tabs and rapid tap guards duplicate pushes`() {
        composeRule.setContent {
            RentBillBookTheme {
                RentBillBookNavHost(
                    viewModel = viewModel,
                    onLogout = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Home is displayed
        composeRule.onNodeWithTag("dashboard_lazy_list").assertIsDisplayed()

        // Switch across Properties -> Tenants -> Bills -> Payments -> Home
        composeRule.onNodeWithTag("nav_tab_properties").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("screen_property_list").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_tab_tenants").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("screen_tenant_list").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_tab_bills").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("screen_bill_list").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_tab_payments").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("screen_payment_history").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_tab_home").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dashboard_lazy_list").assertIsDisplayed()

        // Rapid double-tap on Settings button should push Settings once and single back returns Home
        composeRule.onNodeWithTag("dashboard_settings_btn").performClick()
        composeRule.onNodeWithTag("dashboard_settings_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("screen_settings").assertIsDisplayed()
        // Settings has zero user ad toggle
        assertEquals(0, composeRule.onAllNodesWithText("Show Ads").fetchSemanticsNodes().size)

        // Single back press returns directly to Home
        composeRule.onNodeWithTag("settings_back_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dashboard_lazy_list").assertIsDisplayed()
    }

    @Test
    fun `diagnostic tracker distinguishes NO_FILL vs FAILED and AdDiagnosticsScreen displays sanitized telemetry`() {
        AdPlacementTracker.recordInitEvent(
            eventType = AdDiagnosticEventType.INMOBI_INIT_STARTED,
            status = "Initializing",
            message = "Starting SDK"
        )
        AdPlacementTracker.recordInMobiRequestStarted(
            format = AdFormatType.BANNER,
            placementId = InMobiAdConfig.BANNER_PLACEMENT_ID,
            screenTag = "bills"
        )
        AdPlacementTracker.recordInMobiOutcome(
            format = AdFormatType.BANNER,
            placementId = InMobiAdConfig.BANNER_PLACEMENT_ID,
            screenTag = "bills",
            succeeded = false,
            isNoFill = true,
            errorCode = "NO_FILL",
            detail = "NO_FILL: No ad returned"
        )
        AdPlacementTracker.recordInMobiRequestStarted(
            format = AdFormatType.NATIVE,
            placementId = InMobiAdConfig.NATIVE_PLACEMENT_ID,
            screenTag = "home"
        )
        AdPlacementTracker.recordInMobiOutcome(
            format = AdFormatType.NATIVE,
            placementId = InMobiAdConfig.NATIVE_PLACEMENT_ID,
            screenTag = "home",
            succeeded = false,
            isNoFill = false,
            errorCode = "NETWORK_UNREACHABLE",
            detail = "NETWORK_UNREACHABLE: Offline"
        )

        val logs = AdPlacementTracker.diagnosticLogs.value
        assertEquals(5, logs.size)
        assertEquals(AdDiagnosticEventType.BANNER_NO_FILL, logs[2].eventType)
        assertEquals(AdDiagnosticEventType.NATIVE_FAILED, logs[4].eventType)
        assertEquals("NO_FILL", AdPlacementTracker.lastBannerSnapshot.value.status)
        assertEquals("FAILED", AdPlacementTracker.lastNativeSnapshot.value.status)

        // Render hidden AdDiagnosticsScreen & verify 7-tap gesture from AboutRentBillBookScreen
        var diagnosticsOpened = false
        var showDiagnostics by mutableStateOf(false)
        composeRule.setContent {
            RentBillBookTheme {
                if (!showDiagnostics) {
                    AboutRentBillBookScreen(
                        onBack = {},
                        onOpenAdDiagnostics = { diagnosticsOpened = true }
                    )
                } else {
                    AdDiagnosticsScreen(onBack = {})
                }
            }
        }
        composeRule.waitForIdle()
        repeat(7) {
            composeRule.onNodeWithTag("about_version_badge").performClick()
        }
        assertTrue(diagnosticsOpened)

        showDiagnostics = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("screen_ad_diagnostics").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText(InMobiAdConfig.ACCOUNT_ID).fetchSemanticsNodes().isNotEmpty())
        assertTrue(composeRule.onAllNodesWithText(InMobiAdConfig.BANNER_PLACEMENT_ID.toString()).fetchSemanticsNodes().isNotEmpty())
        assertTrue(composeRule.onAllNodesWithText(InMobiAdConfig.NATIVE_PLACEMENT_ID.toString()).fetchSemanticsNodes().isNotEmpty())
        composeRule.onNodeWithTag("diag_test_banner_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("diag_test_native_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("diag_test_smartlink_btn").assertIsDisplayed()
    }
}
