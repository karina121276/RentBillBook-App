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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import com.thecorporatedeveloper.rentbillbook.R
import com.thecorporatedeveloper.rentbillbook.core.common.MoneyFormatter
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbAmountField
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbBottomFormCtaBar
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbCard
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbFilterChipsRow
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbFormField
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbFormHeaderBanner
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbIntegerField
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbPrimaryButton
import com.thecorporatedeveloper.rentbillbook.core.designsystem.StatusPill
import com.thecorporatedeveloper.rentbillbook.domain.model.BulkUnitCreationResult
import com.thecorporatedeveloper.rentbillbook.domain.usecase.BillingEngine
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookUiState
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookViewModel
import com.thecorporatedeveloper.rentbillbook.ui.theme.BorderSubtle
import com.thecorporatedeveloper.rentbillbook.ui.theme.BrandBlue
import com.thecorporatedeveloper.rentbillbook.ui.theme.IceBlueSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.NavyPrimary
import com.thecorporatedeveloper.rentbillbook.ui.theme.ScreenBackground
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftGreenSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftOrangeSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusGreen
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusOrange
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusRed
import com.thecorporatedeveloper.rentbillbook.ui.theme.SurfaceWhite
import com.thecorporatedeveloper.rentbillbook.ui.theme.TextPrimary
import com.thecorporatedeveloper.rentbillbook.ui.theme.TextSecondary

/**
 * V2 Part 7: Automatic Bulk Room & Shop Creation screen.
 * Generates live-previewed Room/Shop/Flat/Office batches (e.g. Room 101..108),
 * detects duplicates, allows per-row rent adjustment, and saves atomically.
 */
