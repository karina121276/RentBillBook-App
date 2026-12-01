package com.thecorporatedeveloper.rentbillbook.ads

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.thecorporatedeveloper.rentbillbook.BuildConfig
import com.thecorporatedeveloper.rentbillbook.core.common.DateUtils
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbTopBar
import com.thecorporatedeveloper.rentbillbook.ui.theme.RbbTheme

/**
 * Developer-only Ad Diagnostics screen (hidden from normal user flows).
 * Displays sanitized SDK init status, placement IDs, runtime mode, network availability,
 * last banner/native load timestamps & errors, test triggers, and recent diagnostic logs.
 * Never exposes dashboard credentials, passwords, or tenant/landlord PII.
 */
@Composable
fun AdDiagnosticsScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val colors = RbbTheme.colors
    val initState by InMobiManager.initState.collectAsStateWithLifecycle()
    val initError by InMobiManager.initError.collectAsStateWithLifecycle()
    val lastInitTs by AdPlacementTracker.lastInitTimestampMs.collectAsStateWithLifecycle()
    val bannerSnapshot by AdPlacementTracker.lastBannerSnapshot.collectAsStateWithLifecycle()
    val nativeSnapshot by AdPlacementTracker.lastNativeSnapshot.collectAsStateWithLifecycle()
    val clickLogs by AdPlacementTracker.clickLogs.collectAsStateWithLifecycle()
    val diagnosticLogs by AdPlacementTracker.diagnosticLogs.collectAsStateWithLifecycle()

    var networkCheckTick by remember { mutableIntStateOf(0) }
    val isOnline = remember(context, initState, networkCheckTick) {
        InMobiManager.isNetworkAvailable(context)
    }

    var bannerTriggerNonce by remember { mutableIntStateOf(0) }
    var nativeTriggerNonce by remember { mutableIntStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.screenBackground)
            .navigationBarsPadding()
            .testTag("screen_ad_diagnostics")
    ) {
        RbbTopBar(
            title = "Ad Diagnostics",
            subtitle = if (BuildConfig.DEBUG) "DEBUG BUILD" else "RELEASE BUILD",
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Environment & SDK Init Status
            item(key = "sdk_status") {
                DiagnosticsSectionCard(title = "InMobi SDK & Environment") {
                    DiagnosticRow("Build Mode", if (InMobiAdConfig.isTestMode) "TEST_MODE (Debug)" else "PRODUCTION (Release)")
                    DiagnosticRow("SDK Version", InMobiManager.sdkVersion())
                    DiagnosticRow("Init State", initState.displayName)
                    DiagnosticRow("Init Timestamp", formatDiagTimestamp(lastInitTs))
                    DiagnosticRow("Account ID", InMobiAdConfig.ACCOUNT_ID)
                    DiagnosticRow("Banner Placement", InMobiAdConfig.BANNER_PLACEMENT_ID.toString())
                    DiagnosticRow("Native Placement", InMobiAdConfig.NATIVE_PLACEMENT_ID.toString())
                    if (!initError.isNullOrBlank()) {
                        DiagnosticRow("Init Error", initError!!)
                    }

                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                networkCheckTick++
                                InMobiManager.retryInitialization(context)
                            },
                            enabled = initState == InMobiManager.InitState.FAILED || initState == InMobiManager.InitState.NOT_STARTED,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("diag_retry_init_btn")
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Retry Init")
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isOnline) colors.softGreenSurface else colors.softRedSurface
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (isOnline) Icons.Filled.Wifi else Icons.Filled.WifiOff,
                                    contentDescription = "Network status",
                                    tint = if (isOnline) colors.statusGreen else colors.statusRed,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (isOnline) "Online" else "Offline",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isOnline) colors.statusGreen else colors.statusRed,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // 2. Banner & Native Status + Live Test Loaders
            item(key = "format_status") {
                DiagnosticsSectionCard(title = "InMobi Format Status & Test Triggers") {
                    DiagnosticRow("Last Banner Status", "${bannerSnapshot.status}${bannerSnapshot.errorCode?.let { " ($it)" } ?: ""}")
                    DiagnosticRow("Last Banner Detail", bannerSnapshot.message)
                    DiagnosticRow("Last Banner Time", formatDiagTimestamp(bannerSnapshot.timestampMs))
                    HorizontalDivider(color = colors.borderSubtle, modifier = Modifier.padding(vertical = 4.dp))
                    DiagnosticRow("Last Native Status", "${nativeSnapshot.status}${nativeSnapshot.errorCode?.let { " ($it)" } ?: ""}")
                    DiagnosticRow("Last Native Detail", nativeSnapshot.message)
                    DiagnosticRow("Last Native Time", formatDiagTimestamp(nativeSnapshot.timestampMs))

                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { bannerTriggerNonce++ },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("diag_test_banner_btn"),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.brandBlue)
                        ) {
                            Text("Load Banner")
                        }
                        Button(
                            onClick = { nativeTriggerNonce++ },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("diag_test_native_btn"),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.navyPrimary)
                        ) {
                            Text("Load Native")
                        }
                    }

                    if (bannerTriggerNonce > 0) {
                        Spacer(Modifier.height(8.dp))
                        key(bannerTriggerNonce) {
                            InMobiBannerAd(
                                placementId = InMobiAdConfig.BANNER_PLACEMENT_ID,
                                screenTag = "diagnostics_banner_$bannerTriggerNonce"
                            )
                        }
                    }
                    if (nativeTriggerNonce > 0) {
                        Spacer(Modifier.height(8.dp))
                        key(nativeTriggerNonce) {
                            InMobiNativeAd(
                                placementId = InMobiAdConfig.NATIVE_PLACEMENT_ID,
                                screenTag = "diagnostics_native_$nativeTriggerNonce"
                            )
                        }
                    }
                }
            }

            // 3. Adsterra SmartLink Diagnostics
            item(key = "adsterra_status") {
                DiagnosticsSectionCard(title = "Adsterra SmartLink") {
                    DiagnosticRow("SmartLink URL", AdsterraConfig.SMARTLINK_URL)
                    DiagnosticRow("Placements Active", "${AdsterraPlacementIds.ALL_PLACEMENTS.size} screens")
                    DiagnosticRow("Session Clicks", clickLogs.size.toString())
                    clickLogs.lastOrNull()?.let { last ->
                        DiagnosticRow(
                            "Last Tap",
                            "${last.placementId} -> ${last.launchResult.name} (${formatDiagTimestamp(last.timestampMs)})"
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = {
                            AdsterraSmartLink.open(
                                context = context,
                                placementId = "diagnostics_test",
                                onNoBrowserAvailable = {
                                    Toast.makeText(context, "No browser app installed", Toast.LENGTH_SHORT).show()
                                }
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("diag_test_smartlink_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Test Adsterra SmartLink Launch")
                    }
                }
            }

            // 4. Recent Event Log (Last 25)
            item(key = "event_log_header") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    Icon(
                        Icons.Filled.BugReport,
                        contentDescription = null,
                        tint = colors.brandBlue,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Recent Ad Event Log (${diagnosticLogs.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.navyPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            val recentEvents = diagnosticLogs.asReversed().take(25)
            if (recentEvents.isEmpty()) {
                item(key = "no_events") {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.surfaceWhite,
                        border = BorderStroke(1.dp, colors.borderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No ad diagnostic events recorded yet in this session.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            } else {
                items(recentEvents, key = { "${it.timestampMs}_${it.eventType}_${it.placementId}_${it.screenTag}" }) { entry ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.surfaceWhite,
                        border = BorderStroke(1.dp, colors.borderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = entry.eventType.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = when (entry.status) {
                                        "FAILED" -> colors.statusRed
                                        "NO_FILL" -> colors.statusOrange
                                        "LOADED", "Initialized" -> colors.statusGreen
                                        else -> colors.brandBlue
                                    },
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = formatDiagTimestamp(entry.timestampMs),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textMuted
                                )
                            }
                            Text(
                                text = "placement=${entry.placementId} • screen=${entry.screenTag}${entry.errorCode?.let { " • code=$it" } ?: ""}",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary
                            )
                            Text(
                                text = entry.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textPrimary,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagnosticsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    val colors = RbbTheme.colors
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surfaceWhite,
        border = BorderStroke(1.dp, colors.borderSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = colors.navyPrimary,
                fontWeight = FontWeight.Bold
            )
            content()
        }
    }
}

@Composable
private fun DiagnosticRow(label: String, value: String) {
    val colors = RbbTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = colors.textSecondary,
            modifier = Modifier.weight(0.42f)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textPrimary,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(0.58f)
        )
    }
}

private fun formatDiagTimestamp(ts: Long?): String {
    if (ts == null || ts <= 0L) return "Never"
    return DateUtils.formatEpochShortDateTime(ts)
}
