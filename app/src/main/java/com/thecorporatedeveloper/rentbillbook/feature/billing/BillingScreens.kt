package com.thecorporatedeveloper.rentbillbook.feature.billing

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbErrorState
import com.thecorporatedeveloper.rentbillbook.core.designsystem.ShimmerDetailScreen
import com.thecorporatedeveloper.rentbillbook.core.designsystem.ShimmerListScreen
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CurrencyRupee
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import com.thecorporatedeveloper.rentbillbook.core.paymentqr.OwnerPaymentQrHelper
import com.thecorporatedeveloper.rentbillbook.core.paymentqr.ResolvedBillPaymentQr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.thecorporatedeveloper.rentbillbook.R
import com.thecorporatedeveloper.rentbillbook.core.common.DateUtils
import com.thecorporatedeveloper.rentbillbook.core.common.LocalAppLocale
import com.thecorporatedeveloper.rentbillbook.core.common.MoneyFormatter
import com.thecorporatedeveloper.rentbillbook.core.reminder.ReminderEngine
import com.thecorporatedeveloper.rentbillbook.core.database.BillEntity
import com.thecorporatedeveloper.rentbillbook.core.database.BillLineItemEntity
import com.thecorporatedeveloper.rentbillbook.core.designsystem.BillStatusPill
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbAmountField
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbBottomFormCtaBar
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbBrandedTopBar
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbCard
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbEmptyState
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbFilterChipsRow
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbFormField
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbFormHeaderBanner
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbGradientPillButton
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbHeroBannerCard
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbKeyValueRow
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbOutlinedButton
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbPrimaryButton
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbTopBar
import androidx.compose.material.icons.automirrored.filled.Chat
import com.thecorporatedeveloper.rentbillbook.core.common.WhatsAppPdfShareResult
import com.thecorporatedeveloper.rentbillbook.core.designsystem.EntityDeleteArchiveDialog
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RentBillBookLogo
import com.thecorporatedeveloper.rentbillbook.core.designsystem.StatusPill
import com.thecorporatedeveloper.rentbillbook.core.designsystem.WhatsAppFallbackPayload
import com.thecorporatedeveloper.rentbillbook.core.designsystem.WhatsAppShareFallbackDialog
import com.thecorporatedeveloper.rentbillbook.domain.model.BulkEligibilityStatus
import com.thecorporatedeveloper.rentbillbook.domain.model.BulkGenerationSummary
import com.thecorporatedeveloper.rentbillbook.domain.model.EntityDeleteImpact
import com.thecorporatedeveloper.rentbillbook.domain.usecase.BillingEngine
import com.thecorporatedeveloper.rentbillbook.feature.electricity.SegmentTabButton
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookUiState
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookViewModel
import com.thecorporatedeveloper.rentbillbook.feature.tenants.TenantAvatar
import com.thecorporatedeveloper.rentbillbook.ui.theme.BorderSubtle
import com.thecorporatedeveloper.rentbillbook.ui.theme.BrandBlue
import com.thecorporatedeveloper.rentbillbook.ui.theme.DividerLight
import com.thecorporatedeveloper.rentbillbook.ui.theme.IceBlueSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.LightBlueCard
import com.thecorporatedeveloper.rentbillbook.ui.theme.NavyPrimary
import com.thecorporatedeveloper.rentbillbook.ui.theme.PropertySheetBg
import com.thecorporatedeveloper.rentbillbook.ui.theme.ScreenBackground
import com.thecorporatedeveloper.rentbillbook.ui.theme.SettingsSkyTop
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftGreenSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftOrangeSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftRedSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusGreen
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusOrange
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusRed
import com.thecorporatedeveloper.rentbillbook.ui.theme.SurfaceWhite
import com.thecorporatedeveloper.rentbillbook.ui.theme.TextMuted
import com.thecorporatedeveloper.rentbillbook.ui.theme.TextPrimary
import com.thecorporatedeveloper.rentbillbook.ui.theme.TextSecondary

/**
 * Screen 21: Bill List (also root of Payments bottom tab)
 */
