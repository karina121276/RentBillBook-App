package com.thecorporatedeveloper.rentbillbook.feature.settings

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.thecorporatedeveloper.rentbillbook.R
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbOutlinedButton
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbPrimaryButton
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookUiState
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookViewModel
import com.thecorporatedeveloper.rentbillbook.ui.theme.BorderSubtle
import com.thecorporatedeveloper.rentbillbook.ui.theme.BrandBlue
import com.thecorporatedeveloper.rentbillbook.ui.theme.IceBlueSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.LightBlueCard
import com.thecorporatedeveloper.rentbillbook.ui.theme.NavyPrimary
import com.thecorporatedeveloper.rentbillbook.ui.theme.RbbTheme
import com.thecorporatedeveloper.rentbillbook.ui.theme.RentBillBookTheme
import com.thecorporatedeveloper.rentbillbook.ui.theme.ScreenBackground
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftGreenSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftOrangeSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftPurpleSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftRedSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusGreen
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusOrange
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusPurple
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusRed
import com.thecorporatedeveloper.rentbillbook.ui.theme.SurfaceElevated
import com.thecorporatedeveloper.rentbillbook.ui.theme.SurfaceWhite
import com.thecorporatedeveloper.rentbillbook.ui.theme.TextMuted
import com.thecorporatedeveloper.rentbillbook.ui.theme.TextPrimary
import com.thecorporatedeveloper.rentbillbook.ui.theme.TextSecondary
import com.thecorporatedeveloper.rentbillbook.ui.theme.ThemeColorMath
import com.thecorporatedeveloper.rentbillbook.ui.theme.ThemeDefaults
import com.thecorporatedeveloper.rentbillbook.ui.theme.ThemeMode
import com.thecorporatedeveloper.rentbillbook.ui.theme.ThemePreset
import com.thecorporatedeveloper.rentbillbook.ui.theme.ThemePresets

