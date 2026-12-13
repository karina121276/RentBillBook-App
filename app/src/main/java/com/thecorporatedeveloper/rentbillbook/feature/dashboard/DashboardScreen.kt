package com.thecorporatedeveloper.rentbillbook.feature.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AddHomeWork
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CurrencyRupee
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DoorSliding
import androidx.compose.material.icons.filled.ElectricBolt
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.HourglassBottom
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.DoorFront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbErrorState
import com.thecorporatedeveloper.rentbillbook.core.designsystem.ShimmerDashboard
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thecorporatedeveloper.rentbillbook.R
import com.thecorporatedeveloper.rentbillbook.core.common.DateUtils
import com.thecorporatedeveloper.rentbillbook.core.common.MoneyFormatter
import com.thecorporatedeveloper.rentbillbook.core.database.BillEntity
import com.thecorporatedeveloper.rentbillbook.core.database.MeterReadingEntity
import com.thecorporatedeveloper.rentbillbook.core.database.PaymentEntity
import com.thecorporatedeveloper.rentbillbook.core.database.PropertyEntity
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbBrandedTopBar
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbEmptyState
import com.thecorporatedeveloper.rentbillbook.core.designsystem.SyncStatusBanner
import com.thecorporatedeveloper.rentbillbook.domain.model.PaymentMethod
import com.thecorporatedeveloper.rentbillbook.domain.usecase.BillingEngine
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookUiState
import com.thecorporatedeveloper.rentbillbook.feature.properties.PropertyDetailsFilters
import com.thecorporatedeveloper.rentbillbook.feature.properties.PropertyUnitSummary
import com.thecorporatedeveloper.rentbillbook.ui.theme.BorderSubtle
import com.thecorporatedeveloper.rentbillbook.ui.theme.BrandBlue
import com.thecorporatedeveloper.rentbillbook.ui.theme.DividerLight
import com.thecorporatedeveloper.rentbillbook.ui.theme.IceBlueSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.LightBlueCard
import com.thecorporatedeveloper.rentbillbook.ui.theme.NavyPrimary
import com.thecorporatedeveloper.rentbillbook.ui.theme.ScreenBackground
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftGreenSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftOrangeSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftPurpleSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftRedSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusGreen
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusGreenDark
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusOrange
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusPurple
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusRed
import com.thecorporatedeveloper.rentbillbook.ui.theme.SurfaceElevated
import com.thecorporatedeveloper.rentbillbook.ui.theme.SurfaceWhite
import com.thecorporatedeveloper.rentbillbook.ui.theme.TextMuted
import com.thecorporatedeveloper.rentbillbook.ui.theme.TextPrimary
import com.thecorporatedeveloper.rentbillbook.ui.theme.TextSecondary
import kotlin.math.roundToInt

private sealed class DashboardActivityItem(
    open val id: String,
    open val timestampMs: Long,
    open val sortPriority: Int
) {
    data class BillGenerated(
        val bill: BillEntity,
        val unitName: String,
        val periodLabel: String,
        override val timestampMs: Long
    ) : DashboardActivityItem(id = "bill_${bill.billId}", timestampMs = timestampMs, sortPriority = 1)

    data class PaymentReceived(
        val payment: PaymentEntity,
        val unitName: String,
        val methodLabel: String,
        val dateLabel: String,
        override val timestampMs: Long
    ) : DashboardActivityItem(id = "pay_${payment.paymentId}", timestampMs = timestampMs, sortPriority = 0)

    data class ReadingRecorded(
        val reading: MeterReadingEntity,
        val unitName: String,
        val monthLabel: String,
        override val timestampMs: Long
    ) : DashboardActivityItem(id = "read_${reading.readingId}", timestampMs = timestampMs, sortPriority = 2)
}

/**
 * Screen 05: Home Dashboard — Redesigned blue-and-white RentBillBook overview with
 * Settings + Notification header, blue gradient welcome banner, property selector,
 * monthly collection progress card, 4-stat row, 2x3 quick action grid, and unified recent activity.
 */