@Composable
fun BillListScreen(
    propertyIdFilter: String?,
    tenantIdFilter: String?,
    state: RentBillBookUiState,
    onBack: (() -> Unit)?,
    onOpenBillDetails: (String) -> Unit,
    onGenerateIndividual: (String?) -> Unit,
    onGenerateBulk: (String?) -> Unit,
    onOpenPaymentHistory: () -> Unit,
    onRecordPayment: () -> Unit,
    onRecordReadingAndBill: (String?) -> Unit = onGenerateIndividual
) {
    val months = remember(state.bills) {
        val billMonths = state.bills
            .map { BillingEngine.billReportingYearMonth(it) }
            .filter { it.matches(Regex("\\d{4}-\\d{2}")) }
        val combined = (DateUtils.getRecentYearMonths(12) + billMonths)
            .distinct()
            .sortedDescending()
        listOf("ALL") + combined
    }
    var selectedMonth by rememberSaveable { mutableStateOf("ALL") }
    var selectedPropertyId by remember(propertyIdFilter) { mutableStateOf(propertyIdFilter ?: "") }
    var statusFilter by rememberSaveable { mutableStateOf("ALL") }
    var showMonthMenu by remember { mutableStateOf(false) }
    var showPropMenu by remember { mutableStateOf(false) }

    val unitsById = remember(state.units) { state.units.associateBy { it.unitId } }
    val tenantsById = remember(state.tenants) { state.tenants.associateBy { it.tenantId } }
    val propsById = remember(state.properties) { state.properties.associateBy { it.propertyId } }

    val scopedBills = remember(state.bills, selectedMonth, selectedPropertyId, tenantIdFilter) {
        state.bills
            .filter { bill ->
                val matchMonth = selectedMonth == "ALL" ||
                    BillingEngine.billReportingYearMonth(bill) == selectedMonth
                val matchProp = selectedPropertyId.isBlank() || bill.propertyId == selectedPropertyId
                val matchTenant = tenantIdFilter.isNullOrBlank() || bill.tenantId == tenantIdFilter
                matchMonth && matchProp && matchTenant
            }
            .sortedWith(
                compareByDescending<BillEntity> { BillingEngine.billReportingDate(it) }
                    .thenByDescending { it.billingPeriodEnd }
                    .thenByDescending { it.createdAt }
            )
    }

    val filtered = remember(scopedBills, statusFilter) {
        when (statusFilter) {
            "NOT_PAID" -> scopedBills.filter { it.status == "NOT_PAID" }
            "PARTIALLY_PAID" -> scopedBills.filter { it.status == "PARTIALLY_PAID" }
            "PAID" -> scopedBills.filter { it.status == "PAID" }
            else -> scopedBills
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("screen_bill_list"),
        containerColor = ScreenBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            if (onBack == null) {
                RbbBrandedTopBar(
                    actions = {
                        IconButton(
                            onClick = onOpenPaymentHistory,
                            modifier = Modifier.testTag("open_payment_history_btn")
                        ) {
                            Icon(
                                Icons.Filled.History,
                                contentDescription = "Payment history",
                                tint = NavyPrimary
                            )
                        }
                        IconButton(
                            onClick = onRecordPayment,
                            modifier = Modifier.testTag("quick_record_payment_btn")
                        ) {
                            Icon(
                                Icons.Filled.Payments,
                                contentDescription = "Record payment",
                                tint = StatusGreen
                            )
                        }
                    }
                )
            } else {
                RbbTopBar(
                    title = stringResource(R.string.bills_title),
                    subtitle = selectedPropertyId.takeIf { it.isNotBlank() }?.let { propsById[it]?.propertyName },
                    onBack = onBack,
                    actions = {
                        IconButton(onClick = onOpenPaymentHistory, modifier = Modifier.testTag("open_payment_history_btn")) {
                            Icon(Icons.Filled.History, contentDescription = "Payment history", tint = NavyPrimary)
                        }
                        IconButton(onClick = onRecordPayment, modifier = Modifier.testTag("quick_record_payment_btn")) {
                            Icon(Icons.Filled.Payments, contentDescription = "Record payment", tint = StatusGreen)
                        }
                    }
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when {
                state.isInitialLoading -> {
                    ShimmerListScreen(
                        modifier = Modifier.weight(1f),
                        showHeroPlaceholder = onBack == null,
                        testTag = "shimmer_bills"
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
                            testTag = "error_bills"
                        )
                    }
                }
                else -> {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (onBack == null) {
                    item {
                        RbbHeroBannerCard(
                            title = stringResource(R.string.banner_payments_title),
                            subtitle = stringResource(R.string.banner_payments_subtitle),
                            illustrationRes = R.drawable.ill_payments_banner,
                            illustrationContentDescription = "Bills and wallet illustration",
                            backdropColor = LightBlueCard,
                            modifier = Modifier.testTag("payments_hero_banner")
                        )
                    }
                }

                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(modifier = Modifier.weight(1f)) {
                            Surface(
                                onClick = { showMonthMenu = true },
                                shape = RoundedCornerShape(24.dp),
                                color = SurfaceWhite,
                                border = BorderStroke(1.dp, BorderSubtle),
                                shadowElevation = 1.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("payments_month_selector")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Filled.CalendarMonth,
                                        contentDescription = null,
                                        tint = NavyPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        if (selectedMonth == "ALL") stringResource(R.string.label_all_months) else DateUtils.formatMonthLabel(selectedMonth),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = NavyPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(
                                        Icons.Filled.KeyboardArrowDown,
                                        contentDescription = null,
                                        tint = TextSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            DropdownMenu(expanded = showMonthMenu, onDismissRequest = { showMonthMenu = false }) {
                                months.forEach { m ->
                                    DropdownMenuItem(
                                        text = { Text(if (m == "ALL") stringResource(R.string.label_all_months) else DateUtils.formatMonthLabel(m)) },
                                        onClick = { selectedMonth = m; showMonthMenu = false },
                                        modifier = Modifier.testTag("bill_month_option_$m")
                                    )
                                }
                            }
                        }

                        Box(modifier = Modifier.weight(1f)) {
                            Surface(
                                onClick = { showPropMenu = true },
                                shape = RoundedCornerShape(24.dp),
                                color = SurfaceWhite,
                                border = BorderStroke(1.dp, BorderSubtle),
                                shadowElevation = 1.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("payments_property_selector")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Filled.Apartment,
                                        contentDescription = null,
                                        tint = BrandBlue,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        propsById[selectedPropertyId]?.propertyName ?: stringResource(R.string.label_all_properties),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = NavyPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(
                                        Icons.Filled.KeyboardArrowDown,
                                        contentDescription = null,
                                        tint = TextSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            DropdownMenu(expanded = showPropMenu, onDismissRequest = { showPropMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.label_all_properties)) },
                                    onClick = { selectedPropertyId = ""; showPropMenu = false }
                                )
                                state.properties.forEach { p ->
                                    DropdownMenuItem(
                                        text = { Text(p.propertyName) },
                                        onClick = { selectedPropertyId = p.propertyId; showPropMenu = false }
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    RbbFilterChipsRow(
                        options = listOf(
                            "ALL" to "${stringResource(R.string.filter_all)} (${scopedBills.size})",
                            "NOT_PAID" to "${stringResource(R.string.status_not_paid)} (${scopedBills.count { it.status == "NOT_PAID" }})",
                            "PARTIALLY_PAID" to "${stringResource(R.string.status_partial)} (${scopedBills.count { it.status == "PARTIALLY_PAID" }})",
                            "PAID" to "${stringResource(R.string.status_paid)} (${scopedBills.count { it.status == "PAID" }})"
                        ),
                        selectedKey = statusFilter,
                        onSelect = { statusFilter = it }
                    )
                }

                if (filtered.isEmpty()) {
                    item {
                        RbbEmptyState(
                            icon = Icons.AutoMirrored.Filled.ReceiptLong,
                            title = stringResource(R.string.no_bills_title),
                            subtitle = stringResource(R.string.no_bills_subtitle),
                            actionLabel = stringResource(R.string.action_record_reading_and_bill),
                            onAction = { onRecordReadingAndBill(selectedPropertyId.ifBlank { null }) }
                        )
                    }
                } else {
                    items(filtered, key = { it.billId }) { bill ->
                        val unit = unitsById[bill.unitId]
                        val tenant = tenantsById[bill.tenantId]
                        val isPaid = bill.status == "PAID"
                        RbbCard(
                            onClick = { onOpenBillDetails(bill.billId) },
                            modifier = Modifier.testTag("bill_card_${bill.billId}")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (isPaid) SoftGreenSurface else IceBlueSurface),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Filled.Description,
                                        contentDescription = null,
                                        tint = if (isPaid) StatusGreen else BrandBlue,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        unit?.unitName ?: "Unit",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = NavyPrimary,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        tenant?.fullName ?: "Tenant",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        "${bill.billNumber} • ${DateUtils.formatStoredBillPeriodLabel(bill.billingPeriodStart, bill.billingPeriodEnd)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        MoneyFormatter.formatRupees(bill.totalPayablePaise),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = NavyPrimary,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    BillStatusPill(bill.status)
                                }
                            }
                        }
                    }
                }
            }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ScreenBackground)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                RbbPrimaryButton(
                    text = stringResource(R.string.action_reading_and_bill_short),
                    icon = Icons.Filled.Bolt,
                    onClick = { onRecordReadingAndBill(selectedPropertyId.ifBlank { null }) },
                    modifier = Modifier.weight(1.15f),
                    testTag = "generate_individual_bill_btn"
                )
                RbbOutlinedButton(
                    text = stringResource(R.string.action_generate_all),
                    icon = Icons.Filled.Layers,
                    onClick = { onGenerateBulk(selectedPropertyId.ifBlank { null }) },
                    modifier = Modifier.weight(0.85f),
                    testTag = "generate_bulk_bills_btn"
                )
            }
        }
    }
}

@Composable
private fun GenerateBillHeaderWithTabs(
    selectedTabIndex: Int,
    onSelectIndividual: () -> Unit,
    onSelectBulk: () -> Unit,
    onBack: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().background(SurfaceWhite)) {
        RbbFormHeaderBanner(
            title = stringResource(R.string.generate_bill_title),
            subtitle = stringResource(R.string.subtitle_generate_bill),
            illustrationRes = R.drawable.ill_qa_generate_bill,
            onBack = onBack,
            bannerTestTag = "generate_bill_hero_banner"
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(ScreenBackground)
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(SurfaceWhite)
                .padding(4.dp)
        ) {
            SegmentTabButton(
                label = "Individual Bill",
                selected = selectedTabIndex == 0,
                onClick = onSelectIndividual,
                modifier = Modifier
                    .weight(1f)
                    .testTag("tab_individual_bill")
            )
            SegmentTabButton(
                label = "All Bills",
                selected = selectedTabIndex == 1,
                onClick = onSelectBulk,
                modifier = Modifier
                    .weight(1f)
                    .testTag("tab_all_bills")
            )
        }
    }
}

