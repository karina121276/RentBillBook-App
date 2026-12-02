package com.thecorporatedeveloper.rentbillbook.feature.billing

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.CurrencyRupee
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.HourglassBottom
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.thecorporatedeveloper.rentbillbook.R
import com.thecorporatedeveloper.rentbillbook.core.common.DateUtils
import com.thecorporatedeveloper.rentbillbook.core.common.LocalAppLocale
import com.thecorporatedeveloper.rentbillbook.core.common.MoneyFormatter
import com.thecorporatedeveloper.rentbillbook.core.common.localizedAuditAction
import com.thecorporatedeveloper.rentbillbook.core.common.localizedLabel
import com.thecorporatedeveloper.rentbillbook.core.common.localizedPaymentDisplayStatus
import com.thecorporatedeveloper.rentbillbook.core.database.AuditLogEntity
import com.thecorporatedeveloper.rentbillbook.core.database.BillEntity
import com.thecorporatedeveloper.rentbillbook.core.database.BillLineItemEntity
import com.thecorporatedeveloper.rentbillbook.core.database.PaymentEntity
import com.thecorporatedeveloper.rentbillbook.core.database.ReceiptEntity
import com.thecorporatedeveloper.rentbillbook.core.designsystem.BillDetailsHeroArtwork
import com.thecorporatedeveloper.rentbillbook.core.designsystem.StatusPill
import com.thecorporatedeveloper.rentbillbook.domain.model.PaymentMethod
import com.thecorporatedeveloper.rentbillbook.feature.tenants.TenantDetailsFilters
import com.thecorporatedeveloper.rentbillbook.ui.theme.BorderSubtle
import com.thecorporatedeveloper.rentbillbook.ui.theme.BrandBlue
import com.thecorporatedeveloper.rentbillbook.ui.theme.DividerLight
import com.thecorporatedeveloper.rentbillbook.ui.theme.IceBlueSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.LightBlueCard
import com.thecorporatedeveloper.rentbillbook.ui.theme.NavyPrimary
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
import org.json.JSONObject

/**
 * Formats an electricity charge label from actual line items or bill calculation snapshot,
 * e.g. "Electricity (45 Units × ₹12)" when consumption and rate are known.
 */
internal fun formatBillElectricityLabel(
    bill: BillEntity,
    lineItems: List<BillLineItemEntity>
): String {
    val elecItem = lineItems.firstOrNull { it.itemType == "ELECTRICITY" }
    if (elecItem != null) {
        if (elecItem.quantity > 0L && elecItem.unitRatePaise > 0L) {
            return "Electricity (${elecItem.quantity} Units × ${MoneyFormatter.formatRupees(elecItem.unitRatePaise)})"
        }
        return elecItem.description
    }
    val snap = bill.calculationSnapshot
    if (!snap.isNullOrBlank()) {
        runCatching {
            val json = JSONObject(snap)
            val units = json.optLong("unitsConsumed", -1L)
            val rate = json.optLong("electricityRatePaise", -1L)
            if (units > 0L && rate > 0L) {
                return "Electricity ($units Units × ${MoneyFormatter.formatRupees(rate)})"
            }
        }
    }
    return "Electricity"
}

@Composable
internal fun localizedBillElectricityLabel(
    bill: BillEntity,
    lineItems: List<BillLineItemEntity>
): String {
    val elecItem = lineItems.firstOrNull { it.itemType == "ELECTRICITY" }
    if (elecItem != null) {
        if (elecItem.quantity > 0L && elecItem.unitRatePaise > 0L) {
            return stringResource(
                R.string.format_bill_electricity_calc,
                elecItem.quantity,
                MoneyFormatter.formatRupees(elecItem.unitRatePaise)
            )
        }
        if (elecItem.description.equals("Electricity", ignoreCase = true) ||
            elecItem.description.equals("Electricity Charges", ignoreCase = true)
        ) {
            return stringResource(R.string.label_bill_electricity)
        }
        return elecItem.description
    }
    val snap = bill.calculationSnapshot
    if (!snap.isNullOrBlank()) {
        val parsedPair = runCatching {
            val json = JSONObject(snap)
            val units = json.optLong("unitsConsumed", -1L)
            val rate = json.optLong("electricityRatePaise", -1L)
            if (units > 0L && rate > 0L) units to rate else null
        }.getOrNull()
        if (parsedPair != null) {
            return stringResource(
                R.string.format_bill_electricity_calc,
                parsedPair.first,
                MoneyFormatter.formatRupees(parsedPair.second)
            )
        }
    }
    return stringResource(R.string.label_bill_electricity)
}

/**
 * Extracts concise human-readable details from an AuditLogEntity JSON payload (without raw JSON noise).
 */
