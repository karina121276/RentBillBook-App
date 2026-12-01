package com.thecorporatedeveloper.rentbillbook.feature.tenants

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.thecorporatedeveloper.rentbillbook.R
import com.thecorporatedeveloper.rentbillbook.core.common.AttachmentStorageManager
import com.thecorporatedeveloper.rentbillbook.core.common.DateUtils
import com.thecorporatedeveloper.rentbillbook.core.common.MediaHelper
import com.thecorporatedeveloper.rentbillbook.core.common.MoneyFormatter
import com.thecorporatedeveloper.rentbillbook.core.common.rememberCameraCaptureController
import com.thecorporatedeveloper.rentbillbook.core.database.BillEntity
import com.thecorporatedeveloper.rentbillbook.core.database.DepositEntity
import com.thecorporatedeveloper.rentbillbook.core.database.DocumentEntity
import com.thecorporatedeveloper.rentbillbook.core.database.MeterReadingEntity
import com.thecorporatedeveloper.rentbillbook.core.database.PaymentEntity
import com.thecorporatedeveloper.rentbillbook.core.database.TenancyEntity
import com.thecorporatedeveloper.rentbillbook.core.database.UnitEntity
import com.thecorporatedeveloper.rentbillbook.core.designsystem.BillStatusPill
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbCard
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbEmptyState
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbOutlinedButton
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbPrimaryButton
import com.thecorporatedeveloper.rentbillbook.core.designsystem.StatusPill
import com.thecorporatedeveloper.rentbillbook.domain.model.PaymentMethod
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookUiState
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookViewModel
import com.thecorporatedeveloper.rentbillbook.ui.theme.BorderSubtle
import com.thecorporatedeveloper.rentbillbook.ui.theme.BrandBlue
import com.thecorporatedeveloper.rentbillbook.ui.theme.BrandGold
import com.thecorporatedeveloper.rentbillbook.ui.theme.DividerLight
import com.thecorporatedeveloper.rentbillbook.ui.theme.IceBlueSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.NavyPrimary
import com.thecorporatedeveloper.rentbillbook.ui.theme.ScreenBackground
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

/**
 * Pure, deterministic filtering and sorting logic for all 5 Tenant Details tabs.
 * Strictly isolates data to the selected tenant and tenancy/unit.
 */
object TenantDetailsFilters {

    private val tenantDocCategories = setOf("ID_PROOF", "AGREEMENT", "OTHER")

    fun billsForTenant(
        state: RentBillBookUiState,
        tenantId: String
    ): List<BillEntity> {
        return state.bills
            .filter { it.tenantId == tenantId }
            .sortedWith(
                compareByDescending<BillEntity> { it.billingPeriodStart }
                    .thenByDescending { it.billDate }
                    .thenByDescending { it.createdAt }
            )
    }

    fun paymentsForTenant(
        state: RentBillBookUiState,
        tenantId: String
    ): List<PaymentEntity> {
        return state.payments
            .filter { it.tenantId == tenantId }
            .sortedWith(
                compareByDescending<PaymentEntity> { it.paymentDate }
                    .thenByDescending { it.createdAt }
            )
    }

    /**
     * Filters electricity readings strictly by the selected tenant's active tenancy & unit
     * (or most recent tenancy & unit if moved out), sorted newest first.
     */
    fun readingsForTenancy(
        state: RentBillBookUiState,
        targetTenancy: TenancyEntity?
    ): List<MeterReadingEntity> {
        if (targetTenancy == null) return emptyList()
        return state.meterReadings
            .filter { it.tenancyId == targetTenancy.tenancyId && it.unitId == targetTenancy.unitId }
            .sortedWith(
                compareByDescending<MeterReadingEntity> { it.readingDate }
                    .thenByDescending { it.createdAt }
            )
    }

    fun documentsForTenant(
        state: RentBillBookUiState,
        tenantId: String
    ): List<DocumentEntity> {
        val tenantTenancyIds = state.tenancies
            .filter { it.tenantId == tenantId }
            .map { it.tenancyId }
            .toSet()
        return state.documents
            .filter { doc ->
                val matchesOwner = doc.tenantId == tenantId ||
                    (doc.tenancyId != null && doc.tenancyId in tenantTenancyIds)
                val isNonProofTenantDoc = doc.documentType != "METER_PHOTO" &&
                    doc.documentType != "PAYMENT_PROOF" &&
                    doc.paymentId == null
                matchesOwner && (doc.documentType in tenantDocCategories || (doc.tenantId == tenantId && isNonProofTenantDoc))
            }
            .sortedByDescending { it.uploadedAt }
    }

