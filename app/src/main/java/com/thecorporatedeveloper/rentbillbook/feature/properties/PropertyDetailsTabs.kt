package com.thecorporatedeveloper.rentbillbook.feature.properties

import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.SingleBed
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.thecorporatedeveloper.rentbillbook.R
import com.thecorporatedeveloper.rentbillbook.core.common.MoneyFormatter
import com.thecorporatedeveloper.rentbillbook.core.database.PropertyEntity
import com.thecorporatedeveloper.rentbillbook.core.database.TenancyEntity
import com.thecorporatedeveloper.rentbillbook.core.database.TenantEntity
import com.thecorporatedeveloper.rentbillbook.core.database.UnitEntity
import com.thecorporatedeveloper.rentbillbook.core.designsystem.StatusPill
import com.thecorporatedeveloper.rentbillbook.domain.model.UnitType
import com.thecorporatedeveloper.rentbillbook.feature.auth.HeaderBuildingsArtwork
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookUiState
import com.thecorporatedeveloper.rentbillbook.feature.tenants.TenantAvatar
import com.thecorporatedeveloper.rentbillbook.ui.theme.BorderSubtle
import com.thecorporatedeveloper.rentbillbook.ui.theme.BrandBlue
import com.thecorporatedeveloper.rentbillbook.ui.theme.DividerLight
import com.thecorporatedeveloper.rentbillbook.ui.theme.IceBlueSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.LightBlueCard
import com.thecorporatedeveloper.rentbillbook.ui.theme.NavyPrimary
import com.thecorporatedeveloper.rentbillbook.ui.theme.PropHeaderBottom
import com.thecorporatedeveloper.rentbillbook.ui.theme.PropHeaderMid
import com.thecorporatedeveloper.rentbillbook.ui.theme.PropHeaderTop
import com.thecorporatedeveloper.rentbillbook.ui.theme.PropertySheetBg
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

data class PropertyUnitSummary(
    val totalUnits: Int,
    val occupiedUnits: Int,
    val vacantUnits: Int
)

data class PropertyRoomRowModel(
    val unit: UnitEntity,
    val activeTenancy: TenancyEntity?,
    val assignedTenant: TenantEntity?,
    val isOccupied: Boolean = activeTenancy != null || unit.occupancyStatus == "OCCUPIED"
)

data class PropertyTenantRowModel(
    val tenant: TenantEntity,
    val relevantTenancy: TenancyEntity,
    val assignedUnit: UnitEntity?,
    val isActive: Boolean,
    val assignedRoomNames: String = assignedUnit?.unitName.orEmpty()
)

/**
 * Pure, deterministic filtering and statistics logic for Property Details tabs.
 * Ensures strict propertyId scoping, zero duplicate tenants, and accurate dynamic unit/tenancy counts.
 */
object PropertyDetailsFilters {

    fun unitSummary(units: List<UnitEntity>, propertyId: String): PropertyUnitSummary {
        val propUnits = units.filter { it.propertyId == propertyId }
        val occupied = propUnits.count { it.occupancyStatus == "OCCUPIED" }
        val vacant = propUnits.size - occupied
        return PropertyUnitSummary(
            totalUnits = propUnits.size,
            occupiedUnits = occupied,
            vacantUnits = vacant
        )
    }

    /**
     * Dynamically derives occupancy counts from actual unit and active tenancy records.
     * When tenancy records exist for the property, active tenancies are the authoritative source of occupancy;
     * otherwise falls back to unit.occupancyStatus.
     */
    fun unitSummary(
        units: List<UnitEntity>,
        tenancies: List<TenancyEntity>,
        propertyId: String
    ): PropertyUnitSummary {
        val propUnits = units.filter { it.propertyId == propertyId }
        val propTenancies = tenancies.filter { it.propertyId == propertyId }
        val activeUnitIds = propTenancies
            .filter { it.tenancyStatus == "ACTIVE" }
            .map { it.unitId }
            .toSet()

        val occupied = propUnits.count { unit ->
            if (propTenancies.isNotEmpty()) {
                unit.unitId in activeUnitIds
            } else {
                unit.occupancyStatus == "OCCUPIED"
            }
        }
        val vacant = propUnits.size - occupied
        return PropertyUnitSummary(
            totalUnits = propUnits.size,
            occupiedUnits = occupied,
            vacantUnits = vacant
        )
    }

