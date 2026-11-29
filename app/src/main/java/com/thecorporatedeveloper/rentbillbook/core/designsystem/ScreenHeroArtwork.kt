package com.thecorporatedeveloper.rentbillbook.core.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.thecorporatedeveloper.rentbillbook.ui.theme.AuthCloudHalo
import com.thecorporatedeveloper.rentbillbook.ui.theme.BrandBlue
import com.thecorporatedeveloper.rentbillbook.ui.theme.BrandGold
import com.thecorporatedeveloper.rentbillbook.ui.theme.IceBlueSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.NavyDeep
import com.thecorporatedeveloper.rentbillbook.ui.theme.NavyPrimary
import com.thecorporatedeveloper.rentbillbook.ui.theme.PropHeaderBottom
import com.thecorporatedeveloper.rentbillbook.ui.theme.PropHeaderMid
import com.thecorporatedeveloper.rentbillbook.ui.theme.PropHeaderTop
import com.thecorporatedeveloper.rentbillbook.ui.theme.SplashYellowGold
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusGreen
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusGreenDark
import com.thecorporatedeveloper.rentbillbook.ui.theme.ThemeColorMath

/**
 * Reusable royal-blue-to-navy pill CTA button with loading state matching the redesigned
 * Add/Edit Property, Room Details, and Bill Details references.
 */
