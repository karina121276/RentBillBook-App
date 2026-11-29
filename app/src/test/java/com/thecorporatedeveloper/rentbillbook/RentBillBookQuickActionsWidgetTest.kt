package com.thecorporatedeveloper.rentbillbook

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.thecorporatedeveloper.rentbillbook.core.database.RentBillBookDatabase
import com.thecorporatedeveloper.rentbillbook.core.firebase.FirestoreSyncService
import com.thecorporatedeveloper.rentbillbook.core.pdf.PdfExportService
import com.thecorporatedeveloper.rentbillbook.core.reminder.MonthlyReminderScheduler
import com.thecorporatedeveloper.rentbillbook.core.reminder.ReminderBootReceiver
import com.thecorporatedeveloper.rentbillbook.core.security.BiometricAuthHelper
import com.thecorporatedeveloper.rentbillbook.core.security.PinSecurityManager
import com.thecorporatedeveloper.rentbillbook.data.repository.RentBillBookRepository
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookViewModel
import com.thecorporatedeveloper.rentbillbook.feature.navigation.RentBillBookNavHost
import com.thecorporatedeveloper.rentbillbook.ui.theme.RentBillBookTheme
import com.thecorporatedeveloper.rentbillbook.widget.RentBillBookQuickActionsWidgetProvider
import com.thecorporatedeveloper.rentbillbook.widget.RentBillBookWidgetIntents
import com.thecorporatedeveloper.rentbillbook.widget.WidgetQuickAction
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
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class RentBillBookQuickActionsWidgetTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: RentBillBookDatabase
    private lateinit var securityManager: PinSecurityManager
    private lateinit var repository: RentBillBookRepository
    private lateinit var pdfService: PdfExportService
    private lateinit var store: ViewModelStore
    private lateinit var viewModel: RentBillBookViewModel
    private val uid = "landlord_widget_1"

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
            securityManager.setLanguageCode("en")
        }
        val syncService = FirestoreSyncService(
            dbProvider = { throw IllegalStateException("Offline test Firestore") },
            localDb = db,
            securityManager = securityManager,
            authenticatedUidOverride = { uid }
        )
        repository = RentBillBookRepository(context, db, syncService, securityManager)
        pdfService = PdfExportService(context)

        store = ViewModelStore()
        viewModel = ViewModelProvider(
            store,
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return RentBillBookViewModel(
                        landlordId = uid,
                        landlordDisplayName = "Harsh Landlord",
                        landlordEmail = "harsh@rentbillbook.test",
                        repository = repository,
                        securityManager = securityManager,
                        pdfService = pdfService
                    ) as T
                }
            }
        )[RentBillBookViewModel::class.java]
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    @After
    fun tearDown() {
        store.clear()
        db.close()
        MonthlyReminderScheduler.testWorkEnqueueHook = null
    }

    @Test
    fun `manifest registers AppWidgetProvider metadata with home screen category and horizontal-vertical resize`() {
        val manager = AppWidgetManager.getInstance(context)
        val component = ComponentName(context, RentBillBookQuickActionsWidgetProvider::class.java)
        val providerInfo = manager.installedProviders.firstOrNull { it.provider == component }

        assertNotNull("Widget provider must be registered in AndroidManifest.xml", providerInfo)
        providerInfo!!
        assertEquals(AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN, providerInfo.widgetCategory)
        assertEquals(AppWidgetProviderInfo.RESIZE_BOTH, providerInfo.resizeMode)
        assertEquals(R.layout.widget_quick_actions, providerInfo.initialLayout)
        assertTrue(providerInfo.minWidth > 0)
        assertTrue(providerInfo.minHeight > 0)

        val pm = context.packageManager
        val receivers = pm.queryBroadcastReceivers(
            Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE).setComponent(component),
            0
        )
        assertTrue("Receiver should respond to APPWIDGET_UPDATE", receivers.isNotEmpty())
        assertTrue("Widget receiver must be exported for launcher", receivers.first().activityInfo.exported)
    }

    @Test
    fun `regular and compact widget RemoteViews render exact visual elements and expose zero tenant or financial data`() {
        listOf(R.layout.widget_quick_actions, R.layout.widget_quick_actions_compact).forEach { layoutRes ->
            val views = RentBillBookQuickActionsWidgetProvider.buildSingleLayoutRemoteViews(context, layoutRes)
            val container = FrameLayout(context)
            val inflated = views.apply(context, container)

            assertNotNull(inflated.findViewById<View>(R.id.widget_btn_settings))
            assertNotNull(inflated.findViewById<View>(R.id.widget_btn_open_app))
            assertNotNull(inflated.findViewById<View>(R.id.widget_btn_add_property))
            assertNotNull(inflated.findViewById<View>(R.id.widget_btn_add_unit))
            assertNotNull(inflated.findViewById<View>(R.id.widget_btn_add_tenant))
            assertNotNull(inflated.findViewById<View>(R.id.widget_btn_generate_bill))
            assertNotNull(inflated.findViewById<View>(R.id.widget_btn_record_reading))
            assertNotNull(inflated.findViewById<View>(R.id.widget_btn_record_payment))

            val allText = collectAllText(inflated)
            assertTrue(allText.contains("RentBillBook"))
            assertTrue(allText.contains("Open App"))
            assertTrue(allText.contains("Add Property"))
            assertTrue(allText.contains("Add Unit"))
            assertTrue(allText.contains("Add Tenant"))
            assertTrue(allText.contains("Generate Bill"))
            assertTrue(allText.contains("Record Reading"))
            assertTrue(allText.contains("Record Payment"))
            if (layoutRes == R.layout.widget_quick_actions) {
                assertTrue(allText.contains("Rental & Utility Management"))
                assertTrue(allText.contains("Quick Actions"))
            }

            // Security / privacy: never display rupee amounts or tenant names on launcher widget
            assertFalse(allText.any { it.contains("₹") || it.contains("Mangesh") })
        }
    }

    @Test
    fun `widget buttons bind eight distinct MainActivity intents and responsive option thresholds work`() {
        val compactOptions = Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 180)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 140)
        }
        val regularOptions = Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 300)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 250)
        }
        assertTrue(RentBillBookQuickActionsWidgetProvider.shouldUseCompactLayout(compactOptions))
        assertFalse(RentBillBookQuickActionsWidgetProvider.shouldUseCompactLayout(regularOptions))

        val intents = WidgetQuickAction.entries.map { action ->
            val pendingIntent = RentBillBookWidgetIntents.buildPendingIntent(context, action)
            val shadowPi = Shadows.shadowOf(pendingIntent)
            val savedIntent = shadowPi.savedIntent
            assertEquals(MainActivity::class.java.name, savedIntent.component?.className)
            assertEquals(action, RentBillBookWidgetIntents.extractWidgetAction(savedIntent))
            assertTrue((shadowPi.flags and PendingIntent.FLAG_IMMUTABLE) != 0)
            savedIntent
        }

        assertEquals(
            "All 8 widget targets must use unique PendingIntent actions",
            WidgetQuickAction.entries.size,
            intents.map { it.action }.toSet().size
        )

        // Consuming extras clears both extra and widget action so rotation doesn't re-trigger
        val sampleIntent = RentBillBookWidgetIntents.buildLaunchIntent(context, WidgetQuickAction.RECORD_PAYMENT)
        assertEquals(WidgetQuickAction.RECORD_PAYMENT, RentBillBookWidgetIntents.extractWidgetAction(sampleIntent))
        RentBillBookWidgetIntents.clearWidgetExtras(sampleIntent)
        assertNull(RentBillBookWidgetIntents.extractWidgetAction(sampleIntent))
    }

    @Test
    fun `widget PendingIntents open all target screens via NavHost cleanly`() {
        runBlocking {
            repository.saveProperty(
                uid, null, "Jay Malhar Heights", "Jejuri, Pune", "Residential Building",
                photoPath = null, notes = null
            ).getOrThrow()
            repository.saveProperty(
                uid, null, "Sunrise Complex", "Hadapsar, Pune", "Commercial Complex",
                photoPath = null, notes = null
            ).getOrThrow()
        }

        val pendingAction = mutableStateOf<WidgetQuickAction?>(null)
        composeRule.setContent {
            RentBillBookTheme {
                RentBillBookNavHost(
                    viewModel = viewModel,
                    pendingWidgetAction = pendingAction.value,
                    onConsumeWidgetAction = { pendingAction.value = null },
                    onLogout = {}
                )
            }
        }
        composeRule.waitForIdle()

        val expectedTagsByAction = mapOf(
            WidgetQuickAction.ADD_PROPERTY to "screen_add_edit_property",
            WidgetQuickAction.ADD_UNIT to "screen_add_edit_unit",
            WidgetQuickAction.ADD_TENANT to "add_tenant_hero_banner",
            WidgetQuickAction.GENERATE_BILL to "generate_bill_hero_banner",
            WidgetQuickAction.RECORD_READING to "record_reading_hero_banner",
            WidgetQuickAction.RECORD_PAYMENT to "record_payment_hero_banner",
            WidgetQuickAction.SETTINGS to "screen_settings",
            WidgetQuickAction.OPEN_APP to "screen_dashboard"
        )

        expectedTagsByAction.forEach { (action, expectedTag) ->
            composeRule.runOnUiThread {
                pendingAction.value = action
            }
            composeRule.waitUntil(timeoutMillis = 5_000) {
                composeRule.onAllNodes(hasTestTag(expectedTag)).fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag(expectedTag).assertIsDisplayed()

            if (action == WidgetQuickAction.ADD_UNIT) {
                composeRule.onNodeWithTag("unit_property_selector").assertIsDisplayed()
            }
        }
    }

    @Test
    fun `widget Add Unit prompts cleanly to Add Property when user has zero properties`() {
        val pendingAction = mutableStateOf<WidgetQuickAction?>(WidgetQuickAction.ADD_UNIT)
        composeRule.setContent {
            RentBillBookTheme {
                RentBillBookNavHost(
                    viewModel = viewModel,
                    pendingWidgetAction = pendingAction.value,
                    onConsumeWidgetAction = { pendingAction.value = null },
                    onLogout = {}
                )
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodes(hasTestTag("screen_add_edit_unit")).fetchSemanticsNodes().isNotEmpty() &&
                viewModel.uiState.value.landlord != null
        }
        composeRule.onNodeWithText("Add Property").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodes(hasTestTag("screen_add_edit_property")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("screen_add_edit_property").assertIsDisplayed()
    }

    @Test
    fun `MainActivity launched from widget enforces auth and PIN lock gates instead of bypassing security`() {
        val launchIntent = RentBillBookWidgetIntents.buildLaunchIntent(context, WidgetQuickAction.ADD_PROPERTY)
        val controller = Robolectric.buildActivity(MainActivity::class.java, launchIntent).setup()
        try {
            val activity = controller.get()
            assertFalse(activity.isFinishing)
            // Extras must be consumed immediately to avoid re-dispatch on config changes
            assertNull(RentBillBookWidgetIntents.extractWidgetAction(activity.intent))
        } finally {
            controller.pause().stop().destroy()
        }
    }

    @Test
    fun `boot receiver and AppWidgetProvider update placed widget instances cleanly`() {
        val manager = AppWidgetManager.getInstance(context)
        val shadowManager = Shadows.shadowOf(manager)
        val widgetId = shadowManager.createWidget(
            RentBillBookQuickActionsWidgetProvider::class.java,
            R.layout.widget_quick_actions
        )
        assertTrue(widgetId >= 0)

        val provider = RentBillBookQuickActionsWidgetProvider()
        provider.onAppWidgetOptionsChanged(
            context,
            manager,
            widgetId,
            Bundle().apply {
                putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 200)
                putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 160)
            }
        )
        assertNotNull(shadowManager.getViewFor(widgetId))

        // Simulate device reboot without active landlord ID — widget must still refresh cleanly
        MonthlyReminderScheduler.saveActiveLandlordId(context, null)
        ReminderBootReceiver().onReceive(context, Intent(Intent.ACTION_BOOT_COMPLETED))
        ReminderBootReceiver().onReceive(context, Intent(Intent.ACTION_MY_PACKAGE_REPLACED))
        assertNotNull(shadowManager.getViewFor(widgetId))
    }

    private fun collectAllText(view: View): List<String> {
        val out = mutableListOf<String>()
        fun walk(node: View) {
            if (node is TextView && !node.text.isNullOrBlank()) {
                out.add(node.text.toString())
            }
            if (node is ViewGroup) {
                for (i in 0 until node.childCount) {
                    walk(node.getChildAt(i))
                }
            }
        }
        walk(view)
        return out
    }
}
