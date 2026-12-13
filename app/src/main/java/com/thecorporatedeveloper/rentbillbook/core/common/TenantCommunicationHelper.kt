package com.thecorporatedeveloper.rentbillbook.core.common

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

sealed class WhatsAppLaunchResult {
    data object InvalidNumber : WhatsAppLaunchResult()
    data class WhatsAppUnavailable(val dialNumber: String) : WhatsAppLaunchResult()
    data class Ready(val intent: Intent, val internationalDigits: String) : WhatsAppLaunchResult()
}

sealed class WhatsAppPdfShareResult {
    data class LaunchedDirect(
        val packageName: String,
        val internationalDigits: String,
        val displayPhone: String
    ) : WhatsAppPdfShareResult()

    data class InvalidPhoneNumber(val rawNumber: String?) : WhatsAppPdfShareResult()

    data class WhatsAppNotInstalled(
        val internationalDigits: String,
        val displayPhone: String
    ) : WhatsAppPdfShareResult()

    data class LaunchFailed(
        val internationalDigits: String,
        val displayPhone: String,
        val reason: String
    ) : WhatsAppPdfShareResult()
}

/**
 * Utility helpers for tenant phone validation, dialer/SMS/WhatsApp intents, direct WhatsApp PDF sharing,
 * and clipboard copy. Uses implicit Android intents that require zero dangerous or sensitive runtime permissions.
 */
object TenantCommunicationHelper {

    private val WHATSAPP_PACKAGES = listOf("com.whatsapp", "com.whatsapp.w4b")

    fun extractDigits(raw: String?): String =
        raw.orEmpty().filter { it.isDigit() }

    fun isValidPhoneNumber(raw: String?): Boolean {
        val digits = extractDigits(raw)
        if (digits.length !in 10..15) return false
        return digits.any { it != '0' }
    }

    /**
     * Normalizes a tenant phone number for `tel:` / `smsto:` intents,
     * preserving a leading `+` if originally present.
     */
    fun formatForDial(raw: String?): String? {
        if (!isValidPhoneNumber(raw)) return null
        val trimmed = raw.orEmpty().trim()
        val digits = extractDigits(trimmed)
        return if (trimmed.startsWith("+")) "+$digits" else digits
    }

    /**
     * Formats a tenant phone number into E.164 digits (without leading `+`) for `https://wa.me/<digits>`
     * and WhatsApp JIDs (`<digits>@s.whatsapp.net`).
     * Defaults 10-digit local Indian numbers and 11-digit `0`-prefixed numbers to India country code (`91`).
     */
    fun formatForWhatsAppInternational(
        raw: String?,
        defaultCountryCode: String = "91"
    ): String? {
        if (!isValidPhoneNumber(raw)) return null
        val trimmed = raw.orEmpty().trim()
        val digits = extractDigits(trimmed)
        val normalized = when {
            trimmed.startsWith("+") -> digits
            digits.startsWith("00") && digits.length > 10 -> digits.drop(2)
            digits.length == 10 -> "$defaultCountryCode$digits"
            digits.length == 11 && digits.startsWith("0") -> "$defaultCountryCode${digits.drop(1)}"
            else -> digits
        }
        return if (normalized.length in 10..15 && normalized.any { it != '0' }) normalized else null
    }

    fun formatDisplayPhone(
        raw: String?,
        defaultCountryCode: String = "91"
    ): String? {
        val international = formatForWhatsAppInternational(raw, defaultCountryCode) ?: return null
        return if (international.startsWith("91") && international.length == 12) {
            "+91 ${international.drop(2)}"
        } else {
            "+$international"
        }
    }

    fun buildBillShareMessage(
        billNumber: String,
        unitName: String,
        propertyName: String?,
        tenantName: String?,
        periodLabel: String,
        totalPayableText: String,
        remainingText: String
    ): String = buildString {
        if (!tenantName.isNullOrBlank()) {
            append("Hello ").append(tenantName.trim()).append(",\n\n")
        }
        append("Rent Bill: ").append(billNumber).append("\n")
        append("Room / Unit: ").append(unitName)
        if (!propertyName.isNullOrBlank()) {
            append(" (").append(propertyName.trim()).append(")")
        }
        append("\n")
        append("Billing Period: ").append(periodLabel).append("\n")
        append("Total Payable: ").append(totalPayableText).append("\n")
        append("Remaining Balance: ").append(remainingText).append("\n\n")
        append("Please find the rent bill PDF attached.\n— Sent via RentBillBook")
    }

    fun buildReceiptShareMessage(
        receiptNumber: String,
        unitName: String,
        propertyName: String?,
        tenantName: String?,
        amountText: String,
        paymentDateText: String,
        paymentMethod: String,
        periodLabel: String? = null
    ): String = buildString {
        if (!tenantName.isNullOrBlank()) {
            append("Hello ").append(tenantName.trim()).append(",\n\n")
        }
        append("Payment Receipt: ").append(receiptNumber).append("\n")
        append("Room / Unit: ").append(unitName)
        if (!propertyName.isNullOrBlank()) {
            append(" (").append(propertyName.trim()).append(")")
        }
        append("\n")
        if (!periodLabel.isNullOrBlank()) {
            append("Billing Period: ").append(periodLabel.trim()).append("\n")
        }
        append("Amount Received: ").append(amountText).append("\n")
        append("Payment Date: ").append(paymentDateText).append("\n")
        append("Mode: ").append(paymentMethod).append("\n\n")
        append("Thank you for your payment. Receipt PDF is attached.\n— Sent via RentBillBook")
    }

