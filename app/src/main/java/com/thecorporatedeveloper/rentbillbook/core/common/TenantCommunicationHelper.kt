package com.thecorporatedeveloper.rentbillbook.core.common

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri

sealed class WhatsAppLaunchResult {
    data object InvalidNumber : WhatsAppLaunchResult()
    data class WhatsAppUnavailable(val dialNumber: String) : WhatsAppLaunchResult()
    data class Ready(val intent: Intent, val internationalDigits: String) : WhatsAppLaunchResult()
}

/**
 * Utility helpers for tenant phone validation, dialer/SMS/WhatsApp intents, and clipboard copy.
 * Uses implicit Android intents that require zero dangerous or sensitive runtime permissions.
 */
object TenantCommunicationHelper {

    private val WHATSAPP_PACKAGES = listOf("com.whatsapp", "com.whatsapp.w4b")

    fun extractDigits(raw: String?): String =
        raw.orEmpty().filter { it.isDigit() }

    fun isValidPhoneNumber(raw: String?): Boolean {
        val digits = extractDigits(raw)
        if (digits.length !in 7..15) return false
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
     * Formats a tenant phone number into E.164 digits (without leading `+`) for `https://wa.me/<digits>`.
     * Defaults 10-digit local numbers and 11-digit `0`-prefixed numbers to India country code (`91`).
     */
    fun formatForWhatsAppInternational(
        raw: String?,
        defaultCountryCode: String = "91"
    ): String? {
        if (!isValidPhoneNumber(raw)) return null
        val trimmed = raw.orEmpty().trim()
        val digits = extractDigits(trimmed)
        return when {
            trimmed.startsWith("+") -> digits
            digits.startsWith("00") && digits.length > 9 -> digits.drop(2)
            digits.length == 10 -> "$defaultCountryCode$digits"
            digits.length == 11 && digits.startsWith("0") -> "$defaultCountryCode${digits.drop(1)}"
            else -> digits
        }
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

    fun copyMobileToClipboard(context: Context, raw: String?): Boolean {
        val value = raw?.trim().orEmpty()
        if (value.isBlank()) return false
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return false
        clipboard.setPrimaryClip(ClipData.newPlainText("Tenant Mobile Number", value))
        return true
    }
}