internal fun formatAuditLogDetail(
    log: AuditLogEntity,
    reasonFormatter: (String) -> String = { "Reason: $it" }
): String? {
    val newJson = log.newValues?.takeIf { it.isNotBlank() }?.let { runCatching { JSONObject(it) }.getOrNull() }
    val prevJson = log.previousValues?.takeIf { it.isNotBlank() }?.let { runCatching { JSONObject(it) }.getOrNull() }

    val parts = mutableListOf<String>()
    newJson?.optString("reason")?.takeIf { it.isNotBlank() }?.let {
        parts.add(reasonFormatter(it))
    }
    val prevTotal = prevJson?.optLong("totalPayablePaise", -1L) ?: -1L
    val newTotal = newJson?.optLong("totalPayablePaise", -1L) ?: -1L
    if (prevTotal >= 0L && newTotal >= 0L && prevTotal != newTotal) {
        parts.add("${MoneyFormatter.formatRupees(prevTotal)} → ${MoneyFormatter.formatRupees(newTotal)}")
    }
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" • ")
}

/**
 * Redesigned Bill Details hero header with Back button, title, valid action icons
 * (Edit & Delete strictly shown only when bill has no active payments; Share always available),
 * and centered Bill/Calculator/Coins illustration.
 */
@Composable
internal fun BillDetailsHeroHeader(
    hasActivePayments: Boolean,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onShare: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("bill_details_back_btn")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                    tint = NavyPrimary
                )
            }
            Text(
                text = stringResource(R.string.bill_details_title),
                style = MaterialTheme.typography.headlineSmall,
                color = NavyPrimary,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!hasActivePayments) {
                IconButton(
                    onClick = onEdit,
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("correct_bill_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = stringResource(R.string.cd_edit_unpaid_bill),
                        tint = NavyPrimary
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("delete_bill_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = stringResource(R.string.action_delete_bill),
                        tint = StatusRed
                    )
                }
            }
            IconButton(
                onClick = onShare,
                modifier = Modifier
                    .size(44.dp)
                    .testTag("share_bill_btn")
            ) {
                Icon(
                    imageVector = Icons.Filled.Share,
                    contentDescription = stringResource(R.string.cd_share_bill),
                    tint = NavyPrimary
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            BillDetailsHeroArtwork(
                modifier = Modifier
                    .width(210.dp)
                    .height(104.dp)
                    .testTag("bill_details_hero_artwork")
            )
        }
    }
}

/**
 * Elevated Bill Information Card showing Unit Name, Tenant Name, Payment Status Pill,
 * Billing Period, Bill Date, and Bill Number.
 */
@Composable
internal fun BillInformationCard(
    unitName: String,
    tenantName: String,
    bill: BillEntity,
    modifier: Modifier = Modifier
) {
    val appLocale = LocalAppLocale.current
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("bill_info_card"),
        shape = RoundedCornerShape(20.dp),
        color = SurfaceWhite,
        shadowElevation = 2.dp,
        border = BorderStroke(1.dp, BorderSubtle.copy(alpha = 0.7f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(IceBlueSurface),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.MeetingRoom,
                        contentDescription = null,
                        tint = BrandBlue,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = unitName,
                        style = MaterialTheme.typography.titleLarge,
                        color = NavyPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = tenantName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(8.dp))
                BillStatusBadgeWithIcon(bill.status)
            }

            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = DividerLight)
            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                BillMetaColumn(
                    icon = Icons.Filled.CalendarMonth,
                    label = stringResource(R.string.label_billing_period_plain),
                    value = DateUtils.formatStoredBillPeriodLabel(
                        bill.billingPeriodStart,
                        bill.billingPeriodEnd,
                        locale = appLocale
                    ),
                    modifier = Modifier.weight(1.25f)
                )
                BillMetaColumn(
                    icon = Icons.Filled.CalendarMonth,
                    label = stringResource(R.string.label_bill_date),
                    value = DateUtils.formatDisplayDate(bill.billDate, locale = appLocale),
                    modifier = Modifier.weight(0.95f)
                )
                BillMetaColumn(
                    icon = Icons.Filled.Description,
                    label = stringResource(R.string.label_bill_no),
                    value = bill.billNumber,
                    modifier = Modifier.weight(1.1f)
                )
            }
        }
    }
}