private enum class EditingColorTarget {
    PRIMARY,
    SECONDARY
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ThemeAppearanceScreen(
    state: RentBillBookUiState,
    viewModel: RentBillBookViewModel,
    onBack: () -> Unit
) {
    val prefs = state.securityPrefs

    var draftMode by remember { mutableStateOf(prefs.themeMode) }
    var draftPrimaryArgb by remember { mutableLongStateOf(prefs.themePrimaryArgb) }
    var draftSecondaryArgb by remember { mutableLongStateOf(prefs.themeSecondaryArgb) }
    var draftPresetId by remember { mutableStateOf(prefs.themePresetId) }
    var editingTarget by remember { mutableStateOf(EditingColorTarget.PRIMARY) }

    val activeTargetArgb = if (editingTarget == EditingColorTarget.PRIMARY) {
        draftPrimaryArgb
    } else {
        draftSecondaryArgb
    }

    var hexInput by remember { mutableStateOf(ThemeColorMath.formatHex(activeTargetArgb)) }
    var hexError by remember { mutableStateOf<String?>(null) }

    // Sync draft state when persisted preferences update externally (e.g. reset / reload)
    LaunchedEffect(prefs.themeMode, prefs.themePrimaryArgb, prefs.themeSecondaryArgb, prefs.themePresetId) {
        draftMode = prefs.themeMode
        draftPrimaryArgb = prefs.themePrimaryArgb
        draftSecondaryArgb = prefs.themeSecondaryArgb
        draftPresetId = prefs.themePresetId
        val targetArgb = if (editingTarget == EditingColorTarget.PRIMARY) {
            prefs.themePrimaryArgb
        } else {
            prefs.themeSecondaryArgb
        }
        hexInput = ThemeColorMath.formatHex(targetArgb)
        hexError = null
    }

    fun selectTarget(target: EditingColorTarget) {
        editingTarget = target
        val targetArgb = if (target == EditingColorTarget.PRIMARY) draftPrimaryArgb else draftSecondaryArgb
        hexInput = ThemeColorMath.formatHex(targetArgb)
        hexError = null
    }

    fun updateDraftColorForTarget(newArgb: Long, syncHexText: Boolean = true) {
        if (editingTarget == EditingColorTarget.PRIMARY) {
            draftPrimaryArgb = newArgb
        } else {
            draftSecondaryArgb = newArgb
        }
        draftPresetId = ThemePresets.matchingPresetId(
            if (editingTarget == EditingColorTarget.PRIMARY) newArgb else draftPrimaryArgb,
            if (editingTarget == EditingColorTarget.SECONDARY) newArgb else draftSecondaryArgb
        )
        if (syncHexText) {
            hexInput = ThemeColorMath.formatHex(newArgb)
        }
        hexError = null
    }

    val invalidHexMessage = stringResource(R.string.theme_hex_error)
    val appliedMessage = stringResource(R.string.theme_applied_msg)
    val resetMessage = stringResource(R.string.theme_reset_msg)

    SettingsBackdropBox {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .testTag("screen_theme_appearance"),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            SettingsSubTopBar(
                title = stringResource(R.string.theme_appearance_title),
                onBack = onBack,
                backTestTag = "theme_back_button"
            ) {
                PastelIconTile(
                    icon = Icons.Filled.Palette,
                    tint = BrandBlue,
                    containerColor = IceBlueSurface,
                    size = 40.dp,
                    iconSize = 20.dp,
                    cornerRadius = 12.dp
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Section 1: Appearance Mode (applies immediately)
                Text(
                    text = stringResource(R.string.theme_mode_section),
                    style = MaterialTheme.typography.titleMedium,
                    color = NavyPrimary,
                    fontWeight = FontWeight.Bold
                )

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AppearanceModeCard(
                        mode = ThemeMode.LIGHT,
                        title = stringResource(R.string.theme_mode_light),
                        subtitle = stringResource(R.string.theme_mode_light_desc),
                        icon = Icons.Filled.LightMode,
                        iconTint = StatusOrange,
                        iconBg = SoftOrangeSurface,
                        selected = draftMode == ThemeMode.LIGHT,
                        testTag = "theme_mode_light",
                        onClick = {
                            draftMode = ThemeMode.LIGHT
                            viewModel.updateThemeMode(ThemeMode.LIGHT)
                        }
                    )
                    AppearanceModeCard(
                        mode = ThemeMode.DARK,
                        title = stringResource(R.string.theme_mode_dark),
                        subtitle = stringResource(R.string.theme_mode_dark_desc),
                        icon = Icons.Filled.DarkMode,
                        iconTint = StatusPurple,
                        iconBg = SoftPurpleSurface,
                        selected = draftMode == ThemeMode.DARK,
                        testTag = "theme_mode_dark",
                        onClick = {
                            draftMode = ThemeMode.DARK
                            viewModel.updateThemeMode(ThemeMode.DARK)
                        }
                    )
                    AppearanceModeCard(
                        mode = ThemeMode.SYSTEM,
                        title = stringResource(R.string.theme_mode_system),
                        subtitle = stringResource(R.string.theme_mode_system_desc),
                        icon = Icons.Filled.BrightnessAuto,
                        iconTint = BrandBlue,
                        iconBg = IceBlueSurface,
                        selected = draftMode == ThemeMode.SYSTEM,
                        testTag = "theme_mode_system",
                        onClick = {
                            draftMode = ThemeMode.SYSTEM
                            viewModel.updateThemeMode(ThemeMode.SYSTEM)
                        }
                    )
                }

                // Section 2: Curated Colour Palettes (7 presets)
                Text(
                    text = stringResource(R.string.theme_palettes_section),
                    style = MaterialTheme.typography.titleMedium,
                    color = NavyPrimary,
                    fontWeight = FontWeight.Bold
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ThemePresets.all.forEach { preset ->
                        val isPresetSelected = draftPresetId == preset.id &&
                            (draftPrimaryArgb and 0xFFFFFFFFL) == (preset.primaryArgb and 0xFFFFFFFFL) &&
                            (draftSecondaryArgb and 0xFFFFFFFFL) == (preset.secondaryArgb and 0xFFFFFFFFL)
                        PresetPaletteCard(
                            preset = preset,
                            selected = isPresetSelected,
                            onClick = {
                                draftPrimaryArgb = preset.primaryArgb
                                draftSecondaryArgb = preset.secondaryArgb
                                draftPresetId = preset.id
                                val updatedTargetArgb = if (editingTarget == EditingColorTarget.PRIMARY) {
                                    preset.primaryArgb
                                } else {
                                    preset.secondaryArgb
                                }
                                hexInput = ThemeColorMath.formatHex(updatedTargetArgb)
                                hexError = null
                            }
                        )
                    }
                }

                // Section 3: Independent Primary & Secondary Colour Picker
                Text(
                    text = stringResource(R.string.theme_custom_colors_section),
                    style = MaterialTheme.typography.titleMedium,
                    color = NavyPrimary,
                    fontWeight = FontWeight.Bold
                )

                SettingsSurfaceCard(
                    cornerRadius = 20.dp,
                    contentPadding = 16.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ColorTargetChip(
                            label = stringResource(R.string.theme_primary_color),
                            argb = draftPrimaryArgb,
                            selected = editingTarget == EditingColorTarget.PRIMARY,
                            testTag = "theme_target_primary",
                            modifier = Modifier.weight(1f),
                            onClick = { selectTarget(EditingColorTarget.PRIMARY) }
                        )
                        ColorTargetChip(
                            label = stringResource(R.string.theme_secondary_color),
                            argb = draftSecondaryArgb,
                            selected = editingTarget == EditingColorTarget.SECONDARY,
                            testTag = "theme_target_secondary",
                            modifier = Modifier.weight(1f),
                            onClick = { selectTarget(EditingColorTarget.SECONDARY) }
                        )
                    }

                    Spacer(Modifier.height(14.dp))

                    VisualHsvColorPicker(
                        selectedArgb = activeTargetArgb,
                        onColorChanged = { pickedArgb ->
                            updateDraftColorForTarget(pickedArgb, syncHexText = true)
                        }
                    )

                    Spacer(Modifier.height(14.dp))

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ThemePresets.quickSwatches.forEach { swatchArgb ->
                            val isChosen = (activeTargetArgb and 0xFFFFFFL) == (swatchArgb and 0xFFFFFFL)
                            val swatchColor = ThemeColorMath.argbToColor(swatchArgb)
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(swatchColor)
                                    .border(
                                        width = if (isChosen) 2.5.dp else 1.dp,
                                        color = if (isChosen) NavyPrimary else BorderSubtle,
                                        shape = CircleShape
                                    )
                                    .clickable { updateDraftColorForTarget(swatchArgb, syncHexText = true) }
                                    .testTag("theme_swatch_${ThemeColorMath.formatHex(swatchArgb).removePrefix("#")}"),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isChosen) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = "Selected colour",
                                        tint = ThemeColorMath.contrastingContentColor(swatchColor),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    OutlinedTextField(
                        value = hexInput,
                        onValueChange = { raw ->
                            val normalized = raw.uppercase().take(7)
                            hexInput = normalized
                            val parsed = ThemeColorMath.parseHexColorOrNull(normalized)
                            if (parsed != null && normalized.removePrefix("#").length == 6) {
                                updateDraftColorForTarget(parsed, syncHexText = false)
                            } else {
                                hexError = invalidHexMessage
                            }
                        },
                        label = { Text(stringResource(R.string.theme_hex_label)) },
                        singleLine = true,
                        isError = hexError != null,
                        supportingText = hexError?.let { err ->
                            {
                                Text(
                                    text = err,
                                    modifier = Modifier.testTag("theme_hex_error")
                                )
                            }
                        },
                        leadingIcon = {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(ThemeColorMath.argbToColor(activeTargetArgb))
                                    .border(1.dp, BorderSubtle, CircleShape)
                            )
                        },
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = BrandBlue,
                            unfocusedBorderColor = BorderSubtle,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("theme_hex_input")
                    )
                }

                // Section 4: Live Theme Preview
                Text(
                    text = stringResource(R.string.theme_preview_section),
                    style = MaterialTheme.typography.titleMedium,
                    color = NavyPrimary,
                    fontWeight = FontWeight.Bold
                )

                LiveThemePreviewCard(
                    draftMode = draftMode,
                    draftPrimaryArgb = draftPrimaryArgb,
                    draftSecondaryArgb = draftSecondaryArgb
                )

                // Section 5: Apply & Reset Actions
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    RbbPrimaryButton(
                        text = stringResource(R.string.theme_apply_button),
                        onClick = {
                            val resolvedPreset = ThemePresets.matchingPresetId(draftPrimaryArgb, draftSecondaryArgb)
                            draftPresetId = resolvedPreset
                            viewModel.applyThemeAppearance(
                                mode = draftMode,
                                primaryArgb = draftPrimaryArgb,
                                secondaryArgb = draftSecondaryArgb,
                                presetId = resolvedPreset
                            ) {
                                viewModel.showMessage(appliedMessage)
                            }
                        },
                        icon = Icons.Filled.AutoAwesome,
                        modifier = Modifier.testTag("apply_theme_button")
                    )

                    RbbOutlinedButton(
                        text = stringResource(R.string.theme_reset_button),
                        onClick = {
                            draftMode = ThemeMode.LIGHT
                            draftPrimaryArgb = ThemeDefaults.DEFAULT_PRIMARY_ARGB
                            draftSecondaryArgb = ThemeDefaults.DEFAULT_SECONDARY_ARGB
                            draftPresetId = ThemeDefaults.DEFAULT_PRESET_ID
                            val targetArgb = if (editingTarget == EditingColorTarget.PRIMARY) {
                                ThemeDefaults.DEFAULT_PRIMARY_ARGB
                            } else {
                                ThemeDefaults.DEFAULT_SECONDARY_ARGB
                            }
                            hexInput = ThemeColorMath.formatHex(targetArgb)
                            hexError = null
                            viewModel.resetThemeAppearance {
                                viewModel.showMessage(resetMessage)
                            }
                        },
                        icon = Icons.Filled.Refresh,
                        modifier = Modifier.testTag("reset_theme_button")
                    )
                }

                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun AppearanceModeCard(
    mode: ThemeMode,
    title: String,
    subtitle: String,
    icon: ImageVector,
    iconTint: Color,
    iconBg: Color,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    SettingsSurfaceCard(
        containerColor = if (selected) LightBlueCard else SurfaceWhite,
        borderColor = if (selected) BrandBlue else BorderSubtle,
        cornerRadius = 18.dp,
        contentPadding = 14.dp,
        onClick = onClick,
        modifier = Modifier.testTag(testTag)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PastelIconTile(
                icon = icon,
                tint = iconTint,
                containerColor = iconBg,
                size = 44.dp
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = NavyPrimary,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
            Spacer(Modifier.width(10.dp))
            if (selected) {
                val fill = MaterialTheme.colorScheme.secondary
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(fill)
                        .testTag("${testTag}_selected"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = "Selected $mode",
                        tint = ThemeColorMath.contrastingContentColor(fill),
                        modifier = Modifier.size(16.dp)
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .border(1.5.dp, BorderSubtle, CircleShape)
                )
            }
        }
    }
}

@Composable
private fun PresetPaletteCard(
    preset: ThemePreset,
    selected: Boolean,
    onClick: () -> Unit
) {
    val primaryColor = ThemeColorMath.argbToColor(preset.primaryArgb)
    val secondaryColor = ThemeColorMath.argbToColor(preset.secondaryArgb)
    Surface(
        modifier = Modifier
            .width(136.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("theme_preset_${preset.id}"),
        shape = RoundedCornerShape(16.dp),
        color = if (selected) LightBlueCard else SurfaceWhite,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) BrandBlue else BorderSubtle
        ),
        shadowElevation = if (selected) 3.dp else 1.dp
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(primaryColor)
                        .border(1.dp, BorderSubtle, CircleShape)
                )
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(secondaryColor)
                        .border(1.dp, BorderSubtle, CircleShape)
                )
                Spacer(Modifier.weight(1f))
                if (selected) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = "Selected",
                        tint = BrandBlue,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Text(
                text = preset.name,
                style = MaterialTheme.typography.labelLarge,
                color = NavyPrimary,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ColorTargetChip(
    label: String,
    argb: Long,
    selected: Boolean,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val color = ThemeColorMath.argbToColor(argb)
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) IceBlueSurface else SurfaceElevated,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) BrandBlue else BorderSubtle
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(color)
                    .border(1.dp, BorderSubtle, CircleShape)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = NavyPrimary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = ThemeColorMath.formatHex(argb),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
        }
    }
}

