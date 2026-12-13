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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thecorporatedeveloper.rentbillbook.R
import com.thecorporatedeveloper.rentbillbook.core.common.DateUtils
import com.thecorporatedeveloper.rentbillbook.core.common.MoneyFormatter
import com.thecorporatedeveloper.rentbillbook.core.database.PropertyEntity
import com.thecorporatedeveloper.rentbillbook.core.database.TenancyEntity
import com.thecorporatedeveloper.rentbillbook.core.database.TenantEntity
import com.thecorporatedeveloper.rentbillbook.core.database.UnitEntity
import com.thecorporatedeveloper.rentbillbook.core.designsystem.OccupancyPill
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbBrandedTopBar
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbCard
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbEmptyState
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbFilterChipsRow
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbSearchBar
import com.thecorporatedeveloper.rentbillbook.domain.usecase.BillingEngine
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookUiState
import com.thecorporatedeveloper.rentbillbook.ui.theme.BorderSubtle
import com.thecorporatedeveloper.rentbillbook.ui.theme.BrandBlue
import com.thecorporatedeveloper.rentbillbook.ui.theme.IceBlueSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.NavyPrimary
import com.thecorporatedeveloper.rentbillbook.ui.theme.ScreenBackground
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

private data class RoomCardModel(
    val unit: UnitEntity,
    val property: PropertyEntity?,
    val activeTenancy: TenancyEntity?,
    val tenant: TenantEntity?,
    val effectiveOccupancy: String,
    val independentOutstandingPaise: Long
)

/**
 * V2 Root Screen for the "Rooms" bottom navigation tab.
 * Displays all active rooms/units across properties with independent per-room balances,
 * quick filters, search, Bulk Create Units, and direct Manage Tenants access.
 */
