package com.thecorporatedeveloper.rentbillbook.feature.payments

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbErrorState
import com.thecorporatedeveloper.rentbillbook.core.designsystem.ShimmerListScreen
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thecorporatedeveloper.rentbillbook.R
import com.thecorporatedeveloper.rentbillbook.core.common.DateUtils
import com.thecorporatedeveloper.rentbillbook.core.common.MoneyFormatter
import com.thecorporatedeveloper.rentbillbook.core.database.PaymentEntity
import com.thecorporatedeveloper.rentbillbook.core.database.SyncQueueEntity
import com.thecorporatedeveloper.rentbillbook.core.database.UnitEntity
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbEmptyState
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbFilterChipsRow
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbGradientPillButton
import com.thecorporatedeveloper.rentbillbook.domain.model.PaymentMethod
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookUiState
import com.thecorporatedeveloper.rentbillbook.ui.theme.BorderSubtle
import com.thecorporatedeveloper.rentbillbook.ui.theme.BrandBlue
import com.thecorporatedeveloper.rentbillbook.ui.theme.DividerLight
import com.thecorporatedeveloper.rentbillbook.ui.theme.IceBlueSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.LightBlueCard
import com.thecorporatedeveloper.rentbillbook.ui.theme.NavyPrimary
import com.thecorporatedeveloper.rentbillbook.ui.theme.PropertySheetBg
import com.thecorporatedeveloper.rentbillbook.ui.theme.SettingsSkyTop
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftGreenSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftOrangeSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftRedSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusGreen
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusOrange
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusRed
import com.thecorporatedeveloper.rentbillbook.ui.theme.SurfaceElevated
import com.thecorporatedeveloper.rentbillbook.ui.theme.SurfaceWhite
import com.thecorporatedeveloper.rentbillbook.ui.theme.TextMuted
import com.thecorporatedeveloper.rentbillbook.ui.theme.TextSecondary
import com.thecorporatedeveloper.rentbillbook.ui.theme.ThemeColorMath

enum class PaymentHistoryStatusDisplay {
    ACCEPTED,
    PENDING_SYNC,
    REVERSED
}

enum class PaymentSyncBadgeState {
    SYNCED,
    PENDING_SYNC,
    SYNC_CONFLICT
}

data class PaymentHistorySummary(
    val totalReceivedPaise: Long,
    val totalCount: Int,
    val receivedCount: Int,
    val pendingSyncCount: Int,
    val reversedCount: Int
)

/**
 * Pure filtering and summary helpers for PaymentHistoryScreen.
 * Ensures month filtering strictly uses paymentDate (never createdAt),
 * pending sync reflects both PaymentEntity.syncStatus and active SyncQueue items,
 * financial status (Received/Reversed) is clearly separated from cloud sync status,
 * and reversed payments are never counted as successful collections.
 */
object PaymentHistoryFilters {

    fun pendingSyncPaymentIds(syncQueue: List<SyncQueueEntity>): Set<String> =
        syncQueue
            .filter { it.entityType == "PAYMENT" && it.syncStatus != "SYNCED" }
            .mapTo(HashSet()) { it.entityId }

    fun conflictPaymentIds(syncQueue: List<SyncQueueEntity>): Set<String> =
        syncQueue
            .filter { it.entityType == "PAYMENT" && it.syncStatus == "NEEDS_ATTENTION" }
            .mapTo(HashSet()) { it.entityId }

    fun isReversed(payment: PaymentEntity): Boolean =
        payment.paymentStatus.equals("REVERSED", ignoreCase = true) ||
            payment.paymentStatus.equals("REJECTED", ignoreCase = true)

    fun isPendingSync(payment: PaymentEntity, pendingSyncIds: Set<String>): Boolean =
        !isReversed(payment) && (payment.syncStatus != "SYNCED" || payment.paymentId in pendingSyncIds)

    fun syncBadgeState(
        payment: PaymentEntity,
        pendingSyncIds: Set<String>,
        conflictIds: Set<String> = emptySet()
    ): PaymentSyncBadgeState = when {
        payment.syncStatus == "NEEDS_ATTENTION" || payment.paymentId in conflictIds -> PaymentSyncBadgeState.SYNC_CONFLICT
        payment.syncStatus != "SYNCED" || payment.paymentId in pendingSyncIds -> PaymentSyncBadgeState.PENDING_SYNC
        else -> PaymentSyncBadgeState.SYNCED
    }

