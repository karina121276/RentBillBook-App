package com.thecorporatedeveloper.rentbillbook.ads

import android.util.Log
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.inmobi.ads.AdMetaInfo
import com.inmobi.ads.InMobiAdRequestStatus
import com.inmobi.ads.InMobiBanner
import com.inmobi.ads.listeners.BannerAdEventListener
import com.thecorporatedeveloper.rentbillbook.core.firebase.findActivity
import com.thecorporatedeveloper.rentbillbook.ui.theme.RbbTheme
import kotlin.math.roundToInt

private enum class BannerLoadState {
    WAITING_OR_LOADING,
    LOADED,
    COLLAPSED
}

/**
 * Lifecycle-aware InMobi 320x50 Banner composable using the official InMobi Kotlin SDK 11.5.1.
 *
 * - Waits until InMobiSdk is initialized and network is available before requesting an ad.
 * - Sets explicit 320x50 banner dimensions BEFORE calling load() so InMobiBanner#hasValidSize()
 *   never rejects the request while collapsed.
 * - Attaches AndroidView ONLY once on LOADED (zero dual-branch detach/reattach cycles).
 * - Distinguishes NO_FILL vs error codes and emits structured diagnostic events.
 * - Automatically pauses/resumes with lifecycle and destroys on disposal.
 */
@Composable
fun InMobiBannerAd(
    placementId: Long,
    modifier: Modifier = Modifier,
    screenTag: String = "banner"
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val initState by InMobiManager.initState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val density = LocalDensity.current

    val isOnline = remember(context, initState) { InMobiManager.isNetworkAvailable(context) }

    if (activity == null || initState != InMobiManager.InitState.INITIALIZED || !isOnline) {
        return
    }

    var loadState by remember(activity, placementId) {
        mutableStateOf(BannerLoadState.WAITING_OR_LOADING)
    }

    val bannerWidthPx = with(density) { InMobiAdConfig.BANNER_WIDTH_DP.dp.toPx().roundToInt() }
    val bannerHeightPx = with(density) { InMobiAdConfig.BANNER_HEIGHT_DP.dp.toPx().roundToInt() }

    val bannerAd = remember(activity, placementId, bannerWidthPx, bannerHeightPx) {
        runCatching {
            InMobiBanner(activity, placementId).apply {
                // Set explicit DP size for InMobiBanner#hasValidSize() before load() AND pixel LayoutParams
                @Suppress("DEPRECATION")
                setBannerSize(InMobiAdConfig.BANNER_WIDTH_DP, InMobiAdConfig.BANNER_HEIGHT_DP)
                layoutParams = FrameLayout.LayoutParams(bannerWidthPx, bannerHeightPx, Gravity.CENTER)
                setEnableAutoRefresh(true)
                setRefreshInterval(InMobiAdConfig.BANNER_REFRESH_INTERVAL_SEC)
                setListener(object : BannerAdEventListener() {
                    override fun onAdLoadSucceeded(ad: InMobiBanner, info: AdMetaInfo) {
                        super.onAdLoadSucceeded(ad, info)
                        loadState = BannerLoadState.LOADED
                        AdPlacementTracker.recordInMobiOutcome(
                            format = AdFormatType.BANNER,
                            placementId = placementId,
                            screenTag = screenTag,
                            succeeded = true,
                            detail = "Loaded (${info.creativeID})"
                        )
                    }

                    override fun onAdLoadFailed(ad: InMobiBanner, status: InMobiAdRequestStatus) {
                        super.onAdLoadFailed(ad, status)
                        loadState = BannerLoadState.COLLAPSED
                        val isNoFill = status.statusCode == InMobiAdRequestStatus.StatusCode.NO_FILL
                        AdPlacementTracker.recordInMobiOutcome(
                            format = AdFormatType.BANNER,
                            placementId = placementId,
                            screenTag = screenTag,
                            succeeded = false,
                            isNoFill = isNoFill,
                            errorCode = status.statusCode.name,
                            detail = "${status.statusCode}: ${status.message}"
                        )
                    }

                    override fun onAdFetchFailed(ad: InMobiBanner, status: InMobiAdRequestStatus) {
                        super.onAdFetchFailed(ad, status)
                        loadState = BannerLoadState.COLLAPSED
                        val isNoFill = status.statusCode == InMobiAdRequestStatus.StatusCode.NO_FILL
                        AdPlacementTracker.recordInMobiOutcome(
                            format = AdFormatType.BANNER,
                            placementId = placementId,
                            screenTag = screenTag,
                            succeeded = false,
                            isNoFill = isNoFill,
                            errorCode = status.statusCode.name,
                            detail = "Fetch failed: ${status.statusCode} ${status.message}"
                        )
                    }

                    override fun onAdClicked(ad: InMobiBanner, params: MutableMap<Any, Any>?) {
                        super.onAdClicked(ad, params)
                        Log.i("InMobiBannerAd", "Banner clicked placement=$placementId screen=$screenTag")
                    }

                    override fun onAdDisplayed(ad: InMobiBanner) {
                        super.onAdDisplayed(ad)
                    }

                    override fun onAdDismissed(ad: InMobiBanner) {
                        super.onAdDismissed(ad)
                    }

                    override fun onUserLeftApplication(ad: InMobiBanner) {
                        super.onUserLeftApplication(ad)
                    }
                })
            }
        }.onFailure { t ->
            Log.w("InMobiBannerAd", "Unable to create InMobiBanner: ${t.message}")
            AdPlacementTracker.recordInMobiOutcome(
                format = AdFormatType.BANNER,
                placementId = placementId,
                screenTag = screenTag,
                succeeded = false,
                errorCode = t.javaClass.simpleName,
                detail = t.message ?: "Banner creation error"
            )
        }.getOrNull()
    }

    if (bannerAd == null) {
        return
    }

    // Lifecycle & cleanup discipline (UI thread)
    DisposableEffect(lifecycleOwner, bannerAd) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> runCatching { bannerAd.resume() }
                Lifecycle.Event.ON_PAUSE -> runCatching { bannerAd.pause() }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        AdPlacementTracker.recordInMobiRequestStarted(
            format = AdFormatType.BANNER,
            placementId = placementId,
            screenTag = screenTag
        )
        runCatching { bannerAd.load() }.onFailure { t ->
            loadState = BannerLoadState.COLLAPSED
            AdPlacementTracker.recordInMobiOutcome(
                format = AdFormatType.BANNER,
                placementId = placementId,
                screenTag = screenTag,
                succeeded = false,
                errorCode = t.javaClass.simpleName,
                detail = t.message ?: "Banner load error"
            )
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            (bannerAd.parent as? ViewGroup)?.removeView(bannerAd)
            runCatching { bannerAd.destroy() }
        }
    }

    if (loadState != BannerLoadState.LOADED) {
        return
    }

    val colors = RbbTheme.colors
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("inmobi_banner_${screenTag}"),
        shape = RoundedCornerShape(14.dp),
        color = colors.surfaceWhite,
        border = BorderStroke(1.dp, colors.borderSubtle),
        shadowElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Sponsored",
                style = MaterialTheme.typography.labelSmall,
                color = colors.textMuted,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.height(4.dp))
            AndroidView(
                factory = { ctx ->
                    (bannerAd.parent as? ViewGroup)?.removeView(bannerAd)
                    FrameLayout(ctx).apply {
                        addView(
                            bannerAd,
                            FrameLayout.LayoutParams(bannerWidthPx, bannerHeightPx, Gravity.CENTER)
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(InMobiAdConfig.BANNER_HEIGHT_DP.dp)
            )
        }
    }
}