@Composable
private fun BillMetaColumn(
    icon: ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = BrandBlue,
                modifier = Modifier.size(14.dp)
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            color = NavyPrimary,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun BillStatusBadgeWithIcon(status: String) {
    val (label, bg, fg, icon) = when (status) {
        "PAID" -> Quad(
            stringResource(R.string.bill_status_payment_complete),
            SoftGreenSurface,
            StatusGreen,
            Icons.Filled.CheckCircle
        )
        "PARTIALLY_PAID" -> Quad(
            stringResource(R.string.status_partial),
            SoftOrangeSurface,
            StatusOrange,
            Icons.Filled.Schedule
        )
        else -> Quad(
            stringResource(R.string.bill_status_unpaid),
            SoftRedSurface,
            StatusRed,
            Icons.Filled.Cancel
        )
    }
    Surface(
        shape = RoundedCornerShape(50),
        color = bg,
        modifier = Modifier.testTag("bill_status_badge")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(15.dp)
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = fg,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

/**
 * Elevated Bill Summary Card clearly separating:
 * - Monthly Rent
 * - Electricity consumption & rate
 * - Previous Outstanding (when > 0)
 * - Highlighted green Total Amount
 * - Green Total Paid
 * - Red Remaining Amount
 */
@Composable
internal fun BillSummaryCard(
    bill: BillEntity,
    lineItems: List<BillLineItemEntity>,
    modifier: Modifier = Modifier
) {
    val electricityLabel = localizedBillElectricityLabel(bill, lineItems)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("bill_summary_card"),
        shape = RoundedCornerShape(20.dp),
        color = SurfaceWhite,
        shadowElevation = 2.dp,
        border = BorderStroke(1.dp, BorderSubtle.copy(alpha = 0.7f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Layers,
                    contentDescription = null,
                    tint = BrandBlue,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.label_bill_summary),
                    style = MaterialTheme.typography.titleMedium,
                    color = NavyPrimary,
                    fontWeight = FontWeight.Bold
                )
                if (bill.correctionVersion > 1) {
                    Spacer(Modifier.weight(1f))
                    StatusPill(
                        stringResource(R.string.label_bill_revision, bill.correctionVersion),
                        SoftOrangeSurface,
                        StatusOrange
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = DividerLight)
            Spacer(Modifier.height(8.dp))

            BillIconValueRow(
                icon = Icons.Filled.CurrencyRupee,
                iconTint = BrandBlue,
                label = stringResource(R.string.label_monthly_rent),
                value = MoneyFormatter.formatRupees(bill.rentAmountPaise),
                valueColor = NavyPrimary,
                boldValue = true
            )

            BillIconValueRow(
                icon = Icons.Filled.Bolt,
                iconTint = BrandBlue,
                label = electricityLabel,
                value = MoneyFormatter.formatRupees(bill.electricityAmountPaise),
                valueColor = NavyPrimary,
                boldValue = true
            )

            if (bill.previousOutstandingPaise > 0L) {
                BillIconValueRow(
                    icon = Icons.Filled.History,
                    iconTint = StatusOrange,
                    label = stringResource(R.string.label_previous_outstanding),
                    value = MoneyFormatter.formatRupees(bill.previousOutstandingPaise),
                    valueColor = StatusOrange,
                    boldValue = true
                )
            }

            // Show any additional non-standard adjustment line items if present
            lineItems
                .filter { it.itemType != "RENT" && it.itemType != "ELECTRICITY" && it.itemType != "PREVIOUS_OUTSTANDING" }
                .forEach { extra ->
                    BillIconValueRow(
                        icon = Icons.Filled.Description,
                        iconTint = BrandBlue,
                        label = extra.description,
                        value = MoneyFormatter.formatRupees(extra.amountPaise),
                        valueColor = NavyPrimary,
                        boldValue = true
                    )
                }

            Spacer(Modifier.height(10.dp))

            // Highlighted soft-green Total Amount row
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = SoftGreenSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("bill_total_amount")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.AccountBalanceWallet,
                        contentDescription = null,
                        tint = StatusGreen,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.label_total_amount),
                        style = MaterialTheme.typography.titleMedium,
                        color = NavyPrimary,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = MoneyFormatter.formatRupees(bill.totalPayablePaise),
                        style = MaterialTheme.typography.titleLarge,
                        color = StatusGreen,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            BillIconValueRow(
                icon = Icons.Filled.Payments,
                iconTint = StatusGreen,
                label = stringResource(R.string.label_total_paid),
                value = MoneyFormatter.formatRupees(bill.totalPaidPaise),
                valueColor = StatusGreen,
                boldValue = true,
                modifier = Modifier.testTag("bill_total_paid")
            )

            BillIconValueRow(
                icon = Icons.Filled.HourglassBottom,
                iconTint = if (bill.remainingAmountPaise > 0L) StatusRed else StatusGreen,
                label = stringResource(R.string.label_remaining_amount),
                value = MoneyFormatter.formatRupees(bill.remainingAmountPaise),
                valueColor = if (bill.remainingAmountPaise > 0L) StatusRed else StatusGreen,
                boldValue = true,
                modifier = Modifier.testTag("bill_remaining_amount")
            )
        }
    }
}

@Composable
private fun BillIconValueRow(
    icon: ImageVector,
    iconTint: Color,
    label: String,
    value: String,
    valueColor: Color,
    boldValue: Boolean = false,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = TextPrimary,
            modifier = Modifier.weight(1f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            color = valueColor,
            fontWeight = if (boldValue) FontWeight.Bold else FontWeight.Medium
        )
    }
}

