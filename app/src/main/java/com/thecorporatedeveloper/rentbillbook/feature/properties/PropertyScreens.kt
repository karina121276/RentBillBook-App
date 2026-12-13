package com.thecorporatedeveloper.rentbillbook.feature.properties

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbErrorState
import com.thecorporatedeveloper.rentbillbook.core.designsystem.ShimmerListScreen
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.thecorporatedeveloper.rentbillbook.R
import com.thecorporatedeveloper.rentbillbook.core.common.AttachmentStorageManager
import com.thecorporatedeveloper.rentbillbook.core.common.DateUtils
import com.thecorporatedeveloper.rentbillbook.core.common.MediaHelper
import com.thecorporatedeveloper.rentbillbook.core.common.MoneyFormatter
import com.thecorporatedeveloper.rentbillbook.core.common.rememberCameraCaptureController
import com.thecorporatedeveloper.rentbillbook.core.designsystem.EntityDeleteArchiveDialog
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbAmountField
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbBrandedTopBar
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbCard
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbDatePickerField
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbEmptyState
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbFilterChipsRow
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbGradientPillButton
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbHeroBannerCard
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbPrimaryButton
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbSearchBar
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbTopBar
import com.thecorporatedeveloper.rentbillbook.core.designsystem.StatusPill
import com.thecorporatedeveloper.rentbillbook.domain.model.EntityDeleteImpact
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookUiState
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookViewModel
import com.thecorporatedeveloper.rentbillbook.ui.theme.LightBlueCard
import com.thecorporatedeveloper.rentbillbook.ui.theme.NavyPrimary
import com.thecorporatedeveloper.rentbillbook.ui.theme.PropertySheetBg
import com.thecorporatedeveloper.rentbillbook.ui.theme.ScreenBackground
import com.thecorporatedeveloper.rentbillbook.ui.theme.SettingsSkyTop
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftGreenSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftRedSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusGreen
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusRed
import com.thecorporatedeveloper.rentbillbook.ui.theme.SurfaceWhite
import com.thecorporatedeveloper.rentbillbook.ui.theme.TextMuted
import com.thecorporatedeveloper.rentbillbook.ui.theme.TextSecondary

/**
 * Screen 06: Property List
 */