@Composable
fun DashboardScreen(
    state: RentBillBookUiState,
    onOpenNotifications: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenProperties: () -> Unit,
    onOpenRooms: () -> Unit = onOpenProperties,
    onOpenTenants: () -> Unit = {},
    onAddProperty: () -> Unit = onOpenProperties,
    onEditProperty: (String) -> Unit = { onOpenProperties() },
    onAddUnit: (String) -> Unit = { onOpenProperties() },
    onBulkCreateUnits: (String?) -> Unit = {},
    onRecordReading: () -> Unit,
    onRecordReadingAndBill: () -> Unit = onRecordReading,
    onGenerateBill: () -> Unit,
    onGenerateBulkBills: () -> Unit = onGenerateBill,
    onRecordPayment: () -> Unit,
    onAddTenant: () -> Unit,
    onBulkAddTenants: () -> Unit = {},
    onAddTenancy: () -> Unit,
    onOpenBills: () -> Unit,
    onOpenPayments: () -> Unit = onOpenBills,
    onOpenBillDetail: (String) -> Unit,
    onOpenPaymentDetail: (String) -> Unit = { onOpenBills() },
    onOpenReadingDetail: (String) -> Unit = { onRecordReading() },
    onOpenElectricityReadings: () -> Unit = onRecordReading,
    onSyncNow: () -> Unit
) {
    val hour = DateUtils.greetingHour()
    val greeting = when {
        hour < 12 -> stringResource(R.string.greeting_morning)
        hour < 17 -> stringResource(R.string.greeting_afternoon)
        else -> stringResource(R.string.greeting_evening)
    }

    var selectedPropertyId by rememberSaveable { mutableStateOf<String?>(null) }
    var showPropertyDropdown by remember { mutableStateOf(false) }
    var showAllActionsDialog by remember { mutableStateOf(false) }
    var showSelectPropertyForUnitDialog by remember { mutableStateOf(false) }

    // Ensure selectedPropertyId stays valid when properties change
    val activeSelectedProperty: PropertyEntity? = remember(state.properties, selectedPropertyId) {
        when {
            state.properties.isEmpty() -> null
            selectedPropertyId != null -> state.properties.firstOrNull { it.propertyId == selectedPropertyId }
            state.properties.size == 1 -> state.properties.first()
            else -> null
        }
    }
    val effectivePropertyId = activeSelectedProperty?.propertyId

    val unitsById = remember(state.units) { state.units.associateBy { it.unitId } }
    val scopedUnits = remember(state.units, effectivePropertyId) {
        if (effectivePropertyId == null) state.units else state.units.filter { it.propertyId == effectivePropertyId }
    }
    val scopedUnitIds = remember(scopedUnits) { scopedUnits.map { it.unitId }.toSet() }
    val scopedBills = remember(state.bills, effectivePropertyId) {
        if (effectivePropertyId == null) state.bills else state.bills.filter { it.propertyId == effectivePropertyId }
    }
    val scopedPayments = remember(state.payments, effectivePropertyId, unitsById) {
        if (effectivePropertyId == null) {
            state.payments
        } else {
            state.payments.filter { unitsById[it.unitId]?.propertyId == effectivePropertyId }
        }
    }
    val scopedReadings = remember(state.meterReadings, effectivePropertyId, scopedUnitIds) {
        if (effectivePropertyId == null) {
            state.meterReadings
        } else {
            state.meterReadings.filter { it.propertyId == effectivePropertyId || it.unitId in scopedUnitIds }
        }
    }

    // Statistics (Live Room/Firebase figures derived dynamically from units & active tenancies)
    val unitSummary = remember(scopedUnits, state.tenancies, effectivePropertyId) {
        if (effectivePropertyId != null) {
            PropertyDetailsFilters.unitSummary(scopedUnits, state.tenancies, effectivePropertyId)
        } else {
            scopedUnits.groupBy { it.propertyId }.entries.fold(PropertyUnitSummary(0, 0, 0)) { acc, (pid, _) ->
                val sub = PropertyDetailsFilters.unitSummary(scopedUnits, state.tenancies, pid)
                PropertyUnitSummary(
                    totalUnits = acc.totalUnits + sub.totalUnits,
                    occupiedUnits = acc.occupiedUnits + sub.occupiedUnits,
                    vacantUnits = acc.vacantUnits + sub.vacantUnits
                )
            }
        }
    }
    val totalUnitsCount = unitSummary.totalUnits
    val occupiedUnitsCount = unitSummary.occupiedUnits
    val vacantUnitsCount = unitSummary.vacantUnits
    val tenantsCount = remember(state.tenants, state.tenancies, effectivePropertyId) {
        if (effectivePropertyId == null) {
            state.tenants.size
        } else {
            state.tenancies
                .filter { it.propertyId == effectivePropertyId && it.tenancyStatus == "ACTIVE" }
                .map { it.tenantId }
                .distinct()
                .size
        }
    }

    // Collection Summary for current month (using BillingEngine reporting rules)
    val currentMonth = remember { DateUtils.currentYearMonth() }
    val currentMonthShort = remember(currentMonth) { DateUtils.formatMonthLabel(currentMonth) }
    val collectionMetrics = remember(currentMonth, scopedBills, scopedPayments, state.allocations) {
        val monthSummary = BillingEngine.buildMonthlyFinancialSummary(
            yearMonth = currentMonth,
            bills = scopedBills,
            payments = scopedPayments,
            allocations = state.allocations
        )
        val totalOutstandingAllMonths = BillingEngine.computeTenantOutstandingPaise(scopedBills, state.allocations)
        val collectedPaise = monthSummary.totalCollectionPaise
        val pendingPaise = if (monthSummary.totalBilledPaise > 0L) {
            monthSummary.totalPendingPaise
        } else {
            totalOutstandingAllMonths
        }
        val totalPayablePaise = maxOf(monthSummary.totalBilledPaise, collectedPaise + pendingPaise)
        val ratio = if (totalPayablePaise > 0L) {
            (collectedPaise.toFloat() / totalPayablePaise.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
        val percentInt = (ratio * 100f).roundToInt()
        QuadMetrics(
            collectedPaise = collectedPaise,
            pendingPaise = pendingPaise,
            totalPayablePaise = totalPayablePaise,
            ratio = ratio,
            percentInt = percentInt
        )
    }

    // Unified Recent Activity Feed (Bills Generated, Payments Received, Readings Recorded)
    val activityFeed = remember(scopedBills, scopedPayments, scopedReadings, unitsById) {
        val items = mutableListOf<DashboardActivityItem>()
        scopedBills.forEach { bill ->
            val unitName = unitsById[bill.unitId]?.unitName ?: "Unit"
            val periodLabel = DateUtils.formatBillPeriodSummaryLabel(
                billingPeriodStart = bill.billingPeriodStart,
                billingPeriodEnd = bill.billingPeriodEnd,
                fallbackDateIso = bill.billDate
            )
            items.add(
                DashboardActivityItem.BillGenerated(
                    bill = bill,
                    unitName = unitName,
                    periodLabel = periodLabel,
                    timestampMs = maxOf(bill.updatedAt, bill.createdAt)
                )
            )
        }
        scopedPayments
            .filter { it.paymentStatus != "REVERSED" }
            .forEach { payment ->
                val unitName = unitsById[payment.unitId]?.unitName ?: "Unit"
                val method = PaymentMethod.fromString(payment.paymentMethod).label
                val dateLabel = DateUtils.formatDisplayDate(payment.paymentDate)
                items.add(
                    DashboardActivityItem.PaymentReceived(
                        payment = payment,
                        unitName = unitName,
                        methodLabel = method,
                        dateLabel = dateLabel,
                        timestampMs = payment.createdAt
                    )
                )
            }
        scopedReadings.forEach { reading ->
            val unitName = unitsById[reading.unitId]?.unitName ?: "Unit"
            val monthLabel = DateUtils.formatBillPeriodSummaryLabel(
                billingPeriodStart = reading.billingPeriodStart,
                billingPeriodEnd = reading.billingPeriodEnd,
                fallbackDateIso = reading.readingDate
            )
            items.add(
                DashboardActivityItem.ReadingRecorded(
                    reading = reading,
                    unitName = unitName,
                    monthLabel = monthLabel,
                    timestampMs = reading.createdAt
                )
            )
        }
        items.sortedWith(
            compareByDescending<DashboardActivityItem> { it.timestampMs }
                .thenBy { it.sortPriority }
                .thenBy { it.id }
        ).take(8)
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("screen_dashboard"),
        containerColor = ScreenBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            RbbBrandedTopBar(
                actions = {
                    IconButton(
                        onClick = onOpenNotifications,
                        modifier = Modifier.testTag("dashboard_notifications_btn")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(IceBlueSurface),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Filled.Notifications,
                                contentDescription = stringResource(R.string.notifications_title),
                                tint = NavyPrimary,
                                modifier = Modifier.size(21.dp)
                            )
                            if (state.dashboard.unreadNotifications > 0) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(top = 4.dp, end = 4.dp)
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(StatusRed),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (state.dashboard.unreadNotifications > 99) "99+" else state.dashboard.unreadNotifications.toString(),
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 9.sp,
                                            lineHeight = 9.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("dashboard_settings_btn")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(IceBlueSurface),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Filled.Settings,
                                contentDescription = stringResource(R.string.settings_title),
                                tint = NavyPrimary,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        when {
            state.isInitialLoading -> {
                ShimmerDashboard(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(ScreenBackground)
                        .padding(innerPadding)
                )
            }
            state.loadError != null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(ScreenBackground)
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    RbbErrorState(
                        message = state.loadError,
                        testTag = "error_dashboard"
                    )
                }
            }
            else -> {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(ScreenBackground)
                .padding(innerPadding)
                .testTag("dashboard_lazy_list"),
            contentPadding = PaddingValues(top = 14.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Compact Light-Blue Gradient Welcome Banner + Separate Property Selector Card Below
            item {
                WelcomeBannerWithPropertySelector(
                    greeting = greeting,
                    properties = state.properties,
                    selectedProperty = activeSelectedProperty,
                    isAllSelected = effectivePropertyId == null && state.properties.size > 1,
                    dropdownExpanded = showPropertyDropdown,
                    onToggleDropdown = {
                        if (state.properties.isNotEmpty()) {
                            showPropertyDropdown = true
                        } else {
                            onAddProperty()
                        }
                    },
                    onDismissDropdown = { showPropertyDropdown = false },
                    onSelectProperty = { propId ->
                        selectedPropertyId = propId
                        showPropertyDropdown = false
                    }
                )
            }

            // 2. Prominent Monthly Collection Summary Card
            item {
                CollectionSummaryCard(
                    monthLabel = currentMonthShort,
                    collectedPaise = collectionMetrics.collectedPaise,
                    totalPayablePaise = collectionMetrics.totalPayablePaise,
                    pendingPaise = collectionMetrics.pendingPaise,
                    progressRatio = collectionMetrics.ratio,
                    percentInt = collectionMetrics.percentInt,
                    onClick = onOpenBills,
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .testTag("dashboard_collection_card")
                )
            }

            // 3. 4 Compact Statistics Cards (Total Units, Occupied, Vacant, Tenants)
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CompactDashboardStatCard(
                        icon = Icons.Filled.MeetingRoom,
                        iconTint = BrandBlue,
                        label = stringResource(R.string.stat_total_units),
                        value = totalUnitsCount.toString(),
                        onClick = onOpenRooms,
                        testTag = "stat_card_units",
                        modifier = Modifier.weight(1f)
                    )
                    CompactDashboardStatCard(
                        icon = Icons.Filled.Groups,
                        iconTint = StatusGreen,
                        label = stringResource(R.string.stat_occupied),
                        value = occupiedUnitsCount.toString(),
                        onClick = onOpenRooms,
                        testTag = "stat_card_occupied",
                        modifier = Modifier.weight(1f)
                    )
                    CompactDashboardStatCard(
                        icon = Icons.Outlined.DoorFront,
                        iconTint = StatusOrange,
                        label = stringResource(R.string.stat_vacant),
                        value = vacantUnitsCount.toString(),
                        onClick = onOpenRooms,
                        testTag = "stat_card_vacant",
                        modifier = Modifier.weight(1f)
                    )
                    CompactDashboardStatCard(
                        icon = Icons.Filled.Person,
                        iconTint = StatusPurple,
                        label = stringResource(R.string.stat_tenants),
                        value = tenantsCount.toString(),
                        onClick = onOpenTenants,
                        testTag = "stat_card_tenants",
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 4. Real-Time Sync Status Banner
            item {
                SyncStatusBanner(
                    syncSummary = state.syncSummary,
                    onSyncNow = onSyncNow,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }

            // 4b. Property Default Electricity Rate Reminder (shown if any property has no default rate yet)
            val propMissingRate = state.properties.firstOrNull { it.defaultElectricityRatePaise <= 0L }
            if (propMissingRate != null) {
                item {
                    Surface(
                        onClick = { onEditProperty(propMissingRate.propertyId) },
                        shape = RoundedCornerShape(16.dp),
                        color = SoftOrangeSurface,
                        border = BorderStroke(1.dp, StatusOrange.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .testTag("dashboard_electricity_rate_reminder")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Bolt,
                                contentDescription = null,
                                tint = StatusOrange,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.reminder_set_electricity_rate_title),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = NavyPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = stringResource(
                                        R.string.reminder_set_electricity_rate_subtitle,
                                        propMissingRate.propertyName
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = StatusOrange
                            )
                        }
                    }
                }
            }

            // 5. Quick Actions (2-row x 3-column colourful grid)
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .testTag("dashboard_quick_actions"),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SectionHeaderRow(
                        title = stringResource(R.string.quick_actions),
                        actionText = stringResource(R.string.view_all),
                        actionTag = "quick_actions_view_all",
                        onActionClick = { showAllActionsDialog = true }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PastelQuickActionTile(
                            icon = Icons.Filled.AddHomeWork,
                            iconTint = StatusOrange,
                            containerColor = SoftOrangeSurface,
                            borderColor = StatusOrange.copy(alpha = 0.28f),
                            label = stringResource(R.string.action_add_property_tile),
                            onClick = onAddProperty,
                            testTag = "quick_action_add_property",
                            modifier = Modifier.weight(1f)
                        )
                        PastelQuickActionTile(
                            icon = Icons.Filled.DoorSliding,
                            iconTint = BrandBlue,
                            containerColor = IceBlueSurface,
                            borderColor = BrandBlue.copy(alpha = 0.25f),
                            label = stringResource(R.string.action_add_unit_tile),
                            onClick = {
                                when {
                                    effectivePropertyId != null -> onAddUnit(effectivePropertyId)
                                    state.properties.size == 1 -> onAddUnit(state.properties.first().propertyId)
                                    state.properties.isEmpty() -> onAddProperty()
                                    else -> showSelectPropertyForUnitDialog = true
                                }
                            },
                            testTag = "quick_action_add_unit",
                            modifier = Modifier.weight(1f)
                        )
                        PastelQuickActionTile(
                            icon = Icons.Filled.PersonAdd,
                            iconTint = StatusGreen,
                            containerColor = SoftGreenSurface,
                            borderColor = StatusGreen.copy(alpha = 0.28f),
                            label = stringResource(R.string.action_add_tenant_tile),
                            onClick = onAddTenant,
                            testTag = "quick_action_tenant",
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PastelQuickActionTile(
                            icon = Icons.Filled.ElectricBolt,
                            iconTint = StatusPurple,
                            containerColor = SoftPurpleSurface,
                            borderColor = StatusPurple.copy(alpha = 0.28f),
                            label = stringResource(R.string.action_reading_and_bill_tile),
                            onClick = onRecordReadingAndBill,
                            testTag = "quick_action_reading_and_bill",
                            modifier = Modifier.weight(1f)
                        )
                        PastelQuickActionTile(
                            icon = Icons.Filled.CurrencyRupee,
                            iconTint = StatusRed,
                            containerColor = SoftRedSurface,
                            borderColor = StatusRed.copy(alpha = 0.28f),
                            label = stringResource(R.string.action_record_payment_tile),
                            onClick = onRecordPayment,
                            testTag = "quick_action_payment",
                            modifier = Modifier.weight(1f)
                        )
                        PastelQuickActionTile(
                            icon = Icons.Filled.Apartment,
                            iconTint = BrandBlue,
                            containerColor = IceBlueSurface,
                            borderColor = BrandBlue.copy(alpha = 0.25f),
                            label = stringResource(R.string.action_create_tenancy_tile),
                            onClick = onAddTenancy,
                            testTag = "quick_action_create_tenancy",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 6. Recent Activity Header + Cleaner Unified Feed
            item {
                SectionHeaderRow(
                    title = stringResource(R.string.recent_activity),
                    actionText = stringResource(R.string.view_all),
                    actionTag = "recent_activity_view_all",
                    onActionClick = onOpenBills,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }

            if (activityFeed.isEmpty()) {
                item {
                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                        RbbEmptyState(
                            icon = Icons.Filled.Apartment,
                            title = if (state.properties.isEmpty()) stringResource(R.string.empty_properties) else "No billing activity yet",
                            subtitle = if (state.properties.isEmpty()) {
                                "Add your first property, rooms, and tenants to start tracking rent and electricity."
                            } else {
                                "Record an electricity reading, generate a monthly bill, or log a payment to see activity here."
                            },
                            actionLabel = if (state.properties.isEmpty()) stringResource(R.string.action_add_property) else stringResource(R.string.title_generate_bill),
                            onAction = if (state.properties.isEmpty()) onAddProperty else onGenerateBill
                        )
                    }
                }
            } else {
                items(activityFeed, key = { it.id }) { activity ->
                    DashboardActivityRowCard(
                        item = activity,
                        onOpenBillDetail = onOpenBillDetail,
                        onOpenPaymentDetail = onOpenPaymentDetail,
                        onOpenReadingDetail = onOpenReadingDetail,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }
        }
            }
        }
    }

    if (showSelectPropertyForUnitDialog) {
        AlertDialog(
            onDismissRequest = { showSelectPropertyForUnitDialog = false },
            title = {
                Text(
                    text = stringResource(R.string.dialog_select_property_title),
                    fontWeight = FontWeight.Bold,
                    color = NavyPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.dialog_choose_property_for_unit),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    state.properties.forEach { prop ->
                        Surface(
                            onClick = {
                                showSelectPropertyForUnitDialog = false
                                onAddUnit(prop.propertyId)
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = IceBlueSurface,
                            border = BorderStroke(1.dp, BorderSubtle),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("pick_property_unit_${prop.propertyId}")
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.Apartment, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(prop.propertyName, style = MaterialTheme.typography.titleSmall, color = NavyPrimary, fontWeight = FontWeight.Bold)
                                    Text(prop.address, style = MaterialTheme.typography.bodySmall, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = TextMuted)
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showSelectPropertyForUnitDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (showAllActionsDialog) {
        AlertDialog(
            onDismissRequest = { showAllActionsDialog = false },
            modifier = Modifier.testTag("quick_actions_dialog"),
            title = {
                Text(
                    text = stringResource(R.string.quick_actions),
                    fontWeight = FontWeight.Bold,
                    color = NavyPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ShortcutActionRow(
                        icon = Icons.Filled.AddHomeWork,
                        tint = StatusOrange,
                        title = stringResource(R.string.action_add_property),
                        testTag = "quick_action_add_property",
                        onClick = { showAllActionsDialog = false; onAddProperty() }
                    )
                    ShortcutActionRow(
                        icon = Icons.Filled.DoorSliding,
                        tint = BrandBlue,
                        title = stringResource(R.string.action_add_unit),
                        testTag = "quick_action_add_unit_dialog",
                        onClick = {
                            showAllActionsDialog = false
                            when {
                                effectivePropertyId != null -> onAddUnit(effectivePropertyId)
                                state.properties.size == 1 -> onAddUnit(state.properties.first().propertyId)
                                state.properties.isEmpty() -> onAddProperty()
                                else -> showSelectPropertyForUnitDialog = true
                            }
                        }
                    )
                    ShortcutActionRow(
                        icon = Icons.Filled.PersonAdd,
                        tint = StatusGreen,
                        title = stringResource(R.string.add_tenant),
                        testTag = "quick_action_add_tenant",
                        onClick = { showAllActionsDialog = false; onAddTenant() }
                    )
                    ShortcutActionRow(
                        icon = Icons.Filled.Groups,
                        tint = StatusGreen,
                        title = stringResource(R.string.bulk_add_tenants_title),
                        testTag = "quick_action_bulk_add_tenants",
                        onClick = { showAllActionsDialog = false; onBulkAddTenants() }
                    )
                    ShortcutActionRow(
                        icon = Icons.Filled.ElectricBolt,
                        tint = StatusPurple,
                        title = stringResource(R.string.action_record_reading_and_bill),
                        testTag = "quick_action_record_reading_and_bill",
                        onClick = { showAllActionsDialog = false; onRecordReadingAndBill() }
                    )
                    ShortcutActionRow(
                        icon = Icons.Filled.Payments,
                        tint = StatusRed,
                        title = stringResource(R.string.record_payment_title),
                        testTag = "quick_action_record_payment",
                        onClick = { showAllActionsDialog = false; onRecordPayment() }
                    )
                    ShortcutActionRow(
                        icon = Icons.Filled.Apartment,
                        tint = BrandBlue,
                        title = stringResource(R.string.create_tenancy_title),
                        testTag = "quick_action_create_tenancy",
                        onClick = { showAllActionsDialog = false; onAddTenancy() }
                    )
                    ShortcutActionRow(
                        icon = Icons.Filled.DoorSliding,
                        tint = StatusPurple,
                        title = stringResource(R.string.title_bulk_create_units),
                        testTag = "quick_action_bulk_create_units",
                        onClick = { showAllActionsDialog = false; onBulkCreateUnits(effectivePropertyId) }
                    )
                    ShortcutActionRow(
                        icon = Icons.Filled.BarChart,
                        tint = BrandBlue,
                        title = stringResource(R.string.action_generate_all_bills_bulk),
                        testTag = "quick_action_generate_bulk_bills",
                        onClick = { showAllActionsDialog = false; onGenerateBulkBills() }
                    )
                    ShortcutActionRow(
                        icon = Icons.Filled.AccountBalanceWallet,
                        tint = StatusGreen,
                        title = stringResource(R.string.payment_history_title),
                        testTag = "quick_action_payment_history",
                        onClick = { showAllActionsDialog = false; onOpenPayments() }
                    )
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(
                    onClick = { showAllActionsDialog = false },
                    modifier = Modifier.testTag("quick_actions_cancel_btn")
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

private data class QuadMetrics(
    val collectedPaise: Long,
    val pendingPaise: Long,
    val totalPayablePaise: Long,
    val ratio: Float,
    val percentInt: Int
)

@Composable
private fun WelcomeBannerWithPropertySelector(
    greeting: String,
    properties: List<PropertyEntity>,
    selectedProperty: PropertyEntity?,
    isAllSelected: Boolean,
    dropdownExpanded: Boolean,
    onToggleDropdown: () -> Unit,
    onDismissDropdown: () -> Unit,
    onSelectProperty: (String?) -> Unit
) {
    val selectorTitle = when {
        properties.isEmpty() -> stringResource(R.string.empty_properties)
        selectedProperty != null -> selectedProperty.propertyName
        else -> stringResource(R.string.dashboard_all_properties)
    }
    val selectorSubtitle = when {
        properties.isEmpty() -> "Tap here to add your first building"
        selectedProperty != null -> selectedProperty.address
        else -> stringResource(R.string.dashboard_all_properties_subtitle, properties.size)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Compact Light-Blue Gradient Welcome Banner Card
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("dashboard_hero_banner"),
            shape = RoundedCornerShape(20.dp),
            color = LightBlueCard,
            border = BorderStroke(1.dp, BorderSubtle),
            shadowElevation = 2.dp
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                SurfaceElevated,
                                IceBlueSurface,
                                LightBlueCard
                            )
                        )
                    )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = greeting,
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = (-0.3).sp
                                ),
                                color = NavyPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Spacer(Modifier.width(6.dp))
                            Image(
                                painter = painterResource(id = R.drawable.ill_greeting_sun),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.dashboard_tagline),
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 12.5.sp,
                                lineHeight = 17.sp
                            ),
                            color = TextPrimary.copy(alpha = 0.80f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Surface(
                        modifier = Modifier.size(width = 100.dp, height = 80.dp),
                        shape = RoundedCornerShape(14.dp),
                        color = IceBlueSurface,
                        border = BorderStroke(1.dp, BorderSubtle),
                        shadowElevation = 1.dp
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ill_properties_banner),
                            contentDescription = "Rental apartment building illustration",
                            contentScale = ContentScale.Crop,
                            alignment = Alignment.Center,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }

        // Separate White Rounded Property Selector Card Below Banner
        Box(modifier = Modifier.fillMaxWidth()) {
            Surface(
                onClick = onToggleDropdown,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dashboard_property_selector"),
                shape = RoundedCornerShape(16.dp),
                color = SurfaceWhite,
                border = BorderStroke(1.dp, BorderSubtle),
                shadowElevation = 2.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(IceBlueSurface),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Apartment,
                            contentDescription = null,
                            tint = BrandBlue,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = selectorTitle,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = NavyPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = selectorSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowDown,
                        contentDescription = "Select property",
                        tint = NavyPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            DropdownMenu(
                expanded = dropdownExpanded,
                onDismissRequest = onDismissDropdown
            ) {
                if (properties.size > 1) {
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(
                                    text = "${stringResource(R.string.dashboard_all_properties)} (${properties.size})",
                                    fontWeight = if (isAllSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = NavyPrimary
                                )
                                Text(
                                    text = stringResource(R.string.dashboard_all_properties_subtitle, properties.size),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        },
                        onClick = { onSelectProperty(null) },
                        modifier = Modifier.testTag("property_option_all")
                    )
                    HorizontalDivider(color = DividerLight)
                }
                properties.forEach { prop ->
                    val isSelected = selectedProperty?.propertyId == prop.propertyId
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(
                                    text = prop.propertyName,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = NavyPrimary
                                )
                                Text(
                                    text = prop.address,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        },
                        onClick = { onSelectProperty(prop.propertyId) },
                        modifier = Modifier.testTag("property_option_${prop.propertyId}")
                    )
                }
            }
        }
    }
}

@Composable
private fun CollectionSummaryCard(
    monthLabel: String,
    collectedPaise: Long,
    totalPayablePaise: Long,
    pendingPaise: Long,
    progressRatio: Float,
    percentInt: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = SurfaceWhite,
        border = BorderStroke(1.dp, BorderSubtle),
        shadowElevation = 2.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(SurfaceElevated, SurfaceWhite)
                    )
                )
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left: Total Collection + Progress Bar
            Column(
                modifier = Modifier
                    .weight(1.18f)
                    .padding(end = 12.dp)
            ) {
                Text(
                    text = stringResource(R.string.dashboard_total_collection_month, monthLabel),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                val collectedStr = MoneyFormatter.formatRupees(collectedPaise)
                val collectedFontSize = when {
                    collectedStr.length >= 11 -> 20.sp
                    collectedStr.length >= 9 -> 24.sp
                    else -> 28.sp
                }
                Text(
                    text = collectedStr,
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontSize = collectedFontSize,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.5).sp
                    ),
                    color = StatusGreen,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(
                        R.string.dashboard_of_total_pct,
                        MoneyFormatter.formatRupees(totalPayablePaise),
                        percentInt
                    ),
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(9.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(DividerLight)
                ) {
                    if (progressRatio > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(progressRatio)
                                .clip(RoundedCornerShape(5.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(StatusGreen, StatusGreenDark)
                                    )
                                )
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(94.dp)
                    .background(DividerLight)
            )

            // Right: Collected & Pending Breakdown
            Column(
                modifier = Modifier
                    .weight(0.92f)
                    .padding(start = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(SoftGreenSurface),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.BarChart,
                            contentDescription = null,
                            tint = StatusGreen,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = MoneyFormatter.formatRupees(collectedPaise),
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = NavyPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.stat_collected),
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                            maxLines = 1
                        )
                    }
                }

                HorizontalDivider(color = DividerLight, thickness = 1.dp)

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(SoftRedSurface),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.HourglassBottom,
                            contentDescription = null,
                            tint = StatusRed,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = MoneyFormatter.formatRupees(pendingPaise),
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = StatusRed,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.stat_total_due),
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactDashboardStatCard(
    icon: ImageVector,
    iconTint: Color,
    label: String,
    value: String,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier
            .semantics(mergeDescendants = true) {}
            .testTag(testTag),
        shape = RoundedCornerShape(14.dp),
        color = SurfaceWhite,
        border = BorderStroke(1.dp, BorderSubtle.copy(alpha = 0.85f)),
        shadowElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = TextSecondary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold
                ),
                color = NavyPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SectionHeaderRow(
    title: String,
    actionText: String,
    actionTag: String,
    onActionClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge.copy(
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold
            ),
            color = NavyPrimary
        )
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onActionClick)
                .padding(horizontal = 6.dp, vertical = 6.dp)
                .testTag(actionTag),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = actionText,
                style = MaterialTheme.typography.labelLarge,
                color = BrandBlue,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = BrandBlue,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun PastelQuickActionTile(
    icon: ImageVector,
    iconTint: Color,
    containerColor: Color,
    borderColor: Color,
    label: String,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier
            .heightIn(min = 76.dp)
            .testTag(testTag),
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = iconTint,
                modifier = Modifier.size(25.dp)
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 11.5.sp,
                    lineHeight = 14.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = NavyPrimary,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DashboardActivityRowCard(
    item: DashboardActivityItem,
    onOpenBillDetail: (String) -> Unit,
    onOpenPaymentDetail: (String) -> Unit,
    onOpenReadingDetail: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val title: String
    val subtitle: String
    val amountText: String?
    val amountColor: Color
    val icon: ImageVector
    val iconTint: Color
    val iconBg: Color
    val onClick: () -> Unit

    when (item) {
        is DashboardActivityItem.BillGenerated -> {
            title = stringResource(R.string.activity_bill_generated)
            subtitle = "${item.unitName} • ${item.periodLabel}"
            amountText = MoneyFormatter.formatRupees(item.bill.totalPayablePaise)
            amountColor = NavyPrimary
            icon = Icons.AutoMirrored.Filled.ReceiptLong
            iconTint = BrandBlue
            iconBg = IceBlueSurface
            onClick = { onOpenBillDetail(item.bill.billId) }
        }
        is DashboardActivityItem.PaymentReceived -> {
            title = stringResource(R.string.activity_payment_received)
            subtitle = "${item.unitName} • ${item.methodLabel} • ${item.dateLabel}"
            amountText = MoneyFormatter.formatRupees(item.payment.amountPaise)
            amountColor = StatusGreen
            icon = Icons.Filled.AccountBalanceWallet
            iconTint = StatusGreen
            iconBg = SoftGreenSurface
            onClick = { onOpenPaymentDetail(item.payment.paymentId) }
        }
        is DashboardActivityItem.ReadingRecorded -> {
            title = stringResource(R.string.activity_reading_recorded)
            subtitle = "${item.unitName} • ${item.monthLabel} • ${item.reading.unitsConsumed} Units"
            amountText = null
            amountColor = NavyPrimary
            icon = Icons.Filled.Bolt
            iconTint = StatusOrange
            iconBg = SoftOrangeSurface
            onClick = { onOpenReadingDetail(item.reading.readingId) }
        }
    }

    Surface(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .testTag("recent_activity_${item.id}"),
        shape = RoundedCornerShape(16.dp),
        color = SurfaceWhite,
        border = BorderStroke(1.dp, BorderSubtle.copy(alpha = 0.75f)),
        shadowElevation = 1.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = NavyPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!amountText.isNullOrBlank()) {
                Spacer(Modifier.width(8.dp))
                Text(
                    text = amountText,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    ),
                    color = amountColor,
                    maxLines = 1
                )
            }
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = TextMuted,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun ShortcutActionRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    testTag: String? = null,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = ScreenBackground,
        border = BorderStroke(1.dp, BorderSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = NavyPrimary,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = TextMuted)
        }
    }
}
