package com.thecorporatedeveloper.rentbillbook.ads

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.imageLoader
import coil.request.ImageRequest
import com.inmobi.ads.AdMetaInfo
import com.inmobi.ads.InMobiAdRequestStatus
import com.inmobi.ads.InMobiNative
import com.inmobi.ads.listeners.NativeAdEventListener
import com.inmobi.media.ads.nativeAd.InMobiNativeViewData
import com.thecorporatedeveloper.rentbillbook.core.firebase.findActivity
import com.thecorporatedeveloper.rentbillbook.ui.theme.RbbTheme
import com.thecorporatedeveloper.rentbillbook.ui.theme.RbbThemeColors
import com.thecorporatedeveloper.rentbillbook.ui.theme.ThemeColorMath
import kotlin.math.roundToInt

private sealed class NativeAdUiState {
    data object Loading : NativeAdUiState()
    data class Loaded(val ad: InMobiNative) : NativeAdUiState()
    data object Collapsed : NativeAdUiState()
}

/**
 * Lifecycle-aware InMobi Native Ad composable using InMobi Kotlin SDK 11.5.1.
 *
 * - Waits until InMobiSdk is initialized and online before instantiating or loading InMobiNative.
 * - Keeps a strong reference to InMobiNative on the UI thread across recompositions.
 * - Registers individual native assets via [InMobiNative.registerViewForTracking] & [InMobiNativeViewData.Builder].
 * - Displays ONLY actual assets returned by InMobi (never fabricates advertiser names/copy/URLs).
 * - Distinguishes NO_FILL vs error codes, emits diagnostic events, and cleans up via unTrackViews() + destroy().
 */
@Composable
fun InMobiNativeAd(
    placementId: Long,
    modifier: Modifier = Modifier,
    screenTag: String = "native"
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val initState by InMobiManager.initState.collectAsStateWithLifecycle()
    val isOnline = remember(context, initState) { InMobiManager.isNetworkAvailable(context) }

    if (activity == null || initState != InMobiManager.InitState.INITIALIZED || !isOnline) {
        return
    }

    var uiState by remember(activity, placementId) {
        mutableStateOf<NativeAdUiState>(NativeAdUiState.Loading)
    }

    // Retain strong reference so InMobiNative cannot be GC'd before callbacks complete
    val strongNativeRef = remember(activity, placementId) { arrayOfNulls<InMobiNative>(1) }

    DisposableEffect(activity, placementId) {
        var disposed = false
        val listener = object : NativeAdEventListener() {
            override fun onAdLoadSucceeded(ad: InMobiNative, info: AdMetaInfo) {
                super.onAdLoadSucceeded(ad, info)
                if (disposed) return
                val title = runCatching { ad.getAdTitle() }.getOrNull()?.trim().orEmpty()
                val description = runCatching { ad.getAdDescription() }.getOrNull()?.trim().orEmpty()
                val cta = runCatching { ad.getCtaText() }.getOrNull()?.trim().orEmpty()
                val advertiser = runCatching { ad.getAdvertiserName() }.getOrNull()?.trim().orEmpty()
                val hasAssets = title.isNotEmpty() || description.isNotEmpty() || advertiser.isNotEmpty() || cta.isNotEmpty()
                if (!hasAssets) {
                    uiState = NativeAdUiState.Collapsed
                    AdPlacementTracker.recordInMobiOutcome(
                        format = AdFormatType.NATIVE,
                        placementId = placementId,
                        screenTag = screenTag,
                        succeeded = false,
                        errorCode = "EMPTY_PAYLOAD",
                        detail = "Empty native ad payload"
                    )
                } else {
                    uiState = NativeAdUiState.Loaded(ad)
                    AdPlacementTracker.recordInMobiOutcome(
                        format = AdFormatType.NATIVE,
                        placementId = placementId,
                        screenTag = screenTag,
                        succeeded = true,
                        detail = "Loaded (${info.creativeID})"
                    )
                }
            }

            override fun onAdLoadFailed(ad: InMobiNative, status: InMobiAdRequestStatus) {
                super.onAdLoadFailed(ad, status)
                if (disposed) return
                uiState = NativeAdUiState.Collapsed
                val isNoFill = status.statusCode == InMobiAdRequestStatus.StatusCode.NO_FILL
                AdPlacementTracker.recordInMobiOutcome(
                    format = AdFormatType.NATIVE,
                    placementId = placementId,
                    screenTag = screenTag,
                    succeeded = false,
                    isNoFill = isNoFill,
                    errorCode = status.statusCode.name,
                    detail = "${status.statusCode}: ${status.message}"
                )
            }

            override fun onAdClicked(ad: InMobiNative) {
                super.onAdClicked(ad)
                Log.i("InMobiNativeAd", "Native ad clicked placement=$placementId screen=$screenTag")
            }

            override fun onAdFullScreenDisplayed(ad: InMobiNative) {
                super.onAdFullScreenDisplayed(ad)
            }

            override fun onAdFullScreenDismissed(ad: InMobiNative) {
                super.onAdFullScreenDismissed(ad)
            }

            override fun onUserWillLeaveApplication(ad: InMobiNative) {
                super.onUserWillLeaveApplication(ad)
            }
        }

        val nativeAd = runCatching {
            InMobiNative(activity, placementId, listener)
        }.onFailure { t ->
            Log.w("InMobiNativeAd", "Unable to create InMobiNative: ${t.message}")
            uiState = NativeAdUiState.Collapsed
            AdPlacementTracker.recordInMobiOutcome(
                format = AdFormatType.NATIVE,
                placementId = placementId,
                screenTag = screenTag,
                succeeded = false,
                errorCode = t.javaClass.simpleName,
                detail = t.message ?: "Native creation error"
            )
        }.getOrNull()

        strongNativeRef[0] = nativeAd
        if (nativeAd != null) {
            AdPlacementTracker.recordInMobiRequestStarted(
                format = AdFormatType.NATIVE,
                placementId = placementId,
                screenTag = screenTag
            )
            runCatching { nativeAd.load() }.onFailure { t ->
                uiState = NativeAdUiState.Collapsed
                AdPlacementTracker.recordInMobiOutcome(
                    format = AdFormatType.NATIVE,
                    placementId = placementId,
                    screenTag = screenTag,
                    succeeded = false,
                    errorCode = t.javaClass.simpleName,
                    detail = t.message ?: "Native load error"
                )
            }
        }

        onDispose {
            disposed = true
            val ad = strongNativeRef[0]
            strongNativeRef[0] = null
            runCatching { ad?.unTrackViews() }
            runCatching { ad?.destroy() }
        }
    }

    val loaded = uiState as? NativeAdUiState.Loaded ?: return
    val themeColors = RbbTheme.colors

    AndroidView(
        modifier = modifier
            .fillMaxWidth()
            .wrapContentHeight()
            .testTag("inmobi_native_$screenTag"),
        factory = { ctx ->
            buildAndRegisterNativeAdView(ctx, loaded.ad, themeColors)
        },
        update = { container ->
            // Avoid re-registering if already registered for the exact loaded instance
            if (container.tag !== loaded.ad) {
                container.removeAllViews()
                populateAndRegisterNativeContainer(container, loaded.ad, themeColors)
            }
        }
    )
}

