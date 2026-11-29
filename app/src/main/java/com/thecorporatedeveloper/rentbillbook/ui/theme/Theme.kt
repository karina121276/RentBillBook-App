package com.thecorporatedeveloper.rentbillbook.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class RbbThemeColors(
    val isDark: Boolean,
    val rawPrimary: Color,
    val rawSecondary: Color,
    val navyPrimary: Color,
    val navyDeep: Color,
    val navyContainer: Color,
    val brandBlue: Color,
    val brandGold: Color,
    val screenBackground: Color,
    val surfaceWhite: Color,
    val surfaceElevated: Color,
    val softBeige: Color,
    val iceBlueSurface: Color,
    val lightBlueCard: Color,
    val softGreenSurface: Color,
    val softOrangeSurface: Color,
    val softRedSurface: Color,
    val softPurpleSurface: Color,
    val statusGreen: Color,
    val statusGreenDark: Color,
    val statusOrange: Color,
    val statusRed: Color,
    val statusPurple: Color,
    val infoBlue: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val borderSubtle: Color,
    val dividerLight: Color,
    val settingsSkyTop: Color,
    val settingsSkyBottom: Color,
    val settingsDangerBorder: Color,
    val settingsAmberSurface: Color,
    val settingsAmberBorder: Color,
    val settingsGreenBorder: Color,
    val settingsBlueBorder: Color,
    val settingsGearLight: Color,
    val settingsGearMid: Color,
    val settingsGearDark: Color,
    val splashBlueTop: Color,
    val splashBlueMid: Color,
    val splashBlueDeep: Color,
    val splashWaveLight: Color,
    val splashWaveMid: Color,
    val splashYellowGold: Color,
    val authBgBottom: Color,
    val authWaveSoft: Color,
    val authWaveMid: Color,
    val authCloudHalo: Color,
    val propHeaderTop: Color,
    val propHeaderMid: Color,
    val propHeaderBottom: Color,
    val propertySheetBg: Color
)

