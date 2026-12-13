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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.thecorporatedeveloper.rentbillbook.R
import com.thecorporatedeveloper.rentbillbook.domain.model.BulkTenantCreationResult
import com.thecorporatedeveloper.rentbillbook.domain.model.BulkTenantRowError
import com.thecorporatedeveloper.rentbillbook.domain.model.BulkTenantRowInput
import com.thecorporatedeveloper.rentbillbook.domain.model.BulkTenantValidatedRow
import com.thecorporatedeveloper.rentbillbook.domain.usecase.BulkTenantValidator
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookUiState
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookViewModel
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbBottomFormCtaBar
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbCard
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbFormField
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbFormHeaderBanner
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbOutlinedButton
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbPrimaryButton
import com.thecorporatedeveloper.rentbillbook.ui.theme.BrandBlue
import com.thecorporatedeveloper.rentbillbook.ui.theme.IceBlueSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.NavyPrimary
import com.thecorporatedeveloper.rentbillbook.ui.theme.ScreenBackground
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftGreenSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftRedSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusGreen
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusRed
import com.thecorporatedeveloper.rentbillbook.ui.theme.TextSecondary

/**
 * Bulk Add Tenants Screen (v1.0.3).
 * Creates TenantEntity records only (never creates tenancies, rooms, bills, payments, or readings).
 * Supports unlimited rows, per-row Indian mobile validation, intra-batch & DB duplicate detection,
 * atomic Room transaction persistence, and double-tap submission protection.
 */
