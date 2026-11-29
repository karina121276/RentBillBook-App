package com.thecorporatedeveloper.rentbillbook.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils

enum class ThemeMode(val storageKey: String, val displayLabel: String) {
    LIGHT("light", "Light Mode"),
    DARK("dark", "Dark Mode"),
    SYSTEM("system", "System Default");

    companion object {
        fun fromStorageKey(key: String?): ThemeMode {
            return entries.firstOrNull { it.storageKey.equals(key, ignoreCase = true) } ?: LIGHT
        }
    }
}

data class ThemePreset(
    val id: String,
    val name: String,
    val primaryArgb: Long,
    val secondaryArgb: Long
)

object ThemeDefaults {
    const val DEFAULT_PRESET_ID = "rentbillbook_blue"
    const val CUSTOM_PRESET_ID = "custom"
    const val DEFAULT_PRIMARY_ARGB = 0xFF142F6EL
    const val DEFAULT_SECONDARY_ARGB = 0xFF2563EBL
}

object ThemePresets {
    val all: List<ThemePreset> = listOf(
        ThemePreset(
            id = ThemeDefaults.DEFAULT_PRESET_ID,
            name = "RentBillBook Blue",
            primaryArgb = ThemeDefaults.DEFAULT_PRIMARY_ARGB,
            secondaryArgb = ThemeDefaults.DEFAULT_SECONDARY_ARGB
        ),
        ThemePreset(
            id = "ocean_blue",
            name = "Ocean Blue",
            primaryArgb = 0xFF0369A1L,
            secondaryArgb = 0xFF0EA5E9L
        ),
        ThemePreset(
            id = "emerald_green",
            name = "Emerald Green",
            primaryArgb = 0xFF047857L,
            secondaryArgb = 0xFF10B981L
        ),
        ThemePreset(
            id = "royal_purple",
            name = "Royal Purple",
            primaryArgb = 0xFF5B21B6L,
            secondaryArgb = 0xFF8B5CF6L
        ),
        ThemePreset(
            id = "sunset_orange",
            name = "Sunset Orange",
            primaryArgb = 0xFFC2410CL,
            secondaryArgb = 0xFFF97316L
        ),
        ThemePreset(
            id = "rose_pink",
            name = "Rose Pink",
            primaryArgb = 0xFFBE185DL,
            secondaryArgb = 0xFFF43F5EL
        ),
        ThemePreset(
            id = "teal",
            name = "Teal",
            primaryArgb = 0xFF0F766EL,
            secondaryArgb = 0xFF14B8A6L
        )
    )

    val quickSwatches: List<Long> = listOf(
        0xFF142F6EL,
        0xFF2563EBL,
        0xFF0369A1L,
        0xFF0EA5E9L,
        0xFF047857L,
        0xFF10B981L,
        0xFF5B21B6L,
        0xFF8B5CF6L,
        0xFFC2410CL,
        0xFFF97316L,
        0xFFBE185DL,
        0xFFF43F5EL,
        0xFF0F766EL,
        0xFF14B8A6L,
        0xFF334155L
    )

    fun findById(id: String?): ThemePreset? = all.firstOrNull { it.id == id }

    fun matchingPresetId(primaryArgb: Long, secondaryArgb: Long): String {
        return all.firstOrNull {
            (it.primaryArgb and 0xFFFFFFFFL) == (primaryArgb and 0xFFFFFFFFL) &&
                (it.secondaryArgb and 0xFFFFFFFFL) == (secondaryArgb and 0xFFFFFFFFL)
        }?.id ?: ThemeDefaults.CUSTOM_PRESET_ID
    }
}

object ThemeColorMath {
    fun parseHexColorOrNull(raw: String): Long? {
        val cleaned = raw.trim().removePrefix("#").uppercase()
        if (cleaned.length != 6 && cleaned.length != 8) return null
        if (!cleaned.all { it in '0'..'9' || it in 'A'..'F' }) return null
        val fullHex = if (cleaned.length == 6) "FF$cleaned" else cleaned
        return fullHex.toLongOrNull(16)
    }

    fun formatHex(argb: Long): String {
        val rgb = (argb and 0xFFFFFFL).toInt()
        return String.format("#%06X", rgb)
    }

    fun argbToColor(argb: Long): Color = Color(argb.toInt())

    fun colorToArgbLong(color: Color): Long = color.toArgb().toLong() and 0xFFFFFFFFL

    fun contrastingContentColor(background: Color): Color {
        val bg = background.toArgb()
        val whiteContrast = ColorUtils.calculateContrast(android.graphics.Color.WHITE, bg)
        val darkInk = Color(0xFF0B1220)
        val darkContrast = ColorUtils.calculateContrast(darkInk.toArgb(), bg)
        return if (whiteContrast >= darkContrast) Color.White else darkInk
    }

    fun ensureReadableTextOrIcon(
        color: Color,
        surface: Color,
        isDark: Boolean,
        minContrast: Double = 4.5
    ): Color {
        val surfaceInt = surface.toArgb()
        var candidateInt = color.toArgb()
        if (ColorUtils.calculateContrast(candidateInt, surfaceInt) >= minContrast) {
            return color
        }
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(candidateInt, hsl)
        if (isDark && hsl[1] < 0.35f) {
            hsl[1] = 0.50f
        }
        for (step in 1..20) {
            hsl[2] = if (isDark) {
                (hsl[2] + 0.04f).coerceAtMost(0.92f)
            } else {
                (hsl[2] - 0.04f).coerceAtLeast(0.14f)
            }
            candidateInt = ColorUtils.HSLToColor(hsl)
            if (ColorUtils.calculateContrast(candidateInt, surfaceInt) >= minContrast) {
                return Color(candidateInt)
            }
        }
        return Color(candidateInt)
    }

    fun adaptButtonFillForMode(color: Color, isDark: Boolean): Color {
        if (!isDark) return color
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(color.toArgb(), hsl)
        if (hsl[2] < 0.48f) {
            hsl[2] = 0.56f
            hsl[1] = hsl[1].coerceAtLeast(0.55f)
        } else if (hsl[2] > 0.78f) {
            hsl[2] = 0.68f
        }
        return Color(ColorUtils.HSLToColor(hsl))
    }

    fun blend(base: Color, overlay: Color, ratio: Float): Color {
        return Color(ColorUtils.blendARGB(base.toArgb(), overlay.toArgb(), ratio.coerceIn(0f, 1f)))
    }
}
