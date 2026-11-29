package com.thecorporatedeveloper.rentbillbook.feature.navigation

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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.thecorporatedeveloper.rentbillbook.core.common.NotificationHelper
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
import com.thecorporatedeveloper.rentbillbook.feature.reports.MonthlyCollectionReportScreen
import com.thecorporatedeveloper.rentbillbook.feature.reports.NotificationsScreen
import com.thecorporatedeveloper.rentbillbook.feature.reports.ReportsOverviewScreen
import com.thecorporatedeveloper.rentbillbook.feature.reports.TenantUnitReportScreen
import com.thecorporatedeveloper.rentbillbook.feature.reports.YearlyCollectionReportScreen
import com.thecorporatedeveloper.rentbillbook.feature.settings.AboutRentBillBookScreen
import com.thecorporatedeveloper.rentbillbook.feature.settings.AppLanguageScreen
import com.thecorporatedeveloper.rentbillbook.feature.settings.BackupRestoreExportScreen
import com.thecorporatedeveloper.rentbillbook.feature.settings.DeviceManagementScreen
import com.thecorporatedeveloper.rentbillbook.feature.settings.LandlordProfileScreen
import com.thecorporatedeveloper.rentbillbook.feature.settings.SecurityPinSettingsScreen
import com.thecorporatedeveloper.rentbillbook.feature.settings.SettingsScreen
import com.thecorporatedeveloper.rentbillbook.feature.settings.ThemeAppearanceScreen
import com.thecorporatedeveloper.rentbillbook.feature.tenants.AddEditTenancyScreen
import com.thecorporatedeveloper.rentbillbook.feature.tenants.AddEditTenantScreen
import com.thecorporatedeveloper.rentbillbook.feature.tenants.MoveOutScreen
import com.thecorporatedeveloper.rentbillbook.feature.tenants.TenantDetailsScreen
import com.thecorporatedeveloper.rentbillbook.feature.tenants.TenantDocumentsScreen
import com.thecorporatedeveloper.rentbillbook.feature.tenants.TenantListScreen
import com.thecorporatedeveloper.rentbillbook.feature.units.AddEditUnitScreen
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
        when (target.action) {
            NotificationHelper.ACTION_RECORD_READING -> {
                navController.navigate(
                    Routes.recordReading(
                        propertyId = target.propertyId,
                        unitId = target.unitId
                    )
                )
            }
            NotificationHelper.ACTION_GENERATE_BILL -> {
                navController.navigate(
                    Routes.generateIndividualBill(
                        propertyId = target.propertyId,
                        tenancyId = target.tenancyId,
                        yearMonth = target.yearMonth
                    )
                )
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

    // Bottom navigation shown on primary 5 tabs & list destinations, hidden on forms/PDF/settings/reports/PIN
    val showBottomBar = remember(currentRoute) {
        currentRoute == Routes.HOME ||
            currentRoute == Routes.PROPERTIES ||
            currentRoute.startsWith("bill_list") ||
            currentRoute.startsWith("payment_history") ||
            currentRoute.startsWith("unit_list") ||
            currentRoute.startsWith("tenant_list")
    }

    val activeTab = remember(currentRoute) {
        when {
            currentRoute == Routes.HOME -> "home"
            currentRoute == Routes.PROPERTIES ||
                currentRoute.startsWith("property_details") ||
                currentRoute.startsWith("unit_list") ||
                currentRoute.startsWith("unit_details") -> "properties"
            currentRoute.startsWith("tenant_list") ||
                currentRoute.startsWith("tenant_details") -> "tenants"
            currentRoute.startsWith("bill_list") -> "bills"
            currentRoute.startsWith("payment_history") -> "payments"
            else -> "home"
        }
    }

    fun navigateToTabRoot(tab: String) {
        val target = when (tab) {
            "home" -> Routes.HOME
            "properties" -> Routes.PROPERTIES
            "tenants" -> Routes.tenantList()
            "bills" -> Routes.billList()
            "payments" -> Routes.paymentHistory()
            else -> Routes.HOME
        }
        val hasQueryFilter = !backStackEntry?.arguments?.getString("propertyId").isNullOrBlank() ||
            !backStackEntry?.arguments?.getString("tenantId").isNullOrBlank()
        val alreadyAtExactRoot = when (tab) {
            "home" -> currentRoute == Routes.HOME
            "properties" -> currentRoute == Routes.PROPERTIES
            "tenants" -> currentRoute == Routes.TENANT_LIST && !hasQueryFilter
            "bills" -> currentRoute == Routes.BILL_LIST && !hasQueryFilter
            "payments" -> currentRoute == Routes.PAYMENT_HISTORY && !hasQueryFilter
            else -> false
        }
        if (alreadyAtExactRoot) return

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
                startDestination = Routes.HOME
            ) {
                // Screen 05: Home Dashboard
                composable(Routes.HOME) {
                    DashboardScreen(
                        state = state,
                        onOpenNotifications = { navController.navigate(Routes.NOTIFICATIONS) },
                        onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                        onOpenProperties = { navigateToTabRoot("properties") },
                        onOpenTenants = { navigateToTabRoot("tenants") },
                        onAddProperty = { navController.navigate(Routes.addEditProperty()) },
                        onAddUnit = { propId -> navController.navigate(Routes.addEditUnit(propId)) },
                        onRecordReading = { navController.navigate(Routes.recordReading()) },
                        onGenerateBill = { navController.navigate(Routes.generateIndividualBill()) },
                        onGenerateBulkBills = { navController.navigate(Routes.generateBulkBills()) },
                        onRecordPayment = { navController.navigate(Routes.recordPayment()) },
                        onAddTenant = { navController.navigate(Routes.addEditTenant()) },
                        onAddTenancy = { navController.navigate(Routes.addEditTenancy()) },
                        onOpenBills = { navigateToTabRoot("bills") },
                        onOpenPayments = { navigateToTabRoot("payments") },
                        onOpenBillDetail = { billId -> navController.navigate(Routes.billDetails(billId)) },
                        onOpenPaymentDetail = { paymentId -> navController.navigate(Routes.paymentDetails(paymentId)) },
                        onOpenReadingDetail = { readingId -> navController.navigate(Routes.readingDetails(readingId)) },
                        onOpenElectricityReadings = { navController.navigate(Routes.electricityReadings()) },
                        onSyncNow = { viewModel.triggerSync(showFeedback = true) }
                    )
                }

                // Screen 06: Property List
                composable(Routes.PROPERTIES) {
                    PropertyListScreen(
                        state = state,
                        onOpenProperty = { id -> navController.navigate(Routes.propertyDetails(id)) },
                        onAddProperty = { navController.navigate(Routes.addEditProperty()) },
                        onOpenTenants = { navigateToTabRoot("tenants") }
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
                        onEditProperty = { navController.navigate(Routes.addEditProperty(propId)) },
                        onOpenUnitDetails = { unitId -> navController.navigate(Routes.unitDetails(unitId)) },
                        onAddUnit = { navController.navigate(Routes.addEditUnit(propId)) },
                        onOpenTenantDetails = { tenantId -> navController.navigate(Routes.tenantDetails(tenantId)) },
                        onAddTenant = { navController.navigate(Routes.addEditTenant(propertyId = propId)) },
                        onAssignTenant = { navController.navigate(Routes.addEditTenancy(propertyId = propId)) }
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
                        onAddUnit = { navController.navigate(Routes.addEditUnit(propId)) },
                        onEditUnit = { unitId -> navController.navigate(Routes.addEditUnit(propId, unitId)) },
                        onAssignTenantToUnit = { unitId ->
                            navController.navigate(Routes.addEditTenancy(unitId = unitId, propertyId = propId))
                        },
                        onEditTenancy = { tenancyId ->
                            navController.navigate(Routes.addEditTenancy(tenancyId = tenancyId))
                        },
                        onOpenTenantDetails = { tenantId -> navController.navigate(Routes.tenantDetails(tenantId)) }
                    )
                }

                // Screen 09b: Unit Details (opened when tapping a room/flat/shop/office)
                composable(
                    route = Routes.UNIT_DETAILS,
                    arguments = listOf(navArgument("unitId") { type = NavType.StringType })
                ) { entry ->
                    val unitId = entry.arguments?.getString("unitId") ?: ""
                    UnitDetailsScreen(
                        unitId = unitId,
                        state = state,
                        onBack = { navController.popBackStack() },
                        onEditUnit = { propId, uId -> navController.navigate(Routes.addEditUnit(propId, uId)) },
                        onAssignTenant = { propId, uId ->
                            navController.navigate(Routes.addEditTenancy(unitId = uId, propertyId = propId))
                        },
                        onOpenTenantDetails = { tenantId -> navController.navigate(Routes.tenantDetails(tenantId)) },
                        onEditTenancy = { tenancyId -> navController.navigate(Routes.addEditTenancy(tenancyId = tenancyId)) },
                        onChangeUnit = { tenancyId ->
                            navController.navigate(Routes.addEditTenancy(tenancyId = tenancyId, focusUnitChange = true))
                        },
                        onRecordReading = { propId, uId -> navController.navigate(Routes.recordReading(propId, uId)) }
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
                        onAddProperty = {
                            navController.popBackStack()
                            navController.navigate(Routes.addEditProperty()) { launchSingleTop = true }
                        }
                    )
                }

                // Screen 11: Tenant List (also Tenants bottom tab root when propertyId is null)
                composable(
                    route = Routes.TENANT_LIST,
                    arguments = listOf(navArgument("propertyId") { type = NavType.StringType; nullable = true; defaultValue = null })
                ) { entry ->
                    val propId = entry.arguments?.getString("propertyId")
                    TenantListScreen(
                        propertyIdFilter = propId,
                        state = state,
                        onBack = if (!propId.isNullOrBlank()) {
                            { navController.popBackStack() }
                        } else null,
                        onAddTenant = { navController.navigate(Routes.addEditTenant()) },
                        onOpenTenantDetails = { id -> navController.navigate(Routes.tenantDetails(id)) },
                        onOpenSettings = { navController.navigate(Routes.SETTINGS) }
                    )
                }

                // Screen 12: Tenant Details (WhatsApp-style 5-tab layout)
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
                        onEditTenant = { navController.navigate(Routes.addEditTenant(tenantId)) },
                        onAssignRoom = { navController.navigate(Routes.addEditTenancy(tenantId = tenantId)) },
                        onEditTenancy = { tenancyId -> navController.navigate(Routes.addEditTenancy(tenancyId = tenancyId)) },
                        onChangeUnit = { tenancyId ->
                            navController.navigate(Routes.addEditTenancy(tenancyId = tenancyId, focusUnitChange = true))
                        },
                        onMoveOut = { tenancyId -> navController.navigate(Routes.moveOut(tenancyId)) },
                        onOpenDeposit = { tenancyId -> navController.navigate(Routes.depositDetails(tenancyId = tenancyId, tenantId = tenantId)) },
                        onOpenBillDetails = { billId -> navController.navigate(Routes.billDetails(billId)) },
                        onGenerateBill = { propId, tenancyId ->
                            navController.navigate(Routes.generateIndividualBill(propertyId = propId, tenancyId = tenancyId))
                        },
                        onOpenPaymentDetails = { paymentId -> navController.navigate(Routes.paymentDetails(paymentId)) },
                        onRecordPayment = { navController.navigate(Routes.recordPayment(tenantId = tenantId)) },
                        onOpenReadingDetails = { readingId -> navController.navigate(Routes.readingDetails(readingId)) },
                        onRecordReading = { propId, unitId -> navController.navigate(Routes.recordReading(propId, unitId)) }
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
                                    // Smoothly proceed to assign the newly added tenant to a vacant unit in this property
                                    navController.navigate(Routes.addEditTenancy(tenantId = savedId, propertyId = fromPropertyId))
                                } else {
                                    navController.navigate(Routes.tenantDetails(savedId))
                                }
                            }
                        }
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
                        onOpenBillDetails = { id -> navController.navigate(Routes.billDetails(id)) },
                        onGenerateIndividual = { pId -> navController.navigate(Routes.generateIndividualBill(propertyId = pId)) },
                        onGenerateBulk = { pId -> navController.navigate(Routes.generateBulkBills(propertyId = pId)) },
                        onOpenPaymentHistory = { navController.navigate(Routes.paymentHistory(propId, tenId)) },
                        onRecordPayment = { navController.navigate(Routes.recordPayment(tenantId = tenId)) }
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
                            navController.navigate(Routes.generateIndividualBill(propertyId = propId))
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
                        onOpenPdfPreview = { navController.navigate(Routes.billPdfPreview(billId)) },
                        onRecordPayment = { navController.navigate(Routes.recordPayment(billId = billId)) },
                        onOpenPaymentDetails = { payId -> navController.navigate(Routes.paymentDetails(payId)) },
                        onDeleted = { navController.popBackStack() }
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
                        onBack = { navController.popBackStack() }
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
                        onOpenPaymentDetails = { id -> navController.navigate(Routes.paymentDetails(id)) },
                        onRecordPayment = { navController.navigate(Routes.recordPayment(tenantId = tenId)) }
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
                        onViewReceipt = { navController.navigate(Routes.paymentReceipt(payId)) },
                        onOpenProofs = { navController.navigate(Routes.paymentProof(payId)) }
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
                        onBack = { navController.popBackStack() }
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
                        onOpenMoveOut = { tcyId -> navController.navigate(Routes.moveOut(tcyId)) }
                    )
                }

                // Screen 32: Reports Overview (accessed from Settings)
                composable(Routes.REPORTS) {
                    ReportsOverviewScreen(
                        state = state,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onOpenMonthlyReport = { navController.navigate(Routes.MONTHLY_REPORT) },
                        onOpenYearlyReport = { navController.navigate(Routes.YEARLY_REPORT) },
                        onOpenTenantReport = { navController.navigate(Routes.tenantUnitReport("tenant")) },
                        onOpenUnitReport = { navController.navigate(Routes.tenantUnitReport("unit")) },
                        onOpenBackupExport = { navController.navigate(Routes.BACKUP_RESTORE) }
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

                // Screen 36: Notifications Center
                composable(Routes.NOTIFICATIONS) {
                    NotificationsScreen(
                        state = state,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onOpenRelatedEntity = { n ->
                            val id = n.relatedEntityId
                            when (n.notificationType) {
                                "PAYMENT_RECEIVED" -> if (!id.isNullOrBlank()) navController.navigate(Routes.paymentDetails(id))
                                "BILL_GENERATED" -> if (!id.isNullOrBlank()) navController.navigate(Routes.billDetails(id))
                                "METER_READING" -> if (!id.isNullOrBlank()) navController.navigate(Routes.readingDetails(id))
                                "NEW_TENANT" -> if (!id.isNullOrBlank()) navController.navigate(Routes.tenantDetails(id))
                                "DEPOSIT_RECEIVED" -> navController.navigate(Routes.depositDetails(tenancyId = id))
                                "READING_REMINDER" -> {
                                    scope.launch {
                                        val rem = id?.let { viewModel.getReminderById(it) }
                                        if (rem != null) {
                                            navController.navigate(Routes.recordReading(rem.propertyId, rem.unitId))
                                        } else {
                                            navController.navigate(Routes.recordReading())
                                        }
                                    }
                                }
                                "BILL_REMINDER" -> {
                                    scope.launch {
                                        val rem = id?.let { viewModel.getReminderById(it) }
                                        if (rem != null) {
                                            navController.navigate(
                                                Routes.generateIndividualBill(
                                                    propertyId = rem.propertyId,
                                                    tenancyId = rem.tenancyId,
                                                    yearMonth = rem.billingPeriodStart.take(7)
                                                )
                                            )
                                        } else {
                                            navController.navigate(Routes.generateIndividualBill())
                                        }
                                    }
                                }
                                else -> navController.navigate(Routes.BACKUP_RESTORE)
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
                        onOpenProfile = { navController.navigate(Routes.LANDLORD_PROFILE) { launchSingleTop = true } },
                        onOpenSecurity = { navController.navigate(Routes.SECURITY_PIN_SETTINGS) { launchSingleTop = true } },
                        onOpenDevices = { navController.navigate(Routes.DEVICE_MANAGEMENT) { launchSingleTop = true } },
                        onOpenLanguage = { navController.navigate(Routes.APP_LANGUAGE) { launchSingleTop = true } },
                        onOpenThemeAppearance = { navController.navigate(Routes.THEME_APPEARANCE) { launchSingleTop = true } },
                        onOpenNotifications = { navController.navigate(Routes.NOTIFICATIONS) { launchSingleTop = true } },
                        onOpenReports = { navController.navigate(Routes.REPORTS) { launchSingleTop = true } },
                        onOpenBackupExport = { navController.navigate(Routes.BACKUP_RESTORE) { launchSingleTop = true } },
                        onOpenAbout = { navController.navigate(Routes.ABOUT) { launchSingleTop = true } },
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
