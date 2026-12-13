package com.thecorporatedeveloper.rentbillbook.feature.navigation

import android.os.SystemClock
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavOptionsBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.thecorporatedeveloper.rentbillbook.core.common.NotificationHelper
import com.thecorporatedeveloper.rentbillbook.core.common.NotificationTypes
import com.thecorporatedeveloper.rentbillbook.core.common.ReminderNavTarget
import com.thecorporatedeveloper.rentbillbook.core.common.SharedPaymentIntake
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbBottomNavigationBar
import kotlinx.coroutines.launch
import com.thecorporatedeveloper.rentbillbook.feature.auth.CreatePinScreen
import com.thecorporatedeveloper.rentbillbook.feature.billing.BillDetailsScreen
import com.thecorporatedeveloper.rentbillbook.feature.billing.BillListScreen
import com.thecorporatedeveloper.rentbillbook.feature.billing.BillPdfPreviewScreen
import com.thecorporatedeveloper.rentbillbook.feature.billing.GenerateBulkBillsScreen
import com.thecorporatedeveloper.rentbillbook.feature.billing.GenerateIndividualBillScreen
import com.thecorporatedeveloper.rentbillbook.feature.billing.RecordReadingAndBillScreen
import com.thecorporatedeveloper.rentbillbook.feature.dashboard.DashboardScreen
import com.thecorporatedeveloper.rentbillbook.feature.electricity.ElectricityRateScreen
import com.thecorporatedeveloper.rentbillbook.feature.electricity.ElectricityReadingListScreen
import com.thecorporatedeveloper.rentbillbook.feature.electricity.MeterReadingDetailsScreen
import com.thecorporatedeveloper.rentbillbook.feature.electricity.RecordReadingScreen
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookViewModel
import com.thecorporatedeveloper.rentbillbook.feature.payments.DepositDetailsScreen
import com.thecorporatedeveloper.rentbillbook.feature.payments.PaymentDetailsScreen
import com.thecorporatedeveloper.rentbillbook.feature.payments.PaymentHistoryScreen
import com.thecorporatedeveloper.rentbillbook.feature.payments.PaymentProofScreen
import com.thecorporatedeveloper.rentbillbook.feature.payments.PaymentReceiptScreen
import com.thecorporatedeveloper.rentbillbook.feature.payments.RecordPaymentScreen
import com.thecorporatedeveloper.rentbillbook.feature.properties.AddEditPropertyScreen
import com.thecorporatedeveloper.rentbillbook.feature.properties.PropertyDetailsScreen
import com.thecorporatedeveloper.rentbillbook.feature.properties.PropertyListScreen
import com.thecorporatedeveloper.rentbillbook.feature.notifications.NotificationsScreen
import com.thecorporatedeveloper.rentbillbook.feature.reports.MonthlyCollectionReportScreen
import com.thecorporatedeveloper.rentbillbook.feature.reports.ReportsOverviewScreen
import com.thecorporatedeveloper.rentbillbook.feature.reports.TenantUnitReportScreen
import com.thecorporatedeveloper.rentbillbook.feature.reports.YearlyCollectionReportScreen
import com.thecorporatedeveloper.rentbillbook.feature.settings.AboutRentBillBookScreen
import com.thecorporatedeveloper.rentbillbook.feature.settings.AppLanguageScreen
import com.thecorporatedeveloper.rentbillbook.feature.settings.BackupRestoreExportScreen
import com.thecorporatedeveloper.rentbillbook.feature.settings.DeviceManagementScreen
import com.thecorporatedeveloper.rentbillbook.feature.settings.LandlordProfileScreen
import com.thecorporatedeveloper.rentbillbook.feature.settings.PaymentQrSettingsScreen
import com.thecorporatedeveloper.rentbillbook.feature.settings.SecurityPinSettingsScreen
import com.thecorporatedeveloper.rentbillbook.feature.settings.SettingsScreen
import com.thecorporatedeveloper.rentbillbook.feature.settings.ThemeAppearanceScreen
import com.thecorporatedeveloper.rentbillbook.feature.tenants.AddEditTenancyScreen
import com.thecorporatedeveloper.rentbillbook.feature.tenants.AddEditTenantScreen
import com.thecorporatedeveloper.rentbillbook.feature.tenants.BulkAddTenantsScreen
import com.thecorporatedeveloper.rentbillbook.feature.tenants.CorrectTenancyScreen
import com.thecorporatedeveloper.rentbillbook.feature.tenants.MoveOutScreen
import com.thecorporatedeveloper.rentbillbook.feature.tenants.TenantDetailsScreen
import com.thecorporatedeveloper.rentbillbook.feature.tenants.TenantDocumentsScreen
import com.thecorporatedeveloper.rentbillbook.feature.tenants.TenantListScreen
import com.thecorporatedeveloper.rentbillbook.feature.units.AddEditUnitScreen
import com.thecorporatedeveloper.rentbillbook.feature.units.BulkCreateUnitsScreen
import com.thecorporatedeveloper.rentbillbook.feature.units.RoomsScreen
import com.thecorporatedeveloper.rentbillbook.feature.units.UnitDetailsScreen
import com.thecorporatedeveloper.rentbillbook.feature.units.UnitListScreen
import com.thecorporatedeveloper.rentbillbook.ui.theme.ScreenBackground
import com.thecorporatedeveloper.rentbillbook.widget.WidgetQuickAction

