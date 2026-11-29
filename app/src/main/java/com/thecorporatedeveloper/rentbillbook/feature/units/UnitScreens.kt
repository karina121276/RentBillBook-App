package com.thecorporatedeveloper.rentbillbook.feature.units

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.thecorporatedeveloper.rentbillbook.R
import com.thecorporatedeveloper.rentbillbook.core.common.MoneyFormatter
import com.thecorporatedeveloper.rentbillbook.core.designsystem.OccupancyPill
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbAmountField
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbCard
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbEmptyState
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbFilterChipsRow
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbFormField
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbMenuRow
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbPrimaryButton
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbSearchBar
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbTopBar
import com.thecorporatedeveloper.rentbillbook.domain.model.UnitType
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookUiState
import com.thecorporatedeveloper.rentbillbook.feature.navigation.Routes
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookViewModel
import com.thecorporatedeveloper.rentbillbook.ui.theme.BrandBlue
import com.thecorporatedeveloper.rentbillbook.ui.theme.IceBlueSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.NavyPrimary
import com.thecorporatedeveloper.rentbillbook.ui.theme.ScreenBackground
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftPurpleSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusPurple
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusRed
import com.thecorporatedeveloper.rentbillbook.ui.theme.TextMuted
import com.thecorporatedeveloper.rentbillbook.ui.theme.TextPrimary
import com.thecorporatedeveloper.rentbillbook.ui.theme.TextSecondary

/**
 * Screen 09: Unit List (Rooms & Shops)
 * Supports assigning tenant directly from vacant unit (shared tenancy workflow) or viewing tenant details.
 */
