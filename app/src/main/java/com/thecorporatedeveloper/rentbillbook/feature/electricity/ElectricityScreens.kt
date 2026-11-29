package com.thecorporatedeveloper.rentbillbook.feature.electricity

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.thecorporatedeveloper.rentbillbook.R
import com.thecorporatedeveloper.rentbillbook.core.common.AttachmentStorageManager
import com.thecorporatedeveloper.rentbillbook.core.common.DateUtils
import com.thecorporatedeveloper.rentbillbook.core.common.MediaHelper
import com.thecorporatedeveloper.rentbillbook.core.common.MeterOcrExtractor
import com.thecorporatedeveloper.rentbillbook.core.common.MeterOcrResult
import com.thecorporatedeveloper.rentbillbook.core.common.MoneyFormatter
import com.thecorporatedeveloper.rentbillbook.core.common.rememberCameraCaptureController
import com.thecorporatedeveloper.rentbillbook.core.database.MeterReadingEntity
import com.thecorporatedeveloper.rentbillbook.core.database.TenancyEntity
import com.thecorporatedeveloper.rentbillbook.core.database.UnitEntity
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbAmountField
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbBottomFormCtaBar
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbCard
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbDatePickerField
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbEmptyState
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbFilterChipsRow
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbFormHeaderBanner
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbIntegerField
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbKeyValueRow
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbOutlinedButton
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbPrimaryButton
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbTopBar
import com.thecorporatedeveloper.rentbillbook.core.designsystem.StatusPill
import com.thecorporatedeveloper.rentbillbook.core.reminder.ReminderEngine
import com.thecorporatedeveloper.rentbillbook.domain.model.BillingPeriod
import com.thecorporatedeveloper.rentbillbook.domain.usecase.BillingEngine
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookUiState
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookViewModel
import com.thecorporatedeveloper.rentbillbook.feature.tenants.formatFileSize
import com.thecorporatedeveloper.rentbillbook.ui.theme.BorderSubtle
import com.thecorporatedeveloper.rentbillbook.ui.theme.BrandBlue
import com.thecorporatedeveloper.rentbillbook.ui.theme.IceBlueSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.LightBlueCard
import com.thecorporatedeveloper.rentbillbook.ui.theme.NavyPrimary
import com.thecorporatedeveloper.rentbillbook.ui.theme.ScreenBackground
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftBeige
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftGreenSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftOrangeSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftPurpleSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftRedSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusGreen
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusOrange
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusPurple
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusRed
import com.thecorporatedeveloper.rentbillbook.ui.theme.SurfaceWhite
import com.thecorporatedeveloper.rentbillbook.ui.theme.TextMuted
import com.thecorporatedeveloper.rentbillbook.ui.theme.TextPrimary
import com.thecorporatedeveloper.rentbillbook.ui.theme.TextSecondary
import kotlinx.coroutines.launch

private data class UnitPeriodReadingRow(
    val tenancy: TenancyEntity,
    val unit: UnitEntity,
    val targetPeriod: BillingPeriod?,
    val reading: MeterReadingEntity?,
    val completedPeriodCount: Int
)

/**
 * Screen 17: Electricity Reading List
 */