@Composable
fun RbbGradientPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    loading: Boolean = false,
    testTag: String? = null
) {
    val active = enabled && !loading
    val shape = RoundedCornerShape(50)
    val contentInk = ThemeColorMath.contrastingContentColor(PropHeaderTop)
    val gradient = if (active) {
        Brush.horizontalGradient(listOf(PropHeaderMid, PropHeaderTop, PropHeaderBottom))
    } else {
        Brush.horizontalGradient(listOf(PropHeaderTop.copy(alpha = 0.45f), PropHeaderBottom.copy(alpha = 0.45f)))
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .shadow(elevation = if (active) 4.dp else 0.dp, shape = shape, clip = false)
            .clip(shape)
            .background(gradient)
            .clickable(enabled = active, onClick = onClick)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .padding(horizontal = 20.dp, vertical = 13.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (loading) {
                CircularProgressIndicator(
                    color = contentInk,
                    strokeWidth = 2.4.dp,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(10.dp))
            } else if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentInk,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.titleSmall,
                color = contentInk,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Stylized blue apartment building & lush green foliage illustration for Add/Edit Property headers.
 */
@Composable
fun PropertyFormBuildingArtwork(modifier: Modifier = Modifier) {
    val cloudHalo = AuthCloudHalo
    val brandBlue = BrandBlue
    val navyPrimary = NavyPrimary
    val statusGreenDark = StatusGreenDark
    val statusGreen = StatusGreen

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val baseY = h * 0.94f

        // Soft cloud backdrop
        drawOval(cloudHalo, Offset(w * 0.05f, h * 0.14f), Size(w * 0.85f, h * 0.72f))

        // Back-left shorter blue tower
        drawRoundRect(
            color = Color(0xFF93C5FD),
            topLeft = Offset(w * 0.18f, h * 0.40f),
            size = Size(w * 0.24f, baseY - h * 0.40f),
            cornerRadius = CornerRadius(4f, 4f)
        )
        for (r in 0..2) {
            drawRoundRect(
                color = Color.White.copy(alpha = 0.85f),
                topLeft = Offset(w * 0.22f, h * (0.48f + r * 0.14f)),
                size = Size(w * 0.06f, h * 0.08f),
                cornerRadius = CornerRadius(2f, 2f)
            )
            drawRoundRect(
                color = Color.White.copy(alpha = 0.85f),
                topLeft = Offset(w * 0.31f, h * (0.48f + r * 0.14f)),
                size = Size(w * 0.06f, h * 0.08f),
                cornerRadius = CornerRadius(2f, 2f)
            )
        }

        // Main center-right royal blue apartment building
        val mainX = w * 0.38f
        val mainTop = h * 0.14f
        val mainW = w * 0.40f
        val mainH = baseY - mainTop
        drawRoundRect(
            color = brandBlue,
            topLeft = Offset(mainX, mainTop),
            size = Size(mainW, mainH),
            cornerRadius = CornerRadius(6f, 6f)
        )
        drawRect(
            color = navyPrimary,
            topLeft = Offset(mainX + mainW * 0.70f, mainTop),
            size = Size(mainW * 0.30f, mainH)
        )
        // Roof trim
        drawRoundRect(
            color = Color(0xFF60A5FA),
            topLeft = Offset(mainX - 3f, mainTop - 4f),
            size = Size(mainW + 6f, 6f),
            cornerRadius = CornerRadius(3f, 3f)
        )
        // Windows
        for (r in 0..3) {
            for (c in 0..2) {
                drawRoundRect(
                    color = if (c == 2) Color(0xFF93C5FD) else Color(0xFFE0EEFF),
                    topLeft = Offset(mainX + mainW * (0.10f + c * 0.22f), mainTop + mainH * (0.12f + r * 0.19f)),
                    size = Size(mainW * 0.14f, mainH * 0.11f),
                    cornerRadius = CornerRadius(2f, 2f)
                )
            }
        }

        // Lush green foliage on left and right base
        drawCircle(statusGreenDark, radius = h * 0.16f, center = Offset(w * 0.16f, baseY - h * 0.10f))
        drawCircle(statusGreen, radius = h * 0.13f, center = Offset(w * 0.24f, baseY - h * 0.07f))
        drawCircle(Color(0xFF4ADE80), radius = h * 0.09f, center = Offset(w * 0.12f, baseY - h * 0.06f))

        drawCircle(statusGreenDark, radius = h * 0.18f, center = Offset(w * 0.84f, baseY - h * 0.13f))
        drawCircle(statusGreen, radius = h * 0.14f, center = Offset(w * 0.77f, baseY - h * 0.08f))
        drawCircle(Color(0xFF4ADE80), radius = h * 0.10f, center = Offset(w * 0.88f, baseY - h * 0.07f))
    }
}

/**
 * Cozy room interior hero illustration matching the Room Details reference:
 * sunlit blue-curtained window, bed with blue duvet & pillows, wooden nightstand with warm lamp,
 * and potted green plants on both sides.
 */
@Composable
fun RoomInteriorHeroArtwork(modifier: Modifier = Modifier) {
    val authCloudHalo = AuthCloudHalo
    val iceBlueSurface = IceBlueSurface
    val brandBlue = BrandBlue
    val navyPrimary = NavyPrimary
    val splashYellowGold = SplashYellowGold
    val statusGreenDark = StatusGreenDark
    val statusGreen = StatusGreen

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val floorY = h * 0.90f

        // Soft room wall halo
        drawRoundRect(
            brush = Brush.verticalGradient(listOf(authCloudHalo.copy(alpha = 0.75f), iceBlueSurface.copy(alpha = 0.25f))),
            topLeft = Offset(w * 0.10f, h * 0.06f),
            size = Size(w * 0.80f, floorY - h * 0.06f),
            cornerRadius = CornerRadius(18f, 18f)
        )

        // Window frame with bright sky & soft blue curtains
        val winX = w * 0.25f
        val winY = h * 0.12f
        val winW = w * 0.50f
        val winH = h * 0.44f
        drawRoundRect(
            brush = Brush.verticalGradient(listOf(Color(0xFF93C5FD), Color(0xFFDBEAFE))),
            topLeft = Offset(winX, winY),
            size = Size(winW, winH),
            cornerRadius = CornerRadius(6f, 6f)
        )
        // Window panes
        drawLine(Color.White, Offset(winX + winW * 0.5f, winY), Offset(winX + winW * 0.5f, winY + winH), strokeWidth = 3f)
        drawLine(Color.White, Offset(winX, winY + winH * 0.5f), Offset(winX + winW, winY + winH * 0.5f), strokeWidth = 3f)
        // Left & right drapes
        drawRoundRect(
            color = Color(0xFF3B82F6).copy(alpha = 0.78f),
            topLeft = Offset(winX - 4f, winY - 2f),
            size = Size(winW * 0.19f, winH + 10f),
            cornerRadius = CornerRadius(6f, 6f)
        )
        drawRoundRect(
            color = Color(0xFF3B82F6).copy(alpha = 0.78f),
            topLeft = Offset(winX + winW * 0.81f + 4f, winY - 2f),
            size = Size(winW * 0.19f, winH + 10f),
            cornerRadius = CornerRadius(6f, 6f)
        )

        // Wooden headboard & cozy bed (center)
        val bedX = w * 0.34f
        val bedW = w * 0.38f
        val headboardY = h * 0.48f
        drawRoundRect(
            color = Color(0xFFD99B52),
            topLeft = Offset(bedX, headboardY),
            size = Size(bedW, h * 0.22f),
            cornerRadius = CornerRadius(8f, 8f)
        )
        // Pillows
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(bedX + bedW * 0.08f, headboardY + h * 0.05f),
            size = Size(bedW * 0.39f, h * 0.13f),
            cornerRadius = CornerRadius(10f, 10f)
        )
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(bedX + bedW * 0.53f, headboardY + h * 0.05f),
            size = Size(bedW * 0.39f, h * 0.13f),
            cornerRadius = CornerRadius(10f, 10f)
        )
        // Blue duvet & mattress
        drawRoundRect(
            brush = Brush.verticalGradient(listOf(brandBlue, navyPrimary)),
            topLeft = Offset(bedX - w * 0.02f, headboardY + h * 0.15f),
            size = Size(bedW + w * 0.04f, floorY - (headboardY + h * 0.15f)),
            cornerRadius = CornerRadius(10f, 10f)
        )
        // Folded top blanket band
        drawRoundRect(
            color = Color(0xFF60A5FA),
            topLeft = Offset(bedX - w * 0.02f, headboardY + h * 0.15f),
            size = Size(bedW + w * 0.04f, h * 0.08f),
            cornerRadius = CornerRadius(6f, 6f)
        )

        // Left wooden nightstand + warm glowing bedside lamp
        val standX = w * 0.21f
        val standY = h * 0.67f
        val standW = w * 0.12f
        val standH = floorY - standY
        drawRoundRect(
            color = Color(0xFFD99B52),
            topLeft = Offset(standX, standY),
            size = Size(standW, standH),
            cornerRadius = CornerRadius(4f, 4f)
        )
        drawLine(Color(0xFFB47832), Offset(standX + 4f, standY + standH * 0.5f), Offset(standX + standW - 4f, standY + standH * 0.5f), strokeWidth = 2f)
        // Lamp stand & warm shade
        drawRect(Color(0xFF94A3B8), Offset(standX + standW * 0.44f, standY - h * 0.08f), Size(standW * 0.12f, h * 0.08f))
        val shadePath = Path().apply {
            moveTo(standX + standW * 0.22f, standY - h * 0.18f)
            lineTo(standX + standW * 0.78f, standY - h * 0.18f)
            lineTo(standX + standW * 0.90f, standY - h * 0.06f)
            lineTo(standX + standW * 0.10f, standY - h * 0.06f)
            close()
        }
        drawPath(shadePath, color = splashYellowGold)

        // Left & right potted green houseplants
        fun drawPlant(centerX: Float, scale: Float) {
            val potW = w * 0.085f * scale
            val potH = h * 0.16f * scale
            drawRoundRect(
                color = Color(0xFF9A6B46),
                topLeft = Offset(centerX - potW / 2f, floorY - potH),
                size = Size(potW, potH),
                cornerRadius = CornerRadius(4f, 4f)
            )
            // Leaves
            drawOval(statusGreenDark, Offset(centerX - potW * 0.85f, floorY - potH * 2.5f), Size(potW * 0.75f, potH * 1.6f))
            drawOval(statusGreen, Offset(centerX - potW * 0.30f, floorY - potH * 2.9f), Size(potW * 0.70f, potH * 1.9f))
            drawOval(Color(0xFF4ADE80), Offset(centerX + potW * 0.15f, floorY - potH * 2.4f), Size(potW * 0.70f, potH * 1.5f))
        }
        drawPlant(w * 0.13f, 0.95f)
        drawPlant(w * 0.84f, 1.05f)
    }
}

