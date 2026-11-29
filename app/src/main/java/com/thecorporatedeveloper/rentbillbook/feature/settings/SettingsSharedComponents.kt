package com.thecorporatedeveloper.rentbillbook.feature.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.thecorporatedeveloper.rentbillbook.ui.theme.BorderSubtle
import com.thecorporatedeveloper.rentbillbook.ui.theme.IceBlueSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.NavyPrimary
import com.thecorporatedeveloper.rentbillbook.ui.theme.ScreenBackground
import com.thecorporatedeveloper.rentbillbook.ui.theme.SettingsGearDark
import com.thecorporatedeveloper.rentbillbook.ui.theme.SettingsGearLight
import com.thecorporatedeveloper.rentbillbook.ui.theme.SettingsGearMid
import com.thecorporatedeveloper.rentbillbook.ui.theme.SettingsSkyBottom
import com.thecorporatedeveloper.rentbillbook.ui.theme.SettingsSkyTop
import com.thecorporatedeveloper.rentbillbook.ui.theme.SurfaceWhite
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Responsive light-blue to white backdrop shared across Settings and all Settings subscreens.
 */
@Composable
internal fun SettingsBackdropBox(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to SettingsSkyTop,
                        0.28f to SettingsSkyBottom,
                        0.65f to ScreenBackground,
                        1.0f to SurfaceWhite
                    )
                )
            )
    ) {
        content()
    }
}

/**
 * Clean native top bar matching the reference design: bold navy title, 48dp back button, optional actions.
 */
@Composable
internal fun SettingsSubTopBar(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    backTestTag: String = "settings_back_button",
    actions: @Composable RowScope.() -> Unit = {}
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .size(48.dp)
                .testTag(backTestTag)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                tint = NavyPrimary
            )
        }
        Spacer(Modifier.width(4.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = NavyPrimary,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        actions()
    }
}

/**
 * Rounded elevated white/tinted card used consistently across all Settings screens.
 */
@Composable
internal fun SettingsSurfaceCard(
    modifier: Modifier = Modifier,
    containerColor: Color = SurfaceWhite,
    borderColor: Color = BorderSubtle,
    cornerRadius: Dp = 18.dp,
    shadowElevation: Dp = 2.dp,
    onClick: (() -> Unit)? = null,
    contentPadding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val cardModifier = modifier
        .fillMaxWidth()
        .widthIn(max = 600.dp)
        .let { m ->
            if (onClick != null) m.clip(RoundedCornerShape(cornerRadius)).clickable(onClick = onClick) else m
        }
    Surface(
        modifier = cardModifier,
        shape = RoundedCornerShape(cornerRadius),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = shadowElevation
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            content = content
        )
    }
}

/**
 * Soft pastel rounded icon badge matching the reference design.
 */
@Composable
internal fun PastelIconTile(
    icon: ImageVector,
    tint: Color,
    containerColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconSize: Dp = 22.dp,
    cornerRadius: Dp = 13.dp,
    contentDescription: String? = null
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(containerColor),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(iconSize)
        )
    }
}

/**
 * Decorative 3D-inspired blue gear illustration rendered natively on Canvas for the Settings header.
 */
@Composable
internal fun SettingsGearArtwork(
    modifier: Modifier = Modifier
) {
    val gearDark = SettingsGearDark
    val gearLight = SettingsGearLight
    val gearMid = SettingsGearMid
    val skyTop = SettingsSkyTop

    Canvas(modifier = modifier.size(72.dp)) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val outerR = size.minDimension * 0.45f
        val innerR = size.minDimension * 0.34f
        val holeR = size.minDimension * 0.16f
        val teeth = 8

        fun buildGearPath(offsetX: Float, offsetY: Float): Path {
            val path = Path()
            val step = (2.0 * PI) / (teeth * 4)
            for (i in 0 until teeth * 4) {
                val angle = i * step - PI / 2.0
                val isToothTop = (i % 4 == 0) || (i % 4 == 1)
                val r = if (isToothTop) outerR else innerR
                val x = cx + offsetX + (r * cos(angle)).toFloat()
                val y = cy + offsetY + (r * sin(angle)).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            return path
        }

        // Subtle shadow layer for 3D depth
        drawPath(
            path = buildGearPath(offsetX = 2.5f, offsetY = 4.5f),
            color = gearDark.copy(alpha = 0.28f)
        )
        // Main bevelled blue gear body
        drawPath(
            path = buildGearPath(offsetX = 0f, offsetY = 0f),
            brush = Brush.linearGradient(
                colors = listOf(gearLight, gearMid, gearDark),
                start = Offset(0f, 0f),
                end = Offset(size.width, size.height)
            )
        )
        // Inner ring highlight
        drawCircle(
            color = gearLight.copy(alpha = 0.45f),
            radius = innerR * 0.72f,
            center = Offset(cx, cy),
            style = Stroke(width = 3.dp.toPx())
        )
        // Center cutout
        drawCircle(
            color = skyTop,
            radius = holeR,
            center = Offset(cx, cy)
        )
        drawCircle(
            color = gearDark.copy(alpha = 0.35f),
            radius = holeR,
            center = Offset(cx, cy),
            style = Stroke(width = 2.dp.toPx())
        )
    }
}

/**
 * Soft wavy pastel backdrop used at the top of the Landlord Profile screen.
 */
@Composable
internal fun ProfileWaveBackdrop(
    modifier: Modifier = Modifier
) {
    val iceBlue = IceBlueSurface
    val skyTop = SettingsSkyTop
    val gearLight = SettingsGearLight

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(210.dp)
    ) {
        val w = size.width
        val h = size.height
        val waveBack = Path().apply {
            moveTo(0f, 0f)
            lineTo(w, 0f)
            lineTo(w, h * 0.72f)
            cubicTo(w * 0.75f, h * 0.96f, w * 0.35f, h * 0.56f, 0f, h * 0.84f)
            close()
        }
        drawPath(
            path = waveBack,
            brush = Brush.verticalGradient(
                colors = listOf(iceBlue, skyTop.copy(alpha = 0.7f))
            )
        )
        val waveAccent = Path().apply {
            moveTo(w * 0.48f, 0f)
            lineTo(w, 0f)
            lineTo(w, h * 0.86f)
            cubicTo(w * 0.78f, h * 0.65f, w * 0.60f, h * 0.40f, w * 0.48f, 0f)
            close()
        }
        drawPath(
            path = waveAccent,
            color = gearLight.copy(alpha = 0.14f)
        )
    }
}

/**
 * Small status pill badge (e.g. "ACTIVE", "This Device").
 */
@Composable
internal fun SettingsPillBadge(
    text: String,
    textColor: Color,
    containerColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = containerColor
    ) {
        Text(
            text = text,
            color = textColor,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}