/**
 * Elevated Payment Details Card supporting multiple partial payments, receipt/reference numbers,
 * honest sync/payment status badges, and clean empty state.
 */
@Composable
internal fun BillPaymentsSectionCard(
    payments: List<PaymentEntity>,
    receiptsByPaymentId: Map<String, ReceiptEntity>,
    onOpenPaymentDetails: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val appLocale = LocalAppLocale.current
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("bill_payments_card"),
        shape = RoundedCornerShape(20.dp),
        color = SurfaceWhite,
        shadowElevation = 2.dp,
        border = BorderStroke(1.dp, BorderSubtle.copy(alpha = 0.7f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.CreditCard,
                    contentDescription = null,
                    tint = BrandBlue,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.label_payment_details),
                    style = MaterialTheme.typography.titleMedium,
                    color = NavyPrimary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                if (payments.isNotEmpty()) {
                    StatusPill("${payments.size}", IceBlueSurface, BrandBlue)
                }
            }

            Spacer(Modifier.height(12.dp))

            if (payments.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = IceBlueSurface.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ReceiptLong,
                            contentDescription = null,
                            tint = TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.empty_bill_payments),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    payments.forEach { pay ->
                        val receiptNo = receiptsByPaymentId[pay.paymentId]?.receiptNumber
                            ?: pay.transactionReference?.takeIf { it.isNotBlank() }
                            ?: pay.paymentNumber
                        val canonicalStatus = TenantDetailsFilters.paymentDisplayStatus(pay)
                        val statusLabel = localizedPaymentDisplayStatus(pay)
                        val methodLabel = PaymentMethod.fromString(pay.paymentMethod).localizedLabel()
                        val isReversed = pay.paymentStatus == "REVERSED" || pay.paymentStatus == "REJECTED"
                        val isConfirmed = canonicalStatus == "Confirmed"
                        val statusBg = when {
                            isReversed -> SoftRedSurface
                            isConfirmed -> SoftGreenSurface
                            else -> SoftOrangeSurface
                        }
                        val statusFg = when {
                            isReversed -> StatusRed
                            isConfirmed -> StatusGreen
                            else -> StatusOrange
                        }

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onOpenPaymentDetails(pay.paymentId) }
                                .testTag("bill_payment_row_${pay.paymentId}"),
                            shape = RoundedCornerShape(14.dp),
                            color = LightBlueCard.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, BorderSubtle.copy(alpha = 0.7f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = when {
                                        isReversed -> Icons.Filled.Cancel
                                        isConfirmed -> Icons.Filled.CheckCircle
                                        else -> Icons.Filled.Schedule
                                    },
                                    contentDescription = null,
                                    tint = statusFg,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = MoneyFormatter.formatRupees(pay.amountPaise),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (isReversed) StatusRed else StatusGreen,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${DateUtils.formatDisplayDate(pay.paymentDate, locale = appLocale)} • $methodLabel",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = stringResource(R.string.format_payment_ref, receiptNo),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(Modifier.width(6.dp))
                                StatusPill(statusLabel, statusBg, statusFg)
                                Spacer(Modifier.width(2.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = stringResource(R.string.cd_open_payment_details),
                                    tint = TextMuted,
                                    modifier = Modifier.size(18.dp)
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
 * Audit History section rendering real AuditLogEntity records with action type, timestamp,
 * and concise human-readable change details.
 */
@Composable
internal fun BillAuditHistoryCard(
    audits: List<AuditLogEntity>,
    modifier: Modifier = Modifier
) {
    val appLocale = LocalAppLocale.current
    val reasonTemplate = stringResource(R.string.format_audit_reason, "%s")
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("bill_audit_history_card")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.History,
                contentDescription = null,
                tint = NavyPrimary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.label_audit_history),
                style = MaterialTheme.typography.titleSmall,
                color = NavyPrimary,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.height(6.dp))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = SurfaceWhite,
            shadowElevation = 1.dp,
            border = BorderStroke(1.dp, BorderSubtle.copy(alpha = 0.7f))
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                audits.forEachIndexed { idx, log ->
                    val detail = formatAuditLogDetail(log) { reason ->
                        reasonTemplate.replace("%s", reason)
                    }
                    val actionLabel = localizedAuditAction(log.actionType)
                    Column {
                        Text(
                            text = "$actionLabel  •  ${DateUtils.formatEpochToDisplay(log.createdAt, locale = appLocale)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = NavyPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (!detail.isNullOrBlank()) {
                            Text(
                                text = detail,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                    }
                    if (idx < audits.lastIndex) {
                        HorizontalDivider(color = DividerLight)
                    }
                }
            }
        }
    }
}
