package com.thecorporatedeveloper.rentbillbook.feature.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.thecorporatedeveloper.rentbillbook.BuildConfig
import com.thecorporatedeveloper.rentbillbook.R
import com.thecorporatedeveloper.rentbillbook.ui.theme.AuthBgBottom
import com.thecorporatedeveloper.rentbillbook.ui.theme.AuthCloudHalo
import com.thecorporatedeveloper.rentbillbook.ui.theme.AuthWaveMid
import com.thecorporatedeveloper.rentbillbook.ui.theme.AuthWaveSoft
import com.thecorporatedeveloper.rentbillbook.ui.theme.BrandBlue
import com.thecorporatedeveloper.rentbillbook.ui.theme.IceBlueSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.NavyDeep
import com.thecorporatedeveloper.rentbillbook.ui.theme.NavyPrimary
import com.thecorporatedeveloper.rentbillbook.ui.theme.SplashBlueDeep
import com.thecorporatedeveloper.rentbillbook.ui.theme.SplashBlueMid
import com.thecorporatedeveloper.rentbillbook.ui.theme.SplashBlueTop
import com.thecorporatedeveloper.rentbillbook.ui.theme.SplashWaveLight
import com.thecorporatedeveloper.rentbillbook.ui.theme.SplashWaveMid
import com.thecorporatedeveloper.rentbillbook.ui.theme.SplashYellowGold
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusGreen
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusGreenDark
import com.thecorporatedeveloper.rentbillbook.ui.theme.SurfaceWhite
import com.thecorporatedeveloper.rentbillbook.ui.theme.TextSecondary

/**
 * Full-bleed dark-to-royal blue wave backdrop matching the Splash Screen reference.
 */
