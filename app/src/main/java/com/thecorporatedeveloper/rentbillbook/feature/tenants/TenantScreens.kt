package com.thecorporatedeveloper.rentbillbook.feature.tenants

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.verticalScroll
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbErrorState
import com.thecorporatedeveloper.rentbillbook.core.designsystem.ShimmerDetailScreen
import com.thecorporatedeveloper.rentbillbook.core.designsystem.ShimmerListScreen
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.CurrencyRupee
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.thecorporatedeveloper.rentbillbook.R
import com.thecorporatedeveloper.rentbillbook.core.common.AttachmentStorageManager
import com.thecorporatedeveloper.rentbillbook.core.common.DateUtils
import com.thecorporatedeveloper.rentbillbook.core.common.LocalAppLocale
import com.thecorporatedeveloper.rentbillbook.core.common.MoneyFormatter
import com.thecorporatedeveloper.rentbillbook.core.common.TenantCommunicationHelper
import com.thecorporatedeveloper.rentbillbook.core.common.WhatsAppLaunchResult
import com.thecorporatedeveloper.rentbillbook.core.common.localizedLabel
import com.thecorporatedeveloper.rentbillbook.core.common.rememberCameraCaptureController
import com.thecorporatedeveloper.rentbillbook.core.database.DocumentEntity
import com.thecorporatedeveloper.rentbillbook.core.database.TenancyEntity
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbAmountField
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbBottomFormCtaBar
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbBrandedTopBar
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbCard
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbDatePickerField
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbEmptyState
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbFilterChipsRow
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbFormField
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbFormHeaderBanner
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbHeroBannerCard
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbIntegerField
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbKeyValueRow
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbMenuRow
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbOutlinedButton
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbPrimaryButton
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbSearchBar
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbTabItem
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbTopBar
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbWhatsAppTabBar
import com.thecorporatedeveloper.rentbillbook.core.designsystem.EntityDeleteArchiveDialog
import com.thecorporatedeveloper.rentbillbook.core.designsystem.StatusPill
import com.thecorporatedeveloper.rentbillbook.domain.model.EntityDeleteImpact
import com.thecorporatedeveloper.rentbillbook.domain.usecase.BillingEngine
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookUiState
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookViewModel
import com.thecorporatedeveloper.rentbillbook.ui.theme.DividerLight
import kotlinx.coroutines.launch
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
import com.thecorporatedeveloper.rentbillbook.ui.theme.SurfaceElevated
import com.thecorporatedeveloper.rentbillbook.ui.theme.SurfaceWhite
import com.thecorporatedeveloper.rentbillbook.ui.theme.TextMuted
import com.thecorporatedeveloper.rentbillbook.ui.theme.TextPrimary
import com.thecorporatedeveloper.rentbillbook.ui.theme.TextSecondary

/**
 * Screen 11: Tenant List
 */
