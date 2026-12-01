package com.thecorporatedeveloper.rentbillbook.core.designsystem

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.thecorporatedeveloper.rentbillbook.ui.theme.RbbTheme

/**
 * Shared animated shimmer brush synchronized to RentBillBook's light & dark theme palette.
 */
@Composable
fun rememberShimmerBrush(): Brush {
    val colors = RbbTheme.colors
    val baseColor = if (colors.isDark) {
        colors.surfaceElevated
    } else {
        colors.borderSubtle.copy(alpha = 0.55f)
    }
    val highlightColor = if (colors.isDark) {
        colors.iceBlueSurface.copy(alpha = 0.72f)
    } else {
        colors.iceBlueSurface.copy(alpha = 0.92f)
    }
    val shimmerColors = listOf(baseColor, highlightColor, baseColor)

    val transition = rememberInfiniteTransition(label = "rbb_shimmer")
    val translateAnim by transition.animateFloat(
        initialValue = -300f,
        targetValue = 1100f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rbb_shimmer_offset"
    )

    return Brush.linearGradient(
        colors = shimmerColors,
        start = Offset(x = translateAnim - 280f, y = 0f),
        end = Offset(x = translateAnim, y = 260f)
    )
}

@Composable
fun ShimmerBox(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 12.dp,
    brush: Brush = rememberShimmerBrush()
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(brush)
    )
}

@Composable
fun ShimmerCard(
    modifier: Modifier = Modifier,
    height: Dp = 96.dp,
    cornerRadius: Dp = 16.dp,
    brush: Brush = rememberShimmerBrush()
) {
    val colors = RbbTheme.colors
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(cornerRadius),
        color = colors.surfaceWhite,
        border = BorderStroke(1.dp, colors.borderSubtle.copy(alpha = 0.65f)),
        shadowElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = height)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ShimmerBox(
                modifier = Modifier
                    .fillMaxWidth(0.55f)
                    .height(16.dp),
                cornerRadius = 8.dp,
                brush = brush
            )
            ShimmerBox(
                modifier = Modifier
                    .fillMaxWidth(0.88f)
                    .height(14.dp),
                cornerRadius = 8.dp,
                brush = brush
            )
            ShimmerBox(
                modifier = Modifier
                    .fillMaxWidth(0.4f)
                    .height(12.dp),
                cornerRadius = 8.dp,
                brush = brush
            )
        }
    }
}

@Composable
fun ShimmerListItem(
    modifier: Modifier = Modifier,
    showAvatar: Boolean = true,
    showTrailingPill: Boolean = true,
    brush: Brush = rememberShimmerBrush()
) {
    val colors = RbbTheme.colors
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = colors.surfaceWhite,
        border = BorderStroke(1.dp, colors.borderSubtle.copy(alpha = 0.65f)),
        shadowElevation = 1.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showAvatar) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(brush)
                )
                Spacer(Modifier.width(12.dp))
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ShimmerBox(
                    modifier = Modifier
                        .fillMaxWidth(0.68f)
                        .height(16.dp),
                    cornerRadius = 8.dp,
                    brush = brush
                )
                ShimmerBox(
                    modifier = Modifier
                        .fillMaxWidth(0.46f)
                        .height(12.dp),
                    cornerRadius = 8.dp,
                    brush = brush
                )
            }
            if (showTrailingPill) {
                Spacer(Modifier.width(10.dp))
                ShimmerBox(
                    modifier = Modifier
                        .width(64.dp)
                        .height(24.dp),
                    cornerRadius = 12.dp,
                    brush = brush
                )
            }
        }
    }
}