    fun roomsForProperty(
        state: RentBillBookUiState,
        propertyId: String,
        searchQuery: String = "",
        occupancyFilter: String = "ALL"
    ): List<PropertyRoomRowModel> {
        val propUnits = state.units
            .filter { it.propertyId == propertyId }
            .sortedBy { it.unitName.lowercase() }
        val propTenancies = state.tenancies.filter { it.propertyId == propertyId }
        val activeTenancyByUnit = propTenancies
            .filter { it.tenancyStatus == "ACTIVE" }
            .associateBy { it.unitId }
        val tenantsById = state.tenants.associateBy { it.tenantId }
        val q = searchQuery.trim()

        return propUnits.map { unit ->
            val tenancy = activeTenancyByUnit[unit.unitId]
            val tenant = tenancy?.let { tenantsById[it.tenantId] }
            val occupied = if (propTenancies.isNotEmpty()) {
                tenancy != null
            } else {
                unit.occupancyStatus == "OCCUPIED"
            }
            PropertyRoomRowModel(
                unit = unit,
                activeTenancy = tenancy,
                assignedTenant = tenant,
                isOccupied = occupied
            )
        }.filter { row ->
            val matchesOcc = when (occupancyFilter) {
                "OCCUPIED" -> row.isOccupied
                "VACANT" -> !row.isOccupied
                else -> true
            }
            val matchesQuery = q.isEmpty() ||
                row.unit.unitName.contains(q, ignoreCase = true) ||
                (row.unit.floor?.contains(q, ignoreCase = true) == true) ||
                UnitType.fromString(row.unit.unitType).label.contains(q, ignoreCase = true) ||
                (row.assignedTenant?.fullName?.contains(q, ignoreCase = true) == true)
            matchesOcc && matchesQuery
        }
    }

    fun tenantsForProperty(
        state: RentBillBookUiState,
        propertyId: String,
        searchQuery: String = "",
        statusFilter: String = "ALL"
    ): List<PropertyTenantRowModel> {
        val propTenancies = state.tenancies.filter { it.propertyId == propertyId }
        if (propTenancies.isEmpty()) return emptyList()

        val unitsById = state.units.associateBy { it.unitId }
        val tenantsById = state.tenants.associateBy { it.tenantId }
        val tenanciesByTenant = propTenancies.groupBy { it.tenantId }
        val q = searchQuery.trim()

        // One deduplicated row per tenant linked to this property (supports multi-room tenants)
        return tenanciesByTenant.mapNotNull { (tenantId, tenancies) ->
            val tenant = tenantsById[tenantId] ?: return@mapNotNull null
            val activeList = tenancies.filter { it.tenancyStatus == "ACTIVE" }
            val chosen = activeList.firstOrNull() ?: tenancies.maxByOrNull { it.moveOutDate ?: it.moveInDate }
                ?: return@mapNotNull null
            val unit = unitsById[chosen.unitId]
            val roomNames = if (activeList.isNotEmpty()) {
                activeList.mapNotNull { unitsById[it.unitId]?.unitName }.distinct().sorted().joinToString(", ")
            } else {
                unit?.unitName.orEmpty()
            }
            PropertyTenantRowModel(
                tenant = tenant,
                relevantTenancy = chosen,
                assignedUnit = unit,
                isActive = activeList.isNotEmpty(),
                assignedRoomNames = roomNames
            )
        }.sortedWith(
            compareByDescending<PropertyTenantRowModel> { it.isActive }
                .thenBy { it.tenant.fullName.lowercase() }
        ).filter { row ->
            val matchesStatus = when (statusFilter) {
                "ACTIVE" -> row.isActive
                "MOVED_OUT" -> !row.isActive
                else -> true
            }
            val matchesQuery = q.isEmpty() ||
                row.tenant.fullName.contains(q, ignoreCase = true) ||
                row.tenant.mobileNumber.contains(q, ignoreCase = true) ||
                row.assignedRoomNames.contains(q, ignoreCase = true)
            matchesStatus && matchesQuery
        }
    }
}