/**
 * Bill / document + calculator + golden coins + green electricity bolt hero illustration
 * matching the Bill Details reference.
 */
@Composable
fun BillDetailsHeroArtwork(modifier: Modifier = Modifier) {
    val authCloudHalo = AuthCloudHalo
    val brandBlue = BrandBlue
    val iceBlueSurface = IceBlueSurface
    val navyPrimary = NavyPrimary
    val splashYellowGold = SplashYellowGold
    val brandGold = BrandGold
    val statusGreen = StatusGreen

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val baseY = h * 0.90f

        // Soft cloud backdrop
        drawOval(authCloudHalo, Offset(w * 0.12f, h * 0.10f), Size(w * 0.76f, h * 0.78f))

        // Green decorative leaves behind bill
        drawOval(Color(0xFF86EFAC), Offset(w * 0.16f, h * 0.30f), Size(w * 0.16f, h * 0.44f))
        drawOval(Color(0xFF4ADE80), Offset(w * 0.65f, h * 0.24f), Size(w * 0.18f, h * 0.46f))

        // Main crisp white-and-blue BILL sheet
        val docX = w * 0.30f
        val docY = h * 0.12f
        val docW = w * 0.32f
        val docH = baseY - docY
        drawRoundRect(
            color = brandBlue,
            topLeft = Offset(docX - 3f, docY - 3f),
            size = Size(docW + 6f, docH + 6f),
            cornerRadius = CornerRadius(12f, 12f)
        )
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(docX, docY),
            size = Size(docW, docH),
            cornerRadius = CornerRadius(10f, 10f)
        )
        // Blue header strip on bill
        drawRoundRect(
            color = iceBlueSurface,
            topLeft = Offset(docX + 6f, docY + 8f),
            size = Size(docW - 12f, docH * 0.22f),
            cornerRadius = CornerRadius(5f, 5f)
        )
        // Bill horizontal text bars
        for (i in 0..2) {
            val lineY = docY + docH * (0.42f + i * 0.16f)
            drawLine(
                color = brandBlue.copy(alpha = 0.45f),
                start = Offset(docX + docW * 0.15f, lineY),
                end = Offset(docX + docW * (if (i == 2) 0.58f else 0.82f), lineY),
                strokeWidth = 4f,
                cap = StrokeCap.Round
            )
        }

        // Blue mini calculator overlapping right side of bill
        val calcX = w * 0.55f
        val calcY = h * 0.36f
        val calcW = w * 0.21f
        val calcH = baseY - calcY
        drawRoundRect(
            color = navyPrimary,
            topLeft = Offset(calcX, calcY),
            size = Size(calcW, calcH),
            cornerRadius = CornerRadius(9f, 9f)
        )
        // Calculator screen
        drawRoundRect(
            color = Color(0xFF93C5FD),
            topLeft = Offset(calcX + calcW * 0.14f, calcY + calcH * 0.12f),
            size = Size(calcW * 0.72f, calcH * 0.22f),
            cornerRadius = CornerRadius(4f, 4f)
        )
        // Calculator key dots
        for (r in 0..2) {
            for (c in 0..2) {
                drawRoundRect(
                    color = if (r == 2 && c == 2) splashYellowGold else Color.White.copy(alpha = 0.85f),
                    topLeft = Offset(calcX + calcW * (0.16f + c * 0.25f), calcY + calcH * (0.44f + r * 0.17f)),
                    size = Size(calcW * 0.18f, calcH * 0.11f),
                    cornerRadius = CornerRadius(3f, 3f)
                )
            }
        }

        // Golden coin stack on bottom-right
        val coinX = w * 0.77f
        val coinW = w * 0.13f
        val coinH = h * 0.10f
        for (i in 0..3) {
            val cy = baseY - coinH * (1f + i * 0.72f)
            drawOval(brandGold, Offset(coinX, cy + 3f), Size(coinW, coinH))
            drawOval(splashYellowGold, Offset(coinX, cy), Size(coinW, coinH))
        }

        // Green lightning bolt emblem on left
        val bolt = Path().apply {
            moveTo(w * 0.27f, h * 0.34f)
            lineTo(w * 0.18f, h * 0.58f)
            lineTo(w * 0.24f, h * 0.58f)
            lineTo(w * 0.20f, h * 0.82f)
            lineTo(w * 0.31f, h * 0.52f)
            lineTo(w * 0.25f, h * 0.52f)
            close()
        }
        drawPath(bolt, color = statusGreen)
        drawPath(bolt, color = Color.White.copy(alpha = 0.35f), style = Stroke(width = 1.5f))
    }
}