@Composable
fun SplashWaveBackground(modifier: Modifier = Modifier) {
    val splashBlueTop = SplashBlueTop
    val splashBlueMid = SplashBlueMid
    val splashBlueDeep = SplashBlueDeep
    val splashWaveLight = SplashWaveLight
    val splashWaveMid = SplashWaveMid

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        drawRect(
            brush = Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to splashBlueTop,
                    0.50f to splashBlueMid,
                    0.78f to splashBlueTop,
                    1.0f to splashBlueDeep
                )
            )
        )

        // Subtle sweeping upper-left translucent ribbon
        val topWave = Path().apply {
            moveTo(0f, h * 0.28f)
            cubicTo(w * 0.24f, h * 0.16f, w * 0.54f, h * 0.19f, w * 0.78f, 0f)
            lineTo(0f, 0f)
            close()
        }
        drawPath(
            path = topWave,
            brush = Brush.linearGradient(
                colors = listOf(splashWaveLight.copy(alpha = 0.24f), Color.Transparent),
                start = Offset(0f, 0f),
                end = Offset(w * 0.7f, h * 0.3f)
            )
        )

        // Subtle right glow behind the brand/cards
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(splashWaveLight.copy(alpha = 0.26f), Color.Transparent),
                center = Offset(w * 0.85f, h * 0.42f),
                radius = w * 0.65f
            ),
            radius = w * 0.65f,
            center = Offset(w * 0.85f, h * 0.42f)
        )

        // Back rolling horizon hill behind buildings
        val backHill = Path().apply {
            moveTo(0f, h * 0.74f)
            cubicTo(w * 0.28f, h * 0.69f, w * 0.66f, h * 0.77f, w, h * 0.70f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(
            path = backHill,
            brush = Brush.verticalGradient(
                colors = listOf(splashWaveLight.copy(alpha = 0.55f), splashBlueTop),
                startY = h * 0.69f,
                endY = h
            )
        )

        // Foreground deep rolling wave under the buildings
        val frontWave = Path().apply {
            moveTo(0f, h * 0.77f)
            cubicTo(w * 0.30f, h * 0.73f, w * 0.62f, h * 0.83f, w, h * 0.75f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(
            path = frontWave,
            brush = Brush.verticalGradient(
                colors = listOf(splashWaveMid, splashBlueTop, splashBlueDeep),
                startY = h * 0.73f,
                endY = h
            )
        )
    }
}

/**
 * Clean white-to-ice-blue backdrop with soft layered bottom waves matching the Authentication reference.
 */
@Composable
fun AuthWaveBackground(modifier: Modifier = Modifier) {
    val surfaceWhite = SurfaceWhite
    val authBgBottom = AuthBgBottom
    val authWaveSoft = AuthWaveSoft
    val authWaveMid = AuthWaveMid

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        drawRect(
            brush = Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to surfaceWhite,
                    0.68f to surfaceWhite,
                    1.0f to authBgBottom
                )
            )
        )

        val upperWave = Path().apply {
            moveTo(0f, h * 0.84f)
            cubicTo(w * 0.28f, h * 0.79f, w * 0.62f, h * 0.87f, w, h * 0.81f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(
            path = upperWave,
            brush = Brush.verticalGradient(
                colors = listOf(authWaveSoft.copy(alpha = 0.55f), authWaveSoft.copy(alpha = 0.85f)),
                startY = h * 0.79f,
                endY = h
            )
        )

        val lowerWave = Path().apply {
            moveTo(0f, h * 0.89f)
            cubicTo(w * 0.35f, h * 0.84f, w * 0.72f, h * 0.92f, w, h * 0.86f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(
            path = lowerWave,
            brush = Brush.verticalGradient(
                colors = listOf(authWaveMid.copy(alpha = 0.55f), authWaveSoft),
                startY = h * 0.84f,
                endY = h
            )
        )
    }
}

/**
 * Crisp stylized residential apartment & house cluster illustration used on both
 * Splash (dark blue backdrop with clouds) and Authentication (light cloud halo) screens.
 */
@Composable
fun ResidentialBuildingsArtwork(
    darkBackdrop: Boolean,
    modifier: Modifier = Modifier
) {
    val authCloudHalo = AuthCloudHalo
    val iceBlueSurface = IceBlueSurface
    val splashYellowGold = SplashYellowGold
    val brandBlue = BrandBlue
    val navyPrimary = NavyPrimary
    val statusGreenDark = StatusGreenDark
    val statusGreen = StatusGreen

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val groundY = h * 0.88f

        if (!darkBackdrop) {
            // Soft pale-blue cloud/halo backdrop matching Authentication reference
            drawOval(
                color = authCloudHalo,
                topLeft = Offset(w * 0.16f, h * 0.06f),
                size = Size(w * 0.68f, h * 0.78f)
            )
            drawCircle(
                color = authCloudHalo,
                radius = h * 0.25f,
                center = Offset(w * 0.20f, h * 0.64f)
            )
            drawCircle(
                color = authCloudHalo,
                radius = h * 0.23f,
                center = Offset(w * 0.80f, h * 0.66f)
            )
            // Ground strip
            drawRoundRect(
                color = iceBlueSurface,
                topLeft = Offset(w * 0.08f, groundY - h * 0.03f),
                size = Size(w * 0.84f, h * 0.08f),
                cornerRadius = CornerRadius(h * 0.04f, h * 0.04f)
            )
        } else {
            // Soft translucent clouds on dark blue sky matching Splash reference
            val cloudColor = Color.White.copy(alpha = 0.24f)
            drawOval(cloudColor, Offset(w * 0.04f, h * 0.26f), Size(w * 0.20f, h * 0.11f))
            drawOval(cloudColor, Offset(w * 0.08f, h * 0.21f), Size(w * 0.12f, h * 0.10f))
            drawOval(cloudColor, Offset(w * 0.77f, h * 0.22f), Size(w * 0.19f, h * 0.10f))
            drawOval(cloudColor, Offset(w * 0.82f, h * 0.18f), Size(w * 0.11f, h * 0.09f))
        }

        val whiteTowerFace = Color(0xFFF6FAFF)
        val whiteTowerSide = Color(0xFFCEE0FA)
        val blueTowerFace = Color(0xFF1E70E8)
        val blueTowerSide = Color(0xFF144DB8)
        val windowBlue = Color(0xFF4A94F6)
        val windowWarm = splashYellowGold

        // 1. Tall central white apartment tower (back-center)
        val tallLeft = w * 0.43f
        val tallTop = h * 0.14f
        val tallW = w * 0.17f
        val tallH = groundY - tallTop
        drawRoundRect(
            color = whiteTowerFace,
            topLeft = Offset(tallLeft, tallTop),
            size = Size(tallW, tallH),
            cornerRadius = CornerRadius(4f, 4f)
        )
        drawRect(
            color = whiteTowerSide,
            topLeft = Offset(tallLeft + tallW * 0.66f, tallTop),
            size = Size(tallW * 0.34f, tallH)
        )
        // Windows on tall white tower
        for (r in 0..4) {
            for (c in 0..1) {
                drawRoundRect(
                    color = windowBlue,
                    topLeft = Offset(tallLeft + tallW * (0.14f + c * 0.24f), tallTop + tallH * (0.09f + r * 0.14f)),
                    size = Size(tallW * 0.16f, tallH * 0.085f),
                    cornerRadius = CornerRadius(2f, 2f)
                )
            }
        }

        // 2. Right medium apartment building
        val rightLeft = w * 0.62f
        val rightTop = h * 0.36f
        val rightW = w * 0.15f
        val rightH = groundY - rightTop
        drawRoundRect(
            color = whiteTowerFace,
            topLeft = Offset(rightLeft, rightTop),
            size = Size(rightW, rightH),
            cornerRadius = CornerRadius(4f, 4f)
        )
        drawRect(
            color = whiteTowerSide,
            topLeft = Offset(rightLeft + rightW * 0.66f, rightTop),
            size = Size(rightW * 0.34f, rightH)
        )
        for (r in 0..3) {
            for (c in 0..1) {
                drawRoundRect(
                    color = windowBlue,
                    topLeft = Offset(rightLeft + rightW * (0.14f + c * 0.24f), rightTop + rightH * (0.12f + r * 0.19f)),
                    size = Size(rightW * 0.16f, rightH * 0.11f),
                    cornerRadius = CornerRadius(2f, 2f)
                )
            }
        }

        // 3. Left blue residential building with glowing yellow windows
        val leftBldgX = w * 0.24f
        val leftBldgTop = h * 0.34f
        val leftBldgW = w * 0.21f
        val leftBldgH = groundY - leftBldgTop
        drawRoundRect(
            color = blueTowerFace,
            topLeft = Offset(leftBldgX, leftBldgTop),
            size = Size(leftBldgW, leftBldgH),
            cornerRadius = CornerRadius(4f, 4f)
        )
        drawRect(
            color = blueTowerSide,
            topLeft = Offset(leftBldgX + leftBldgW * 0.72f, leftBldgTop),
            size = Size(leftBldgW * 0.28f, leftBldgH)
        )
        // Roof cap
        drawRoundRect(
            color = Color(0xFF4CA2FF),
            topLeft = Offset(leftBldgX - 3f, leftBldgTop - 5f),
            size = Size(leftBldgW + 6f, 7f),
            cornerRadius = CornerRadius(3f, 3f)
        )
        // Warm yellow windows
        for (r in 0..3) {
            for (c in 0..2) {
                val isLit = (r + c) % 2 == 0
                drawRoundRect(
                    color = if (isLit) windowWarm else Color(0xFF93C5FD),
                    topLeft = Offset(leftBldgX + leftBldgW * (0.10f + c * 0.20f), leftBldgTop + leftBldgH * (0.12f + r * 0.19f)),
                    size = Size(leftBldgW * 0.13f, leftBldgH * 0.11f),
                    cornerRadius = CornerRadius(2f, 2f)
                )
            }
        }

        // 4. Foreground pitched-roof cozy house (center)
        val houseX = w * 0.42f
        val houseW = w * 0.23f
        val houseH = h * 0.27f
        val houseTop = groundY - houseH
        // House body
        drawRect(
            color = Color.White,
            topLeft = Offset(houseX, houseTop),
            size = Size(houseW, houseH)
        )
        drawRect(
            color = iceBlueSurface,
            topLeft = Offset(houseX + houseW * 0.72f, houseTop),
            size = Size(houseW * 0.28f, houseH)
        )
        // Pitched royal-blue roof
        val roofPath = Path().apply {
            moveTo(houseX - w * 0.025f, houseTop + 2f)
            lineTo(houseX + houseW * 0.50f, houseTop - h * 0.15f)
            lineTo(houseX + houseW + w * 0.025f, houseTop + 2f)
            close()
        }
        drawPath(
            path = roofPath,
            brush = Brush.verticalGradient(
                colors = listOf(brandBlue, navyPrimary),
                startY = houseTop - h * 0.15f,
                endY = houseTop + 2f
            )
        )
        // Golden front door
        drawRoundRect(
            color = windowWarm,
            topLeft = Offset(houseX + houseW * 0.41f, groundY - houseH * 0.54f),
            size = Size(houseW * 0.18f, houseH * 0.54f),
            cornerRadius = CornerRadius(3f, 3f)
        )
        // Side windows on house
        drawRoundRect(
            color = windowBlue,
            topLeft = Offset(houseX + houseW * 0.14f, houseTop + houseH * 0.26f),
            size = Size(houseW * 0.17f, houseH * 0.28f),
            cornerRadius = CornerRadius(2f, 2f)
        )
        drawRoundRect(
            color = windowBlue,
            topLeft = Offset(houseX + houseW * 0.68f, houseTop + houseH * 0.26f),
            size = Size(houseW * 0.16f, houseH * 0.28f),
            cornerRadius = CornerRadius(2f, 2f)
        )

        // 5. Lush layered green trees & bushes on left and right
        val trunkColor = Color(0xFF785334)
        // Left tree
        drawRect(trunkColor, Offset(w * 0.165f, groundY - h * 0.18f), Size(w * 0.022f, h * 0.18f))
        drawCircle(statusGreenDark, radius = h * 0.13f, center = Offset(w * 0.176f, groundY - h * 0.22f))
        drawCircle(statusGreen, radius = h * 0.105f, center = Offset(w * 0.162f, groundY - h * 0.25f))
        drawCircle(Color(0xFF4ADE80), radius = h * 0.075f, center = Offset(w * 0.15f, groundY - h * 0.27f))
        // Left foreground bush
        drawCircle(statusGreenDark, radius = h * 0.075f, center = Offset(w * 0.23f, groundY - h * 0.04f))
        drawCircle(statusGreen, radius = h * 0.06f, center = Offset(w * 0.27f, groundY - h * 0.03f))

        // Right tree
        drawRect(trunkColor, Offset(w * 0.79f, groundY - h * 0.15f), Size(w * 0.02f, h * 0.15f))
        drawCircle(statusGreenDark, radius = h * 0.11f, center = Offset(w * 0.80f, groundY - h * 0.18f))
        drawCircle(statusGreen, radius = h * 0.085f, center = Offset(w * 0.79f, groundY - h * 0.20f))
        drawCircle(Color(0xFF4ADE80), radius = h * 0.06f, center = Offset(w * 0.78f, groundY - h * 0.22f))
        // Right foreground bush
        drawCircle(statusGreen, radius = h * 0.065f, center = Offset(w * 0.73f, groundY - h * 0.035f))
    }
}

/**
 * Stylized semi-transparent blue/white apartment skyline illustration for the
 * Property Details dark-blue gradient header (matching reference image 2).
 */
@Composable
fun HeaderBuildingsArtwork(modifier: Modifier = Modifier) {
    val splashBlueMid = SplashBlueMid
    val brandBlue = BrandBlue

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val baseY = h * 0.98f

        // Left smaller building
        drawRoundRect(
            color = Color.White.copy(alpha = 0.28f),
            topLeft = Offset(w * 0.06f, h * 0.46f),
            size = Size(w * 0.22f, baseY - h * 0.46f),
            cornerRadius = CornerRadius(4f, 4f)
        )
        for (r in 0..2) {
            drawRect(
                color = splashBlueMid.copy(alpha = 0.55f),
                topLeft = Offset(w * 0.11f, h * (0.54f + r * 0.13f)),
                size = Size(w * 0.05f, h * 0.07f)
            )
            drawRect(
                color = splashBlueMid.copy(alpha = 0.55f),
                topLeft = Offset(w * 0.19f, h * (0.54f + r * 0.13f)),
                size = Size(w * 0.05f, h * 0.07f)
            )
        }

        // Tall central white-blue tower
        drawRoundRect(
            color = Color.White.copy(alpha = 0.86f),
            topLeft = Offset(w * 0.30f, h * 0.14f),
            size = Size(w * 0.32f, baseY - h * 0.14f),
            cornerRadius = CornerRadius(5f, 5f)
        )
        drawRect(
            color = Color(0xFF9EC5FE).copy(alpha = 0.85f),
            topLeft = Offset(w * 0.51f, h * 0.14f),
            size = Size(w * 0.11f, baseY - h * 0.14f)
        )
        for (r in 0..4) {
            for (c in 0..1) {
                drawRoundRect(
                    color = brandBlue.copy(alpha = 0.78f),
                    topLeft = Offset(w * (0.34f + c * 0.085f), h * (0.22f + r * 0.135f)),
                    size = Size(w * 0.055f, h * 0.08f),
                    cornerRadius = CornerRadius(2f, 2f)
                )
            }
        }

        // Right foreground modern block
        drawRoundRect(
            color = Color(0xFFD6E8FF).copy(alpha = 0.90f),
            topLeft = Offset(w * 0.64f, h * 0.38f),
            size = Size(w * 0.30f, baseY - h * 0.38f),
            cornerRadius = CornerRadius(5f, 5f)
        )
        drawRect(
            color = Color(0xFF7CB2FC).copy(alpha = 0.80f),
            topLeft = Offset(w * 0.83f, h * 0.38f),
            size = Size(w * 0.11f, baseY - h * 0.38f)
        )
        for (r in 0..2) {
            for (c in 0..1) {
                drawRoundRect(
                    color = brandBlue.copy(alpha = 0.72f),
                    topLeft = Offset(w * (0.68f + c * 0.075f), h * (0.48f + r * 0.15f)),
                    size = Size(w * 0.05f, h * 0.09f),
                    cornerRadius = CornerRadius(2f, 2f)
                )
            }
        }
    }
}

/**
 * Official 4-color Google "G" emblem drawn crisply in Compose Canvas for the Continue with Google button.
 */
@Composable
fun GoogleColorGLogo(size: Dp = 22.dp, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(size)) {
        val stroke = this.size.minDimension * 0.21f
        val inset = stroke / 2f
        val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
        val topLeft = Offset(inset, inset)

        // Red top arc
        drawArc(
            color = Color(0xFFEA4335),
            startAngle = -145f,
            sweepAngle = 100f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Butt)
        )
        // Yellow left arc
        drawArc(
            color = Color(0xFFFBBC05),
            startAngle = 140f,
            sweepAngle = 78f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Butt)
        )
        // Green bottom arc
        drawArc(
            color = Color(0xFF34A853),
            startAngle = 42f,
            sweepAngle = 102f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Butt)
        )
        // Blue right-bottom arc
        drawArc(
            color = Color(0xFF4285F4),
            startAngle = -8f,
            sweepAngle = 54f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Butt)
        )
        // Blue horizontal crossbar of G
        drawLine(
            color = Color(0xFF4285F4),
            start = Offset(this.size.width * 0.50f, this.size.height * 0.50f),
            end = Offset(this.size.width - inset, this.size.height * 0.50f),
            strokeWidth = stroke,
            cap = StrokeCap.Butt
        )
    }
}

