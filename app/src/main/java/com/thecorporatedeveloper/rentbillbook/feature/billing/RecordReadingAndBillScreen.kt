package com.thecorporatedeveloper.rentbillbook.feature.billing

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ElectricMeter
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.thecorporatedeveloper.rentbillbook.R
import com.thecorporatedeveloper.rentbillbook.core.common.DateUtils
import com.thecorporatedeveloper.rentbillbook.core.common.MoneyFormatter
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbAmountField
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbBottomFormCtaBar
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbCard
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbDatePickerField
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbEmptyState
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbFilterChipsRow
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbFormHeaderBanner
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbIntegerField
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbKeyValueRow
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbPrimaryButton
import com.thecorporatedeveloper.rentbillbook.domain.model.MonthlySplitReadingEntry
import com.thecorporatedeveloper.rentbillbook.domain.usecase.BillingEngine
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookUiState
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookViewModel
import com.thecorporatedeveloper.rentbillbook.ui.theme.BorderSubtle
import com.thecorporatedeveloper.rentbillbook.ui.theme.BrandBlue
import com.thecorporatedeveloper.rentbillbook.ui.theme.DividerLight
import com.thecorporatedeveloper.rentbillbook.ui.theme.IceBlueSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.NavyPrimary
import com.thecorporatedeveloper.rentbillbook.ui.theme.ScreenBackground
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftGreenSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftOrangeSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftRedSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusGreen
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusOrange
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusRed
import com.thecorporatedeveloper.rentbillbook.ui.theme.TextPrimary
import com.thecorporatedeveloper.rentbillbook.ui.theme.TextSecondary
import java.time.LocalDate

/**
 * V2 Parts 5 & 10: Unified "Record Reading & Generate Bill" 9-step guided screen.
 * Supports default suggested anniversary billing periods, custom multi-month / partial-month
 * periods (e.g. 5 Sep -> 4 Dec), optional Separate Monthly Bills with explicit per-month readings,
 * property-level electricity rate resolution, independent per-room carry-forward, and atomic creation.
 */
