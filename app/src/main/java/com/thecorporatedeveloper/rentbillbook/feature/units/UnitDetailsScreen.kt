package com.thecorporatedeveloper.rentbillbook.feature.units

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbErrorState
import com.thecorporatedeveloper.rentbillbook.core.designsystem.ShimmerDetailScreen
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CurrencyRupee
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Stairs
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.thecorporatedeveloper.rentbillbook.R
import com.thecorporatedeveloper.rentbillbook.core.common.DateUtils
import com.thecorporatedeveloper.rentbillbook.core.common.LocalAppLocale
import com.thecorporatedeveloper.rentbillbook.core.common.MoneyFormatter
import com.thecorporatedeveloper.rentbillbook.core.common.localizedLabel
import com.thecorporatedeveloper.rentbillbook.core.designsystem.EntityDeleteArchiveDialog
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbEmptyState
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbGradientPillButton
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbTopBar
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RoomInteriorHeroArtwork
import com.thecorporatedeveloper.rentbillbook.domain.model.EntityDeleteImpact
import com.thecorporatedeveloper.rentbillbook.domain.model.UnitType
import com.thecorporatedeveloper.rentbillbook.domain.usecase.BillingEngine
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
import com.thecorporatedeveloper.rentbillbook.ui.theme.SettingsSkyTop
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftGreenSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftPurpleSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftRedSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusGreen
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusPurple
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusRed
import com.thecorporatedeveloper.rentbillbook.ui.theme.SurfaceWhite
import com.thecorporatedeveloper.rentbillbook.ui.theme.TextMuted
import com.thecorporatedeveloper.rentbillbook.ui.theme.TextPrimary
import com.thecorporatedeveloper.rentbillbook.ui.theme.TextSecondary

/**
 * Redesigned Room / Unit Details screen matching the supplied visual reference:
 * single-scroll layout with hero interior illustration, unit summary, unit specifications,
 * assigned tenant details (with live financial outstanding balance) or vacant assign state,
 * and quick tenancy/reading action pills.
 */