    fun isReceivedCollection(payment: PaymentEntity): Boolean =
        !isReversed(payment) &&
            (payment.paymentStatus.equals("ACCEPTED", ignoreCase = true) ||
                payment.paymentStatus.equals("PENDING", ignoreCase = true))

    fun cardStatus(payment: PaymentEntity, pendingSyncIds: Set<String>): PaymentHistoryStatusDisplay = when {
        isReversed(payment) -> PaymentHistoryStatusDisplay.REVERSED
        isPendingSync(payment, pendingSyncIds) -> PaymentHistoryStatusDisplay.PENDING_SYNC
        else -> PaymentHistoryStatusDisplay.ACCEPTED
    }

    fun availableMonths(payments: List<PaymentEntity>): List<String> {
        val paymentMonths = payments
            .map { it.paymentDate.trim().take(7) }
            .filter { it.matches(Regex("\\d{4}-\\d{2}")) }
        val combined = (DateUtils.getRecentYearMonths(12) + paymentMonths)
            .distinct()
            .sortedDescending()
        return listOf("ALL") + combined
    }

    fun scopePayments(
        payments: List<PaymentEntity>,
        selectedMonth: String,
        propertyIdFilter: String?,
        tenantIdFilter: String?,
        unitsById: Map<String, UnitEntity>
    ): List<PaymentEntity> {
        return payments
            .filter { p ->
                val paymentMonth = p.paymentDate.trim().take(7)
                val matchMonth = selectedMonth == "ALL" || paymentMonth == selectedMonth
                val matchProp = propertyIdFilter.isNullOrBlank() || unitsById[p.unitId]?.propertyId == propertyIdFilter
                val matchTenant = tenantIdFilter.isNullOrBlank() || p.tenantId == tenantIdFilter
                matchMonth && matchProp && matchTenant
            }
            .sortedWith(
                compareByDescending<PaymentEntity> { it.paymentDate }
                    .thenByDescending { it.createdAt }
            )
    }

    fun filterByStatus(
        scopedPayments: List<PaymentEntity>,
        statusFilter: String,
        pendingSyncIds: Set<String>
    ): List<PaymentEntity> {
        return when (statusFilter) {
            "RECEIVED" -> scopedPayments.filter { isReceivedCollection(it) }
            "PENDING_SYNC" -> scopedPayments.filter { isPendingSync(it, pendingSyncIds) }
            "REVERSED" -> scopedPayments.filter { it.paymentStatus.equals("REVERSED", ignoreCase = true) }
            else -> scopedPayments
        }
    }

    fun buildSummary(
        scopedPayments: List<PaymentEntity>,
        pendingSyncIds: Set<String>
    ): PaymentHistorySummary {
        val received = scopedPayments.filter { isReceivedCollection(it) }
        val pendingSync = scopedPayments.filter { isPendingSync(it, pendingSyncIds) }
        val reversed = scopedPayments.filter { it.paymentStatus.equals("REVERSED", ignoreCase = true) }
        return PaymentHistorySummary(
            totalReceivedPaise = received.sumOf { it.amountPaise },
            totalCount = scopedPayments.size,
            receivedCount = received.size,
            pendingSyncCount = pendingSync.size,
            reversedCount = reversed.size
        )
    }
}

/**
 * Screen 26: Redesigned Payment History
 */