    fun buildDialIntent(raw: String?): Intent? {
        val formatted = formatForDial(raw) ?: return null
        return Intent(Intent.ACTION_DIAL, Uri.parse("tel:$formatted")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun buildSmsIntent(raw: String?): Intent? {
        val formatted = formatForDial(raw) ?: return null
        return Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$formatted")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun resolveWhatsAppPackage(context: Context): String? {
        val pm = context.packageManager
        for (pkg in WHATSAPP_PACKAGES) {
            val probe = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/910000000000")).apply {
                setPackage(pkg)
            }
            if (pm.resolveActivity(probe, PackageManager.MATCH_DEFAULT_ONLY) != null ||
                pm.resolveActivity(probe, 0) != null
            ) {
                return pkg
            }
        }
        return null
    }

    fun buildWhatsAppIntent(
        context: Context,
        raw: String?,
        defaultCountryCode: String = "91"
    ): WhatsAppLaunchResult {
        val international = formatForWhatsAppInternational(raw, defaultCountryCode)
            ?: return WhatsAppLaunchResult.InvalidNumber
        val dial = formatForDial(raw) ?: return WhatsAppLaunchResult.InvalidNumber
        val pkg = resolveWhatsAppPackage(context)
            ?: return WhatsAppLaunchResult.WhatsAppUnavailable(dial)
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$international")).apply {
            setPackage(pkg)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return WhatsAppLaunchResult.Ready(intent = intent, internationalDigits = international)
    }

    /**
     * Shares a generated Bill/Receipt PDF directly to the selected tenant's WhatsApp conversation
     * using India `+91` international normalization and WhatsApp's recipient JID extra.
     * Never silently falls back to an unrelated recipient or generic chooser — returns a typed
     * result so the UI can present explicit user-chosen fallback options.
     */
    fun sharePdfToTenantWhatsApp(
        context: Context,
        pdfFile: File,
        rawMobileNumber: String?,
        message: String,
        defaultCountryCode: String = "91"
    ): WhatsAppPdfShareResult {
        val international = formatForWhatsAppInternational(rawMobileNumber, defaultCountryCode)
            ?: return WhatsAppPdfShareResult.InvalidPhoneNumber(rawMobileNumber)
        val displayPhone = formatDisplayPhone(rawMobileNumber, defaultCountryCode) ?: "+$international"
        val pkg = resolveWhatsAppPackage(context)
            ?: return WhatsAppPdfShareResult.WhatsAppNotInstalled(
                internationalDigits = international,
                displayPhone = displayPhone
            )
        return try {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                pdfFile
            )
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                setPackage(pkg)
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, message)
                putExtra("jid", "$international@s.whatsapp.net")
                clipData = ClipData.newRawUri(pdfFile.name, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(sendIntent)
            WhatsAppPdfShareResult.LaunchedDirect(
                packageName = pkg,
                internationalDigits = international,
                displayPhone = displayPhone
            )
        } catch (e: Exception) {
            WhatsAppPdfShareResult.LaunchFailed(
                internationalDigits = international,
                displayPhone = displayPhone,
                reason = e.message ?: "Unable to open WhatsApp with attachment."
            )
        }
    }

    /**
     * Explicit fallback: opens the exact tenant's WhatsApp chat (`wa.me`) prefilled with the bill/receipt summary text.
     */
    fun openWhatsAppChatWithMessage(
        context: Context,
        rawMobileNumber: String?,
        message: String,
        defaultCountryCode: String = "91"
    ): Boolean {
        val international = formatForWhatsAppInternational(rawMobileNumber, defaultCountryCode) ?: return false
        val url = "https://wa.me/$international?text=${Uri.encode(message)}"
        val pkg = resolveWhatsAppPackage(context)
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            if (pkg != null) setPackage(pkg)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    /**
     * Explicit fallback: shares the PDF and summary message through the standard Android share sheet.
     */
    fun sharePdfViaChooser(
        context: Context,
        pdfFile: File,
        title: String,
        message: String? = null
    ): Boolean {
        return runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                pdfFile
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, title)
                if (!message.isNullOrBlank()) {
                    putExtra(Intent.EXTRA_TEXT, message)
                }
                clipData = ClipData.newRawUri(pdfFile.name, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, title).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

    fun copyMobileToClipboard(context: Context, raw: String?): Boolean {
        val value = raw?.trim().orEmpty()
        if (value.isBlank()) return false
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return false
        clipboard.setPrimaryClip(ClipData.newPlainText("Tenant Mobile Number", value))
        return true
    }
}