@Composable
fun RecordReadingAndBillScreen(
    preselectedPropertyId: String?,
    preselectedUnitId: String?,
    preselectedTenancyId: String?,
    state: RentBillBookUiState,
    viewModel: RentBillBookViewModel,
    onBack: () -> Unit,
    onBillGenerated: (String) -> Unit,
    onEditProperty: ((String) -> Unit)? = null
) {
    val context = LocalContext.current
    val activeTenancies = remember(state.tenancies) {
        state.tenancies.filter { it.tenancyStatus == "ACTIVE" }
    }
    val initialTenancy = remember(activeTenancies, preselectedTenancyId, preselectedUnitId, preselectedPropertyId) {
        activeTenancies.firstOrNull { !preselectedTenancyId.isNullOrBlank() && it.tenancyId == preselectedTenancyId }
            ?: activeTenancies.firstOrNull { !preselectedUnitId.isNullOrBlank() && it.unitId == preselectedUnitId }
            ?: activeTenancies.firstOrNull { !preselectedPropertyId.isNullOrBlank() && it.propertyId == preselectedPropertyId }
            ?: activeTenancies.firstOrNull()
    }

    var selectedPropertyId by rememberSaveable(initialTenancy?.propertyId) {
        mutableStateOf(
            preselectedPropertyId?.takeIf { id -> state.properties.any { it.propertyId == id } }
                ?: initialTenancy?.propertyId
                ?: state.properties.firstOrNull()?.propertyId.orEmpty()
        )
    }
    var selectedTenancyId by rememberSaveable(initialTenancy?.tenancyId) {
        mutableStateOf(initialTenancy?.tenancyId.orEmpty())
    }
    var showPropertyMenu by remember { mutableStateOf(false) }
    var showRoomMenu by remember { mutableStateOf(false) }

    val tenanciesForProperty = remember(activeTenancies, selectedPropertyId) {
        activeTenancies.filter { it.propertyId == selectedPropertyId }
    }
    LaunchedEffect(selectedPropertyId, tenanciesForProperty) {
        if (tenanciesForProperty.none { it.tenancyId == selectedTenancyId }) {
            selectedTenancyId = tenanciesForProperty.firstOrNull()?.tenancyId.orEmpty()
        }
    }

    val selectedProperty = remember(state.properties, selectedPropertyId) {
        state.properties.firstOrNull { it.propertyId == selectedPropertyId }
    }
    val selectedTenancy = remember(activeTenancies, selectedTenancyId) {
        activeTenancies.firstOrNull { it.tenancyId == selectedTenancyId }
    }
    val selectedUnit = remember(state.units, selectedTenancy) {
        selectedTenancy?.let { tcy -> state.units.firstOrNull { it.unitId == tcy.unitId } }
    }
    val selectedTenant = remember(state.tenants, selectedTenancy) {
        selectedTenancy?.let { tcy -> state.tenants.firstOrNull { it.tenantId == tcy.tenantId } }
    }

    // Independent room bills & readings strictly scoped to selectedTenancy.tenancyId
    val tenancyBills = remember(state.bills, selectedTenancyId) {
        state.bills.filter { it.tenancyId == selectedTenancyId }
    }
    val tenancyReadings = remember(state.meterReadings, selectedTenancyId) {
        state.meterReadings.filter { it.tenancyId == selectedTenancyId }
    }

    val suggestedPeriod = remember(selectedTenancy, tenancyBills, tenancyReadings) {
        if (selectedTenancy == null) {
            null
        } else {
            val eligible = BillingEngine.eligiblePeriodsForTenancy(
                tenancy = selectedTenancy,
                bills = tenancyBills,
                readings = tenancyReadings
            )
            val nextUnbilled = eligible.firstOrNull { it.existingBillId == null }
            if (nextUnbilled != null) {
                nextUnbilled.startDate to nextUnbilled.billingPeriodEnd
            } else {
                val latestEnd = tenancyBills.maxOfOrNull { it.billingPeriodEnd }
                val startIso = if (!latestEnd.isNullOrBlank()) {
                    DateUtils.addDays(latestEnd, 1)
                } else {
                    selectedTenancy.moveInDate
                }
                val endAnniv = DateUtils.anniversaryDate(startIso, 1)
                startIso to DateUtils.addDays(endAnniv, -1)
            }
        }
    }

    // Period mode: "SUGGESTED", "CUSTOM", or "SEPARATE_MONTHLY"
    var periodMode by rememberSaveable { mutableStateOf("SUGGESTED") }
    var customStartDate by rememberSaveable(selectedTenancyId) {
        mutableStateOf(suggestedPeriod?.first ?: DateUtils.todayIso())
    }
    var customEndDate by rememberSaveable(selectedTenancyId) {
        mutableStateOf(suggestedPeriod?.second ?: DateUtils.todayIso())
    }
    var readingDate by rememberSaveable { mutableStateOf(DateUtils.todayIso()) }

    val autoPreviousReading = remember(selectedTenancy, tenancyReadings) {
        val latest = tenancyReadings.maxWithOrNull(
            compareBy<com.thecorporatedeveloper.rentbillbook.core.database.MeterReadingEntity> { it.readingDate }
                .thenBy { it.createdAt }
        )
        latest?.currentReading ?: selectedTenancy?.initialMeterReading ?: 0L
    }

    var allowEditPrevious by rememberSaveable(selectedTenancyId) { mutableStateOf(false) }
    var previousReadingText by rememberSaveable(selectedTenancyId, autoPreviousReading) {
        mutableStateOf(autoPreviousReading.toString())
    }
    var currentReadingText by rememberSaveable(selectedTenancyId) { mutableStateOf("") }
    var useCustomRentOverride by rememberSaveable(selectedTenancyId) { mutableStateOf(false) }
    var customRentOverrideText by rememberSaveable(selectedTenancyId) { mutableStateOf("") }
    var photoUriString by rememberSaveable { mutableStateOf<String?>(null) }
    var photoFileName by rememberSaveable { mutableStateOf<String?>(null) }
    var isSubmitting by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    // Separate monthly mode readings map (monthStartIso -> currentReadingText)
    val splitMonthReadings = remember { mutableStateMapOf<String, String>() }

    LaunchedEffect(suggestedPeriod, selectedTenancyId) {
        if (suggestedPeriod != null) {
            customStartDate = suggestedPeriod.first
            customEndDate = suggestedPeriod.second
        }
        previousReadingText = autoPreviousReading.toString()
        currentReadingText = ""
        errorMessage = null
        splitMonthReadings.clear()
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            photoUriString = uri.toString()
            photoFileName = "meter_${DateUtils.todayIso()}.jpg"
        }
    }

    val activePeriodStart = if (periodMode == "SUGGESTED" && suggestedPeriod != null) {
        suggestedPeriod.first
    } else {
        customStartDate
    }
    val activePeriodEnd = if (periodMode == "SUGGESTED" && suggestedPeriod != null) {
        suggestedPeriod.second
    } else {
        customEndDate
    }

    val isPeriodValid = remember(activePeriodStart, activePeriodEnd) {
        runCatching {
            val s = LocalDate.parse(activePeriodStart.take(10))
            val e = LocalDate.parse(activePeriodEnd.take(10))
            !e.isBefore(s)
        }.getOrDefault(false)
    }

    val hasOverlap = remember(tenancyBills, activePeriodStart, activePeriodEnd, isPeriodValid) {
        if (!isPeriodValid) false
        else BillingEngine.hasOverlappingBillPeriod(tenancyBills, activePeriodStart, activePeriodEnd)
    }

    val effectiveRatePaise = remember(selectedProperty, selectedUnit, selectedTenancy, state.rateHistory, readingDate) {
        if (selectedProperty == null || selectedUnit == null || selectedTenancy == null) {
            0L
        } else {
            val fallbackUnit = selectedUnit.electricityRatePaise.takeIf { it > 0L }
                ?: selectedTenancy.electricityRatePaise
            BillingEngine.resolveEffectiveRatePaise(
                propertyId = selectedProperty.propertyId,
                unitId = selectedUnit.unitId,
                asOfDateIso = readingDate,
                rateHistory = state.rateHistory,
                unitFallbackRatePaise = fallbackUnit,
                propertyDefaultRatePaise = selectedProperty.defaultElectricityRatePaise
            )
        }
    }

    val rentBreakdown = remember(selectedTenancy, activePeriodStart, activePeriodEnd, isPeriodValid) {
        if (selectedTenancy == null || !isPeriodValid) {
            null
        } else {
            BillingEngine.calculateCustomPeriodRentPaise(
                monthlyRentPaise = selectedTenancy.monthlyRentPaise,
                periodStart = activePeriodStart,
                periodEnd = activePeriodEnd
            )
        }
    }

    val computedRentPaise = if (useCustomRentOverride && customRentOverrideText.isNotBlank()) {
        MoneyFormatter.parseRupeesToPaise(customRentOverrideText)
            ?: rentBreakdown?.computedRentPaise
            ?: (selectedTenancy?.monthlyRentPaise ?: 0L)
    } else {
        rentBreakdown?.computedRentPaise ?: (selectedTenancy?.monthlyRentPaise ?: 0L)
    }

    val previousVal = previousReadingText.toLongOrNull() ?: autoPreviousReading
    val currentVal = currentReadingText.toLongOrNull()
    val unitsConsumed = if (currentVal != null && currentVal >= previousVal) currentVal - previousVal else 0L
    val electricityAmountPaise = unitsConsumed * effectiveRatePaise
    val independentPreviousOutstandingPaise = remember(tenancyBills, state.allocations) {
        BillingEngine.computeTenancyOutstandingPaise(tenancyBills, state.allocations)
    }
    val totalCurrentChargesPaise = computedRentPaise + electricityAmountPaise
    val totalPayablePaise = totalCurrentChargesPaise + independentPreviousOutstandingPaise

    // Split monthly periods for optional SEPARATE_MONTHLY mode
    val splitMonthlyPeriods = remember(activePeriodStart, activePeriodEnd, isPeriodValid, periodMode) {
        if (periodMode != "SEPARATE_MONTHLY" || !isPeriodValid) {
            emptyList()
        } else {
            runCatching {
                val start = LocalDate.parse(activePeriodStart.take(10))
                val end = LocalDate.parse(activePeriodEnd.take(10))
                val list = mutableListOf<Pair<String, String>>()
                var cursor = start
                var guard = 0
                while (!cursor.isAfter(end) && guard < 24) {
                    val nextStart = cursor.plusMonths(1)
                    val segEnd = minOf(nextStart.minusDays(1), end)
                    list.add(cursor.toString() to segEnd.toString())
                    cursor = segEnd.plusDays(1)
                    guard++
                }
                list
            }.getOrDefault(emptyList())
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("screen_record_reading_and_bill"),
        containerColor = ScreenBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            RbbFormHeaderBanner(
                title = stringResource(R.string.reading_and_bill_title),
                subtitle = stringResource(R.string.reading_and_bill_subtitle),
                illustrationRes = R.drawable.ill_payments_banner,
                onBack = onBack
            )
        },
        bottomBar = {
            if (selectedTenancy != null) {
                RbbBottomFormCtaBar {
                    if (!errorMessage.isNullOrBlank()) {
                        Text(
                            text = errorMessage!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusRed,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                    }
                    RbbPrimaryButton(
                        text = if (periodMode == "SEPARATE_MONTHLY") {
                            stringResource(R.string.reading_and_bill_generate_multiple_cta, splitMonthlyPeriods.size)
                        } else {
                            stringResource(R.string.reading_and_bill_confirm_cta)
                        },
                        icon = Icons.AutoMirrored.Filled.ReceiptLong,
                        enabled = !isSubmitting && isPeriodValid && !hasOverlap && (
                            if (periodMode == "SEPARATE_MONTHLY") {
                                splitMonthlyPeriods.isNotEmpty()
                            } else {
                                currentVal != null && currentVal >= previousVal
                            }
                            ),
                        testTag = "reading_and_bill_confirm_btn",
                        onClick = {
                            if (selectedProperty == null || selectedUnit == null) return@RbbPrimaryButton
                            if (!isPeriodValid) {
                                errorMessage = "End date must be on or after start date."
                                return@RbbPrimaryButton
                            }
                            if (hasOverlap) {
                                errorMessage = "A bill already overlaps this billing period for this room."
                                return@RbbPrimaryButton
                            }
                            errorMessage = null
                            isSubmitting = true
                            if (periodMode == "SEPARATE_MONTHLY") {
                                var runningPrev = previousVal
                                val entries = mutableListOf<MonthlySplitReadingEntry>()
                                for ((sIso, eIso) in splitMonthlyPeriods) {
                                    val c = splitMonthReadings[sIso]?.toLongOrNull()
                                    if (c == null || c < runningPrev) {
                                        isSubmitting = false
                                        errorMessage = "Please enter valid increasing meter readings for every month."
                                        return@RbbPrimaryButton
                                    }
                                    entries.add(
                                        MonthlySplitReadingEntry(
                                            periodStart = sIso,
                                            periodEnd = eIso,
                                            previousReading = runningPrev,
                                            currentReading = c,
                                            readingDate = eIso
                                        )
                                    )
                                    runningPrev = c
                                }
                                viewModel.generateSeparateMonthlyBillsWithReadings(
                                    propertyId = selectedProperty.propertyId,
                                    unitId = selectedUnit.unitId,
                                    tenancyId = selectedTenancy.tenancyId,
                                    entries = entries
                                ) { res ->
                                    isSubmitting = false
                                    res.onSuccess { createdBills ->
                                        val firstId = createdBills.lastOrNull()?.billId
                                        if (firstId != null) {
                                            viewModel.showMessage("Generated ${createdBills.size} monthly bills.")
                                            onBillGenerated(firstId)
                                        } else {
                                            onBack()
                                        }
                                    }.onFailure { err ->
                                        errorMessage = err.message ?: "Unable to generate monthly bills."
                                    }
                                }
                            } else {
                                val enteredCurrent = currentVal ?: run {
                                    isSubmitting = false
                                    errorMessage = "Enter current meter reading."
                                    return@RbbPrimaryButton
                                }
                                viewModel.recordReadingAndGenerateBill(
                                    propertyId = selectedProperty.propertyId,
                                    unitId = selectedUnit.unitId,
                                    tenancyId = selectedTenancy.tenancyId,
                                    periodStart = activePeriodStart,
                                    periodEnd = activePeriodEnd,
                                    previousReadingOverride = if (allowEditPrevious) previousVal else null,
                                    currentReading = enteredCurrent,
                                    readingDate = readingDate,
                                    rentAmountOverridePaise = if (useCustomRentOverride) computedRentPaise else null,
                                    photoUriString = photoUriString,
                                    photoFileName = photoFileName
                                ) { res ->
                                    isSubmitting = false
                                    res.onSuccess { (_, bill) ->
                                        viewModel.showMessage("Reading saved and bill ${bill.billNumber} generated.")
                                        onBillGenerated(bill.billId)
                                    }.onFailure { err ->
                                        errorMessage = err.message ?: "Failed to record reading and generate bill."
                                    }
                                }
                            }
                        }
                    )
                }
            }
        }
    ) { innerPadding ->
        if (activeTenancies.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                RbbEmptyState(
                    icon = Icons.Filled.MeetingRoom,
                    title = stringResource(R.string.reading_and_bill_no_active_title),
                    subtitle = stringResource(R.string.reading_and_bill_no_active_subtitle)
                )
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(ScreenBackground)
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Steps 1–3: Property, Room & Tenant Selection
            item {
                RbbCard {
                    Text(
                        text = stringResource(R.string.reading_and_bill_step_room),
                        style = MaterialTheme.typography.titleSmall,
                        color = NavyPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(10.dp))

                    // Property picker
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Surface(
                            onClick = { showPropertyMenu = true },
                            shape = RoundedCornerShape(12.dp),
                            color = ScreenBackground,
                            border = BorderStroke(1.dp, BorderSubtle),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("unified_property_picker")
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Filled.Apartment, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = selectedProperty?.propertyName ?: stringResource(R.string.label_select_property),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, tint = TextSecondary)
                            }
                        }
                        DropdownMenu(expanded = showPropertyMenu, onDismissRequest = { showPropertyMenu = false }) {
                            state.properties.forEach { prop ->
                                DropdownMenuItem(
                                    text = { Text(prop.propertyName) },
                                    onClick = {
                                        selectedPropertyId = prop.propertyId
                                        showPropertyMenu = false
                                    }
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    // Room / Tenancy picker
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Surface(
                            onClick = { showRoomMenu = true },
                            shape = RoundedCornerShape(12.dp),
                            color = ScreenBackground,
                            border = BorderStroke(1.dp, BorderSubtle),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("unified_room_picker")
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Filled.MeetingRoom, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = if (selectedUnit != null && selectedTenant != null) {
                                            "${selectedUnit.unitName} — ${selectedTenant.fullName}"
                                        } else {
                                            stringResource(R.string.reading_and_bill_select_room)
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, tint = TextSecondary)
                            }
                        }
                        DropdownMenu(expanded = showRoomMenu, onDismissRequest = { showRoomMenu = false }) {
                            tenanciesForProperty.forEach { tcy ->
                                val u = state.units.firstOrNull { it.unitId == tcy.unitId }
                                val t = state.tenants.firstOrNull { it.tenantId == tcy.tenantId }
                                DropdownMenuItem(
                                    text = {
                                        Text("${u?.unitName ?: tcy.unitId} — ${t?.fullName ?: tcy.tenantId}")
                                    },
                                    onClick = {
                                        selectedTenancyId = tcy.tenancyId
                                        showRoomMenu = false
                                    }
                                )
                            }
                        }
                    }

                    if (selectedTenancy != null && selectedUnit != null && selectedTenant != null) {
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = IceBlueSurface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                RbbKeyValueRow(
                                    label = stringResource(R.string.label_tenant_name),
                                    value = selectedTenant.fullName,
                                    boldValue = true
                                )
                                RbbKeyValueRow(
                                    label = stringResource(R.string.label_monthly_rent),
                                    value = MoneyFormatter.formatPaise(selectedTenancy.monthlyRentPaise)
                                )
                                RbbKeyValueRow(
                                    label = stringResource(R.string.label_property_electricity_rate),
                                    value = "${MoneyFormatter.formatPaise(effectiveRatePaise)} / unit"
                                )
                            }
                        }
                    }
                }
            }

            // Step 4: Billing Period (Suggested / Custom / Separate Monthly)
            if (selectedTenancy != null) {
                item {
                    RbbCard {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.CalendarMonth, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(20.dp))
                            Text(
                                text = stringResource(R.string.reading_and_bill_step_period),
                                style = MaterialTheme.typography.titleSmall,
                                color = NavyPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        RbbFilterChipsRow(
                            options = listOf(
                                "SUGGESTED" to stringResource(R.string.period_mode_suggested),
                                "CUSTOM" to stringResource(R.string.period_mode_custom),
                                "SEPARATE_MONTHLY" to stringResource(R.string.period_mode_separate_monthly)
                            ),
                            selectedKey = periodMode,
                            onSelect = { periodMode = it }
                        )

                        Spacer(Modifier.height(12.dp))

                        if (periodMode == "SUGGESTED" && suggestedPeriod != null) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = SoftGreenSurface,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = StatusGreen, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = "${DateUtils.formatDisplayDate(suggestedPeriod.first)} → ${DateUtils.formatDisplayDate(suggestedPeriod.second)}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = NavyPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                RbbDatePickerField(
                                    label = stringResource(R.string.label_period_start_date),
                                    isoDate = customStartDate,
                                    onDateSelected = { customStartDate = it },
                                    required = true,
                                    testTag = "custom_period_start_picker",
                                    modifier = Modifier.weight(1f)
                                )
                                RbbDatePickerField(
                                    label = stringResource(R.string.label_period_end_date),
                                    isoDate = customEndDate,
                                    onDateSelected = { customEndDate = it },
                                    required = true,
                                    testTag = "custom_period_end_picker",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (rentBreakdown != null && periodMode == "CUSTOM") {
                                Spacer(Modifier.height(8.dp))
                                val monthCountLabel = if (rentBreakdown.fullMonths == 1) {
                                    stringResource(R.string.label_billing_month_singular)
                                } else {
                                    stringResource(R.string.label_billing_months_plural, rentBreakdown.fullMonths)
                                }
                                Text(
                                    text = stringResource(
                                        R.string.label_billing_months_calc,
                                        monthCountLabel,
                                        MoneyFormatter.formatPaise(selectedTenancy.monthlyRentPaise),
                                        MoneyFormatter.formatPaise(rentBreakdown.computedRentPaise)
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = BrandBlue,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.testTag("custom_period_rent_formula")
                                )
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = stringResource(R.string.custom_rent_override_toggle),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextPrimary
                                    )
                                    Switch(
                                        checked = useCustomRentOverride,
                                        onCheckedChange = { enabled ->
                                            useCustomRentOverride = enabled
                                            if (enabled && customRentOverrideText.isBlank()) {
                                                customRentOverrideText = MoneyFormatter.paiseToEditableRupees(rentBreakdown.computedRentPaise)
                                            }
                                        }
                                    )
                                }
                                if (useCustomRentOverride) {
                                    Spacer(Modifier.height(6.dp))
                                    RbbAmountField(
                                        label = stringResource(R.string.label_custom_rent_amount),
                                        value = customRentOverrideText,
                                        onValueChange = { customRentOverrideText = it },
                                        testTag = "custom_rent_override_input"
                                    )
                                }
                            }
                        }

                        if (hasOverlap) {
                            Spacer(Modifier.height(10.dp))
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = SoftRedSurface,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Filled.Warning, contentDescription = null, tint = StatusRed, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = stringResource(R.string.error_overlapping_bill_period),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = StatusRed,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                }

                // Steps 5–7: Electricity Meter Reading(s)
                item {
                    RbbCard {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.ElectricMeter, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(20.dp))
                            Text(
                                text = stringResource(R.string.reading_and_bill_step_reading),
                                style = MaterialTheme.typography.titleSmall,
                                color = NavyPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(Modifier.height(10.dp))

                        if (periodMode == "SEPARATE_MONTHLY") {
                            Text(
                                text = stringResource(R.string.separate_monthly_readings_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            Spacer(Modifier.height(10.dp))
                            var prevDisplay = previousVal
                            splitMonthlyPeriods.forEachIndexed { idx, (sIso, eIso) ->
                                val valText = splitMonthReadings[sIso] ?: ""
                                val parsed = valText.toLongOrNull()
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 6.dp)
                                ) {
                                    Text(
                                        text = "${idx + 1}. ${DateUtils.formatDisplayDate(sIso)} → ${DateUtils.formatDisplayDate(eIso)} (Prev: $prevDisplay)",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = NavyPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    RbbIntegerField(
                                        label = stringResource(R.string.label_current_reading),
                                        value = valText,
                                        onValueChange = { splitMonthReadings[sIso] = it },
                                        placeholder = "≥ $prevDisplay",
                                        required = true,
                                        testTag = "split_reading_input_$idx"
                                    )
                                }
                                if (parsed != null && parsed >= prevDisplay) {
                                    prevDisplay = parsed
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.label_previous_reading_auto, autoPreviousReading),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = stringResource(R.string.action_edit),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Switch(
                                        checked = allowEditPrevious,
                                        onCheckedChange = {
                                            allowEditPrevious = it
                                            if (!it) previousReadingText = autoPreviousReading.toString()
                                        }
                                    )
                                }
                            }
                            if (allowEditPrevious) {
                                Spacer(Modifier.height(8.dp))
                                RbbIntegerField(
                                    label = stringResource(R.string.label_previous_reading),
                                    value = previousReadingText,
                                    onValueChange = { previousReadingText = it },
                                    required = true,
                                    testTag = "unified_prev_reading_input"
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            RbbIntegerField(
                                label = stringResource(R.string.label_current_reading),
                                value = currentReadingText,
                                onValueChange = { currentReadingText = it },
                                placeholder = "≥ $previousVal",
                                required = true,
                                testTag = "unified_curr_reading_input"
                            )
                            Spacer(Modifier.height(10.dp))
                            RbbDatePickerField(
                                label = stringResource(R.string.label_reading_date),
                                isoDate = readingDate,
                                onDateSelected = { readingDate = it },
                                required = true,
                                testTag = "unified_reading_date_picker"
                            )
                            Spacer(Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = {
                                    photoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("unified_attach_meter_photo_btn"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (photoUriString != null) {
                                        stringResource(R.string.meter_photo_attached)
                                    } else {
                                        stringResource(R.string.action_attach_meter_photo)
                                    }
                                )
                            }

                            // Automatic electricity calculation summary
                            if (currentVal != null && currentVal >= previousVal) {
                                Spacer(Modifier.height(12.dp))
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = IceBlueSurface,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(Icons.Filled.Bolt, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(18.dp))
                                            Text(
                                                text = stringResource(R.string.reading_and_bill_electricity_calc),
                                                style = MaterialTheme.typography.titleSmall,
                                                color = NavyPrimary,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        Spacer(Modifier.height(6.dp))
                                        RbbKeyValueRow(
                                            label = stringResource(R.string.label_units_consumed),
                                            value = "$unitsConsumed units"
                                        )
                                        RbbKeyValueRow(
                                            label = stringResource(R.string.label_electricity_rate),
                                            value = "${MoneyFormatter.formatPaise(effectiveRatePaise)} / unit"
                                        )
                                        RbbKeyValueRow(
                                            label = stringResource(R.string.label_electricity_amount),
                                            value = MoneyFormatter.formatPaise(electricityAmountPaise),
                                            valueColor = NavyPrimary,
                                            boldValue = true
                                        )
                                    }
                                }
                            } else if (currentVal != null && currentVal < previousVal) {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = stringResource(R.string.error_current_reading_less_than_previous, previousVal),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StatusRed
                                )
                            }
                        }
                    }
                }

                // Step 8: Live Bill Preview Card
                if (periodMode != "SEPARATE_MONTHLY") {
                    item {
                        RbbCard {
                            Text(
                                text = stringResource(R.string.reading_and_bill_live_preview),
                                style = MaterialTheme.typography.titleMedium,
                                color = NavyPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(8.dp))
                            RbbKeyValueRow(
                                label = stringResource(R.string.label_billing_period),
                                value = "${DateUtils.formatDisplayDate(activePeriodStart)} – ${DateUtils.formatDisplayDate(activePeriodEnd)}"
                            )
                            val rentPreviewValue = if (!useCustomRentOverride && rentBreakdown != null && rentBreakdown.fullMonths > 0) {
                                val monthsLabel = if (rentBreakdown.fullMonths == 1) {
                                    stringResource(R.string.label_billing_month_singular)
                                } else {
                                    stringResource(R.string.label_billing_months_plural, rentBreakdown.fullMonths)
                                }
                                stringResource(
                                    R.string.label_billing_months_calc,
                                    monthsLabel,
                                    MoneyFormatter.formatPaise(selectedTenancy.monthlyRentPaise),
                                    MoneyFormatter.formatPaise(computedRentPaise)
                                )
                            } else {
                                MoneyFormatter.formatPaise(computedRentPaise)
                            }
                            RbbKeyValueRow(
                                label = stringResource(R.string.label_rent_charges),
                                value = rentPreviewValue
                            )
                            RbbKeyValueRow(
                                label = stringResource(R.string.label_electricity_charges),
                                value = MoneyFormatter.formatPaise(electricityAmountPaise)
                            )
                            RbbKeyValueRow(
                                label = stringResource(R.string.label_room_previous_outstanding),
                                value = MoneyFormatter.formatPaise(independentPreviousOutstandingPaise),
                                valueColor = if (independentPreviousOutstandingPaise > 0L) StatusOrange else StatusGreen
                            )
                            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = DividerLight)
                            RbbKeyValueRow(
                                label = stringResource(R.string.label_total_payable),
                                value = MoneyFormatter.formatPaise(totalPayablePaise),
                                valueColor = NavyPrimary,
                                boldValue = true
                            )
                        }
                    }
                }
            }
        }
    }
}
