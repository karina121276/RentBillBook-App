package com.thecorporatedeveloper.rentbillbook.core.designsystem

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.thecorporatedeveloper.rentbillbook.R
import com.thecorporatedeveloper.rentbillbook.core.common.TenantCommunicationHelper
import com.thecorporatedeveloper.rentbillbook.core.common.WhatsAppPdfShareResult
import com.thecorporatedeveloper.rentbillbook.domain.model.EntityDeleteImpact
import com.thecorporatedeveloper.rentbillbook.ui.theme.BrandBlue
import com.thecorporatedeveloper.rentbillbook.ui.theme.NavyPrimary
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusOrange
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusRed
import com.thecorporatedeveloper.rentbillbook.ui.theme.TextPrimary
import com.thecorporatedeveloper.rentbillbook.ui.theme.TextSecondary
import java.io.File

data class WhatsAppFallbackPayload(
    val result: WhatsAppPdfShareResult,
    val pdfFile: File,
    val message: String,
    val tenantId: String?,
    val rawMobile: String?,
    val shareTitle: String
)

/**
 * Explicit user-chosen fallback dialog shown only when direct WhatsApp PDF sharing cannot
 * launch directly into the tenant's chat (missing/invalid phone number or WhatsApp unavailable).
 * Never silently sends financial documents to an unintended recipient.
 */
@Composable
fun WhatsAppShareFallbackDialog(
    payload: WhatsAppFallbackPayload,
    context: Context,
    onEditTenant: ((String) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val result = payload.result
    val title = when (result) {
        is WhatsAppPdfShareResult.InvalidPhoneNumber -> stringResource(R.string.wa_invalid_mobile_title)
        is WhatsAppPdfShareResult.WhatsAppNotInstalled -> stringResource(R.string.wa_not_installed_title)
        else -> stringResource(R.string.wa_fallback_title)
    }
    val body = when (result) {
        is WhatsAppPdfShareResult.InvalidPhoneNumber -> stringResource(R.string.wa_invalid_mobile_message)
        is WhatsAppPdfShareResult.WhatsAppNotInstalled -> stringResource(R.string.wa_not_installed_message, result.displayPhone)
        is WhatsAppPdfShareResult.LaunchFailed -> stringResource(R.string.wa_launch_failed_message, result.displayPhone)
        is WhatsAppPdfShareResult.LaunchedDirect -> ""
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("whatsapp_fallback_dialog"),
        title = {
            Text(text = title, fontWeight = FontWeight.Bold, color = NavyPrimary)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(text = body, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                if (result is WhatsAppPdfShareResult.InvalidPhoneNumber && !payload.tenantId.isNullOrBlank() && onEditTenant != null) {
                    Button(
                        onClick = {
                            onDismiss()
                            onEditTenant(payload.tenantId)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = BrandBlue),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("wa_fallback_edit_tenant_btn")
                    ) {
                        Text(stringResource(R.string.wa_action_update_mobile))
                    }
                }
                if (result !is WhatsAppPdfShareResult.InvalidPhoneNumber) {
                    Button(
                        onClick = {
                            TenantCommunicationHelper.openWhatsAppChatWithMessage(
                                context = context,
                                rawMobileNumber = payload.rawMobile,
                                message = payload.message
                            )
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = BrandBlue),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("wa_fallback_open_chat_btn")
                    ) {
                        Text(stringResource(R.string.wa_action_open_chat_message))
                    }
                }
                OutlinedButton(
                    onClick = {
                        TenantCommunicationHelper.sharePdfViaChooser(
                            context = context,
                            pdfFile = payload.pdfFile,
                            title = payload.shareTitle,
                            message = payload.message
                        )
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("wa_fallback_share_other_btn")
                ) {
                    Text(stringResource(R.string.wa_action_share_other_apps))
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("wa_fallback_cancel_btn")
            ) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

/**
 * Reusable cascade-delete confirmation dialog for Property, Room/Unit, Tenant, Bill, Payment, and Reading.
 * Displays exact counts of linked records to be removed and warns that the action cannot be undone.
 */
@Composable
fun EntityDeleteArchiveDialog(
    entityLabel: String,
    impact: EntityDeleteImpact,
    isProcessing: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val title = stringResource(R.string.delete_confirm_title, entityLabel)

    AlertDialog(
        onDismissRequest = { if (!isProcessing) onDismiss() },
        modifier = Modifier.testTag("entity_delete_archive_dialog"),
        title = {
            Text(
                text = title,
                fontWeight = FontWeight.Bold,
                color = StatusRed
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (impact.totalLinkedRecords > 0) {
                        stringResource(R.string.delete_cascade_confirm_message, impact.entityName)
                    } else {
                        stringResource(R.string.delete_permanent_message, impact.entityName)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary
                )
                if (impact.unitCount > 0 || impact.tenancyCount > 0 || impact.billCount > 0 || impact.paymentCount > 0 || impact.readingCount > 0 || impact.depositCount > 0) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = stringResource(
                            R.string.delete_impact_summary,
                            impact.unitCount,
                            impact.tenancyCount,
                            impact.billCount,
                            impact.paymentCount,
                            impact.readingCount
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                if (impact.depositCount > 0 || impact.documentCount > 0) {
                    Text(
                        text = stringResource(
                            R.string.delete_impact_extra_summary,
                            impact.depositCount,
                            impact.documentCount
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                Text(
                    text = stringResource(R.string.delete_cannot_be_undone_warning),
                    style = MaterialTheme.typography.labelMedium,
                    color = StatusRed,
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = !isProcessing,
                colors = ButtonDefaults.buttonColors(containerColor = StatusRed),
                modifier = Modifier.testTag("entity_delete_confirm_btn")
            ) {
                Text(text = stringResource(R.string.action_delete_permanently))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isProcessing,
                modifier = Modifier.testTag("entity_delete_cancel_btn")
            ) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}