@Composable
fun PaymentHistoryScreen(
    propertyIdFilter: String?,
    tenantIdFilter: String?,
    state: RentBillBookUiState,
    onBack: (() -> Unit)?,
    onOpenPaymentDetails: (String) -> Unit,
    onRecordPayment: () -> Unit
) {
    val months = remember(state.payments) { PaymentHistoryFilters.availableMonths(state.payments) }
    var selectedMonth by rememberSaveable { mutableStateOf("ALL") }
    var statusFilter by rememberSaveable { mutableStateOf("ALL") }
    var showMonthMenu by remember { mutableStateOf(false) }

    val autoSyncEnabled = state.securityPrefs.autoSyncEnabled
    val unitsById = remember(state.units) { state.units.associateBy { it.unitId } }
    val tenantsById = remember(state.tenants) { state.tenants.associateBy { it.tenantId } }
    val propsById = remember(state.properties) { state.properties.associateBy { it.propertyId } }
    val pendingSyncIds = remember(state.syncQueue, autoSyncEnabled) {
        if (autoSyncEnabled) PaymentHistoryFilters.pendingSyncPaymentIds(state.syncQueue) else emptySet()
    }
    val conflictIds = remember(state.syncQueue, autoSyncEnabled) {
        if (autoSyncEnabled) PaymentHistoryFilters.conflictPaymentIds(state.syncQueue) else emptySet()
    }
    val effectiveStatusFilter = if (!autoSyncEnabled && statusFilter == "PENDING_SYNC") "ALL" else statusFilter

    val scopedPayments = remember(
        state.payments,
        selectedMonth,
        propertyIdFilter,
        tenantIdFilter,
        unitsById
    ) {
        PaymentHistoryFilters.scopePayments(
            payments = state.payments,
            selectedMonth = selectedMonth,
            propertyIdFilter = propertyIdFilter,
            tenantIdFilter = tenantIdFilter,
            unitsById = unitsById
        )
    }

    val summary = remember(scopedPayments, pendingSyncIds) {
        PaymentHistoryFilters.buildSummary(scopedPayments, pendingSyncIds)
    }

    val filtered = remember(scopedPayments, effectiveStatusFilter, pendingSyncIds) {
        PaymentHistoryFilters.filterByStatus(scopedPayments, effectiveStatusFilter, pendingSyncIds)
    }

    val scopeSubtitle = remember(propertyIdFilter, tenantIdFilter, propsById, tenantsById) {
        val parts = listOfNotNull(
            propertyIdFilter?.let { propsById[it]?.propertyName },
            tenantIdFilter?.let { tenantsById[it]?.fullName }
        )
        if (parts.isEmpty()) null else parts.joinToString(" • ")
    }

    val backdropBrush = Brush.verticalGradient(
        colorStops = arrayOf(
            0.0f to SettingsSkyTop,
            0.22f to PropertySheetBg,
            1.0f to PropertySheetBg
        )
    )

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("screen_payment_history"),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(backdropBrush)
                .padding(innerPadding)
        ) {
            PaymentHistoryHeader(
                subtitle = scopeSubtitle ?: stringResource(R.string.payment_history_subtitle),
                onBack = onBack
            )

            when {
                state.isInitialLoading -> {
                    ShimmerListScreen(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        showHeroPlaceholder = true,
                        testTag = "shimmer_payments"
                    )
                }
                state.loadError != null -> {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        RbbErrorState(
                            message = state.loadError,
                            testTag = "error_payments"
                        )
                    }
                }
                else -> {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("payment_history_list"),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "summary_card") {
                    PaymentSummaryCard(summary = summary, showSyncStatus = autoSyncEnabled)
                }

                item(key = "month_filter") {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Surface(
                            onClick = { showMonthMenu = true },
                            shape = RoundedCornerShape(16.dp),
                            color = SurfaceWhite,
                            border = BorderStroke(1.dp, BorderSubtle.copy(alpha = 0.8f)),
                            shadowElevation = 1.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag("payment_month_selector")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CalendarMonth,
                                    contentDescription = null,
                                    tint = NavyPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = if (selectedMonth == "ALL") "All Months" else DateUtils.formatMonthLabel(selectedMonth),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = NavyPrimary,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = "Select month",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = showMonthMenu,
                            onDismissRequest = { showMonthMenu = false }
                        ) {
                            months.forEach { month ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (month == "ALL") "All Months" else DateUtils.formatMonthLabel(month),
                                            fontWeight = if (month == selectedMonth) FontWeight.Bold else FontWeight.Normal,
                                            color = if (month == selectedMonth) NavyPrimary else Color.Unspecified
                                        )
                                    },
                                    onClick = {
                                        selectedMonth = month
                                        showMonthMenu = false
                                    },
                                    modifier = Modifier.testTag("payment_month_option_$month")
                                )
                            }
                        }
                    }
                }

                item(key = "status_filters") {
                    val filterOptions = buildList {
                        add("ALL" to "All (${summary.totalCount})")
                        add("RECEIVED" to "Received (${summary.receivedCount})")
                        if (autoSyncEnabled) {
                            add("PENDING_SYNC" to "Pending Sync (${summary.pendingSyncCount})")
                        }
                        add("REVERSED" to "Reversed (${summary.reversedCount})")
                    }
                    RbbFilterChipsRow(
                        options = filterOptions,
                        selectedKey = effectiveStatusFilter,
                        onSelect = { statusFilter = it }
                    )
                }

                if (filtered.isEmpty()) {
                    item(key = "empty_state") {
                        RbbEmptyState(
                            icon = Icons.Filled.AccountBalanceWallet,
                            title = stringResource(R.string.no_payments_title),
                            subtitle = stringResource(R.string.no_payments_subtitle),
                            actionLabel = stringResource(R.string.record_payment_title),
                            onAction = onRecordPayment
                        )
                    }
                } else {
                    items(filtered, key = { it.paymentId }) { pay ->
                        val unitName = unitsById[pay.unitId]?.unitName ?: "Unit"
                        val tenantName = tenantsById[pay.tenantId]?.fullName ?: "Tenant"
                        val cardStatus = PaymentHistoryFilters.cardStatus(pay, pendingSyncIds)
                        val syncBadge = if (autoSyncEnabled) {
                            PaymentHistoryFilters.syncBadgeState(pay, pendingSyncIds, conflictIds)
                        } else {
                            PaymentSyncBadgeState.SYNCED
                        }
                        PaymentHistoryCard(
                            payment = pay,
                            unitName = unitName,
                            tenantName = tenantName,
                            statusDisplay = cardStatus,
                            syncBadgeState = syncBadge,
                            showSyncBadge = autoSyncEnabled,
                            onClick = { onOpenPaymentDetails(pay.paymentId) }
                        )
                    }
                }
            }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(PropertySheetBg)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                RbbGradientPillButton(
                    text = "+ ${stringResource(R.string.record_payment_title)}",
                    icon = Icons.Filled.AccountBalanceWallet,
                    onClick = onRecordPayment,
                    testTag = "record_payment_bottom_btn"
                )
            }
        }
    }
}