@Composable
fun PropertyListScreen(
    state: RentBillBookUiState,
    onOpenProperty: (String) -> Unit,
    onAddProperty: () -> Unit,
    onOpenTenants: () -> Unit
) {
    var search by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("ALL") }

    val filtered = state.properties.filter { prop ->
        val matchesQuery = search.isBlank() ||
            prop.propertyName.contains(search, ignoreCase = true) ||
            prop.address.contains(search, ignoreCase = true)
        val matchesFilter = filter == "ALL" || prop.propertyType.contains(filter, ignoreCase = true)
        matchesQuery && matchesFilter
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ScreenBackground)
            .testTag("screen_property_list")
    ) {
        RbbBrandedTopBar(
            actions = {
                IconButton(
                    onClick = onOpenTenants,
                    modifier = Modifier.testTag("open_all_tenants_btn")
                ) {
                    Icon(
                        Icons.Filled.PersonAdd,
                        contentDescription = "Tenants",
                        tint = NavyPrimary
                    )
                }
            }
        )

        when {
            state.isInitialLoading -> {
                ShimmerListScreen(
                    modifier = Modifier.weight(1f),
                    testTag = "shimmer_properties"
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
                        testTag = "error_properties"
                    )
                }
            }
            else -> {
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                RbbHeroBannerCard(
                    title = stringResource(R.string.title_properties),
                    subtitle = stringResource(R.string.banner_properties_subtitle),
                    illustrationRes = R.drawable.ill_properties_banner,
                    illustrationContentDescription = "Properties building illustration",
                    backdropColor = LightBlueCard,
                    modifier = Modifier.testTag("properties_hero_banner")
                )
            }

            item {
                RbbSearchBar(
                    query = search,
                    onQueryChange = { search = it },
                    placeholder = stringResource(R.string.search_properties_placeholder)
                )
            }

            item {
                RbbFilterChipsRow(
                    options = listOf(
                        "ALL" to "All (${state.properties.size})",
                        "Residential" to "Residential",
                        "Commercial" to "Commercial",
                        "Mixed" to "Mixed"
                    ),
                    selectedKey = filter,
                    onSelect = { filter = it }
                )
            }

            if (filtered.isEmpty()) {
                item {
                    RbbEmptyState(
                        icon = Icons.Filled.Apartment,
                        title = stringResource(R.string.empty_properties),
                        subtitle = "Add your building, apartment, complex, or shops to begin managing rooms and tenants.",
                        actionLabel = stringResource(R.string.action_add_property),
                        onAction = onAddProperty
                    )
                }
            } else {
                items(filtered, key = { it.propertyId }) { prop ->
                    val propSummary = PropertyDetailsFilters.unitSummary(state.units, state.tenancies, prop.propertyId)
                    val occupied = propSummary.occupiedUnits
                    val totalShown = propSummary.totalUnits
                    RbbCard(
                        modifier = Modifier.testTag("property_card_${prop.propertyId}"),
                        onClick = { onOpenProperty(prop.propertyId) }
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val context = LocalContext.current
                            val photoModel = remember(prop.propertyId, prop.photoPath) {
                                AttachmentStorageManager.resolvePhotoModel(context, prop.photoPath, "property", prop.propertyId)
                            }
                            if (photoModel != null) {
                                AsyncImage(
                                    model = photoModel,
                                    contentDescription = prop.propertyName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(74.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                )
                            } else {
                                Image(
                                    painter = painterResource(id = R.drawable.ill_property_placeholder),
                                    contentDescription = prop.propertyName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(74.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                )
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    prop.propertyName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = NavyPrimary,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(4.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Filled.LocationOn,
                                        contentDescription = null,
                                        tint = NavyPrimary.copy(alpha = 0.7f),
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        prop.address,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        "$totalShown Units",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = NavyPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    StatusPill("$occupied Occupied", SoftGreenSurface, StatusGreen)
                                }
                            }
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = TextMuted
                            )
                        }
                    }
                }
            }
        }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(ScreenBackground)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            RbbPrimaryButton(
                text = stringResource(R.string.action_add_property),
                icon = Icons.Filled.Add,
                onClick = onAddProperty,
                testTag = "add_property_button"
            )
        }
    }
}

/**
 * Screen 07: Property Details — Redesigned single-scroll layout with dark-blue gradient header,
 * Property Info & 3-Stat cards, segmented Rooms/Tenants tabs, independent search/filters,
 * elevated cards, and pinned bottom action bar.
 */