@Composable
fun UnitListScreen(
    propertyId: String,
    state: RentBillBookUiState,
    onBack: () -> Unit,
    onAddUnit: () -> Unit,
    onEditUnit: (String) -> Unit,
    onAssignTenantToUnit: (String) -> Unit,
    onEditTenancy: (String) -> Unit,
    onOpenTenantDetails: (String) -> Unit
) {
    val prop = state.properties.firstOrNull { it.propertyId == propertyId }
    val allUnits = state.units.filter { it.propertyId == propertyId }
    val activeTenanciesByUnit = state.tenancies
        .filter { it.propertyId == propertyId && it.tenancyStatus == "ACTIVE" }
        .associateBy { it.unitId }
    val tenantsById = state.tenants.associateBy { it.tenantId }

    var search by remember { mutableStateOf("") }
    var typeFilter by remember { mutableStateOf("ALL") }
    var occupancyFilter by remember { mutableStateOf("ALL") }

    val filtered = allUnits.filter { u ->
        val matchesSearch = search.isBlank() || u.unitName.contains(search, ignoreCase = true)
        val matchesType = when (typeFilter) {
            "ROOMS" -> u.unitType == "ROOM" || u.unitType == "FLAT"
            "SHOPS" -> u.unitType == "SHOP" || u.unitType == "OFFICE"
            else -> true
        }
        val matchesOcc = occupancyFilter == "ALL" || u.occupancyStatus == occupancyFilter
        matchesSearch && matchesType && matchesOcc
    }

    val occupiedCount = allUnits.count { it.occupancyStatus == "OCCUPIED" }
    val vacantCount = allUnits.size - occupiedCount

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ScreenBackground)
            .testTag("screen_unit_list")
    ) {
        RbbTopBar(
            title = "Units – ${prop?.propertyName ?: ""}",
            subtitle = "${allUnits.size} Units • $occupiedCount Occupied • $vacantCount Vacant",
            onBack = onBack
        )

        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            RbbSearchBar(query = search, onQueryChange = { search = it }, placeholder = "Search unit (e.g. Room 101)")
            Spacer(Modifier.height(10.dp))
            RbbFilterChipsRow(
                options = listOf(
                    "ALL" to "All (${allUnits.size})",
                    "ROOMS" to "Rooms (${allUnits.count { it.unitType == "ROOM" || it.unitType == "FLAT" }})",
                    "SHOPS" to "Shops (${allUnits.count { it.unitType == "SHOP" || it.unitType == "OFFICE" }})"
                ),
                selectedKey = typeFilter,
                onSelect = { typeFilter = it }
            )
            Spacer(Modifier.height(8.dp))
            RbbFilterChipsRow(
                options = listOf("ALL" to "All Status", "OCCUPIED" to "Occupied", "VACANT" to "Vacant"),
                selectedKey = occupancyFilter,
                onSelect = { occupancyFilter = it }
            )
            Spacer(Modifier.height(8.dp))
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (filtered.isEmpty()) {
                item {
                    RbbEmptyState(
                        icon = Icons.Filled.MeetingRoom,
                        title = stringResource(R.string.empty_units),
                        subtitle = "Add rooms, flats, shops, or offices inside this property.",
                        actionLabel = stringResource(R.string.action_add_unit),
                        onAction = onAddUnit
                    )
                }
            } else {
                items(filtered, key = { it.unitId }) { unit ->
                    val tenancy = activeTenanciesByUnit[unit.unitId]
                    val tenant = tenancy?.let { tenantsById[it.tenantId] }
                    val isShop = unit.unitType == "SHOP" || unit.unitType == "OFFICE"

                    RbbCard(
                        modifier = Modifier.testTag("unit_card_${unit.unitId}"),
                        onClick = {
                            if (tenant != null) onOpenTenantDetails(tenant.tenantId)
                            else onAssignTenantToUnit(unit.unitId)
                        }
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isShop) SoftPurpleSurface else IceBlueSurface),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isShop) Icons.Filled.Storefront else Icons.Filled.MeetingRoom,
                                    contentDescription = null,
                                    tint = if (isShop) StatusPurple else BrandBlue
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(unit.unitName, style = MaterialTheme.typography.titleMedium, color = NavyPrimary)
                                Text(
                                    buildString {
                                        append(UnitType.fromString(unit.unitType).label)
                                        if (!unit.floor.isNullOrBlank()) append(" • ${unit.floor}")
                                        append(" • ${MoneyFormatter.formatRupees(unit.monthlyRentPaise)}/mo")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                                if (tenant != null) {
                                    Text(
                                        "Tenant: ${tenant.fullName}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                OccupancyPill(unit.occupancyStatus)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(onClick = { onEditUnit(unit.unitId) }, modifier = Modifier.size(32.dp)) {
                                        Icon(Icons.Filled.Edit, contentDescription = "Edit Unit", tint = TextSecondary, modifier = Modifier.size(16.dp))
                                    }
                                    if (unit.occupancyStatus == "VACANT") {
                                        TextButton(
                                            onClick = { onAssignTenantToUnit(unit.unitId) },
                                            modifier = Modifier.testTag("assign_tenant_${unit.unitId}")
                                        ) {
                                            Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Assign", style = MaterialTheme.typography.labelSmall)
                                        }
                                    } else {
                                        if (tenancy != null) {
                                            TextButton(
                                                onClick = { onEditTenancy(tenancy.tenancyId) },
                                                modifier = Modifier.testTag("edit_tenancy_${tenancy.tenancyId}")
                                            ) {
                                                Text("Edit Tenancy", style = MaterialTheme.typography.labelSmall, color = BrandBlue)
                                            }
                                        }
                                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = TextMuted)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Box(modifier = Modifier.padding(16.dp)) {
            RbbPrimaryButton(
                text = stringResource(R.string.action_add_unit),
                icon = Icons.Filled.Add,
                onClick = onAddUnit,
                testTag = "add_unit_button"
            )
        }
    }
}

/**
 * Screen 10: Add/Edit Unit
 */
@Composable
fun AddEditUnitScreen(
    propertyId: String,
    unitId: String?,
    state: RentBillBookUiState,
    viewModel: RentBillBookViewModel,
    onBack: () -> Unit,
    onSaved: () -> Unit,
    onAddProperty: () -> Unit = {}
) {
    val existing = unitId?.let { id -> state.units.firstOrNull { it.unitId == id } }
    val requiresPropertySelection = propertyId == Routes.WIDGET_SELECT_PROPERTY || propertyId.isBlank()
    var chosenPropertyId by remember(propertyId, existing, state.properties) {
        mutableStateOf(
            when {
                !existing?.propertyId.isNullOrBlank() -> existing!!.propertyId
                !requiresPropertySelection -> propertyId
                else -> state.properties.firstOrNull()?.propertyId ?: ""
            }
        )
    }
    var propertyDropdownExpanded by remember { mutableStateOf(false) }

    var unitType by remember(existing) { mutableStateOf(existing?.unitType ?: "ROOM") }
    var unitName by remember(existing) { mutableStateOf(existing?.unitName ?: "") }
    var floor by remember(existing) { mutableStateOf(existing?.floor ?: "") }
    var rentText by remember(existing) {
        mutableStateOf(existing?.let { MoneyFormatter.paiseToInputString(it.monthlyRentPaise) } ?: "")
    }
    var elecRateText by remember(existing) {
        mutableStateOf(existing?.let { MoneyFormatter.paiseToInputString(it.electricityRatePaise) } ?: "12")
    }
    var meterApplicable by remember(existing) { mutableStateOf(existing?.meterApplicable ?: true) }
    var meterNumber by remember(existing) { mutableStateOf(existing?.meterNumber ?: "") }
    var notes by remember(existing) { mutableStateOf(existing?.notes ?: "") }
    var errorText by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ScreenBackground)
            .testTag("screen_add_edit_unit")
    ) {
        RbbTopBar(
            title = if (existing == null) stringResource(R.string.title_add_unit) else stringResource(R.string.title_edit_unit),
            onBack = onBack
        )

        if (requiresPropertySelection && existing == null && state.properties.isEmpty() && state.landlord != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                RbbEmptyState(
                    icon = Icons.Filled.Apartment,
                    title = stringResource(R.string.empty_properties),
                    subtitle = "Add a property first before adding rooms, flats, or shops.",
                    actionLabel = stringResource(R.string.action_add_property),
                    onAction = onAddProperty
                )
            }
            return
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (requiresPropertySelection && existing == null && state.properties.isNotEmpty()) {
                val activeProp = state.properties.firstOrNull { it.propertyId == chosenPropertyId }
                Box {
                    RbbMenuRow(
                        icon = Icons.Filled.Apartment,
                        iconTint = BrandBlue,
                        iconBg = IceBlueSurface,
                        title = activeProp?.propertyName ?: "Select Property",
                        subtitle = activeProp?.address?.takeIf { it.isNotBlank() } ?: "Choose property for this unit",
                        onClick = { propertyDropdownExpanded = true },
                        testTag = "unit_property_selector"
                    )
                    DropdownMenu(
                        expanded = propertyDropdownExpanded,
                        onDismissRequest = { propertyDropdownExpanded = false }
                    ) {
                        state.properties.forEach { prop ->
                            DropdownMenuItem(
                                text = { Text("${prop.propertyName} (${prop.address})") },
                                onClick = {
                                    chosenPropertyId = prop.propertyId
                                    propertyDropdownExpanded = false
                                    errorText = null
                                }
                            )
                        }
                    }
                }
            }

            RbbFilterChipsRow(
                options = UnitType.entries.map { it.name to it.label },
                selectedKey = unitType,
                onSelect = { unitType = it }
            )

            RbbFormField(
                label = "Unit Name / Number",
                value = unitName,
                onValueChange = { unitName = it; errorText = null },
                placeholder = "e.g. Room 101 or Shop 01",
                required = true,
                leadingIcon = if (unitType == "SHOP" || unitType == "OFFICE") Icons.Filled.Business else Icons.Filled.MeetingRoom,
                testTag = "input_unit_name"
            )
            RbbFormField(
                label = "Floor (Optional)",
                value = floor,
                onValueChange = { floor = it },
                placeholder = "e.g. Ground Floor, 1st Floor"
            )
            RbbAmountField(
                label = "Monthly Rent (₹)",
                value = rentText,
                onValueChange = { rentText = it; errorText = null },
                placeholder = "e.g. 4500",
                required = true,
                prefixText = "₹ ",
                testTag = "input_unit_rent"
            )
            RbbAmountField(
                label = "Electricity Rate (₹ per Unit)",
                value = elecRateText,
                onValueChange = { elecRateText = it; errorText = null },
                placeholder = "e.g. 12",
                required = true,
                leadingIcon = Icons.Filled.Bolt,
                prefixText = "₹ ",
                testTag = "input_unit_rate"
            )

            RbbCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Meter Applicable", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Text("Enable separate electricity meter tracking for this unit", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                    Switch(
                        checked = meterApplicable,
                        onCheckedChange = { meterApplicable = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = NavyPrimary, checkedTrackColor = IceBlueSurface)
                    )
                }
            }

            if (meterApplicable) {
                RbbFormField(
                    label = "Meter Number (Optional)",
                    value = meterNumber,
                    onValueChange = { meterNumber = it },
                    placeholder = "e.g. MB123456",
                    leadingIcon = Icons.Filled.Speed
                )
            }

            RbbFormField(
                label = "Notes (Optional)",
                value = notes,
                onValueChange = { notes = it },
                placeholder = "Any unit details...",
                singleLine = false
            )

            if (!errorText.isNullOrBlank()) {
                Text(errorText!!, color = StatusRed, style = MaterialTheme.typography.bodySmall)
            }

            Spacer(Modifier.height(6.dp))
            RbbPrimaryButton(
                text = stringResource(R.string.action_save_unit),
                testTag = "save_unit_button",
                onClick = {
                    val rentPaise = MoneyFormatter.parseRupeesToPaise(rentText)
                    val ratePaise = MoneyFormatter.parseRupeesToPaise(elecRateText)
                    if (rentPaise == null || rentPaise < 0L) {
                        errorText = "Please enter a valid non-negative monthly rent."
                        return@RbbPrimaryButton
                    }
                    if (ratePaise == null || ratePaise < 0L) {
                        errorText = "Please enter a valid non-negative electricity rate."
                        return@RbbPrimaryButton
                    }
                    if (chosenPropertyId.isBlank()) {
                        errorText = "Please select a property first."
                        return@RbbPrimaryButton
                    }
                    viewModel.saveUnit(
                        unitId = unitId,
                        propertyId = chosenPropertyId,
                        unitName = unitName,
                        unitType = unitType,
                        floor = floor,
                        monthlyRentPaise = rentPaise,
                        electricityRatePaise = ratePaise,
                        meterApplicable = meterApplicable,
                        meterNumber = meterNumber,
                        notes = notes
                    ) { res ->
                        res.onSuccess {
                            viewModel.showMessage("Unit saved.")
                            onSaved()
                        }.onFailure { err ->
                            errorText = err.message ?: "Failed to save unit."
                        }
                    }
                }
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}
