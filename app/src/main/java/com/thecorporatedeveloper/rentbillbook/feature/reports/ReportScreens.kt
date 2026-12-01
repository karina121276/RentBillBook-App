package com.thecorporatedeveloper.rentbillbook.feature.reports

import android.graphics.Paint
import android.graphics.Typeface
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.navigationBarsPadding
import com.thecorporatedeveloper.rentbillbook.ads.AdsterraOffersSection
import com.thecorporatedeveloper.rentbillbook.ads.AdsterraPlacementIds
import com.thecorporatedeveloper.rentbillbook.ads.InMobiAdConfig
import com.thecorporatedeveloper.rentbillbook.ads.InMobiBannerAd
import com.thecorporatedeveloper.rentbillbook.ads.InMobiNativeAd
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbErrorState
import com.thecorporatedeveloper.rentbillbook.core.designsystem.ShimmerListScreen
import com.thecorporatedeveloper.rentbillbook.core.designsystem.ShimmerReportsOverview
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.HourglassBottom
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.IconButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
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
import com.thecorporatedeveloper.rentbillbook.core.database.NotificationEntity
import com.thecorporatedeveloper.rentbillbook.core.database.PropertyEntity
import com.thecorporatedeveloper.rentbillbook.core.database.TenantEntity
import com.thecorporatedeveloper.rentbillbook.core.database.UnitEntity
import com.thecorporatedeveloper.rentbillbook.core.designsystem.OccupancyPill
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbCard
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbEmptyState
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbKeyValueRow
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbMenuRow
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbOutlinedButton
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbPrimaryButton
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbSearchBar
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbTopBar
import com.thecorporatedeveloper.rentbillbook.domain.model.FinancialReportSummary
import com.thecorporatedeveloper.rentbillbook.domain.model.FinancialReportTab
import com.thecorporatedeveloper.rentbillbook.domain.model.PaymentMethod
import com.thecorporatedeveloper.rentbillbook.domain.model.YearlyMonthBucket
import com.thecorporatedeveloper.rentbillbook.domain.usecase.BillingEngine
import com.thecorporatedeveloper.rentbillbook.feature.electricity.SegmentTabButton
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookUiState
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookViewModel
import com.thecorporatedeveloper.rentbillbook.ui.theme.BorderSubtle
import com.thecorporatedeveloper.rentbillbook.ui.theme.BrandBlue
import com.thecorporatedeveloper.rentbillbook.ui.theme.DividerLight
import com.thecorporatedeveloper.rentbillbook.ui.theme.IceBlueSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.LightBlueCard
import com.thecorporatedeveloper.rentbillbook.ui.theme.NavyPrimary
import com.thecorporatedeveloper.rentbillbook.ui.theme.ScreenBackground
import com.thecorporatedeveloper.rentbillbook.ui.theme.SettingsBlueBorder
import com.thecorporatedeveloper.rentbillbook.ui.theme.SettingsSkyBottom
import com.thecorporatedeveloper.rentbillbook.ui.theme.SettingsSkyTop
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftGreenSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftOrangeSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftPurpleSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftRedSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusGreen
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusOrange
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusPurple
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusRed
import com.thecorporatedeveloper.rentbillbook.ui.theme.SurfaceElevated
import com.thecorporatedeveloper.rentbillbook.ui.theme.SurfaceWhite
import com.thecorporatedeveloper.rentbillbook.ui.theme.TextMuted
import com.thecorporatedeveloper.rentbillbook.ui.theme.TextPrimary
import com.thecorporatedeveloper.rentbillbook.ui.theme.TextSecondary
import com.thecorporatedeveloper.rentbillbook.ui.theme.ThemeColorMath
import kotlin.math.cos
import kotlin.math.sin

/**
 * Screen 32: Redesigned Reports Screen
 */