@Composable
fun BulkAddTenantsScreen(
    state: RentBillBookUiState,
    viewModel: RentBillBookViewModel,
    onBack: () -> Unit,
    onDone: () -> Unit
) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    var nextRowCounter by remember { mutableIntStateOf(4) }
    val rows = remember {
        mutableStateListOf(
            BulkTenantRowInput(rowId = "row_1", fullName = "", mobileNumber = ""),
            BulkTenantRowInput(rowId = "row_2", fullName = "", mobileNumber = ""),
            BulkTenantRowInput(rowId = "row_3", fullName = "", mobileNumber = "")
        )
    }

    var showValidationErrors by remember { mutableStateOf(false) }
    var formErrorText by remember { mutableStateOf<String?>(null) }
    var isSubmitting by remember { mutableStateOf(false) }
    var summaryResult by remember { mutableStateOf<BulkTenantCreationResult?>(null) }

    val nonEmptyRows = rows.filter { it.fullName.isNotBlank() || it.mobileNumber.isNotBlank() }
    val liveValidatedMap: Map<String, BulkTenantValidatedRow> = remember(rows.toList(), state.tenants) {
        BulkTenantValidator.validateBatch(nonEmptyRows, state.tenants)
            .associateBy { it.input.rowId }
    }
    val validCount = liveValidatedMap.values.count { it.isValid }

    val noRowsErrorMsg = stringResource(R.string.bulk_add_tenants_err_no_rows)

    fun submitAll() {
        if (isSubmitting) return
        keyboardController?.hide()
        focusManager.clearFocus()
        showValidationErrors = true
        formErrorText = null

        val filled = rows.filter { it.fullName.isNotBlank() || it.mobileNumber.isNotBlank() }
        if (filled.isEmpty()) {
            formErrorText = noRowsErrorMsg
            return
        }

        val validated = BulkTenantValidator.validateBatch(filled, state.tenants)
        if (validated.none { it.isValid }) {
            // Keep screen open with all inline errors visible and show summary if desired
            summaryResult = BulkTenantCreationResult(
                createdTenants = emptyList(),
                rejectedRows = validated
            )
            return
        }

        isSubmitting = true
        viewModel.bulkCreateTenants(filled) { res ->
            isSubmitting = false
            res.onSuccess { result ->
                summaryResult = result
            }.onFailure { err ->
                formErrorText = err.message ?: noRowsErrorMsg
            }
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("screen_bulk_add_tenants"),
        containerColor = ScreenBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            RbbFormHeaderBanner(
                title = stringResource(R.string.bulk_add_tenants_title),
                subtitle = stringResource(R.string.bulk_add_tenants_subtitle),
                illustrationRes = R.drawable.ill_qa_add_tenant,
                onBack = onBack,
                bannerTestTag = "bulk_add_tenants_hero_banner"
            )
        },
        bottomBar = {
            RbbBottomFormCtaBar {
                RbbPrimaryButton(
                    text = if (isSubmitting) {
                        stringResource(R.string.bulk_add_tenants_saving)
                    } else if (validCount > 0) {
                        "${stringResource(R.string.bulk_add_tenants_save_all)} ($validCount)"
                    } else {
                        stringResource(R.string.bulk_add_tenants_save_all)
                    },
                    icon = Icons.Filled.CheckCircle,
                    enabled = !isSubmitting,
                    onClick = { submitAll() },
                    testTag = "bulk_save_all_tenants_btn"
                )
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .testTag("bulk_add_tenants_list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = IceBlueSurface,
                    border = BorderStroke(1.dp, BrandBlue.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Info,
                            contentDescription = null,
                            tint = BrandBlue,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.bulk_add_tenants_info_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = NavyPrimary
                            )
                            if (validCount > 0) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = stringResource(R.string.bulk_add_tenants_valid_count, validCount),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StatusGreen,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            if (formErrorText != null) {
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = SoftRedSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("bulk_add_tenants_form_error")
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ErrorOutline,
                                contentDescription = null,
                                tint = StatusRed,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = formErrorText!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = StatusRed
                            )
                        }
                    }
                }
            }

            itemsIndexed(rows, key = { _, item -> item.rowId }) { index, row ->
                val validated = liveValidatedMap[row.rowId]
                val hasTouched = row.fullName.isNotBlank() || row.mobileNumber.isNotBlank()
                val shouldShowRowError = validated != null && !validated.isValid &&
                    (showValidationErrors || (hasTouched && validated.error != BulkTenantRowError.EMPTY_MOBILE && validated.error != BulkTenantRowError.EMPTY_NAME))

                val rowErrorMessage = if (shouldShowRowError) {
                    bulkTenantErrorText(validated)
                } else {
                    null
                }

                RbbCard(
                    modifier = Modifier.testTag("bulk_tenant_card_$index")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (validated?.isValid == true) SoftGreenSurface else IceBlueSurface
                            ) {
                                Text(
                                    text = stringResource(R.string.bulk_add_tenants_row_title, index + 1),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (validated?.isValid == true) StatusGreen else NavyPrimary,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        if (rows.size > 1) {
                            IconButton(
                                onClick = {
                                    rows.removeAt(index)
                                    formErrorText = null
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("bulk_tenant_remove_$index")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DeleteOutline,
                                    contentDescription = stringResource(R.string.bulk_add_tenants_remove_row),
                                    tint = StatusRed
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))

                    RbbFormField(
                        label = stringResource(R.string.bulk_add_tenants_name_label),
                        value = row.fullName,
                        onValueChange = { newVal ->
                            rows[index] = row.copy(fullName = newVal)
                            formErrorText = null
                        },
                        placeholder = stringResource(R.string.bulk_add_tenants_name_placeholder),
                        required = true,
                        leadingIcon = Icons.Filled.Person,
                        imeAction = ImeAction.Next,
                        keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Next) }),
                        testTag = "bulk_tenant_name_$index"
                    )

                    Spacer(Modifier.height(10.dp))

                    RbbFormField(
                        label = stringResource(R.string.bulk_add_tenants_mobile_label),
                        value = row.mobileNumber,
                        onValueChange = { newVal ->
                            rows[index] = row.copy(mobileNumber = newVal)
                            formErrorText = null
                        },
                        placeholder = stringResource(R.string.bulk_add_tenants_mobile_placeholder),
                        required = true,
                        leadingIcon = Icons.Filled.Phone,
                        keyboardType = KeyboardType.Phone,
                        imeAction = if (index == rows.lastIndex) ImeAction.Done else ImeAction.Next,
                        keyboardActions = KeyboardActions(
                            onNext = { focusManager.moveFocus(FocusDirection.Next) },
                            onDone = {
                                keyboardController?.hide()
                                focusManager.clearFocus()
                            }
                        ),
                        testTag = "bulk_tenant_mobile_$index"
                    )

                    if (rowErrorMessage != null) {
                        Spacer(Modifier.height(8.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = SoftRedSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("bulk_tenant_error_$index")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ErrorOutline,
                                    contentDescription = null,
                                    tint = StatusRed,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = rowErrorMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StatusRed
                                )
                            }
                        }
                    }
                }
            }

            item {
                RbbOutlinedButton(
                    text = stringResource(R.string.bulk_add_tenants_add_another),
                    icon = Icons.Filled.Add,
                    borderColor = BrandBlue,
                    contentColor = BrandBlue,
                    onClick = {
                        val id = "row_${nextRowCounter++}"
                        rows.add(BulkTenantRowInput(rowId = id, fullName = "", mobileNumber = ""))
                    },
                    testTag = "bulk_add_another_tenant_btn"
                )
            }

            item {
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (summaryResult != null) {
        val result = summaryResult!!
        AlertDialog(
            onDismissRequest = {
                summaryResult = null
                if (result.createdCount > 0 && result.rejectedCount == 0) {
                    onDone()
                }
            },
            modifier = Modifier.testTag("bulk_add_tenants_summary_dialog"),
            icon = {
                Icon(
                    imageVector = if (result.createdCount > 0) Icons.Filled.GroupAdd else Icons.Filled.ErrorOutline,
                    contentDescription = null,
                    tint = if (result.createdCount > 0) StatusGreen else StatusRed
                )
            },
            title = {
                Text(
                    text = stringResource(R.string.bulk_add_tenants_summary_title),
                    fontWeight = FontWeight.Bold,
                    color = NavyPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (result.createdCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = SoftGreenSurface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = stringResource(R.string.bulk_add_tenants_summary_created, result.createdCount),
                                style = MaterialTheme.typography.bodyMedium,
                                color = StatusGreen,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = SoftRedSurface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = stringResource(R.string.bulk_add_tenants_summary_none_created),
                                style = MaterialTheme.typography.bodySmall,
                                color = StatusRed,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    if (result.rejectedCount > 0) {
                        Text(
                            text = stringResource(R.string.bulk_add_tenants_summary_rejected, result.rejectedCount),
                            style = MaterialTheme.typography.labelMedium,
                            color = StatusRed,
                            fontWeight = FontWeight.SemiBold
                        )
                        result.rejectedRows.take(6).forEach { rej ->
                            val label = rej.trimmedName.ifBlank { rej.formattedMobile.ifBlank { "—" } }
                            Text(
                                text = "• $label: ${bulkTenantErrorText(rej)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val hadCreated = result.createdCount > 0
                        summaryResult = null
                        if (hadCreated) {
                            onDone()
                        }
                    },
                    modifier = Modifier.testTag("bulk_summary_done_btn")
                ) {
                    Text(stringResource(R.string.bulk_add_tenants_done), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                if (result.createdCount > 0) {
                    TextButton(
                        onClick = {
                            summaryResult = null
                            showValidationErrors = false
                            formErrorText = null
                            rows.clear()
                            repeat(3) {
                                rows.add(
                                    BulkTenantRowInput(
                                        rowId = "row_${nextRowCounter++}",
                                        fullName = "",
                                        mobileNumber = ""
                                    )
                                )
                            }
                        },
                        modifier = Modifier.testTag("bulk_summary_add_more_btn")
                    ) {
                        Text(stringResource(R.string.bulk_add_tenants_add_more))
                    }
                }
            }
        )
    }
}

@Composable
private fun bulkTenantErrorText(row: BulkTenantValidatedRow): String {
    return when (row.error) {
        BulkTenantRowError.NONE -> ""
        BulkTenantRowError.EMPTY_NAME -> stringResource(R.string.bulk_add_tenants_err_empty_name)
        BulkTenantRowError.EMPTY_MOBILE -> stringResource(R.string.bulk_add_tenants_err_empty_mobile)
        BulkTenantRowError.INVALID_MOBILE -> stringResource(R.string.bulk_add_tenants_err_invalid_mobile)
        BulkTenantRowError.DUPLICATE_IN_BATCH -> stringResource(
            R.string.bulk_add_tenants_err_dup_batch,
            row.duplicateWithName ?: ""
        )
        BulkTenantRowError.DUPLICATE_EXISTING -> stringResource(
            R.string.bulk_add_tenants_err_dup_existing,
            row.duplicateWithName ?: ""
        )
    }
}