@Composable
fun RentBillBookNavHost(
    viewModel: RentBillBookViewModel,
    pendingReminderNav: ReminderNavTarget? = null,
    onConsumeReminderNav: () -> Unit = {},
    pendingSharedPayment: SharedPaymentIntake? = null,
    onConsumeSharedPayment: () -> Unit = {},
    pendingWidgetAction: WidgetQuickAction? = null,
    onConsumeWidgetAction: () -> Unit = {},
    onLogout: () -> Unit
) {
    val navController = rememberNavController()
    val scope = rememberCoroutineScope()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessage()
        }
    }

    LaunchedEffect(pendingReminderNav) {
        val target = pendingReminderNav ?: return@LaunchedEffect
        target.notificationId?.takeIf { it.isNotBlank() }?.let { notifId ->
            viewModel.markNotificationRead(notifId)
        }
        when (target.action) {
            NotificationHelper.ACTION_RECORD_READING -> {
                navController.navigate(
                    Routes.recordReadingAndBill(
                        propertyId = target.propertyId,
                        unitId = target.unitId,
                        tenancyId = target.tenancyId
                    )
                ) { launchSingleTop = true }
            }
            NotificationHelper.ACTION_GENERATE_BILL -> {
                navController.navigate(
                    Routes.recordReadingAndBill(
                        propertyId = target.propertyId,
                        unitId = target.unitId,
                        tenancyId = target.tenancyId
                    )
                ) { launchSingleTop = true }
            }
            NotificationHelper.ACTION_PAYMENT_DETAILS -> {
                val paymentId = target.paymentId
                if (!paymentId.isNullOrBlank()) {
                    navController.navigate(Routes.paymentDetails(paymentId)) {
                        launchSingleTop = true
                    }
                }
            }
            NotificationHelper.ACTION_BILL_DETAILS -> {
                val billId = target.billId
                if (!billId.isNullOrBlank()) {
                    navController.navigate(Routes.billDetails(billId)) {
                        launchSingleTop = true
                    }
                }
            }
        }
        onConsumeReminderNav()
    }

    LaunchedEffect(pendingSharedPayment) {
        val intake = pendingSharedPayment ?: return@LaunchedEffect
        if (intake.images.isEmpty()) {
            viewModel.showMessage(
                intake.errorMessage ?: "Could not open shared payment screenshot. Please share a valid JPEG, PNG, or WebP image."
            )
        } else {
            if (intake.skippedCount > 0) {
                viewModel.showMessage("${intake.skippedCount} unsupported item(s) skipped. Reading payment screenshot…")
            }
            viewModel.setPendingSharedPaymentIntake(intake)
            navController.navigate(Routes.recordPayment(fromSharedOcr = true)) {
                launchSingleTop = true
            }
        }
        onConsumeSharedPayment()
    }

    LaunchedEffect(pendingWidgetAction) {
        val action = pendingWidgetAction ?: return@LaunchedEffect
        navController.popBackStack(Routes.HOME, inclusive = false)
        when (action) {
            WidgetQuickAction.OPEN_APP -> Unit
            WidgetQuickAction.SETTINGS -> navController.navigate(Routes.SETTINGS) { launchSingleTop = true }
            WidgetQuickAction.ADD_PROPERTY -> navController.navigate(Routes.addEditProperty()) { launchSingleTop = true }
            WidgetQuickAction.ADD_UNIT -> navController.navigate(Routes.addEditUnit(Routes.WIDGET_SELECT_PROPERTY)) { launchSingleTop = true }
            WidgetQuickAction.ADD_TENANT -> navController.navigate(Routes.addEditTenant()) { launchSingleTop = true }
            WidgetQuickAction.GENERATE_BILL -> navController.navigate(Routes.generateIndividualBill()) { launchSingleTop = true }
            WidgetQuickAction.RECORD_READING -> navController.navigate(Routes.recordReading()) { launchSingleTop = true }
            WidgetQuickAction.RECORD_PAYMENT -> navController.navigate(Routes.recordPayment()) { launchSingleTop = true }
        }
        onConsumeWidgetAction()
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: Routes.HOME

    // Bottom navigation shown on primary 5 tabs: Home | Properties | Rooms | Bills | Payments
    val showBottomBar = remember(currentRoute) {
        currentRoute == Routes.HOME ||
            currentRoute == Routes.PROPERTIES ||
            currentRoute == Routes.ROOMS ||
            currentRoute.startsWith("bill_list") ||
            currentRoute.startsWith("payment_history")
    }

    val activeTab = remember(currentRoute) {
        when {
            currentRoute == Routes.HOME -> "home"
            currentRoute == Routes.PROPERTIES ||
                currentRoute.startsWith("property_details") -> "properties"
            currentRoute == Routes.ROOMS ||
                currentRoute.startsWith("unit_list") ||
                currentRoute.startsWith("unit_details") ||
                currentRoute.startsWith("tenant_list") ||
                currentRoute.startsWith("tenant_details") -> "rooms"
            currentRoute.startsWith("bill_list") -> "bills"
            currentRoute.startsWith("payment_history") -> "payments"
            else -> "home"
        }
    }

    var lastNavRoute by remember { mutableStateOf<String?>(null) }
    var lastNavTimeMs by remember { mutableLongStateOf(0L) }

    fun safeNavigate(route: String, builder: (NavOptionsBuilder.() -> Unit)? = null) {
        val nowMs = SystemClock.elapsedRealtime()
        if (lastNavRoute == route && (nowMs - lastNavTimeMs) < 350L) {
            return
        }
        lastNavRoute = route
        lastNavTimeMs = nowMs
        if (builder != null) {
            navController.navigate(route, builder)
        } else {
            navController.navigate(route)
        }
    }

    fun isBottomTabRoute(route: String?): Boolean {
        if (route == null) return false
        return route == Routes.HOME ||
            route == Routes.PROPERTIES ||
            route == Routes.ROOMS ||
            route == Routes.BILL_LIST ||
            route == Routes.PAYMENT_HISTORY
    }

    fun navigateToTabRoot(tab: String) {
        val target = when (tab) {
            "home" -> Routes.HOME
            "properties" -> Routes.PROPERTIES
            "rooms" -> Routes.ROOMS
            "bills" -> Routes.billList()
            "payments" -> Routes.paymentHistory()
            else -> Routes.HOME
        }
        val hasQueryFilter = !backStackEntry?.arguments?.getString("propertyId").isNullOrBlank() ||
            !backStackEntry?.arguments?.getString("tenantId").isNullOrBlank()
        val alreadyAtExactRoot = when (tab) {
            "home" -> currentRoute == Routes.HOME
            "properties" -> currentRoute == Routes.PROPERTIES
            "rooms" -> currentRoute == Routes.ROOMS
            "bills" -> currentRoute == Routes.BILL_LIST && !hasQueryFilter
            "payments" -> currentRoute == Routes.PAYMENT_HISTORY && !hasQueryFilter
            else -> false
        }
        if (alreadyAtExactRoot) return

        val nowMs = SystemClock.elapsedRealtime()
        if (lastNavRoute == target && (nowMs - lastNavTimeMs) < 250L) return
        lastNavRoute = target
        lastNavTimeMs = nowMs

        if (tab == "home") {
            val popped = navController.popBackStack(Routes.HOME, inclusive = false)
            if (!popped) {
                navController.navigate(Routes.HOME) {
                    popUpTo(navController.graph.findStartDestination().id) {
                        inclusive = false
                        saveState = false
                    }
                    launchSingleTop = true
                    restoreState = false
                }
            }
        } else {
            navController.navigate(target) {
                // Always clear any nested destinations so tapping a tab opens its exact root screen
                popUpTo(navController.graph.findStartDestination().id) {
                    inclusive = false
                    saveState = false
                }
                launchSingleTop = true
                restoreState = false
            }
        }
    }

    Scaffold(
        containerColor = ScreenBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                RbbBottomNavigationBar(
                    currentTab = activeTab,
                    onSelectTab = { tab -> navigateToTabRoot(tab) }
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
        ) {
            NavHost(
                navController = navController,
                startDestination = Routes.HOME,
                enterTransition = {
                    val tabSwitch = isBottomTabRoute(initialState.destination.route) &&
                        isBottomTabRoute(targetState.destination.route)
                    if (tabSwitch) {
                        fadeIn(animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing))
                    } else {
                        fadeIn(animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)) +
                            slideInHorizontally(
                                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                                initialOffsetX = { it / 12 }
                            )
                    }
                },
                exitTransition = {
                    val tabSwitch = isBottomTabRoute(initialState.destination.route) &&
                        isBottomTabRoute(targetState.destination.route)
                    if (tabSwitch) {
                        fadeOut(animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing))
                    } else {
                        fadeOut(animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)) +
                            slideOutHorizontally(
                                animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                                targetOffsetX = { -it / 16 }
                            )
                    }
                },
                popEnterTransition = {
                    val tabSwitch = isBottomTabRoute(initialState.destination.route) &&
                        isBottomTabRoute(targetState.destination.route)
                    if (tabSwitch) {
                        fadeIn(animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing))
                    } else {
                        fadeIn(animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)) +
                            slideInHorizontally(
                                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                                initialOffsetX = { -it / 12 }
                            )
                    }
                },
                popExitTransition = {
                    val tabSwitch = isBottomTabRoute(initialState.destination.route) &&
                        isBottomTabRoute(targetState.destination.route)
                    if (tabSwitch) {
                        fadeOut(animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing))
                    } else {
                        fadeOut(animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing)) +
                            slideOutHorizontally(
                                animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                                targetOffsetX = { it / 12 }
                            )
                    }
                }
            ) {
                // Screen 05: Home Dashboard
                composable(Routes.HOME) {
                    DashboardScreen(
                        state = state,
                        onOpenNotifications = { safeNavigate(Routes.NOTIFICATIONS) },
                        onOpenSettings = { safeNavigate(Routes.SETTINGS) },
                        onOpenProperties = { navigateToTabRoot("properties") },
                        onOpenTenants = { safeNavigate(Routes.tenantList()) },
                        onOpenRooms = { navigateToTabRoot("rooms") },
                        onAddProperty = { safeNavigate(Routes.addEditProperty()) },
                        onEditProperty = { propId -> safeNavigate(Routes.addEditProperty(propId)) },
                        onAddUnit = { propId -> safeNavigate(Routes.addEditUnit(propId)) },
                        onBulkCreateUnits = { propId -> safeNavigate(Routes.bulkCreateUnits(propId)) },
                        onRecordReading = { safeNavigate(Routes.recordReading()) },
                        onRecordReadingAndBill = { safeNavigate(Routes.recordReadingAndBill()) },
                        onGenerateBill = { safeNavigate(Routes.recordReadingAndBill()) },
                        onGenerateBulkBills = { safeNavigate(Routes.generateBulkBills()) },
                        onRecordPayment = { safeNavigate(Routes.recordPayment()) },
                        onAddTenant = { safeNavigate(Routes.addEditTenant()) },
                        onBulkAddTenants = { safeNavigate(Routes.BULK_ADD_TENANTS) },
                        onAddTenancy = { safeNavigate(Routes.addEditTenancy()) },
                        onOpenBills = { navigateToTabRoot("bills") },
                        onOpenPayments = { navigateToTabRoot("payments") },
                        onOpenBillDetail = { billId -> safeNavigate(Routes.billDetails(billId)) },
                        onOpenPaymentDetail = { paymentId -> safeNavigate(Routes.paymentDetails(paymentId)) },
                        onOpenReadingDetail = { readingId -> safeNavigate(Routes.readingDetails(readingId)) },
                        onOpenElectricityReadings = { safeNavigate(Routes.electricityReadings()) },
                        onSyncNow = { viewModel.triggerSync(showFeedback = true, allowWhenAutoSyncDisabled = true) }
                    )
                }

                // Screen 06: Property List
                composable(Routes.PROPERTIES) {
                    PropertyListScreen(
                        state = state,
                        onOpenProperty = { id -> safeNavigate(Routes.propertyDetails(id)) },
                        onAddProperty = { safeNavigate(Routes.addEditProperty()) },
                        onOpenTenants = { safeNavigate(Routes.tenantList()) }
                    )
                }

                // Screen 06b: Rooms Tab Root (V2 Part 4)
                composable(Routes.ROOMS) {
                    RoomsScreen(
                        state = state,
                        onOpenUnitDetails = { unitId -> safeNavigate(Routes.unitDetails(unitId)) },
                        onManageTenants = { safeNavigate(Routes.tenantList()) },
                        onAddUnit = { propId -> safeNavigate(Routes.addEditUnit(propId)) },
                        onBulkCreateUnits = { propId -> safeNavigate(Routes.bulkCreateUnits(propId)) },
                        onAddProperty = { safeNavigate(Routes.addEditProperty()) }
                    )
                }

                // Screen 07: Property Details (WhatsApp-style 2-tab layout: ROOMS | TENANTS)
                composable(
                    route = Routes.PROPERTY_DETAILS,
                    arguments = listOf(navArgument("propertyId") { type = NavType.StringType })
                ) { entry ->
                    val propId = entry.arguments?.getString("propertyId") ?: ""
                    PropertyDetailsScreen(
                        propertyId = propId,
                        state = state,
                        onBack = { navController.popBackStack() },
                        onEditProperty = { safeNavigate(Routes.addEditProperty(propId)) },
                        onOpenUnitDetails = { unitId -> safeNavigate(Routes.unitDetails(unitId)) },
                        onAddUnit = { safeNavigate(Routes.addEditUnit(propId)) },
                        onBulkCreateUnits = { safeNavigate(Routes.bulkCreateUnits(propId)) },
                        onOpenTenantDetails = { tenantId -> safeNavigate(Routes.tenantDetails(tenantId)) },
                        onAddTenant = { safeNavigate(Routes.addEditTenant(propertyId = propId)) },
                        onAssignTenant = { safeNavigate(Routes.addEditTenancy(propertyId = propId)) }
                    )
                }

                // Screen 08: Add/Edit Property
                composable(
                    route = Routes.ADD_EDIT_PROPERTY,
                    arguments = listOf(navArgument("propertyId") { type = NavType.StringType; nullable = true; defaultValue = null })
                ) { entry ->
                    val propId = entry.arguments?.getString("propertyId")
                    AddEditPropertyScreen(
                        propertyId = propId,
                        state = state,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onSaved = { savedId ->
                            navController.popBackStack()
                            if (propId.isNullOrBlank()) {
                                navController.navigate(Routes.propertyDetails(savedId))
                            }
                        },
                        onDeleted = {
                            navController.popBackStack(Routes.PROPERTIES, inclusive = false)
                        }
                    )
                }

                // Screen 09: Unit List
                composable(
                    route = Routes.UNIT_LIST,
                    arguments = listOf(navArgument("propertyId") { type = NavType.StringType })
                ) { entry ->
                    val propId = entry.arguments?.getString("propertyId") ?: ""
                    UnitListScreen(
                        propertyId = propId,
                        state = state,
                        onBack = { navController.popBackStack() },
                        onAddUnit = { safeNavigate(Routes.addEditUnit(propId)) },
                        onEditUnit = { unitId -> safeNavigate(Routes.addEditUnit(propId, unitId)) },
                        onAssignTenantToUnit = { unitId ->
                            safeNavigate(Routes.addEditTenancy(unitId = unitId, propertyId = propId))
                        },
                        onEditTenancy = { tenancyId ->
                            safeNavigate(Routes.addEditTenancy(tenancyId = tenancyId))
                        },
                        onOpenTenantDetails = { tenantId -> safeNavigate(Routes.tenantDetails(tenantId)) }
                    )
                }

                // Screen 09b: Room / Unit Details (V2 Part 4)
                composable(
                    route = Routes.UNIT_DETAILS,
                    arguments = listOf(navArgument("unitId") { type = NavType.StringType })
                ) { entry ->
                    val unitId = entry.arguments?.getString("unitId") ?: ""
                    UnitDetailsScreen(
                        unitId = unitId,
                        state = state,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onEditUnit = { propId, uId -> safeNavigate(Routes.addEditUnit(propId, uId)) },
                        onAssignTenant = { propId, uId ->
                            safeNavigate(Routes.addEditTenancy(unitId = uId, propertyId = propId))
                        },
                        onOpenTenantDetails = { tenantId -> safeNavigate(Routes.tenantDetails(tenantId)) },
                        onEditTenancy = { tenancyId -> safeNavigate(Routes.addEditTenancy(tenancyId = tenancyId)) },
                        onChangeUnit = { tenancyId ->
                            safeNavigate(Routes.addEditTenancy(tenancyId = tenancyId, focusUnitChange = true))
                        },
                        onRecordReading = { propId, uId -> safeNavigate(Routes.recordReading(propId, uId)) },
                        onRecordReadingAndBill = { propId, uId, tcyId ->
                            safeNavigate(Routes.recordReadingAndBill(propertyId = propId, unitId = uId, tenancyId = tcyId))
                        },
                        onViewBills = { propId, tenId -> safeNavigate(Routes.billList(propertyId = propId, tenantId = tenId)) },
                        onViewPayments = { propId, tenId -> safeNavigate(Routes.paymentHistory(propertyId = propId, tenantId = tenId)) },
                        onCorrectTenancy = { tenancyId -> safeNavigate(Routes.correctTenancy(tenancyId)) },
                        onEndTenancy = { tenancyId -> safeNavigate(Routes.moveOut(tenancyId)) },
                        onDeleted = { navController.popBackStack() }
                    )
                }

                // Screen 10: Add/Edit Unit
                composable(
                    route = Routes.ADD_EDIT_UNIT,
                    arguments = listOf(
                        navArgument("propertyId") { type = NavType.StringType },
                        navArgument("unitId") { type = NavType.StringType; nullable = true; defaultValue = null }
                    )
                ) { entry ->
                    val propId = entry.arguments?.getString("propertyId") ?: ""
                    val unitId = entry.arguments?.getString("unitId")
                    AddEditUnitScreen(
                        propertyId = propId,
                        unitId = unitId,
                        state = state,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onSaved = { navController.popBackStack() },
                        onDeleted = { navController.popBackStack() },
                        onAddProperty = {
                            navController.popBackStack()
                            navController.navigate(Routes.addEditProperty()) { launchSingleTop = true }
                        }
                    )
                }

                // Screen 10b: Bulk Create Rooms / Shops (V2 Part 7)
                composable(
                    route = Routes.BULK_CREATE_UNITS,
                    arguments = listOf(
                        navArgument("propertyId") { type = NavType.StringType; nullable = true; defaultValue = null }
                    )
                ) { entry ->
                    BulkCreateUnitsScreen(
                        initialPropertyId = entry.arguments?.getString("propertyId"),
                        state = state,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onCreatedDone = { navController.popBackStack() }
                    )
                }

                // Screen 11: Tenant List (accessed from Rooms -> Manage Tenants, Dashboard, or Property)
                composable(
                    route = Routes.TENANT_LIST,
                    arguments = listOf(navArgument("propertyId") { type = NavType.StringType; nullable = true; defaultValue = null })
                ) { entry ->
                    val propId = entry.arguments?.getString("propertyId")
                    TenantListScreen(
                        propertyIdFilter = propId,
                        state = state,
                        onBack = { navController.popBackStack() },
                        onAddTenant = { safeNavigate(Routes.addEditTenant()) },
                        onBulkAddTenants = { safeNavigate(Routes.BULK_ADD_TENANTS) },
                        onOpenTenantDetails = { id -> safeNavigate(Routes.tenantDetails(id)) },
                        onOpenSettings = { safeNavigate(Routes.SETTINGS) { launchSingleTop = true } }
                    )
                }

                // Screen 12: Tenant Details (Multi-Room V2 + 5-tab layout)
                composable(
                    route = Routes.TENANT_DETAILS,
                    arguments = listOf(navArgument("tenantId") { type = NavType.StringType })
                ) { entry ->
                    val tenantId = entry.arguments?.getString("tenantId") ?: ""
                    TenantDetailsScreen(
                        tenantId = tenantId,
                        state = state,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onEditTenant = { safeNavigate(Routes.addEditTenant(tenantId)) },
                        onAssignRoom = { safeNavigate(Routes.addEditTenancy(tenantId = tenantId)) },
                        onEditTenancy = { tenancyId -> safeNavigate(Routes.addEditTenancy(tenancyId = tenancyId)) },
                        onChangeUnit = { tenancyId ->
                            safeNavigate(Routes.addEditTenancy(tenancyId = tenancyId, focusUnitChange = true))
                        },
                        onMoveOut = { tenancyId -> safeNavigate(Routes.moveOut(tenancyId)) },
                        onOpenDeposit = { tenancyId -> safeNavigate(Routes.depositDetails(tenancyId = tenancyId, tenantId = tenantId)) },
                        onOpenBillDetails = { billId -> safeNavigate(Routes.billDetails(billId)) },
                        onGenerateBill = { propId, tenancyId ->
                            safeNavigate(Routes.recordReadingAndBill(propertyId = propId, tenancyId = tenancyId))
                        },
                        onOpenPaymentDetails = { paymentId -> safeNavigate(Routes.paymentDetails(paymentId)) },
                        onRecordPayment = { safeNavigate(Routes.recordPayment(tenantId = tenantId)) },
                        onOpenReadingDetails = { readingId -> safeNavigate(Routes.readingDetails(readingId)) },
                        onRecordReading = { propId, unitId -> safeNavigate(Routes.recordReading(propId, unitId)) },
                        onCorrectTenancy = { tenancyId -> safeNavigate(Routes.correctTenancy(tenancyId)) },
                        onRecordReadingAndBill = { propId, unitId, tenancyId ->
                            safeNavigate(Routes.recordReadingAndBill(propertyId = propId, unitId = unitId, tenancyId = tenancyId))
                        }
                    )
                }

                // Screen 13: Add/Edit Tenant
                composable(
                    route = Routes.ADD_EDIT_TENANT,
                    arguments = listOf(
                        navArgument("tenantId") { type = NavType.StringType; nullable = true; defaultValue = null },
                        navArgument("propertyId") { type = NavType.StringType; nullable = true; defaultValue = null }
                    )
                ) { entry ->
                    val tenantId = entry.arguments?.getString("tenantId")
                    val fromPropertyId = entry.arguments?.getString("propertyId")
                    AddEditTenantScreen(
                        tenantId = tenantId,
                        state = state,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onSaved = { savedId ->
                            navController.popBackStack()
                            if (tenantId.isNullOrBlank()) {
                                val hasVacantInProperty = !fromPropertyId.isNullOrBlank() &&
                                    state.units.any { it.propertyId == fromPropertyId && it.occupancyStatus != "OCCUPIED" }
                                if (hasVacantInProperty) {
                                    navController.navigate(Routes.addEditTenancy(tenantId = savedId, propertyId = fromPropertyId))
                                } else {
                                    navController.navigate(Routes.tenantDetails(savedId))
                                }
                            }
                        },
                        onDeleted = { navController.popBackStack() },
                        onBulkAddTenants = { safeNavigate(Routes.BULK_ADD_TENANTS) }
                    )
                }

                // Screen 13b: Bulk Add Tenants (V1.0.3)
                composable(route = Routes.BULK_ADD_TENANTS) {
                    BulkAddTenantsScreen(
                        state = state,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onDone = { navController.popBackStack() }
                    )
                }

                // Screen 14: Tenant Documents
                composable(
                    route = Routes.TENANT_DOCUMENTS,
                    arguments = listOf(navArgument("tenantId") { type = NavType.StringType })
                ) { entry ->
                    TenantDocumentsScreen(
                        tenantId = entry.arguments?.getString("tenantId") ?: "",
                        state = state,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() }
                    )
                }

                // Screen 15: Create / Edit / Reassign Tenancy
                composable(
                    route = Routes.ADD_EDIT_TENANCY,
                    arguments = listOf(
                        navArgument("tenantId") { type = NavType.StringType; nullable = true; defaultValue = null },
                        navArgument("unitId") { type = NavType.StringType; nullable = true; defaultValue = null },
                        navArgument("propertyId") { type = NavType.StringType; nullable = true; defaultValue = null },
                        navArgument("tenancyId") { type = NavType.StringType; nullable = true; defaultValue = null },
                        navArgument("focusUnitChange") { type = NavType.BoolType; defaultValue = false }
                    )
                ) { entry ->
                    val editingTenancyId = entry.arguments?.getString("tenancyId")
                    AddEditTenancyScreen(
                        preselectedTenantId = entry.arguments?.getString("tenantId"),
                        preselectedUnitId = entry.arguments?.getString("unitId"),
                        preselectedPropertyId = entry.arguments?.getString("propertyId"),
                        tenancyId = editingTenancyId,
                        focusUnitChange = entry.arguments?.getBoolean("focusUnitChange") ?: false,
                        state = state,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onSaved = { tenantId ->
                            navController.popBackStack()
                            if (editingTenancyId.isNullOrBlank()) {
                                navController.navigate(Routes.tenantDetails(tenantId))
                            }
                        }
                    )
                }

                // Screen 15b: Correct / Transfer / End / Remove Tenancy (V2 Part 3)
                composable(
                    route = Routes.CORRECT_TENANCY,
                    arguments = listOf(navArgument("tenancyId") { type = NavType.StringType })
                ) { entry ->
                    val tcyId = entry.arguments?.getString("tenancyId") ?: ""
                    CorrectTenancyScreen(
                        tenancyId = tcyId,
                        state = state,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onEndTenancy = { id ->
                            navController.popBackStack()
                            safeNavigate(Routes.moveOut(id))
                        },
                        onCompleted = { navController.popBackStack() }
                    )
                }

                // Screen 16: Move-out & Deposit Settlement
                composable(
                    route = Routes.MOVE_OUT,
                    arguments = listOf(navArgument("tenancyId") { type = NavType.StringType })
                ) { entry ->
                    MoveOutScreen(
                        tenancyId = entry.arguments?.getString("tenancyId") ?: "",
                        state = state,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onCompleted = { navController.popBackStack() }
                    )
                }

                // Screen 17: Electricity Reading List
                composable(
                    route = Routes.ELECTRICITY_READINGS,
                    arguments = listOf(navArgument("propertyId") { type = NavType.StringType; nullable = true; defaultValue = null })
                ) { entry ->
                    ElectricityReadingListScreen(
                        initialPropertyId = entry.arguments?.getString("propertyId"),
                        state = state,
                        onBack = { navController.popBackStack() },
                        onRecordReading = { pId, uId -> navController.navigate(Routes.recordReading(pId, uId)) },
                        onOpenReadingDetails = { rId -> navController.navigate(Routes.readingDetails(rId)) },
                        onOpenRateSettings = { pId -> navController.navigate(Routes.electricityRate(propertyId = pId)) }
                    )
                }

                // Screen 18: Record Electricity Reading
                composable(
                    route = Routes.RECORD_READING,
                    arguments = listOf(
                        navArgument("propertyId") { type = NavType.StringType; nullable = true; defaultValue = null },
                        navArgument("unitId") { type = NavType.StringType; nullable = true; defaultValue = null }
                    )
                ) { entry ->
                    RecordReadingScreen(
                        preselectedPropertyId = entry.arguments?.getString("propertyId"),
                        preselectedUnitId = entry.arguments?.getString("unitId"),
                        state = state,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onSaved = { readingId ->
                            navController.popBackStack()
                            navController.navigate(Routes.readingDetails(readingId))
                        }
                    )
                }

                // Screen 19: Meter Reading Details
                composable(
                    route = Routes.READING_DETAILS,
                    arguments = listOf(navArgument("readingId") { type = NavType.StringType })
                ) { entry ->
                    MeterReadingDetailsScreen(
                        readingId = entry.arguments?.getString("readingId") ?: "",
                        state = state,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onOpenBill = { billId -> navController.navigate(Routes.billDetails(billId)) },
                        onDeleted = { navController.popBackStack() }
                    )
                }

                // Screen 20: Electricity Rate Management
                composable(
                    route = Routes.ELECTRICITY_RATE,
                    arguments = listOf(
                        navArgument("propertyId") { type = NavType.StringType; nullable = true; defaultValue = null },
                        navArgument("unitId") { type = NavType.StringType; nullable = true; defaultValue = null }
                    )
                ) { entry ->
                    ElectricityRateScreen(
                        initialPropertyId = entry.arguments?.getString("propertyId"),
                        initialUnitId = entry.arguments?.getString("unitId"),
                        state = state,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() }
                    )
                }

                // Screen 21: Bill List
                composable(
                    route = Routes.BILL_LIST,
                    arguments = listOf(
                        navArgument("propertyId") { type = NavType.StringType; nullable = true; defaultValue = null },
                        navArgument("tenantId") { type = NavType.StringType; nullable = true; defaultValue = null }
                    )
                ) { entry ->
                    val propId = entry.arguments?.getString("propertyId")
                    val tenId = entry.arguments?.getString("tenantId")
                    BillListScreen(
                        propertyIdFilter = propId,
                        tenantIdFilter = tenId,
                        state = state,
                        onBack = if (!propId.isNullOrBlank() || !tenId.isNullOrBlank()) {
                            { navController.popBackStack() }
                        } else null,
                        onOpenBillDetails = { id -> safeNavigate(Routes.billDetails(id)) },
                        onGenerateIndividual = { pId -> safeNavigate(Routes.generateIndividualBill(propertyId = pId)) },
                        onGenerateBulk = { pId -> safeNavigate(Routes.generateBulkBills(propertyId = pId)) },
                        onOpenPaymentHistory = { safeNavigate(Routes.paymentHistory(propId, tenId)) },
                        onRecordPayment = { safeNavigate(Routes.recordPayment(tenantId = tenId)) },
                        onRecordReadingAndBill = { pId -> safeNavigate(Routes.recordReadingAndBill(propertyId = pId)) }
                    )
                }

                // Screen 21b: Unified Record Reading & Generate Bill (V2 Parts 5 & 10)
                composable(
                    route = Routes.RECORD_READING_AND_BILL,
                    arguments = listOf(
                        navArgument("propertyId") { type = NavType.StringType; nullable = true; defaultValue = null },
                        navArgument("unitId") { type = NavType.StringType; nullable = true; defaultValue = null },
                        navArgument("tenancyId") { type = NavType.StringType; nullable = true; defaultValue = null }
                    )
                ) { entry ->
                    RecordReadingAndBillScreen(
                        preselectedPropertyId = entry.arguments?.getString("propertyId"),
                        preselectedUnitId = entry.arguments?.getString("unitId"),
                        preselectedTenancyId = entry.arguments?.getString("tenancyId"),
                        state = state,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onBillGenerated = { billId ->
                            navController.popBackStack()
                            navController.navigate(Routes.billDetails(billId))
                        },
                        onEditProperty = { propId -> safeNavigate(Routes.addEditProperty(propId)) }
                    )
                }

                // Screen 22: Generate Individual Bill
                composable(
                    route = Routes.GENERATE_INDIVIDUAL_BILL,
                    arguments = listOf(
                        navArgument("propertyId") { type = NavType.StringType; nullable = true; defaultValue = null },
                        navArgument("tenancyId") { type = NavType.StringType; nullable = true; defaultValue = null },
                        navArgument("yearMonth") { type = NavType.StringType; nullable = true; defaultValue = null }
                    )
                ) { entry ->
                    val propId = entry.arguments?.getString("propertyId")
                    GenerateIndividualBillScreen(
                        initialPropertyId = propId,
                        initialTenancyId = entry.arguments?.getString("tenancyId"),
                        initialYearMonth = entry.arguments?.getString("yearMonth"),
                        state = state,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onSwitchToBulk = {
                            navController.popBackStack()
                            navController.navigate(Routes.generateBulkBills(propId))
                        },
                        onGenerated = { billId ->
                            navController.popBackStack()
                            navController.navigate(Routes.billDetails(billId))
                        }
                    )
                }

                // Screen 23: Generate All Bills (Bulk)
                composable(
                    route = Routes.GENERATE_BULK_BILLS,
                    arguments = listOf(navArgument("propertyId") { type = NavType.StringType; nullable = true; defaultValue = null })
                ) { entry ->
                    val propId = entry.arguments?.getString("propertyId")
                    GenerateBulkBillsScreen(
                        initialPropertyId = propId,
                        state = state,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onSwitchToIndividual = {
                            navController.popBackStack()
                            navController.navigate(Routes.recordReadingAndBill(propertyId = propId))
                        },
                        onDoneNavigateBills = {
                            navController.popBackStack()
                            navController.navigate(Routes.billList(propertyId = propId))
                        }
                    )
                }

                // Screen 24: Bill Details
                composable(
                    route = Routes.BILL_DETAILS,
                    arguments = listOf(navArgument("billId") { type = NavType.StringType })
                ) { entry ->
                    val billId = entry.arguments?.getString("billId") ?: ""
                    BillDetailsScreen(
                        billId = billId,
                        state = state,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onOpenPdfPreview = { safeNavigate(Routes.billPdfPreview(billId)) },
                        onRecordPayment = { safeNavigate(Routes.recordPayment(billId = billId)) },
                        onOpenPaymentDetails = { payId -> safeNavigate(Routes.paymentDetails(payId)) },
                        onDeleted = { navController.popBackStack() },
                        onEditTenant = { tId -> safeNavigate(Routes.addEditTenant(tId)) }
                    )
                }

                // Screen 25: Bill PDF Preview & Sharing
                composable(
                    route = Routes.BILL_PDF_PREVIEW,
                    arguments = listOf(navArgument("billId") { type = NavType.StringType })
                ) { entry ->
                    BillPdfPreviewScreen(
                        billId = entry.arguments?.getString("billId") ?: "",
                        state = state,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onEditTenant = { tId -> safeNavigate(Routes.addEditTenant(tId)) }
                    )
                }

                // Screen 26: Payment History (also root of Payments bottom tab)
                composable(
                    route = Routes.PAYMENT_HISTORY,
                    arguments = listOf(
                        navArgument("propertyId") { type = NavType.StringType; nullable = true; defaultValue = null },
                        navArgument("tenantId") { type = NavType.StringType; nullable = true; defaultValue = null }
                    )
                ) { entry ->
                    val propId = entry.arguments?.getString("propertyId")
                    val tenId = entry.arguments?.getString("tenantId")
                    PaymentHistoryScreen(
                        propertyIdFilter = propId,
                        tenantIdFilter = tenId,
                        state = state,
                        onBack = if (!propId.isNullOrBlank() || !tenId.isNullOrBlank()) {
                            { navController.popBackStack() }
                        } else null,
                        onOpenPaymentDetails = { id -> safeNavigate(Routes.paymentDetails(id)) },
                        onRecordPayment = { safeNavigate(Routes.recordPayment(tenantId = tenId)) }
                    )
                }

                // Screen 27: Record Payment
                composable(
                    route = Routes.RECORD_PAYMENT,
                    arguments = listOf(
                        navArgument("billId") { type = NavType.StringType; nullable = true; defaultValue = null },
                        navArgument("tenantId") { type = NavType.StringType; nullable = true; defaultValue = null },
                        navArgument("fromSharedOcr") { type = NavType.BoolType; defaultValue = false }
                    )
                ) { entry ->
                    RecordPaymentScreen(
                        preselectedBillId = entry.arguments?.getString("billId"),
                        preselectedTenantId = entry.arguments?.getString("tenantId"),
                        fromSharedOcr = entry.arguments?.getBoolean("fromSharedOcr") ?: false,
                        state = state,
                        viewModel = viewModel,
                        onBack = {
                            viewModel.clearPendingSharedPaymentIntake()
                            navController.popBackStack()
                        },
                        onSavedOpenReceipt = { payId ->
                            viewModel.clearPendingSharedPaymentIntake()
                            navController.popBackStack()
                            navController.navigate(Routes.paymentReceipt(payId))
                        }
                    )
                }

                // Screen 28: Payment Details
                composable(
                    route = Routes.PAYMENT_DETAILS,
                    arguments = listOf(navArgument("paymentId") { type = NavType.StringType })
                ) { entry ->
                    val payId = entry.arguments?.getString("paymentId") ?: ""
                    PaymentDetailsScreen(
                        paymentId = payId,
                        state = state,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onViewReceipt = { safeNavigate(Routes.paymentReceipt(payId)) },
                        onOpenProofs = { safeNavigate(Routes.paymentProof(payId)) },
                        onEditTenant = { tId -> safeNavigate(Routes.addEditTenant(tId)) }
                    )
                }

                // Screen 29: Payment Receipt
                composable(
                    route = Routes.PAYMENT_RECEIPT,
                    arguments = listOf(navArgument("paymentId") { type = NavType.StringType })
                ) { entry ->
                    PaymentReceiptScreen(
                        paymentId = entry.arguments?.getString("paymentId") ?: "",
                        state = state,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onEditTenant = { tId -> safeNavigate(Routes.addEditTenant(tId)) }
                    )
                }

                // Screen 30: Payment Proof & Attachments
                composable(
                    route = Routes.PAYMENT_PROOF,
                    arguments = listOf(navArgument("paymentId") { type = NavType.StringType })
                ) { entry ->
                    PaymentProofScreen(
                        paymentId = entry.arguments?.getString("paymentId") ?: "",
                        state = state,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() }
                    )
                }

                // Screen 31: Security Deposit Details & History
                composable(
                    route = Routes.DEPOSIT_DETAILS,
                    arguments = listOf(
                        navArgument("tenancyId") { type = NavType.StringType; nullable = true; defaultValue = null },
                        navArgument("tenantId") { type = NavType.StringType; nullable = true; defaultValue = null }
                    )
                ) { entry ->
                    DepositDetailsScreen(
                        tenancyIdFilter = entry.arguments?.getString("tenancyId"),
                        tenantIdFilter = entry.arguments?.getString("tenantId"),
                        state = state,
                        onBack = { navController.popBackStack() },
                        onOpenMoveOut = { tcyId -> safeNavigate(Routes.moveOut(tcyId)) }
                    )
                }

                // Screen 32: Reports Overview (accessed from Settings)
                composable(Routes.REPORTS) {
                    ReportsOverviewScreen(
                        state = state,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onOpenMonthlyReport = { safeNavigate(Routes.MONTHLY_REPORT) },
                        onOpenYearlyReport = { safeNavigate(Routes.YEARLY_REPORT) },
                        onOpenTenantReport = { safeNavigate(Routes.tenantUnitReport("tenant")) },
                        onOpenUnitReport = { safeNavigate(Routes.tenantUnitReport("unit")) },
                        onOpenBackupExport = { safeNavigate(Routes.BACKUP_RESTORE) }
                    )
                }

                // Screen 33: Monthly Collection Report
                composable(Routes.MONTHLY_REPORT) {
                    MonthlyCollectionReportScreen(
                        state = state,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() }
                    )
                }

                // Screen 34: Yearly Collection Report
                composable(Routes.YEARLY_REPORT) {
                    YearlyCollectionReportScreen(
                        state = state,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() }
                    )
                }

                // Screen 35: Tenant-wise / Unit-wise Report
                composable(
                    route = Routes.TENANT_UNIT_REPORT,
                    arguments = listOf(navArgument("mode") { type = NavType.StringType; defaultValue = "tenant" })
                ) { entry ->
                    TenantUnitReportScreen(
                        initialMode = entry.arguments?.getString("mode") ?: "tenant",
                        state = state,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onExportExcel = {
                            viewModel.exportExcel { res ->
                                res.onSuccess { viewModel.showMessage("Exported $it") }
                                    .onFailure { viewModel.showMessage("Export failed: ${it.message}") }
                            }
                        }
                    )
                }

                // Screen 36: Notifications Center (Full-screen, NO bottom navigation bar)
                composable(Routes.NOTIFICATIONS) {
                    NotificationsScreen(
                        state = state,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onOpenRelatedEntity = { n ->
                            when (n.notificationType) {
                                NotificationTypes.PAYMENT_RECEIVED -> {
                                    val payId = n.paymentId ?: n.relatedEntityId
                                    if (!payId.isNullOrBlank()) {
                                        safeNavigate(Routes.paymentDetails(payId)) {
                                            launchSingleTop = true
                                        }
                                    }
                                }
                                NotificationTypes.READING_REMINDER -> {
                                    if (!n.propertyId.isNullOrBlank() || !n.unitId.isNullOrBlank()) {
                                        safeNavigate(
                                            Routes.recordReadingAndBill(
                                                propertyId = n.propertyId,
                                                unitId = n.unitId,
                                                tenancyId = n.tenancyId
                                            )
                                        ) { launchSingleTop = true }
                                    } else {
                                        scope.launch {
                                            val rem = n.relatedEntityId?.let { viewModel.getReminderById(it) }
                                            if (rem != null) {
                                                safeNavigate(Routes.recordReadingAndBill(rem.propertyId, rem.unitId, rem.tenancyId)) {
                                                    launchSingleTop = true
                                                }
                                            } else {
                                                safeNavigate(Routes.recordReadingAndBill()) { launchSingleTop = true }
                                            }
                                        }
                                    }
                                }
                                NotificationTypes.BILL_REMINDER -> {
                                    if (!n.propertyId.isNullOrBlank() || !n.tenancyId.isNullOrBlank()) {
                                        safeNavigate(
                                            Routes.recordReadingAndBill(
                                                propertyId = n.propertyId,
                                                unitId = n.unitId,
                                                tenancyId = n.tenancyId
                                            )
                                        ) { launchSingleTop = true }
                                    } else {
                                        scope.launch {
                                            val rem = n.relatedEntityId?.let { viewModel.getReminderById(it) }
                                            if (rem != null) {
                                                safeNavigate(
                                                    Routes.recordReadingAndBill(
                                                        propertyId = rem.propertyId,
                                                        unitId = rem.unitId,
                                                        tenancyId = rem.tenancyId
                                                    )
                                                ) { launchSingleTop = true }
                                            } else {
                                                safeNavigate(Routes.recordReadingAndBill()) {
                                                    launchSingleTop = true
                                                }
                                            }
                                        }
                                    }
                                }
                                NotificationTypes.PENDING_PAYMENT_REMINDER -> {
                                    val billId = n.billId ?: n.relatedEntityId
                                    if (!billId.isNullOrBlank()) {
                                        safeNavigate(Routes.billDetails(billId)) {
                                            launchSingleTop = true
                                        }
                                    }
                                }
                            }
                        }
                    )
                }

                // Screen 37: Settings
                composable(Routes.SETTINGS) {
                    SettingsScreen(
                        state = state,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onOpenProfile = { safeNavigate(Routes.LANDLORD_PROFILE) { launchSingleTop = true } },
                        onOpenPaymentQr = { safeNavigate(Routes.PAYMENT_QR_SETTINGS) { launchSingleTop = true } },
                        onOpenSecurity = { safeNavigate(Routes.SECURITY_PIN_SETTINGS) { launchSingleTop = true } },
                        onOpenDevices = { safeNavigate(Routes.DEVICE_MANAGEMENT) { launchSingleTop = true } },
                        onOpenLanguage = { safeNavigate(Routes.APP_LANGUAGE) { launchSingleTop = true } },
                        onOpenThemeAppearance = { safeNavigate(Routes.THEME_APPEARANCE) { launchSingleTop = true } },
                        onOpenNotifications = { safeNavigate(Routes.NOTIFICATIONS) { launchSingleTop = true } },
                        onOpenReports = { safeNavigate(Routes.REPORTS) { launchSingleTop = true } },
                        onOpenBackupExport = { safeNavigate(Routes.BACKUP_RESTORE) { launchSingleTop = true } },
                        onOpenAbout = { safeNavigate(Routes.ABOUT) { launchSingleTop = true } },
                        onLogout = onLogout
                    )
                }

                // Screen 38: Landlord Profile
                composable(Routes.LANDLORD_PROFILE) {
                    LandlordProfileScreen(
                        state = state,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() }
                    )
                }

                // Screen 38b: Payment QR & UPI Settings
                composable(Routes.PAYMENT_QR_SETTINGS) {
                    PaymentQrSettingsScreen(
                        state = state,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() }
                    )
                }

                // Screen 39: Security & PIN Settings
                composable(Routes.SECURITY_PIN_SETTINGS) {
                    SecurityPinSettingsScreen(
                        state = state,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onChangePin = { navController.navigate(Routes.CREATE_PIN) { launchSingleTop = true } }
                    )
                }

                // Change PIN flow accessible from Security Settings (verifies current PIN first when set)
                composable(Routes.CREATE_PIN) {
                    CreatePinScreen(
                        securityManager = viewModel.securityManager,
                        requireCurrentPinVerification = state.securityPrefs.hasPin,
                        currentPinLength = state.securityPrefs.pinLength,
                        onBack = { navController.popBackStack() },
                        onPinCreated = {
                            viewModel.showMessage("App PIN updated.")
                            navController.popBackStack()
                        }
                    )
                }

                // Screen 40: Device Management
                composable(Routes.DEVICE_MANAGEMENT) {
                    DeviceManagementScreen(
                        state = state,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() }
                    )
                }

                // Screen 41: Backup, Restore & Data Export
                composable(Routes.BACKUP_RESTORE) {
                    BackupRestoreExportScreen(
                        state = state,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() }
                    )
                }

                // Screen 42: App Language
                composable(Routes.APP_LANGUAGE) {
                    AppLanguageScreen(
                        state = state,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() }
                    )
                }

                // Screen 42b: Theme & Appearance
                composable(Routes.THEME_APPEARANCE) {
                    ThemeAppearanceScreen(
                        state = state,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() }
                    )
                }

                // Screen 43: About RentBillBook
                composable(Routes.ABOUT) {
                    AboutRentBillBookScreen(
                        onBack = { navController.popBackStack() }
                    )
                }
            }
        }
    }
}