@Composable
fun PropertyDetailsScreen(
    propertyId: String,
    state: RentBillBookUiState,
    onBack: () -> Unit,
    onEditProperty: () -> Unit,
    onOpenUnitDetails: (String) -> Unit,
    onAddUnit: () -> Unit,
    onOpenTenantDetails: (String) -> Unit,
    onAddTenant: () -> Unit,
    onAssignTenant: () -> Unit,
    onBulkCreateUnits: () -> Unit = {}
) {
    val prop = remember(state.properties, propertyId) {
        state.properties.firstOrNull { it.propertyId == propertyId }
    }

    var selectedTab by rememberSaveable(propertyId) { mutableIntStateOf(0) }
    var roomsSearch by rememberSaveable(propertyId) { mutableStateOf("") }
    var roomsFilter by rememberSaveable(propertyId) { mutableStateOf("ALL") }
    var tenantsSearch by rememberSaveable(propertyId) { mutableStateOf("") }
    var tenantsFilter by rememberSaveable(propertyId) { mutableStateOf("ALL") }

    val summary = remember(state.units, state.tenancies, propertyId) {
        PropertyDetailsFilters.unitSummary(state.units, state.tenancies, propertyId)
    }
    val rooms = remember(state.units, state.tenancies, state.tenants, propertyId, roomsSearch, roomsFilter) {
        PropertyDetailsFilters.roomsForProperty(state, propertyId, roomsSearch, roomsFilter)
    }
    val allPropertyTenants = remember(state.tenants, state.tenancies, state.units, propertyId) {
        PropertyDetailsFilters.tenantsForProperty(state, propertyId)
    }
    val activeTenantsCount = remember(allPropertyTenants) { allPropertyTenants.count { it.isActive } }
    val movedOutTenantsCount = remember(allPropertyTenants) { allPropertyTenants.count { !it.isActive } }
    val filteredTenants = remember(state.tenants, state.tenancies, state.units, propertyId, tenantsSearch, tenantsFilter) {
        PropertyDetailsFilters.tenantsForProperty(state, propertyId, tenantsSearch, tenantsFilter)
    }

    if (prop == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(PropertySheetBg)
                .testTag("screen_property_details")
        ) {
            RbbTopBar(title = "Property", onBack = onBack)
            RbbEmptyState(
                icon = Icons.Filled.Apartment,
                title = "Property not found",
                subtitle = "Please return to your property list."
            )
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PropertySheetBg)
            .testTag("screen_property_details")
    ) {
        // Single cohesive vertical scroll for the entire screen (no nested vertical scroll areas)
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag(if (selectedTab == 0) "property_tab_rooms_content" else "property_tab_tenants_content"),
            contentPadding = PaddingValues(bottom = 20.dp)
        ) {
            // 1. Dark-blue gradient header with building artwork and curved bottom edge
            item(key = "header") {
                PropertyDetailsGradientHeader(
                    property = prop,
                    onBack = onBack,
                    onEditProperty = onEditProperty
                )
            }

            // 2. Property info card
            item(key = "property_info") {
                PropertyInfoCard(
                    property = prop,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                Spacer(Modifier.height(12.dp))
            }

            // 3. 3-Stat summary card (Total Units, Occupied, Vacant)
            item(key = "stats_summary") {
                PropertyStatsSummaryCard(
                    summary = summary,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                Spacer(Modifier.height(14.dp))
            }

            // 4. Rounded segmented tabs: Rooms (N) | Tenants (M)
            item(key = "segmented_tabs") {
                PropertySegmentedTabBar(
                    selectedTab = selectedTab,
                    roomsCount = summary.totalUnits,
                    tenantsCount = allPropertyTenants.size,
                    onSelectTab = { selectedTab = it },
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                Spacer(Modifier.height(12.dp))
            }

            // 5. Tab-specific search bar and filter chips (preserved independently per tab)
            if (selectedTab == 0) {
                item(key = "rooms_controls") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    ) {
                        RbbSearchBar(
                            query = roomsSearch,
                            onQueryChange = { roomsSearch = it },
                            placeholder = stringResource(R.string.property_search_rooms_hint),
                            modifier = Modifier.testTag("property_rooms_search")
                        )
                        Spacer(Modifier.height(10.dp))
                        PropertyPillFilterRow(
                            options = listOf(
                                "ALL" to "All (${summary.totalUnits})",
                                "OCCUPIED" to "${stringResource(R.string.status_occupied)} (${summary.occupiedUnits})",
                                "VACANT" to "${stringResource(R.string.status_vacant)} (${summary.vacantUnits})"
                            ),
                            selectedKey = roomsFilter,
                            onSelect = { roomsFilter = it },
                            tagPrefix = "rooms_filter"
                        )
                        Spacer(Modifier.height(12.dp))
                    }
                }

                if (rooms.isEmpty()) {
                    item(key = "rooms_empty") {
                        Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                            RbbEmptyState(
                                icon = Icons.Filled.MeetingRoom,
                                title = if (summary.totalUnits == 0) stringResource(R.string.empty_units) else "No matching units",
                                subtitle = if (summary.totalUnits == 0) {
                                    "Add rooms, flats, shops, or offices inside this property."
                                } else {
                                    "Try clearing your search or switching the occupancy filter."
                                },
                                actionLabel = if (summary.totalUnits == 0) stringResource(R.string.action_add_room_unit) else null,
                                onAction = if (summary.totalUnits == 0) onAddUnit else null
                            )
                        }
                    }
                } else {
                    items(rooms, key = { "room_${it.unit.unitId}" }) { row ->
                        PropertyRoomCard(
                            row = row,
                            onClick = { onOpenUnitDetails(row.unit.unitId) },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 5.dp)
                        )
                    }
                }
            } else {
                item(key = "tenants_controls") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    ) {
                        RbbSearchBar(
                            query = tenantsSearch,
                            onQueryChange = { tenantsSearch = it },
                            placeholder = stringResource(R.string.property_search_tenants_hint),
                            modifier = Modifier.testTag("property_tenants_search")
                        )
                        Spacer(Modifier.height(10.dp))
                        PropertyPillFilterRow(
                            options = listOf(
                                "ALL" to "All (${allPropertyTenants.size})",
                                "ACTIVE" to "${stringResource(R.string.status_active)} ($activeTenantsCount)",
                                "MOVED_OUT" to "${stringResource(R.string.status_moved_out)} ($movedOutTenantsCount)"
                            ),
                            selectedKey = tenantsFilter,
                            onSelect = { tenantsFilter = it },
                            tagPrefix = "tenants_filter"
                        )
                        Spacer(Modifier.height(12.dp))
                    }
                }

                if (filteredTenants.isEmpty()) {
                    item(key = "tenants_empty") {
                        Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                            RbbEmptyState(
                                icon = Icons.Filled.People,
                                title = if (allPropertyTenants.isEmpty()) "No tenants in this property" else "No matching tenants",
                                subtitle = if (allPropertyTenants.isEmpty()) {
                                    "Add a new tenant or assign an existing tenant to a vacant unit in this property."
                                } else {
                                    "Try clearing your search or switching the status filter."
                                },
                                actionLabel = if (allPropertyTenants.isEmpty()) stringResource(R.string.add_tenant) else null,
                                onAction = if (allPropertyTenants.isEmpty()) onAddTenant else null
                            )
                        }
                    }
                } else {
                    items(filteredTenants, key = { "tenant_${it.tenant.tenantId}" }) { row ->
                        PropertyTenantCard(
                            row = row,
                            onClick = { onOpenTenantDetails(row.tenant.tenantId) },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }

        // Pinned context-aware bottom action bar
        PropertyDetailsBottomBar(
            selectedTab = selectedTab,
            onAddUnit = onAddUnit,
            onBulkCreateUnits = onBulkCreateUnits,
            onAssignTenant = onAssignTenant,
            onAddTenant = onAddTenant
        )
    }
}