@Composable
fun ReportsOverviewScreen(
    state: RentBillBookUiState,
    viewModel: RentBillBookViewModel,
    onBack: (() -> Unit)? = null,
    @Suppress("UNUSED_PARAMETER") onOpenMonthlyReport: () -> Unit,
    @Suppress("UNUSED_PARAMETER") onOpenYearlyReport: () -> Unit,
    @Suppress("UNUSED_PARAMETER") onOpenTenantReport: () -> Unit,
    @Suppress("UNUSED_PARAMETER") onOpenUnitReport: () -> Unit,
    @Suppress("UNUSED_PARAMETER") onOpenBackupExport: () -> Unit
) {
    var selectedTab by remember { mutableStateOf(FinancialReportTab.MONTHLY) }
    var selectedMonth by remember { mutableStateOf(DateUtils.currentYearMonth()) }
    var selectedYear by remember { mutableIntStateOf(DateUtils.currentYear()) }
    var selectedTenantId by remember { mutableStateOf<String?>(null) }
    var selectedUnitId by remember { mutableStateOf<String?>(null) }

    var showMonthPicker by remember { mutableStateOf(false) }
    var showYearPicker by remember { mutableStateOf(false) }
    var showTenantPicker by remember { mutableStateOf(false) }
    var showUnitPicker by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }

    val sortedTenants = remember(state.tenants) {
        state.tenants.sortedBy { it.fullName.lowercase() }
    }
    val propsById = remember(state.properties) {
        state.properties.associateBy { it.propertyId }
    }
    val sortedUnits = remember(state.units, propsById) {
        state.units.sortedWith(
            compareBy<UnitEntity> { propsById[it.propertyId]?.propertyName.orEmpty().lowercase() }
                .thenBy { it.unitName.lowercase() }
        )
    }

    val effectiveTenantId = remember(selectedTenantId, sortedTenants) {
        when {
            sortedTenants.isEmpty() -> null
            selectedTenantId != null && sortedTenants.any { it.tenantId == selectedTenantId } -> selectedTenantId
            else -> sortedTenants.first().tenantId
        }
    }
    val effectiveUnitId = remember(selectedUnitId, sortedUnits) {
        when {
            sortedUnits.isEmpty() -> null
            selectedUnitId != null && sortedUnits.any { it.unitId == selectedUnitId } -> selectedUnitId
            else -> sortedUnits.first().unitId
        }
    }

    val selectedTenant = remember(effectiveTenantId, sortedTenants) {
        sortedTenants.firstOrNull { it.tenantId == effectiveTenantId }
    }
    val selectedUnit = remember(effectiveUnitId, sortedUnits) {
        sortedUnits.firstOrNull { it.unitId == effectiveUnitId }
    }

    val summary = remember(
        selectedTab,
        selectedMonth,
        selectedYear,
        effectiveTenantId,
        effectiveUnitId,
        state.bills,
        state.payments,
        state.allocations,
        state.tenants,
        state.tenancies,
        state.units,
        state.properties
    ) {
        when (selectedTab) {
            FinancialReportTab.MONTHLY -> viewModel.monthlyFinancialSummary(selectedMonth)
            FinancialReportTab.YEARLY -> viewModel.yearlyFinancialSummary(selectedYear)
            FinancialReportTab.TENANT_WISE -> viewModel.tenantFinancialSummary(effectiveTenantId)
            FinancialReportTab.UNIT_WISE -> viewModel.unitFinancialSummary(effectiveUnitId)
        }
    }

    val scrollState = rememberScrollState()

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            IceBlueSurface,
                            ScreenBackground,
                            ScreenBackground
                        )
                    )
                )
                .verticalScroll(scrollState)
                .testTag("screen_reports")
        ) {
        ReportsHeaderBanner(
            onBack = onBack,
            onExportClick = { showExportDialog = true }
        )

        if (state.isInitialLoading) {
            ShimmerReportsOverview()
        } else if (state.loadError != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                RbbErrorState(
                    message = state.loadError,
                    onRetry = { viewModel.retryDataLoad() },
                    testTag = "error_reports"
                )
            }
        } else {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Spacer(Modifier.height(2.dp))

            // 4 Selectable Report Type Tabs
            ReportTypeTabsRow(
                selectedTab = selectedTab,
                onSelectTab = { selectedTab = it }
            )

            // Period / Subject Selector Row
            when (selectedTab) {
                FinancialReportTab.MONTHLY -> {
                    SelectorPillRow(
                        label = DateUtils.formatFullMonthLabel(selectedMonth),
                        leadingIcon = Icons.Filled.CalendarMonth,
                        prevTag = "reports_prev_month_btn",
                        centerTag = "reports_month_selector",
                        nextTag = "reports_next_month_btn",
                        prevContentDesc = "Previous Month",
                        nextContentDesc = "Next Month",
                        onPrev = { selectedMonth = DateUtils.shiftYearMonth(selectedMonth, -1) },
                        onSelectCenter = { showMonthPicker = true },
                        onNext = { selectedMonth = DateUtils.shiftYearMonth(selectedMonth, 1) }
                    )
                }
                FinancialReportTab.YEARLY -> {
                    SelectorPillRow(
                        label = selectedYear.toString(),
                        leadingIcon = Icons.Filled.CalendarMonth,
                        prevTag = "reports_prev_year_btn",
                        centerTag = "reports_year_selector",
                        nextTag = "reports_next_year_btn",
                        prevContentDesc = "Previous Year",
                        nextContentDesc = "Next Year",
                        onPrev = { selectedYear = (selectedYear - 1).coerceAtLeast(2000) },
                        onSelectCenter = { showYearPicker = true },
                        onNext = { selectedYear = (selectedYear + 1).coerceAtMost(2100) }
                    )
                }
                FinancialReportTab.TENANT_WISE -> {
                    val activeUnitName = selectedTenant?.let { tenant ->
                        state.tenancies.firstOrNull { it.tenantId == tenant.tenantId && it.tenancyStatus == "ACTIVE" }
                            ?.let { tcy -> state.units.firstOrNull { it.unitId == tcy.unitId }?.unitName }
                    }
                    val tenantDisplay = selectedTenant?.let { tenant ->
                        if (!activeUnitName.isNullOrBlank()) "${tenant.fullName} • $activeUnitName" else tenant.fullName
                    } ?: "No Tenants Found"
                    SelectorPillRow(
                        label = tenantDisplay,
                        leadingIcon = Icons.Filled.Person,
                        prevTag = "reports_prev_tenant_btn",
                        centerTag = "reports_tenant_selector",
                        nextTag = "reports_next_tenant_btn",
                        prevContentDesc = "Previous Tenant",
                        nextContentDesc = "Next Tenant",
                        arrowsEnabled = sortedTenants.size > 1,
                        centerEnabled = sortedTenants.isNotEmpty(),
                        onPrev = {
                            if (sortedTenants.isNotEmpty()) {
                                val idx = sortedTenants.indexOfFirst { it.tenantId == effectiveTenantId }.coerceAtLeast(0)
                                val prevIdx = if (idx == 0) sortedTenants.lastIndex else idx - 1
                                selectedTenantId = sortedTenants[prevIdx].tenantId
                            }
                        },
                        onSelectCenter = { showTenantPicker = true },
                        onNext = {
                            if (sortedTenants.isNotEmpty()) {
                                val idx = sortedTenants.indexOfFirst { it.tenantId == effectiveTenantId }.coerceAtLeast(0)
                                val nextIdx = (idx + 1) % sortedTenants.size
                                selectedTenantId = sortedTenants[nextIdx].tenantId
                            }
                        }
                    )
                }
                FinancialReportTab.UNIT_WISE -> {
                    val unitDisplay = selectedUnit?.let { unit ->
                        val propName = propsById[unit.propertyId]?.propertyName
                        if (!propName.isNullOrBlank()) "${unit.unitName} • $propName" else unit.unitName
                    } ?: "No Units Found"
                    SelectorPillRow(
                        label = unitDisplay,
                        leadingIcon = Icons.Filled.MeetingRoom,
                        prevTag = "reports_prev_unit_btn",
                        centerTag = "reports_unit_selector",
                        nextTag = "reports_next_unit_btn",
                        prevContentDesc = "Previous Unit",
                        nextContentDesc = "Next Unit",
                        arrowsEnabled = sortedUnits.size > 1,
                        centerEnabled = sortedUnits.isNotEmpty(),
                        onPrev = {
                            if (sortedUnits.isNotEmpty()) {
                                val idx = sortedUnits.indexOfFirst { it.unitId == effectiveUnitId }.coerceAtLeast(0)
                                val prevIdx = if (idx == 0) sortedUnits.lastIndex else idx - 1
                                selectedUnitId = sortedUnits[prevIdx].unitId
                            }
                        },
                        onSelectCenter = { showUnitPicker = true },
                        onNext = {
                            if (sortedUnits.isNotEmpty()) {
                                val idx = sortedUnits.indexOfFirst { it.unitId == effectiveUnitId }.coerceAtLeast(0)
                                val nextIdx = (idx + 1) % sortedUnits.size
                                selectedUnitId = sortedUnits[nextIdx].unitId
                            }
                        }
                    )
                }
            }

            // Exactly 3 Financial Summary Cards: Total Collection, Total Billed, Total Pending
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FinancialMetricCard(
                    title = stringResource(R.string.label_total_collection),
                    amount = MoneyFormatter.formatRupees(summary.totalCollectionPaise),
                    icon = Icons.Filled.AccountBalanceWallet,
                    cardBg = SoftGreenSurface,
                    borderColor = StatusGreen.copy(alpha = 0.28f),
                    iconBg = StatusGreen.copy(alpha = 0.16f),
                    accentColor = StatusGreen,
                    testTag = "report_card_total_collection",
                    modifier = Modifier.weight(1f)
                )
                FinancialMetricCard(
                    title = stringResource(R.string.label_total_billed),
                    amount = MoneyFormatter.formatRupees(summary.totalBilledPaise),
                    icon = Icons.Filled.Description,
                    cardBg = IceBlueSurface,
                    borderColor = BrandBlue.copy(alpha = 0.25f),
                    iconBg = BrandBlue.copy(alpha = 0.14f),
                    accentColor = BrandBlue,
                    testTag = "report_card_total_billed",
                    modifier = Modifier.weight(1f)
                )
                FinancialMetricCard(
                    title = stringResource(R.string.label_total_pending),
                    amount = MoneyFormatter.formatRupees(summary.totalPendingPaise),
                    icon = Icons.Filled.HourglassBottom,
                    cardBg = SoftRedSurface,
                    borderColor = StatusRed.copy(alpha = 0.28f),
                    iconBg = StatusRed.copy(alpha = 0.16f),
                    accentColor = StatusRed,
                    testTag = "report_card_total_pending",
                    modifier = Modifier.weight(1f)
                )
            }

            // Collection vs Pending Donut Chart Card
            CollectionDonutChartCard(summary = summary)

            // Prominent Export Report (PDF) Button
            RbbPrimaryButton(
                text = stringResource(R.string.action_export_report_pdf),
                icon = Icons.Filled.FileDownload,
                onClick = { showExportDialog = true },
                testTag = "export_report_pdf_btn"
            )

            InMobiNativeAd(
                placementId = InMobiAdConfig.NATIVE_PLACEMENT_ID,
                screenTag = "reports"
            )

            AdsterraOffersSection(placementId = AdsterraPlacementIds.REPORTS_OFFERS)

            Spacer(Modifier.height(16.dp))
        }
        }
    }

    if (showMonthPicker) {
        MonthYearPickerDialog(
            currentYearMonth = selectedMonth,
            onSelectYearMonth = { ym ->
                selectedMonth = ym
                showMonthPicker = false
            },
            onDismiss = { showMonthPicker = false }
        )
    }

    if (showYearPicker) {
        val availableYears = remember(selectedYear, state.bills, state.payments) {
            val dataYears = (state.bills.mapNotNull { BillingEngine.billReportingYear(it) } +
                state.payments.mapNotNull { it.paymentDate.take(4).toIntOrNull() })
            val baseYear = DateUtils.currentYear()
            (dataYears + ((baseYear - 4)..(baseYear + 1)).toList() + selectedYear)
                .distinct()
                .sortedDescending()
        }
        YearPickerDialog(
            years = availableYears,
            selectedYear = selectedYear,
            onSelectYear = { yr ->
                selectedYear = yr
                showYearPicker = false
            },
            onDismiss = { showYearPicker = false }
        )
    }

    if (showTenantPicker) {
        TenantSearchPickerDialog(
            tenants = sortedTenants,
            selectedTenantId = effectiveTenantId,
            state = state,
            onSelectTenant = { tenantId ->
                selectedTenantId = tenantId
                showTenantPicker = false
            },
            onDismiss = { showTenantPicker = false }
        )
    }

    if (showUnitPicker) {
        UnitSearchPickerDialog(
            units = sortedUnits,
            propsById = propsById,
            selectedUnitId = effectiveUnitId,
            onSelectUnit = { unitId ->
                selectedUnitId = unitId
                showUnitPicker = false
            },
            onDismiss = { showUnitPicker = false }
        )
    }

    if (showExportDialog) {
        ExportReportPdfDialog(
            summary = summary,
            onSharePdf = {
                showExportDialog = false
                viewModel.exportFinancialReportPdf(summary, saveToDownloads = false)
            },
            onSaveToDownloads = {
                showExportDialog = false
                viewModel.exportFinancialReportPdf(summary, saveToDownloads = true)
            },
            onDismiss = { showExportDialog = false }
        )
    }
    }
}