/**
 * Shared Version Pill (using actual BuildConfig.VERSION_NAME) + Developer footer
 * matching both Splash (darkMode = true) and Authentication (darkMode = false) references.
 */
@Composable
fun VersionAndDeveloperFooter(
    darkMode: Boolean,
    versionTag: String = "app_version_pill",
    footerTag: String = "developer_footer_text",
    modifier: Modifier = Modifier
) {
    val lineColor = if (darkMode) Color.White.copy(alpha = 0.24f) else BrandBlue.copy(alpha = 0.18f)
    val pillBg = if (darkMode) Color.White.copy(alpha = 0.12f) else AuthWaveSoft
    val pillBorder = if (darkMode) Color.White.copy(alpha = 0.26f) else BrandBlue.copy(alpha = 0.20f)
    val pillText = if (darkMode) Color.White else NavyPrimary
    val mutedFooter = if (darkMode) Color.White.copy(alpha = 0.80f) else TextSecondary
    val boldFooter = if (darkMode) Color.White else NavyDeep

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            HorizontalDivider(
                modifier = Modifier.weight(1f),
                thickness = 1.dp,
                color = lineColor
            )
            Spacer(Modifier.width(12.dp))
            Surface(
                shape = RoundedCornerShape(50),
                color = pillBg,
                border = BorderStroke(1.dp, pillBorder),
                modifier = Modifier.testTag(versionTag)
            ) {
                Text(
                    text = stringResource(R.string.app_version_tag, BuildConfig.VERSION_NAME),
                    style = MaterialTheme.typography.labelMedium,
                    color = pillText,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 5.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            HorizontalDivider(
                modifier = Modifier.weight(1f),
                thickness = 1.dp,
                color = lineColor
            )
        }

        Spacer(Modifier.height(10.dp))

        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(color = mutedFooter, fontWeight = FontWeight.Normal)) {
                    append(stringResource(R.string.footer_developed_by))
                    append(" ")
                }
                withStyle(SpanStyle(color = boldFooter, fontWeight = FontWeight.Bold)) {
                    append(stringResource(R.string.footer_developer_name))
                }
            },
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.testTag(footerTag)
        )
    }
}