@Composable
fun BulkCreateUnitsScreen(
    initialPropertyId: String?,
    state: RentBillBookUiState,
    viewModel: RentBillBookViewModel,
    onBack: () -> Unit,
    onCreatedDone: (String) -> Unit
) {
    var selectedPropertyId by rememberSaveable(initialPropertyId, state.properties.size) {
        mutableStateOf(
            initialPropertyId?.takeIf { id -> state.properties.any { it.propertyId == id } }
                ?: state.properties.firstOrNull()?.propertyId.orEmpty()
        )
    }
    var showPropertyDropdown by remember { mutableStateOf(false) }
    var unitType by rememberSaveable { mutableStateOf("ROOM") }
    var prefix by rememberSaveable { mutableStateOf("Room 10") }
    var startNumberText by rememberSaveable { mutableStateOf("1") }
    var countText by rememberSaveable { mutableStateOf("8") }
    var defaultRentText by rememberSaveable { mutableStateOf("5000") }
    var notes by rememberSaveable { mutableStateOf("") }
    var isSaving by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var creationResult by remember { mutableStateOf<BulkUnitCreationResult?>(null) }

    // Per-row rent overrides & selection overrides keyed by generated unitName
    val rowRentOverrides = remember { mutableStateMapOf<String, String>() }
    val rowSelectionOverrides = remember { mutableStateMapOf<String, Boolean>() }

    val selectedProperty = remember(state.properties, selectedPropertyId) {
        state.properties.firstOrNull { it.propertyId == selectedPropertyId }
    }
    val existingNamesForProperty = remember(state.units, selectedPropertyId) {
        state.units.filter { it.propertyId == selectedPropertyId }.map { it.unitName }
    }

    val startNumber = startNumberText.toIntOrNull()?.coerceAtLeast(1) ?: 1
    val count = countText.toIntOrNull()?.coerceIn(0, 200) ?: 0
    val defaultRentPaise = MoneyFormatter.parseRupeesToPaise(defaultRentText) ?: 0L

    val basePreview = remember(prefix, startNumber, count, unitType, defaultRentPaise, selectedProperty?.defaultElectricityRatePaise, existingNamesForProperty) {
        if (prefix.isBlank() || count <= 0) {
            emptyList()
        } else {
            BillingEngine.generateBulkUnitPreview(
                unitType = unitType,
                prefix = prefix,
                startingNumber = startNumber,
                count = count,
                defaultMonthlyRentPaise = defaultRentPaise,
                propertyElectricityRatePaise = selectedProperty?.defaultElectricityRatePaise ?: 0L,
                existingUnitNames = existingNamesForProperty.toSet()
            )
        }
    }

    val effectiveRows = remember(basePreview, rowRentOverrides.toMap(), rowSelectionOverrides.toMap()) {
        basePreview.map { row ->
            val rentPaise = rowRentOverrides[row.unitName]
                ?.let { MoneyFormatter.parseRupeesToPaise(it) }
                ?: row.monthlyRentPaise
            val selected = if (row.isDuplicate) false else (rowSelectionOverrides[row.unitName] ?: row.selected)
            row.copy(monthlyRentPaise = rentPaise, selected = selected)
        }
    }
    val creatableCount = effectiveRows.count { it.selected && !it.isDuplicate }
    val duplicateCount = effectiveRows.count { it.isDuplicate }

    LaunchedEffect(selectedPropertyId) {
        rowRentOverrides.clear()
        rowSelectionOverrides.clear()
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("screen_bulk_create_units"),
        containerColor = ScreenBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            RbbFormHeaderBanner(
                title = stringResource(R.string.bulk_create_units_title),
                subtitle = stringResource(R.string.bulk_create_units_subtitle),
                illustrationRes = R.drawable.ill_properties_banner,
                onBack = onBack
            )
        },
        bottomBar = {
            RbbBottomFormCtaBar {
                if (!errorMsg.isNullOrBlank()) {
                    Text(
                        text = errorMsg!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusRed,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onBack,
                        modifier = Modifier
                            .weight(0.38f)
                            .height(52.dp)
                            .testTag("bulk_create_cancel_btn"),
                        shape = RoundedCornerShape(26.dp)
                    ) {
                        Text(stringResource(R.string.action_cancel))
                    }
                    RbbPrimaryButton(
                        text = stringResource(R.string.bulk_create_confirm_cta, creatableCount),
                        enabled = !isSaving && selectedProperty != null && creatableCount > 0 && defaultRentPaise > 0L,
                        icon = Icons.Filled.GridView,
                        testTag = "bulk_create_confirm_btn",
                        modifier = Modifier.weight(0.62f),
                        onClick = {
                            if (selectedProperty == null) {
                                errorMsg = "Please select a property first."
                                return@RbbPrimaryButton
                            }
                            if (creatableCount <= 0) {
                                errorMsg = "No new rooms selected to create."
                                return@RbbPrimaryButton
                            }
                            if (effectiveRows.any { it.selected && !it.isDuplicate && it.monthlyRentPaise <= 0L }) {
                                errorMsg = "Every selected room must have a valid monthly rent."
                                return@RbbPrimaryButton
                            }
                            errorMsg = null
                            isSaving = true
                            viewModel.bulkCreateUnits(
                                propertyId = selectedProperty.propertyId,
                                items = effectiveRows.filter { it.selected || it.isDuplicate },
                                notes = notes.ifBlank { null }
                            ) { res ->
                                isSaving = false
                                res.onSuccess { summary ->
                                    creationResult = summary
                                }.onFailure { err ->
                                    errorMsg = err.message ?: "Unable to create units."
                                }
                            }
                        }
                    )
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(ScreenBackground)
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Property Selection & Inherited Rate Card
            item {
                RbbCard {
                    Text(
                        text = stringResource(R.string.label_select_property),
                        style = MaterialTheme.typography.titleSmall,
                        color = NavyPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(8.dp))
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Surface(
                            onClick = { showPropertyDropdown = true },
                            shape = RoundedCornerShape(12.dp),
                            color = ScreenBackground,
                            border = BorderStroke(1.dp, BorderSubtle),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("bulk_property_selector")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Filled.Apartment, contentDescription = null, tint = BrandBlue)
                                    Text(
                                        text = selectedProperty?.propertyName ?: stringResource(R.string.empty_properties),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, tint = TextSecondary)
                            }
                        }
                        DropdownMenu(
                            expanded = showPropertyDropdown,
                            onDismissRequest = { showPropertyDropdown = false }
                        ) {
                            state.properties.forEach { prop ->
                                DropdownMenuItem(
                                    text = { Text(prop.propertyName) },
                                    onClick = {
                                        selectedPropertyId = prop.propertyId
                                        showPropertyDropdown = false
                                    }
                                )
                            }
                        }
                    }

                    if (selectedProperty != null) {
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = IceBlueSurface,
                            border = BorderStroke(1.dp, BorderSubtle),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Filled.Bolt, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(18.dp))
                                Text(
                                    text = stringResource(
                                        R.string.inherited_property_rate_label,
                                        MoneyFormatter.formatPaise(selectedProperty.defaultElectricityRatePaise)
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NavyPrimary,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }

            // 2. Unit Pattern Configuration
            item {
                RbbCard {
                    Text(
                        text = stringResource(R.string.bulk_unit_category_label),
                        style = MaterialTheme.typography.titleSmall,
                        color = NavyPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(8.dp))
                    RbbFilterChipsRow(
                        options = listOf(
                            "ROOM" to stringResource(R.string.unit_type_room),
                            "SHOP" to stringResource(R.string.unit_type_shop),
                            "FLAT" to stringResource(R.string.unit_type_flat),
                            "OFFICE" to stringResource(R.string.unit_type_office)
                        ),
                        selectedKey = unitType,
                        onSelect = { newType ->
                            unitType = newType
                            val defaultPrefix = when (newType) {
                                "SHOP" -> "Shop 10"
                                "FLAT" -> "Flat 10"
                                "OFFICE" -> "Office 10"
                                else -> "Room 10"
                            }
                            prefix = defaultPrefix
                        }
                    )
                    Spacer(Modifier.height(14.dp))
                    RbbFormField(
                        label = stringResource(R.string.bulk_prefix_label),
                        value = prefix,
                        onValueChange = { prefix = it },
                        placeholder = "Room 10",
                        required = true,
                        testTag = "bulk_prefix_input"
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.bulk_prefix_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        RbbIntegerField(
                            label = stringResource(R.string.bulk_start_number_label),
                            value = startNumberText,
                            onValueChange = { startNumberText = it },
                            placeholder = "1",
                            required = true,
                            testTag = "bulk_start_number_input",
                            modifier = Modifier.weight(1f)
                        )
                        RbbIntegerField(
                            label = stringResource(R.string.bulk_count_label),
                            value = countText,
                            onValueChange = { countText = it },
                            placeholder = "8",
                            required = true,
                            testTag = "bulk_count_input",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    RbbAmountField(
                        label = stringResource(R.string.bulk_default_rent_label),
                        value = defaultRentText,
                        onValueChange = { defaultRentText = it },
                        placeholder = "5000",
                        required = true,
                        testTag = "bulk_default_rent_input"
                    )
                    Spacer(Modifier.height(12.dp))
                    RbbFormField(
                        label = stringResource(R.string.label_notes_optional),
                        value = notes,
                        onValueChange = { notes = it },
                        placeholder = stringResource(R.string.placeholder_notes),
                        singleLine = false,
                        testTag = "bulk_notes_input"
                    )
                }
            }

            // 3. Live Preview Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.bulk_preview_header, creatableCount),
                        style = MaterialTheme.typography.titleMedium,
                        color = NavyPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    if (duplicateCount > 0) {
                        StatusPill(
                            text = stringResource(R.string.bulk_duplicates_skipped, duplicateCount),
                            containerColor = SoftOrangeSurface,
                            contentColor = StatusOrange
                        )
                    }
                }
            }

            // 4. Preview Rows (with duplicate badge and editable per-row rent)
            itemsIndexed(effectiveRows, key = { idx, row -> "${row.unitName}_$idx" }) { _, row ->
                val rentInputText = rowRentOverrides[row.unitName]
                    ?: MoneyFormatter.paiseToEditableRupees(row.monthlyRentPaise)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (row.isDuplicate) SoftOrangeSurface.copy(alpha = 0.45f) else SurfaceWhite,
                    border = BorderStroke(1.dp, if (row.isDuplicate) StatusOrange.copy(alpha = 0.5f) else BorderSubtle),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("bulk_preview_row_${row.unitName}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Checkbox(
                            checked = row.selected && !row.isDuplicate,
                            enabled = !row.isDuplicate,
                            onCheckedChange = { checked ->
                                rowSelectionOverrides[row.unitName] = checked
                            }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = row.unitName,
                                style = MaterialTheme.typography.titleSmall,
                                color = NavyPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            if (row.isDuplicate) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Filled.Warning, contentDescription = null, tint = StatusOrange, modifier = Modifier.size(14.dp))
                                    Text(
                                        text = stringResource(R.string.bulk_duplicate_label),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = StatusOrange
                                    )
                                }
                            } else {
                                Text(
                                    text = row.unitType,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                        }
                        if (!row.isDuplicate) {
                            OutlinedTextField(
                                value = rentInputText,
                                onValueChange = { raw ->
                                    rowRentOverrides[row.unitName] = MoneyFormatter.sanitizeNonNegativeDecimal(raw)
                                },
                                singleLine = true,
                                prefix = { Text("₹") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.width(120.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    creationResult?.let { summary ->
        AlertDialog(
            onDismissRequest = {
                creationResult = null
                onCreatedDone(selectedPropertyId)
            },
            modifier = Modifier.testTag("bulk_create_summary_dialog"),
            icon = {
                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = StatusGreen, modifier = Modifier.size(36.dp))
            },
            title = {
                Text(
                    text = stringResource(R.string.bulk_create_success_title),
                    fontWeight = FontWeight.Bold,
                    color = NavyPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(
                            R.string.bulk_create_success_message,
                            summary.createdCount,
                            summary.skippedDuplicates.size
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary
                    )
                    if (summary.skippedDuplicates.isNotEmpty()) {
                        Text(
                            text = stringResource(
                                R.string.bulk_create_skipped_names,
                                summary.skippedDuplicates.joinToString(", ")
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusOrange
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        creationResult = null
                        onCreatedDone(selectedPropertyId)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BrandBlue),
                    modifier = Modifier.testTag("bulk_create_done_btn")
                ) {
                    Text(stringResource(R.string.action_done))
                }
            }
        )
    }
}