@Composable
fun ElectricityReadingListScreen(
    initialPropertyId: String?,
    state: RentBillBookUiState,
    onBack: () -> Unit,
    onRecordReading: (String?, String?) -> Unit,
    onOpenReadingDetails: (String) -> Unit,
    onOpenRateSettings: (String?) -> Unit
) {
    var selectedPropertyId by remember(initialPropertyId, state.properties) {
        mutableStateOf(initialPropertyId ?: state.properties.firstOrNull()?.propertyId ?: "")
    }
    var filter by remember { mutableStateOf("ALL") }
    var showPropMenu by remember { mutableStateOf(false) }

    val selectedProperty = state.properties.firstOrNull { it.propertyId == selectedPropertyId }
    val activeTenancies = remember(state.tenancies, selectedPropertyId) {
        state.tenancies.filter {
            it.tenancyStatus == "ACTIVE" && (selectedPropertyId.isBlank() || it.propertyId == selectedPropertyId)
        }
    }
    val unitsById = remember(state.units) { state.units.associateBy { it.unitId } }
    val tenantsById = remember(state.tenants) { state.tenants.associateBy { it.tenantId } }
    val readingsById = remember(state.meterReadings) { state.meterReadings.associateBy { it.readingId } }

    val unitRows = remember(activeTenancies, state.bills, state.meterReadings, unitsById, readingsById) {
        activeTenancies.mapNotNull { tcy ->
            val u = unitsById[tcy.unitId] ?: return@mapNotNull null
            if (!u.meterApplicable) return@mapNotNull null
            val eligiblePeriods = BillingEngine.eligiblePeriodsForTenancy(
                tenancy = tcy,
                bills = state.bills,
                readings = state.meterReadings
            )
            val targetPeriod = eligiblePeriods.firstOrNull { !it.hasExistingReading }
                ?: eligiblePeriods.lastOrNull()
            val reading = targetPeriod?.existingReadingId?.let { readingsById[it] }
            UnitPeriodReadingRow(
                tenancy = tcy,
                unit = u,
                targetPeriod = targetPeriod,
                reading = reading,
                completedPeriodCount = eligiblePeriods.size
            )
        }
    }

    val filtered = remember(unitRows, filter) {
        when (filter) {
            "RECORDED" -> unitRows.filter { it.targetPeriod != null && it.reading != null }
            "PENDING" -> unitRows.filter { it.targetPeriod != null && it.reading == null }
            else -> unitRows
        }
    }

    Scaffold(
        containerColor = ScreenBackground,
        topBar = {
            RbbTopBar(
                title = stringResource(R.string.electricity_title),
                subtitle = selectedProperty?.propertyName,
                onBack = onBack,
                actions = {
                    IconButton(
                        onClick = { onOpenRateSettings(selectedPropertyId.ifBlank { null }) },
                        modifier = Modifier.testTag("manage_rates_btn")
                    ) {
                        Icon(Icons.Filled.Tune, contentDescription = "Electricity rates", tint = NavyPrimary)
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.weight(1f)) {
                    RbbCard(onClick = { showPropMenu = true }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Apartment, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                selectedProperty?.propertyName ?: "All Properties",
                                style = MaterialTheme.typography.labelLarge,
                                color = TextPrimary,
                                maxLines = 1,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    DropdownMenu(expanded = showPropMenu, onDismissRequest = { showPropMenu = false }) {
                        DropdownMenuItem(
                            text = { Text("All Properties") },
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

            Spacer(Modifier.height(8.dp))
            RbbCard(containerColor = IceBlueSurface) {
                Text(
                    "Periods follow each tenant's move-in anniversary. Completed unrecorded periods appear as Pending.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NavyPrimary
                )
            }

            Spacer(Modifier.height(10.dp))
            RbbFilterChipsRow(
                options = listOf(
                    "ALL" to "All (${unitRows.size})",
                    "PENDING" to "Pending (${unitRows.count { it.targetPeriod != null && it.reading == null }})",
                    "RECORDED" to "Recorded (${unitRows.count { it.targetPeriod != null && it.reading != null }})"
                ),
                selectedKey = filter,
                onSelect = { filter = it }
            )
            Spacer(Modifier.height(12.dp))

            if (filtered.isEmpty()) {
                RbbEmptyState(
                    icon = Icons.Filled.Bolt,
                    title = "No Meter Readings",
                    subtitle = "Occupied units with electricity meters appear here once their move-in billing period completes.",
                    actionLabel = stringResource(R.string.record_reading_title),
                    onAction = { onRecordReading(selectedPropertyId.ifBlank { null }, null) }
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filtered, key = { it.unit.unitId }) { row ->
                        val tcy = row.tenancy
                        val unit = row.unit
                        val reading = row.reading
                        val targetPeriod = row.targetPeriod
                        val tenant = tenantsById[tcy.tenantId]
                        RbbCard(
                            onClick = {
                                if (reading != null) onOpenReadingDetails(reading.readingId)
                                else onRecordReading(unit.propertyId, unit.unitId)
                            },
                            modifier = Modifier.testTag("reading_unit_card_${unit.unitId}")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            when {
                                                reading != null -> SoftGreenSurface
                                                targetPeriod != null -> SoftOrangeSurface
                                                else -> IceBlueSurface
                                            }
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Filled.Bolt,
                                        contentDescription = null,
                                        tint = when {
                                            reading != null -> StatusGreen
                                            targetPeriod != null -> StatusOrange
                                            else -> BrandBlue
                                        }
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(unit.unitName, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                    Text(tenant?.fullName ?: "Tenant", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                    when {
                                        targetPeriod == null -> {
                                            val firstEnd = DateUtils.anniversaryDate(tcy.moveInDate, 1)
                                            Text(
                                                "First period ends ${DateUtils.formatDisplayDate(firstEnd)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = BrandBlue
                                            )
                                        }
                                        reading != null -> {
                                            Text(
                                                "${targetPeriod.displayLabel} • ${reading.previousReading} → ${reading.currentReading} (${reading.unitsConsumed} units)",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = BrandBlue
                                            )
                                        }
                                        else -> {
                                            Text(
                                                "Period: ${targetPeriod.displayLabel} • Tap to record",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = StatusOrange
                                            )
                                        }
                                    }
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    when {
                                        reading != null -> {
                                            Text(
                                                MoneyFormatter.formatRupees(reading.electricityAmountPaise),
                                                style = MaterialTheme.typography.titleSmall,
                                                color = NavyPrimary,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Spacer(Modifier.height(4.dp))
                                            StatusPill("Recorded", SoftGreenSurface, StatusGreen)
                                        }
                                        targetPeriod != null -> {
                                            StatusPill("Pending", SoftOrangeSurface, StatusOrange)
                                        }
                                        else -> {
                                            StatusPill("Upcoming", IceBlueSurface, BrandBlue)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            RbbPrimaryButton(
                text = "+ ${stringResource(R.string.record_reading_title)}",
                icon = Icons.Filled.Bolt,
                onClick = { onRecordReading(selectedPropertyId.ifBlank { null }, null) },
                testTag = "record_reading_bottom_btn"
            )
            Spacer(Modifier.height(12.dp))
        }
    }
}

/**
 * Screen 18: Record Electricity Reading
 */
@Composable
fun RecordReadingScreen(
    preselectedPropertyId: String?,
    preselectedUnitId: String?,
    state: RentBillBookUiState,
    viewModel: RentBillBookViewModel,
    onBack: () -> Unit,
    onSaved: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val readingFocusRequester = remember { FocusRequester() }

    val occupiedUnits = remember(state.units, state.tenancies) {
        val activeUnitIds = state.tenancies.filter { it.tenancyStatus == "ACTIVE" }.map { it.unitId }.toSet()
        state.units.filter { it.unitId in activeUnitIds && it.meterApplicable }
    }
    val propsById = remember(state.properties) { state.properties.associateBy { it.propertyId } }
    val tenantsById = remember(state.tenants) { state.tenants.associateBy { it.tenantId } }

    var selectedUnitId by remember(preselectedUnitId, occupiedUnits) {
        mutableStateOf(
            preselectedUnitId
                ?: occupiedUnits.firstOrNull { preselectedPropertyId == null || it.propertyId == preselectedPropertyId }?.unitId
                ?: occupiedUnits.firstOrNull()?.unitId
                ?: ""
        )
    }
    val selectedUnit = occupiedUnits.firstOrNull { it.unitId == selectedUnitId }
    val activeTenancy = selectedUnit?.let { u ->
        state.tenancies.firstOrNull { it.unitId == u.unitId && it.tenancyStatus == "ACTIVE" }
    }
    val activeTenant = activeTenancy?.let { tenantsById[it.tenantId] }

    val eligiblePeriods = remember(activeTenancy, state.bills, state.meterReadings) {
        if (activeTenancy == null) emptyList()
        else BillingEngine.eligiblePeriodsForTenancy(
            tenancy = activeTenancy,
            bills = state.bills,
            readings = state.meterReadings
        ).asReversed()
    }

    var selectedPeriodStart by remember(selectedUnitId, eligiblePeriods) {
        val defaultPeriod = eligiblePeriods.firstOrNull { !it.hasExistingReading } ?: eligiblePeriods.firstOrNull()
        mutableStateOf(defaultPeriod?.startDate ?: "")
    }
    val selectedPeriod = eligiblePeriods.firstOrNull { it.startDate == selectedPeriodStart }
        ?: eligiblePeriods.firstOrNull()

    val previousReading = remember(selectedUnitId, selectedPeriod?.startDate, state.meterReadings, activeTenancy) {
        if (activeTenancy != null && selectedPeriod != null) {
            ReminderEngine.resolvePreviousReadingForPeriod(
                tenancy = activeTenancy,
                periodStart = selectedPeriod.startDate,
                existingReadings = state.meterReadings
            )
        } else {
            activeTenancy?.initialMeterReading ?: 0L
        }
    }

    var currentReadingText by remember(selectedUnitId, selectedPeriod?.startDate) { mutableStateOf("") }
    var readingDate by remember(selectedUnitId, selectedPeriod?.startDate) {
        mutableStateOf(selectedPeriod?.endAnniversaryDate ?: DateUtils.todayIso())
    }
    var allowMeterReset by remember(selectedUnitId, selectedPeriod?.startDate) { mutableStateOf(false) }
    var attachedPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var ocrInProgress by remember { mutableStateOf(false) }
    var ocrResult by remember { mutableStateOf<MeterOcrResult?>(null) }
    var ocrStatusNote by remember { mutableStateOf<String?>(null) }
    var showUnitMenu by remember { mutableStateOf(false) }
    var showPeriodMenu by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val effectiveRatePaise = remember(selectedUnit, activeTenancy, readingDate, state.rateHistory) {
        if (selectedUnit == null) 0L
        else BillingEngine.resolveEffectiveRatePaise(
            propertyId = selectedUnit.propertyId,
            unitId = selectedUnit.unitId,
            asOfDateIso = readingDate.ifBlank { DateUtils.todayIso() },
            rateHistory = state.rateHistory,
            unitFallbackRatePaise = activeTenancy?.electricityRatePaise ?: selectedUnit.electricityRatePaise
        )
    }

    fun processMeterImage(uri: Uri) {
        attachedPhotoUri = uri
        ocrInProgress = true
        ocrStatusNote = null
        errorText = null
        scope.launch {
            val res = MeterOcrExtractor.extractFromUri(context, uri, previousReading)
            ocrInProgress = false
            res.onSuccess { extracted ->
                ocrResult = extracted
                val suggested = extracted.suggestedReading
                if (suggested != null) {
                    currentReadingText = suggested.toString()
                    ocrStatusNote = "Detected $suggested Units from meter photo. Please review or adjust before saving."
                } else {
                    ocrStatusNote = "Could not detect meter digits automatically. Please enter the reading manually."
                }
            }.onFailure { err ->
                ocrResult = null
                ocrStatusNote = "OCR unavailable (${err.message ?: "scan error"}). Photo attached — please enter reading manually."
            }
        }
    }

    val cameraCapture = rememberCameraCaptureController(
        prefix = "meter",
        onCaptured = { uri -> processMeterImage(uri) },
        onPermissionDenied = {
            ocrStatusNote = "Camera permission is required to capture meter photos. You can also choose a photo from Gallery."
        }
    )

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) processMeterImage(uri)
    }

    val currentVal = currentReadingText.trim().toLongOrNull()
    val liveCalc = remember(previousReading, currentVal, effectiveRatePaise, allowMeterReset) {
        if (currentVal == null) null
        else BillingEngine.calculateElectricity(previousReading, currentVal, effectiveRatePaise, allowMeterReset).getOrNull()
    }

    Scaffold(
        containerColor = ScreenBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            RbbFormHeaderBanner(
                title = stringResource(R.string.record_reading_title),
                subtitle = stringResource(R.string.subtitle_record_reading),
                illustrationRes = R.drawable.ill_qa_record_reading,
                onBack = onBack,
                bannerTestTag = "record_reading_hero_banner"
            )
        },
        bottomBar = {
            RbbBottomFormCtaBar {
                RbbPrimaryButton(
                    text = stringResource(R.string.action_save_reading),
                    icon = Icons.Filled.CheckCircle,
                    enabled = selectedUnit != null && activeTenancy != null && selectedPeriod != null && !ocrInProgress,
                    onClick = {
                        keyboardController?.hide()
                        focusManager.clearFocus()
                        if (selectedUnit == null || activeTenancy == null) {
                            errorText = "Select an occupied unit with a meter."
                            return@RbbPrimaryButton
                        }
                        if (selectedPeriod == null) {
                            errorText = "No completed billing period is available for this tenancy yet."
                            return@RbbPrimaryButton
                        }
                        if (selectedPeriod.hasExistingReading && !allowMeterReset) {
                            errorText = "Reading already recorded for ${selectedPeriod.displayLabel}. Edit the existing reading instead."
                            return@RbbPrimaryButton
                        }
                        val curr = currentReadingText.trim().toLongOrNull()
                        if (curr == null || curr < 0L) {
                            errorText = "Enter a valid non-negative meter reading."
                            return@RbbPrimaryButton
                        }
                        if (!allowMeterReset && curr < previousReading) {
                            errorText = "Current reading ($curr) cannot be less than previous reading ($previousReading)."
                            return@RbbPrimaryButton
                        }
                        val photoMeta = attachedPhotoUri?.let { MediaHelper.resolveUriMetadata(context, it) }
                        viewModel.recordMeterReadingForPeriodWithPhoto(
                            propertyId = selectedUnit.propertyId,
                            unitId = selectedUnit.unitId,
                            tenancyId = activeTenancy.tenancyId,
                            periodStart = selectedPeriod.startDate,
                            periodEnd = selectedPeriod.billingPeriodEnd,
                            currentReading = curr,
                            readingDate = readingDate.trim(),
                            allowMeterReset = allowMeterReset,
                            photoUriString = attachedPhotoUri?.toString(),
                            photoFileName = photoMeta?.fileName,
                            photoMimeType = photoMeta?.mimeType,
                            photoFileSize = photoMeta?.fileSizeBytes ?: 0L
                        ) { res ->
                            res.onSuccess { saved ->
                                viewModel.showMessage("Meter reading saved (${saved.unitsConsumed} units).")
                                onSaved(saved.readingId)
                            }.onFailure { err ->
                                errorText = err.message ?: "Could not record meter reading"
                            }
                        }
                    },
                    testTag = "save_reading_btn"
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Selected Room / Tenant / Property card
            Column {
                Text("Room & Tenant *", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                Spacer(Modifier.height(6.dp))
                Box {
                    RbbCard(onClick = { if (occupiedUnits.isNotEmpty()) showUnitMenu = true }, containerColor = LightBlueCard) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = SurfaceWhite,
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Filled.MeetingRoom, contentDescription = null, tint = BrandBlue)
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                val propName = selectedUnit?.let { propsById[it.propertyId]?.propertyName } ?: ""
                                Text(
                                    selectedUnit?.unitName ?: "No occupied metered unit",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = NavyPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    if (selectedUnit != null) {
                                        "${activeTenant?.fullName ?: "Tenant"} • $propName"
                                    } else {
                                        "Assign a metered unit to an active tenant first"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = NavyPrimary)
                        }
                    }
                    DropdownMenu(expanded = showUnitMenu, onDismissRequest = { showUnitMenu = false }) {
                        occupiedUnits.forEach { u ->
                            val propName = propsById[u.propertyId]?.propertyName ?: ""
                            DropdownMenuItem(
                                text = { Text("${u.unitName} ($propName)") },
                                onClick = {
                                    selectedUnitId = u.unitId
                                    errorText = null
                                    ocrResult = null
                                    ocrStatusNote = null
                                    showUnitMenu = false
                                }
                            )
                        }
                    }
                }
            }

            // Billing Period selector (move-in cycle anchored)
            Column {
                Text(stringResource(R.string.label_billing_period), style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                Spacer(Modifier.height(6.dp))
                Box {
                    RbbCard(
                        onClick = { if (eligiblePeriods.isNotEmpty()) showPeriodMenu = true },
                        modifier = Modifier.testTag("record_reading_period_selector")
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
                                    Text(
                                        if (selectedPeriod.hasExistingReading) "Already Recorded" else "Pending Reading",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selectedPeriod.hasExistingReading) StatusGreen else StatusOrange,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = TextMuted)
                        }
                    }
                    DropdownMenu(expanded = showPeriodMenu, onDismissRequest = { showPeriodMenu = false }) {
                        eligiblePeriods.forEach { period ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(period.displayLabel, style = MaterialTheme.typography.bodyMedium)
                                        Text(
                                            if (period.hasExistingReading) "Recorded" else "Pending",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (period.hasExistingReading) StatusGreen else StatusOrange
                                        )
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

            if (activeTenancy != null && selectedPeriod == null) {
                val firstEnd = DateUtils.anniversaryDate(activeTenancy.moveInDate, 1)
                RbbCard(containerColor = IceBlueSurface) {
                    Text(
                        "No completed billing period yet. Based on the move-in date (${DateUtils.formatDisplayDate(activeTenancy.moveInDate)}), the first period ends on ${DateUtils.formatDisplayDate(firstEnd)}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NavyPrimary
                    )
                }
            }

            if (selectedPeriod?.hasExistingReading == true && !allowMeterReset) {
                RbbCard(containerColor = SoftOrangeSurface) {
                    Text(
                        "A meter reading is already recorded for ${selectedPeriod.displayLabel}. Edit it from Meter Reading Details, or enable Meter Replacement below only if the meter was physically replaced.",
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusOrange
                    )
                }
            }

            // Previous Reading & Applicable Electricity Rate summary cards
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                RbbCard(
                    containerColor = IceBlueSurface,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Previous Reading", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "$previousReading Units",
                        style = MaterialTheme.typography.titleMedium,
                        color = NavyPrimary,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                RbbCard(
                    containerColor = SoftBeige,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Electricity Rate", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "${MoneyFormatter.formatRupees(effectiveRatePaise)} / Unit",
                        style = MaterialTheme.typography.titleMedium,
                        color = StatusOrange,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            // Current Meter Reading + OCR & Manual Input Card
            RbbCard {
                Text("Current Meter Reading", style = MaterialTheme.typography.titleMedium, color = NavyPrimary, fontWeight = FontWeight.Bold)
                Text(
                    "Scan the meter display with your camera or enter the kWh reading manually.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Spacer(Modifier.height(12.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { cameraCapture.capture() }
                            .testTag("ocr_capture_meter_btn"),
                        shape = RoundedCornerShape(14.dp),
                        color = IceBlueSurface,
                        border = BorderStroke(1.dp, BrandBlue.copy(alpha = 0.35f))
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Filled.CameraAlt, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.height(6.dp))
                            Text(
                                stringResource(R.string.ocr_capture_extract),
                                style = MaterialTheme.typography.labelMedium,
                                color = NavyPrimary,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { readingFocusRequester.requestFocus() }
                            .testTag("manual_reading_mode_btn"),
                        shape = RoundedCornerShape(14.dp),
                        color = SoftPurpleSurface,
                        border = BorderStroke(1.dp, StatusPurple.copy(alpha = 0.3f))
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Filled.Keyboard, contentDescription = null, tint = StatusPurple, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.height(6.dp))
                            Text(
                                stringResource(R.string.ocr_enter_manually),
                                style = MaterialTheme.typography.labelMedium,
                                color = NavyPrimary,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }
                        .testTag("attach_meter_photo_btn"),
                    shape = RoundedCornerShape(12.dp),
                    color = ScreenBackground,
                    border = BorderStroke(1.dp, BorderSubtle)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Filled.PhotoLibrary, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (attachedPhotoUri == null) "Pick Meter Photo from Gallery & Run OCR" else "Replace Meter Photo from Gallery",
                            style = MaterialTheme.typography.labelMedium,
                            color = NavyPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                if (attachedPhotoUri != null || ocrInProgress || ocrStatusNote != null) {
                    Spacer(Modifier.height(12.dp))
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = IceBlueSurface,
                        border = BorderStroke(1.dp, BrandBlue.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (attachedPhotoUri != null) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    AsyncImage(
                                        model = attachedPhotoUri,
                                        contentDescription = "Captured meter photo",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(64.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(SurfaceWhite)
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    val meta = remember(attachedPhotoUri) {
                                        attachedPhotoUri?.let { MediaHelper.resolveUriMetadata(context, it) }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Meter Photo Attached", style = MaterialTheme.typography.labelLarge, color = NavyPrimary)
                                        if (meta != null) {
                                            Text(
                                                "${meta.fileName} • ${formatFileSize(meta.fileSizeBytes)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TextSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            attachedPhotoUri = null
                                            ocrResult = null
                                            ocrStatusNote = null
                                        },
                                        modifier = Modifier.testTag("clear_meter_photo_btn")
                                    ) {
                                        Icon(Icons.Filled.Close, contentDescription = "Remove meter photo", tint = StatusRed)
                                    }
                                }
                            }
                            if (ocrInProgress) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = BrandBlue)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Reading meter digits with on-device OCR...", style = MaterialTheme.typography.bodySmall, color = NavyPrimary)
                                }
                            } else if (ocrStatusNote != null) {
                                Row(verticalAlignment = Alignment.Top) {
                                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(ocrStatusNote!!, style = MaterialTheme.typography.bodySmall, color = NavyPrimary)
                                }
                                val candidates = ocrResult?.candidates.orEmpty()
                                if (candidates.size > 1) {
                                    RbbFilterChipsRow(
                                        options = candidates.map { it.toString() to "$it kWh" },
                                        selectedKey = currentReadingText,
                                        onSelect = {
                                            currentReadingText = it
                                            errorText = null
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                RbbIntegerField(
                    label = "Current Meter Reading (kWh)",
                    value = currentReadingText,
                    onValueChange = { currentReadingText = it; errorText = null },
                    placeholder = "e.g. ${previousReading + 40}",
                    required = true,
                    leadingIcon = Icons.Filled.Speed,
                    imeAction = ImeAction.Done,
                    keyboardActions = KeyboardActions(
                        onDone = {
                            keyboardController?.hide()
                            focusManager.clearFocus()
                        }
                    ),
                    modifier = Modifier.focusRequester(readingFocusRequester),
                    testTag = "current_meter_reading_input"
                )
            }

            RbbDatePickerField(
                label = "Reading Date",
                isoDate = readingDate,
                onDateSelected = { readingDate = it; errorText = null },
                required = true,
                testTag = "reading_date_input"
            )

            if (liveCalc != null) {
                RbbCard(containerColor = SoftGreenSurface) {
                    Text("Calculated Electricity Charge", style = MaterialTheme.typography.titleSmall, color = StatusGreen, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    RbbKeyValueRow("Units Consumed", "${liveCalc.unitsConsumed} Units", boldValue = true)
                    RbbKeyValueRow(
                        "Electricity Amount",
                        MoneyFormatter.formatRupees(liveCalc.amountPaise),
                        valueColor = StatusGreen,
                        boldValue = true
                    )
                }
            }

            RbbCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Authorized Meter Replacement / Reset", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        Text("Enable only if the physical meter was replaced and reading restarted from 0.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                    Switch(checked = allowMeterReset, onCheckedChange = { allowMeterReset = it })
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
 * Screen 19: Meter Reading Details
 */
@Composable
fun MeterReadingDetailsScreen(
    readingId: String,
    state: RentBillBookUiState,
    viewModel: RentBillBookViewModel,
    onBack: () -> Unit,
    onOpenBill: (String) -> Unit,
    onDeleted: () -> Unit = onBack
) {
    val reading = state.meterReadings.firstOrNull { it.readingId == readingId }
    val unit = reading?.let { r -> state.units.firstOrNull { it.unitId == r.unitId } }
    val property = reading?.let { r -> state.properties.firstOrNull { it.propertyId == r.propertyId } }
    val linkedBill = remember(reading?.billId, state.bills) {
        reading?.billId?.let { bId -> state.bills.firstOrNull { it.billId == bId } }
    }
    val attachedPhotoDoc = remember(reading?.photoDocumentId, state.documents) {
        reading?.photoDocumentId?.let { docId -> state.documents.firstOrNull { it.documentId == docId } }
    }
    val history = remember(state.meterReadings, reading?.unitId) {
        if (reading == null) emptyList()
        else state.meterReadings.filter { it.unitId == reading.unitId }.sortedByDescending { it.readingDate }
    }

    var showEditDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var dependencyBlockAction by remember { mutableStateOf<String?>(null) }

    Scaffold(
        containerColor = ScreenBackground,
        topBar = {
            RbbTopBar(
                title = stringResource(R.string.reading_details_title),
                onBack = onBack,
                actions = {
                    if (reading != null) {
                        IconButton(
                            onClick = {
                                if (!reading.billId.isNullOrBlank()) {
                                    dependencyBlockAction = "edit"
                                } else {
                                    showEditDialog = true
                                }
                            },
                            modifier = Modifier.testTag("edit_reading_btn")
                        ) {
                            Icon(
                                Icons.Filled.Edit,
                                contentDescription = stringResource(R.string.action_edit_reading),
                                tint = NavyPrimary
                            )
                        }
                        IconButton(
                            onClick = {
                                if (!reading.billId.isNullOrBlank()) {
                                    dependencyBlockAction = "delete"
                                } else {
                                    showDeleteConfirm = true
                                }
                            },
                            modifier = Modifier.testTag("delete_reading_btn")
                        ) {
                            Icon(
                                Icons.Filled.Delete,
                                contentDescription = stringResource(R.string.action_delete_reading),
                                tint = StatusRed
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        if (reading == null) {
            Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
                Text("Reading not found.", color = TextSecondary)
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                RbbCard(containerColor = LightBlueCard) {
                    Text(unit?.unitName ?: "Unit", style = MaterialTheme.typography.titleLarge, color = NavyPrimary)
                    Text(property?.propertyName ?: "", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    Spacer(Modifier.height(10.dp))
                    if (!reading.billingPeriodStart.isNullOrBlank() && !reading.billingPeriodEnd.isNullOrBlank()) {
                        RbbKeyValueRow(
                            stringResource(R.string.label_billing_period),
                            DateUtils.formatStoredBillPeriodLabel(reading.billingPeriodStart, reading.billingPeriodEnd),
                            boldValue = true
                        )
                    }
                    RbbKeyValueRow("Reading Date", DateUtils.formatDisplayDate(reading.readingDate))
                    RbbKeyValueRow("Previous Reading", "${reading.previousReading} Units")
                    RbbKeyValueRow("Current Reading", "${reading.currentReading} Units", boldValue = true)
                    RbbKeyValueRow("Units Consumed", "${reading.unitsConsumed} Units", valueColor = BrandBlue, boldValue = true)
                    RbbKeyValueRow("Rate Applied", "${MoneyFormatter.formatRupees(reading.ratePaise)} / Unit")
                    RbbKeyValueRow(
                        "Electricity Amount",
                        MoneyFormatter.formatRupees(reading.electricityAmountPaise),
                        valueColor = StatusGreen,
                        boldValue = true
                    )
                    if (reading.correctionStatus != "NORMAL") {
                        Spacer(Modifier.height(6.dp))
                        StatusPill(reading.correctionStatus.replace("_", " "), SoftOrangeSurface, StatusOrange)
                    }
                }
            }

            if (attachedPhotoDoc != null) {
                item {
                    RbbCard(modifier = Modifier.testTag("reading_attached_photo_card")) {
                        Text("Meter Photo", style = MaterialTheme.typography.titleSmall, color = NavyPrimary, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        val context = LocalContext.current
                        val photoModel = remember(attachedPhotoDoc.documentId, attachedPhotoDoc.storagePath) {
                            AttachmentStorageManager.resolveImageModel(context, attachedPhotoDoc)
                        }
                        AsyncImage(
                            model = photoModel ?: Uri.parse(attachedPhotoDoc.storagePath),
                            contentDescription = attachedPhotoDoc.fileName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(IceBlueSurface)
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "${attachedPhotoDoc.fileName} • ${formatFileSize(attachedPhotoDoc.fileSize)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }
            }

            if (!reading.billId.isNullOrBlank()) {
                item {
                    RbbPrimaryButton(
                        text = "View Linked Monthly Bill",
                        onClick = { onOpenBill(reading.billId) },
                        testTag = "view_linked_bill_btn"
                    )
                }
            }

            item {
                Text("Reading History (${history.size})", style = MaterialTheme.typography.titleMedium, color = NavyPrimary)
            }

            items(history, key = { it.readingId }) { item ->
                RbbCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(DateUtils.formatDisplayDate(item.readingDate), style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            if (!item.billingPeriodStart.isNullOrBlank() && !item.billingPeriodEnd.isNullOrBlank()) {
                                Text(
                                    DateUtils.formatStoredBillPeriodLabel(item.billingPeriodStart, item.billingPeriodEnd),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = BrandBlue
                                )
                            }
                            Text("${item.previousReading} → ${item.currentReading} (${item.unitsConsumed} units)", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                        Text(
                            MoneyFormatter.formatRupees(item.electricityAmountPaise),
                            style = MaterialTheme.typography.titleSmall,
                            color = NavyPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }

    if (showEditDialog && reading != null) {
        var editCurrent by remember(reading.readingId) { mutableStateOf(reading.currentReading.toString()) }
        var editDate by remember(reading.readingId) { mutableStateOf(reading.readingDate) }
        var editReset by remember(reading.readingId) { mutableStateOf(reading.correctionStatus == "METER_RESET") }
        var editError by remember { mutableStateOf<String?>(null) }

        val previewRate = remember(reading, editDate, state.rateHistory) {
            BillingEngine.resolveEffectiveRatePaise(
                propertyId = reading.propertyId,
                unitId = reading.unitId,
                asOfDateIso = editDate.ifBlank { reading.readingDate },
                rateHistory = state.rateHistory,
                unitFallbackRatePaise = reading.ratePaise
            )
        }
        val editVal = editCurrent.trim().toLongOrNull()
        val editCalc = remember(reading.previousReading, editVal, previewRate, editReset) {
            if (editVal == null) null
            else BillingEngine.calculateElectricity(reading.previousReading, editVal, previewRate, editReset).getOrNull()
        }

        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            title = { Text(stringResource(R.string.action_edit_reading)) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    RbbKeyValueRow("Previous Reading", "${reading.previousReading} Units", boldValue = true)
                    RbbIntegerField(
                        label = "Current Meter Reading",
                        value = editCurrent,
                        onValueChange = { editCurrent = it; editError = null },
                        required = true,
                        testTag = "edit_reading_current_input"
                    )
                    RbbDatePickerField(
                        label = "Reading Date",
                        isoDate = editDate,
                        onDateSelected = { editDate = it; editError = null },
                        required = true,
                        testTag = "edit_reading_date_input"
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Meter Replacement / Reset", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = editReset, onCheckedChange = { editReset = it })
                    }
                    if (editCalc != null) {
                        Surface(shape = RoundedCornerShape(10.dp), color = SoftGreenSurface) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                RbbKeyValueRow("Units Consumed", "${editCalc.unitsConsumed} Units", boldValue = true)
                                RbbKeyValueRow(
                                    "Electricity Amount",
                                    MoneyFormatter.formatRupees(editCalc.amountPaise),
                                    valueColor = StatusGreen,
                                    boldValue = true
                                )
                            }
                        }
                    }
                    if (editError != null) {
                        Text(editError!!, color = StatusRed, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val curr = editCurrent.trim().toLongOrNull()
                        if (curr == null || curr < 0L) {
                            editError = "Enter a valid non-negative meter reading."
                            return@TextButton
                        }
                        if (!editReset && curr < reading.previousReading) {
                            editError = "Current reading ($curr) cannot be less than previous reading (${reading.previousReading})."
                            return@TextButton
                        }
                        viewModel.updateMeterReading(
                            readingId = reading.readingId,
                            newCurrentReading = curr,
                            newReadingDate = editDate.trim(),
                            allowMeterReset = editReset
                        ) { res ->
                            res.onSuccess {
                                showEditDialog = false
                                viewModel.showMessage("Meter reading updated.")
                            }.onFailure { err ->
                                editError = err.message ?: "Failed to update meter reading"
                            }
                        }
                    },
                    modifier = Modifier.testTag("save_edit_reading_btn")
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showDeleteConfirm && reading != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Meter Reading?") },
            text = {
                Text("This will permanently remove the reading (${reading.previousReading} → ${reading.currentReading}) and update pending reading reminders.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteMeterReading(reading.readingId) { res ->
                            res.onSuccess {
                                showDeleteConfirm = false
                                viewModel.showMessage("Meter reading deleted.")
                                onDeleted()
                            }.onFailure { err ->
                                showDeleteConfirm = false
                                viewModel.showMessage(err.message ?: "Failed to delete reading")
                            }
                        }
                    },
                    modifier = Modifier.testTag("confirm_delete_reading_btn")
                ) { Text("Delete", color = StatusRed) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }

    if (dependencyBlockAction != null && reading != null) {
        val actionLabel = dependencyBlockAction
        val billNum = linkedBill?.billNumber ?: reading.billId ?: ""
        val isPaid = (linkedBill?.totalPaidPaise ?: 0L) > 0L
        AlertDialog(
            onDismissRequest = { dependencyBlockAction = null },
            title = { Text("Reading Linked to Bill") },
            text = {
                Text(
                    if (isPaid) {
                        "This reading is linked to bill $billNum, which already has recorded payments, so it cannot be ${actionLabel}ed."
                    } else {
                        "This reading is linked to bill $billNum. Please edit or delete the linked unpaid bill first before ${actionLabel}ing this reading."
                    }
                )
            },
            confirmButton = {
                if (!reading.billId.isNullOrBlank()) {
                    TextButton(
                        onClick = {
                            val bId = reading.billId
                            dependencyBlockAction = null
                            onOpenBill(bId)
                        },
                        modifier = Modifier.testTag("open_linked_bill_from_guard_btn")
                    ) { Text("Open Bill") }
                }
            },
            dismissButton = {
                TextButton(onClick = { dependencyBlockAction = null }) { Text("Close") }
            }
        )
    }
}

/**
 * Screen 20: Electricity Rate Management
 */
@Composable
fun ElectricityRateScreen(
    initialPropertyId: String?,
    initialUnitId: String?,
    state: RentBillBookUiState,
    viewModel: RentBillBookViewModel,
    onBack: () -> Unit
) {
    var isUnitSpecific by remember { mutableStateOf(!initialUnitId.isNullOrBlank()) }
    var selectedPropertyId by remember(initialPropertyId, state.properties) {
        mutableStateOf(initialPropertyId ?: state.properties.firstOrNull()?.propertyId ?: "")
    }
    val propertyUnits = remember(state.units, selectedPropertyId) {
        state.units.filter { it.propertyId == selectedPropertyId }
    }
    var selectedUnitId by remember(initialUnitId, propertyUnits) {
        mutableStateOf(initialUnitId ?: propertyUnits.firstOrNull()?.unitId ?: "")
    }

    var rateText by remember { mutableStateOf("10") }
    var effectiveFrom by remember { mutableStateOf(DateUtils.todayIso()) }
    var showPropMenu by remember { mutableStateOf(false) }
    var showUnitMenu by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val selectedProperty = state.properties.firstOrNull { it.propertyId == selectedPropertyId }
    val selectedUnit = propertyUnits.firstOrNull { it.unitId == selectedUnitId }
    val history = remember(state.rateHistory, selectedPropertyId, isUnitSpecific, selectedUnitId) {
        state.rateHistory.filter {
            it.propertyId == selectedPropertyId &&
                (!isUnitSpecific || it.unitId == selectedUnitId)
        }
    }

    Scaffold(
        containerColor = ScreenBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            RbbTopBar(title = stringResource(R.string.electricity_rate_title), onBack = onBack)
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .imePadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(SurfaceWhite)
                        .padding(4.dp)
                ) {
                    SegmentTabButton(
                        label = "Property Rate",
                        selected = !isUnitSpecific,
                        onClick = { isUnitSpecific = false },
                        modifier = Modifier.weight(1f)
                    )
                    SegmentTabButton(
                        label = "Unit Wise Rate",
                        selected = isUnitSpecific,
                        onClick = { isUnitSpecific = true },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item {
                Box {
                    RbbCard(onClick = { showPropMenu = true }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Apartment, contentDescription = null, tint = BrandBlue)
                            Spacer(Modifier.width(10.dp))
                            Text(selectedProperty?.propertyName ?: "Select Property", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = TextMuted)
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

            if (isUnitSpecific) {
                item {
                    Box {
                        RbbCard(onClick = { showUnitMenu = true }) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.MeetingRoom, contentDescription = null, tint = NavyPrimary)
                                Spacer(Modifier.width(10.dp))
                                Text(selectedUnit?.unitName ?: "Select Unit", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = TextMuted)
                            }
                        }
                        DropdownMenu(expanded = showUnitMenu, onDismissRequest = { showUnitMenu = false }) {
                            propertyUnits.forEach { u ->
                                DropdownMenuItem(
                                    text = { Text(u.unitName) },
                                    onClick = { selectedUnitId = u.unitId; showUnitMenu = false }
                                )
                            }
                        }
                    }
                }
            }

            item {
                RbbAmountField(
                    label = "Electricity Rate (₹ per Unit)",
                    value = rateText,
                    onValueChange = { rateText = it; errorText = null },
                    required = true,
                    prefixText = "₹ ",
                    testTag = "electricity_rate_input"
                )
            }

            item {
                Text("Quick Set", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                Spacer(Modifier.height(6.dp))
                RbbFilterChipsRow(
                    options = listOf("8" to "₹8", "10" to "₹10", "12" to "₹12", "15" to "₹15", "20" to "₹20"),
                    selectedKey = rateText,
                    onSelect = { rateText = it }
                )
            }

            item {
                RbbDatePickerField(
                    label = "Effective From Date",
                    isoDate = effectiveFrom,
                    onDateSelected = { effectiveFrom = it; errorText = null },
                    required = true,
                    testTag = "effective_from_date_input"
                )
            }

            item {
                RbbCard(containerColor = IceBlueSurface) {
                    Text(
                        "Future-Only Rate Policy: Changing the rate updates future meter readings and bills only. Historical readings and generated bills remain untouched.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NavyPrimary
                    )
                }
            }

            if (errorText != null) {
                item { Text(errorText!!, color = StatusRed, style = MaterialTheme.typography.bodySmall) }
            }

            item {
                RbbPrimaryButton(
                    text = "Save Rate",
                    onClick = {
                        if (selectedPropertyId.isBlank()) {
                            errorText = "Please select a property."
                            return@RbbPrimaryButton
                        }
                        val paise = MoneyFormatter.parseRupeesToPaise(rateText)
                        if (paise == null || paise < 0L) {
                            errorText = "Enter a valid electricity rate."
                            return@RbbPrimaryButton
                        }
                        viewModel.saveElectricityRate(
                            propertyId = selectedPropertyId,
                            unitId = if (isUnitSpecific) selectedUnitId.ifBlank { null } else null,
                            amountPaise = paise,
                            effectiveFrom = effectiveFrom.trim()
                        ) { res ->
                            res.onSuccess {
                                viewModel.showMessage("Electricity rate saved (${MoneyFormatter.formatRupees(paise)}/unit).")
                            }.onFailure { err ->
                                errorText = err.message ?: "Failed to save rate"
                            }
                        }
                    },
                    testTag = "save_rate_btn"
                )
            }

            item {
                Text("Rate History", style = MaterialTheme.typography.titleMedium, color = NavyPrimary)
            }

            if (history.isEmpty()) {
                item {
                    Text("No rate updates recorded yet.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
            } else {
                items(history, key = { it.rateId }) { r ->
                    val uName = r.unitId?.let { id -> state.units.firstOrNull { it.unitId == id }?.unitName }
                    RbbCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    uName?.let { "Unit Rate • $it" } ?: "Property Default Rate",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary
                                )
                                Text(
                                    "Effective from ${DateUtils.formatDisplayDate(r.effectiveFrom)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                            Text(
                                "${MoneyFormatter.formatRupees(r.amountPaise)}/unit",
                                style = MaterialTheme.typography.titleSmall,
                                color = StatusGreen,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SegmentTabButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(42.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = if (selected) NavyPrimary else Color.Transparent
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) Color.White else TextSecondary,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
}