@Composable
private fun VisualHsvColorPicker(
    selectedArgb: Long,
    onColorChanged: (Long) -> Unit
) {
    val initialHsv = remember(selectedArgb) {
        FloatArray(3).apply {
            AndroidColor.colorToHSV(selectedArgb.toInt(), this)
        }
    }
    var hue by remember(selectedArgb) { mutableFloatStateOf(initialHsv[0]) }
    var saturation by remember(selectedArgb) { mutableFloatStateOf(initialHsv[1]) }
    var value by remember(selectedArgb) { mutableFloatStateOf(initialHsv[2]) }

    fun emitColor(h: Float, s: Float, v: Float) {
        val colorInt = AndroidColor.HSVToColor(floatArrayOf(h.coerceIn(0f, 360f), s.coerceIn(0f, 1f), v.coerceIn(0f, 1f)))
        onColorChanged(colorInt.toLong() and 0xFFFFFFFFL)
    }

    val hueColor = remember(hue) {
        Color(AndroidColor.HSVToColor(floatArrayOf(hue, 1f, 1f)))
    }
    val rainbowColors = remember {
        listOf(
            Color.Red,
            Color.Yellow,
            Color.Green,
            Color.Cyan,
            Color.Blue,
            Color.Magenta,
            Color.Red
        )
    }
    val borderCol = BorderSubtle

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // 2D Saturation / Value Canvas
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .clip(RoundedCornerShape(14.dp))
                .border(1.dp, borderCol, RoundedCornerShape(14.dp))
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val s = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        val v = (1f - offset.y / size.height.toFloat()).coerceIn(0f, 1f)
                        saturation = s
                        value = v
                        emitColor(hue, s, v)
                    }
                }
                .pointerInput(Unit) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        val s = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                        val v = (1f - change.position.y / size.height.toFloat()).coerceIn(0f, 1f)
                        saturation = s
                        value = v
                        emitColor(hue, s, v)
                    }
                }
                .testTag("theme_color_sv_canvas")
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(
                    brush = Brush.horizontalGradient(listOf(Color.White, hueColor))
                )
                drawRect(
                    brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black))
                )
                val selectorX = saturation.coerceIn(0f, 1f) * size.width
                val selectorY = (1f - value.coerceIn(0f, 1f)) * size.height
                drawCircle(
                    color = Color.White,
                    radius = 9.dp.toPx(),
                    center = Offset(selectorX, selectorY),
                    style = Stroke(width = 2.5.dp.toPx())
                )
                drawCircle(
                    color = Color.Black.copy(alpha = 0.55f),
                    radius = 11.dp.toPx(),
                    center = Offset(selectorX, selectorY),
                    style = Stroke(width = 1.dp.toPx())
                )
            }
        }

        // Hue Spectrum Bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
                .clip(RoundedCornerShape(13.dp))
                .border(1.dp, borderCol, RoundedCornerShape(13.dp))
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val h = ((offset.x / size.width.toFloat()).coerceIn(0f, 1f) * 360f)
                        hue = h
                        emitColor(h, saturation, value)
                    }
                }
                .pointerInput(Unit) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        val h = ((change.position.x / size.width.toFloat()).coerceIn(0f, 1f) * 360f)
                        hue = h
                        emitColor(h, saturation, value)
                    }
                }
                .testTag("theme_color_hue_bar")
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRoundRect(
                    brush = Brush.horizontalGradient(rainbowColors),
                    cornerRadius = CornerRadius(13.dp.toPx(), 13.dp.toPx())
                )
                val indicatorX = ((hue / 360f).coerceIn(0f, 1f)) * size.width
                drawRoundRect(
                    color = Color.White,
                    topLeft = Offset((indicatorX - 5.dp.toPx()).coerceIn(0f, size.width - 10.dp.toPx()), 2.dp.toPx()),
                    size = Size(10.dp.toPx(), size.height - 4.dp.toPx()),
                    cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
                    style = Stroke(width = 2.5.dp.toPx())
                )
            }
        }
    }
}

