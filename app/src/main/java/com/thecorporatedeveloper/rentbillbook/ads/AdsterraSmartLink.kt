package com.thecorporatedeveloper.rentbillbook.ads

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsIntent
import com.thecorporatedeveloper.rentbillbook.core.firebase.findActivity

/**
 * Handles intentional user-initiated opening of the configured Adsterra SmartLink.
 * Uses Chrome Custom Tabs first and falls back safely to an external Android browser.
 * Never appends tracking parameters or PII, and never opens automatically.
 */
object AdsterraSmartLink {
    private const val TAG = "AdsterraSmartLink"

    /**
     * Resolves the exact SmartLink URI without altering or appending custom parameters.
     */
    fun resolveUri(): Uri = Uri.parse(AdsterraConfig.SMARTLINK_URL)

    fun open(
        context: Context,
        placementId: String,
        onNoBrowserAvailable: (() -> Unit)? = null
    ): AdLaunchResult {
        val uri = runCatching { resolveUri() }.getOrNull()
        if (uri == null || uri.scheme.isNullOrBlank()) {
            AdPlacementTracker.recordAdsterraClick(placementId, AdLaunchResult.INVALID_CONFIGURATION)
            return AdLaunchResult.INVALID_CONFIGURATION
        }

        val activity = context.findActivity()
        val launchContext: Context = activity ?: context.applicationContext

        // 1. Prefer Chrome Custom Tabs so users stay cleanly anchored to RentBillBook
        val customTabLaunched = tryLaunchCustomTab(launchContext, uri, isNonActivity = activity == null)
        if (customTabLaunched) {
            AdPlacementTracker.recordAdsterraClick(placementId, AdLaunchResult.LAUNCHED_CUSTOM_TAB)
            return AdLaunchResult.LAUNCHED_CUSTOM_TAB
        }

        // 2. Fallback to standard external Android browser
        val browserIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
            if (launchContext !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        if (browserIntent.resolveActivity(launchContext.packageManager) == null) {
            Log.w(TAG, "No browser app installed to open Sponsored Offers link")
            AdPlacementTracker.recordAdsterraClick(placementId, AdLaunchResult.NO_BROWSER_APP)
            onNoBrowserAvailable?.invoke()
            return AdLaunchResult.NO_BROWSER_APP
        }
        return try {
            launchContext.startActivity(browserIntent)
            AdPlacementTracker.recordAdsterraClick(placementId, AdLaunchResult.LAUNCHED_EXTERNAL_BROWSER)
            AdLaunchResult.LAUNCHED_EXTERNAL_BROWSER
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "No browser app installed to open Sponsored Offers link", e)
            AdPlacementTracker.recordAdsterraClick(placementId, AdLaunchResult.NO_BROWSER_APP)
            onNoBrowserAvailable?.invoke()
            AdLaunchResult.NO_BROWSER_APP
        } catch (e: Exception) {
            Log.w(TAG, "Failed opening Sponsored Offers link", e)
            AdPlacementTracker.recordAdsterraClick(placementId, AdLaunchResult.LAUNCH_FAILED)
            onNoBrowserAvailable?.invoke()
            AdLaunchResult.LAUNCH_FAILED
        }
    }

    private fun tryLaunchCustomTab(
        context: Context,
        uri: Uri,
        isNonActivity: Boolean
    ): Boolean {
        return try {
            val probeIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
            }
            if (probeIntent.resolveActivity(context.packageManager) == null) {
                return false
            }
            val colors = CustomTabColorSchemeParams.Builder()
                .setToolbarColor(0xFF142F6E.toInt())
                .build()
            val customTabsIntent = CustomTabsIntent.Builder()
                .setDefaultColorSchemeParams(colors)
                .setShowTitle(true)
                .setUrlBarHidingEnabled(true)
                .build()
            if (isNonActivity) {
                customTabsIntent.intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            customTabsIntent.launchUrl(context, uri)
            true
        } catch (_: Throwable) {
            false
        }
    }
}