    fun documentsForTenantByCategory(
        docs: List<DocumentEntity>,
        categoryKey: String
    ): List<DocumentEntity> {
        return when (categoryKey) {
            "ID_PROOF" -> docs.filter { it.documentType == "ID_PROOF" }
            "AGREEMENT" -> docs.filter { it.documentType == "AGREEMENT" }
            "OTHER" -> docs.filter { it.documentType != "ID_PROOF" && it.documentType != "AGREEMENT" }
            else -> docs
        }
    }

    fun defaultDocumentCategory(docs: List<DocumentEntity>): String {
        return when {
            docs.isEmpty() || docs.any { it.documentType == "ID_PROOF" } -> "ID_PROOF"
            docs.any { it.documentType == "AGREEMENT" } -> "AGREEMENT"
            else -> "OTHER"
        }
    }

    fun depositForTenancy(
        state: RentBillBookUiState,
        tenancyId: String?
    ): DepositEntity? {
        if (tenancyId.isNullOrBlank()) return null
        return state.deposits.firstOrNull { it.tenancyId == tenancyId }
    }

    fun pastDepositsForTenant(
        state: RentBillBookUiState,
        tenantId: String,
        excludeTenancyId: String?
    ): List<DepositEntity> {
        return state.deposits
            .filter { it.tenantId == tenantId && it.tenancyId != excludeTenancyId }
            .sortedByDescending { it.receivedDate }
    }

    /**
     * Never mislabels pending/offline payments as server-confirmed.
     */
    fun paymentDisplayStatus(payment: PaymentEntity): String = when {
        payment.paymentStatus == "REVERSED" -> "Reversed"
        payment.paymentStatus == "REJECTED" -> "Rejected"
        payment.syncStatus != "SYNCED" || payment.paymentStatus == "PENDING" -> "Pending Sync"
        else -> "Confirmed"
    }
}

/**
 * Tab 1: BILLS — Swipeable HorizontalPager page content inside the single outer scroll area.
 */
@Composable
internal fun TenantBillsTabContent(
    bills: List<BillEntity>,
    activeTenancy: TenancyEntity?,
    unitsById: Map<String, UnitEntity>,
    onOpenBillDetails: (String) -> Unit,
    onGenerateBill: (propertyId: String, tenancyId: String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("tenant_tab_bills_content"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (bills.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                RbbCard {
                    RbbEmptyState(
                        icon = Icons.AutoMirrored.Filled.ReceiptLong,
                        title = stringResource(R.string.no_bills_title),
                        subtitle = if (activeTenancy != null) {
                            "Generate a monthly bill for this tenant to track rent, electricity, and payments."
                        } else {
                            "No bills have been generated for this tenant yet."
                        },
                        actionLabel = if (activeTenancy != null) stringResource(R.string.generate_bill_title) else null,
                        onAction = if (activeTenancy != null) {
                            { onGenerateBill(activeTenancy.propertyId, activeTenancy.tenancyId) }
                        } else null
                    )
                }
            }
            return
        }

        bills.forEach { bill ->
            val unitName = unitsById[bill.unitId]?.unitName
            val summaryStripBg = if (bill.remainingAmountPaise <= 0L) SoftGreenSurface else IceBlueSurface
            val summaryStripBorder = if (bill.remainingAmountPaise <= 0L) {
                StatusGreen.copy(alpha = 0.2f)
            } else {
                BrandBlue.copy(alpha = 0.16f)
            }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            RbbCard(
                onClick = { onOpenBillDetails(bill.billId) },
                modifier = Modifier.testTag("tenant_bill_row_${bill.billId}")
            ) {
                // Header: Calendar Icon + Billing Month / Bill Number + Status Pill + Chevron
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(IceBlueSurface),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CalendarMonth,
                                contentDescription = null,
                                tint = BrandBlue,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = DateUtils.formatMonthLabel(bill.billingPeriodStart.take(7)),
                                style = MaterialTheme.typography.titleMedium,
                                color = NavyPrimary,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    append(bill.billNumber)
                                    if (!unitName.isNullOrBlank()) append(" • $unitName")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BillStatusPill(bill.status)
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Open Bill Details",
                            tint = TextMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                HorizontalDivider(color = DividerLight, modifier = Modifier.padding(vertical = 10.dp))

                // Rent | Electricity | Prev. Due
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    MiniMetricColumn(
                        label = "Rent",
                        value = MoneyFormatter.formatRupees(bill.rentAmountPaise),
                        modifier = Modifier.weight(1f),
                        valueColor = NavyPrimary,
                        bold = true
                    )
                    MiniMetricColumn(
                        label = "Electricity",
                        value = MoneyFormatter.formatRupees(bill.electricityAmountPaise),
                        modifier = Modifier.weight(1f),
                        valueColor = NavyPrimary,
                        bold = true
                    )
                    MiniMetricColumn(
                        label = "Prev. Due",
                        value = MoneyFormatter.formatRupees(bill.previousOutstandingPaise),
                        modifier = Modifier.weight(1f),
                        valueColor = if (bill.previousOutstandingPaise > 0L) StatusOrange else NavyPrimary,
                        bold = true
                    )
                }

                Spacer(Modifier.height(10.dp))

                // Bottom Inline Financial Strip (Total Payable | Paid | Rem.)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = summaryStripBg,
                    border = BorderStroke(1.dp, summaryStripBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        InlineAmountSegment(
                            label = "Total Payable",
                            value = MoneyFormatter.formatRupees(bill.totalPayablePaise),
                            valueColor = NavyPrimary,
                            modifier = Modifier.weight(1.25f)
                        )
                        VerticalHairline()
                        InlineAmountSegment(
                            label = "Paid",
                            value = MoneyFormatter.formatRupees(bill.totalPaidPaise),
                            valueColor = StatusGreen,
                            modifier = Modifier.weight(0.95f)
                        )
                        VerticalHairline()
                        InlineAmountSegment(
                            label = "Rem.",
                            value = MoneyFormatter.formatRupees(bill.remainingAmountPaise),
                            valueColor = if (bill.remainingAmountPaise > 0L) StatusRed else StatusGreen,
                            modifier = Modifier.weight(0.9f)
                        )
                    }
                }
            }
        }
    }
}
}