@Composable
fun ShimmerDashboard(
    modifier: Modifier = Modifier
) {
    val brush = rememberShimmerBrush()
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("shimmer_dashboard"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        userScrollEnabled = false
    ) {
        // Welcome banner & selector card
        item {
            ShimmerCard(height = 112.dp, cornerRadius = 20.dp, brush = brush)
        }
        // Collection progress summary card
        item {
            ShimmerCard(height = 128.dp, cornerRadius = 18.dp, brush = brush)
        }
        // 4 compact stat tiles
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                repeat(4) {
                    ShimmerBox(
                        modifier = Modifier
                            .weight(1f)
                            .height(78.dp),
                        cornerRadius = 14.dp,
                        brush = brush
                    )
                }
            }
        }
        // 2x3 quick action grid placeholder
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ShimmerBox(
                    modifier = Modifier
                        .width(120.dp)
                        .height(18.dp),
                    cornerRadius = 8.dp,
                    brush = brush
                )
                repeat(2) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        repeat(3) {
                            ShimmerBox(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(74.dp),
                                cornerRadius = 14.dp,
                                brush = brush
                            )
                        }
                    }
                }
            }
        }
        // Activity list rows
        items(3) {
            ShimmerListItem(brush = brush)
        }
    }
}

@Composable
fun ShimmerListScreen(
    modifier: Modifier = Modifier,
    showHeroPlaceholder: Boolean = true,
    showChipsPlaceholder: Boolean = true,
    itemCount: Int = 5,
    testTag: String = "shimmer_list"
) {
    val brush = rememberShimmerBrush()
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag(testTag),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        userScrollEnabled = false
    ) {
        if (showHeroPlaceholder) {
            item {
                ShimmerCard(height = 92.dp, cornerRadius = 18.dp, brush = brush)
            }
        }
        if (showChipsPlaceholder) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ShimmerBox(Modifier.width(72.dp).height(34.dp), cornerRadius = 17.dp, brush = brush)
                    ShimmerBox(Modifier.width(96.dp).height(34.dp), cornerRadius = 17.dp, brush = brush)
                    ShimmerBox(Modifier.width(84.dp).height(34.dp), cornerRadius = 17.dp, brush = brush)
                }
            }
        }
        items(itemCount) {
            ShimmerListItem(brush = brush)
        }
    }
}

@Composable
fun ShimmerReportsOverview(
    modifier: Modifier = Modifier
) {
    val brush = rememberShimmerBrush()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("shimmer_reports"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            repeat(4) {
                ShimmerBox(
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp),
                    cornerRadius = 19.dp,
                    brush = brush
                )
            }
        }
        ShimmerBox(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            cornerRadius = 24.dp,
            brush = brush
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            repeat(3) {
                ShimmerCard(
                    modifier = Modifier.weight(1f),
                    height = 96.dp,
                    cornerRadius = 16.dp,
                    brush = brush
                )
            }
        }
        ShimmerCard(height = 172.dp, cornerRadius = 18.dp, brush = brush)
        ShimmerListItem(brush = brush)
        ShimmerListItem(brush = brush)
    }
}

@Composable
fun ShimmerDetailScreen(
    modifier: Modifier = Modifier,
    testTag: String = "shimmer_detail"
) {
    val brush = rememberShimmerBrush()
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag(testTag),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ShimmerCard(height = 124.dp, cornerRadius = 20.dp, brush = brush)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ShimmerBox(Modifier.weight(1f).height(62.dp), cornerRadius = 14.dp, brush = brush)
            ShimmerBox(Modifier.weight(1f).height(62.dp), cornerRadius = 14.dp, brush = brush)
        }
        ShimmerCard(height = 136.dp, cornerRadius = 16.dp, brush = brush)
        ShimmerListItem(brush = brush)
        ShimmerListItem(brush = brush)
    }
}

/**
 * Clean Material 3 error fallback when a Flow/repository read fails.
 */
@Composable
fun RbbErrorState(
    title: String = "Unable to load data",
    message: String,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    testTag: String = "error_state"
) {
    val colors = RbbTheme.colors
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 20.dp)
            .testTag(testTag),
        shape = RoundedCornerShape(18.dp),
        color = colors.surfaceWhite,
        border = BorderStroke(1.dp, colors.statusRed.copy(alpha = 0.25f)),
        shadowElevation = 2.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(colors.softRedSurface),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.CloudOff,
                    contentDescription = null,
                    tint = colors.statusRed,
                    modifier = Modifier.size(26.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = colors.navyPrimary,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                textAlign = TextAlign.Center
            )
            if (onRetry != null) {
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = onRetry,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.brandBlue,
                        contentColor = colors.surfaceWhite
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("${testTag}_retry_btn")
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Retry", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