fun buildRbbThemeColors(
    isDark: Boolean,
    primaryArgb: Long = ThemeDefaults.DEFAULT_PRIMARY_ARGB,
    secondaryArgb: Long = ThemeDefaults.DEFAULT_SECONDARY_ARGB
): RbbThemeColors {
    val rawPrimary = ThemeColorMath.argbToColor(primaryArgb)
    val rawSecondary = ThemeColorMath.argbToColor(secondaryArgb)
    val isDefaultBrand = (primaryArgb and 0xFFFFFFFFL) == ThemeDefaults.DEFAULT_PRIMARY_ARGB &&
        (secondaryArgb and 0xFFFFFFFFL) == ThemeDefaults.DEFAULT_SECONDARY_ARGB

    if (!isDark) {
        val bg = Color(0xFFF7F9FC)
        val surface = Color(0xFFFFFFFF)
        val primarySafe = if (isDefaultBrand) Color(0xFF142F6E) else ThemeColorMath.ensureReadableTextOrIcon(rawPrimary, surface, isDark = false, minContrast = 4.5)
        val secondarySafe = if (isDefaultBrand) Color(0xFF2563EB) else ThemeColorMath.ensureReadableTextOrIcon(rawSecondary, surface, isDark = false, minContrast = 3.2)
        val container = if (isDefaultBrand) Color(0xFFE7EEFF) else ThemeColorMath.blend(surface, rawPrimary, 0.12f)
        val ice = if (isDefaultBrand) Color(0xFFEEF4FF) else ThemeColorMath.blend(surface, rawSecondary, 0.08f)
        val lightCard = if (isDefaultBrand) Color(0xFFEAF2FF) else ThemeColorMath.blend(surface, rawSecondary, 0.11f)
        val blueBorder = if (isDefaultBrand) Color(0xFFC8DCFA) else ThemeColorMath.blend(surface, rawSecondary, 0.24f)

        return RbbThemeColors(
            isDark = false,
            rawPrimary = rawPrimary,
            rawSecondary = rawSecondary,
            navyPrimary = primarySafe,
            navyDeep = ThemeColorMath.blend(rawPrimary, Color(0xFF071330), 0.35f),
            navyContainer = container,
            brandBlue = secondarySafe,
            brandGold = Color(0xFFD99B26),
            screenBackground = bg,
            surfaceWhite = surface,
            surfaceElevated = Color(0xFFF8FBFF),
            softBeige = Color(0xFFFBF6EC),
            iceBlueSurface = ice,
            lightBlueCard = lightCard,
            softGreenSurface = Color(0xFFE9FBF0),
            softOrangeSurface = Color(0xFFFFF4E5),
            softRedSurface = Color(0xFFFEECEC),
            softPurpleSurface = Color(0xFFF3EEFF),
            statusGreen = Color(0xFF16A34A),
            statusGreenDark = Color(0xFF15803D),
            statusOrange = Color(0xFFD97706),
            statusRed = Color(0xFFDC2626),
            statusPurple = Color(0xFF7C3AED),
            infoBlue = Color(0xFF2563EB),
            textPrimary = Color(0xFF0F1E42),
            textSecondary = Color(0xFF5A6782),
            textMuted = Color(0xFF8894AC),
            borderSubtle = Color(0xFFE2E8F4),
            dividerLight = Color(0xFFEEF2F8),
            settingsSkyTop = if (isDefaultBrand) Color(0xFFEAF3FF) else ThemeColorMath.blend(surface, rawSecondary, 0.10f),
            settingsSkyBottom = bg,
            settingsDangerBorder = Color(0xFFF5B7B7),
            settingsAmberSurface = Color(0xFFFFF7E8),
            settingsAmberBorder = Color(0xFFF3DDB0),
            settingsGreenBorder = Color(0xFFBCE6CC),
            settingsBlueBorder = blueBorder,
            settingsGearLight = ThemeColorMath.blend(rawSecondary, Color.White, 0.35f),
            settingsGearMid = rawSecondary,
            settingsGearDark = rawPrimary,
            splashBlueTop = if (isDefaultBrand) Color(0xFF062C88) else ThemeColorMath.blend(rawPrimary, Color(0xFF041438), 0.25f),
            splashBlueMid = if (isDefaultBrand) Color(0xFF0B46C2) else rawPrimary,
            splashBlueDeep = if (isDefaultBrand) Color(0xFF052474) else ThemeColorMath.blend(rawPrimary, Color.Black, 0.35f),
            splashWaveLight = if (isDefaultBrand) Color(0xFF2882F5) else rawSecondary,
            splashWaveMid = if (isDefaultBrand) Color(0xFF145AD6) else ThemeColorMath.blend(rawPrimary, rawSecondary, 0.5f),
            splashYellowGold = Color(0xFFFACC15),
            authBgBottom = if (isDefaultBrand) Color(0xFFF1F7FF) else ThemeColorMath.blend(surface, rawSecondary, 0.06f),
            authWaveSoft = if (isDefaultBrand) Color(0xFFDCEBFF) else ThemeColorMath.blend(surface, rawSecondary, 0.16f),
            authWaveMid = if (isDefaultBrand) Color(0xFFC7DFFE) else ThemeColorMath.blend(surface, rawSecondary, 0.24f),
            authCloudHalo = if (isDefaultBrand) Color(0xFFE7F1FF) else ThemeColorMath.blend(surface, rawSecondary, 0.12f),
            propHeaderTop = if (isDefaultBrand) Color(0xFF09369A) else rawPrimary,
            propHeaderMid = if (isDefaultBrand) Color(0xFF1352C4) else ThemeColorMath.blend(rawPrimary, rawSecondary, 0.55f),
            propHeaderBottom = if (isDefaultBrand) Color(0xFF0A3088) else ThemeColorMath.blend(rawPrimary, Color.Black, 0.22f),
            propertySheetBg = if (isDefaultBrand) Color(0xFFF5F8FE) else bg
        )
    } else {
        // Premium dark charcoal & deep navy surface hierarchy (not an inverted light theme)
        val bg = Color(0xFF0B1220)
        val surface = Color(0xFF141E30)
        val elevated = Color(0xFF1B273D)
        val primaryAccent = ThemeColorMath.ensureReadableTextOrIcon(rawPrimary, surface, isDark = true, minContrast = 5.2)
        val secondaryAccent = ThemeColorMath.ensureReadableTextOrIcon(rawSecondary, surface, isDark = true, minContrast = 4.5)
        val container = ThemeColorMath.blend(surface, rawPrimary, 0.28f)
        val ice = ThemeColorMath.blend(surface, rawSecondary, 0.16f)
        val lightCard = ThemeColorMath.blend(elevated, rawSecondary, 0.20f)
        val border = Color(0xFF2A3955)
        val divider = Color(0xFF22304A)

        return RbbThemeColors(
            isDark = true,
            rawPrimary = rawPrimary,
            rawSecondary = rawSecondary,
            navyPrimary = primaryAccent,
            navyDeep = ThemeColorMath.blend(rawPrimary, Color(0xFF060B16), 0.45f),
            navyContainer = container,
            brandBlue = secondaryAccent,
            brandGold = Color(0xFFF59E0B),
            screenBackground = bg,
            surfaceWhite = surface,
            surfaceElevated = elevated,
            softBeige = Color(0xFF282116),
            iceBlueSurface = ice,
            lightBlueCard = lightCard,
            softGreenSurface = Color(0xFF122F22),
            softOrangeSurface = Color(0xFF332312),
            softRedSurface = Color(0xFF36181E),
            softPurpleSurface = Color(0xFF251B3C),
            // Semantic colours preserved cleanly on dark surfaces
            statusGreen = Color(0xFF4ADE80),
            statusGreenDark = Color(0xFF22C55E),
            statusOrange = Color(0xFFFBBF24),
            statusRed = Color(0xFFF87171),
            statusPurple = Color(0xFFA78BFA),
            infoBlue = Color(0xFF60A5FA),
            textPrimary = Color(0xFFF1F5F9),
            textSecondary = Color(0xFFB3C2DA),
            textMuted = Color(0xFF8395B3),
            borderSubtle = border,
            dividerLight = divider,
            settingsSkyTop = ThemeColorMath.blend(bg, rawSecondary, 0.18f),
            settingsSkyBottom = bg,
            settingsDangerBorder = Color(0xFF7F2D35),
            settingsAmberSurface = Color(0xFF312414),
            settingsAmberBorder = Color(0xFF6B4E23),
            settingsGreenBorder = Color(0xFF1F5D3F),
            settingsBlueBorder = ThemeColorMath.blend(border, rawSecondary, 0.35f),
            settingsGearLight = secondaryAccent,
            settingsGearMid = ThemeColorMath.adaptButtonFillForMode(rawSecondary, isDark = true),
            settingsGearDark = ThemeColorMath.adaptButtonFillForMode(rawPrimary, isDark = true),
            splashBlueTop = if (isDefaultBrand) Color(0xFF071B4F) else ThemeColorMath.blend(bg, rawPrimary, 0.55f),
            splashBlueMid = if (isDefaultBrand) Color(0xFF0D2D7A) else ThemeColorMath.blend(surface, rawPrimary, 0.65f),
            splashBlueDeep = Color(0xFF040E29),
            splashWaveLight = secondaryAccent,
            splashWaveMid = ThemeColorMath.blend(surface, rawSecondary, 0.55f),
            splashYellowGold = Color(0xFFFACC15),
            authBgBottom = bg,
            authWaveSoft = ThemeColorMath.blend(surface, rawSecondary, 0.18f),
            authWaveMid = ThemeColorMath.blend(surface, rawSecondary, 0.28f),
            authCloudHalo = ThemeColorMath.blend(surface, rawSecondary, 0.14f),
            propHeaderTop = if (isDefaultBrand) Color(0xFF0B2561) else ThemeColorMath.blend(bg, rawPrimary, 0.62f),
            propHeaderMid = if (isDefaultBrand) Color(0xFF143C91) else ThemeColorMath.blend(surface, rawSecondary, 0.52f),
            propHeaderBottom = if (isDefaultBrand) Color(0xFF091D4D) else ThemeColorMath.blend(bg, rawPrimary, 0.45f),
            propertySheetBg = bg
        )
    }
}