@Composable
private fun PaymentHistoryHeader(
    subtitle: String,
    onBack: (() -> Unit)?
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(
                WindowInsets.statusBars.union(
                    WindowInsets.displayCutout.only(WindowInsetsSides.Top)
                )
            )
            .padding(
                start = if (onBack != null) 4.dp else 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = 12.dp
            )
            .testTag("payment_history_header"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("top_bar_back")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = NavyPrimary
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(13.dp),
            color = IceBlueSurface,
            border = BorderStroke(1.dp, BorderSubtle),
            modifier = Modifier.size(46.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Filled.Apartment,
                    contentDescription = null,
                    tint = BrandBlue,
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        Spacer(Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.payment_history_title),
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 21.sp),
                color = NavyPrimary,
                fontWeight = FontWeight.ExtraBold,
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
    }
}

@Composable
private fun PaymentSummaryCard(
    summary: PaymentHistorySummary,
    showSyncStatus: Boolean = true
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = SurfaceWhite,
        border = BorderStroke(1.dp, BorderSubtle),
        shadowElevation = 3.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("payment_summary_card")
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
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1.08f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = SurfaceWhite,
                        border = BorderStroke(1.dp, BorderSubtle),
                        shadowElevation = 2.dp,
                        modifier = Modifier.size(52.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.AccountBalanceWallet,
                                contentDescription = null,
                                tint = BrandBlue,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Total Payments",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = MoneyFormatter.formatRupees(summary.totalReceivedPaise),
                            style = MaterialTheme.typography.headlineSmall.copy(fontSize = 23.sp),
                            color = StatusGreen,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("payment_summary_total_amount")
                        )
                    }
                }

                Spacer(Modifier.width(8.dp))

                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(58.dp)
                        .background(DividerLight)
                )

                Spacer(Modifier.width(14.dp))

                Column(
                    modifier = Modifier.weight(0.92f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.testTag("payment_summary_received")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = StatusGreen,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Received",
                                style = MaterialTheme.typography.labelLarge,
                                color = NavyPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = formatPaymentCount(summary.receivedCount),
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }

                    if (showSyncStatus) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.testTag("payment_summary_pending_sync")
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = StatusOrange,
                                modifier = Modifier.size(24.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.Sync,
                                        contentDescription = null,
                                        tint = ThemeColorMath.contrastingContentColor(StatusOrange),
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "Pending Sync",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = NavyPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = formatPaymentCount(summary.pendingSyncCount),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PaymentHistoryCard(
    payment: PaymentEntity,
    unitName: String,
    tenantName: String,
    statusDisplay: PaymentHistoryStatusDisplay,
    syncBadgeState: PaymentSyncBadgeState = PaymentSyncBadgeState.SYNCED,
    showSyncBadge: Boolean = true,
    onClick: () -> Unit
) {
    val isReversed = statusDisplay == PaymentHistoryStatusDisplay.REVERSED

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = SurfaceWhite,
        border = BorderStroke(1.dp, BorderSubtle.copy(alpha = 0.75f)),
        shadowElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("payment_card_${payment.paymentId}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(IceBlueSurface),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.MeetingRoom,
                    contentDescription = null,
                    tint = BrandBlue,
                    modifier = Modifier.size(24.dp)
                )
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = unitName,
                    style = MaterialTheme.typography.titleMedium,
                    color = NavyPrimary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = tenantName,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.CalendarMonth,
                        contentDescription = null,
                        tint = TextMuted,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = DateUtils.formatDisplayDate(payment.paymentDate),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                        maxLines = 1
                    )
                    Text(
                        text = "  •  ",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                    Icon(
                        imageVector = paymentMethodIcon(payment.paymentMethod),
                        contentDescription = null,
                        tint = BrandBlue.copy(alpha = 0.8f),
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = PaymentMethod.fromString(payment.paymentMethod).label,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(Modifier.width(8.dp))

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = MoneyFormatter.formatRupees(payment.amountPaise),
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp),
                    color = if (isReversed) StatusRed else NavyPrimary,
                    fontWeight = FontWeight.ExtraBold
                )
                Spacer(Modifier.height(6.dp))
                // Financial payment status is always shown distinctly from cloud sync status
                PaymentFinancialStatusBadge(isReversed = isReversed)
                if (showSyncBadge && !isReversed && syncBadgeState != PaymentSyncBadgeState.SYNCED) {
                    Spacer(Modifier.height(4.dp))
                    PaymentSyncStatusPill(
                        syncState = syncBadgeState,
                        modifier = Modifier.testTag("payment_sync_badge_${payment.paymentId}")
                    )
                }
            }
        }
    }
}