/**
 * Tab 2: PAYMENTS — Swipeable HorizontalPager page content inside the single outer scroll area.
 */
@Composable
internal fun TenantPaymentsTabContent(
    payments: List<PaymentEntity>,
    billsById: Map<String, BillEntity>,
    receiptsByPaymentId: Map<String, com.thecorporatedeveloper.rentbillbook.core.database.ReceiptEntity>,
    proofCountsByPaymentId: Map<String, Int>,
    onOpenPaymentDetails: (String) -> Unit,
    onRecordPayment: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("tenant_tab_payments_content"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (payments.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                RbbCard {
                    RbbEmptyState(
                        icon = Icons.Filled.AccountBalanceWallet,
                        title = stringResource(R.string.no_payments_title),
                        subtitle = stringResource(R.string.no_payments_subtitle),
                        actionLabel = stringResource(R.string.record_payment_title),
                        onAction = onRecordPayment
                    )
                }
            }
            return
        }

        payments.forEach { pay ->
            val bill = billsById[pay.billId]
            val receipt = receiptsByPaymentId[pay.paymentId]
            val proofCount = proofCountsByPaymentId[pay.paymentId] ?: 0
            val statusLabel = TenantDetailsFilters.paymentDisplayStatus(pay)
            val isReversed = pay.paymentStatus == "REVERSED" || pay.paymentStatus == "REJECTED"

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            RbbCard(
                onClick = { onOpenPaymentDetails(pay.paymentId) },
                modifier = Modifier.testTag("tenant_payment_row_${pay.paymentId}")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isReversed) SoftRedSurface else SoftGreenSurface),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AccountBalanceWallet,
                            contentDescription = null,
                            tint = if (isReversed) StatusRed else StatusGreen,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = MoneyFormatter.formatRupees(pay.amountPaise),
                            style = MaterialTheme.typography.titleMedium,
                            color = if (isReversed) StatusRed else NavyPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${DateUtils.formatDisplayDate(pay.paymentDate)} • ${PaymentMethod.fromString(pay.paymentMethod).label}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Bill: ${bill?.billNumber ?: "—"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        when (statusLabel) {
                            "Reversed", "Rejected" -> StatusPill(statusLabel, SoftRedSurface, StatusRed)
                            "Pending Sync" -> StatusPill("Pending Sync", SoftOrangeSurface, StatusOrange)
                            else -> StatusPill("Confirmed", SoftGreenSurface, StatusGreen)
                        }
                        Spacer(Modifier.height(6.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Open Payment Details",
                            tint = TextMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                if (receipt != null || proofCount > 0) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (receipt != null) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = IceBlueSurface,
                                border = BorderStroke(1.dp, BrandBlue.copy(alpha = 0.14f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Receipt,
                                        contentDescription = null,
                                        tint = BrandBlue,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    val receiptPrefix = if (receipt.status == "PROVISIONAL") "Provisional" else "Receipt"
                                    Text(
                                        text = "$receiptPrefix • ${receipt.receiptNumber}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = NavyPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                        if (proofCount > 0) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = SoftPurpleSurface
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AttachFile,
                                        contentDescription = null,
                                        tint = StatusPurple,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(Modifier.width(3.dp))
                                    Text(
                                        text = "$proofCount Proof",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = StatusPurple,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
}

/**
 * Tab 3: ELECTRICITY — Swipeable HorizontalPager page content inside the single outer scroll area.
 */
@Composable
internal fun TenantElectricityTabContent(
    readings: List<MeterReadingEntity>,
    activeTenancy: TenancyEntity?,
    targetUnit: UnitEntity?,
    propsById: Map<String, com.thecorporatedeveloper.rentbillbook.core.database.PropertyEntity>,
    unitsById: Map<String, UnitEntity>,
    docsById: Map<String, DocumentEntity>,
    onOpenReadingDetails: (String) -> Unit,
    onRecordReading: (propertyId: String, unitId: String) -> Unit
) {
    val canRecordReading = activeTenancy != null && targetUnit != null && targetUnit.meterApplicable

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("tenant_tab_electricity_content"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (targetUnit != null && !targetUnit.meterApplicable) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                RbbCard {
                    RbbEmptyState(
                        icon = Icons.Filled.Bolt,
                        title = "Meter Not Applicable",
                        subtitle = "Separate electricity meter tracking is disabled for ${targetUnit.unitName}."
                    )
                }
            }
            return
        }

        if (readings.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                RbbCard {
                    RbbEmptyState(
                        icon = Icons.Filled.Bolt,
                        title = stringResource(R.string.empty_readings),
                        subtitle = if (canRecordReading) {
                            "Record the latest meter reading for ${targetUnit.unitName} to calculate electricity charges automatically."
                        } else {
                            "No meter readings recorded for this tenancy."
                        },
                        actionLabel = if (canRecordReading) stringResource(R.string.record_reading_title) else null,
                        onAction = if (canRecordReading) {
                            { onRecordReading(activeTenancy.propertyId, activeTenancy.unitId) }
                        } else null
                    )
                }
            }
            return
        }

        readings.forEach { reading ->
            val propName = propsById[reading.propertyId]?.propertyName ?: "Property"
            val unitName = unitsById[reading.unitId]?.unitName ?: "Unit"
            val photoDoc = reading.photoDocumentId?.let { docsById[it] }
            val periodMonthLabel = DateUtils.formatMonthLabel((reading.billingPeriodStart ?: reading.readingDate).take(7))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            RbbCard(
                onClick = { onOpenReadingDetails(reading.readingId) },
                modifier = Modifier.testTag("tenant_reading_row_${reading.readingId}")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(SoftOrangeSurface),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Bolt,
                                contentDescription = null,
                                tint = StatusOrange,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = periodMonthLabel,
                                style = MaterialTheme.typography.titleMedium,
                                color = NavyPrimary,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "$propName • $unitName",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = MoneyFormatter.formatRupees(reading.electricityAmountPaise),
                            style = MaterialTheme.typography.titleMedium,
                            color = NavyPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Open Meter Reading Details",
                            tint = TextMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                HorizontalDivider(color = DividerLight, modifier = Modifier.padding(vertical = 8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    MiniMetricColumn(
                        label = "Previous",
                        value = MoneyFormatter.formatIndianInteger(reading.previousReading),
                        modifier = Modifier.weight(1f),
                        valueColor = NavyPrimary,
                        bold = true
                    )
                    MiniMetricColumn(
                        label = "Current",
                        value = MoneyFormatter.formatIndianInteger(reading.currentReading),
                        modifier = Modifier.weight(1f),
                        valueColor = NavyPrimary,
                        bold = true
                    )
                    MiniMetricColumn(
                        label = "Consumed",
                        value = "${MoneyFormatter.formatIndianInteger(reading.unitsConsumed)} u",
                        modifier = Modifier.weight(1f),
                        valueColor = BrandBlue,
                        bold = true
                    )
                    MiniMetricColumn(
                        label = "Rate",
                        value = "${MoneyFormatter.formatRupees(reading.ratePaise)}/u",
                        modifier = Modifier.weight(1f),
                        valueColor = NavyPrimary,
                        bold = true
                    )
                }

                if (photoDoc != null) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val context = LocalContext.current
                        val meterPhotoModel = remember(photoDoc.documentId, photoDoc.storagePath) {
                            AttachmentStorageManager.resolveImageModel(context, photoDoc)
                        }
                        AsyncImage(
                            model = meterPhotoModel ?: Uri.parse(photoDoc.storagePath),
                            contentDescription = "Meter Photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(IceBlueSurface)
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.CameraAlt,
                                contentDescription = null,
                                tint = BrandBlue,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Meter photo attached",
                                style = MaterialTheme.typography.labelSmall,
                                color = BrandBlue,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }
}
}

/**
 * Tab 4: DOCUMENTS — Category filters (Identity Proof, Rental Agreement, Other) + document cards.
 */
@Composable
internal fun TenantDocumentsTabContent(
    allDocs: List<DocumentEntity>,
    selectedCategory: String,
    onSelectCategory: (String) -> Unit,
    onPreviewDoc: (DocumentEntity) -> Unit,
    onDeleteDoc: (DocumentEntity) -> Unit,
    onOpenAddDocDialog: () -> Unit,
    attachmentErrors: Map<String, String> = emptyMap(),
    isSyncing: Boolean = false,
    onRetryDoc: (DocumentEntity) -> Unit = {}
) {
    val filteredDocs = TenantDetailsFilters.documentsForTenantByCategory(allDocs, selectedCategory)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("tenant_tab_documents_content"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val categories = listOf(
            "ID_PROOF" to stringResource(R.string.doc_filter_identity_proof),
            "AGREEMENT" to stringResource(R.string.doc_filter_rental_agreement),
            "OTHER" to stringResource(R.string.doc_filter_other)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .testTag("tenant_doc_filter_row"),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            categories.forEach { (key, label) ->
                val selected = selectedCategory == key
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = if (selected) NavyPrimary else SurfaceWhite,
                    border = if (selected) null else BorderStroke(1.dp, BorderSubtle),
                    shadowElevation = if (selected) 2.dp else 0.dp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(22.dp))
                        .clickable { onSelectCategory(key) }
                        .testTag("doc_filter_$key")
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) Color.White else NavyPrimary,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                }
            }
        }

        if (filteredDocs.isEmpty()) {
            val categoryLabel = when (selectedCategory) {
                "ID_PROOF" -> stringResource(R.string.doc_filter_identity_proof)
                "AGREEMENT" -> stringResource(R.string.doc_filter_rental_agreement)
                else -> stringResource(R.string.doc_filter_other)
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                RbbCard {
                    RbbEmptyState(
                        icon = Icons.Filled.Badge,
                        title = "No $categoryLabel Yet",
                        subtitle = "Capture with camera or choose a PDF/image from your device (up to 10 MB).",
                        actionLabel = stringResource(R.string.action_add_document),
                        onAction = onOpenAddDocDialog
                    )
                }
            }
            return
        }

        filteredDocs.forEach { doc ->
            val typeLabel = when (doc.documentType) {
                "ID_PROOF" -> "Identity Proof"
                "AGREEMENT" -> "Rental Agreement"
                else -> "Other Document"
            }
            val (syncLabel, syncBg, syncFg) = when (doc.uploadStatus) {
                "UPLOADED" -> Triple("Synced", SoftGreenSurface, StatusGreen)
                "UPLOADING" -> Triple("Uploading…", IceBlueSurface, BrandBlue)
                "PENDING_UPLOAD" -> Triple("Pending Sync", SoftOrangeSurface, StatusOrange)
                "FAILED" -> Triple("Sync Failed", SoftRedSurface, StatusRed)
                else -> Triple("Local Only", IceBlueSurface, BrandBlue)
            }
            val docError = if (doc.uploadStatus == "FAILED") attachmentErrors[doc.documentId] else null
            val needsRetry = doc.uploadStatus in setOf("FAILED", "PENDING_UPLOAD", "LOCAL_ONLY")

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            RbbCard(
                onClick = { onPreviewDoc(doc) },
                modifier = Modifier.testTag("tenant_doc_row_${doc.documentId}")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(SoftPurpleSurface),
                        contentAlignment = Alignment.Center
                    ) {
                        val context = LocalContext.current
                        val thumbModel = remember(doc.documentId, doc.storagePath) {
                            AttachmentStorageManager.resolveImageModel(context, doc)
                        }
                        if (doc.mimeType.startsWith("image/") && thumbModel != null) {
                            AsyncImage(
                                model = thumbModel,
                                contentDescription = doc.fileName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Description,
                                contentDescription = null,
                                tint = StatusPurple,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = doc.fileName,
                            style = MaterialTheme.typography.titleSmall,
                            color = NavyPrimary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "$typeLabel • ${DateUtils.formatEpochToDisplay(doc.uploadedAt)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusPill(syncLabel, syncBg, syncFg)
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = ScreenBackground
                            ) {
                                Text(
                                    text = formatFileSize(doc.fileSize),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        if (!docError.isNullOrBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = docError,
                                style = MaterialTheme.typography.labelSmall,
                                color = StatusRed,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("doc_error_${doc.documentId}")
                            )
                        }
                    }
                    if (needsRetry) {
                        IconButton(
                            enabled = !isSyncing,
                            onClick = { onRetryDoc(doc) },
                            modifier = Modifier.testTag("retry_doc_${doc.documentId}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CloudUpload,
                                contentDescription = "Retry cloud upload",
                                tint = StatusOrange
                            )
                        }
                    }
                    IconButton(
                        onClick = { onPreviewDoc(doc) },
                        modifier = Modifier.testTag("preview_doc_${doc.documentId}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Visibility,
                            contentDescription = "Preview document",
                            tint = BrandBlue
                        )
                    }
                    IconButton(
                        onClick = { onDeleteDoc(doc) },
                        modifier = Modifier.testTag("delete_doc_${doc.documentId}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Delete,
                            contentDescription = "Delete document",
                            tint = StatusRed
                        )
                    }
                }
            }
        }
    }
}
}

/**
 * Supporting overlays/dialogs for Tab 4 (Add Document with Camera + File Picker, Preview, Delete Confirm).
 */
@Composable
internal fun TenantDocumentsOverlays(
    tenantId: String,
    targetTenancy: TenancyEntity?,
    initialCategory: String,
    showAddDialog: Boolean,
    docToPreview: DocumentEntity?,
    docToDelete: DocumentEntity?,
    viewModel: RentBillBookViewModel,
    onDismissAddDialog: () -> Unit,
    onDocumentAddedInCategory: (String) -> Unit,
    onDismissPreview: () -> Unit,
    onDismissDelete: () -> Unit
) {
    val context = LocalContext.current
    var uploadCategory by remember(initialCategory, showAddDialog) { mutableStateOf(initialCategory) }
    var isSavingDoc by remember { mutableStateOf(false) }

    fun persistDocument(uri: Uri, grantPersistablePermission: Boolean) {
        if (isSavingDoc) return
        val meta = MediaHelper.resolveUriMetadata(context, uri)
        if (meta.fileSizeBytes > 10L * 1024L * 1024L) {
            viewModel.showMessage("File exceeds 10 MB limit.")
            return
        }
        if (grantPersistablePermission) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        }
        isSavingDoc = true
        val chosenCat = uploadCategory
        viewModel.saveDocument(
            documentType = chosenCat,
            fileName = meta.fileName,
            uriString = uri.toString(),
            mimeType = meta.mimeType,
            fileSize = maxOf(1L, meta.fileSizeBytes),
            tenantId = tenantId,
            tenancyId = targetTenancy?.tenancyId,
            unitId = targetTenancy?.unitId,
            propertyId = targetTenancy?.propertyId
        ) { res ->
            isSavingDoc = false
            res.onSuccess {
                onDocumentAddedInCategory(chosenCat)
                onDismissAddDialog()
                viewModel.showMessage("Document saved and queued for sync.")
            }.onFailure { err ->
                viewModel.showMessage(err.message ?: "Could not save document.")
            }
        }
    }

    val docPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            persistDocument(uri, grantPersistablePermission = true)
        }
    }

    val cameraCapture = rememberCameraCaptureController(
        prefix = "tenant_doc",
        onCaptured = { uri ->
            persistDocument(uri, grantPersistablePermission = false)
        },
        onPermissionDenied = {
            viewModel.showMessage("Camera permission denied. Choose a file from device storage instead.")
        }
    )

    if (showAddDialog) {
        AlertDialog(
            onDismissRequest = { if (!isSavingDoc) onDismissAddDialog() },
            modifier = Modifier.testTag("add_document_dialog"),
            title = {
                Text(
                    text = stringResource(R.string.action_add_document),
                    color = NavyPrimary,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Select Document Category",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextPrimary
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            "ID_PROOF" to stringResource(R.string.doc_filter_identity_proof),
                            "AGREEMENT" to stringResource(R.string.doc_filter_rental_agreement),
                            "OTHER" to stringResource(R.string.doc_filter_other)
                        ).forEach { (key, label) ->
                            val selected = uploadCategory == key
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = if (selected) NavyPrimary else IceBlueSurface,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable { uploadCategory = key }
                                    .testTag("add_doc_cat_$key")
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) Color.White else NavyPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = DividerLight)

                    RbbPrimaryButton(
                        text = stringResource(R.string.action_capture_document),
                        icon = Icons.Filled.CameraAlt,
                        enabled = !isSavingDoc,
                        onClick = { cameraCapture.capture() },
                        testTag = "add_doc_camera_btn"
                    )
                    RbbOutlinedButton(
                        text = stringResource(R.string.action_choose_device_file),
                        icon = Icons.Filled.UploadFile,
                        borderColor = BrandBlue,
                        contentColor = NavyPrimary,
                        onClick = {
                            if (!isSavingDoc) {
                                docPicker.launch(arrayOf("application/pdf", "image/jpeg", "image/png", "image/*"))
                            }
                        },
                        testTag = "add_doc_picker_btn"
                    )
                    Text(
                        text = "Private to your landlord account. Supports PDF, JPG, and PNG up to 10 MB.",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(
                    onClick = { if (!isSavingDoc) onDismissAddDialog() },
                    modifier = Modifier.testTag("add_doc_cancel_btn")
                ) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }

    docToDelete?.let { doc ->
        AlertDialog(
            onDismissRequest = onDismissDelete,
            modifier = Modifier.testTag("doc_delete_dialog"),
            title = { Text("Delete Document?", color = NavyPrimary, fontWeight = FontWeight.Bold) },
            text = { Text("Remove ${doc.fileName}? The stored file and metadata will be permanently deleted.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteDocument(doc.documentId)
                        viewModel.showMessage("Document removed.")
                        onDismissDelete()
                    },
                    modifier = Modifier.testTag("confirm_delete_doc_btn")
                ) { Text("Delete", color = StatusRed, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = onDismissDelete) { Text("Cancel") }
            }
        )
    }

    docToPreview?.let { doc ->
        AlertDialog(
            onDismissRequest = onDismissPreview,
            modifier = Modifier.testTag("doc_preview_dialog"),
            title = { Text(doc.fileName, maxLines = 2, overflow = TextOverflow.Ellipsis, color = NavyPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Category: ${
                            when (doc.documentType) {
                                "ID_PROOF" -> "Identity Proof"
                                "AGREEMENT" -> "Rental Agreement"
                                else -> "Other Document"
                            }
                        }",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "Uploaded: ${DateUtils.formatEpochToDisplay(doc.uploadedAt)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Text(
                        text = "Size: ${formatFileSize(doc.fileSize)} • Status: ${doc.uploadStatus.replace("_", " ")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    val previewError = remember(doc.documentId, doc.uploadStatus) {
                        if (doc.uploadStatus == "FAILED") {
                            AttachmentStorageManager.getDocumentUploadError(context, doc.documentId)
                        } else null
                    }
                    if (!previewError.isNullOrBlank()) {
                        Text(
                            text = "Upload error: $previewError",
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusRed
                        )
                    }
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
                                .clip(RoundedCornerShape(12.dp))
                                .background(IceBlueSurface),
                            contentScale = ContentScale.Fit
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        runCatching {
                            val openUri = AttachmentStorageManager.resolveOpenUri(context, doc)
                                ?: error("Attachment file is unavailable on this device.")
                            val openIntent = Intent(Intent.ACTION_VIEW).apply {
                                setDataAndType(openUri, doc.mimeType.ifBlank { "*/*" })
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(openIntent)
                        }.onFailure {
                            viewModel.showMessage("No compatible local viewer app found for this file.")
                        }
                    }
                ) { Text("Open Locally", color = BrandBlue, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = onDismissPreview) { Text("Close") }
            }
        )
    }
}

/**
 * Tab 5: DEPOSIT — Security deposit card + stacked actions + past tenancy deposit history.
 * Strictly separated from monthly rent and electricity collections.
 */
@Composable
internal fun TenantDepositTabContent(
    primaryDeposit: DepositEntity?,
    pastDeposits: List<DepositEntity>,
    activeTenancy: TenancyEntity?,
    targetTenancy: TenancyEntity?,
    unitsById: Map<String, UnitEntity>,
    onEditTenancy: (String) -> Unit,
    onMoveOut: (String) -> Unit,
    onOpenDepositHistory: (String?) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("tenant_tab_deposit_content"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (primaryDeposit == null || primaryDeposit.depositAmountPaise <= 0L) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                RbbCard(modifier = Modifier.testTag("tenant_deposit_empty_card")) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(SoftOrangeSurface),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.VerifiedUser,
                                    contentDescription = null,
                                    tint = BrandGold,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text("Security Deposit", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                                Text(
                                    text = "₹0",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = NavyPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        StatusPill("Unpaid", SoftOrangeSurface, StatusOrange)
                    }

                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "No security deposit has been recorded for this tenancy yet. Mark it Paid via Edit Tenancy when collected.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Spacer(Modifier.height(10.dp))
                    DepositSeparationNotice()
                }
            }
        } else {
            val unitName = unitsById[primaryDeposit.unitId]?.unitName ?: "Unit"
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                RbbCard(modifier = Modifier.testTag("tenant_deposit_card_${primaryDeposit.depositId}")) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(SoftOrangeSurface),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.VerifiedUser,
                                    contentDescription = null,
                                    tint = BrandGold,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = stringResource(R.string.security_deposit),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextSecondary
                                )
                                Text(
                                    text = MoneyFormatter.formatRupees(primaryDeposit.depositAmountPaise),
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = NavyPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        when (primaryDeposit.status) {
                            "ACTIVE" -> StatusPill("Paid • Active", SoftGreenSurface, StatusGreen)
                            "REFUNDED" -> StatusPill("Refunded", IceBlueSurface, BrandBlue)
                            else -> StatusPill("Partially Refunded", SoftOrangeSurface, StatusOrange)
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider(color = DividerLight)
                    Spacer(Modifier.height(8.dp))

                    DepositIconInfoRow(
                        icon = Icons.Filled.MeetingRoom,
                        label = "Unit",
                        value = unitName,
                        valueColor = NavyPrimary
                    )
                    DepositIconInfoRow(
                        icon = Icons.Filled.CalendarMonth,
                        label = "Date Received",
                        value = DateUtils.formatDisplayDate(primaryDeposit.receivedDate),
                        valueColor = NavyPrimary
                    )
                    DepositIconInfoRow(
                        icon = Icons.Filled.Person,
                        label = "Status",
                        value = when (primaryDeposit.status) {
                            "ACTIVE" -> "Paid (Held Active)"
                            "REFUNDED" -> "Refunded"
                            else -> "Partially Refunded"
                        },
                        valueColor = when (primaryDeposit.status) {
                            "ACTIVE" -> StatusGreen
                            "REFUNDED" -> BrandBlue
                            else -> StatusOrange
                        }
                    )

                    if (primaryDeposit.refundAmountPaise > 0L || !primaryDeposit.refundDate.isNullOrBlank()) {
                        HorizontalDivider(color = DividerLight, modifier = Modifier.padding(vertical = 6.dp))
                        DepositIconInfoRow(
                            icon = Icons.Filled.Savings,
                            label = "Refund Amount",
                            value = MoneyFormatter.formatRupees(primaryDeposit.refundAmountPaise),
                            valueColor = BrandBlue
                        )
                        DepositIconInfoRow(
                            icon = Icons.Filled.CalendarMonth,
                            label = "Refund Date",
                            value = DateUtils.formatDisplayDate(primaryDeposit.refundDate),
                            valueColor = NavyPrimary
                        )
                    }

                    Spacer(Modifier.height(10.dp))
                    DepositSeparationNotice()
                }
            }
        }

        // Action Buttons directly below the Security Deposit Card (matching Reference Image 1 right)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (activeTenancy != null && primaryDeposit != null && primaryDeposit.depositAmountPaise > 0L && primaryDeposit.status == "ACTIVE") {
                RbbPrimaryButton(
                    text = stringResource(R.string.action_settle_refund_move_out),
                    icon = Icons.Filled.SwapHoriz,
                    onClick = { onMoveOut(activeTenancy.tenancyId) },
                    testTag = "tenant_deposit_move_out_btn"
                )
            }
            if (activeTenancy != null) {
                RbbOutlinedButton(
                    text = stringResource(R.string.action_update_deposit_tenancy),
                    icon = Icons.Filled.Edit,
                    borderColor = BrandBlue,
                    contentColor = NavyPrimary,
                    onClick = { onEditTenancy(activeTenancy.tenancyId) },
                    testTag = "tenant_deposit_edit_btn"
                )
            }
            RbbOutlinedButton(
                text = stringResource(R.string.action_open_full_deposit),
                icon = Icons.Filled.Folder,
                borderColor = BrandBlue,
                contentColor = NavyPrimary,
                onClick = { onOpenDepositHistory(targetTenancy?.tenancyId) },
                testTag = "tenant_deposit_full_history_btn"
            )
        }

        if (pastDeposits.isNotEmpty()) {
            Text(
                text = "Previous Tenancy Deposits",
                style = MaterialTheme.typography.titleSmall,
                color = NavyPrimary,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
            )
            pastDeposits.forEach { dep ->
                val unitName = unitsById[dep.unitId]?.unitName ?: "Unit"
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    RbbCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${MoneyFormatter.formatRupees(dep.depositAmountPaise)} • $unitName",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = NavyPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Received: ${DateUtils.formatDisplayDate(dep.receivedDate)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                                if (dep.refundAmountPaise > 0L || !dep.refundDate.isNullOrBlank()) {
                                    Text(
                                        text = "Refunded: ${MoneyFormatter.formatRupees(dep.refundAmountPaise)} on ${DateUtils.formatDisplayDate(dep.refundDate)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = BrandBlue,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                            when (dep.status) {
                                "ACTIVE" -> StatusPill("Active", SoftGreenSurface, StatusGreen)
                                "REFUNDED" -> StatusPill("Refunded", IceBlueSurface, BrandBlue)
                                else -> StatusPill("Partial", SoftOrangeSurface, StatusOrange)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DepositSeparationNotice() {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = IceBlueSurface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = Icons.Filled.Info,
                contentDescription = null,
                tint = BrandBlue,
                modifier = Modifier
                    .padding(top = 1.dp)
                    .size(16.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.deposit_tracked_separately),
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
    }
}

@Composable
private fun DepositIconInfoRow(
    icon: ImageVector,
    label: String,
    value: String,
    valueColor: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = NavyPrimary.copy(alpha = 0.78f),
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
        }
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = valueColor,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun InlineAmountSegment(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Text(
            text = "$label ",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
            color = TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
            color = valueColor,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun VerticalHairline() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(16.dp)
            .background(DividerLight)
    )
}

@Composable
private fun MiniMetricColumn(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = TextPrimary,
    bold: Boolean = false
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            style = if (bold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodySmall,
            color = valueColor,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