@Composable
fun TenantListScreen(
    propertyIdFilter: String?,
    state: RentBillBookUiState,
    onBack: (() -> Unit)? = null,
    onAddTenant: () -> Unit,
    onBulkAddTenants: (() -> Unit)? = null,
    onOpenTenantDetails: (String) -> Unit,
    onOpenSettings: (() -> Unit)? = null
) {
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("ALL") }

    val unitsById = remember(state.units) { state.units.associateBy { it.unitId } }
    val propsById = remember(state.properties) { state.properties.associateBy { it.propertyId } }
    val activeTenanciesByTenant = remember(state.tenancies) {
        state.tenancies.filter { it.tenancyStatus == "ACTIVE" }.groupBy { it.tenantId }
    }
    val allTenanciesByTenant = remember(state.tenancies) { state.tenancies.groupBy { it.tenantId } }
    val appLocale = LocalAppLocale.current

    val propertyFilteredTenants = remember(state.tenants, state.tenancies, propertyIdFilter) {
        if (propertyIdFilter.isNullOrBlank()) state.tenants
        else {
            val tenantIds = state.tenancies.filter { it.propertyId == propertyIdFilter }.map { it.tenantId }.toSet()
            state.tenants.filter { it.tenantId in tenantIds }
        }
    }

    val filtered = remember(
        propertyFilteredTenants,
        query,
        filter,
        activeTenanciesByTenant,
        allTenanciesByTenant,
        unitsById
    ) {
        val trimmedQuery = query.trim()
        val queryDigits = trimmedQuery.filter { it.isDigit() }
        propertyFilteredTenants.filter { t ->
            val tenantTenancies = allTenanciesByTenant[t.tenantId].orEmpty()
            val matchesAssignedUnit = tenantTenancies.any { tcy ->
                val uName = unitsById[tcy.unitId]?.unitName.orEmpty()
                uName.contains(trimmedQuery, ignoreCase = true)
            }
            val mobileDigits = t.mobileNumber.filter { it.isDigit() }
            val matchesMobile = t.mobileNumber.contains(trimmedQuery, ignoreCase = true) ||
                (queryDigits.isNotEmpty() && mobileDigits.contains(queryDigits))
            val matchesQuery = trimmedQuery.isBlank() ||
                t.fullName.contains(trimmedQuery, ignoreCase = true) ||
                matchesMobile ||
                matchesAssignedUnit
            val isActive = !activeTenanciesByTenant[t.tenantId].isNullOrEmpty()
            val hasMovedOut = !isActive && tenantTenancies.isNotEmpty()
            val matchesFilter = when (filter) {
                "ACTIVE" -> isActive
                "MOVED_OUT" -> hasMovedOut
                "UNASSIGNED" -> !isActive && !hasMovedOut
                else -> true
            }
            matchesQuery && matchesFilter
        }
    }

    val subtitle = propertyIdFilter?.let { propsById[it]?.propertyName }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("screen_tenant_list"),
        containerColor = ScreenBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            if (onBack == null) {
                RbbBrandedTopBar(
                    actions = {
                        IconButton(
                            onClick = { onOpenSettings?.invoke() ?: onAddTenant() },
                            modifier = Modifier.testTag("tenants_profile_btn")
                        ) {
                            Icon(
                                Icons.Filled.Person,
                                contentDescription = "Profile and Settings",
                                tint = NavyPrimary
                            )
                        }
                    }
                )
            } else {
                RbbTopBar(
                    title = stringResource(R.string.tenants_title),
                    subtitle = subtitle,
                    onBack = onBack,
                    actions = {
                        IconButton(onClick = onAddTenant, modifier = Modifier.testTag("add_tenant_icon_btn")) {
                            Icon(Icons.Filled.PersonAdd, contentDescription = stringResource(R.string.add_tenant), tint = NavyPrimary)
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
                        testTag = "shimmer_tenants"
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
                            testTag = "error_tenants"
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
                            title = stringResource(R.string.tenants_title),
                            subtitle = stringResource(R.string.banner_tenants_subtitle),
                            illustrationRes = R.drawable.ill_tenants_banner,
                            illustrationContentDescription = "Tenants illustration",
                            backdropColor = LightBlueCard,
                            modifier = Modifier.testTag("tenants_hero_banner")
                        )
                    }
                }

                item {
                    RbbSearchBar(
                        query = query,
                        onQueryChange = { query = it },
                        placeholder = stringResource(R.string.search_tenants_placeholder)
                    )
                }

                item {
                    RbbFilterChipsRow(
                        options = listOf(
                            "ALL" to "All (${propertyFilteredTenants.size})",
                            "ACTIVE" to "Active (${propertyFilteredTenants.count { !activeTenanciesByTenant[it.tenantId].isNullOrEmpty() }})",
                            "MOVED_OUT" to "Moved Out",
                            "UNASSIGNED" to "Unassigned"
                        ),
                        selectedKey = filter,
                        onSelect = { filter = it }
                    )
                }

                if (filtered.isEmpty()) {
                    item {
                        RbbEmptyState(
                            icon = Icons.Filled.People,
                            title = stringResource(R.string.no_tenants_title),
                            subtitle = stringResource(R.string.no_tenants_subtitle),
                            actionLabel = stringResource(R.string.add_tenant),
                            onAction = onAddTenant
                        )
                    }
                } else {
                    items(filtered, key = { it.tenantId }) { tenant ->
                        val activeTcys = activeTenanciesByTenant[tenant.tenantId].orEmpty()
                            .sortedBy { unitsById[it.unitId]?.unitName.orEmpty().lowercase() }
                        val roomNames = activeTcys.mapNotNull { unitsById[it.unitId]?.unitName }.distinct()
                        val propNames = activeTcys.mapNotNull { propsById[it.propertyId]?.propertyName }.distinct()
                        val hasMovedOut = activeTcys.isEmpty() && (allTenanciesByTenant[tenant.tenantId]?.isNotEmpty() == true)
                        val tenantBills = state.bills.filter { it.tenantId == tenant.tenantId }
                        val outstanding = BillingEngine.computeTenantOutstandingPaise(tenantBills, state.allocations)

                        // Format Move-in date(s): single date if all active rooms share one date, else per-room dates
                        val moveInDisplay = when {
                            activeTcys.isEmpty() -> null
                            activeTcys.map { it.moveInDate }.distinct().size == 1 -> {
                                "${stringResource(R.string.label_move_in_short)}: ${DateUtils.formatDisplayDate(activeTcys.first().moveInDate, locale = appLocale)}"
                            }
                            else -> {
                                activeTcys.joinToString(" • ") { tcy ->
                                    val rName = unitsById[tcy.unitId]?.unitName ?: ""
                                    "$rName: ${DateUtils.formatDisplayDate(tcy.moveInDate, locale = appLocale)}"
                                }
                            }
                        }

                        RbbCard(
                            onClick = { onOpenTenantDetails(tenant.tenantId) },
                            modifier = Modifier.testTag("tenant_card_${tenant.tenantId}")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TenantAvatar(name = tenant.fullName, photoPath = tenant.profilePhotoPath, size = 50)
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        tenant.fullName,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = NavyPrimary,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Filled.Phone,
                                            contentDescription = null,
                                            tint = NavyPrimary.copy(alpha = 0.7f),
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Spacer(Modifier.width(5.dp))
                                        Text(
                                            tenant.mobileNumber,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(Modifier.height(3.dp))
                                    val unitInfo = when {
                                        roomNames.isNotEmpty() -> {
                                            val roomsPart = roomNames.joinToString(", ")
                                            val propsPart = propNames.joinToString(", ")
                                            if (propsPart.isNotBlank()) "$roomsPart • $propsPart" else roomsPart
                                        }
                                        hasMovedOut -> stringResource(R.string.status_moved_out)
                                        else -> stringResource(R.string.status_unassigned)
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Filled.MeetingRoom,
                                            contentDescription = null,
                                            tint = BrandBlue,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Spacer(Modifier.width(5.dp))
                                        Text(
                                            unitInfo,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = NavyPrimary,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (!moveInDisplay.isNullOrBlank()) {
                                        Spacer(Modifier.height(3.dp))
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                Icons.Filled.CalendarMonth,
                                                contentDescription = null,
                                                tint = TextMuted,
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Spacer(Modifier.width(5.dp))
                                            Text(
                                                moveInDisplay,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TextSecondary,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                                Column(horizontalAlignment = Alignment.End) {
                                    when {
                                        activeTcys.isNotEmpty() -> StatusPill(
                                            stringResource(R.string.status_active),
                                            SoftGreenSurface,
                                            StatusGreen
                                        )
                                        hasMovedOut -> StatusPill(
                                            stringResource(R.string.status_moved_out),
                                            SoftOrangeSurface,
                                            StatusOrange
                                        )
                                        else -> StatusPill(stringResource(R.string.status_unassigned), IceBlueSurface, NavyPrimary)
                                    }
                                    if (outstanding > 0L) {
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            "Due: ${MoneyFormatter.formatRupees(outstanding)}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = StatusRed,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = TextMuted,
                                    modifier = Modifier.size(20.dp)
                                )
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
                if (onBulkAddTenants != null) {
                    RbbOutlinedButton(
                        text = stringResource(R.string.bulk_add_tenants_title),
                        icon = Icons.Filled.Groups,
                        borderColor = BrandBlue,
                        contentColor = BrandBlue,
                        onClick = onBulkAddTenants,
                        modifier = Modifier.weight(1f),
                        testTag = "bulk_add_tenants_bottom_btn"
                    )
                }
                RbbPrimaryButton(
                    text = stringResource(R.string.add_tenant),
                    icon = Icons.Filled.Add,
                    onClick = onAddTenant,
                    modifier = Modifier.weight(1f),
                    testTag = "add_tenant_bottom_btn"
                )
            }
        }
    }
}

/**
 * Screen 12: Tenant Details — WhatsApp-inspired 5-tab layout
 * (BILLS | PAYMENTS | ELECTRICITY | DOCUMENTS | DEPOSIT)
 * Preserves Edit Tenancy, Change Unit, Move Out, Safe Delete, and Tenancy History.
 */
@Composable
fun TenantDetailsScreen(
    tenantId: String,
    state: RentBillBookUiState,
    viewModel: RentBillBookViewModel,
    onBack: () -> Unit,
    onEditTenant: () -> Unit,
    onAssignRoom: () -> Unit,
    onEditTenancy: (String) -> Unit,
    onChangeUnit: (String) -> Unit,
    onMoveOut: (String) -> Unit,
    onOpenDeposit: (String?) -> Unit,
    onOpenBillDetails: (String) -> Unit,
    onGenerateBill: (propertyId: String, tenancyId: String) -> Unit,
    onOpenPaymentDetails: (String) -> Unit,
    onRecordPayment: () -> Unit,
    onOpenReadingDetails: (String) -> Unit,
    onRecordReading: (propertyId: String, unitId: String) -> Unit,
    onCorrectTenancy: (tenancyId: String) -> Unit = onEditTenancy,
    onRecordReadingAndBill: (propertyId: String, unitId: String, tenancyId: String) -> Unit = { p, u, _ -> onRecordReading(p, u) }
) {
    val tenant = remember(state.tenants, tenantId) {
        state.tenants.firstOrNull { it.tenantId == tenantId }
    }
    val activeTenancies = remember(state.tenancies, state.units, tenantId) {
        val unitsMap = state.units.associateBy { it.unitId }
        state.tenancies
            .filter { it.tenantId == tenantId && it.tenancyStatus == "ACTIVE" }
            .sortedBy { unitsMap[it.unitId]?.unitName.orEmpty().lowercase() }
    }
    val activeTenancy = activeTenancies.firstOrNull()
    val pastTenancies = remember(state.tenancies, tenantId) {
        state.tenancies
            .filter { it.tenantId == tenantId && it.tenancyStatus != "ACTIVE" }
            .sortedByDescending { it.moveOutDate ?: it.moveInDate }
    }
    val targetTenancy = activeTenancy ?: pastTenancies.firstOrNull()
    val unit = remember(state.units, activeTenancy?.unitId) {
        activeTenancy?.let { tcy -> state.units.firstOrNull { it.unitId == tcy.unitId } }
    }
    val targetUnit = remember(state.units, targetTenancy?.unitId) {
        targetTenancy?.let { tcy -> state.units.firstOrNull { it.unitId == tcy.unitId } }
    }
    val property = remember(state.properties, activeTenancy?.propertyId) {
        activeTenancy?.let { tcy -> state.properties.firstOrNull { it.propertyId == tcy.propertyId } }
    }

    val tenantBills = remember(state.bills, tenantId) {
        TenantDetailsFilters.billsForTenant(state, tenantId)
    }
    val tenantPayments = remember(state.payments, tenantId) {
        TenantDetailsFilters.paymentsForTenant(state, tenantId)
    }
    val tenantReadings = remember(state.meterReadings, state.tenancies, tenantId) {
        TenantDetailsFilters.readingsForTenant(state, tenantId)
    }
    val tenantDocs = remember(state.documents, state.tenancies, tenantId) {
        TenantDetailsFilters.documentsForTenant(state, tenantId)
    }
    val primaryDeposit = remember(state.deposits, targetTenancy?.tenancyId) {
        TenantDetailsFilters.depositForTenancy(state, targetTenancy?.tenancyId)
    }
    val pastDeposits = remember(state.deposits, tenantId, targetTenancy?.tenancyId) {
        TenantDetailsFilters.pastDepositsForTenant(state, tenantId, targetTenancy?.tenancyId)
    }
    val outstanding = remember(tenantBills, state.allocations) {
        BillingEngine.computeTenantOutstandingPaise(tenantBills, state.allocations)
    }

    val propsById = remember(state.properties) { state.properties.associateBy { it.propertyId } }
    val unitsById = remember(state.units) { state.units.associateBy { it.unitId } }
    val billsById = remember(state.bills) { state.bills.associateBy { it.billId } }
    val receiptsByPaymentId = remember(state.receipts) { state.receipts.associateBy { it.paymentId } }
    val docsById = remember(state.documents) { state.documents.associateBy { it.documentId } }
    val proofCountsByPaymentId = remember(state.documents) {
        state.documents.filter { !it.paymentId.isNullOrBlank() }.groupingBy { it.paymentId!! }.eachCount()
    }

    val tabs = listOf(
        RbbTabItem("bills", stringResource(R.string.tab_bills), tenantBills.size),
        RbbTabItem("payments", stringResource(R.string.tab_payments), tenantPayments.size),
        RbbTabItem("electricity", stringResource(R.string.tab_electricity), tenantReadings.size),
        RbbTabItem("documents", stringResource(R.string.tab_documents), tenantDocs.size),
        RbbTabItem("deposit", stringResource(R.string.tab_deposit))
    )

    val coroutineScope = rememberCoroutineScope()
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { tabs.size })
    LaunchedEffect(tenantId) {
        if (pagerState.currentPage != 0) {
            pagerState.scrollToPage(0)
        }
    }
    var expandedTenancyId by rememberSaveable(tenantId) { mutableStateOf(activeTenancy?.tenancyId ?: "") }
    var selectedDocCategory by rememberSaveable(tenantId) {
        mutableStateOf(TenantDetailsFilters.defaultDocumentCategory(tenantDocs))
    }
    var activeMoreMenuTenancyId by remember { mutableStateOf<String?>(null) }
    var showTenancyHistoryDialog by remember { mutableStateOf(false) }
    var tenancyToDelete by remember { mutableStateOf<TenancyEntity?>(null) }
    var tenancyToEditMoveOut by remember { mutableStateOf<TenancyEntity?>(null) }

    var showAddDocDialog by remember { mutableStateOf(false) }
    var docToPreview by remember { mutableStateOf<DocumentEntity?>(null) }
    var docToDelete by remember { mutableStateOf<DocumentEntity?>(null) }
    var showWhatsAppUnavailableDialog by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val appLocale = LocalAppLocale.current
    val haptic = LocalHapticFeedback.current
    val canRecordReading = activeTenancy != null && targetUnit != null

    fun launchDial() {
        val intent = TenantCommunicationHelper.buildDialIntent(tenant?.mobileNumber)
        if (intent == null) {
            viewModel.showMessage(context.getString(R.string.msg_invalid_mobile_number))
            return
        }
        runCatching { context.startActivity(intent) }.onFailure {
            viewModel.showMessage(context.getString(R.string.msg_no_dialer_app))
        }
    }

    fun launchSms() {
        val intent = TenantCommunicationHelper.buildSmsIntent(tenant?.mobileNumber)
        if (intent == null) {
            viewModel.showMessage(context.getString(R.string.msg_invalid_mobile_number))
            return
        }
        runCatching { context.startActivity(intent) }.onFailure {
            viewModel.showMessage(context.getString(R.string.msg_no_sms_app))
        }
    }

    fun launchWhatsApp() {
        when (val result = TenantCommunicationHelper.buildWhatsAppIntent(context, tenant?.mobileNumber)) {
            WhatsAppLaunchResult.InvalidNumber -> {
                viewModel.showMessage(context.getString(R.string.msg_invalid_mobile_number))
            }
            is WhatsAppLaunchResult.WhatsAppUnavailable -> {
                showWhatsAppUnavailableDialog = true
            }
            is WhatsAppLaunchResult.Ready -> {
                runCatching { context.startActivity(result.intent) }.onFailure {
                    showWhatsAppUnavailableDialog = true
                }
            }
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("screen_tenant_details"),
        containerColor = ScreenBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            RbbTopBar(
                title = stringResource(R.string.tenant_details_title),
                onBack = onBack,
                actions = {
                    if (tenant != null) {
                        IconButton(onClick = onEditTenant, modifier = Modifier.testTag("edit_tenant_btn")) {
                            Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.cd_edit_tenant), tint = NavyPrimary)
                        }
                    }
                }
            )
        },
        bottomBar = {
            if (tenant != null) {
                when (pagerState.currentPage) {
                    0 -> if (activeTenancy != null) {
                        RbbBottomFormCtaBar {
                            RbbPrimaryButton(
                                text = stringResource(R.string.action_record_reading_and_bill),
                                icon = Icons.AutoMirrored.Filled.ReceiptLong,
                                onClick = {
                                    onRecordReadingAndBill(
                                        activeTenancy.propertyId,
                                        activeTenancy.unitId,
                                        activeTenancy.tenancyId
                                    )
                                },
                                testTag = "tenant_bills_generate_btn"
                            )
                        }
                    } else {
                        Spacer(Modifier.navigationBarsPadding())
                    }
                    1 -> RbbBottomFormCtaBar {
                        RbbPrimaryButton(
                            text = stringResource(R.string.record_payment_title),
                            icon = Icons.Filled.AccountBalanceWallet,
                            onClick = onRecordPayment,
                            testTag = "tenant_payments_record_btn"
                        )
                    }
                    2 -> if (canRecordReading) {
                        RbbBottomFormCtaBar {
                            RbbPrimaryButton(
                                text = stringResource(R.string.action_record_reading_and_bill),
                                icon = Icons.Filled.Bolt,
                                onClick = {
                                    onRecordReadingAndBill(
                                        activeTenancy.propertyId,
                                        activeTenancy.unitId,
                                        activeTenancy.tenancyId
                                    )
                                },
                                testTag = "tenant_electricity_record_btn"
                            )
                        }
                    } else {
                        Spacer(Modifier.navigationBarsPadding())
                    }
                    3 -> RbbBottomFormCtaBar {
                        RbbPrimaryButton(
                            text = stringResource(R.string.action_add_document),
                            icon = Icons.Filled.CloudUpload,
                            onClick = { showAddDocDialog = true },
                            testTag = "tenant_documents_add_btn"
                        )
                    }
                    else -> Spacer(Modifier.navigationBarsPadding())
                }
            }
        }
    ) { innerPadding ->
        if (state.isInitialLoading && tenant == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                ShimmerDetailScreen(testTag = "shimmer_tenant_details")
            }
            return@Scaffold
        }
        if (state.loadError != null && tenant == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                RbbErrorState(
                    message = state.loadError,
                    onRetry = { viewModel.retryDataLoad() },
                    testTag = "error_tenant_details"
                )
            }
            return@Scaffold
        }
        if (tenant == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                RbbEmptyState(
                    icon = Icons.Filled.Person,
                    title = stringResource(R.string.empty_tenant_not_found_title),
                    subtitle = stringResource(R.string.empty_tenant_not_found_subtitle)
                )
            }
            return@Scaffold
        }

        // Single unified vertical scroll area hosting HorizontalPager for smooth tab swiping
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 20.dp)
                .testTag("tenant_details_scroll"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Tenant Profile Header Card with Property Illustration & Communication Row
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 12.dp)
            ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = LightBlueCard,
                        shadowElevation = 2.dp,
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.85f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tenant_profile_card")
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        Brush.horizontalGradient(
                                            colors = listOf(SurfaceElevated, IceBlueSurface)
                                        )
                                    )
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.ill_home_banner_building),
                                    contentDescription = null,
                                    contentScale = ContentScale.Fit,
                                    alpha = 0.88f,
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .width(104.dp)
                                        .height(74.dp)
                                        .padding(end = 4.dp, top = 6.dp)
                                )

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(62.dp)
                                            .clip(CircleShape)
                                            .border(2.5.dp, SurfaceWhite, CircleShape)
                                            .background(IceBlueSurface),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        TenantAvatar(
                                            name = tenant.fullName,
                                            photoPath = tenant.profilePhotoPath,
                                            size = 58
                                        )
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = tenant.fullName,
                                            style = MaterialTheme.typography.titleLarge.copy(fontSize = 19.sp),
                                            color = NavyPrimary,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        @OptIn(ExperimentalFoundationApi::class)
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .combinedClickable(
                                                    onClick = {},
                                                    onLongClickLabel = context.getString(R.string.msg_mobile_number_copied),
                                                    onLongClick = {
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        if (TenantCommunicationHelper.copyMobileToClipboard(context, tenant.mobileNumber)) {
                                                            viewModel.showMessage(context.getString(R.string.msg_mobile_number_copied))
                                                        } else {
                                                            viewModel.showMessage(context.getString(R.string.msg_invalid_mobile_number))
                                                        }
                                                    }
                                                )
                                                .padding(vertical = 4.dp, horizontal = 2.dp)
                                                .testTag("tenant_mobile_number_row")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Phone,
                                                contentDescription = stringResource(R.string.cd_tenant_mobile),
                                                tint = NavyPrimary.copy(alpha = 0.72f),
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(Modifier.width(5.dp))
                                            Text(
                                                text = tenant.mobileNumber.ifBlank { stringResource(R.string.tenant_no_mobile) },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (tenant.mobileNumber.isBlank()) TextMuted else TextPrimary,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                        Spacer(Modifier.height(6.dp))
                                        Row(
                                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            when {
                                                activeTenancies.isNotEmpty() -> StatusPill(
                                                    stringResource(R.string.status_active),
                                                    SoftGreenSurface,
                                                    StatusGreen
                                                )
                                                pastTenancies.isNotEmpty() -> StatusPill(
                                                    stringResource(R.string.status_moved_out),
                                                    SoftOrangeSurface,
                                                    StatusOrange
                                                )
                                                else -> StatusPill(
                                                    stringResource(R.string.status_unassigned),
                                                    IceBlueSurface,
                                                    NavyPrimary
                                                )
                                            }
                                            if (activeTenancies.size > 1) {
                                                StatusPill(
                                                    stringResource(R.string.tenant_rooms_count_badge, activeTenancies.size),
                                                    IceBlueSurface,
                                                    BrandBlue
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            HorizontalDivider(color = DividerLight, thickness = 1.dp)

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(SurfaceElevated)
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                TenantCommunicationActionChip(
                                    icon = Icons.AutoMirrored.Filled.Chat,
                                    label = stringResource(R.string.action_whatsapp),
                                    containerColor = SoftGreenSurface,
                                    contentColor = StatusGreen,
                                    borderColor = StatusGreen.copy(alpha = 0.28f),
                                    testTag = "tenant_action_whatsapp_btn",
                                    onClick = { launchWhatsApp() },
                                    modifier = Modifier.weight(1f)
                                )
                                TenantCommunicationActionChip(
                                    icon = Icons.Filled.Call,
                                    label = stringResource(R.string.action_call),
                                    containerColor = IceBlueSurface,
                                    contentColor = BrandBlue,
                                    borderColor = BrandBlue.copy(alpha = 0.25f),
                                    testTag = "tenant_action_call_btn",
                                    onClick = { launchDial() },
                                    modifier = Modifier.weight(1f)
                                )
                                TenantCommunicationActionChip(
                                    icon = Icons.Filled.Sms,
                                    label = stringResource(R.string.action_sms),
                                    containerColor = SoftOrangeSurface,
                                    contentColor = StatusOrange,
                                    borderColor = StatusOrange.copy(alpha = 0.28f),
                                    testTag = "tenant_action_sms_btn",
                                    onClick = { launchSms() },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

            // 2. Active Room / Tenancy Cards (Supports One Tenant, Multiple Independent Rooms)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (activeTenancies.isNotEmpty()) {
                    activeTenancies.forEachIndexed { idx, tcy ->
                        val tcyUnit = unitsById[tcy.unitId]
                        val tcyProp = propsById[tcy.propertyId]
                        val tcyBills = state.bills.filter { it.tenancyId == tcy.tenancyId }
                        val tcyOutstanding = BillingEngine.computeTenancyOutstandingPaise(tcyBills, state.allocations)
                        val tcyDeposit = state.deposits.firstOrNull { it.tenancyId == tcy.tenancyId }
                        val tcyRatePaise = BillingEngine.resolveEffectiveRatePaise(
                            propertyId = tcy.propertyId,
                            unitId = tcy.unitId,
                            asOfDateIso = DateUtils.todayIso(),
                            rateHistory = state.rateHistory,
                            unitFallbackRatePaise = tcyUnit?.electricityRatePaise?.takeIf { it > 0L }
                                ?: tcy.electricityRatePaise,
                            propertyDefaultRatePaise = tcyProp?.defaultElectricityRatePaise ?: 0L
                        )
                        val isCardExpanded = if (activeTenancies.size == 1) {
                            expandedTenancyId != "__NONE__"
                        } else {
                            expandedTenancyId == tcy.tenancyId || (expandedTenancyId.isBlank() && idx == 0)
                        }

                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = SurfaceWhite,
                            shadowElevation = 2.dp,
                            border = BorderStroke(1.dp, BorderSubtle.copy(alpha = 0.8f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("tenant_active_tenancy_card_${tcy.tenancyId}")
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(SurfaceElevated)
                                        .clickable {
                                            expandedTenancyId = if (isCardExpanded) {
                                                if (activeTenancies.size == 1) "__NONE__" else ""
                                            } else {
                                                tcy.tenancyId
                                            }
                                        }
                                        .padding(horizontal = 14.dp, vertical = 12.dp)
                                        .testTag("toggle_tenancy_summary_btn_${tcy.tenancyId}"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(RoundedCornerShape(11.dp))
                                            .background(IceBlueSurface),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Home,
                                            contentDescription = null,
                                            tint = BrandBlue,
                                            modifier = Modifier.size(21.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${tcyUnit?.unitName ?: stringResource(R.string.label_unit)} • ${tcyProp?.propertyName ?: stringResource(R.string.label_property)}",
                                            style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp),
                                            color = NavyPrimary,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = stringResource(
                                                R.string.tenant_rent_due_summary,
                                                MoneyFormatter.formatRupees(tcy.monthlyRentPaise),
                                                MoneyFormatter.formatRupees(tcyOutstanding)
                                            ),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (tcyOutstanding > 0L) StatusRed else StatusGreen,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(
                                        imageVector = if (isCardExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                        contentDescription = stringResource(
                                            if (isCardExpanded) R.string.cd_collapse_tenancy else R.string.cd_expand_tenancy
                                        ),
                                        tint = NavyPrimary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }

                                AnimatedVisibility(visible = isCardExpanded) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        HorizontalDivider(color = DividerLight)

                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 10.dp),
                                            verticalAlignment = Alignment.Top
                                        ) {
                                            TenancyGridCell(
                                                icon = Icons.Filled.Apartment,
                                                iconTint = BrandBlue,
                                                label = stringResource(R.string.label_property),
                                                value = tcyProp?.propertyName ?: "—",
                                                modifier = Modifier.weight(1f)
                                            )
                                            TenancyGridVerticalDivider()
                                            TenancyGridCell(
                                                icon = Icons.Filled.MeetingRoom,
                                                iconTint = StatusOrange,
                                                label = stringResource(R.string.label_room_unit),
                                                value = tcyUnit?.unitName ?: "—",
                                                modifier = Modifier.weight(1f)
                                            )
                                            TenancyGridVerticalDivider()
                                            TenancyGridCell(
                                                icon = Icons.Filled.CalendarMonth,
                                                iconTint = BrandBlue,
                                                label = stringResource(R.string.label_move_in_date),
                                                value = DateUtils.formatDisplayDate(tcy.moveInDate, locale = appLocale),
                                                modifier = Modifier.weight(1f)
                                            )
                                        }

                                        HorizontalDivider(color = DividerLight)

                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 10.dp),
                                            verticalAlignment = Alignment.Top
                                        ) {
                                            TenancyGridCell(
                                                icon = Icons.Filled.CurrencyRupee,
                                                iconTint = StatusOrange,
                                                label = stringResource(R.string.label_monthly_rent),
                                                value = MoneyFormatter.formatRupees(tcy.monthlyRentPaise),
                                                modifier = Modifier.weight(1f)
                                            )
                                            TenancyGridVerticalDivider()
                                            TenancyGridCell(
                                                icon = Icons.Filled.Bolt,
                                                iconTint = StatusOrange,
                                                label = stringResource(R.string.label_electricity_rate),
                                                value = stringResource(
                                                    R.string.format_rate_per_unit,
                                                    MoneyFormatter.formatRupees(tcyRatePaise)
                                                ),
                                                modifier = Modifier.weight(1f)
                                            )
                                            TenancyGridVerticalDivider()
                                            TenancyGridCell(
                                                icon = Icons.Filled.Speed,
                                                iconTint = BrandBlue,
                                                label = stringResource(R.string.label_initial_meter),
                                                value = stringResource(R.string.format_meter_units, tcy.initialMeterReading),
                                                modifier = Modifier.weight(1f)
                                            )
                                        }

                                        HorizontalDivider(color = DividerLight)

                                        val isDepRefunded = tcyDeposit?.status == "REFUNDED"
                                        val isDepPaid = !isDepRefunded &&
                                            (tcy.depositStatus == "PAID" || tcy.depositAmountPaise > 0L)
                                        val depositValueText = when {
                                            isDepRefunded -> stringResource(
                                                R.string.deposit_status_refunded_amount,
                                                MoneyFormatter.formatRupees(tcyDeposit.depositAmountPaise)
                                            )
                                            isDepPaid -> stringResource(
                                                R.string.deposit_status_paid_amount,
                                                MoneyFormatter.formatRupees(tcy.depositAmountPaise)
                                            )
                                            else -> stringResource(R.string.deposit_status_unpaid)
                                        }
                                        val depositColor = when {
                                            isDepRefunded -> BrandBlue
                                            isDepPaid -> StatusGreen
                                            else -> StatusOrange
                                        }
                                        val depositBg = when {
                                            isDepRefunded -> IceBlueSurface
                                            isDepPaid -> SoftGreenSurface
                                            else -> SoftOrangeSurface
                                        }

                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            FinancialSummaryBadgeRow(
                                                icon = Icons.Filled.CurrencyRupee,
                                                badgeBg = if (tcyOutstanding > 0L) SoftRedSurface else SoftGreenSurface,
                                                badgeTint = if (tcyOutstanding > 0L) StatusRed else StatusGreen,
                                                label = stringResource(R.string.label_room_outstanding),
                                                value = MoneyFormatter.formatRupees(tcyOutstanding),
                                                valueColor = if (tcyOutstanding > 0L) StatusRed else StatusGreen,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            FinancialSummaryBadgeRow(
                                                icon = Icons.Filled.VerifiedUser,
                                                badgeBg = depositBg,
                                                badgeTint = depositColor,
                                                label = stringResource(R.string.security_deposit),
                                                value = depositValueText,
                                                valueColor = depositColor,
                                                modifier = Modifier.weight(1.15f)
                                            )
                                        }
                                    }
                                }

                                HorizontalDivider(color = DividerLight)

                                // Per-room independent actions: Reading & Bill | Edit | More (Correct / Change Unit / Move Out / Delete)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CompactActionChip(
                                        label = stringResource(R.string.action_reading_and_bill_short),
                                        icon = Icons.Filled.Bolt,
                                        tint = BrandBlue,
                                        onClick = { onRecordReadingAndBill(tcy.propertyId, tcy.unitId, tcy.tenancyId) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("room_reading_bill_btn_${tcy.tenancyId}")
                                    )
                                    CompactActionChip(
                                        label = stringResource(R.string.action_correct_tenancy_short),
                                        icon = Icons.Filled.SwapHoriz,
                                        tint = NavyPrimary,
                                        onClick = { onCorrectTenancy(tcy.tenancyId) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("correct_tenancy_btn_${tcy.tenancyId}")
                                    )
                                    Box {
                                        Surface(
                                            shape = CircleShape,
                                            color = SurfaceWhite,
                                            border = BorderStroke(1.dp, BorderSubtle),
                                            modifier = Modifier
                                                .size(48.dp)
                                                .clip(CircleShape)
                                                .clickable { activeMoreMenuTenancyId = tcy.tenancyId }
                                                .testTag("tenancy_more_actions_btn_${tcy.tenancyId}")
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Filled.MoreVert,
                                                    contentDescription = stringResource(R.string.cd_more_tenancy_actions),
                                                    tint = NavyPrimary,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                        DropdownMenu(
                                            expanded = activeMoreMenuTenancyId == tcy.tenancyId,
                                            onDismissRequest = { activeMoreMenuTenancyId = null }
                                        ) {
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.title_edit_tenancy)) },
                                                leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null, tint = NavyPrimary) },
                                                onClick = {
                                                    activeMoreMenuTenancyId = null
                                                    onEditTenancy(tcy.tenancyId)
                                                },
                                                modifier = Modifier.testTag("menu_edit_tenancy_${tcy.tenancyId}")
                                            )
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.action_change_unit)) },
                                                leadingIcon = { Icon(Icons.Filled.SwapHoriz, contentDescription = null, tint = BrandBlue) },
                                                onClick = {
                                                    activeMoreMenuTenancyId = null
                                                    onChangeUnit(tcy.tenancyId)
                                                },
                                                modifier = Modifier.testTag("menu_change_unit_${tcy.tenancyId}")
                                            )
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.move_out_title), color = StatusRed, fontWeight = FontWeight.Medium) },
                                                leadingIcon = {
                                                    Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null, tint = StatusRed)
                                                },
                                                onClick = {
                                                    activeMoreMenuTenancyId = null
                                                    onMoveOut(tcy.tenancyId)
                                                },
                                                modifier = Modifier.testTag("menu_move_out_tenant_${tcy.tenancyId}")
                                            )
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.action_delete_tenancy), color = StatusRed) },
                                                leadingIcon = {
                                                    Icon(Icons.Filled.Delete, contentDescription = null, tint = StatusRed)
                                                },
                                                onClick = {
                                                    activeMoreMenuTenancyId = null
                                                    tenancyToDelete = tcy
                                                },
                                                modifier = Modifier.testTag("menu_delete_tenancy_${tcy.tenancyId}")
                                            )
                                            if (pastTenancies.isNotEmpty()) {
                                                DropdownMenuItem(
                                                    text = { Text(stringResource(R.string.menu_tenancy_history, pastTenancies.size)) },
                                                    leadingIcon = {
                                                        Icon(Icons.Filled.History, contentDescription = null, tint = NavyPrimary)
                                                    },
                                                    onClick = {
                                                        activeMoreMenuTenancyId = null
                                                        showTenancyHistoryDialog = true
                                                    },
                                                    modifier = Modifier.testTag("menu_tenancy_history")
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Always allow assigning another vacant room to this tenant (Part 2: One Tenant, Multiple Rooms)
                    RbbOutlinedButton(
                        text = stringResource(R.string.action_assign_another_room),
                        icon = Icons.Filled.Add,
                        onClick = onAssignRoom,
                        testTag = "assign_another_room_btn"
                    )
                } else {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = SoftBeige,
                            border = BorderStroke(1.dp, BorderSubtle.copy(alpha = 0.8f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            stringResource(R.string.tenant_no_active_unit_title),
                                            style = MaterialTheme.typography.titleSmall,
                                            color = NavyPrimary,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = if (pastTenancies.isNotEmpty()) {
                                                stringResource(R.string.tenant_moved_out_past_count, pastTenancies.size)
                                            } else {
                                                stringResource(R.string.tenant_assign_vacant_hint)
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondary
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        if (pastTenancies.isNotEmpty()) {
                                            TextButton(
                                                onClick = { showTenancyHistoryDialog = true },
                                                modifier = Modifier.testTag("open_past_tenancy_history_btn")
                                            ) {
                                                Text(stringResource(R.string.action_history), color = BrandBlue)
                                            }
                                        }
                                        TextButton(
                                            onClick = onAssignRoom,
                                            modifier = Modifier.testTag("assign_room_from_tenant_btn")
                                        ) {
                                            Text(stringResource(R.string.action_assign_unit), color = NavyPrimary, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                                if (outstanding > 0L) {
                                    Text(
                                        text = stringResource(
                                            R.string.tenant_outstanding_balance,
                                            MoneyFormatter.formatRupees(outstanding)
                                        ),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = StatusRed,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

            // 3. Five Horizontally Arranged Tabs (bidirectionally synchronized with HorizontalPager)
            RbbWhatsAppTabBar(
                tabs = tabs,
                selectedIndex = pagerState.currentPage,
                onSelectTab = { index ->
                    coroutineScope.launch { pagerState.animateScrollToPage(index) }
                },
                scrollable = true,
                modifier = Modifier.testTag("tenant_details_tab_bar")
            )

            // 4. Swipeable 5-Tab HorizontalPager (Bills -> Payments -> Electricity -> Documents -> Deposit)
            HorizontalPager(
                state = pagerState,
                verticalAlignment = Alignment.Top,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 260.dp)
                    .testTag("tenant_details_pager")
            ) { page ->
                when (page) {
                    0 -> TenantBillsTabContent(
                        bills = tenantBills,
                        activeTenancy = activeTenancy,
                        unitsById = unitsById,
                        onOpenBillDetails = onOpenBillDetails,
                        onGenerateBill = onGenerateBill
                    )
                    1 -> TenantPaymentsTabContent(
                        payments = tenantPayments,
                        billsById = billsById,
                        receiptsByPaymentId = receiptsByPaymentId,
                        proofCountsByPaymentId = proofCountsByPaymentId,
                        onOpenPaymentDetails = onOpenPaymentDetails,
                        onRecordPayment = onRecordPayment
                    )
                    2 -> TenantElectricityTabContent(
                        readings = tenantReadings,
                        activeTenancy = activeTenancy,
                        targetUnit = targetUnit,
                        propsById = propsById,
                        unitsById = unitsById,
                        docsById = docsById,
                        onOpenReadingDetails = onOpenReadingDetails,
                        onRecordReading = onRecordReading
                    )
                    3 -> {
                        TenantDocumentsTabContent(
                            allDocs = tenantDocs,
                            selectedCategory = selectedDocCategory,
                            onSelectCategory = { selectedDocCategory = it },
                            onPreviewDoc = { docToPreview = it },
                            onDeleteDoc = { docToDelete = it },
                            onOpenAddDocDialog = { showAddDocDialog = true }
                        )
                    }
                    else -> TenantDepositTabContent(
                        primaryDeposit = primaryDeposit,
                        pastDeposits = pastDeposits,
                        activeTenancy = activeTenancy,
                        targetTenancy = targetTenancy,
                        unitsById = unitsById,
                        onEditTenancy = onEditTenancy,
                        onMoveOut = onMoveOut,
                        onOpenDepositHistory = onOpenDeposit
                    )
                }
            }
        }
    }

    // Documents Tab Overlays (Add Document with Camera + Picker, Preview, Delete Confirmation)
    TenantDocumentsOverlays(
        tenantId = tenantId,
        targetTenancy = targetTenancy,
        initialCategory = selectedDocCategory,
        showAddDialog = showAddDocDialog,
        docToPreview = docToPreview,
        docToDelete = docToDelete,
        viewModel = viewModel,
        onDismissAddDialog = { showAddDocDialog = false },
        onDocumentAddedInCategory = { cat -> selectedDocCategory = cat },
        onDismissPreview = { docToPreview = null },
        onDismissDelete = { docToDelete = null }
    )

    // Past Tenancy History Dialog (preserves Edit Move-out Date & Safe Delete for past tenancies)
    if (showTenancyHistoryDialog) {
        val fallbackUnit = stringResource(R.string.label_unit)
        val fallbackProperty = stringResource(R.string.label_property)
        AlertDialog(
            onDismissRequest = { showTenancyHistoryDialog = false },
            title = {
                Text(
                    stringResource(R.string.dialog_past_tenancy_history_title),
                    color = NavyPrimary,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    pastTenancies.forEach { past ->
                        val pastUnit = state.units.firstOrNull { it.unitId == past.unitId }
                        val pastProp = state.properties.firstOrNull { it.propertyId == past.propertyId }
                        val pastLinks = viewModel.tenancyLinkSummary(past.tenancyId)
                        RbbCard(modifier = Modifier.testTag("past_tenancy_card_${past.tenancyId}")) {
                            Text(
                                "${pastUnit?.unitName ?: fallbackUnit} • ${pastProp?.propertyName ?: fallbackProperty}",
                                style = MaterialTheme.typography.titleSmall,
                                color = NavyPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                stringResource(
                                    R.string.past_tenancy_dates_summary,
                                    DateUtils.formatDisplayDate(past.moveInDate, locale = appLocale),
                                    DateUtils.formatDisplayDate(past.moveOutDate, locale = appLocale)
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            Text(
                                stringResource(
                                    R.string.past_tenancy_stats_summary,
                                    MoneyFormatter.formatRupees(past.monthlyRentPaise),
                                    pastLinks.billCount,
                                    pastLinks.paymentCount
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                TextButton(
                                    onClick = {
                                        showTenancyHistoryDialog = false
                                        tenancyToEditMoveOut = past
                                    }
                                ) { Text(stringResource(R.string.action_edit_move_out), color = BrandBlue) }
                                TextButton(
                                    onClick = {
                                        showTenancyHistoryDialog = false
                                        tenancyToDelete = past
                                    }
                                ) { Text(stringResource(R.string.action_delete), color = StatusRed) }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTenancyHistoryDialog = false }) {
                    Text(stringResource(R.string.action_close))
                }
            }
        )
    }

    // Safe Delete Tenancy Dialog
    tenancyToDelete?.let { tcy ->
        val links = viewModel.tenancyLinkSummary(tcy.tenancyId)
        val tcyUnitName = state.units.firstOrNull { it.unitId == tcy.unitId }?.unitName
            ?: stringResource(R.string.label_this_unit)

        if (links.canPermanentlyDelete) {
            AlertDialog(
                onDismissRequest = { tenancyToDelete = null },
                title = { Text(stringResource(R.string.dialog_delete_tenancy_title)) },
                text = {
                    Text(stringResource(R.string.dialog_delete_tenancy_message, tcyUnitName))
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            viewModel.deleteTenancySafely(tcy.tenancyId) { res ->
                                res.onSuccess {
                                    viewModel.showMessage(context.getString(R.string.msg_tenancy_deleted, tcyUnitName))
                                }.onFailure { err ->
                                    viewModel.showMessage(err.message ?: context.getString(R.string.msg_tenancy_delete_failed))
                                }
                            }
                            tenancyToDelete = null
                        }
                    ) { Text(stringResource(R.string.action_delete_permanently), color = StatusRed, fontWeight = FontWeight.Bold) }
                },
                dismissButton = {
                    TextButton(onClick = { tenancyToDelete = null }) { Text(stringResource(R.string.action_cancel)) }
                }
            )
        } else {
            val parts = buildList {
                if (links.billCount > 0) add(stringResource(R.string.link_count_bills, links.billCount))
                if (links.paymentCount > 0) add(stringResource(R.string.link_count_payments, links.paymentCount))
                if (links.readingCount > 0) add(stringResource(R.string.link_count_readings, links.readingCount))
                if (links.depositCount > 0) add(stringResource(R.string.link_count_deposits, links.depositCount))
            }.joinToString(", ")
            AlertDialog(
                onDismissRequest = { tenancyToDelete = null },
                title = { Text(stringResource(R.string.dialog_cannot_delete_tenancy_title)) },
                text = {
                    Text(
                        if (tcy.tenancyStatus == "ACTIVE") {
                            stringResource(R.string.dialog_cannot_delete_tenancy_active, parts, tcyUnitName)
                        } else {
                            stringResource(R.string.dialog_cannot_delete_tenancy_past, parts)
                        }
                    )
                },
                confirmButton = {
                    if (tcy.tenancyStatus == "ACTIVE") {
                        TextButton(
                            onClick = {
                                val id = tcy.tenancyId
                                tenancyToDelete = null
                                onMoveOut(id)
                            }
                        ) { Text(stringResource(R.string.action_go_to_move_out), color = BrandBlue, fontWeight = FontWeight.Bold) }
                    } else {
                        TextButton(onClick = { tenancyToDelete = null }) { Text(stringResource(R.string.action_understood)) }
                    }
                },
                dismissButton = {
                    if (tcy.tenancyStatus == "ACTIVE") {
                        TextButton(onClick = { tenancyToDelete = null }) { Text(stringResource(R.string.action_cancel)) }
                    }
                }
            )
        }
    }

    // Edit Move-out Date Correction Dialog (Past Tenancies)
    tenancyToEditMoveOut?.let { past ->
        var editedMoveOutDate by remember(past.tenancyId) {
            mutableStateOf(past.moveOutDate ?: DateUtils.todayIso())
        }
        var editedNotes by remember(past.tenancyId) { mutableStateOf(past.notes ?: "") }
        var dialogError by remember { mutableStateOf<String?>(null) }
        var isUpdatingMoveOut by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { if (!isUpdatingMoveOut) tenancyToEditMoveOut = null },
            title = { Text(stringResource(R.string.dialog_edit_move_out_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        stringResource(
                            R.string.dialog_edit_move_out_desc,
                            DateUtils.formatDisplayDate(past.moveInDate, locale = appLocale)
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    RbbDatePickerField(
                        label = stringResource(R.string.label_move_out_date),
                        isoDate = editedMoveOutDate,
                        onDateSelected = { editedMoveOutDate = it; dialogError = null },
                        required = true,
                        testTag = "edit_past_moveout_picker"
                    )
                    RbbFormField(
                        label = stringResource(R.string.label_correction_notes_optional),
                        value = editedNotes,
                        onValueChange = { editedNotes = it },
                        placeholder = stringResource(R.string.placeholder_date_adjustment_reason),
                        singleLine = false
                    )
                    if (!dialogError.isNullOrBlank()) {
                        Text(dialogError!!, color = StatusRed, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !isUpdatingMoveOut,
                    onClick = {
                        if (isUpdatingMoveOut) return@TextButton
                        isUpdatingMoveOut = true
                        viewModel.updateTenancyMoveOutDate(
                            tenancyId = past.tenancyId,
                            newMoveOutDate = editedMoveOutDate,
                            notes = editedNotes.trim().ifBlank { null }
                        ) { res ->
                            isUpdatingMoveOut = false
                            res.onSuccess {
                                viewModel.showMessage(context.getString(R.string.msg_move_out_updated))
                                tenancyToEditMoveOut = null
                            }.onFailure { err ->
                                dialogError = err.message ?: context.getString(R.string.msg_invalid_move_out_date)
                            }
                        }
                    }
                ) { Text(stringResource(R.string.action_save_date), color = NavyPrimary, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { if (!isUpdatingMoveOut) tenancyToEditMoveOut = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (showWhatsAppUnavailableDialog && tenant != null) {
        AlertDialog(
            onDismissRequest = { showWhatsAppUnavailableDialog = false },
            modifier = Modifier.testTag("whatsapp_unavailable_dialog"),
            title = { Text(stringResource(R.string.msg_whatsapp_unavailable_title)) },
            text = {
                Text(
                    text = stringResource(R.string.msg_whatsapp_unavailable_body, tenant.fullName),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            showWhatsAppUnavailableDialog = false
                            launchDial()
                        },
                        modifier = Modifier.testTag("whatsapp_fallback_call_btn")
                    ) {
                        Text(stringResource(R.string.action_call), color = BrandBlue, fontWeight = FontWeight.Bold)
                    }
                    TextButton(
                        onClick = {
                            showWhatsAppUnavailableDialog = false
                            launchSms()
                        },
                        modifier = Modifier.testTag("whatsapp_fallback_sms_btn")
                    ) {
                        Text(stringResource(R.string.action_sms), color = StatusOrange, fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showWhatsAppUnavailableDialog = false }) {
                    Text(stringResource(R.string.action_close))
                }
            }
        )
    }
}

@Composable
private fun TenantCommunicationActionChip(
    icon: ImageVector,
    label: String,
    containerColor: Color,
    contentColor: Color,
    borderColor: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                textAlign = TextAlign.Center,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TenancyGridCell(
    icon: ImageVector,
    iconTint: Color,
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
            color = TextSecondary,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
            color = NavyPrimary,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun TenancyGridVerticalDivider() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(50.dp)
            .background(DividerLight)
    )
}

@Composable
private fun FinancialSummaryBadgeRow(
    icon: ImageVector,
    badgeBg: Color,
    badgeTint: Color,
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(badgeBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = badgeTint,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                color = TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                color = valueColor,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CompactActionChip(
    label: String,
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = SurfaceWhite,
        border = BorderStroke(1.dp, BorderSubtle),
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = NavyPrimary,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                textAlign = TextAlign.Center,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Screen 13: Add / Edit Tenant
 */
@Composable
fun AddEditTenantScreen(
    tenantId: String?,
    state: RentBillBookUiState,
    viewModel: RentBillBookViewModel,
    onBack: () -> Unit,
    onSaved: (String) -> Unit,
    onDeleted: () -> Unit = onBack,
    onBulkAddTenants: (() -> Unit)? = null
) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val existing = remember(tenantId, state.tenants) {
        tenantId?.let { id -> state.tenants.firstOrNull { it.tenantId == id } }
    }
    var fullName by remember(existing) { mutableStateOf(existing?.fullName ?: "") }
    var mobile by remember(existing) { mutableStateOf(existing?.mobileNumber ?: "") }
    val preservedTenantType = existing?.tenantType ?: "INDIVIDUAL"
    val preservedMemberCount = existing?.memberCount ?: 1
    var notes by remember(existing) { mutableStateOf(existing?.notes ?: "") }
    var photoPath by remember(existing) { mutableStateOf(existing?.profilePhotoPath) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var deleteImpact by remember { mutableStateOf<EntityDeleteImpact?>(null) }
    var isDeleting by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) photoPath = uri.toString()
    }

    val cameraCapture = rememberCameraCaptureController(
        prefix = "tenant_avatar",
        onCaptured = { uri -> photoPath = uri.toString() },
        onPermissionDenied = {
            viewModel.showMessage("Camera permission denied. Choose a photo from gallery instead.")
        }
    )

    fun submitTenant() {
        keyboardController?.hide()
        focusManager.clearFocus()
        if (fullName.isBlank()) {
            errorText = "Full name is required."
            return
        }
        val digitsCount = mobile.count { it.isDigit() }
        if (digitsCount !in 7..15) {
            errorText = "Please enter a valid 7 to 15 digit mobile number."
            return
        }
        viewModel.saveTenant(
            tenantId = existing?.tenantId,
            fullName = fullName.trim(),
            mobile = mobile.trim(),
            tenantType = preservedTenantType,
            memberCount = preservedMemberCount,
            photoPath = photoPath,
            notes = notes.trim().ifBlank { null }
        ) { res ->
            res.onSuccess { saved ->
                viewModel.showMessage("Tenant saved.")
                onSaved(saved.tenantId)
            }.onFailure { err ->
                errorText = err.message ?: "Failed to save tenant"
            }
        }
    }

    Scaffold(
        containerColor = ScreenBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            RbbFormHeaderBanner(
                title = if (existing == null) stringResource(R.string.add_tenant) else "Edit Tenant",
                subtitle = stringResource(R.string.subtitle_add_tenant),
                illustrationRes = R.drawable.ill_qa_add_tenant,
                onBack = onBack,
                bannerTestTag = "add_tenant_hero_banner"
            )
        },
        bottomBar = {
            RbbBottomFormCtaBar {
                RbbPrimaryButton(
                    text = if (existing == null) stringResource(R.string.action_save_tenant) else "Update Tenant",
                    icon = Icons.Filled.CheckCircle,
                    onClick = { submitTenant() },
                    testTag = "save_tenant_btn"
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
            if (existing == null && onBulkAddTenants != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = IceBlueSurface,
                    border = BorderStroke(1.dp, BrandBlue.copy(alpha = 0.28f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_tenant_bulk_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(BrandBlue.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Groups,
                                contentDescription = null,
                                tint = BrandBlue,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.bulk_add_tenants_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = NavyPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = stringResource(R.string.bulk_add_tenants_banner_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        TextButton(
                            onClick = onBulkAddTenants,
                            modifier = Modifier.testTag("open_bulk_add_tenants_from_add_btn")
                        ) {
                            Text(
                                text = stringResource(R.string.action_open),
                                color = BrandBlue,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // Tenant Avatar & Photo Upload Card
            RbbCard {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    TenantAvatar(name = fullName.ifBlank { "T" }, photoPath = photoPath, size = 86)
                    Spacer(Modifier.height(10.dp))
                    Text("Tenant Photo (Optional)", style = MaterialTheme.typography.labelLarge, color = NavyPrimary)
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { cameraCapture.capture() }
                                .testTag("capture_tenant_photo_btn"),
                            shape = RoundedCornerShape(12.dp),
                            color = IceBlueSurface,
                            border = BorderStroke(1.dp, BrandBlue.copy(alpha = 0.35f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(Icons.Filled.CameraAlt, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Camera", style = MaterialTheme.typography.labelMedium, color = NavyPrimary, fontWeight = FontWeight.Bold)
                            }
                        }
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    photoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                                .testTag("pick_tenant_photo_btn"),
                            shape = RoundedCornerShape(12.dp),
                            color = SoftPurpleSurface,
                            border = BorderStroke(1.dp, StatusPurple.copy(alpha = 0.3f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(Icons.Filled.PhotoLibrary, contentDescription = null, tint = StatusPurple, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Gallery", style = MaterialTheme.typography.labelMedium, color = NavyPrimary, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    if (!photoPath.isNullOrBlank()) {
                        Spacer(Modifier.height(6.dp))
                        TextButton(
                            onClick = { photoPath = null },
                            modifier = Modifier.testTag("remove_tenant_photo_btn")
                        ) {
                            Text("Remove Photo", color = StatusRed, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            // Contact & Occupancy Details Card
            RbbCard {
                Text("Personal & Household Details", style = MaterialTheme.typography.titleSmall, color = NavyPrimary, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))

                RbbFormField(
                    label = "Full Name",
                    value = fullName,
                    onValueChange = { fullName = it; errorText = null },
                    placeholder = "Enter tenant's full name",
                    required = true,
                    leadingIcon = Icons.Filled.Person,
                    imeAction = ImeAction.Next,
                    keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Next) }),
                    testTag = "tenant_name_input"
                )

                Spacer(Modifier.height(14.dp))
                RbbFormField(
                    label = "Mobile Number",
                    value = mobile,
                    onValueChange = { mobile = it; errorText = null },
                    placeholder = "+91 98230 45123",
                    required = true,
                    leadingIcon = Icons.Filled.Phone,
                    keyboardType = KeyboardType.Phone,
                    imeAction = ImeAction.Next,
                    keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Next) }),
                    testTag = "tenant_mobile_input"
                )

                Spacer(Modifier.height(14.dp))
                RbbFormField(
                    label = "Notes (Optional)",
                    value = notes,
                    onValueChange = { notes = it },
                    placeholder = "e.g. Student, Office employee, etc.",
                    leadingIcon = Icons.Filled.Description,
                    imeAction = ImeAction.Done,
                    keyboardActions = KeyboardActions(
                        onDone = {
                            keyboardController?.hide()
                            focusManager.clearFocus()
                        }
                    ),
                    singleLine = false,
                    testTag = "tenant_notes_input"
                )
            }

            if (existing != null) {
                RbbOutlinedButton(
                    text = stringResource(R.string.action_delete_archive_tenant),
                    icon = Icons.Filled.Delete,
                    borderColor = StatusRed,
                    contentColor = StatusRed,
                    onClick = {
                        viewModel.getTenantDeleteImpact(existing.tenantId) { impact ->
                            deleteImpact = impact
                        }
                    },
                    testTag = "delete_archive_tenant_btn"
                )
            }

            if (errorText != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SoftRedSurface,
                    modifier = Modifier.fillMaxWidth()
                ) {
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

    if (deleteImpact != null && existing != null) {
        EntityDeleteArchiveDialog(
            entityLabel = existing.fullName,
            impact = deleteImpact!!,
            isProcessing = isDeleting,
            onDismiss = { if (!isDeleting) deleteImpact = null },
            onConfirm = {
                isDeleting = true
                viewModel.deleteOrArchiveTenant(existing.tenantId) { res ->
                    isDeleting = false
                    res.onSuccess { msg ->
                        deleteImpact = null
                        viewModel.showMessage(msg)
                        onDeleted()
                    }.onFailure { err ->
                        deleteImpact = null
                        errorText = err.message ?: "Could not delete tenant"
                    }
                }
            }
        )
    }
}

/**
 * Screen 14: Tenant Documents
 */
@Composable
fun TenantDocumentsScreen(
    tenantId: String,
    state: RentBillBookUiState,
    viewModel: RentBillBookViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val tenant = state.tenants.firstOrNull { it.tenantId == tenantId }
    val activeTcy = state.tenancies.firstOrNull { it.tenantId == tenantId && it.tenancyStatus == "ACTIVE" }
    val unit = activeTcy?.let { t -> state.units.firstOrNull { it.unitId == t.unitId } }
    val docs = remember(state.documents, tenantId) {
        state.documents.filter { it.tenantId == tenantId }
    }

    var selectedDocType by remember { mutableStateOf("ID_PROOF") }
    var docToDelete by remember { mutableStateOf<DocumentEntity?>(null) }
    var docToPreview by remember { mutableStateOf<DocumentEntity?>(null) }

    val docPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val (name, size, mime) = resolveUriMetadata(context, uri)
            if (size > 10 * 1024 * 1024L) {
                viewModel.showMessage("File exceeds 10 MB limit.")
                return@rememberLauncherForActivityResult
            }
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {
            }
            viewModel.saveDocument(
                documentType = selectedDocType,
                fileName = name,
                uriString = uri.toString(),
                mimeType = mime,
                fileSize = size,
                tenantId = tenantId,
                unitId = unit?.unitId,
                propertyId = activeTcy?.propertyId
            ) { res ->
                res.onSuccess { viewModel.showMessage("Document attached.") }
                    .onFailure { viewModel.showMessage(it.message ?: "Could not save document") }
            }
        }
    }

    Scaffold(
        containerColor = ScreenBackground,
        topBar = {
            RbbTopBar(
                title = stringResource(R.string.tenant_documents_title),
                onBack = onBack
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (tenant != null) {
                item {
                    RbbCard(containerColor = LightBlueCard) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TenantAvatar(name = tenant.fullName, photoPath = tenant.profilePhotoPath, size = 48)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(tenant.fullName, style = MaterialTheme.typography.titleMedium, color = NavyPrimary)
                                Text(tenant.mobileNumber, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                if (unit != null) {
                                    Text(unit.unitName, style = MaterialTheme.typography.labelSmall, color = BrandBlue)
                                }
                            }
                        }
                    }
                }
            }

            item {
                Text("Select Document Category", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                Spacer(Modifier.height(6.dp))
                RbbFilterChipsRow(
                    options = listOf(
                        "ID_PROOF" to "ID Proof (Aadhaar/PAN)",
                        "AGREEMENT" to "Rental Agreement",
                        "OTHER" to "Other Document"
                    ),
                    selectedKey = selectedDocType,
                    onSelect = { selectedDocType = it }
                )
            }

            if (docs.isEmpty()) {
                item {
                    RbbEmptyState(
                        icon = Icons.Filled.Badge,
                        title = "No Documents Yet",
                        subtitle = "Upload ID proof, rental agreement, or other tenant papers (PDF, JPG, PNG up to 10 MB)."
                    )
                }
            } else {
                items(docs, key = { it.documentId }) { doc ->
                    val label = when (doc.documentType) {
                        "ID_PROOF" -> "ID Proof"
                        "AGREEMENT" -> "Rental Agreement"
                        else -> "Other Document"
                    }
                    RbbCard(onClick = { docToPreview = doc }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(SoftPurpleSurface),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Filled.Description, contentDescription = null, tint = StatusPurple)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(label, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                Text(doc.fileName, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                val hasLocalFile = remember(doc.documentId, doc.storagePath) {
                                    AttachmentStorageManager.findReadableLocalFileForDocument(context, doc) != null
                                }
                                Text(
                                    "${formatFileSize(doc.fileSize)} • ${if (hasLocalFile) "Saved Locally" else "Not on Device"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted
                                )
                            }
                            IconButton(
                                onClick = { docToDelete = doc },
                                modifier = Modifier.testTag("delete_doc_${doc.documentId}")
                            ) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete document", tint = StatusRed)
                            }
                        }
                    }
                }
            }

            item {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            docPicker.launch(arrayOf("application/pdf", "image/jpeg", "image/png", "image/*"))
                        }
                        .testTag("upload_tenant_doc_btn"),
                    shape = RoundedCornerShape(16.dp),
                    color = IceBlueSurface,
                    border = BorderStroke(1.2.dp, BrandBlue.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 22.dp, horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Filled.CloudUpload, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(34.dp))
                        Spacer(Modifier.height(8.dp))
                        Text("Add Document", style = MaterialTheme.typography.titleMedium, color = NavyPrimary)
                        Text("PDF, JPG, PNG (Max 10 MB)", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                }
            }
        }
    }

    docToDelete?.let { doc ->
        AlertDialog(
            onDismissRequest = { docToDelete = null },
            title = { Text("Delete Document") },
            text = { Text("Remove ${doc.fileName}? This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteDocument(doc.documentId)
                    docToDelete = null
                }) { Text("Delete", color = StatusRed) }
            },
            dismissButton = {
                TextButton(onClick = { docToDelete = null }) { Text("Cancel") }
            }
        )
    }

    docToPreview?.let { doc ->
        AlertDialog(
            onDismissRequest = { docToPreview = null },
            title = { Text(doc.fileName) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Type: ${doc.documentType.replace("_", " ")}", style = MaterialTheme.typography.bodyMedium)
                    Text("Size: ${formatFileSize(doc.fileSize)}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    val hasLocalFile = remember(doc.documentId, doc.storagePath) {
                        AttachmentStorageManager.findReadableLocalFileForDocument(context, doc) != null
                    }
                    Text(
                        "Storage: ${if (hasLocalFile) "Saved Locally on this device" else "Not available on this device"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    val previewModel = remember(doc.documentId, doc.storagePath) {
                        AttachmentStorageManager.resolveImageModel(context, doc)
                    }
                    if (doc.mimeType.startsWith("image/") && previewModel != null) {
                        AsyncImage(
                            model = previewModel,
                            contentDescription = doc.fileName,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp)
                                .clip(RoundedCornerShape(10.dp)),
                            contentScale = ContentScale.Fit
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { docToPreview = null }) { Text("Close") }
            }
        )
    }
}

/**
 * Screen 15: Create / Edit / Reassign Tenancy
 * Supports creating a new tenancy, editing an existing active tenancy (rent, rate, dates, deposit, notes),
 * and safely reassigning to another vacant unit with confirmation when financial history exists.
 */
@Composable
fun AddEditTenancyScreen(
    preselectedTenantId: String?,
    preselectedUnitId: String?,
    preselectedPropertyId: String?,
    tenancyId: String? = null,
    focusUnitChange: Boolean = false,
    state: RentBillBookUiState,
    viewModel: RentBillBookViewModel,
    onBack: () -> Unit,
    onSaved: (String) -> Unit
) {
    val existingTenancy = remember(tenancyId, state.tenancies) {
        tenancyId?.let { id -> state.tenancies.firstOrNull { it.tenancyId == id } }
    }
    val isEditing = existingTenancy != null
    val existingLinks = remember(tenancyId, state.bills, state.payments, state.meterReadings, state.deposits) {
        tenancyId?.let { viewModel.tenancyLinkSummary(it) }
            ?: com.thecorporatedeveloper.rentbillbook.data.repository.TenancyLinkSummary()
    }
    val propsById = remember(state.properties) { state.properties.associateBy { it.propertyId } }

    // Available units: all VACANT units plus the currently assigned unit (if editing) or preselected unit
    val selectableUnits = remember(state.units, preselectedUnitId, existingTenancy?.unitId) {
        val currentId = existingTenancy?.unitId ?: preselectedUnitId
        state.units.filter { it.occupancyStatus == "VACANT" || it.unitId == currentId }
    }
    val unitsById = remember(state.units) { state.units.associateBy { it.unitId } }
    val activeRoomNamesByTenant = remember(state.tenancies, unitsById) {
        state.tenancies
            .filter { it.tenancyStatus == "ACTIVE" }
            .groupBy { it.tenantId }
            .mapValues { (_, list) -> list.mapNotNull { unitsById[it.unitId]?.unitName } }
    }
    // Part 2: Allow one tenant to hold multiple active tenancies across different vacant rooms
    val availableTenants = remember(state.tenants) {
        state.tenants.sortedBy { it.fullName.lowercase() }
    }

    var selectedUnitId by remember(existingTenancy?.tenancyId, preselectedUnitId, selectableUnits) {
        mutableStateOf(
            existingTenancy?.unitId
                ?: preselectedUnitId
                ?: selectableUnits.firstOrNull { preselectedPropertyId == null || it.propertyId == preselectedPropertyId }?.unitId
                ?: selectableUnits.firstOrNull()?.unitId
                ?: ""
        )
    }
    var selectedTenantId by remember(existingTenancy?.tenancyId, preselectedTenantId, availableTenants) {
        mutableStateOf(
            existingTenancy?.tenantId
                ?: preselectedTenantId
                ?: availableTenants.firstOrNull()?.tenantId
                ?: ""
        )
    }

    val selectedUnit = selectableUnits.firstOrNull { it.unitId == selectedUnitId }
    val selectedProperty = selectedUnit?.let { propsById[it.propertyId] }
    val originalUnit = existingTenancy?.let { t -> state.units.firstOrNull { it.unitId == t.unitId } }
    val selectedTenant = state.tenants.firstOrNull { it.tenantId == selectedTenantId }
    val isUnitChanged = isEditing && selectedUnitId.isNotBlank() && selectedUnitId != existingTenancy.unitId

    var moveInDate by remember(existingTenancy?.tenancyId) {
        mutableStateOf(existingTenancy?.moveInDate ?: DateUtils.todayIso())
    }
    var monthlyRentText by remember(existingTenancy?.tenancyId, selectedUnitId) {
        mutableStateOf(
            if (isEditing && selectedUnitId == existingTenancy.unitId) {
                MoneyFormatter.paiseToInputString(existingTenancy.monthlyRentPaise)
            } else {
                selectedUnit?.let { MoneyFormatter.paiseToInputString(it.monthlyRentPaise) }
                    ?: existingTenancy?.let { MoneyFormatter.paiseToInputString(it.monthlyRentPaise) }
                    ?: ""
            }
        )
    }
    // Part 11: Inherit electricity rate automatically from the Property
    val inheritedRatePaise = remember(selectedProperty, selectedUnit, existingTenancy) {
        selectedProperty?.defaultElectricityRatePaise?.takeIf { it > 0L }
            ?: selectedUnit?.electricityRatePaise?.takeIf { it > 0L }
            ?: existingTenancy?.electricityRatePaise
            ?: 0L
    }
    val existingDeposit = remember(existingTenancy?.tenancyId, state.deposits) {
        existingTenancy?.let { t -> state.deposits.firstOrNull { it.tenancyId == t.tenancyId } }
    }
    val wasPreviouslyPaid = isEditing &&
        (existingTenancy.depositStatus == "PAID" || existingTenancy.depositAmountPaise > 0L)
    val depositHasRefund = existingDeposit != null &&
        (existingDeposit.refundAmountPaise > 0L || existingDeposit.status != "ACTIVE")

    var initialMeterText by remember(existingTenancy?.tenancyId) {
        mutableStateOf(existingTenancy?.initialMeterReading?.toString() ?: "0")
    }
    var depositStatus by remember(existingTenancy?.tenancyId) {
        mutableStateOf(
            existingTenancy?.let {
                if (it.depositStatus == "PAID" || it.depositAmountPaise > 0L) "PAID" else "UNPAID"
            } ?: "UNPAID"
        )
    }
    var depositText by remember(existingTenancy?.tenancyId) {
        mutableStateOf(
            existingTenancy?.takeIf { it.depositAmountPaise > 0L }
                ?.let { MoneyFormatter.paiseToInputString(it.depositAmountPaise) } ?: ""
        )
    }
    var depositDate by remember(existingTenancy?.tenancyId) {
        mutableStateOf(existingTenancy?.depositReceivedDate ?: DateUtils.todayIso())
    }
    var notes by remember(existingTenancy?.tenancyId) {
        mutableStateOf(existingTenancy?.notes ?: "")
    }
    var errorText by remember { mutableStateOf<String?>(null) }

    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    var showUnitMenu by remember { mutableStateOf(focusUnitChange) }
    var showTenantMenu by remember { mutableStateOf(false) }
    var showQuickTenantDialog by remember { mutableStateOf(false) }
    var quickTenantError by remember { mutableStateOf<String?>(null) }
    var showUnitChangeConfirm by remember { mutableStateOf(false) }
    var showPaidToUnpaidConfirm by remember { mutableStateOf(false) }

    val screenTitle = when {
        isEditing && focusUnitChange -> "Change Unit / Reassign"
        isEditing -> stringResource(R.string.title_edit_tenancy)
        else -> stringResource(R.string.create_tenancy_title)
    }

    fun executeSave(reassignWithHistoryMode: Boolean = false) {
        val unit = selectedUnit
        val tenant = selectedTenant
        if (unit == null) {
            errorText = "Please select a vacant unit."
            return
        }
        if (tenant == null) {
            errorText = "Please select or add a tenant."
            return
        }
        val rentPaise = MoneyFormatter.parseRupeesToPaise(monthlyRentText)
        val ratePaise = inheritedRatePaise
        val initialMeter = initialMeterText.trim().toLongOrNull()

        if (rentPaise == null || rentPaise <= 0L) {
            errorText = "Monthly rent must be greater than zero."
            return
        }
        if (initialMeter == null || initialMeter < 0L) {
            errorText = "Initial meter reading must be 0 or higher."
            return
        }

        val effectiveDepPaise: Long
        val effectiveDepDate: String?
        if (depositStatus == "PAID") {
            val parsedDep = MoneyFormatter.parseRupeesToPaise(depositText)
            if (parsedDep == null || parsedDep <= 0L) {
                errorText = "Security deposit amount must be greater than ₹0 when marked Paid."
                return
            }
            if (depositDate.isBlank()) {
                errorText = "Please select the security deposit received date."
                return
            }
            effectiveDepPaise = parsedDep
            effectiveDepDate = depositDate.trim()
        } else {
            if (wasPreviouslyPaid && depositHasRefund) {
                errorText = "Cannot mark deposit Unpaid because a refund has already been recorded."
                return
            }
            effectiveDepPaise = 0L
            effectiveDepDate = null
        }

        if (isEditing) {
            viewModel.updateTenancy(
                tenancyId = existingTenancy.tenancyId,
                newPropertyId = unit.propertyId,
                newUnitId = unit.unitId,
                moveInDate = moveInDate.trim(),
                monthlyRentPaise = rentPaise,
                electricityRatePaise = ratePaise,
                initialMeterReading = initialMeter,
                depositAmountPaise = effectiveDepPaise,
                depositReceivedDate = effectiveDepDate,
                notes = notes.trim().ifBlank { null },
                reassignWithHistoryMode = reassignWithHistoryMode,
                depositStatus = depositStatus
            ) { res ->
                res.onSuccess {
                    val msg = if (isUnitChanged) {
                        "Unit changed to ${unit.unitName}. ${originalUnit?.unitName ?: "Previous unit"} is now vacant."
                    } else {
                        "Tenancy updated."
                    }
                    viewModel.showMessage(msg)
                    onSaved(tenant.tenantId)
                }.onFailure { err ->
                    errorText = err.message ?: "Could not update tenancy"
                }
            }
        } else {
            viewModel.createTenancy(
                propertyId = unit.propertyId,
                unitId = unit.unitId,
                tenantId = tenant.tenantId,
                moveInDate = moveInDate.trim(),
                monthlyRentPaise = rentPaise,
                electricityRatePaise = ratePaise,
                initialMeterReading = initialMeter,
                depositAmountPaise = effectiveDepPaise,
                depositReceivedDate = effectiveDepDate,
                notes = notes.trim().ifBlank { null },
                depositStatus = depositStatus
            ) { res ->
                res.onSuccess {
                    viewModel.showMessage("Tenancy created! ${unit.unitName} is now occupied.")
                    onSaved(tenant.tenantId)
                }.onFailure { err ->
                    errorText = err.message ?: "Could not create tenancy"
                }
            }
        }
    }

    fun handlePrimarySaveClick() {
        keyboardController?.hide()
        focusManager.clearFocus()
        errorText = null
        when {
            isUnitChanged -> showUnitChangeConfirm = true
            wasPreviouslyPaid && depositStatus == "UNPAID" -> {
                if (depositHasRefund) {
                    errorText = "Cannot switch deposit to Unpaid because a refund has already been recorded."
                } else {
                    showPaidToUnpaidConfirm = true
                }
            }
            else -> executeSave(reassignWithHistoryMode = false)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = ScreenBackground,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                RbbFormHeaderBanner(
                    title = screenTitle,
                    subtitle = stringResource(R.string.subtitle_create_tenancy),
                    illustrationRes = R.drawable.ill_qa_add_tenancy,
                    onBack = onBack,
                    bannerTestTag = "create_tenancy_hero_banner"
                )
            },
            bottomBar = {
                RbbBottomFormCtaBar {
                    RbbPrimaryButton(
                        text = when {
                            isUnitChanged -> "Review & Change Unit"
                            isEditing -> "Save Tenancy Changes"
                            else -> stringResource(R.string.action_save_tenancy)
                        },
                        icon = Icons.Filled.CheckCircle,
                        onClick = { handlePrimarySaveClick() },
                        testTag = "save_tenancy_btn"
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
                // Tenant selector (locked in Edit mode)
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (isEditing) "Tenant" else "Select Tenant *",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary
                        )
                        if (!isEditing) {
                            TextButton(
                                onClick = {
                                    quickTenantError = null
                                    showQuickTenantDialog = true
                                },
                                modifier = Modifier.testTag("quick_add_tenant_btn")
                            ) {
                                Text("+ New Tenant", color = BrandBlue, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    Box {
                        RbbCard(
                            containerColor = LightBlueCard,
                            onClick = if (isEditing) null else ({ showTenantMenu = true }),
                            modifier = Modifier.testTag("tenancy_select_tenant_card")
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TenantAvatar(
                                    name = selectedTenant?.fullName ?: "T",
                                    photoPath = selectedTenant?.profilePhotoPath,
                                    size = 42
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        selectedTenant?.fullName ?: "Tap to select tenant",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = NavyPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        selectedTenant?.mobileNumber ?: "Or tap '+ New Tenant' above",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                                if (!isEditing) {
                                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = NavyPrimary)
                                }
                            }
                        }
                        if (!isEditing) {
                            DropdownMenu(expanded = showTenantMenu, onDismissRequest = { showTenantMenu = false }) {
                                availableTenants.forEach { t ->
                                    val rooms = activeRoomNamesByTenant[t.tenantId].orEmpty()
                                    val roomsHint = if (rooms.isNotEmpty()) " • ${rooms.joinToString(", ")}" else ""
                                    DropdownMenuItem(
                                        text = { Text("${t.fullName} (${t.mobileNumber})$roomsHint") },
                                        onClick = {
                                            selectedTenantId = t.tenantId
                                            errorText = null
                                            showTenantMenu = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // Unit selector (shows current unit + vacant units so double occupancy is impossible)
                Column {
                    Text(
                        if (isEditing) "Property & Unit (Tap to Change / Reassign) *" else "Property & Vacant Unit *",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextPrimary
                    )
                    Spacer(Modifier.height(6.dp))
                    Box {
                        RbbCard(
                            containerColor = if (isUnitChanged) SoftOrangeSurface else SurfaceWhite,
                            onClick = { showUnitMenu = true },
                            modifier = Modifier.testTag("tenancy_select_unit_card")
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (isUnitChanged) SurfaceWhite else IceBlueSurface),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        if (isUnitChanged) Icons.Filled.SwapHoriz else Icons.Filled.Apartment,
                                        contentDescription = null,
                                        tint = if (isUnitChanged) StatusOrange else BrandBlue,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    val propName = selectedUnit?.let { propsById[it.propertyId]?.propertyName } ?: ""
                                    Text(
                                        selectedUnit?.let { "$propName - ${it.unitName}" } ?: "No vacant units available",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (selectedUnit != null) {
                                        Text(
                                            if (isEditing && selectedUnit.unitId == existingTenancy.unitId) {
                                                "Current assigned unit • Tap to switch to another vacant unit"
                                            } else {
                                                "Default Rent: ${MoneyFormatter.formatRupees(selectedUnit.monthlyRentPaise)}"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary
                                        )
                                    }
                                }
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = TextMuted)
                            }
                        }
                        DropdownMenu(expanded = showUnitMenu, onDismissRequest = { showUnitMenu = false }) {
                            selectableUnits.forEach { u ->
                                val propName = propsById[u.propertyId]?.propertyName ?: ""
                                val isCurrent = u.unitId == existingTenancy?.unitId
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            if (isCurrent) "$propName - ${u.unitName} (Current)" else "$propName - ${u.unitName} (Vacant)"
                                        )
                                    },
                                    onClick = {
                                        selectedUnitId = u.unitId
                                        if (!isEditing || u.unitId != existingTenancy.unitId) {
                                            monthlyRentText = MoneyFormatter.paiseToInputString(u.monthlyRentPaise)
                                        }
                                        errorText = null
                                        showUnitMenu = false
                                    }
                                )
                            }
                        }
                    }
                }

                // Reassignment explanation banner when unit is changed
                if (isUnitChanged && originalUnit != null && selectedUnit != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = SoftOrangeSurface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(Icons.Filled.Warning, contentDescription = null, tint = StatusOrange, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Unit Change: ${originalUnit.unitName} → ${selectedUnit.unitName}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = StatusOrange,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    if (existingLinks.hasFinancialOrReadingHistory) {
                                        "This tenancy has ${existingLinks.billCount} bill(s), ${existingLinks.paymentCount} payment(s), and ${existingLinks.readingCount} reading(s). Saving will safely close the old tenancy (preserving all history), mark ${originalUnit.unitName} VACANT, and open a new active tenancy on ${selectedUnit.unitName}."
                                    } else {
                                        "No bills or readings exist yet. Saving will reassign directly, marking ${originalUnit.unitName} VACANT and ${selectedUnit.unitName} OCCUPIED."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextPrimary
                                )
                            }
                        }
                    }
                }

                // Move-in Date, Monthly Rent, Electricity Rate & Initial Meter Card
                val meterLocked = isEditing && existingLinks.hasFinancialOrReadingHistory && !isUnitChanged
                RbbCard {
                    Text("Lease Terms & Initial Meter", style = MaterialTheme.typography.titleSmall, color = NavyPrimary, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(12.dp))

                    RbbDatePickerField(
                        label = "Move-in Date",
                        isoDate = moveInDate,
                        onDateSelected = { moveInDate = it; errorText = null },
                        required = true,
                        testTag = "tenancy_movein_input"
                    )
                    if (isEditing && existingLinks.hasFinancialOrReadingHistory) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Note: Changing the move-in date updates this tenancy record and audit log; previously generated bills are not silently altered.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }

                    Spacer(Modifier.height(14.dp))
                    RbbAmountField(
                        label = "Monthly Rent (₹)",
                        value = monthlyRentText,
                        onValueChange = { monthlyRentText = it; errorText = null },
                        required = true,
                        prefixText = "₹ ",
                        imeAction = ImeAction.Next,
                        keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Next) }),
                        testTag = "tenancy_rent_input"
                    )

                    Spacer(Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = IceBlueSurface,
                        border = BorderStroke(1.dp, BorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.Bolt, contentDescription = null, tint = StatusOrange, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.label_property_electricity_rate),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = NavyPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (inheritedRatePaise > 0L) {
                                        stringResource(R.string.format_inherited_property_rate, MoneyFormatter.formatRupees(inheritedRatePaise))
                                    } else {
                                        stringResource(R.string.hint_property_rate_not_set)
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    RbbIntegerField(
                        label = "Initial Meter Reading",
                        value = initialMeterText,
                        onValueChange = { initialMeterText = it; errorText = null },
                        required = true,
                        enabled = !meterLocked,
                        leadingIcon = Icons.Filled.Speed,
                        imeAction = ImeAction.Next,
                        keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Next) }),
                        testTag = "tenancy_initial_meter_input"
                    )
                    if (meterLocked) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Initial meter reading is locked because meter readings or bills already exist for this tenancy.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }

                // Security Deposit Card
                RbbCard {
                    Text(stringResource(R.string.label_deposit_status), style = MaterialTheme.typography.titleSmall, color = NavyPrimary, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(ScreenBackground)
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val paidSelected = depositStatus == "PAID"
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clickable { depositStatus = "PAID"; errorText = null }
                                .testTag("deposit_status_paid_btn"),
                            shape = RoundedCornerShape(10.dp),
                            color = if (paidSelected) StatusGreen else SurfaceWhite,
                            border = if (paidSelected) null else BorderStroke(1.dp, BorderSubtle)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = stringResource(R.string.deposit_status_paid),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (paidSelected) Color.White else TextPrimary,
                                    fontWeight = if (paidSelected) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                        val unpaidSelected = depositStatus == "UNPAID"
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clickable { depositStatus = "UNPAID"; errorText = null }
                                .testTag("deposit_status_unpaid_btn"),
                            shape = RoundedCornerShape(10.dp),
                            color = if (unpaidSelected) NavyPrimary else SurfaceWhite,
                            border = if (unpaidSelected) null else BorderStroke(1.dp, BorderSubtle)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = stringResource(R.string.deposit_status_unpaid),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (unpaidSelected) Color.White else TextPrimary,
                                    fontWeight = if (unpaidSelected) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }

                    AnimatedVisibility(visible = depositStatus == "PAID") {
                        Column(
                            modifier = Modifier.padding(top = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            RbbAmountField(
                                label = "Security Deposit Amount (₹)",
                                value = depositText,
                                onValueChange = { depositText = it; errorText = null },
                                required = true,
                                prefixText = "₹ ",
                                imeAction = ImeAction.Next,
                                keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Next) }),
                                testTag = "tenancy_deposit_input"
                            )
                            RbbDatePickerField(
                                label = "Deposit Received Date",
                                isoDate = depositDate,
                                onDateSelected = { depositDate = it; errorText = null },
                                required = true,
                                testTag = "tenancy_deposit_date_input"
                            )
                        }
                    }

                    if (depositStatus == "UNPAID") {
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = SoftBeige,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Security deposit is marked Unpaid (₹0 recorded, no deposit ledger entry created).",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            )
                        }
                    }
                }

                RbbCard {
                    RbbFormField(
                        label = "Tenancy Notes (Optional)",
                        value = notes,
                        onValueChange = { notes = it },
                        placeholder = "e.g. Agreement remarks, rent revision note, or unit correction reason",
                        leadingIcon = Icons.Filled.Description,
                        imeAction = ImeAction.Done,
                        keyboardActions = KeyboardActions(
                            onDone = {
                                keyboardController?.hide()
                                focusManager.clearFocus()
                            }
                        ),
                        singleLine = false,
                        testTag = "tenancy_notes_input"
                    )
                }

                if (errorText != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = SoftRedSurface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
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

        if (showQuickTenantDialog) {
            QuickAddTenantOverlay(
                externalError = quickTenantError,
                onDismiss = {
                    quickTenantError = null
                    showQuickTenantDialog = false
                },
                onSave = { name, mobile ->
                    quickTenantError = null
                    viewModel.saveTenant(null, name, mobile, "INDIVIDUAL", 1, null, null) { res ->
                        res.onSuccess { created ->
                            selectedTenantId = created.tenantId
                            quickTenantError = null
                            showQuickTenantDialog = false
                        }.onFailure { err ->
                            quickTenantError = err.message ?: "Failed to add tenant"
                        }
                    }
                }
            )
        }
    }

    if (showPaidToUnpaidConfirm && existingTenancy != null) {
        AlertDialog(
            onDismissRequest = { showPaidToUnpaidConfirm = false },
            title = { Text("Mark Security Deposit Unpaid?") },
            text = {
                Text(
                    "Switching Security Deposit from Paid (${MoneyFormatter.formatRupees(existingTenancy.depositAmountPaise)}) to Unpaid will remove the existing security deposit record for this tenancy and write an audit log entry. Continue?"
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showPaidToUnpaidConfirm = false
                        executeSave(reassignWithHistoryMode = false)
                    },
                    modifier = Modifier.testTag("confirm_deposit_paid_to_unpaid_btn")
                ) { Text("Mark Unpaid", color = StatusRed, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showPaidToUnpaidConfirm = false }) { Text("Cancel") }
            }
        )
    }

    if (showUnitChangeConfirm && originalUnit != null && selectedUnit != null) {
        AlertDialog(
            onDismissRequest = { showUnitChangeConfirm = false },
            title = { Text("Confirm Unit Change") },
            text = {
                Text(
                    if (existingLinks.hasFinancialOrReadingHistory) {
                        "Move ${selectedTenant?.fullName ?: "tenant"} from ${originalUnit.unitName} to ${selectedUnit.unitName}?\n\n" +
                            "Because ${existingLinks.billCount} bill(s) and ${existingLinks.readingCount} reading(s) exist on ${originalUnit.unitName}, RentBillBook will safely close the old tenancy (preserving all financial records), mark ${originalUnit.unitName} as VACANT, and create a new active tenancy on ${selectedUnit.unitName}."
                    } else {
                        "Reassign ${selectedTenant?.fullName ?: "tenant"} from ${originalUnit.unitName} to ${selectedUnit.unitName}?\n\n" +
                            "${originalUnit.unitName} will be marked VACANT and ${selectedUnit.unitName} will be marked OCCUPIED."
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showUnitChangeConfirm = false
                        executeSave(reassignWithHistoryMode = existingLinks.hasFinancialOrReadingHistory)
                    }
                ) {
                    Text(
                        if (existingLinks.hasFinancialOrReadingHistory) "Close & Reassign" else "Confirm Change",
                        color = NavyPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showUnitChangeConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun QuickAddTenantOverlay(
    externalError: String?,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
) {
    BackHandler { onDismiss() }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var name by remember { mutableStateOf("") }
    var mobile by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }
    val displayError = externalError ?: localError

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .imePadding()
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        RbbCard(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .testTag("quick_add_tenant_overlay")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Quick Add Tenant", style = MaterialTheme.typography.titleMedium, color = NavyPrimary, fontWeight = FontWeight.Bold)
                    Text("Create a tenant without leaving this form", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
                IconButton(onClick = onDismiss, modifier = Modifier.testTag("quick_tenant_cancel_btn")) {
                    Icon(Icons.Filled.Close, contentDescription = "Close", tint = TextSecondary)
                }
            }
            Spacer(Modifier.height(12.dp))
            RbbFormField(
                label = "Full Name",
                value = name,
                onValueChange = { name = it; localError = null },
                required = true,
                placeholder = "Tenant name",
                imeAction = ImeAction.Next,
                keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Next) }),
                testTag = "quick_tenant_name_input"
            )
            Spacer(Modifier.height(10.dp))
            RbbFormField(
                label = "Mobile Number",
                value = mobile,
                onValueChange = { mobile = it; localError = null },
                required = true,
                placeholder = "+91 98230 45123",
                keyboardType = KeyboardType.Phone,
                imeAction = ImeAction.Done,
                keyboardActions = KeyboardActions(
                    onDone = {
                        keyboardController?.hide()
                        focusManager.clearFocus()
                    }
                ),
                testTag = "quick_tenant_mobile_input"
            )
            if (displayError != null) {
                Spacer(Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = SoftRedSurface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        displayError,
                        color = StatusRed,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            RbbPrimaryButton(
                text = "Add Tenant",
                onClick = {
                    keyboardController?.hide()
                    focusManager.clearFocus()
                    if (name.isBlank()) {
                        localError = "Full name is required."
                        return@RbbPrimaryButton
                    }
                    if (mobile.count { it.isDigit() } !in 7..15) {
                        localError = "Please enter a valid 7 to 15 digit mobile number."
                        return@RbbPrimaryButton
                    }
                    onSave(name.trim(), mobile.trim())
                },
                testTag = "quick_tenant_save_btn"
            )
        }
    }
}

/**
 * Screen 16: Move-out & Deposit Settlement
 */
@Composable
fun MoveOutScreen(
    tenancyId: String,
    state: RentBillBookUiState,
    viewModel: RentBillBookViewModel,
    onBack: () -> Unit,
    onCompleted: () -> Unit
) {
    val tenancy = state.tenancies.firstOrNull { it.tenancyId == tenancyId }
    val tenant = tenancy?.let { t -> state.tenants.firstOrNull { it.tenantId == t.tenantId } }
    val unit = tenancy?.let { t -> state.units.firstOrNull { it.unitId == t.unitId } }
    val property = tenancy?.let { t -> state.properties.firstOrNull { it.propertyId == t.propertyId } }
    val deposit = state.deposits.firstOrNull { it.tenancyId == tenancyId }

    val latestReading = remember(state.meterReadings, tenancy) {
        tenancy?.let { tcy ->
            state.meterReadings.filter { it.unitId == tcy.unitId }.maxByOrNull { it.readingDate }?.currentReading
                ?: tcy.initialMeterReading
        } ?: 0L
    }

    var moveOutDate by remember { mutableStateOf(DateUtils.todayIso()) }
    var finalMeterText by remember(latestReading) { mutableStateOf(latestReading.toString()) }
    var generateFinalBill by remember { mutableStateOf(true) }
    var refundAmountText by remember(deposit) {
        mutableStateOf(MoneyFormatter.paiseToInputString(deposit?.depositAmountPaise ?: 0L))
    }
    var refundDate by remember { mutableStateOf(DateUtils.todayIso()) }
    var errorText by remember { mutableStateOf<String?>(null) }

    Scaffold(
        containerColor = ScreenBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            RbbTopBar(title = stringResource(R.string.move_out_title), onBack = onBack)
        }
    ) { innerPadding ->
        if (tenancy == null || tenant == null || unit == null) {
            Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
                Text("Active tenancy not found.", color = TextSecondary)
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            RbbCard(containerColor = LightBlueCard) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TenantAvatar(name = tenant.fullName, photoPath = tenant.profilePhotoPath, size = 48)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(tenant.fullName, style = MaterialTheme.typography.titleMedium, color = NavyPrimary)
                        Text("${unit.unitName} • ${property?.propertyName ?: ""}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                    StatusPill(stringResource(R.string.status_active), SoftGreenSurface, StatusGreen)
                }
            }

            RbbDatePickerField(
                label = "Move-out Date",
                isoDate = moveOutDate,
                onDateSelected = { moveOutDate = it; errorText = null },
                required = true,
                testTag = "moveout_date_input"
            )

            if (unit.meterApplicable) {
                RbbIntegerField(
                    label = "Final Meter Reading (Last: $latestReading)",
                    value = finalMeterText,
                    onValueChange = { finalMeterText = it; errorText = null },
                    required = true,
                    leadingIcon = Icons.Filled.Bolt,
                    testTag = "moveout_meter_input"
                )
            }

            RbbCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Generate Final Bill", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        Text("Creates a final rent + electricity bill for move-out", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                    Switch(checked = generateFinalBill, onCheckedChange = { generateFinalBill = it })
                }
            }

            RbbCard(containerColor = SoftBeige) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Security Deposit", style = MaterialTheme.typography.titleMedium, color = NavyPrimary)
                        Text(
                            "Received on: ${DateUtils.formatDisplayDate(deposit?.receivedDate)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    Text(
                        MoneyFormatter.formatRupees(deposit?.depositAmountPaise ?: 0L),
                        style = MaterialTheme.typography.titleLarge,
                        color = NavyPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.height(12.dp))
                RbbAmountField(
                    label = "Refund Amount (₹)",
                    value = refundAmountText,
                    onValueChange = { refundAmountText = it; errorText = null },
                    prefixText = "₹ ",
                    testTag = "moveout_refund_input"
                )
                Spacer(Modifier.height(10.dp))
                RbbDatePickerField(
                    label = "Refund Date",
                    isoDate = refundDate,
                    onDateSelected = { refundDate = it },
                    testTag = "moveout_refund_date_input"
                )
            }

            if (errorText != null) {
                Text(errorText!!, color = StatusRed, style = MaterialTheme.typography.bodySmall)
            }

            var isSubmittingMoveOut by remember { mutableStateOf(false) }

            RbbPrimaryButton(
                text = if (isSubmittingMoveOut) "Completing Move Out..." else "Complete Move Out",
                enabled = !isSubmittingMoveOut,
                onClick = {
                    if (isSubmittingMoveOut) return@RbbPrimaryButton
                    val finalMeter = if (unit.meterApplicable) finalMeterText.trim().toLongOrNull() else null
                    if (unit.meterApplicable && (finalMeter == null || finalMeter < latestReading)) {
                        errorText = "Final meter reading must be at least $latestReading."
                        return@RbbPrimaryButton
                    }
                    val trimmedRefund = refundAmountText.trim()
                    if (trimmedRefund.startsWith("-")) {
                        errorText = "Refund amount cannot be negative."
                        return@RbbPrimaryButton
                    }
                    val refundPaise = MoneyFormatter.parseRupeesToPaise(trimmedRefund.ifBlank { "0" })
                    if (refundPaise == null || refundPaise < 0L) {
                        errorText = "Please enter a valid non-negative refund amount."
                        return@RbbPrimaryButton
                    }
                    if (deposit != null && refundPaise > deposit.depositAmountPaise) {
                        errorText = "Refund amount cannot exceed received deposit."
                        return@RbbPrimaryButton
                    }
                    isSubmittingMoveOut = true
                    viewModel.completeMoveOut(
                        tenancyId = tenancyId,
                        moveOutDate = moveOutDate.trim(),
                        finalMeterReading = finalMeter,
                        refundAmountPaise = refundPaise,
                        refundDate = refundDate.trim(),
                        generateFinalBill = generateFinalBill
                    ) { res ->
                        isSubmittingMoveOut = false
                        res.onSuccess {
                            viewModel.showMessage("Move-out completed. ${unit.unitName} is now vacant.")
                            onCompleted()
                        }.onFailure { err ->
                            errorText = err.message ?: "Failed to complete move-out"
                        }
                    }
                },
                testTag = "complete_moveout_btn"
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun TenantAvatar(name: String, photoPath: String?, size: Int = 44) {
    val context = LocalContext.current
    val initials = remember(name) {
        name.trim().split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }.ifBlank { "T" }
    }
    val photoModel = remember(photoPath) { AttachmentStorageManager.resolvePhotoModel(context, photoPath) }
    if (photoModel != null) {
        AsyncImage(
            model = photoModel,
            contentDescription = name,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(size.dp)
                .clip(CircleShape)
                .background(IceBlueSurface)
        )
    } else {
        Box(
            modifier = Modifier
                .size(size.dp)
                .clip(CircleShape)
                .background(IceBlueSurface),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = initials,
                style = MaterialTheme.typography.titleMedium,
                color = NavyPrimary,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

fun resolveUriMetadata(context: Context, uri: Uri): Triple<String, Long, String> {
    var fileName = "document_${System.currentTimeMillis()}"
    var fileSize = 0L
    val mimeType = context.contentResolver.getType(uri) ?: "application/octet-stream"
    context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (nameIdx >= 0) fileName = cursor.getString(nameIdx) ?: fileName
            if (sizeIdx >= 0) fileSize = cursor.getLong(sizeIdx)
        }
    }
    return Triple(fileName, fileSize, mimeType)
}

fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "Unknown size"
    val kb = bytes / 1024.0
    return if (kb < 1024.0) String.format("%.0f KB", kb) else String.format("%.1f MB", kb / 1024.0)
}