/**
 * Dark-blue gradient Property Details hero header with white back/edit actions,
 * Property Name + location, stylized building skyline illustration, and curved sheet overlap.
 */
@Composable
internal fun PropertyDetailsGradientHeader(
    property: PropertyEntity,
    onBack: () -> Unit,
    onEditProperty: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.linearGradient(
                    colors = listOf(PropHeaderTop, PropHeaderMid, PropHeaderBottom)
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
        ) {
            // Top action bar: Back & Edit
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("property_details_back_btn")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White
                    )
                }
                IconButton(
                    onClick = onEditProperty,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("edit_property_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = stringResource(R.string.title_edit_property),
                        tint = Color.White
                    )
                }
            }

            // Title + Address + Building Artwork
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 12.dp, bottom = 26.dp)
            ) {
                HeaderBuildingsArtwork(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .width(126.dp)
                        .height(82.dp)
                        .testTag("property_header_artwork")
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 116.dp, bottom = 6.dp)
                ) {
                    Text(
                        text = property.propertyName,
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.LocationOn,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.90f),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = property.address,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.90f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Curved light sheet cap at the bottom of the dark-blue gradient header
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(22.dp)
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .background(PropertySheetBg)
        )
    }
}

/**
 * Property information card showing building icon or property photo, property type, and address.
 */