private fun dp(context: Context, value: Float): Int =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, context.resources.displayMetrics)
        .roundToInt()

private fun buildAndRegisterNativeAdView(
    context: Context,
    nativeAd: InMobiNative,
    themeColors: RbbThemeColors
): LinearLayout {
    val root = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(context, 16f), dp(context, 14f), dp(context, 16f), dp(context, 14f))
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(context, 18f).toFloat()
            setColor(themeColors.surfaceWhite.toArgb())
            setStroke(dp(context, 1f), themeColors.borderSubtle.toArgb())
        }
        elevation = dp(context, 2f).toFloat()
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
    }
    populateAndRegisterNativeContainer(root, nativeAd, themeColors)
    return root
}

private fun populateAndRegisterNativeContainer(
    root: LinearLayout,
    nativeAd: InMobiNative,
    themeColors: RbbThemeColors
) {
    val ctx = root.context
    root.tag = nativeAd

    val adTitle = runCatching { nativeAd.getAdTitle() }.getOrNull()?.trim().orEmpty()
    val adDescription = runCatching { nativeAd.getAdDescription() }.getOrNull()?.trim().orEmpty()
    val adAdvertiser = runCatching { nativeAd.getAdvertiserName() }.getOrNull()?.trim().orEmpty()
    val adCta = runCatching { nativeAd.getCtaText() }.getOrNull()?.trim().orEmpty()
    val iconUrl = runCatching { nativeAd.getAdIcon()?.url }.getOrNull()?.trim().orEmpty()
    val adChoiceView = runCatching { nativeAd.getAdChoiceIcon() }.getOrNull()
    val mediaView = runCatching { nativeAd.getMediaView() }.getOrNull()

    // Top row: Sponsored label, optional advertiser name, and AdChoices icon
    val topRow = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
    }

    val sponsoredBadge = TextView(ctx).apply {
        text = "SPONSORED"
        setTextColor(themeColors.brandBlue.toArgb())
        textSize = 10f
        setTypeface(typeface, Typeface.BOLD)
        setPadding(dp(ctx, 8f), dp(ctx, 3f), dp(ctx, 8f), dp(ctx, 3f))
        background = GradientDrawable().apply {
            cornerRadius = dp(ctx, 20f).toFloat()
            setColor(themeColors.iceBlueSurface.toArgb())
        }
    }
    topRow.addView(sponsoredBadge)

    val advertiserView = TextView(ctx).apply {
        text = adAdvertiser
        setTextColor(themeColors.textSecondary.toArgb())
        textSize = 11f
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        visibility = if (adAdvertiser.isNotEmpty()) View.VISIBLE else View.GONE
        val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginStart = dp(ctx, 8f)
        }
        layoutParams = lp
    }
    topRow.addView(advertiserView)

    if (adAdvertiser.isEmpty()) {
        topRow.addView(View(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
        })
    }

    if (adChoiceView != null) {
        (adChoiceView.parent as? ViewGroup)?.removeView(adChoiceView)
        val choiceContainer = FrameLayout(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(dp(ctx, 24f), dp(ctx, 24f))
        }
        choiceContainer.addView(adChoiceView)
        topRow.addView(choiceContainer)
    }

    root.addView(topRow)

    // Middle row: Advertiser icon + headline/description
    val middleRow = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = dp(ctx, 10f)
        }
        layoutParams = lp
    }

    val iconView = ImageView(ctx).apply {
        scaleType = ImageView.ScaleType.CENTER_CROP
        visibility = if (iconUrl.isNotEmpty()) View.VISIBLE else View.GONE
        val sizePx = dp(ctx, 48f)
        layoutParams = LinearLayout.LayoutParams(sizePx, sizePx).apply {
            marginEnd = dp(ctx, 12f)
        }
    }
    if (iconUrl.isNotEmpty()) {
        val req = ImageRequest.Builder(ctx)
            .data(iconUrl)
            .target(iconView)
            .build()
        ctx.imageLoader.enqueue(req)
    }
    middleRow.addView(iconView)

    val copyColumn = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
    }

    val titleView = TextView(ctx).apply {
        text = adTitle
        setTextColor(themeColors.textPrimary.toArgb())
        textSize = 15f
        setTypeface(typeface, Typeface.BOLD)
        maxLines = 2
        ellipsize = TextUtils.TruncateAt.END
        visibility = if (adTitle.isNotEmpty()) View.VISIBLE else View.GONE
    }
    copyColumn.addView(titleView)

    val descriptionView = TextView(ctx).apply {
        text = adDescription
        setTextColor(themeColors.textSecondary.toArgb())
        textSize = 13f
        maxLines = 3
        ellipsize = TextUtils.TruncateAt.END
        visibility = if (adDescription.isNotEmpty()) View.VISIBLE else View.GONE
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = dp(ctx, 4f)
        }
        layoutParams = lp
    }
    copyColumn.addView(descriptionView)
    middleRow.addView(copyColumn)
    root.addView(middleRow)

    // Optional SDK-supplied MediaView when returned by InMobi
    if (mediaView != null) {
        (mediaView.parent as? ViewGroup)?.removeView(mediaView)
        mediaView.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(ctx, 168f)
        ).apply {
            topMargin = dp(ctx, 10f)
        }
        root.addView(mediaView)
    }

    // Call-to-action button (only rendered when CTA text is returned by InMobi)
    val ctaFill = ThemeColorMath.adaptButtonFillForMode(themeColors.rawSecondary, themeColors.isDark)
    val ctaText = ThemeColorMath.contrastingContentColor(ctaFill)
    val ctaButton = Button(ctx).apply {
        text = adCta
        isAllCaps = false
        setTextColor(ctaText.toArgb())
        textSize = 14f
        setTypeface(typeface, Typeface.BOLD)
        minimumHeight = dp(ctx, 48f)
        visibility = if (adCta.isNotEmpty()) View.VISIBLE else View.GONE
        background = GradientDrawable().apply {
            cornerRadius = dp(ctx, 12f).toFloat()
            setColor(ctaFill.toArgb())
        }
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = dp(ctx, 12f)
        }
    }
    root.addView(ctaButton)

    // Register individual clickable assets with InMobi SDK 11.5.1 tracking API
    runCatching {
        val builder = InMobiNativeViewData.Builder(root)
        if (adTitle.isNotEmpty()) builder.setTitleView(titleView)
        if (adDescription.isNotEmpty()) builder.setDescriptionView(descriptionView)
        if (iconUrl.isNotEmpty()) builder.setIconView(iconView)
        if (adCta.isNotEmpty()) builder.setCTAView(ctaButton)
        if (adAdvertiser.isNotEmpty()) builder.setAdvertiserView(advertiserView)
        nativeAd.registerViewForTracking(builder.build())
    }.onFailure { t ->
        Log.w("InMobiNativeAd", "registerViewForTracking failed: ${t.message}")
    }
}