@Composable
fun RoomsScreen(
    state: RentBillBookUiState,
    onOpenUnitDetails: (String) -> Unit,
    onManageTenants: () -> Unit,
    onAddUnit: (String) -> Unit,
    onBulkCreateUnits: (String?) -> Unit,
    onAddProperty: () -> Unit
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedFilter by rememberSaveable { mutableStateOf("ALL") }
    var selectedPropertyId by rememberSaveable { mutableStateOf<String?>(null) }
    var showPropertyMenu by remember { mutableStateOf(false) }

    val propertiesById = remember(state.properties) { state.properties.associateBy { it.propertyId } }
    val tenantsById = remember(state.tenants) { state.tenants.associateBy { it.tenantId } }
    val activeTenancyByUnit = remember(state.tenancies) {
        state.tenancies
            .filter { it.tenancyStatus == "ACTIVE" }
            .associateBy { it.unitId }
    }
    val billsByTenancy = remember(state.bills) { state.bills.groupBy { it.tenancyId } }

    val roomModels = remember(
        state.units,
        propertiesById,
        tenantsById,
        activeTenancyByUnit,
        billsByTenancy,
        state.allocations
    ) {
        state.units.map { unit ->
            val prop = propertiesById[unit.propertyId]
            val activeTcy = activeTenancyByUnit[unit.unitId]
            val tenant = activeTcy?.let { tenantsById[it.tenantId] }
            val effectiveOccupancy = if (activeTcy != null) "OCCUPIED" else "VACANT"
            val outstandingPaise = if (activeTcy != null) {
                val tBills = billsByTenancy[activeTcy.tenancyId].orEmpty()
                BillingEngine.computeTenancyOutstandingPaise(tBills, state.allocations)
            } else {
                0L
            }
            RoomCardModel(
                unit = unit,
                property = prop,
                activeTenancy = activeTcy,
                tenant = tenant,
                effectiveOccupancy = effectiveOccupancy,
                independentOutstandingPaise = outstandingPaise
            )
        }.sortedWith(
            compareBy<RoomCardModel> { it.property?.propertyName.orEmpty().lowercase() }
                .thenBy { it.unit.unitName.lowercase() }
        )
    }

    val filteredRooms = remember(roomModels, searchQuery, selectedFilter, selectedPropertyId) {
        val q = searchQuery.trim().lowercase()
        roomModels.filter { model ->
            val matchesProp = selectedPropertyId == null || model.unit.propertyId == selectedPropertyId
            val matchesFilter = when (selectedFilter) {
                "OCCUPIED" -> model.effectiveOccupancy == "OCCUPIED"
                "VACANT" -> model.effectiveOccupancy != "OCCUPIED"
                "RESIDENTIAL" -> model.unit.unitType.uppercase() in setOf("ROOM", "FLAT")
                "COMMERCIAL" -> model.unit.unitType.uppercase() in setOf("SHOP", "OFFICE")
                else -> true
            }
            val matchesSearch = q.isEmpty() ||
                model.unit.unitName.lowercase().contains(q) ||
                model.property?.propertyName?.lowercase()?.contains(q) == true ||
                model.tenant?.fullName?.lowercase()?.contains(q) == true ||
                model.tenant?.mobileNumber?.contains(q) == true
            matchesProp && matchesFilter && matchesSearch
        }
    }

    val occupiedCount = remember(roomModels, selectedPropertyId) {
        roomModels.count {
            (selectedPropertyId == null || it.unit.propertyId == selectedPropertyId) &&
                it.effectiveOccupancy == "OCCUPIED"
        }
    }
    val totalScopedCount = remember(roomModels, selectedPropertyId) {
        roomModels.count { selectedPropertyId == null || it.unit.propertyId == selectedPropertyId }
    }
    val vacantCount = maxOf(0, totalScopedCount - occupiedCount)

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("screen_rooms"),
        containerColor = ScreenBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            RbbBrandedTopBar(
                actions = {
                    Surface(
                        onClick = onManageTenants,
                        shape = RoundedCornerShape(20.dp),
                        color = IceBlueSurface,
                        border = BorderStroke(1.dp, BorderSubtle),
                        modifier = Modifier.testTag("rooms_manage_tenants_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.People,
                                contentDescription = null,
                                tint = NavyPrimary,
                                modifier = Modifier.size(17.dp)
                            )
                            Text(
                                text = stringResource(R.string.action_manage_tenants),
                                style = MaterialTheme.typography.labelMedium,
                                color = NavyPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            if (state.properties.isNotEmpty()) {
                FloatingActionButton(
                    onClick = {
                        val targetPropId = selectedPropertyId ?: state.properties.first().propertyId
                        onAddUnit(targetPropId)
                    },
                    containerColor = BrandBlue,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("rooms_add_fab")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.add_unit))
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(ScreenBackground)
                .padding(innerPadding)
                .testTag("rooms_list"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Summary + Bulk Create + Property Selector header
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.rooms_title),
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = (-0.3).sp
                                ),
                                color = NavyPrimary
                            )
                            Text(
                                text = stringResource(
                                    R.string.rooms_summary_line,
                                    totalScopedCount,
                                    occupiedCount,
                                    vacantCount
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        if (state.properties.isNotEmpty()) {
                            Surface(
                                onClick = { onBulkCreateUnits(selectedPropertyId ?: state.properties.firstOrNull()?.propertyId) },
                                shape = RoundedCornerShape(12.dp),
                                color = SurfaceWhite,
                                border = BorderStroke(1.dp, BrandBlue.copy(alpha = 0.4f)),
                                modifier = Modifier.testTag("rooms_bulk_create_btn")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.GridView,
                                        contentDescription = null,
                                        tint = BrandBlue,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.action_bulk_create_short),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = BrandBlue,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    // Property filter selector when multiple properties exist
                    if (state.properties.size > 1) {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            val selectedPropName = selectedPropertyId?.let { propertiesById[it]?.propertyName }
                                ?: stringResource(R.string.dashboard_all_properties)
                            Surface(
                                onClick = { showPropertyMenu = true },
                                shape = RoundedCornerShape(12.dp),
                                color = SurfaceWhite,
                                border = BorderStroke(1.dp, BorderSubtle),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("rooms_property_filter")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            Icons.Filled.Apartment,
                                            contentDescription = null,
                                            tint = BrandBlue,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = selectedPropName,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = NavyPrimary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    Icon(
                                        Icons.Filled.KeyboardArrowDown,
                                        contentDescription = null,
                                        tint = TextSecondary
                                    )
                                }
                            }
                            DropdownMenu(
                                expanded = showPropertyMenu,
                                onDismissRequest = { showPropertyMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.dashboard_all_properties)) },
                                    onClick = {
                                        selectedPropertyId = null
                                        showPropertyMenu = false
                                    }
                                )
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
                    }

                    RbbSearchBar(
                        query = searchQuery,
                        onQueryChange = { searchQuery = it },
                        placeholder = stringResource(R.string.rooms_search_placeholder)
                    )

                    RbbFilterChipsRow(
                        options = listOf(
                            "ALL" to stringResource(R.string.filter_all),
                            "OCCUPIED" to stringResource(R.string.status_occupied),
                            "VACANT" to stringResource(R.string.status_vacant),
                            "RESIDENTIAL" to stringResource(R.string.filter_residential),
                            "COMMERCIAL" to stringResource(R.string.filter_commercial)
                        ),
                        selectedKey = selectedFilter,
                        onSelect = { selectedFilter = it }
                    )
                }
            }

            if (state.properties.isEmpty()) {
                item {
                    RbbEmptyState(
                        icon = Icons.Filled.Apartment,
                        title = stringResource(R.string.empty_properties),
                        subtitle = stringResource(R.string.rooms_empty_no_properties),
                        actionLabel = stringResource(R.string.action_add_property),
                        onAction = onAddProperty
                    )
                }
            } else if (filteredRooms.isEmpty()) {
                item {
                    RbbEmptyState(
                        icon = Icons.Filled.MeetingRoom,
                        title = stringResource(R.string.rooms_empty_title),
                        subtitle = stringResource(R.string.rooms_empty_subtitle),
                        actionLabel = if (roomModels.isEmpty()) stringResource(R.string.action_bulk_create_units) else null,
                        onAction = if (roomModels.isEmpty()) {
                            { onBulkCreateUnits(selectedPropertyId ?: state.properties.first().propertyId) }
                        } else null
                    )
                }
            } else {
                items(filteredRooms, key = { it.unit.unitId }) { model ->
                    RoomOverviewCard(
                        model = model,
                        onClick = { onOpenUnitDetails(model.unit.unitId) }
                    )
                }
            }
        }
    }
}