/**
 * Screen 22: Generate Individual Bill
 */
@Composable
fun GenerateIndividualBillScreen(
    initialPropertyId: String?,
    initialTenancyId: String?,
    initialYearMonth: String? = null,
    state: RentBillBookUiState,
    viewModel: RentBillBookViewModel,
    onBack: () -> Unit,
    onSwitchToBulk: () -> Unit,
    onGenerated: (String) -> Unit
) {
    val selectableTenancies = remember(state.tenancies, initialPropertyId, initialTenancyId) {
        state.tenancies.filter {
            (it.tenancyStatus == "ACTIVE" || it.tenancyId == initialTenancyId) &&
                (initialPropertyId.isNullOrBlank() || it.propertyId == initialPropertyId)
        }
    }
    val propsById = remember(state.properties) { state.properties.associateBy { it.propertyId } }
    val unitsById = remember(state.units) { state.units.associateBy { it.unitId } }
    val tenantsById = remember(state.tenants) { state.tenants.associateBy { it.tenantId } }

    var selectedTenancyId by remember(initialTenancyId, selectableTenancies) {
        mutableStateOf(initialTenancyId ?: selectableTenancies.firstOrNull()?.tenancyId ?: "")
    }
    val tenancy = selectableTenancies.firstOrNull { it.tenancyId == selectedTenancyId }
    val unit = tenancy?.let { unitsById[it.unitId] }
    val tenant = tenancy?.let { tenantsById[it.tenantId] }
    val property = tenancy?.let { propsById[it.propertyId] }

    val eligiblePeriods = remember(tenancy, state.bills, state.meterReadings) {
        if (tenancy == null) emptyList()
        else BillingEngine.eligiblePeriodsForTenancy(
            tenancy = tenancy,
            bills = state.bills,
            readings = state.meterReadings
        ).asReversed()
    }

    var selectedPeriodStart by remember(selectedTenancyId, initialYearMonth, eligiblePeriods) {
        val fromReminder = initialYearMonth?.takeIf { it.isNotBlank() }?.let { ym ->
            eligiblePeriods.firstOrNull { it.yearMonth == ym }
        }
        val defaultPeriod = fromReminder
            ?: eligiblePeriods.firstOrNull { it.existingBillId == null }
            ?: eligiblePeriods.firstOrNull()
        mutableStateOf(defaultPeriod?.startDate ?: "")
    }
    val selectedPeriod = eligiblePeriods.firstOrNull { it.startDate == selectedPeriodStart }
        ?: eligiblePeriods.firstOrNull()

    var showTenancyMenu by remember { mutableStateOf(false) }
    var showPeriodMenu by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val reading = remember(tenancy, state.meterReadings, selectedPeriod?.startDate, selectedPeriod?.billingPeriodEnd) {
        if (tenancy == null || selectedPeriod == null) null
        else ReminderEngine.findReadingForBillingPeriod(
            tenancy = tenancy,
            periodStart = selectedPeriod.startDate,
            periodEnd = selectedPeriod.billingPeriodEnd,
            readings = state.meterReadings,
            onlyUnbilled = true
        )
    }
    val prevOutstanding = remember(tenancy, state.bills, state.allocations) {
        if (tenancy == null) 0L
        else BillingEngine.computeTenantOutstandingPaise(
            state.bills.filter { it.tenantId == tenancy.tenantId },
            state.allocations
        )
    }
    val rentPaise = tenancy?.monthlyRentPaise ?: 0L
    val elecPaise = reading?.electricityAmountPaise ?: 0L
    val totalPayablePaise = rentPaise + elecPaise + prevOutstanding

    Scaffold(
        containerColor = ScreenBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            GenerateBillHeaderWithTabs(
                selectedTabIndex = 0,
                onSelectIndividual = {},
                onSelectBulk = onSwitchToBulk,
                onBack = onBack
            )
        },
        bottomBar = {
            RbbBottomFormCtaBar {
                RbbPrimaryButton(
                    text = "Generate Bill",
                    icon = Icons.AutoMirrored.Filled.ReceiptLong,
                    enabled = tenancy != null && selectedPeriod != null && selectedPeriod.existingBillId == null,
                    onClick = {
                        if (tenancy == null) {
                            errorText = "Please select a tenant/unit."
                            return@RbbPrimaryButton
                        }
                        if (selectedPeriod == null) {
                            errorText = "No completed billing period is eligible yet."
                            return@RbbPrimaryButton
                        }
                        viewModel.generateIndividualBillForPeriod(
                            tenancyId = tenancy.tenancyId,
                            periodStart = selectedPeriod.startDate,
                            periodEnd = selectedPeriod.billingPeriodEnd
                        ) { res ->
                            res.onSuccess { bill ->
                                viewModel.showMessage("Bill ${bill.billNumber} generated.")
                                onGenerated(bill.billId)
                            }.onFailure { err ->
                                errorText = err.message ?: "Failed to generate bill"
                            }
                        }
                    },
                    testTag = "confirm_generate_individual_bill_btn"
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column {
                Text("Select Tenant / Unit *", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                Spacer(Modifier.height(6.dp))
                Box {
                    RbbCard(
                        containerColor = LightBlueCard,
                        onClick = { if (selectableTenancies.isNotEmpty()) showTenancyMenu = true },
                        modifier = Modifier.testTag("bill_tenancy_selector")
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TenantAvatar(
                                name = tenant?.fullName ?: "U",
                                photoPath = tenant?.profilePhotoPath,
                                size = 44
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    if (unit != null && tenant != null) "${unit.unitName} – ${tenant.fullName}" else "No eligible tenancies",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = NavyPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                if (tenancy != null) {
                                    Text(
                                        "${property?.propertyName ?: "Property"} • Move-in: ${DateUtils.formatDisplayDate(tenancy.moveInDate)}${if (tenancy.tenancyStatus == "MOVED_OUT") " • Moved Out" else ""}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = NavyPrimary)
                        }
                    }
                    DropdownMenu(expanded = showTenancyMenu, onDismissRequest = { showTenancyMenu = false }) {
                        selectableTenancies.forEach { tcy ->
                            val uName = unitsById[tcy.unitId]?.unitName ?: "Unit"
                            val tName = tenantsById[tcy.tenantId]?.fullName ?: "Tenant"
                            val pName = propsById[tcy.propertyId]?.propertyName ?: ""
                            DropdownMenuItem(
                                text = { Text("$uName – $tName ($pName)") },
                                onClick = {
                                    selectedTenancyId = tcy.tenancyId
                                    errorText = null
                                    showTenancyMenu = false
                                }
                            )
                        }
                    }
                }
            }

            Column {
                Text(stringResource(R.string.label_billing_period), style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                Spacer(Modifier.height(6.dp))
                Box {
                    RbbCard(
                        onClick = { if (eligiblePeriods.isNotEmpty()) showPeriodMenu = true },
                        modifier = Modifier.testTag("bill_period_selector")
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = IceBlueSurface,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Filled.CalendarMonth, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(20.dp))
                                }
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    selectedPeriod?.displayLabel ?: "No completed billing period yet",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (selectedPeriod != null) TextPrimary else TextSecondary,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (selectedPeriod != null) {
                                    val statusHint = when {
                                        selectedPeriod.existingBillId != null -> "Already Billed"
                                        unit?.meterApplicable != true -> "Ready (No Meter)"
                                        selectedPeriod.hasExistingReading -> "Reading Recorded"
                                        else -> "Reading Missing"
                                    }
                                    val statusTint = when {
                                        selectedPeriod.existingBillId != null -> BrandBlue
                                        unit?.meterApplicable != true || selectedPeriod.hasExistingReading -> StatusGreen
                                        else -> StatusOrange
                                    }
                                    Text(statusHint, style = MaterialTheme.typography.labelSmall, color = statusTint, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = TextMuted)
                        }
                    }
                    DropdownMenu(expanded = showPeriodMenu, onDismissRequest = { showPeriodMenu = false }) {
                        eligiblePeriods.forEach { period ->
                            val hint = when {
                                period.existingBillId != null -> "Already Billed"
                                unit?.meterApplicable != true -> "Ready"
                                period.hasExistingReading -> "Reading Recorded"
                                else -> "Reading Missing"
                            }
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(period.displayLabel, style = MaterialTheme.typography.bodyMedium)
                                        Text(hint, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                    }
                                },
                                onClick = {
                                    selectedPeriodStart = period.startDate
                                    errorText = null
                                    showPeriodMenu = false
                                }
                            )
                        }
                    }
                }
            }

            if (tenancy != null && selectedPeriod == null) {
                val firstEnd = DateUtils.anniversaryDate(tenancy.moveInDate, 1)
                RbbCard(containerColor = IceBlueSurface) {
                    Text(
                        "No completed billing period yet. Move-in date is ${DateUtils.formatDisplayDate(tenancy.moveInDate)}; the first eligible billing period completes on ${DateUtils.formatDisplayDate(firstEnd)}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NavyPrimary
                    )
                }
            }

            if (selectedPeriod?.existingBillId != null) {
                RbbCard(containerColor = SoftOrangeSurface) {
                    Text(
                        "A bill has already been generated for ${selectedPeriod.displayLabel}. Duplicate bills are prevented.",
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusOrange
                    )
                }
            }

            if (selectedPeriod != null && selectedPeriod.existingBillId == null && unit?.meterApplicable == true && reading == null) {
                RbbCard(containerColor = SoftOrangeSurface) {
                    Text(
                        "Electricity reading is missing for ${selectedPeriod.displayLabel}. Record the meter reading first before generating this bill.",
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusOrange
                    )
                }
            }

            RbbCard {
                Text("Bill Breakdown", style = MaterialTheme.typography.titleMedium, color = NavyPrimary, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                RbbKeyValueRow("Monthly Rent", MoneyFormatter.formatRupees(rentPaise))
                val elecLabel = if (reading != null) {
                    "Electricity (${reading.unitsConsumed} Units × ${MoneyFormatter.formatRupees(reading.ratePaise)})"
                } else if (unit?.meterApplicable == true) {
                    "Electricity (No reading for period)"
                } else {
                    "Electricity (Not applicable)"
                }
                RbbKeyValueRow(elecLabel, MoneyFormatter.formatRupees(elecPaise))
                RbbKeyValueRow("Previous Outstanding", MoneyFormatter.formatRupees(prevOutstanding))
                Spacer(Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SoftGreenSurface
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Total Payable", style = MaterialTheme.typography.titleMedium, color = NavyPrimary, fontWeight = FontWeight.Bold)
                        Text(
                            MoneyFormatter.formatRupees(totalPayablePaise),
                            style = MaterialTheme.typography.titleLarge,
                            color = StatusGreen,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }

            if (errorText != null) {
                Surface(shape = RoundedCornerShape(12.dp), color = SoftRedSurface, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        errorText!!,
                        color = StatusRed,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

/**
 * Screen 23: Generate All Bills (Bulk)
 */
@Composable
fun GenerateBulkBillsScreen(
    initialPropertyId: String?,
    state: RentBillBookUiState,
    viewModel: RentBillBookViewModel,
    onBack: () -> Unit,
    onSwitchToIndividual: () -> Unit,
    onDoneNavigateBills: () -> Unit
) {
    var selectedPropertyId by remember(initialPropertyId, state.properties) {
        mutableStateOf(initialPropertyId ?: state.properties.firstOrNull()?.propertyId ?: "")
    }
    var showPropMenu by remember { mutableStateOf(false) }
    var completionSummary by remember { mutableStateOf<BulkGenerationSummary?>(null) }

    val selectedProperty = state.properties.firstOrNull { it.propertyId == selectedPropertyId }
    val preview = remember(
        selectedPropertyId,
        state.units,
        state.tenants,
        state.tenancies,
        state.meterReadings,
        state.bills,
        state.allocations
    ) {
        if (selectedPropertyId.isBlank()) null
        else viewModel.buildPeriodBulkPreview(selectedPropertyId)
    }

    Scaffold(
        containerColor = ScreenBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            GenerateBillHeaderWithTabs(
                selectedTabIndex = 1,
                onSelectIndividual = onSwitchToIndividual,
                onSelectBulk = {},
                onBack = onBack
            )
        },
        bottomBar = {
            if (preview != null) {
                RbbBottomFormCtaBar {
                    RbbPrimaryButton(
                        text = "Generate ${preview.billsToGenerateCount} Bills",
                        icon = Icons.Filled.Layers,
                        enabled = preview.billsToGenerateCount > 0,
                        onClick = {
                            viewModel.generateBulkBillsForEligiblePeriods(selectedPropertyId) { summary ->
                                completionSummary = summary
                            }
                        },
                        testTag = "confirm_generate_bulk_btn"
                    )
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Box {
                    RbbCard(
                        containerColor = LightBlueCard,
                        onClick = { if (state.properties.isNotEmpty()) showPropMenu = true },
                        modifier = Modifier.testTag("bulk_property_selector")
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = SurfaceWhite,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Filled.Apartment, contentDescription = null, tint = BrandBlue)
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Property", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                Text(
                                    selectedProperty?.propertyName ?: "Select Property",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = NavyPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = NavyPrimary)
                        }
                    }
                    DropdownMenu(expanded = showPropMenu, onDismissRequest = { showPropMenu = false }) {
                        state.properties.forEach { p ->
                            DropdownMenuItem(
                                text = { Text(p.propertyName) },
                                onClick = { selectedPropertyId = p.propertyId; showPropMenu = false }
                            )
                        }
                    }
                }
            }

            item {
                RbbCard(containerColor = IceBlueSurface) {
                    Text(
                        "Move-in Anniversary Billing: Each occupied unit's eligible completed billing period is calculated individually from its tenant's move-in date.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NavyPrimary
                    )
                }
            }

            if (preview != null) {
                item {
                    RbbCard {
                        Text("Generation Summary", style = MaterialTheme.typography.titleMedium, color = NavyPrimary, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = IceBlueSurface,
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text("Total / Occupied", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                    Text(
                                        "${preview.totalUnits} / ${preview.occupiedUnits}",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = NavyPrimary,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = SoftGreenSurface,
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text("Already Billed", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                    Text(
                                        preview.alreadyGeneratedCount.toString(),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = StatusGreen,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = SoftOrangeSurface,
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text("Missing Read", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                    Text(
                                        preview.missingReadingCount.toString(),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = StatusOrange,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Surface(shape = RoundedCornerShape(10.dp), color = IceBlueSurface) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Bills to Generate", style = MaterialTheme.typography.titleSmall, color = NavyPrimary, fontWeight = FontWeight.SemiBold)
                                Text(preview.billsToGenerateCount.toString(), style = MaterialTheme.typography.titleMedium, color = BrandBlue, fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }
                }

                items(preview.items, key = { it.unit.unitId }) { row ->
                    val (pillBg, pillFg, pillText) = when (row.status) {
                        BulkEligibilityStatus.ELIGIBLE -> Triple(SoftGreenSurface, StatusGreen, "Ready")
                        BulkEligibilityStatus.ALREADY_GENERATED -> Triple(IceBlueSurface, BrandBlue, "Generated")
                        BulkEligibilityStatus.MISSING_READING -> Triple(SoftOrangeSurface, StatusOrange, "Missing Reading")
                        BulkEligibilityStatus.VACANT_OR_INELIGIBLE -> Triple(SoftRedSurface, StatusRed, "Skipped")
                    }
                    RbbCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(row.unit.unitName, style = MaterialTheme.typography.titleSmall, color = NavyPrimary, fontWeight = FontWeight.Bold)
                                Text(row.tenant?.fullName ?: row.reason, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                if (!row.periodLabel.isNullOrBlank()) {
                                    Text(
                                        "Period: ${row.periodLabel}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = BrandBlue
                                    )
                                }
                                if (row.status == BulkEligibilityStatus.ELIGIBLE) {
                                    Text(
                                        "Est. ${MoneyFormatter.formatRupees(row.estimatedTotalPaise)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = StatusGreen,
                                        fontWeight = FontWeight.Bold
                                    )
                                } else if (row.tenant != null) {
                                    Text(row.reason, style = MaterialTheme.typography.labelSmall, color = pillFg)
                                }
                            }
                            StatusPill(pillText, pillBg, pillFg)
                        }
                    }
                }
            }
        }
    }

    completionSummary?.let { summary ->
        AlertDialog(
            onDismissRequest = { completionSummary = null },
            title = { Text("Bulk Billing Summary") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Bills Created: ${summary.createdBills.size}", color = StatusGreen, fontWeight = FontWeight.Bold)
                    Text("Skipped Units: ${summary.skippedUnits.size}", color = TextSecondary)
                    if (summary.failedUnits.isNotEmpty()) {
                        Text("Failed Units: ${summary.failedUnits.size}", color = StatusRed)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    completionSummary = null
                    onDoneNavigateBills()
                }) { Text("View Bills") }
            }
        )
    }
}

/**
 * Screen 24: Redesigned Bill Details matching Reference Image 2 (Right Screen).
 * Single vertical scroll with hero header & artwork, Bill Information Card, color-coded Bill Summary,
 * Payment Details supporting multiple partial payments, Preview/PDF & Record Payment actions,
 * and real Audit History. Preserves strict financial integrity rules.
 */
@Composable
fun BillDetailsScreen(
    billId: String,
    state: RentBillBookUiState,
    viewModel: RentBillBookViewModel,
    onBack: () -> Unit,
    onOpenPdfPreview: () -> Unit,
    onRecordPayment: () -> Unit,
    onOpenPaymentDetails: (String) -> Unit,
    onDeleted: () -> Unit = onBack,
    onEditTenant: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val bill = state.bills.firstOrNull { it.billId == billId }
    val unit = bill?.let { b -> state.units.firstOrNull { it.unitId == b.unitId } }
    val tenant = bill?.let { b -> state.tenants.firstOrNull { it.tenantId == b.tenantId } }
    val billPayments = remember(state.payments, billId) {
        state.payments.filter { it.billId == billId }.sortedByDescending { it.createdAt }
    }
    val receiptsByPaymentId = remember(state.receipts, billId) {
        state.receipts.filter { it.billId == billId }.associateBy { it.paymentId }
    }
    val hasActivePayments = remember(bill, billPayments) {
        bill != null && (
            bill.totalPaidPaise > 0L ||
                billPayments.any { it.paymentStatus != "REVERSED" && it.paymentStatus != "REJECTED" }
            )
    }
    val billAudits = remember(state.auditLogs, billId) {
        state.auditLogs
            .filter { it.entityId == billId }
            .sortedByDescending { it.createdAt }
    }
    var lineItems by remember(billId) { mutableStateOf<List<BillLineItemEntity>>(emptyList()) }
    var showCorrectionDialog by remember { mutableStateOf(false) }
    var billDeleteImpact by remember { mutableStateOf<EntityDeleteImpact?>(null) }
    var whatsAppFallback by remember { mutableStateOf<WhatsAppFallbackPayload?>(null) }
    var isMutating by remember { mutableStateOf(false) }

    LaunchedEffect(billId, bill?.correctionVersion) {
        lineItems = viewModel.getLineItems(billId)
    }

    val backdropBrush = Brush.verticalGradient(
        colorStops = arrayOf(
            0.0f to SettingsSkyTop,
            0.25f to PropertySheetBg,
            1.0f to PropertySheetBg
        )
    )

    if (state.isInitialLoading && bill == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(backdropBrush)
                .testTag("screen_bill_details")
        ) {
            RbbTopBar(title = stringResource(R.string.bill_details_title), onBack = onBack)
            ShimmerDetailScreen(testTag = "shimmer_bill_details")
        }
        return
    }

    if (state.loadError != null && bill == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(backdropBrush)
                .testTag("screen_bill_details")
        ) {
            RbbTopBar(title = stringResource(R.string.bill_details_title), onBack = onBack)
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                RbbErrorState(
                    message = state.loadError,
                    onRetry = { viewModel.retryDataLoad() },
                    testTag = "error_bill_details"
                )
            }
        }
        return
    }

    if (bill == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(backdropBrush)
                .testTag("screen_bill_details")
        ) {
            RbbTopBar(title = stringResource(R.string.bill_details_title), onBack = onBack)
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.empty_bill_not_found), color = TextSecondary)
            }
        }
        return
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(backdropBrush)
            .navigationBarsPadding()
            .imePadding()
            .testTag("screen_bill_details"),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Header + Bill Illustration
        item(key = "bill_header") {
            BillDetailsHeroHeader(
                hasActivePayments = hasActivePayments,
                onBack = onBack,
                onEdit = { if (!hasActivePayments) showCorrectionDialog = true },
                onDelete = {
                    viewModel.getBillDeleteImpact(bill.billId) { impact ->
                        billDeleteImpact = impact
                    }
                },
                onShare = { viewModel.shareBillPdf(bill) }
            )
        }

        // 2. Bill Information Card
        item(key = "bill_info") {
            BillInformationCard(
                unitName = unit?.unitName ?: stringResource(R.string.label_unit),
                tenantName = tenant?.fullName ?: stringResource(R.string.label_tenant),
                bill = bill,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }

        // 3. Bill Summary Card
        item(key = "bill_summary") {
            BillSummaryCard(
                bill = bill,
                lineItems = lineItems,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }

        // 4. Financial integrity note when payments exist
        if (hasActivePayments) {
            item(key = "bill_locked_notice") {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .testTag("bill_paid_lock_notice"),
                    shape = RoundedCornerShape(14.dp),
                    color = IceBlueSurface,
                    border = BorderStroke(1.dp, BorderSubtle)
                ) {
                    Text(
                        text = stringResource(R.string.bill_paid_locked_notice),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            }
        }

        // 5. Payment Details Card
        item(key = "bill_payments") {
            BillPaymentsSectionCard(
                payments = billPayments,
                receiptsByPaymentId = receiptsByPaymentId,
                onOpenPaymentDetails = onOpenPaymentDetails,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }

        // 6. Prominent Bill Actions (Share via WhatsApp + Preview / PDF + Record Payment)
        item(key = "bill_actions") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                RbbPrimaryButton(
                    text = stringResource(R.string.action_share_via_whatsapp),
                    icon = Icons.AutoMirrored.Filled.Chat,
                    containerColor = StatusGreen,
                    onClick = {
                        viewModel.shareBillDirectWhatsApp(context, bill) { result, pdfFile, message, tId ->
                            if (result !is WhatsAppPdfShareResult.LaunchedDirect) {
                                whatsAppFallback = WhatsAppFallbackPayload(
                                    result = result,
                                    pdfFile = pdfFile,
                                    message = message,
                                    tenantId = tId,
                                    rawMobile = tenant?.mobileNumber,
                                    shareTitle = pdfFile.name
                                )
                            }
                        }
                    },
                    testTag = "bill_share_whatsapp_direct_btn"
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onOpenPdfPreview,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 50.dp)
                            .testTag("bill_preview_pdf_btn"),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.5.dp, BrandBlue),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = SurfaceWhite,
                            contentColor = NavyPrimary
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Download,
                            contentDescription = null,
                            tint = BrandBlue,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.action_preview_pdf),
                            style = MaterialTheme.typography.labelLarge,
                            color = NavyPrimary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            textAlign = TextAlign.Center,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (bill.remainingAmountPaise > 0L) {
                        RbbGradientPillButton(
                            text = stringResource(R.string.record_payment_title),
                            icon = Icons.Filled.CurrencyRupee,
                            onClick = onRecordPayment,
                            modifier = Modifier.weight(1f),
                            testTag = "bill_record_payment_btn"
                        )
                    }
                }
            }
        }

        // 7. Audit History (strictly real AuditLogEntity records)
        if (billAudits.isNotEmpty()) {
            item(key = "bill_audits") {
                BillAuditHistoryCard(
                    audits = billAudits,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
        }
    }

    if (showCorrectionDialog) {
        CorrectBillDialog(
            initialRent = MoneyFormatter.paiseToInputString(bill.rentAmountPaise),
            initialElectricity = MoneyFormatter.paiseToInputString(bill.electricityAmountPaise),
            isSaving = isMutating,
            onDismiss = { if (!isMutating) showCorrectionDialog = false },
            onSave = { newRent, newElec, reason ->
                if (isMutating) return@CorrectBillDialog
                isMutating = true
                viewModel.correctUnpaidBill(bill.billId, newRent, newElec, reason) { res ->
                    isMutating = false
                    res.onSuccess {
                        showCorrectionDialog = false
                        viewModel.showMessage(context.getString(R.string.msg_bill_updated_audit))
                    }.onFailure {
                        viewModel.showMessage(it.message ?: context.getString(R.string.msg_correction_failed))
                    }
                }
            }
        )
    }

    if (billDeleteImpact != null) {
        EntityDeleteArchiveDialog(
            entityLabel = stringResource(R.string.label_bill),
            impact = billDeleteImpact!!,
            isProcessing = isMutating,
            onConfirm = {
                if (isMutating) return@EntityDeleteArchiveDialog
                isMutating = true
                viewModel.deleteBillCascade(bill.billId) { res ->
                    isMutating = false
                    res.onSuccess {
                        billDeleteImpact = null
                        viewModel.showMessage(context.getString(R.string.msg_bill_deleted, bill.billNumber))
                        onDeleted()
                    }.onFailure { err ->
                        billDeleteImpact = null
                        viewModel.showMessage(err.message ?: context.getString(R.string.msg_bill_delete_failed))
                    }
                }
            },
            onDismiss = { if (!isMutating) billDeleteImpact = null }
        )
    }

    if (whatsAppFallback != null) {
        WhatsAppShareFallbackDialog(
            payload = whatsAppFallback!!,
            context = context,
            onEditTenant = onEditTenant,
            onDismiss = { whatsAppFallback = null }
        )
    }
}

@Composable
private fun CorrectBillDialog(
    initialRent: String,
    initialElectricity: String,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (Long, Long, String) -> Unit
) {
    val context = LocalContext.current
    var rent by remember { mutableStateOf(initialRent) }
    var elec by remember { mutableStateOf(initialElectricity) }
    var reason by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(R.string.dialog_correct_bill_title),
                color = NavyPrimary,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    stringResource(R.string.dialog_correct_bill_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                RbbAmountField(
                    stringResource(R.string.label_monthly_rent_rupees),
                    rent,
                    { rent = it; validationError = null },
                    testTag = "correct_bill_rent_input"
                )
                RbbAmountField(
                    stringResource(R.string.label_electricity_rupees),
                    elec,
                    { elec = it; validationError = null },
                    testTag = "correct_bill_elec_input"
                )
                RbbFormField(
                    label = stringResource(R.string.label_correction_reason),
                    value = reason,
                    onValueChange = { reason = it; validationError = null },
                    required = true,
                    placeholder = stringResource(R.string.placeholder_correction_reason),
                    testTag = "correct_bill_reason_input"
                )
                if (!validationError.isNullOrBlank()) {
                    Text(validationError!!, style = MaterialTheme.typography.bodySmall, color = StatusRed)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !isSaving,
                modifier = Modifier.testTag("save_bill_correction_btn"),
                onClick = {
                    val rPaise = MoneyFormatter.parseRupeesToPaise(rent)
                    val ePaise = MoneyFormatter.parseRupeesToPaise(elec.ifBlank { "0" })
                    when {
                        rPaise == null || rPaise < 0L ->
                            validationError = context.getString(R.string.error_invalid_rent_amount)
                        ePaise == null || ePaise < 0L ->
                            validationError = context.getString(R.string.error_invalid_electricity_amount)
                        reason.isBlank() ->
                            validationError = context.getString(R.string.error_correction_reason_required)
                        else -> onSave(rPaise, ePaise, reason.trim())
                    }
                }
            ) {
                Text(
                    if (isSaving) stringResource(R.string.action_saving)
                    else stringResource(R.string.action_save_correction)
                )
            }
        },
        dismissButton = {
            TextButton(enabled = !isSaving, onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

/**
 * Screen 25: Bill PDF Preview & Sharing
 * Strictly NO Due Date or Overdue line per RentBillBook product specification.
 */
@Composable
fun BillPdfPreviewScreen(
    billId: String,
    state: RentBillBookUiState,
    viewModel: RentBillBookViewModel,
    onBack: () -> Unit,
    onEditTenant: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val appLocale = LocalAppLocale.current
    val bill = state.bills.firstOrNull { it.billId == billId }
    val unit = bill?.let { b -> state.units.firstOrNull { it.unitId == b.unitId } }
    val property = bill?.let { b -> state.properties.firstOrNull { it.propertyId == b.propertyId } }
    val tenant = bill?.let { b -> state.tenants.firstOrNull { it.tenantId == b.tenantId } }
    var lineItems by remember(billId) { mutableStateOf<List<BillLineItemEntity>>(emptyList()) }
    var whatsAppFallback by remember { mutableStateOf<WhatsAppFallbackPayload?>(null) }
    var resolvedQr by remember { mutableStateOf<ResolvedBillPaymentQr?>(null) }

    LaunchedEffect(billId) {
        lineItems = viewModel.getLineItems(billId)
    }

    LaunchedEffect(
        state.landlord?.paymentOwnerName,
        state.landlord?.paymentUpiId,
        state.landlord?.paymentInstructions,
        state.landlord?.paymentQrImagePath,
        state.landlord?.paymentQrSha256
    ) {
        val nextQr = withContext(Dispatchers.IO) {
            OwnerPaymentQrHelper.resolveQrForBill(context, state.landlord, generatedSizePx = 420)
        }
        val old = resolvedQr
        resolvedQr = nextQr
        if (old != null && old.bitmap !== nextQr?.bitmap && !old.bitmap.isRecycled) {
            old.bitmap.recycle()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            resolvedQr?.bitmap?.let { bmp ->
                if (!bmp.isRecycled) bmp.recycle()
            }
            resolvedQr = null
        }
    }

    Scaffold(
        containerColor = ScreenBackground,
        topBar = {
            RbbTopBar(
                title = stringResource(R.string.bill_preview_title),
                onBack = onBack,
                actions = {
                    if (bill != null) {
                        IconButton(onClick = { viewModel.downloadBillPdf(bill) }) {
                            Icon(Icons.Filled.Download, contentDescription = stringResource(R.string.cd_save_pdf), tint = NavyPrimary)
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        if (bill == null) {
            Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.empty_bill_not_found), color = TextSecondary)
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Printable paper-style Monthly Bill sheet
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = SurfaceWhite,
                shadowElevation = 4.dp,
                border = BorderStroke(1.dp, BorderSubtle)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RentBillBookLogo(size = 40.dp)
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text("RentBillBook", style = MaterialTheme.typography.titleMedium, color = NavyPrimary, fontWeight = FontWeight.Bold)
                                Text(stringResource(R.string.app_subtitle), style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(stringResource(R.string.label_monthly_bill), style = MaterialTheme.typography.titleMedium, color = NavyPrimary, fontWeight = FontWeight.Bold)
                            Text(stringResource(R.string.label_bill_no_colon, bill.billNumber), style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            val periodDisplay = if (bill.billingPeriodStart.isNotBlank() && bill.billingPeriodEnd.isNotBlank()) {
                                DateUtils.formatStoredBillPeriodLabel(bill.billingPeriodStart, bill.billingPeriodEnd, locale = appLocale)
                            } else {
                                DateUtils.formatMonthLabel(bill.billingPeriodStart.take(7), locale = appLocale)
                            }
                            Text(periodDisplay, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    val previewFileName = remember(bill, unit, property, state.units, state.properties, state.bills) {
                        com.thecorporatedeveloper.rentbillbook.core.pdf.PdfExportService.buildBillPdfFileName(
                            bill = bill,
                            unit = unit,
                            property = property,
                            allUnits = state.units,
                            allProperties = state.properties,
                            allBills = state.bills
                        )
                    }
                    Surface(shape = RoundedCornerShape(12.dp), color = IceBlueSurface) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            RbbKeyValueRow(stringResource(R.string.label_tenant), tenant?.fullName ?: "—", boldValue = true)
                            RbbKeyValueRow(stringResource(R.string.label_unit), unit?.unitName ?: "—", boldValue = true)
                            RbbKeyValueRow(stringResource(R.string.label_property), property?.propertyName ?: "—")
                            RbbKeyValueRow(stringResource(R.string.label_bill_date), DateUtils.formatDisplayDate(bill.billDate, locale = appLocale))
                            RbbKeyValueRow(stringResource(R.string.label_pdf_file), previewFileName)
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(IceBlueSurface, RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(stringResource(R.string.label_particulars), style = MaterialTheme.typography.labelLarge, color = NavyPrimary)
                        Text(stringResource(R.string.label_amount), style = MaterialTheme.typography.labelLarge, color = NavyPrimary)
                    }
                    Spacer(Modifier.height(6.dp))
                    if (lineItems.isNotEmpty()) {
                        lineItems.forEach { li ->
                            val localizedLineLabel = when (li.itemType) {
                                "RENT" -> stringResource(R.string.label_monthly_rent)
                                "ELECTRICITY" -> localizedBillElectricityLabel(bill, lineItems)
                                "PREVIOUS_OUTSTANDING" -> stringResource(R.string.label_previous_outstanding)
                                else -> li.description
                            }
                            RbbKeyValueRow(localizedLineLabel, MoneyFormatter.formatRupees(li.amountPaise))
                            HorizontalDivider(color = DividerLight)
                        }
                    } else {
                        RbbKeyValueRow(stringResource(R.string.label_monthly_rent), MoneyFormatter.formatRupees(bill.rentAmountPaise))
                        HorizontalDivider(color = DividerLight)
                        RbbKeyValueRow(stringResource(R.string.label_electricity_charges), MoneyFormatter.formatRupees(bill.electricityAmountPaise))
                        HorizontalDivider(color = DividerLight)
                        RbbKeyValueRow(stringResource(R.string.label_previous_outstanding), MoneyFormatter.formatRupees(bill.previousOutstandingPaise))
                    }

                    Spacer(Modifier.height(10.dp))
                    Surface(shape = RoundedCornerShape(10.dp), color = SoftGreenSurface) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(stringResource(R.string.label_total_payable), style = MaterialTheme.typography.titleMedium, color = NavyPrimary, fontWeight = FontWeight.Bold)
                            Text(
                                MoneyFormatter.formatRupees(bill.totalPayablePaise),
                                style = MaterialTheme.typography.titleLarge,
                                color = StatusGreen,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    resolvedQr?.let { qr ->
                        Spacer(Modifier.height(14.dp))
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("bill_preview_scan_and_pay_card"),
                            shape = RoundedCornerShape(14.dp),
                            color = IceBlueSurface,
                            border = BorderStroke(1.dp, BorderSubtle)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = stringResource(R.string.pdf_scan_and_pay_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = NavyPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Surface(
                                        modifier = Modifier.size(104.dp),
                                        shape = RoundedCornerShape(10.dp),
                                        color = Color.White,
                                        border = BorderStroke(1.dp, BorderSubtle)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(6.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (!qr.bitmap.isRecycled) {
                                                Image(
                                                    bitmap = qr.bitmap.asImageBitmap(),
                                                    contentDescription = stringResource(R.string.payment_qr_preview_cd),
                                                    contentScale = ContentScale.Fit,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            }
                                        }
                                    }
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        qr.ownerName?.takeIf { it.isNotBlank() }?.let { owner ->
                                            Text(
                                                text = stringResource(R.string.pdf_scan_and_pay_owner, owner),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = NavyPrimary,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                        qr.upiId?.takeIf { it.isNotBlank() }?.let { upi ->
                                            Text(
                                                text = stringResource(R.string.pdf_scan_and_pay_upi, upi),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = NavyPrimary,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                        Text(
                                            text = qr.instructions?.takeIf { it.isNotBlank() }
                                                ?: stringResource(R.string.payment_qr_default_instructions),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    Text(
                        "${stringResource(R.string.label_billing_period_plain)}: ${DateUtils.formatStoredBillPeriodLabel(bill.billingPeriodStart, bill.billingPeriodEnd, locale = appLocale)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                RbbPrimaryButton(
                    text = stringResource(R.string.action_share_via_whatsapp),
                    icon = Icons.AutoMirrored.Filled.Chat,
                    containerColor = StatusGreen,
                    onClick = {
                        viewModel.shareBillDirectWhatsApp(context, bill) { result, pdfFile, message, tId ->
                            if (result !is WhatsAppPdfShareResult.LaunchedDirect) {
                                whatsAppFallback = WhatsAppFallbackPayload(
                                    result = result,
                                    pdfFile = pdfFile,
                                    message = message,
                                    tenantId = tId,
                                    rawMobile = tenant?.mobileNumber,
                                    shareTitle = pdfFile.name
                                )
                            }
                        }
                    },
                    modifier = Modifier.weight(1.25f),
                    testTag = "share_bill_whatsapp_btn"
                )
                RbbOutlinedButton(
                    text = stringResource(R.string.action_share),
                    icon = Icons.Filled.Print,
                    onClick = { viewModel.shareBillPdf(bill, preferWhatsApp = false) },
                    modifier = Modifier.weight(0.75f),
                    testTag = "share_bill_pdf_btn"
                )
            }
        }
    }

    if (whatsAppFallback != null) {
        WhatsAppShareFallbackDialog(
            payload = whatsAppFallback!!,
            context = context,
            onEditTenant = onEditTenant,
            onDismiss = { whatsAppFallback = null }
        )
    }
}