@Composable
private fun ReportsHeaderBanner(
    onBack: (() -> Unit)? = null,
    onExportClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        SurfaceElevated,
                        IceBlueSurface
                    )
                )
            )
            .statusBarsPadding()
            .displayCutoutPadding()
            .heightIn(min = 128.dp)
    ) {
        Image(
            painter = painterResource(id = R.drawable.ill_reports_banner),
            contentDescription = stringResource(R.string.reports_title),
            contentScale = ContentScale.Fit,
            alignment = Alignment.BottomEnd,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .fillMaxWidth(0.58f)
                .height(114.dp)
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithContent {
                    drawContent()
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(Color.Transparent, Color.Black, Color.Black),
                            startX = 0f,
                            endX = size.width * 0.28f
                        ),
                        blendMode = BlendMode.DstIn
                    )
                }
        )

        Column(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxWidth(0.68f)
                .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onBack != null) {
                    Surface(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("reports_back_btn"),
                        shape = CircleShape,
                        color = SurfaceWhite,
                        shadowElevation = 2.dp,
                        border = BorderStroke(1.dp, BorderSubtle)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = NavyPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                }
                Text(
                    text = stringResource(R.string.reports_title),
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontSize = 27.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.5).sp
                    ),
                    color = NavyPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.reports_subtitle),
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 13.5.sp,
                    lineHeight = 18.sp
                ),
                color = TextPrimary.copy(alpha = 0.78f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        Surface(
            onClick = onExportClick,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 12.dp, end = 16.dp)
                .size(48.dp)
                .testTag("reports_top_export_btn"),
            shape = CircleShape,
            color = SurfaceWhite,
            shadowElevation = 3.dp,
            border = BorderStroke(1.dp, BorderSubtle)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Filled.FileDownload,
                    contentDescription = stringResource(R.string.action_export_report_pdf),
                    tint = NavyPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun ReportTypeTabsRow(
    selectedTab: FinancialReportTab,
    onSelectTab: (FinancialReportTab) -> Unit
) {
    val tabSpecs = listOf(
        Triple(FinancialReportTab.MONTHLY, stringResource(R.string.tab_report_monthly), Icons.Filled.CalendarMonth to "report_tab_monthly"),
        Triple(FinancialReportTab.YEARLY, stringResource(R.string.tab_report_yearly), Icons.Filled.BarChart to "report_tab_yearly"),
        Triple(FinancialReportTab.TENANT_WISE, stringResource(R.string.tab_report_tenant_wise), Icons.Filled.People to "report_tab_tenant"),
        Triple(FinancialReportTab.UNIT_WISE, stringResource(R.string.tab_report_unit_wise), Icons.Filled.Home to "report_tab_unit")
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        tabSpecs.forEach { (tab, label, iconAndTag) ->
            val selected = selectedTab == tab
            val (icon, tag) = iconAndTag
            val selectedBg = MaterialTheme.colorScheme.primary
            val selectedFg = MaterialTheme.colorScheme.onPrimary
            Surface(
                onClick = { onSelectTab(tab) },
                modifier = Modifier
                    .heightIn(min = 42.dp)
                    .testTag(tag),
                shape = RoundedCornerShape(14.dp),
                color = if (selected) selectedBg else SurfaceWhite,
                shadowElevation = if (selected) 2.dp else 1.dp,
                border = BorderStroke(1.dp, if (selected) selectedBg else BorderSubtle)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (selected) selectedFg else NavyPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                        color = if (selected) selectedFg else TextPrimary,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
private fun SelectorPillRow(
    label: String,
    leadingIcon: ImageVector,
    prevTag: String,
    centerTag: String,
    nextTag: String,
    prevContentDesc: String,
    nextContentDesc: String,
    onPrev: () -> Unit,
    onSelectCenter: () -> Unit,
    onNext: () -> Unit,
    arrowsEnabled: Boolean = true,
    centerEnabled: Boolean = true
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            onClick = onPrev,
            enabled = arrowsEnabled,
            modifier = Modifier
                .size(48.dp)
                .testTag(prevTag),
            shape = CircleShape,
            color = SurfaceWhite,
            shadowElevation = 1.dp,
            border = BorderStroke(1.dp, BorderSubtle)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = prevContentDesc,
                    tint = if (arrowsEnabled) NavyPrimary else TextMuted,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        Surface(
            onClick = onSelectCenter,
            enabled = centerEnabled,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag(centerTag),
            shape = RoundedCornerShape(24.dp),
            color = SurfaceWhite,
            shadowElevation = 1.dp,
            border = BorderStroke(1.dp, BorderSubtle)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = NavyPrimary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.5.sp),
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowDown,
                    contentDescription = null,
                    tint = TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Surface(
            onClick = onNext,
            enabled = arrowsEnabled,
            modifier = Modifier
                .size(48.dp)
                .testTag(nextTag),
            shape = CircleShape,
            color = SurfaceWhite,
            shadowElevation = 1.dp,
            border = BorderStroke(1.dp, BorderSubtle)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = nextContentDesc,
                    tint = if (arrowsEnabled) NavyPrimary else TextMuted,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun FinancialMetricCard(
    title: String,
    amount: String,
    icon: ImageVector,
    cardBg: Color,
    borderColor: Color,
    iconBg: Color,
    accentColor: Color,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val amountSize = when {
        amount.length >= 11 -> 13.sp
        amount.length >= 9 -> 15.sp
        amount.length >= 7 -> 17.sp
        else -> 19.sp
    }
    Surface(
        modifier = modifier
            .semantics(mergeDescendants = true) {}
            .testTag(testTag),
        shape = RoundedCornerShape(18.dp),
        color = cardBg,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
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
                    tint = accentColor,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.5.sp),
                fontWeight = FontWeight.SemiBold,
                color = NavyPrimary,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = amount,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = amountSize,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.3).sp
                ),
                color = accentColor,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CollectionDonutChartCard(
    summary: FinancialReportSummary
) {
    val collectedStr = MoneyFormatter.formatRupees(summary.totalCollectionPaise)
    val billedStr = MoneyFormatter.formatRupees(summary.totalBilledPaise)
    val pendingStr = MoneyFormatter.formatRupees(summary.totalPendingPaise)
    val collectedPctStr = DateUtils.formatPercent(summary.collectedPercent)
    val pendingPctStr = DateUtils.formatPercent(summary.pendingPercent)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("report_donut_chart_card"),
        shape = RoundedCornerShape(18.dp),
        color = SurfaceWhite,
        border = BorderStroke(1.dp, BorderSubtle.copy(alpha = 0.8f)),
        shadowElevation = 2.dp
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            val isCompactVertical = maxWidth < 290.dp
            val donutSize = if (maxWidth < 340.dp) 120.dp else 138.dp

            if (isCompactVertical) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    DonutRingGraphic(
                        summary = summary,
                        collectedStr = collectedStr,
                        billedStr = billedStr,
                        collectedPctStr = collectedPctStr,
                        modifier = Modifier.size(donutSize)
                    )
                    DonutLegendBox(
                        collectedStr = collectedStr,
                        collectedPctStr = collectedPctStr,
                        pendingStr = pendingStr,
                        pendingPctStr = pendingPctStr,
                        horizontalRowLayout = false,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            } else {
                val wideLegend = maxWidth >= 430.dp
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    DonutRingGraphic(
                        summary = summary,
                        collectedStr = collectedStr,
                        billedStr = billedStr,
                        collectedPctStr = collectedPctStr,
                        modifier = Modifier.size(donutSize)
                    )
                    DonutLegendBox(
                        collectedStr = collectedStr,
                        collectedPctStr = collectedPctStr,
                        pendingStr = pendingStr,
                        pendingPctStr = pendingPctStr,
                        horizontalRowLayout = wideLegend,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun DonutRingGraphic(
    summary: FinancialReportSummary,
    collectedStr: String,
    billedStr: String,
    collectedPctStr: String,
    modifier: Modifier = Modifier
) {
    val sweepAngle = remember(summary.totalCollectionPaise, summary.totalBilledPaise, summary.totalPendingPaise) {
        when {
            summary.totalBilledPaise <= 0L && summary.totalCollectionPaise <= 0L -> 0f
            summary.totalPendingPaise == 0L && summary.totalCollectionPaise > 0L -> 360f
            else -> {
                val denom = maxOf(
                    summary.totalCollectionPaise + summary.totalPendingPaise,
                    summary.totalBilledPaise,
                    1L
                )
                ((summary.totalCollectionPaise.toDouble() / denom.toDouble()) * 360.0)
                    .toFloat()
                    .coerceIn(0f, 360f)
            }
        }
    }

    val donutCollectedColor = MaterialTheme.colorScheme.secondary
    val donutPendingTrack = DividerLight
    val donutSliceInk = ThemeColorMath.contrastingContentColor(donutCollectedColor).toArgb()

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = size.minDimension * 0.19f
            val inset = strokePx / 2f
            val arcSize = Size(size.width - strokePx, size.height - strokePx)
            val topLeft = Offset(inset, inset)

            drawArc(
                color = donutPendingTrack,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx)
            )
            if (sweepAngle > 0f) {
                drawArc(
                    color = donutCollectedColor,
                    startAngle = -90f,
                    sweepAngle = sweepAngle,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Butt)
                )
            }

            if (sweepAngle >= 42f && summary.collectedPercent > 0.0) {
                val midAngleRad = Math.toRadians((-90f + sweepAngle / 2f).toDouble())
                val ringRadius = (size.minDimension - strokePx) / 2f
                val tx = center.x + (ringRadius * cos(midAngleRad)).toFloat()
                val ty = center.y + (ringRadius * sin(midAngleRad)).toFloat()
                val labelPaint = Paint().apply {
                    color = donutSliceInk
                    textAlign = Paint.Align.CENTER
                    textSize = (strokePx * 0.42f).coerceIn(20f, 32f)
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    isAntiAlias = true
                }
                val fm = labelPaint.fontMetrics
                val baselineOffset = -(fm.ascent + fm.descent) / 2f
                drawContext.canvas.nativeCanvas.drawText(
                    collectedPctStr,
                    tx,
                    ty + baselineOffset,
                    labelPaint
                )
            }
        }

        Column(
            modifier = Modifier.padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val centerAmountSize = if (collectedStr.length >= 9) 13.sp else 16.sp
            Text(
                text = collectedStr,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = centerAmountSize,
                    fontWeight = FontWeight.ExtraBold
                ),
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "Collected\nof $billedStr",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.5.sp,
                    lineHeight = 13.sp
                ),
                color = TextSecondary,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DonutLegendBox(
    collectedStr: String,
    collectedPctStr: String,
    pendingStr: String,
    pendingPctStr: String,
    horizontalRowLayout: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = SurfaceElevated,
        border = BorderStroke(1.dp, BorderSubtle)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            DonutLegendItem(
                dotColor = MaterialTheme.colorScheme.secondary,
                label = stringResource(R.string.label_collected_amount),
                amountWithPct = "$collectedStr ($collectedPctStr)",
                horizontalRowLayout = horizontalRowLayout,
                testTag = "donut_collected_legend"
            )
            HorizontalDivider(color = DividerLight, thickness = 1.dp)
            DonutLegendItem(
                dotColor = BorderSubtle,
                label = stringResource(R.string.label_pending_amount),
                amountWithPct = "$pendingStr ($pendingPctStr)",
                horizontalRowLayout = horizontalRowLayout,
                testTag = "donut_pending_legend"
            )
        }
    }
}

@Composable
private fun DonutLegendItem(
    dotColor: Color,
    label: String,
    amountWithPct: String,
    horizontalRowLayout: Boolean,
    testTag: String
) {
    if (horizontalRowLayout) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) {}
                .testTag(testTag),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(11.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(dotColor)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                    fontWeight = FontWeight.Medium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = amountWithPct,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.5.sp),
                fontWeight = FontWeight.Bold,
                color = TextPrimary,
                maxLines = 1
            )
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) {}
                .testTag(testTag),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(dotColor)
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    fontWeight = FontWeight.Medium,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = amountWithPct,
                style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.5.sp),
                fontWeight = FontWeight.Bold,
                color = TextPrimary,
                modifier = Modifier.padding(start = 17.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MonthYearPickerDialog(
    currentYearMonth: String,
    onSelectYearMonth: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val parsedYear = currentYearMonth.take(4).toIntOrNull() ?: DateUtils.currentYear()
    val parsedMonth = currentYearMonth.drop(5).take(2).toIntOrNull()?.coerceIn(1, 12) ?: 1
    var pickerYear by remember(currentYearMonth) { mutableIntStateOf(parsedYear) }
    val monthNames = remember {
        listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("reports_month_picker_dialog"),
        title = {
            Text("Select Month & Year", color = NavyPrimary, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Surface(
                        onClick = { pickerYear = (pickerYear - 1).coerceAtLeast(2000) },
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("reports_picker_prev_year_btn"),
                        shape = CircleShape,
                        color = IceBlueSurface
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous Year", tint = NavyPrimary)
                        }
                    }
                    Text(
                        text = pickerYear.toString(),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = NavyPrimary
                    )
                    Surface(
                        onClick = { pickerYear = (pickerYear + 1).coerceAtMost(2100) },
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("reports_picker_next_year_btn"),
                        shape = CircleShape,
                        color = IceBlueSurface
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next Year", tint = NavyPrimary)
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (row in 0 until 4) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            for (col in 0 until 3) {
                                val mNum = row * 3 + col + 1
                                val isSelected = pickerYear == parsedYear && mNum == parsedMonth
                                Surface(
                                    onClick = { onSelectYearMonth(DateUtils.yearMonthOf(pickerYear, mNum)) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 44.dp)
                                        .testTag("reports_month_option_$mNum"),
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isSelected) NavyPrimary else ScreenBackground,
                                    border = BorderStroke(1.dp, if (isSelected) NavyPrimary else BorderSubtle)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = monthNames[mNum - 1],
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isSelected) Color.White else TextPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSelectYearMonth(DateUtils.currentYearMonth()) }) {
                Text("This Month", color = BrandBlue, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun YearPickerDialog(
    years: List<Int>,
    selectedYear: Int,
    onSelectYear: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("reports_year_picker_dialog"),
        title = {
            Text("Select Year", color = NavyPrimary, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 260.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                years.forEach { yr ->
                    val isSelected = yr == selectedYear
                    Surface(
                        onClick = { onSelectYear(yr) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reports_year_option_$yr"),
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) NavyPrimary else ScreenBackground,
                        border = BorderStroke(1.dp, if (isSelected) NavyPrimary else BorderSubtle)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = yr.toString(),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) Color.White else TextPrimary
                            )
                            if (isSelected) {
                                Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun TenantSearchPickerDialog(
    tenants: List<TenantEntity>,
    selectedTenantId: String?,
    state: RentBillBookUiState,
    onSelectTenant: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val unitsById = remember(state.units) { state.units.associateBy { it.unitId } }
    val propsById = remember(state.properties) { state.properties.associateBy { it.propertyId } }

    val filtered = remember(tenants, query, state.tenancies, unitsById, propsById) {
        val q = query.trim()
        if (q.isEmpty()) tenants else tenants.filter { t ->
            val activeTcy = state.tenancies.firstOrNull { it.tenantId == t.tenantId && it.tenancyStatus == "ACTIVE" }
            val unit = activeTcy?.let { unitsById[it.unitId] }
            val prop = unit?.let { propsById[it.propertyId] }
            t.fullName.contains(q, ignoreCase = true) ||
                t.mobileNumber.contains(q, ignoreCase = true) ||
                (unit?.unitName?.contains(q, ignoreCase = true) == true) ||
                (prop?.propertyName?.contains(q, ignoreCase = true) == true)
        }
    }

    BackHandler(onBack = onDismiss)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .padding(horizontal = 20.dp, vertical = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .testTag("reports_tenant_picker_dialog"),
            shape = RoundedCornerShape(24.dp),
            color = SurfaceWhite,
            shadowElevation = 10.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Select Tenant",
                    style = MaterialTheme.typography.titleLarge,
                    color = NavyPrimary,
                    fontWeight = FontWeight.Bold
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reports_entity_search_input"),
                    placeholder = { Text("Search tenant or mobile...", color = TextMuted) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = TextSecondary) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = SurfaceWhite,
                        unfocusedContainerColor = SurfaceWhite,
                        focusedBorderColor = NavyPrimary,
                        unfocusedBorderColor = BorderSubtle
                    )
                )

                if (filtered.isEmpty()) {
                    Text(
                        text = "No matching tenants found.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        filtered.forEach { tenant ->
                            val activeTcy = state.tenancies.firstOrNull { it.tenantId == tenant.tenantId && it.tenancyStatus == "ACTIVE" }
                            val unit = activeTcy?.let { unitsById[it.unitId] }
                            val prop = unit?.let { propsById[it.propertyId] }
                            val sub = listOfNotNull(tenant.mobileNumber.takeIf { it.isNotBlank() }, unit?.unitName, prop?.propertyName)
                                .joinToString(" • ")
                            val selected = tenant.tenantId == selectedTenantId
                            Surface(
                                onClick = { onSelectTenant(tenant.tenantId) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("reports_tenant_option_${tenant.tenantId}"),
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) IceBlueSurface else ScreenBackground,
                                border = BorderStroke(1.dp, if (selected) BrandBlue else BorderSubtle)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = tenant.fullName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = NavyPrimary
                                        )
                                        if (sub.isNotBlank()) {
                                            Text(
                                                text = sub,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = TextSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    if (selected) {
                                        Icon(Icons.Filled.Check, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) { Text("Close") }
                }
            }
        }
    }
}

@Composable
private fun UnitSearchPickerDialog(
    units: List<UnitEntity>,
    propsById: Map<String, PropertyEntity>,
    selectedUnitId: String?,
    onSelectUnit: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(units, query, propsById) {
        val q = query.trim()
        if (q.isEmpty()) units else units.filter { u ->
            val propName = propsById[u.propertyId]?.propertyName.orEmpty()
            u.unitName.contains(q, ignoreCase = true) ||
                propName.contains(q, ignoreCase = true) ||
                u.unitType.contains(q, ignoreCase = true)
        }
    }

    BackHandler(onBack = onDismiss)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .padding(horizontal = 20.dp, vertical = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .testTag("reports_unit_picker_dialog"),
            shape = RoundedCornerShape(24.dp),
            color = SurfaceWhite,
            shadowElevation = 10.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Select Room / Unit",
                    style = MaterialTheme.typography.titleLarge,
                    color = NavyPrimary,
                    fontWeight = FontWeight.Bold
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reports_entity_search_input"),
                    placeholder = { Text("Search room, shop or property...", color = TextMuted) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = TextSecondary) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = SurfaceWhite,
                        unfocusedContainerColor = SurfaceWhite,
                        focusedBorderColor = NavyPrimary,
                        unfocusedBorderColor = BorderSubtle
                    )
                )

                if (filtered.isEmpty()) {
                    Text(
                        text = "No matching units found.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        filtered.forEach { unit ->
                            val propName = propsById[unit.propertyId]?.propertyName.orEmpty()
                            val selected = unit.unitId == selectedUnitId
                            Surface(
                                onClick = { onSelectUnit(unit.unitId) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("reports_unit_option_${unit.unitId}"),
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) IceBlueSurface else ScreenBackground,
                                border = BorderStroke(1.dp, if (selected) BrandBlue else BorderSubtle)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = unit.unitName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = NavyPrimary
                                        )
                                        if (propName.isNotBlank()) {
                                            Text(
                                                text = propName,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = TextSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    OccupancyPill(unit.occupancyStatus)
                                    if (selected) {
                                        Spacer(Modifier.width(8.dp))
                                        Icon(Icons.Filled.Check, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) { Text("Close") }
                }
            }
        }
    }
}

@Composable
private fun ExportReportPdfDialog(
    summary: FinancialReportSummary,
    onSharePdf: () -> Unit,
    onSaveToDownloads: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("report_pdf_dialog"),
        title = {
            Text("Export Report (PDF)", color = NavyPrimary, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = IceBlueSurface,
                    border = BorderStroke(1.dp, BorderSubtle)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "${summary.reportType.label} • ${summary.periodOrSubjectLabel}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = NavyPrimary
                        )
                        RbbKeyValueRow(
                            label = stringResource(R.string.label_total_collection),
                            value = MoneyFormatter.formatRupees(summary.totalCollectionPaise),
                            valueColor = StatusGreen,
                            boldValue = true
                        )
                        RbbKeyValueRow(
                            label = stringResource(R.string.label_total_billed),
                            value = MoneyFormatter.formatRupees(summary.totalBilledPaise),
                            valueColor = BrandBlue,
                            boldValue = true
                        )
                        RbbKeyValueRow(
                            label = stringResource(R.string.label_total_pending),
                            value = MoneyFormatter.formatRupees(summary.totalPendingPaise),
                            valueColor = StatusRed,
                            boldValue = true
                        )
                    }
                }
                RbbPrimaryButton(
                    text = stringResource(R.string.action_share_pdf),
                    icon = Icons.Filled.Share,
                    onClick = onSharePdf,
                    testTag = "report_pdf_share_btn"
                )
                RbbOutlinedButton(
                    text = stringResource(R.string.action_save_to_downloads),
                    icon = Icons.Filled.FileDownload,
                    onClick = onSaveToDownloads,
                    testTag = "report_pdf_save_btn"
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

/**
 * Screen 33: Monthly Collection Report
 */
@Composable
fun MonthlyCollectionReportScreen(
    state: RentBillBookUiState,
    viewModel: RentBillBookViewModel,
    onBack: () -> Unit
) {
    val months = remember { DateUtils.getRecentYearMonths(12) }
    var selectedMonth by remember { mutableStateOf(months.first()) }
    var showMonthMenu by remember { mutableStateOf(false) }

    val report = remember(selectedMonth, state.units, state.bills, state.payments, state.allocations) {
        viewModel.monthlyReport(selectedMonth)
    }

    Scaffold(
        containerColor = ScreenBackground,
        topBar = {
            RbbTopBar(title = stringResource(R.string.monthly_report_title), onBack = onBack)
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Box {
                    RbbCard(onClick = { showMonthMenu = true }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.CalendarMonth, contentDescription = null, tint = NavyPrimary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(DateUtils.formatMonthLabel(selectedMonth), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = TextMuted)
                        }
                    }
                    DropdownMenu(expanded = showMonthMenu, onDismissRequest = { showMonthMenu = false }) {
                        months.forEach { m ->
                            DropdownMenuItem(
                                text = { Text(DateUtils.formatMonthLabel(m)) },
                                onClick = { selectedMonth = m; showMonthMenu = false }
                            )
                        }
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MiniStatTile("Rent", MoneyFormatter.formatRupees(report.rentCollectedPaise), SoftGreenSurface, StatusGreen, Modifier.weight(1f))
                    MiniStatTile("Electricity", MoneyFormatter.formatRupees(report.electricityCollectedPaise), SoftOrangeSurface, StatusOrange, Modifier.weight(1f))
                    MiniStatTile("Total", MoneyFormatter.formatRupees(report.totalCollectedPaise), IceBlueSurface, NavyPrimary, Modifier.weight(1f))
                }
            }

            item {
                RbbCard {
                    Text("Collection Breakdown", style = MaterialTheme.typography.titleMedium, color = NavyPrimary)
                    Spacer(Modifier.height(12.dp))
                    MonthlyBarChart(
                        rent = report.rentCollectedPaise,
                        electricity = report.electricityCollectedPaise,
                        total = report.totalCollectedPaise
                    )
                }
            }

            item {
                RbbCard {
                    Text("Collection Summary", style = MaterialTheme.typography.titleMedium, color = NavyPrimary)
                    Spacer(Modifier.height(8.dp))
                    RbbKeyValueRow("Rent Collected", MoneyFormatter.formatRupees(report.rentCollectedPaise), valueColor = StatusGreen, boldValue = true)
                    RbbKeyValueRow("Electricity Collected", MoneyFormatter.formatRupees(report.electricityCollectedPaise), valueColor = StatusOrange, boldValue = true)
                    RbbKeyValueRow("Total Collection", MoneyFormatter.formatRupees(report.totalCollectedPaise), valueColor = NavyPrimary, boldValue = true)
                    RbbKeyValueRow("Outstanding Balance", MoneyFormatter.formatRupees(report.outstandingPaise), valueColor = StatusRed, boldValue = true)
                    RbbKeyValueRow("Occupancy", "${report.occupiedUnits} / ${report.totalUnits} Units")
                }
            }

            if (report.paymentMethodBreakdown.isNotEmpty()) {
                item {
                    RbbCard {
                        Text("By Payment Method", style = MaterialTheme.typography.titleMedium, color = NavyPrimary)
                        Spacer(Modifier.height(8.dp))
                        report.paymentMethodBreakdown.forEach { (method, amt) ->
                            RbbKeyValueRow(PaymentMethod.fromString(method).label, MoneyFormatter.formatRupees(amt), boldValue = true)
                        }
                    }
                }
            }

            item {
                RbbPrimaryButton(
                    text = "Download Report PDF",
                    icon = Icons.Filled.Download,
                    onClick = { viewModel.shareMonthlyReportPdf(selectedMonth) },
                    testTag = "download_monthly_report_btn"
                )
            }
        }
    }
}

@Composable
private fun MonthlyBarChart(rent: Long, electricity: Long, total: Long) {
    val maxVal = maxOf(total, rent, electricity, 1L).toFloat()
    val bars = listOf(
        Triple("Rent", rent, StatusGreen),
        Triple("Electricity", electricity, StatusOrange),
        Triple("Total", total, NavyPrimary)
    )
    Column {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .padding(horizontal = 16.dp)
        ) {
            val slotWidth = size.width / bars.size
            val barWidth = slotWidth * 0.45f
            bars.forEachIndexed { index, (_, value, color) ->
                val ratio = (value.toFloat() / maxVal).coerceIn(0.03f, 1f)
                val barHeight = size.height * ratio
                val left = index * slotWidth + (slotWidth - barWidth) / 2f
                drawRoundRect(
                    color = color,
                    topLeft = Offset(left, size.height - barHeight),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(12f, 12f)
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
            bars.forEach { (label, _, _) ->
                Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            }
        }
    }
}

/**
 * Screen 34: Yearly Collection Report
 */
@Composable
fun YearlyCollectionReportScreen(
    state: RentBillBookUiState,
    viewModel: RentBillBookViewModel,
    onBack: () -> Unit
) {
    val currentYear = remember { DateUtils.currentYear() }
    val years = remember(currentYear) { listOf(currentYear, currentYear - 1, currentYear - 2) }
    var selectedYear by remember { mutableIntStateOf(currentYear) }
    var showYearMenu by remember { mutableStateOf(false) }

    val report = remember(selectedYear, state.units, state.bills, state.payments, state.allocations) {
        viewModel.yearlyReport(selectedYear)
    }

    Scaffold(
        containerColor = ScreenBackground,
        topBar = {
            RbbTopBar(title = stringResource(R.string.yearly_report_title), onBack = onBack)
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Box {
                    RbbCard(onClick = { showYearMenu = true }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.CalendarMonth, contentDescription = null, tint = NavyPrimary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(selectedYear.toString(), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = TextMuted)
                        }
                    }
                    DropdownMenu(expanded = showYearMenu, onDismissRequest = { showYearMenu = false }) {
                        years.forEach { y ->
                            DropdownMenuItem(text = { Text(y.toString()) }, onClick = { selectedYear = y; showYearMenu = false })
                        }
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MiniStatTile("Rent", MoneyFormatter.formatRupees(report.totalRentPaise), SoftGreenSurface, StatusGreen, Modifier.weight(1f))
                    MiniStatTile("Electricity", MoneyFormatter.formatRupees(report.totalElectricityPaise), SoftOrangeSurface, StatusOrange, Modifier.weight(1f))
                    MiniStatTile("Total", MoneyFormatter.formatRupees(report.totalCollectionPaise), IceBlueSurface, NavyPrimary, Modifier.weight(1f))
                }
            }

            item {
                RbbCard {
                    Text("Monthly Trend ($selectedYear)", style = MaterialTheme.typography.titleMedium, color = NavyPrimary)
                    Spacer(Modifier.height(10.dp))
                    YearlyStackedChart(buckets = report.buckets)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        LegendDot(StatusGreen, "Rent")
                        LegendDot(StatusOrange, "Electricity")
                    }
                }
            }

            item {
                RbbCard {
                    Text("Yearly Summary", style = MaterialTheme.typography.titleMedium, color = NavyPrimary)
                    Spacer(Modifier.height(8.dp))
                    RbbKeyValueRow("Total Rent", MoneyFormatter.formatRupees(report.totalRentPaise), valueColor = StatusGreen, boldValue = true)
                    RbbKeyValueRow("Total Electricity", MoneyFormatter.formatRupees(report.totalElectricityPaise), valueColor = StatusOrange, boldValue = true)
                    RbbKeyValueRow("Total Collection", MoneyFormatter.formatRupees(report.totalCollectionPaise), valueColor = NavyPrimary, boldValue = true)
                    RbbKeyValueRow("Occupied Units", "${report.avgOccupiedUnits} / ${report.totalUnits}")
                }
            }

            item {
                RbbPrimaryButton(
                    text = "Download Report PDF",
                    icon = Icons.Filled.Download,
                    onClick = { viewModel.shareYearlyReportPdf(selectedYear) },
                    testTag = "download_yearly_report_btn"
                )
            }
        }
    }
}

@Composable
private fun YearlyStackedChart(buckets: List<YearlyMonthBucket>) {
    val maxVal = maxOf(buckets.maxOfOrNull { it.totalPaise } ?: 1L, 1L).toFloat()
    val rentBarColor = StatusGreen
    val electricityBarColor = StatusOrange
    Column {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
        ) {
            if (buckets.isEmpty()) return@Canvas
            val slotWidth = size.width / buckets.size
            val barWidth = slotWidth * 0.58f
            buckets.forEachIndexed { idx, bucket ->
                val left = idx * slotWidth + (slotWidth - barWidth) / 2f
                val rentH = (bucket.rentPaise.toFloat() / maxVal) * size.height
                val elecH = (bucket.electricityPaise.toFloat() / maxVal) * size.height
                if (rentH > 0f) {
                    drawRoundRect(
                        color = rentBarColor,
                        topLeft = Offset(left, size.height - rentH),
                        size = Size(barWidth, maxOf(rentH, 4f)),
                        cornerRadius = CornerRadius(6f, 6f)
                    )
                }
                if (elecH > 0f) {
                    drawRoundRect(
                        color = electricityBarColor,
                        topLeft = Offset(left, size.height - rentH - elecH),
                        size = Size(barWidth, maxOf(elecH, 4f)),
                        cornerRadius = CornerRadius(6f, 6f)
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            buckets.forEach { b ->
                Text(b.monthLabel.take(1), style = MaterialTheme.typography.labelSmall, color = TextMuted)
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
    }
}

@Composable
private fun MiniStatTile(
    label: String,
    value: String,
    bg: Color,
    fg: Color,
    modifier: Modifier = Modifier
) {
    Surface(modifier = modifier, shape = RoundedCornerShape(14.dp), color = bg) {
        Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.titleSmall, color = fg, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        }
    }
}

/**
 * Screen 35: Tenant-wise / Unit-wise Report
 */
@Composable
fun TenantUnitReportScreen(
    initialMode: String,
    state: RentBillBookUiState,
    viewModel: RentBillBookViewModel,
    onBack: () -> Unit,
    onExportExcel: () -> Unit
) {
    var mode by remember(initialMode) { mutableStateOf(if (initialMode == "unit") "unit" else "tenant") }
    var query by remember { mutableStateOf("") }

    val tenantRows = remember(state.tenants, state.tenancies, state.bills, state.payments, state.allocations, query) {
        viewModel.tenantWiseReport().filter {
            query.isBlank() || it.tenantName.contains(query, ignoreCase = true) || it.unitLabel.contains(query, ignoreCase = true)
        }
    }
    val unitRows = remember(state.units, state.properties, state.bills, state.payments, state.allocations, query) {
        viewModel.unitWiseReport().filter {
            query.isBlank() || it.unitName.contains(query, ignoreCase = true) || it.propertyName.contains(query, ignoreCase = true)
        }
    }

    Scaffold(
        containerColor = ScreenBackground,
        topBar = {
            RbbTopBar(
                title = if (mode == "tenant") "Tenant-wise Report" else "Unit-wise Report",
                onBack = onBack
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(SurfaceWhite)
                    .padding(4.dp)
            ) {
                SegmentTabButton("Tenant-wise", selected = mode == "tenant", onClick = { mode = "tenant" }, modifier = Modifier.weight(1f))
                SegmentTabButton("Unit-wise", selected = mode == "unit", onClick = { mode = "unit" }, modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            RbbSearchBar(
                query = query,
                onQueryChange = { query = it },
                placeholder = if (mode == "tenant") "Search tenant or unit" else "Search unit or property"
            )
            Spacer(Modifier.height(12.dp))

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (mode == "tenant") {
                    if (tenantRows.isEmpty()) {
                        item {
                            RbbEmptyState(Icons.Filled.People, "No Tenants Found", "Add tenants and record payments to view tenant-wise collection reports.")
                        }
                    } else {
                        items(tenantRows, key = { it.tenantId }) { row ->
                            RbbCard {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(row.tenantName, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                        Text("${row.unitLabel} • ${row.paymentCount} payments", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(MoneyFormatter.formatRupees(row.collectedPaise), style = MaterialTheme.typography.titleSmall, color = StatusGreen, fontWeight = FontWeight.Bold)
                                        Text(
                                            "Due: ${MoneyFormatter.formatRupees(row.outstandingPaise)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (row.outstandingPaise > 0L) StatusRed else TextMuted
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    if (unitRows.isEmpty()) {
                        item {
                            RbbEmptyState(Icons.Filled.MeetingRoom, "No Units Found", "Add properties and units to view unit-wise collection reports.")
                        }
                    } else {
                        items(unitRows, key = { it.unitId }) { row ->
                            RbbCard {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(row.unitName, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                        Text(row.propertyName, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                        Spacer(Modifier.height(4.dp))
                                        OccupancyPill(row.occupancyStatus)
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(MoneyFormatter.formatRupees(row.collectedPaise), style = MaterialTheme.typography.titleSmall, color = StatusGreen, fontWeight = FontWeight.Bold)
                                        Text(
                                            "Due: ${MoneyFormatter.formatRupees(row.outstandingPaise)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (row.outstandingPaise > 0L) StatusRed else TextMuted
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            RbbPrimaryButton(
                text = "Export Excel Report",
                icon = Icons.Filled.FileDownload,
                onClick = onExportExcel,
                testTag = "export_tenant_unit_excel_btn"
            )
            Spacer(Modifier.height(10.dp))
        }
    }
}

/**
 * Screen 36: Redesigned Notifications Center matching the visual reference.
 * Groups real notifications by local calendar day boundaries (Today / Yesterday / Earlier)
 * and syncs read states across devices. Strictly NO overdue notifications per product specification.
 */
@Composable
fun NotificationsScreen(
    state: RentBillBookUiState,
    viewModel: RentBillBookViewModel,
    onBack: () -> Unit,
    onOpenRelatedEntity: (NotificationEntity) -> Unit
) {
    val now = remember(state.notifications.size) { System.currentTimeMillis() }
    val grouped = remember(state.notifications, now) {
        val todayList = mutableListOf<NotificationEntity>()
        val yesterdayList = mutableListOf<NotificationEntity>()
        val earlierList = mutableListOf<NotificationEntity>()
        state.notifications
            .sortedByDescending { it.createdAt }
            .forEach { n ->
                when (DateUtils.classifyNotificationDayBucket(n.createdAt, now)) {
                    DateUtils.NotificationDayBucket.TODAY -> todayList.add(n)
                    DateUtils.NotificationDayBucket.YESTERDAY -> yesterdayList.add(n)
                    DateUtils.NotificationDayBucket.EARLIER -> earlierList.add(n)
                }
            }
        Triple(todayList, yesterdayList, earlierList)
    }
    val (today, yesterday, earlier) = grouped
    val hasUnread = state.notifications.any { !it.isRead }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to SettingsSkyTop,
                        0.28f to SettingsSkyBottom,
                        0.65f to ScreenBackground,
                        1.0f to SurfaceWhite
                    )
                )
            )
            .navigationBarsPadding()
            .testTag("screen_notifications")
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Clean native top bar with Back button, bold navy Notifications title, and blue Mark All Read action
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("notifications_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = NavyPrimary
                    )
                }
                Spacer(Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.notifications_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = NavyPrimary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (hasUnread) {
                    TextButton(
                        onClick = { viewModel.markAllNotificationsRead() },
                        modifier = Modifier.testTag("notifications_mark_all_read")
                    ) {
                        Text(
                            text = stringResource(R.string.notifications_mark_all_read),
                            color = BrandBlue,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            if (state.isInitialLoading) {
                ShimmerListScreen(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                        .weight(1f),
                    showHeroPlaceholder = false,
                    showChipsPlaceholder = false,
                    testTag = "shimmer_notifications"
                )
            } else if (state.loadError != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    RbbErrorState(
                        message = state.loadError,
                        onRetry = { viewModel.retryDataLoad() },
                        testTag = "error_notifications"
                    )
                }
            } else if (state.notifications.isEmpty()) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                        .weight(1f),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item(key = "empty_notifications_state") {
                        RbbEmptyState(
                            icon = Icons.Filled.NotificationsNone,
                            title = stringResource(R.string.empty_notifications),
                            subtitle = "Payment receipts, generated bills, meter readings, reminders, and backup updates will appear here."
                        )
                    }
                    item(key = "ad_banner_notifications") {
                        InMobiBannerAd(
                            placementId = InMobiAdConfig.BANNER_PLACEMENT_ID,
                            screenTag = "notifications"
                        )
                    }
                    item(key = "ad_offers_notifications") {
                        AdsterraOffersSection(placementId = AdsterraPlacementIds.NOTIFICATIONS_OFFERS)
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                        .weight(1f),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (today.isNotEmpty()) {
                        item(key = "header_today") {
                            NotificationDatePillHeader(
                                label = stringResource(R.string.notifications_group_today),
                                testTag = "notifications_header_today"
                            )
                        }
                        items(today, key = { it.notificationId }) { n ->
                            NotificationCard(
                                n = n,
                                isToday = true,
                                onClick = {
                                    if (!n.isRead) viewModel.markNotificationRead(n.notificationId)
                                    onOpenRelatedEntity(n)
                                }
                            )
                        }
                    }
                    if (yesterday.isNotEmpty()) {
                        item(key = "header_yesterday") {
                            Spacer(Modifier.height(4.dp))
                            NotificationDatePillHeader(
                                label = stringResource(R.string.notifications_group_yesterday),
                                testTag = "notifications_header_yesterday"
                            )
                        }
                        items(yesterday, key = { it.notificationId }) { n ->
                            NotificationCard(
                                n = n,
                                isToday = false,
                                onClick = {
                                    if (!n.isRead) viewModel.markNotificationRead(n.notificationId)
                                    onOpenRelatedEntity(n)
                                }
                            )
                        }
                    }
                    if (earlier.isNotEmpty()) {
                        item(key = "header_earlier") {
                            Spacer(Modifier.height(4.dp))
                            NotificationDatePillHeader(
                                label = stringResource(R.string.notifications_group_earlier),
                                testTag = "notifications_header_earlier"
                            )
                        }
                        items(earlier, key = { it.notificationId }) { n ->
                            NotificationCard(
                                n = n,
                                isToday = false,
                                onClick = {
                                    if (!n.isRead) viewModel.markNotificationRead(n.notificationId)
                                    onOpenRelatedEntity(n)
                                }
                            )
                        }
                    }
                    item(key = "ad_banner_notifications") {
                        InMobiBannerAd(
                            placementId = InMobiAdConfig.BANNER_PLACEMENT_ID,
                            screenTag = "notifications"
                        )
                    }
                    item(key = "ad_offers_notifications") {
                        AdsterraOffersSection(placementId = AdsterraPlacementIds.NOTIFICATIONS_OFFERS)
                    }
                    item { Spacer(Modifier.height(12.dp)) }
                }
            }
        }
    }
}

@Composable
private fun NotificationDatePillHeader(
    label: String,
    testTag: String
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = LightBlueCard,
        border = BorderStroke(1.dp, SettingsBlueBorder),
        modifier = Modifier
            .padding(vertical = 2.dp)
            .testTag(testTag)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = NavyPrimary,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun NotificationCard(
    n: NotificationEntity,
    isToday: Boolean,
    onClick: () -> Unit
) {
    val (bg, tint, icon) = when (n.notificationType) {
        "PAYMENT_RECEIVED" -> Triple(SoftGreenSurface, StatusGreen, Icons.Filled.AccountBalanceWallet)
        "BILL_GENERATED" -> Triple(IceBlueSurface, BrandBlue, Icons.AutoMirrored.Filled.ReceiptLong)
        "BILL_REMINDER" -> Triple(IceBlueSurface, BrandBlue, Icons.Filled.CalendarMonth)
        "METER_READING", "READING_REMINDER" -> Triple(SoftOrangeSurface, StatusOrange, Icons.Filled.Bolt)
        "NEW_TENANT" -> Triple(SoftPurpleSurface, StatusPurple, Icons.Filled.Person)
        "DEPOSIT_RECEIVED" -> Triple(SoftGreenSurface, StatusGreen, Icons.Filled.Shield)
        "BACKUP_SYNC" -> Triple(IceBlueSurface, NavyPrimary, Icons.Filled.CloudDone)
        else -> Triple(SoftPurpleSurface, StatusPurple, Icons.Filled.Notifications)
    }
    val timeText = if (isToday) {
        DateUtils.formatEpochTimeOnly(n.createdAt)
    } else {
        DateUtils.formatEpochShortDateTime(n.createdAt)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("notification_card_${n.notificationId}"),
        shape = RoundedCornerShape(18.dp),
        color = if (n.isRead) SurfaceWhite else LightBlueCard.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, if (n.isRead) BorderSubtle else SettingsBlueBorder),
        shadowElevation = 2.dp
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(bg),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!n.isRead) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(BrandBlue)
                            )
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(
                            text = n.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = NavyPrimary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = timeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = n.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