@Composable
fun UnitDetailsScreen(
    unitId: String,
    state: RentBillBookUiState,
    viewModel: RentBillBookViewModel? = null,
    onBack: () -> Unit,
    onEditUnit: (propertyId: String, unitId: String) -> Unit,
    onAssignTenant: (propertyId: String, unitId: String) -> Unit,
    onOpenTenantDetails: (tenantId: String) -> Unit,
    onEditTenancy: (tenancyId: String) -> Unit,
    onChangeUnit: (tenancyId: String) -> Unit,
    onRecordReading: (propertyId: String, unitId: String) -> Unit,
    onRecordReadingAndBill: (propertyId: String, unitId: String, tenancyId: String) -> Unit = { p, u, _ -> onRecordReading(p, u) },
    onViewBills: (propertyId: String, tenantId: String) -> Unit = { _, _ -> },
    onViewPayments: (propertyId: String, tenantId: String) -> Unit = { _, _ -> },
    onCorrectTenancy: (tenancyId: String) -> Unit = onChangeUnit,
    onEndTenancy: (tenancyId: String) -> Unit = {},
    onDeleted: () -> Unit = onBack
) {
    val unit = remember(state.units, unitId) { state.units.firstOrNull { it.unitId == unitId } }
    val property = remember(state.properties, unit?.propertyId) {
        unit?.let { u -> state.properties.firstOrNull { it.propertyId == u.propertyId } }
    }
    val activeTenancy = remember(state.tenancies, unitId) {
        state.tenancies.firstOrNull { it.unitId == unitId && it.tenancyStatus == "ACTIVE" }
    }
    val assignedTenant = remember(state.tenants, activeTenancy?.tenantId) {
        activeTenancy?.let { t -> state.tenants.firstOrNull { it.tenantId == t.tenantId } }
    }
    val isOccupied = activeTenancy != null && assignedTenant != null
    val outstandingPaise = remember(state.bills, state.allocations, activeTenancy?.tenancyId) {
        if (activeTenancy == null) 0L
        else BillingEngine.computeTenancyOutstandingPaise(
            state.bills.filter { it.tenancyId == activeTenancy.tenancyId },
            state.allocations
        )
    }
    val resolvedRatePaise = remember(unit, property, activeTenancy, state.rateHistory) {
        if (unit == null) 0L
        else BillingEngine.resolveEffectiveRatePaise(
            propertyId = unit.propertyId,
            unitId = unit.unitId,
            asOfDateIso = DateUtils.todayIso(),
            rateHistory = state.rateHistory,
            unitFallbackRatePaise = unit.electricityRatePaise.takeIf { it > 0L }
                ?: activeTenancy?.electricityRatePaise
                ?: 0L,
            propertyDefaultRatePaise = property?.defaultElectricityRatePaise ?: 0L
        )
    }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var deleteImpact by remember { mutableStateOf<EntityDeleteImpact?>(null) }
    var isDeleting by remember { mutableStateOf(false) }

    LaunchedEffect(showDeleteDialog, unit?.unitId) {
        if (showDeleteDialog && unit != null && viewModel != null) {
            viewModel.getUnitDeleteImpact(unit.unitId) { deleteImpact = it }
        }
    }

    val backdropBrush = Brush.verticalGradient(
        colorStops = arrayOf(
            0.0f to SettingsSkyTop,
            0.24f to PropertySheetBg,
            1.0f to PropertySheetBg
        )
    )

    if (state.isInitialLoading && unit == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(backdropBrush)
                .testTag("screen_unit_details")
        ) {
            RbbTopBar(title = stringResource(R.string.title_unit_details), onBack = onBack)
            ShimmerDetailScreen(testTag = "shimmer_room_details")
        }
        return
    }

    if (state.loadError != null && unit == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(backdropBrush)
                .testTag("screen_unit_details")
        ) {
            RbbTopBar(title = stringResource(R.string.title_unit_details), onBack = onBack)
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                RbbErrorState(
                    message = state.loadError,
                    testTag = "error_room_details"
                )
            }
        }
        return
    }

    if (unit == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(backdropBrush)
                .testTag("screen_unit_details")
        ) {
            RbbTopBar(title = stringResource(R.string.title_unit_details), onBack = onBack)
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                RbbEmptyState(
                    icon = Icons.Filled.MeetingRoom,
                    title = stringResource(R.string.empty_unit_not_found_title),
                    subtitle = stringResource(R.string.empty_unit_not_found_subtitle)
                )
            }
        }
        return
    }

    val appLocale = LocalAppLocale.current
    val isCommercial = unit.unitType == "SHOP" || unit.unitType == "OFFICE"
    val unitTypeLabel = UnitType.fromString(unit.unitType).localizedLabel()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(backdropBrush)
            .navigationBarsPadding()
            .imePadding()
            .testTag("screen_unit_details"),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Header + Room Interior Illustration
        item(key = "header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("unit_details_back_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = NavyPrimary
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = unit.unitName,
                            style = MaterialTheme.typography.headlineSmall,
                            color = NavyPrimary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        property?.propertyName?.takeIf { it.isNotBlank() }?.let { propName ->
                            Text(
                                text = propName,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(
                        onClick = { onEditUnit(unit.propertyId, unit.unitId) },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("unit_details_edit_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = stringResource(R.string.title_edit_unit),
                            tint = NavyPrimary
                        )
                    }
                    if (viewModel != null) {
                        IconButton(
                            onClick = { showDeleteDialog = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("unit_details_delete_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Delete,
                                contentDescription = stringResource(R.string.action_delete_archive_room),
                                tint = StatusRed
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    RoomInteriorHeroArtwork(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(106.dp)
                            .testTag("unit_details_hero_artwork")
                    )
                }
            }
        }

        // 2. Unit Summary Card
        item(key = "unit_summary") {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .testTag("unit_summary_card"),
                shape = RoundedCornerShape(20.dp),
                color = SurfaceWhite,
                shadowElevation = 2.dp,
                border = BorderStroke(1.dp, BorderSubtle.copy(alpha = 0.7f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isCommercial) SoftPurpleSurface else IceBlueSurface),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isCommercial) Icons.Filled.Storefront else Icons.Filled.MeetingRoom,
                            contentDescription = unitTypeLabel,
                            tint = if (isCommercial) StatusPurple else BrandBlue,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = unit.unitName,
                            style = MaterialTheme.typography.titleLarge,
                            color = NavyPrimary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = buildString {
                                append(unitTypeLabel)
                                if (!unit.floor.isNullOrBlank()) append(" • ${unit.floor}")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    UnitStatusPill(
                        label = stringResource(if (isOccupied) R.string.status_occupied else R.string.status_vacant),
                        isPositive = isOccupied,
                        showCheck = isOccupied
                    )
                }
            }
        }

        // 3. Unit Information Card
        item(key = "unit_info") {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .testTag("unit_info_card"),
                shape = RoundedCornerShape(20.dp),
                color = SurfaceWhite,
                shadowElevation = 2.dp,
                border = BorderStroke(1.dp, BorderSubtle.copy(alpha = 0.7f))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = null,
                            tint = BrandBlue,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.label_unit_information),
                            style = MaterialTheme.typography.titleMedium,
                            color = NavyPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    HorizontalDivider(color = DividerLight)

                    UnitDetailIconRow(
                        icon = Icons.Filled.Layers,
                        iconTint = BrandBlue,
                        label = stringResource(R.string.label_unit_type),
                        value = unitTypeLabel
                    )
                    if (!unit.floor.isNullOrBlank()) {
                        HorizontalDivider(color = DividerLight)
                        UnitDetailIconRow(
                            icon = Icons.Filled.Stairs,
                            iconTint = BrandBlue,
                            label = stringResource(R.string.label_floor),
                            value = unit.floor
                        )
                    }
                    HorizontalDivider(color = DividerLight)
                    UnitDetailIconRow(
                        icon = Icons.Filled.CurrencyRupee,
                        iconTint = BrandBlue,
                        label = stringResource(R.string.label_default_monthly_rent),
                        value = MoneyFormatter.formatRupees(activeTenancy?.monthlyRentPaise ?: unit.monthlyRentPaise),
                        boldValue = true
                    )
                    HorizontalDivider(color = DividerLight)
                    UnitDetailIconRow(
                        icon = Icons.Filled.Bolt,
                        iconTint = BrandBlue,
                        label = stringResource(R.string.label_electricity_rate),
                        value = stringResource(
                            R.string.format_rate_per_unit,
                            MoneyFormatter.formatRupees(resolvedRatePaise)
                        ),
                        boldValue = true
                    )
                    HorizontalDivider(color = DividerLight)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Speed,
                            contentDescription = null,
                            tint = BrandBlue,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.label_electricity_meter),
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        UnitStatusPill(
                            label = if (unit.meterApplicable) {
                                val meterNo = unit.meterNumber?.takeIf { it.isNotBlank() }
                                if (meterNo != null) {
                                    stringResource(R.string.status_enabled_with_meter, meterNo)
                                } else {
                                    stringResource(R.string.status_enabled)
                                }
                            } else {
                                stringResource(R.string.status_disabled)
                            },
                            isPositive = unit.meterApplicable,
                            showCheck = unit.meterApplicable
                        )
                    }

                    if (!unit.notes.isNullOrBlank()) {
                        HorizontalDivider(color = DividerLight)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.label_notes_value, unit.notes),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        }

        // 4. Assigned Tenant Card + Bottom Actions (when occupied) OR Vacant Assign Card
        item(key = "tenant_section") {
            if (activeTenancy != null && assignedTenant != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("unit_assigned_tenant_card"),
                        shape = RoundedCornerShape(20.dp),
                        color = SurfaceWhite,
                        shadowElevation = 2.dp,
                        border = BorderStroke(1.dp, BorderSubtle.copy(alpha = 0.7f))
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Group,
                                    contentDescription = null,
                                    tint = BrandBlue,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.label_assigned_tenant),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = NavyPrimary,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                UnitStatusPill(
                                    label = stringResource(R.string.status_active),
                                    isPositive = true,
                                    showCheck = true
                                )
                            }

                            Spacer(Modifier.height(12.dp))

                            // Tappable Tenant Profile Row
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { onOpenTenantDetails(assignedTenant.tenantId) }
                                    .testTag("unit_open_tenant_card"),
                                shape = RoundedCornerShape(16.dp),
                                color = LightBlueCard.copy(alpha = 0.65f),
                                border = BorderStroke(1.dp, IceBlueSurface)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TenantAvatar(
                                        name = assignedTenant.fullName,
                                        photoPath = assignedTenant.profilePhotoPath,
                                        size = 46
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = assignedTenant.fullName,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = NavyPrimary,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.Filled.Phone,
                                                contentDescription = null,
                                                tint = BrandBlue,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Spacer(Modifier.width(5.dp))
                                            Text(
                                                text = assignedTenant.mobileNumber,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = TextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = stringResource(R.string.action_open_tenant_details),
                                        tint = NavyPrimary
                                    )
                                }
                            }

                            Spacer(Modifier.height(10.dp))

                            UnitDetailIconRow(
                                icon = Icons.Filled.CalendarMonth,
                                iconTint = BrandBlue,
                                label = stringResource(R.string.label_move_in_date),
                                value = DateUtils.formatDisplayDate(activeTenancy.moveInDate, locale = appLocale),
                                boldValue = true
                            )
                            HorizontalDivider(color = DividerLight)
                            UnitDetailIconRow(
                                icon = Icons.Filled.CurrencyRupee,
                                iconTint = BrandBlue,
                                label = stringResource(R.string.label_monthly_rent),
                                value = MoneyFormatter.formatRupees(activeTenancy.monthlyRentPaise),
                                boldValue = true
                            )
                            HorizontalDivider(color = DividerLight)
                            UnitDetailIconRow(
                                icon = Icons.Filled.Bolt,
                                iconTint = BrandBlue,
                                label = stringResource(R.string.label_electricity_rate),
                                value = stringResource(
                                    R.string.format_rate_per_unit,
                                    MoneyFormatter.formatRupees(resolvedRatePaise)
                                ),
                                boldValue = true
                            )
                            HorizontalDivider(color = DividerLight)
                            UnitDetailIconRow(
                                icon = Icons.Filled.Speed,
                                iconTint = BrandBlue,
                                label = stringResource(R.string.label_initial_meter_reading),
                                value = stringResource(R.string.format_meter_units, activeTenancy.initialMeterReading),
                                boldValue = true
                            )
                            HorizontalDivider(color = DividerLight)
                            UnitDetailIconRow(
                                icon = Icons.Filled.AccountBalanceWallet,
                                iconTint = if (outstandingPaise > 0L) StatusRed else StatusGreen,
                                label = stringResource(R.string.label_current_outstanding),
                                value = MoneyFormatter.formatRupees(outstandingPaise),
                                valueColor = if (outstandingPaise > 0L) StatusRed else StatusGreen,
                                boldValue = true,
                                modifier = Modifier.testTag("unit_current_outstanding")
                            )
                        }
                    }

                    // V2 Primary Action: Combined Record Reading & Generate Bill
                    RbbGradientPillButton(
                        text = stringResource(R.string.action_record_reading_and_bill),
                        icon = Icons.Filled.Bolt,
                        onClick = { onRecordReadingAndBill(unit.propertyId, unit.unitId, activeTenancy.tenancyId) },
                        testTag = "unit_details_record_reading_and_bill_btn"
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        UnitActionOutlinedPill(
                            text = stringResource(R.string.action_open_tenant_details),
                            icon = Icons.Filled.Badge,
                            onClick = { onOpenTenantDetails(assignedTenant.tenantId) },
                            modifier = Modifier.weight(1f),
                            testTag = "unit_details_open_tenant_btn"
                        )
                        UnitActionOutlinedPill(
                            text = stringResource(R.string.action_view_bills),
                            icon = Icons.AutoMirrored.Filled.ReceiptLong,
                            onClick = { onViewBills(unit.propertyId, assignedTenant.tenantId) },
                            modifier = Modifier.weight(1f),
                            testTag = "unit_details_view_bills_btn"
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        UnitActionOutlinedPill(
                            text = stringResource(R.string.action_view_payments),
                            icon = Icons.Filled.Payments,
                            onClick = { onViewPayments(unit.propertyId, assignedTenant.tenantId) },
                            modifier = Modifier.weight(1f),
                            testTag = "unit_details_view_payments_btn"
                        )
                        UnitActionOutlinedPill(
                            text = stringResource(R.string.title_edit_tenancy),
                            icon = Icons.Filled.Edit,
                            onClick = { onEditTenancy(activeTenancy.tenancyId) },
                            modifier = Modifier.weight(1f),
                            testTag = "unit_details_edit_tenancy_btn"
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        UnitActionOutlinedPill(
                            text = stringResource(R.string.action_correct_tenancy),
                            icon = Icons.Filled.SwapHoriz,
                            onClick = { onCorrectTenancy(activeTenancy.tenancyId) },
                            modifier = Modifier.weight(1f),
                            testTag = "unit_details_correct_tenancy_btn"
                        )
                        UnitActionOutlinedPill(
                            text = stringResource(R.string.action_end_tenancy),
                            icon = Icons.AutoMirrored.Filled.ExitToApp,
                            onClick = { onEndTenancy(activeTenancy.tenancyId) },
                            modifier = Modifier.weight(1f),
                            testTag = "unit_details_end_tenancy_btn"
                        )
                    }
                }
            } else {
                // Vacant unit empty state card (never shows stale/outdated tenant info)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .testTag("unit_vacant_card"),
                    shape = RoundedCornerShape(20.dp),
                    color = SurfaceWhite,
                    shadowElevation = 2.dp,
                    border = BorderStroke(1.dp, BorderSubtle.copy(alpha = 0.7f))
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(IceBlueSurface),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PersonAdd,
                                contentDescription = null,
                                tint = BrandBlue,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = stringResource(R.string.unit_currently_vacant_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = NavyPrimary,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.unit_currently_vacant_subtitle, unit.unitName),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(16.dp))
                        RbbGradientPillButton(
                            text = stringResource(R.string.action_assign_tenant),
                            icon = Icons.Filled.PersonAdd,
                            onClick = { onAssignTenant(unit.propertyId, unit.unitId) },
                            testTag = "unit_details_assign_tenant_btn"
                        )
                    }
                }
            }
        }
    }

    if (showDeleteDialog && deleteImpact != null && viewModel != null) {
        EntityDeleteArchiveDialog(
            entityLabel = unit.unitName,
            impact = deleteImpact!!,
            isProcessing = isDeleting,
            onDismiss = { if (!isDeleting) showDeleteDialog = false },
            onConfirm = {
                if (isDeleting) return@EntityDeleteArchiveDialog
                isDeleting = true
                viewModel.deleteOrArchiveUnit(unit.unitId) { res ->
                    isDeleting = false
                    res.onSuccess { msg ->
                        showDeleteDialog = false
                        viewModel.showMessage(msg)
                        onDeleted()
                    }.onFailure { err ->
                        showDeleteDialog = false
                        viewModel.showMessage(err.message ?: "Could not delete or archive room.")
                    }
                }
            }
        )
    }
}

@Composable
private fun UnitStatusPill(
    label: String,
    isPositive: Boolean,
    showCheck: Boolean
) {
    val bg = if (isPositive) SoftGreenSurface else SoftRedSurface
    val fg = if (isPositive) StatusGreen else StatusRed
    Surface(
        shape = RoundedCornerShape(50),
        color = bg
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showCheck) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(4.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = fg,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun UnitDetailIconRow(
    icon: ImageVector,
    iconTint: Color,
    label: String,
    value: String,
    valueColor: Color = NavyPrimary,
    boldValue: Boolean = false,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = TextPrimary,
            modifier = Modifier.weight(1f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            color = valueColor,
            fontWeight = if (boldValue) FontWeight.Bold else FontWeight.Medium,
            maxLines = 2,
            textAlign = TextAlign.End,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun UnitActionOutlinedPill(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag(testTag),
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.4.dp, BrandBlue),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = SurfaceWhite,
            contentColor = NavyPrimary
        ),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = BrandBlue,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = NavyPrimary,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            textAlign = TextAlign.Center,
            overflow = TextOverflow.Ellipsis
        )
    }
}