@Composable
private fun LiveThemePreviewCard(
    draftMode: ThemeMode,
    draftPrimaryArgb: Long,
    draftSecondaryArgb: Long
) {
    RentBillBookTheme(
        themeMode = draftMode,
        primaryArgb = draftPrimaryArgb,
        secondaryArgb = draftSecondaryArgb
    ) {
        val colors = RbbTheme.colors
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("theme_live_preview"),
            shape = RoundedCornerShape(22.dp),
            color = colors.screenBackground,
            border = BorderStroke(1.2.dp, colors.borderSubtle),
            shadowElevation = 3.dp
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Sample Card with Semantic Status Pills
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.surfaceWhite,
                    border = BorderStroke(1.dp, colors.borderSubtle)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Jay Malhar Heights",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.navyPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Room 101 • Monthly Bill",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                            Text(
                                text = "₹8,500",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.brandBlue,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            SettingsPillBadge(
                                text = "Paid",
                                textColor = colors.statusGreen,
                                containerColor = colors.softGreenSurface
                            )
                            SettingsPillBadge(
                                text = "Pending",
                                textColor = colors.statusOrange,
                                containerColor = colors.softOrangeSurface
                            )
                            SettingsPillBadge(
                                text = "Failed",
                                textColor = colors.statusRed,
                                containerColor = colors.softRedSurface
                            )
                        }
                    }
                }

                // Sample Primary & Secondary Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {},
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Text(
                            text = "Primary",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                    OutlinedButton(
                        onClick = {},
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.secondary),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = colors.iceBlueSurface,
                            contentColor = colors.brandBlue
                        )
                    ) {
                        Text(
                            text = "Secondary",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }

                // Sample Selected Navigation Item Bar
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.surfaceWhite,
                    border = BorderStroke(1.dp, colors.borderSubtle)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.iceBlueSurface)
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Home,
                                contentDescription = null,
                                tint = colors.navyPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Home",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.navyPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Payments,
                                contentDescription = null,
                                tint = colors.textMuted,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Payments",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}
