package com.thecorporatedeveloper.rentbillbook

import android.content.Context
import android.content.res.Configuration
import android.os.Looper
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.core.graphics.ColorUtils
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.thecorporatedeveloper.rentbillbook.core.database.LandlordEntity
import com.thecorporatedeveloper.rentbillbook.core.database.RentBillBookDatabase
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbBottomNavigationBar
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbFormField
import com.thecorporatedeveloper.rentbillbook.core.firebase.FirestoreSyncService
import com.thecorporatedeveloper.rentbillbook.core.pdf.PdfExportService
import com.thecorporatedeveloper.rentbillbook.core.reminder.MonthlyReminderScheduler
import com.thecorporatedeveloper.rentbillbook.core.security.BiometricAuthHelper
import com.thecorporatedeveloper.rentbillbook.core.security.PinSecurityManager
import com.thecorporatedeveloper.rentbillbook.core.security.SecurityPreferences
import com.thecorporatedeveloper.rentbillbook.data.repository.RentBillBookRepository
import com.thecorporatedeveloper.rentbillbook.feature.dashboard.DashboardScreen
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookUiState
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookViewModel
import com.thecorporatedeveloper.rentbillbook.feature.navigation.RentBillBookNavHost
import com.thecorporatedeveloper.rentbillbook.feature.reports.ReportsOverviewScreen
import com.thecorporatedeveloper.rentbillbook.feature.settings.SettingsScreen
import com.thecorporatedeveloper.rentbillbook.feature.settings.ThemeAppearanceScreen
import com.thecorporatedeveloper.rentbillbook.ui.theme.RbbTheme
import com.thecorporatedeveloper.rentbillbook.ui.theme.RbbThemeColors
import com.thecorporatedeveloper.rentbillbook.ui.theme.RentBillBookTheme
import com.thecorporatedeveloper.rentbillbook.ui.theme.ThemeColorMath
import com.thecorporatedeveloper.rentbillbook.ui.theme.ThemeDefaults
import com.thecorporatedeveloper.rentbillbook.ui.theme.ThemeMode
import com.thecorporatedeveloper.rentbillbook.ui.theme.ThemePresets
import com.thecorporatedeveloper.rentbillbook.ui.theme.buildMaterialColorScheme
import com.thecorporatedeveloper.rentbillbook.ui.theme.buildRbbThemeColors
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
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
class ThemeAppearanceTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: RentBillBookDatabase
    private lateinit var securityManager: PinSecurityManager
    private lateinit var repository: RentBillBookRepository
    private lateinit var pdfService: PdfExportService
    private lateinit var store: ViewModelStore
    private lateinit var viewModel: RentBillBookViewModel

    private val uid = "landlord_theme_1"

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
            securityManager.resetThemeAppearance()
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
                        landlordDisplayName = "Raj Landlord",
                        landlordEmail = "raj@rentbillbook.test",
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
        runBlocking { securityManager.resetThemeAppearance() }
        MonthlyReminderScheduler.testWorkEnqueueHook = null
        BiometricAuthHelper.testAvailabilityOverride = null
        BiometricAuthHelper.testAuthHandlerOverride = null
        store.clear()
        db.close()
    }

    // 1. Navigating from Settings -> Theme & Appearance
    @Test
    fun `SettingsScreen displays Theme and Appearance option and navigates to ThemeAppearanceScreen`() {
        composeRule.setContent {
            val prefs by securityManager.preferencesFlow.collectAsState(initial = SecurityPreferences())
            RentBillBookTheme(
                themeMode = prefs.themeMode,
                primaryArgb = prefs.themePrimaryArgb,
                secondaryArgb = prefs.themeSecondaryArgb
            ) {
                RentBillBookNavHost(
                    viewModel = viewModel,
                    onLogout = {}
                )
            }
        }

        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodes(hasTestTag("dashboard_settings_btn")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("dashboard_settings_btn").performClick()

        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodes(hasTestTag("settings_theme_appearance")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("settings_theme_appearance").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Theme & Appearance").assertIsDisplayed()
        composeRule.onNodeWithText("Customize app appearance and colours.").assertIsDisplayed()

        composeRule.onNodeWithTag("settings_theme_appearance").performClick()

        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodes(hasTestTag("screen_theme_appearance")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("screen_theme_appearance").assertIsDisplayed()
        composeRule.onNodeWithTag("theme_live_preview").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("apply_theme_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("reset_theme_button").performScrollTo().assertIsDisplayed()
    }

    // 2. Switching Light Mode -> Dark Mode -> Light Mode updates theme immediately
    @Test
    fun `switching between Light Mode and Dark Mode updates app theme immediately`() {
        var latestColors: RbbThemeColors? = null

        composeRule.setContent {
            val prefs by securityManager.preferencesFlow.collectAsState(initial = SecurityPreferences())
            val state by viewModel.uiState.collectAsState()
            RentBillBookTheme(
                themeMode = prefs.themeMode,
                primaryArgb = prefs.themePrimaryArgb,
                secondaryArgb = prefs.themeSecondaryArgb
            ) {
                latestColors = RbbTheme.colors
                ThemeAppearanceScreen(
                    state = state.copy(securityPrefs = prefs),
                    viewModel = viewModel,
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()
        val initialColors = requireNotNull(latestColors)
        assertFalse(initialColors.isDark)
        assertEquals(Color(0xFFF7F9FC), initialColors.screenBackground)
        assertEquals(Color(0xFFFFFFFF), initialColors.surfaceWhite)

        composeRule.onNodeWithTag("theme_mode_dark").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            latestColors.isDark
        }
        val darkColors = requireNotNull(latestColors)
        assertEquals(Color(0xFF0B1220), darkColors.screenBackground)
        assertEquals(Color(0xFF141E30), darkColors.surfaceWhite)
        assertEquals(Color(0xFFF1F5F9), darkColors.textPrimary)

        val persistedDark = runBlocking { securityManager.preferencesFlow.first() }
        assertEquals(ThemeMode.DARK, persistedDark.themeMode)

        composeRule.onNodeWithTag("theme_mode_light").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            !latestColors.isDark
        }
        assertEquals(Color(0xFFF7F9FC), requireNotNull(latestColors).screenBackground)
    }

    // 3. System Default following Android system light/dark configuration
    @Test
    fun `System Default mode follows Android system light and dark configuration`() {
        val simulatedNightFlag = mutableStateOf(Configuration.UI_MODE_NIGHT_NO)
        var latestColors: RbbThemeColors? = null

        composeRule.setContent {
            val baseConfig = LocalConfiguration.current
            val overriddenConfig = Configuration(baseConfig).apply {
                uiMode = (baseConfig.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or simulatedNightFlag.value
            }
            CompositionLocalProvider(LocalConfiguration provides overriddenConfig) {
                RentBillBookTheme(themeMode = ThemeMode.SYSTEM) {
                    val colors = RbbTheme.colors
                    latestColors = colors
                    Surface(color = colors.screenBackground) {
                        Text(text = "System Mode Probe", color = colors.textPrimary)
                    }
                }
            }
        }
        composeRule.waitForIdle()
        val lightSystemColors = requireNotNull(latestColors)
        assertFalse(lightSystemColors.isDark)
        assertEquals(Color(0xFFF7F9FC), lightSystemColors.screenBackground)

        composeRule.runOnUiThread {
            simulatedNightFlag.value = Configuration.UI_MODE_NIGHT_YES
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            latestColors.isDark
        }
        val darkSystemColors = requireNotNull(latestColors)
        assertEquals(Color(0xFF0B1220), darkSystemColors.screenBackground)
        assertEquals(Color(0xFF141E30), darkSystemColors.surfaceWhite)

        // Also test selecting System Default on ThemeAppearanceScreen persists ThemeMode.SYSTEM
        runBlocking { securityManager.setThemeMode(ThemeMode.LIGHT) }
        composeRule.runOnUiThread { viewModel.updateThemeMode(ThemeMode.SYSTEM) }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            runBlocking { securityManager.preferencesFlow.first().themeMode == ThemeMode.SYSTEM }
        }
    }

    // 4. Independent Primary & Secondary colour selection and all 7 predefined palettes
    @Test
    fun `selecting Primary and Secondary colours independently and all 7 preset palettes works accurately`() {
        composeRule.setContent {
            val prefs by securityManager.preferencesFlow.collectAsState(initial = SecurityPreferences())
            val state by viewModel.uiState.collectAsState()
            RentBillBookTheme(
                themeMode = prefs.themeMode,
                primaryArgb = prefs.themePrimaryArgb,
                secondaryArgb = prefs.themeSecondaryArgb
            ) {
                ThemeAppearanceScreen(
                    state = state.copy(securityPrefs = prefs),
                    viewModel = viewModel,
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Verify all 7 predefined palettes apply cleanly
        assertEquals(7, ThemePresets.all.size)
        ThemePresets.all.forEach { preset ->
            composeRule.onNodeWithTag("theme_preset_${preset.id}").performScrollTo().performClick()
            composeRule.onNodeWithTag("apply_theme_button").performScrollTo().performClick()
            composeRule.waitUntil(timeoutMillis = 5_000) {
                runBlocking {
                    val saved = securityManager.preferencesFlow.first()
                    saved.themePresetId == preset.id &&
                        saved.themePrimaryArgb == preset.primaryArgb &&
                        saved.themeSecondaryArgb == preset.secondaryArgb
                }
            }
        }

        // Now customize Primary independently without touching Secondary, then Secondary independently
        composeRule.onNodeWithTag("theme_target_primary").performScrollTo().performClick()
        composeRule.onNodeWithTag("theme_swatch_047857").performScrollTo().performClick()

        composeRule.onNodeWithTag("theme_target_secondary").performScrollTo().performClick()
        composeRule.onNodeWithTag("theme_swatch_F97316").performScrollTo().performClick()

        composeRule.onNodeWithTag("apply_theme_button").performScrollTo().performClick()

        composeRule.waitUntil(timeoutMillis = 5_000) {
            runBlocking {
                val saved = securityManager.preferencesFlow.first()
                saved.themePrimaryArgb == 0xFF047857L && saved.themeSecondaryArgb == 0xFFF97316L
            }
        }
        val savedCustom = runBlocking { securityManager.preferencesFlow.first() }
        assertEquals(ThemeDefaults.CUSTOM_PRESET_ID, savedCustom.themePresetId)
        assertEquals(0xFF047857L, savedCustom.themePrimaryArgb)
        assertEquals(0xFFF97316L, savedCustom.themeSecondaryArgb)
    }

    // 5. Custom HEX input validation (valid + invalid)
    @Test
    fun `HEX colour input parses valid 6-digit hex and flags invalid hex without corrupting theme`() {
        assertEquals(0xFF1A2B3CL, ThemeColorMath.parseHexColorOrNull("#1A2B3C"))
        assertEquals(0xFF1A2B3CL, ThemeColorMath.parseHexColorOrNull("1a2b3c"))
        assertEquals("#1A2B3C", ThemeColorMath.formatHex(0xFF1A2B3CL))
        assertEquals(null, ThemeColorMath.parseHexColorOrNull("#12"))
        assertEquals(null, ThemeColorMath.parseHexColorOrNull("#GGGGGG"))

        composeRule.setContent {
            val prefs by securityManager.preferencesFlow.collectAsState(initial = SecurityPreferences())
            val state by viewModel.uiState.collectAsState()
            RentBillBookTheme(
                themeMode = prefs.themeMode,
                primaryArgb = prefs.themePrimaryArgb,
                secondaryArgb = prefs.themeSecondaryArgb
            ) {
                ThemeAppearanceScreen(
                    state = state.copy(securityPrefs = prefs),
                    viewModel = viewModel,
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Invalid HEX shows error and must not corrupt Primary color when Apply is tapped
        composeRule.onNodeWithTag("theme_hex_input").performScrollTo().performTextReplacement("#ZZZZZZ")
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodes(hasTestTag("theme_hex_error")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("theme_hex_error").assertIsDisplayed()

        composeRule.onNodeWithTag("apply_theme_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        val afterInvalid = runBlocking { securityManager.preferencesFlow.first() }
        assertEquals(ThemeDefaults.DEFAULT_PRIMARY_ARGB, afterInvalid.themePrimaryArgb)

        // Valid HEX clears error and updates target color cleanly
        composeRule.onNodeWithTag("theme_hex_input").performScrollTo().performTextReplacement("#0F766E")
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodes(hasTestTag("theme_hex_error")).fetchSemanticsNodes().isEmpty()
        }
        composeRule.onNodeWithTag("theme_target_secondary").performScrollTo().performClick()
        composeRule.onNodeWithTag("theme_hex_input").performScrollTo().performTextReplacement("#14B8A6")

        composeRule.onNodeWithTag("apply_theme_button").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            runBlocking {
                val saved = securityManager.preferencesFlow.first()
                saved.themePrimaryArgb == 0xFF0F766EL && saved.themeSecondaryArgb == 0xFF14B8A6L
            }
        }
        val afterValid = runBlocking { securityManager.preferencesFlow.first() }
        assertEquals("teal", afterValid.themePresetId)
    }

    // 6. Live Theme Preview updates reactively before Apply is tapped
    @Test
    fun `Live Theme Preview updates before Apply Theme while persisted theme stays unchanged until applied`() {
        var outerColors: RbbThemeColors? = null

        composeRule.setContent {
            val prefs by securityManager.preferencesFlow.collectAsState(initial = SecurityPreferences())
            val state by viewModel.uiState.collectAsState()
            RentBillBookTheme(
                themeMode = prefs.themeMode,
                primaryArgb = prefs.themePrimaryArgb,
                secondaryArgb = prefs.themeSecondaryArgb
            ) {
                outerColors = RbbTheme.colors
                ThemeAppearanceScreen(
                    state = state.copy(securityPrefs = prefs),
                    viewModel = viewModel,
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Pick Royal Purple preset without clicking Apply
        composeRule.onNodeWithTag("theme_preset_royal_purple").performScrollTo().performClick()
        composeRule.onNodeWithTag("theme_live_preview").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Jay Malhar Heights").assertIsDisplayed()
        composeRule.onNodeWithText("Primary").assertIsDisplayed()
        composeRule.onNodeWithText("Secondary").assertIsDisplayed()

        // Outer persisted app theme still has RentBillBook Blue until Apply Theme is clicked
        assertEquals(Color(0xFF142F6E), requireNotNull(outerColors).rawPrimary)

        // Now tap Apply Theme -> outer app theme updates immediately
        composeRule.onNodeWithTag("apply_theme_button").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            outerColors.rawPrimary == Color(0xFF5B21B6)
        }
        assertEquals(Color(0xFF8B5CF6), requireNotNull(outerColors).rawSecondary)
    }

    // 7. Apply & Reset to Default actions
    @Test
    fun `Reset to Default restores RentBillBook Blue Light Mode defaults`() {
        runBlocking {
            securityManager.saveThemeAppearance(
                mode = ThemeMode.DARK,
                primaryArgb = 0xFF047857L,
                secondaryArgb = 0xFFF97316L,
                presetId = ThemeDefaults.CUSTOM_PRESET_ID
            )
        }

        var latestColors: RbbThemeColors? = null
        composeRule.setContent {
            val prefs by securityManager.preferencesFlow.collectAsState(initial = SecurityPreferences())
            val state by viewModel.uiState.collectAsState()
            RentBillBookTheme(
                themeMode = prefs.themeMode,
                primaryArgb = prefs.themePrimaryArgb,
                secondaryArgb = prefs.themeSecondaryArgb
            ) {
                latestColors = RbbTheme.colors
                ThemeAppearanceScreen(
                    state = state.copy(securityPrefs = prefs),
                    viewModel = viewModel,
                    onBack = {}
                )
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            val c = latestColors
            c != null && c.isDark && c.rawPrimary == Color(0xFF047857)
        }

        composeRule.onNodeWithTag("reset_theme_button").performScrollTo().performClick()

        composeRule.waitUntil(timeoutMillis = 5_000) {
            val saved = runBlocking { securityManager.preferencesFlow.first() }
            saved.themeMode == ThemeMode.LIGHT &&
                saved.themePrimaryArgb == ThemeDefaults.DEFAULT_PRIMARY_ARGB &&
                saved.themeSecondaryArgb == ThemeDefaults.DEFAULT_SECONDARY_ARGB &&
                saved.themePresetId == ThemeDefaults.DEFAULT_PRESET_ID
        }
        val resetColors = requireNotNull(latestColors)
        assertFalse(resetColors.isDark)
        assertEquals(Color(0xFF142F6E), resetColors.navyPrimary)
        assertEquals(Color(0xFF2563EB), resetColors.brandBlue)
    }

    // 8. App-wide UI adaptation across Dashboard, Reports, Forms, Navigation Bar, and Dialogs
    @Test
    fun `Dark Mode and custom palette apply consistently across Dashboard, Reports, Forms, Navigation, and Dialogs`() {
        val sampleState = RentBillBookUiState(
            landlord = LandlordEntity(
                landlordId = uid,
                fullName = "Raj",
                email = "raj@rentbillbook.test",
                phone = "9876543210",
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            ),
            securityPrefs = SecurityPreferences(
                themeMode = ThemeMode.DARK,
                themePrimaryArgb = 0xFF047857L,
                themeSecondaryArgb = 0xFF10B981L,
                themePresetId = "emerald_green"
            )
        )

        val currentSection = mutableStateOf("dashboard")
        val fieldText = mutableStateOf("Room 101")
        var renderedColors: RbbThemeColors? = null

        composeRule.setContent {
            RentBillBookTheme(
                themeMode = ThemeMode.DARK,
                primaryArgb = 0xFF047857L,
                secondaryArgb = 0xFF10B981L
            ) {
                renderedColors = RbbTheme.colors
                when (currentSection.value) {
                    "dashboard" -> DashboardScreen(
                        state = sampleState,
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
                    "reports" -> ReportsOverviewScreen(
                        state = sampleState,
                        viewModel = viewModel,
                        onBack = {},
                        onOpenMonthlyReport = {},
                        onOpenYearlyReport = {},
                        onOpenTenantReport = {},
                        onOpenUnitReport = {},
                        onOpenBackupExport = {}
                    )
                    "chrome" -> Column {
                        RbbFormField(
                            value = fieldText.value,
                            onValueChange = { fieldText.value = it },
                            label = "Unit Name",
                            testTag = "theme_test_form_field"
                        )
                        RbbBottomNavigationBar(
                            currentTab = "home",
                            onSelectTab = {}
                        )
                        AlertDialog(
                            onDismissRequest = {},
                            title = { Text("Theme Dialog", modifier = androidx.compose.ui.Modifier.testTag("theme_test_dialog_title")) },
                            text = { Text("Readable content in Dark Mode") },
                            confirmButton = {
                                TextButton(onClick = {}) { Text("Confirm") }
                            }
                        )
                    }
                }
            }
        }

        // Verify Dashboard renders cleanly under Dark Emerald theme
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodes(hasTestTag("screen_dashboard")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("dashboard_hero_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("collection_summary_card").assertIsDisplayed()
        val darkDashboardColors = requireNotNull(renderedColors)
        assertTrue(darkDashboardColors.isDark)
        assertEquals(Color(0xFF0B1220), darkDashboardColors.screenBackground)

        // Verify Reports renders cleanly under Dark Emerald theme
        composeRule.runOnUiThread { currentSection.value = "reports" }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodes(hasTestTag("screen_reports")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("screen_reports").assertIsDisplayed()

        // Verify Forms, Bottom Navigation Bar, and AlertDialog render cleanly
        composeRule.runOnUiThread { currentSection.value = "chrome" }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodes(hasTestTag("theme_test_form_field")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("theme_test_form_field").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_home").assertIsDisplayed()
        composeRule.onNodeWithTag("theme_test_dialog_title").assertIsDisplayed()
    }

    // 9. Theme persistence across fresh manager instance (simulated app restart)
    @Test
    fun `saved theme mode and custom colours persist across fresh PinSecurityManager instance`() {
        runBlocking {
            securityManager.saveThemeAppearance(
                mode = ThemeMode.DARK,
                primaryArgb = 0xFFC2410CL,
                secondaryArgb = 0xFFF97316L,
                presetId = "sunset_orange"
            )
        }

        val restartedSecurityManager = PinSecurityManager(context)
        val reloaded = runBlocking { restartedSecurityManager.preferencesFlow.first() }
        assertEquals(ThemeMode.DARK, reloaded.themeMode)
        assertEquals(0xFFC2410CL, reloaded.themePrimaryArgb)
        assertEquals(0xFFF97316L, reloaded.themeSecondaryArgb)
        assertEquals("sunset_orange", reloaded.themePresetId)
    }

    // 10. Semantic status colours remain preserved & distinct across all modes and palettes
    @Test
    fun `semantic status colours stay preserved and distinct across both modes and all presets`() {
        listOf(false, true).forEach { isDark ->
            ThemePresets.all.forEach { preset ->
                val colors = buildRbbThemeColors(
                    isDark = isDark,
                    primaryArgb = preset.primaryArgb,
                    secondaryArgb = preset.secondaryArgb
                )
                assertNotEquals(colors.statusGreen, colors.statusOrange)
                assertNotEquals(colors.statusOrange, colors.statusRed)
                assertNotEquals(colors.statusGreen, colors.statusRed)

                val greenContrastOnCard = ColorUtils.calculateContrast(
                    colors.statusGreen.toArgb(),
                    colors.surfaceWhite.toArgb()
                )
                val redContrastOnCard = ColorUtils.calculateContrast(
                    colors.statusRed.toArgb(),
                    colors.surfaceWhite.toArgb()
                )
                assertTrue(
                    "StatusGreen contrast (${greenContrastOnCard}) too low for ${preset.id} dark=$isDark",
                    greenContrastOnCard >= 3.0
                )
                assertTrue(
                    "StatusRed contrast (${redContrastOnCard}) too low for ${preset.id} dark=$isDark",
                    redContrastOnCard >= 3.5
                )

                val greenContrastInPill = ColorUtils.calculateContrast(
                    colors.statusGreen.toArgb(),
                    colors.softGreenSurface.toArgb()
                )
                val orangeContrastInPill = ColorUtils.calculateContrast(
                    colors.statusOrange.toArgb(),
                    colors.softOrangeSurface.toArgb()
                )
                val redContrastInPill = ColorUtils.calculateContrast(
                    colors.statusRed.toArgb(),
                    colors.softRedSurface.toArgb()
                )
                assertTrue(greenContrastInPill >= 2.8)
                assertTrue(orangeContrastInPill >= 2.8)
                assertTrue(redContrastInPill >= 3.2)
            }
        }
    }

    // 11. Text and button contrast safety checks (WCAG AA >= 4.5 for text & adaptive edge colors)
    @Test
    fun `all presets and extreme custom HEX colours satisfy readable contrast in Light and Dark modes`() {
        val edgePairs = listOf(
            0xFFFFFFFFL to 0xFFFACC15L, // Ultra bright yellow/white
            0xFF000000L to 0xFF0B1220L, // Ultra dark black/navy
            0xFFCBD5E1L to 0xFF94A3B8L  // Low-saturation grey
        )
        val allPairs = ThemePresets.all.map { it.primaryArgb to it.secondaryArgb } + edgePairs

        listOf(false, true).forEach { isDark ->
            allPairs.forEach { (primaryArgb, secondaryArgb) ->
                val colors = buildRbbThemeColors(
                    isDark = isDark,
                    primaryArgb = primaryArgb,
                    secondaryArgb = secondaryArgb
                )
                val scheme = buildMaterialColorScheme(colors)

                // Body & headline text contrast on background & surface cards
                val textOnBg = ColorUtils.calculateContrast(colors.textPrimary.toArgb(), colors.screenBackground.toArgb())
                val textOnCard = ColorUtils.calculateContrast(colors.textPrimary.toArgb(), colors.surfaceWhite.toArgb())
                val secondaryOnCard = ColorUtils.calculateContrast(colors.textSecondary.toArgb(), colors.surfaceWhite.toArgb())
                val headingOnCard = ColorUtils.calculateContrast(colors.navyPrimary.toArgb(), colors.surfaceWhite.toArgb())

                assertTrue("textOnBg contrast $textOnBg", textOnBg >= 4.5)
                assertTrue("textOnCard contrast $textOnCard", textOnCard >= 4.5)
                assertTrue("secondaryOnCard contrast $secondaryOnCard", secondaryOnCard >= 4.5)
                assertTrue(
                    "headingOnCard contrast $headingOnCard (dark=$isDark, primary=${ThemeColorMath.formatHex(primaryArgb)})",
                    headingOnCard >= 4.5
                )

                // Filled primary & secondary button contrast
                val onPrimaryContrast = ColorUtils.calculateContrast(scheme.onPrimary.toArgb(), scheme.primary.toArgb())
                val onSecondaryContrast = ColorUtils.calculateContrast(scheme.onSecondary.toArgb(), scheme.secondary.toArgb())
                assertTrue("onPrimaryContrast $onPrimaryContrast", onPrimaryContrast >= 4.5)
                assertTrue("onSecondaryContrast $onSecondaryContrast", onSecondaryContrast >= 4.5)

                // Gradient pill button contrast check
                val pillInk = ThemeColorMath.contrastingContentColor(colors.propHeaderTop)
                val pillContrast = ColorUtils.calculateContrast(pillInk.toArgb(), colors.propHeaderTop.toArgb())
                assertTrue("pillContrast $pillContrast", pillContrast >= 4.5)
            }
        }
    }
}