private data class PaymentStatusBadgeStyle(
    val bg: Color,
    val fg: Color,
    val icon: ImageVector,
    val label: String
)

@Composable
private fun PaymentFinancialStatusBadge(
    isReversed: Boolean
) {
    val style = if (isReversed) {
        PaymentStatusBadgeStyle(
            bg = SoftRedSurface,
            fg = StatusRed,
            icon = Icons.Filled.Cancel,
            label = "Reversed"
        )
    } else {
        PaymentStatusBadgeStyle(
            bg = SoftGreenSurface,
            fg = StatusGreen,
            icon = Icons.Filled.CheckCircle,
            label = "Received"
        )
    }
    PaymentPillSurface(style)
}

@Composable
private fun PaymentSyncStatusPill(
    syncState: PaymentSyncBadgeState,
    modifier: Modifier = Modifier
) {
    val style = when (syncState) {
        PaymentSyncBadgeState.SYNC_CONFLICT -> PaymentStatusBadgeStyle(
            bg = SoftRedSurface,
            fg = StatusRed,
            icon = Icons.Filled.Cancel,
            label = "Sync Conflict"
        )
        PaymentSyncBadgeState.PENDING_SYNC -> PaymentStatusBadgeStyle(
            bg = SoftOrangeSurface,
            fg = StatusOrange,
            icon = Icons.Filled.Sync,
            label = "Pending Sync"
        )
        PaymentSyncBadgeState.SYNCED -> return
    }
    PaymentPillSurface(style = style, modifier = modifier)
}

@Composable
private fun PaymentPillSurface(
    style: PaymentStatusBadgeStyle,
    modifier: Modifier = Modifier
) {
    val (bg, fg, icon, label) = style
    Surface(
        shape = RoundedCornerShape(50),
        color = bg,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(13.dp)
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

private fun paymentMethodIcon(method: String): ImageVector =
    when (PaymentMethod.fromString(method)) {
        PaymentMethod.UPI -> Icons.Filled.QrCode2
        PaymentMethod.CASH -> Icons.Filled.Payments
        PaymentMethod.BANK_TRANSFER -> Icons.Filled.AccountBalance
        PaymentMethod.CHEQUE -> Icons.Filled.Receipt
        PaymentMethod.OTHER -> Icons.Filled.AccountBalanceWallet
    }

private fun formatPaymentCount(count: Int): String =
    if (count == 1) "1 Payment" else "$count Payments"