@Composable
internal fun PropertyInfoCard(
    property: PropertyEntity,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("property_info_card"),
        shape = RoundedCornerShape(18.dp),
        color = LightBlueCard,
        shadowElevation = 2.dp,
        border = BorderStroke(1.dp, SurfaceWhite)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!property.photoPath.isNullOrBlank()) {
                AsyncImage(
                    model = Uri.parse(property.photoPath),
                    contentDescription = property.propertyName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(SurfaceWhite),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Apartment,
                        contentDescription = property.propertyType,
                        tint = BrandBlue,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Bolt,
                        contentDescription = null,
                        tint = StatusOrange,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (property.defaultElectricityRatePaise > 0L) {
                            stringResource(
                                R.string.property_electricity_rate_display,
                                MoneyFormatter.formatRupees(property.defaultElectricityRatePaise)
                            )
                        } else {
                            stringResource(R.string.property_electricity_rate_not_set)
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = if (property.defaultElectricityRatePaise > 0L) NavyPrimary else StatusOrange,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.LocationOn,
                        contentDescription = null,
                        tint = TextSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = property.address,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * 3-column summary card displaying Total Units, Occupied, and Vacant counts with colored icons.
 */
@Composable
internal fun PropertyStatsSummaryCard(
    summary: PropertyUnitSummary,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("property_summary_strip"),
        shape = RoundedCornerShape(18.dp),
        color = SurfaceWhite,
        shadowElevation = 2.dp,
        border = BorderStroke(1.dp, BorderSubtle.copy(alpha = 0.7f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PropertyStatColumn(
                icon = Icons.Filled.Apartment,
                iconTint = BrandBlue,
                value = summary.totalUnits.toString(),
                valueColor = NavyPrimary,
                label = stringResource(R.string.property_total_units),
                modifier = Modifier
                    .weight(1f)
                    .testTag("property_stat_total")
            )
            VerticalDivider(modifier = Modifier.height(44.dp), color = DividerLight)
            PropertyStatColumn(
                icon = Icons.Filled.Person,
                iconTint = StatusGreen,
                value = summary.occupiedUnits.toString(),
                valueColor = StatusGreen,
                label = stringResource(R.string.status_occupied),
                modifier = Modifier
                    .weight(1f)
                    .testTag("property_stat_occupied")
            )
            VerticalDivider(modifier = Modifier.height(44.dp), color = DividerLight)
            PropertyStatColumn(
                icon = Icons.Filled.SingleBed,
                iconTint = StatusOrange,
                value = summary.vacantUnits.toString(),
                valueColor = StatusOrange,
                label = stringResource(R.string.status_vacant),
                modifier = Modifier
                    .weight(1f)
                    .testTag("property_stat_vacant")
            )
        }
    }
}

@Composable
private fun PropertyStatColumn(
    icon: ImageVector,
    iconTint: Color,
    value: String,
    valueColor: Color,
    label: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            color = valueColor,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Rounded segmented tab switcher for Rooms (N) and Tenants (M) with smooth color animation.
 */
@Composable
internal fun PropertySegmentedTabBar(
    selectedTab: Int,
    roomsCount: Int,
    tenantsCount: Int,
    onSelectTab: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("property_details_tab_bar"),
        shape = RoundedCornerShape(16.dp),
        color = SurfaceWhite,
        shadowElevation = 2.dp,
        border = BorderStroke(1.dp, BorderSubtle.copy(alpha = 0.7f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SegmentedTabSegment(
                icon = Icons.Filled.MeetingRoom,
                label = "${stringResource(R.string.tab_rooms)} ($roomsCount)",
                selected = selectedTab == 0,
                onClick = { onSelectTab(0) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("tab_rooms")
            )
            SegmentedTabSegment(
                icon = Icons.Filled.People,
                label = "${stringResource(R.string.tab_tenants)} ($tenantsCount)",
                selected = selectedTab == 1,
                onClick = { onSelectTab(1) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("tab_tenants")
            )
        }
    }
}

@Composable
private fun SegmentedTabSegment(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) NavyPrimary else Color.Transparent,
        animationSpec = tween(durationMillis = 180),
        label = "tab_bg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) Color.White else NavyPrimary,
        animationSpec = tween(durationMillis = 180),
        label = "tab_content"
    )

    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
        shape = RoundedCornerShape(12.dp),
        color = bgColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(7.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = contentColor,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Pill filter chips row matching the Property Details reference (navy filled selected, crisp white unselected).
 */
@Composable
internal fun PropertyPillFilterRow(
    options: List<Pair<String, String>>,
    selectedKey: String,
    onSelect: (String) -> Unit,
    tagPrefix: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        options.forEach { (key, label) ->
            val selected = key == selectedKey
            Surface(
                onClick = { onSelect(key) },
                modifier = Modifier
                    .heightIn(min = 38.dp)
                    .testTag("${tagPrefix}_$key"),
                shape = RoundedCornerShape(50),
                color = if (selected) NavyPrimary else SurfaceWhite,
                shadowElevation = if (selected) 2.dp else 1.dp,
                border = if (selected) null else BorderStroke(1.dp, BorderSubtle)
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) Color.White else NavyPrimary,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * Elevated rounded white Room/Unit card matching the Property Details Rooms tab reference.
 */
@Composable
internal fun PropertyRoomCard(
    row: PropertyRoomRowModel,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val unit = row.unit
    val isCommercial = unit.unitType == "SHOP" || unit.unitType == "OFFICE"
    val unitTypeAndFloor = buildString {
        append(UnitType.fromString(unit.unitType).label)
        if (!unit.floor.isNullOrBlank()) append(" • ${unit.floor}")
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("property_room_row_${unit.unitId}"),
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = SurfaceWhite,
        shadowElevation = 2.dp,
        border = BorderStroke(1.dp, BorderSubtle.copy(alpha = 0.65f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (isCommercial) SoftPurpleSurface else IceBlueSurface),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isCommercial) Icons.Filled.Storefront else Icons.Filled.MeetingRoom,
                    contentDescription = UnitType.fromString(unit.unitType).label,
                    tint = if (isCommercial) StatusPurple else BrandBlue,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = unit.unitName,
                    style = MaterialTheme.typography.titleMedium,
                    color = NavyPrimary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = row.assignedTenant?.fullName ?: stringResource(R.string.status_vacant),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (row.assignedTenant != null) TextPrimary else TextSecondary,
                    fontWeight = if (row.assignedTenant != null) FontWeight.Medium else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = unitTypeAndFloor,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            if (row.isOccupied) {
                StatusPill(
                    text = stringResource(R.string.status_occupied),
                    containerColor = SoftGreenSurface,
                    contentColor = StatusGreen
                )
            } else {
                StatusPill(
                    text = stringResource(R.string.status_vacant),
                    containerColor = SoftRedSurface,
                    contentColor = StatusRed
                )
            }
            Spacer(Modifier.width(6.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Open ${unit.unitName}",
                tint = TextMuted,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/**
 * Elevated rounded white Tenant card matching the Property Details Tenants tab reference.
 */
@Composable
internal fun PropertyTenantCard(
    row: PropertyTenantRowModel,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("property_tenant_row_${row.tenant.tenantId}"),
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = SurfaceWhite,
        shadowElevation = 2.dp,
        border = BorderStroke(1.dp, BorderSubtle.copy(alpha = 0.65f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TenantAvatar(
                name = row.tenant.fullName,
                photoPath = row.tenant.profilePhotoPath,
                size = 46
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = row.tenant.fullName,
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
                        tint = TextPrimary,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = row.tenant.mobileNumber,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (row.assignedRoomNames.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Home,
                            contentDescription = null,
                            tint = BrandBlue,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = row.assignedRoomNames,
                            style = MaterialTheme.typography.labelMedium,
                            color = BrandBlue,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            if (row.isActive) {
                StatusPill(
                    text = stringResource(R.string.status_active),
                    containerColor = SoftGreenSurface,
                    contentColor = StatusGreen
                )
            } else {
                StatusPill(
                    text = stringResource(R.string.status_moved_out),
                    containerColor = SoftOrangeSurface,
                    contentColor = StatusOrange
                )
            }
            Spacer(Modifier.width(6.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Open ${row.tenant.fullName}",
                tint = TextMuted,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/**
 * Context-aware bottom action bar for Property Details:
 * - Rooms tab: full-width "+ Add Room / Unit" dark navy pill button
 * - Tenants tab: two balanced pill buttons ("Assign Tenant" outlined + "Add Tenant" filled)
 */
@Composable
internal fun PropertyDetailsBottomBar(
    selectedTab: Int,
    onAddUnit: () -> Unit,
    onBulkCreateUnits: () -> Unit = {},
    onAssignTenant: () -> Unit,
    onAddTenant: () -> Unit
) {
    Surface(
        color = SurfaceWhite,
        shadowElevation = 6.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            if (selectedTab == 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onBulkCreateUnits,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 50.dp)
                            .testTag("property_bulk_create_units_btn"),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.5.dp, BrandBlue),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = SurfaceWhite,
                            contentColor = BrandBlue
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Layers,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.action_bulk_create_short),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Button(
                        onClick = onAddUnit,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 50.dp)
                            .testTag("property_add_unit_btn"),
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.action_add_room_unit),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onAssignTenant,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 50.dp)
                            .testTag("property_assign_tenant_btn"),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.5.dp, BrandBlue),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = SurfaceWhite,
                            contentColor = BrandBlue
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MeetingRoom,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.action_assign_tenant),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Button(
                        onClick = onAddTenant,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 50.dp)
                            .testTag("property_add_tenant_btn"),
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PersonAdd,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.add_tenant),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
