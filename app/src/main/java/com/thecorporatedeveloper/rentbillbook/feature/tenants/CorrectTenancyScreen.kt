package com.thecorporatedeveloper.rentbillbook.feature.tenants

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
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.thecorporatedeveloper.rentbillbook.R
import com.thecorporatedeveloper.rentbillbook.core.common.DateUtils
import com.thecorporatedeveloper.rentbillbook.core.common.MoneyFormatter
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbCard
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbFormField
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbFormHeaderBanner
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbKeyValueRow
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbMenuRow
import com.thecorporatedeveloper.rentbillbook.domain.model.TenancyImpactSummary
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

/**
 * V2 Part 3: Dedicated "Correct Tenancy / Remove Tenancy" screen.
 * Displays complete tenancy & financial impact summary and guides landlords through:
 * 1. Correct Tenant Assignment
 * 2. Transfer to Another Vacant Room
 * 3. End Tenancy / Move Out
 * 4. Remove Incorrect Tenancy (with explicit financial reversal & dependency confirmation)
 */
@Composable
fun CorrectTenancyScreen(
    tenancyId: String,
    state: RentBillBookUiState,
    viewModel: RentBillBookViewModel,
    onBack: () -> Unit,
    onEndTenancy: (String) -> Unit,
    onCompleted: () -> Unit
) {
    var impact by remember { mutableStateOf<TenancyImpactSummary?>(null) }
    var showChangeTenantDialog by remember { mutableStateOf(false) }
    var showTransferRoomDialog by remember { mutableStateOf(false) }
    var showRemoveTenancyDialog by remember { mutableStateOf(false) }
    var isProcessing by remember { mutableStateOf(false) }

    val tenancy = remember(state.tenancies, tenancyId) {
        state.tenancies.firstOrNull { it.tenancyId == tenancyId }
    }
    val otherTenants = remember(state.tenants, tenancy) {
        state.tenants.filter { it.tenantId != tenancy?.tenantId }
    }
    val activeOccupiedUnitIds = remember(state.tenancies) {
        state.tenancies.filter { it.tenancyStatus == "ACTIVE" }.map { it.unitId }.toSet()
    }
    val vacantUnits = remember(state.units, activeOccupiedUnitIds, tenancy) {
        state.units.filter { it.unitId != tenancy?.unitId && it.unitId !in activeOccupiedUnitIds }
    }
    val propertiesById = remember(state.properties) { state.properties.associateBy { it.propertyId } }

    LaunchedEffect(tenancyId, state.bills.size, state.payments.size, state.meterReadings.size) {
        viewModel.getTenancyImpactSummary(tenancyId) { summary ->
            impact = summary
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("screen_correct_tenancy"),
        containerColor = ScreenBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            RbbFormHeaderBanner(
                title = stringResource(R.string.correct_tenancy_title),
                subtitle = stringResource(R.string.correct_tenancy_subtitle),
                illustrationRes = R.drawable.ill_tenants_banner,
                onBack = onBack
            )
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
            if (impact != null) {
                val summary = impact!!
                item {
                    RbbCard {
                        Text(
                            text = stringResource(R.string.correct_tenancy_summary_header),
                            style = MaterialTheme.typography.titleMedium,
                            color = NavyPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(8.dp))
                        RbbKeyValueRow(label = stringResource(R.string.label_tenant_name), value = summary.tenantName, boldValue = true)
                        RbbKeyValueRow(label = stringResource(R.string.label_property), value = summary.propertyName)
                        RbbKeyValueRow(label = stringResource(R.string.label_room_unit), value = summary.unitName, boldValue = true)
                        RbbKeyValueRow(label = stringResource(R.string.label_move_in_date), value = DateUtils.formatDisplayDate(summary.moveInDate))
                        RbbKeyValueRow(label = stringResource(R.string.label_monthly_rent), value = MoneyFormatter.formatPaise(summary.monthlyRentPaise))
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = DividerLight)
                        RbbKeyValueRow(label = stringResource(R.string.label_readings_count), value = summary.readingCount.toString())
                        RbbKeyValueRow(label = stringResource(R.string.label_bills_count), value = summary.billCount.toString())
                        RbbKeyValueRow(label = stringResource(R.string.label_payments_count), value = summary.activePaymentCount.toString())
                        RbbKeyValueRow(
                            label = stringResource(R.string.label_total_paid),
                            value = MoneyFormatter.formatPaise(summary.totalPaidPaise),
                            valueColor = StatusGreen,
                            boldValue = true
                        )
                        RbbKeyValueRow(
                            label = stringResource(R.string.label_outstanding_balance),
                            value = MoneyFormatter.formatPaise(summary.outstandingPaise),
                            valueColor = if (summary.outstandingPaise > 0L) StatusRed else StatusGreen,
                            boldValue = true
                        )
                    }
                }
            }

            item {
                Text(
                    text = stringResource(R.string.correct_tenancy_actions_header),
                    style = MaterialTheme.typography.titleSmall,
                    color = NavyPrimary,
                    fontWeight = FontWeight.Bold
                )
            }

            // Action 1: Correct Tenant Assignment
            item {
                RbbMenuRow(
                    icon = Icons.Filled.Person,
                    iconTint = BrandBlue,
                    iconBg = IceBlueSurface,
                    title = stringResource(R.string.correct_tenancy_change_tenant_title),
                    subtitle = stringResource(R.string.correct_tenancy_change_tenant_desc),
                    onClick = { showChangeTenantDialog = true },
                    testTag = "action_correct_tenant_assignment"
                )
            }

            // Action 2: Transfer to Another Room
            if (tenancy?.tenancyStatus == "ACTIVE") {
                item {
                    RbbMenuRow(
                        icon = Icons.Filled.SwapHoriz,
                        iconTint = StatusGreen,
                        iconBg = SoftGreenSurface,
                        title = stringResource(R.string.correct_tenancy_transfer_room_title),
                        subtitle = stringResource(R.string.correct_tenancy_transfer_room_desc),
                        onClick = { showTransferRoomDialog = true },
                        testTag = "action_transfer_another_room"
                    )
                }

                // Action 3: End Tenancy
                item {
                    RbbMenuRow(
                        icon = Icons.AutoMirrored.Filled.ExitToApp,
                        iconTint = StatusOrange,
                        iconBg = SoftOrangeSurface,
                        title = stringResource(R.string.correct_tenancy_end_title),
                        subtitle = stringResource(R.string.correct_tenancy_end_desc),
                        onClick = { onEndTenancy(tenancyId) },
                        testTag = "action_end_tenancy_move_out"
                    )
                }
            }

            // Action 4: Remove Incorrect Tenancy
            item {
                RbbMenuRow(
                    icon = Icons.Filled.DeleteForever,
                    iconTint = StatusRed,
                    iconBg = SoftRedSurface,
                    title = stringResource(R.string.correct_tenancy_remove_title),
                    subtitle = stringResource(R.string.correct_tenancy_remove_desc),
                    onClick = { showRemoveTenancyDialog = true },
                    testTag = "action_remove_incorrect_tenancy"
                )
            }
        }
    }

    // Dialog 1: Correct Tenant Assignment
    if (showChangeTenantDialog) {
        var pickedTenantId by remember { mutableStateOf(otherTenants.firstOrNull()?.tenantId.orEmpty()) }
        var showMenu by remember { mutableStateOf(false) }
        var reason by remember { mutableStateOf("") }
        var dialogError by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { if (!isProcessing) showChangeTenantDialog = false },
            modifier = Modifier.testTag("dialog_change_tenant"),
            title = { Text(stringResource(R.string.correct_tenancy_change_tenant_title), fontWeight = FontWeight.Bold, color = NavyPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.correct_tenancy_change_tenant_confirm_note), style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    if (otherTenants.isEmpty()) {
                        Text(stringResource(R.string.correct_tenancy_no_other_tenants), style = MaterialTheme.typography.bodyMedium, color = StatusRed)
                    } else {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            val selected = otherTenants.firstOrNull { it.tenantId == pickedTenantId }
                            Surface(
                                onClick = { showMenu = true },
                                shape = RoundedCornerShape(10.dp),
                                color = ScreenBackground,
                                border = BorderStroke(1.dp, BorderSubtle),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(selected?.fullName ?: "", fontWeight = FontWeight.SemiBold, color = TextPrimary)
                                    Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null)
                                }
                            }
                            DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                                otherTenants.forEach { t ->
                                    DropdownMenuItem(
                                        text = { Text("${t.fullName} (${t.mobileNumber})") },
                                        onClick = {
                                            pickedTenantId = t.tenantId
                                            showMenu = false
                                        }
                                    )
                                }
                            }
                        }
                        RbbFormField(
                            label = stringResource(R.string.label_reason_optional),
                            value = reason,
                            onValueChange = { reason = it },
                            placeholder = stringResource(R.string.placeholder_correction_reason)
                        )
                    }
                    if (!dialogError.isNullOrBlank()) {
                        Text(dialogError!!, style = MaterialTheme.typography.bodySmall, color = StatusRed)
                    }
                }
            },
            confirmButton = {
                if (otherTenants.isNotEmpty()) {
                    Button(
                        enabled = !isProcessing && pickedTenantId.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = BrandBlue),
                        onClick = {
                            isProcessing = true
                            dialogError = null
                            viewModel.correctTenancyTenantAssignment(tenancyId, pickedTenantId, reason) { res ->
                                isProcessing = false
                                res.onSuccess {
                                    showChangeTenantDialog = false
                                    viewModel.showMessage("Tenant assignment corrected successfully.")
                                    onCompleted()
                                }.onFailure { err ->
                                    dialogError = err.message ?: "Unable to reassign tenant."
                                }
                            }
                        }
                    ) {
                        Text(stringResource(R.string.action_confirm))
                    }
                }
            },
            dismissButton = {
                TextButton(enabled = !isProcessing, onClick = { showChangeTenantDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    // Dialog 2: Transfer to Another Room
    if (showTransferRoomDialog) {
        var pickedUnitId by remember { mutableStateOf(vacantUnits.firstOrNull()?.unitId.orEmpty()) }
        var showMenu by remember { mutableStateOf(false) }
        var reason by remember { mutableStateOf("") }
        var dialogError by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { if (!isProcessing) showTransferRoomDialog = false },
            modifier = Modifier.testTag("dialog_transfer_room"),
            title = { Text(stringResource(R.string.correct_tenancy_transfer_room_title), fontWeight = FontWeight.Bold, color = NavyPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (vacantUnits.isEmpty()) {
                        Text(stringResource(R.string.correct_tenancy_no_vacant_rooms), style = MaterialTheme.typography.bodyMedium, color = StatusRed)
                    } else {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            val u = vacantUnits.firstOrNull { it.unitId == pickedUnitId }
                            val pName = u?.let { propertiesById[it.propertyId]?.propertyName }.orEmpty()
                            Surface(
                                onClick = { showMenu = true },
                                shape = RoundedCornerShape(10.dp),
                                color = ScreenBackground,
                                border = BorderStroke(1.dp, BorderSubtle),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (u != null) "${u.unitName} ($pName)" else "",
                                        fontWeight = FontWeight.SemiBold,
                                        color = TextPrimary
                                    )
                                    Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null)
                                }
                            }
                            DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                                vacantUnits.forEach { unit ->
                                    val prop = propertiesById[unit.propertyId]?.propertyName.orEmpty()
                                    DropdownMenuItem(
                                        text = { Text("${unit.unitName} — $prop") },
                                        onClick = {
                                            pickedUnitId = unit.unitId
                                            showMenu = false
                                        }
                                    )
                                }
                            }
                        }
                        RbbFormField(
                            label = stringResource(R.string.label_reason_optional),
                            value = reason,
                            onValueChange = { reason = it },
                            placeholder = stringResource(R.string.placeholder_correction_reason)
                        )
                    }
                    if (!dialogError.isNullOrBlank()) {
                        Text(dialogError!!, style = MaterialTheme.typography.bodySmall, color = StatusRed)
                    }
                }
            },
            confirmButton = {
                if (vacantUnits.isNotEmpty()) {
                    Button(
                        enabled = !isProcessing && pickedUnitId.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = BrandBlue),
                        onClick = {
                            val targetUnit = vacantUnits.firstOrNull { it.unitId == pickedUnitId } ?: return@Button
                            isProcessing = true
                            dialogError = null
                            viewModel.transferTenancyToAnotherRoom(
                                tenancyId = tenancyId,
                                targetPropertyId = targetUnit.propertyId,
                                targetUnitId = targetUnit.unitId,
                                reason = reason
                            ) { res ->
                                isProcessing = false
                                res.onSuccess {
                                    showTransferRoomDialog = false
                                    viewModel.showMessage("Tenant transferred to ${targetUnit.unitName}.")
                                    onCompleted()
                                }.onFailure { err ->
                                    dialogError = err.message ?: "Unable to transfer room."
                                }
                            }
                        }
                    ) {
                        Text(stringResource(R.string.action_confirm))
                    }
                }
            },
            dismissButton = {
                TextButton(enabled = !isProcessing, onClick = { showTransferRoomDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    // Dialog 3: Delete Tenancy & All Linked Records
    if (showRemoveTenancyDialog) {
        val summary = impact
        var dialogError by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { if (!isProcessing) showRemoveTenancyDialog = false },
            modifier = Modifier.testTag("dialog_remove_tenancy"),
            icon = { Icon(Icons.Filled.Warning, contentDescription = null, tint = StatusRed) },
            title = { Text(stringResource(R.string.correct_tenancy_remove_title), fontWeight = FontWeight.Bold, color = StatusRed) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(
                            R.string.correct_tenancy_remove_impact,
                            summary?.readingCount ?: 0,
                            summary?.billCount ?: 0,
                            summary?.activePaymentCount ?: 0,
                            MoneyFormatter.formatPaise(summary?.totalPaidPaise ?: 0L)
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary
                    )
                    Text(
                        text = stringResource(R.string.delete_cannot_be_undone_warning),
                        style = MaterialTheme.typography.labelMedium,
                        color = StatusRed,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (!dialogError.isNullOrBlank()) {
                        Text(dialogError!!, style = MaterialTheme.typography.bodySmall, color = StatusRed)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !isProcessing,
                    colors = ButtonDefaults.buttonColors(containerColor = StatusRed),
                    modifier = Modifier.testTag("remove_tenancy_confirm_btn"),
                    onClick = {
                        isProcessing = true
                        dialogError = null
                        viewModel.removeIncorrectTenancy(
                            tenancyId = tenancyId,
                            reason = "Tenancy deleted by landlord",
                            reversePaymentsFirst = true
                        ) { res ->
                            isProcessing = false
                            res.onSuccess {
                                showRemoveTenancyDialog = false
                                viewModel.showMessage("Tenancy and linked records deleted. Room restored to Vacant.")
                                onCompleted()
                            }.onFailure { err ->
                                dialogError = err.message ?: "Unable to delete tenancy."
                            }
                        }
                    }
                ) {
                    Text(stringResource(R.string.action_delete_permanently))
                }
            },
            dismissButton = {
                TextButton(enabled = !isProcessing, onClick = { showRemoveTenancyDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}