fun buildMaterialColorScheme(colors: RbbThemeColors): ColorScheme {
    val primaryFill = ThemeColorMath.adaptButtonFillForMode(colors.rawPrimary, colors.isDark)
    val onPrimaryFill = ThemeColorMath.contrastingContentColor(primaryFill)
    val secondaryFill = ThemeColorMath.adaptButtonFillForMode(colors.rawSecondary, colors.isDark)
    val onSecondaryFill = ThemeColorMath.contrastingContentColor(secondaryFill)

    return if (colors.isDark) {
        darkColorScheme(
            primary = primaryFill,
            onPrimary = onPrimaryFill,
            primaryContainer = colors.navyContainer,
            onPrimaryContainer = colors.textPrimary,
            secondary = secondaryFill,
            onSecondary = onSecondaryFill,
            secondaryContainer = colors.iceBlueSurface,
            onSecondaryContainer = colors.textPrimary,
            tertiary = colors.brandGold,
            onTertiary = Color(0xFF1A1204),
            tertiaryContainer = colors.softBeige,
            onTertiaryContainer = colors.textPrimary,
            background = colors.screenBackground,
            onBackground = colors.textPrimary,
            surface = colors.surfaceWhite,
            onSurface = colors.textPrimary,
            surfaceVariant = colors.surfaceElevated,
            onSurfaceVariant = colors.textSecondary,
            surfaceContainerLowest = colors.screenBackground,
            surfaceContainerLow = colors.surfaceWhite,
            surfaceContainer = colors.surfaceWhite,
            surfaceContainerHigh = colors.surfaceElevated,
            surfaceContainerHighest = colors.lightBlueCard,
            outline = colors.borderSubtle,
            outlineVariant = colors.dividerLight,
            error = colors.statusRed,
            onError = Color(0xFF28080A),
            errorContainer = colors.softRedSurface,
            onErrorContainer = colors.statusRed
        )
    } else {
        lightColorScheme(
            primary = primaryFill,
            onPrimary = onPrimaryFill,
            primaryContainer = colors.navyContainer,
            onPrimaryContainer = colors.navyDeep,
            secondary = secondaryFill,
            onSecondary = onSecondaryFill,
            secondaryContainer = colors.iceBlueSurface,
            onSecondaryContainer = colors.navyPrimary,
            tertiary = colors.brandGold,
            onTertiary = Color.White,
            tertiaryContainer = colors.softBeige,
            onTertiaryContainer = colors.textPrimary,
            background = colors.screenBackground,
            onBackground = colors.textPrimary,
            surface = colors.surfaceWhite,
            onSurface = colors.textPrimary,
            surfaceVariant = colors.iceBlueSurface,
            onSurfaceVariant = colors.textSecondary,
            surfaceContainerLowest = colors.surfaceWhite,
            surfaceContainerLow = colors.screenBackground,
            surfaceContainer = colors.surfaceElevated,
            surfaceContainerHigh = colors.iceBlueSurface,
            surfaceContainerHighest = colors.lightBlueCard,
            outline = colors.borderSubtle,
            outlineVariant = colors.dividerLight,
            error = colors.statusRed,
            onError = Color.White,
            errorContainer = colors.softRedSurface,
            onErrorContainer = colors.statusRed
        )
    }
}