@Composable
private fun RoomOverviewCard(
    model: RoomCardModel,
    onClick: () -> Unit
) {
    val isCommercial = model.unit.unitType.uppercase() in setOf("SHOP", "OFFICE")
    val isOccupied = model.effectiveOccupancy == "OCCUPIED"

    RbbCard(
        onClick = onClick,
        modifier = Modifier.testTag("room_card_${model.unit.unitId}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isOccupied) IceBlueSurface else SoftOrangeSurface),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isCommercial) Icons.Filled.Storefront else Icons.Filled.MeetingRoom,
                        contentDescription = null,
                        tint = if (isOccupied) BrandBlue else StatusOrange,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = model.unit.unitName,
                        style = MaterialTheme.typography.titleMedium,
                        color = NavyPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = model.property?.propertyName.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            OccupancyPill(status = model.effectiveOccupancy)
        }

        Spacer(Modifier.height(10.dp))

        // Tenant & Move-in Date row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Filled.Person,
                    contentDescription = null,
                    tint = if (model.tenant != null) NavyPrimary else TextMuted,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = model.tenant?.fullName ?: stringResource(R.string.rooms_vacant_no_tenant),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (model.tenant != null) TextPrimary else TextMuted,
                    fontWeight = if (model.tenant != null) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (model.activeTenancy != null) {
                Text(
                    text = stringResource(
                        R.string.rooms_move_in_short,
                        DateUtils.formatDisplayDate(model.activeTenancy.moveInDate)
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // Rent & Independent Room Outstanding row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(ScreenBackground)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = stringResource(R.string.label_monthly_rent),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
                Text(
                    text = MoneyFormatter.formatPaise(model.activeTenancy?.monthlyRentPaise ?: model.unit.monthlyRentPaise),
                    style = MaterialTheme.typography.titleSmall,
                    color = NavyPrimary,
                    fontWeight = FontWeight.Bold
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = stringResource(R.string.rooms_independent_outstanding),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
                Text(
                    text = MoneyFormatter.formatPaise(model.independentOutstandingPaise),
                    style = MaterialTheme.typography.titleSmall,
                    color = if (model.independentOutstandingPaise > 0L) StatusRed else StatusGreen,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