/**
 * Screen 08: Redesigned Add Property / Edit Property screen matching Reference Image 1.
 * Single vertical scroll with header illustration, camera/gallery/remove photo upload,
 * edit-mode summary & dynamic unit stats, rounded inputs, blue property-type chips,
 * strict unit-count validation, duplicate-submission prevention, and pinned keyboard-aware CTA.
 */
@Composable
fun AddEditPropertyScreen(
    propertyId: String?,
    state: RentBillBookUiState,
    viewModel: RentBillBookViewModel,
    onBack: () -> Unit,
    onSaved: (String) -> Unit,
    onDeleted: () -> Unit = onBack
) {
    val context = LocalContext.current
    val existing = remember(state.properties, propertyId) {
        propertyId?.let { id -> state.properties.firstOrNull { it.propertyId == id } }
    }
    val existingUnitSummary = remember(state.units, state.tenancies, existing?.propertyId) {
        if (existing != null) {
            PropertyDetailsFilters.unitSummary(state.units, state.tenancies, existing.propertyId)
        } else {
            PropertyUnitSummary(0, 0, 0)
        }
    }
    val existingUnitCount = existingUnitSummary.totalUnits
    val displayedTotalForEdit = existingUnitSummary.totalUnits
    val displayedVacantForEdit = existingUnitSummary.vacantUnits

    val preservedType = remember(existing) {
        existing?.propertyType?.trim()?.takeIf { it.isNotEmpty() } ?: "Residential Building"
    }

    var name by remember(existing?.propertyId) { mutableStateOf(existing?.propertyName ?: "") }
    var address by remember(existing?.propertyId) { mutableStateOf(existing?.address ?: "") }
    var electricityRateText by remember(existing?.propertyId) {
        mutableStateOf(
            existing?.takeIf { it.defaultElectricityRatePaise > 0L }
                ?.let { MoneyFormatter.paiseToInputString(it.defaultElectricityRatePaise) }
                ?: ""
        )
    }
    var rateEffectiveDate by remember(existing?.propertyId) { mutableStateOf(DateUtils.todayIso()) }
    var notes by remember(existing?.propertyId) { mutableStateOf(existing?.notes ?: "") }
    var photoPath by remember(existing?.propertyId) { mutableStateOf(existing?.photoPath) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }
    var showPhotoSourceDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var deleteImpact by remember { mutableStateOf<EntityDeleteImpact?>(null) }
    var isDeleting by remember { mutableStateOf(false) }

    val parsedRatePaise = MoneyFormatter.parseRupeesToPaise(electricityRateText.ifBlank { "0" }) ?: 0L
    val isRateChangedOnEdit = existing != null && parsedRatePaise != existing.defaultElectricityRatePaise

    LaunchedEffect(showDeleteDialog, existing?.propertyId) {
        if (showDeleteDialog && existing != null) {
            viewModel.getPropertyDeleteImpact(existing.propertyId) { deleteImpact = it }
        }
    }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            val stored = MediaHelper.copyImageUriToAppStorage(context, uri, "property")
            photoPath = stored ?: uri.toString()
        }
    }
    val cameraController = rememberCameraCaptureController(
        prefix = "property",
        onCaptured = { uri ->
            photoPath = uri.toString()
        },
        onPermissionDenied = {
            viewModel.showMessage("Camera permission is needed to take a property photo.")
        }
    )

    val backdropBrush = Brush.verticalGradient(
        colorStops = arrayOf(
            0.0f to SettingsSkyTop,
            0.22f to PropertySheetBg,
            1.0f to PropertySheetBg
        )
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(backdropBrush)
            .testTag("screen_add_edit_property")
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            AddEditPropertyHeader(
                isEdit = existing != null,
                onBack = onBack
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (existing != null) {
                    EditPropertySummarySection(
                        existing = existing,
                        currentPhotoPath = photoPath,
                        displayedTotalUnits = displayedTotalForEdit,
                        occupiedUnits = existingUnitSummary.occupiedUnits,
                        vacantUnits = displayedVacantForEdit,
                        onPickPhoto = { showPhotoSourceDialog = true },
                        onRemovePhoto = { photoPath = null }
                    )
                } else {
                    AddPropertyPhotoCard(
                        photoPath = photoPath,
                        onPickPhoto = { showPhotoSourceDialog = true },
                        onRemovePhoto = { photoPath = null }
                    )
                }

                PropertyRoundedInputField(
                    label = stringResource(R.string.label_property_name),
                    value = name,
                    onValueChange = { name = it; errorText = null },
                    placeholder = "e.g. Shree Apartment",
                    leadingIcon = Icons.Filled.Apartment,
                    required = true,
                    testTag = "input_property_name"
                )

                PropertyRoundedInputField(
                    label = stringResource(R.string.label_location_address),
                    value = address,
                    onValueChange = { address = it; errorText = null },
                    placeholder = "e.g. Nagpur, Maharashtra",
                    leadingIcon = Icons.Filled.LocationOn,
                    required = true,
                    testTag = "input_property_address"
                )

                // V2 Property-Level Default Electricity Rate
                RbbCard {
                    RbbAmountField(
                        label = stringResource(R.string.label_property_default_electricity_rate),
                        value = electricityRateText,
                        onValueChange = { electricityRateText = it; errorText = null },
                        placeholder = "e.g. 12",
                        required = false,
                        leadingIcon = Icons.Filled.Bolt,
                        prefixText = "₹ ",
                        testTag = "input_property_electricity_rate"
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.hint_property_electricity_rate_inherited),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    if (isRateChangedOnEdit) {
                        Spacer(Modifier.height(12.dp))
                        RbbDatePickerField(
                            label = stringResource(R.string.label_rate_effective_from_date),
                            isoDate = rateEffectiveDate,
                            onDateSelected = { rateEffectiveDate = it },
                            required = true,
                            testTag = "input_property_rate_effective_date"
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.hint_rate_future_only),
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }

                PropertyRoundedInputField(
                    label = stringResource(R.string.label_notes_optional),
                    value = notes,
                    onValueChange = { notes = it },
                    placeholder = "e.g. Near market, main road, etc.",
                    leadingIcon = Icons.Filled.Description,
                    required = false,
                    singleLine = false,
                    testTag = "input_property_notes"
                )

                if (existing != null) {
                    OutlinedButton(
                        onClick = { showDeleteDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("delete_property_btn"),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.2.dp, StatusRed.copy(alpha = 0.65f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = SurfaceWhite,
                            contentColor = StatusRed
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Delete,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.action_delete_archive_property),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (!errorText.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = SoftRedSurface,
                        border = BorderStroke(1.dp, StatusRed.copy(alpha = 0.25f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("property_form_error")
                    ) {
                        Text(
                            text = errorText!!,
                            color = StatusRed,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
            }
        }

        // Pinned keyboard-aware Save Property bottom bar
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
                RbbGradientPillButton(
                    text = if (isSaving) stringResource(R.string.action_saving) else stringResource(R.string.action_save_property),
                    icon = Icons.Filled.Check,
                    loading = isSaving,
                    enabled = !isSaving,
                    testTag = "save_property_button",
                    onClick = {
                        if (isSaving) return@RbbGradientPillButton
                        val trimmedName = name.trim()
                        val trimmedAddress = address.trim()
                        val ratePaise = if (electricityRateText.isBlank()) {
                            0L
                        } else {
                            MoneyFormatter.parseRupeesToPaise(electricityRateText)
                        }

                        when {
                            trimmedName.isBlank() -> {
                                errorText = "Property name is required."
                                return@RbbGradientPillButton
                            }
                            trimmedAddress.isBlank() -> {
                                errorText = "Location / address is required."
                                return@RbbGradientPillButton
                            }
                            ratePaise == null || ratePaise < 0L -> {
                                errorText = "Please enter a valid non-negative electricity rate."
                                return@RbbGradientPillButton
                            }
                        }

                        errorText = null
                        isSaving = true
                        viewModel.saveProperty(
                            propertyId = propertyId,
                            name = trimmedName,
                            address = trimmedAddress,
                            type = preservedType,
                            totalUnits = existingUnitCount,
                            floors = existing?.floorCount,
                            photoPath = photoPath,
                            notes = notes,
                            defaultElectricityRatePaise = ratePaise,
                            rateEffectiveFrom = rateEffectiveDate
                        ) { res ->
                            isSaving = false
                            res.onSuccess { saved ->
                                viewModel.showMessage(if (existing == null) "Property added." else "Property updated.")
                                onSaved(saved.propertyId)
                            }.onFailure { err ->
                                errorText = err.message ?: "Could not save property."
                            }
                        }
                    }
                )
            }
        }
    }

    if (showPhotoSourceDialog) {
        PropertyPhotoSourceDialog(
            onDismiss = { showPhotoSourceDialog = false },
            onTakePhoto = {
                showPhotoSourceDialog = false
                cameraController.capture()
            },
            onChooseGallery = {
                showPhotoSourceDialog = false
                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
        )
    }

    if (showDeleteDialog && existing != null && deleteImpact != null) {
        EntityDeleteArchiveDialog(
            entityLabel = existing.propertyName,
            impact = deleteImpact!!,
            isProcessing = isDeleting,
            onDismiss = { if (!isDeleting) showDeleteDialog = false },
            onConfirm = {
                if (isDeleting) return@EntityDeleteArchiveDialog
                isDeleting = true
                viewModel.deleteOrArchiveProperty(existing.propertyId) { res ->
                    isDeleting = false
                    res.onSuccess { msg ->
                        showDeleteDialog = false
                        viewModel.showMessage(msg)
                        onDeleted()
                    }.onFailure { err ->
                        showDeleteDialog = false
                        errorText = err.message ?: "Could not delete or archive property."
                    }
                }
            }
        )
    }
}