val LocalRbbColors = staticCompositionLocalOf {
    buildRbbThemeColors(
        isDark = false,
        primaryArgb = ThemeDefaults.DEFAULT_PRIMARY_ARGB,
        secondaryArgb = ThemeDefaults.DEFAULT_SECONDARY_ARGB
    )
}

object RbbTheme {
    val colors: RbbThemeColors
        @Composable
        @ReadOnlyComposable
        get() = LocalRbbColors.current
}

val RentBillBookShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun RentBillBookTheme(
    themeMode: ThemeMode = ThemeMode.LIGHT,
    primaryArgb: Long = ThemeDefaults.DEFAULT_PRIMARY_ARGB,
    secondaryArgb: Long = ThemeDefaults.DEFAULT_SECONDARY_ARGB,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val isDark = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> systemDark
    }
    val rbbColors = remember(isDark, primaryArgb, secondaryArgb) {
        buildRbbThemeColors(
            isDark = isDark,
            primaryArgb = primaryArgb,
            secondaryArgb = secondaryArgb
        )
    }
    val colorScheme = remember(rbbColors) {
        buildMaterialColorScheme(rbbColors)
    }

    CompositionLocalProvider(LocalRbbColors provides rbbColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = RentBillBookTypography,
            shapes = RentBillBookShapes,
            content = content
        )
    }
}
