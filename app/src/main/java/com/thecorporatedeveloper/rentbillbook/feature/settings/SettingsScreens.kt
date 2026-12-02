package com.thecorporatedeveloper.rentbillbook.feature.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.thecorporatedeveloper.rentbillbook.BuildConfig
import com.thecorporatedeveloper.rentbillbook.R
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RentBillBookLogo
import com.thecorporatedeveloper.rentbillbook.core.security.PinSecurityManager
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookUiState
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookViewModel
import com.thecorporatedeveloper.rentbillbook.ui.theme.BorderSubtle
import com.thecorporatedeveloper.rentbillbook.ui.theme.BrandBlue
import com.thecorporatedeveloper.rentbillbook.ui.theme.IceBlueSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.LightBlueCard
import com.thecorporatedeveloper.rentbillbook.ui.theme.NavyContainer
import com.thecorporatedeveloper.rentbillbook.ui.theme.NavyPrimary
import com.thecorporatedeveloper.rentbillbook.ui.theme.SettingsBlueBorder
import com.thecorporatedeveloper.rentbillbook.ui.theme.SettingsDangerBorder
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftGreenSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftOrangeSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftPurpleSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftRedSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusGreen
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusOrange
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusPurple
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusRed
import com.thecorporatedeveloper.rentbillbook.ui.theme.SurfaceWhite
import com.thecorporatedeveloper.rentbillbook.ui.theme.TextPrimary
import com.thecorporatedeveloper.rentbillbook.ui.theme.TextSecondary

/**
 * Screen 37: Redesigned Settings screen matching the RentBillBook visual reference.
 */
@Composable
fun SettingsScreen(
    state: RentBillBookUiState,
    viewModel: RentBillBookViewModel,
    onBack: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenSecurity: () -> Unit,
    onOpenDevices: () -> Unit,
    onOpenLanguage: () -> Unit,
    onOpenThemeAppearance: () -> Unit = {},
    onOpenNotifications: () -> Unit,
    onOpenReports: () -> Unit = {},
    onOpenBackupExport: () -> Unit,
    onOpenAbout: () -> Unit,
    onLogout: () -> Unit
) {
    var showLogoutDialog by remember { mutableStateOf(false) }
    var showTurnOffAutoSyncDialog by remember { mutableStateOf(false) }
    var showReenableAutoSyncDialog by remember { mutableStateOf(false) }
    var showClearWarningDialog by remember { mutableStateOf(false) }
    var showClearConfirmDialog by remember { mutableStateOf(false) }
    var deleteConfirmPhrase by remember { mutableStateOf("") }
    var deletePinInput by remember { mutableStateOf("") }
    var deleteErrorText by remember { mutableStateOf<String?>(null) }
    var isClearingData by remember { mutableStateOf(false) }

    val autoSyncEnabled = state.securityPrefs.autoSyncEnabled
    val pendingSyncCount = state.syncSummary.pendingCount
    val autoSyncEnabledFeedbackMsg = stringResource(R.string.auto_sync_enabled_feedback)
    val autoSyncDisabledFeedbackMsg = stringResource(R.string.auto_sync_disabled_feedback)
    val autoSyncReenabledPendingMsg = stringResource(R.string.auto_sync_reenabled_pending_msg)

    val activeDeviceCount = state.devices.count { it.status == "ACTIVE" }.coerceAtLeast(
        if (state.devices.isEmpty()) 1 else 0
    )
    val unreadCount = state.notifications.count { !it.isRead }
    val alertsStatusLabel = if (state.securityPrefs.notificationsEnabled) {
        stringResource(R.string.settings_alerts_enabled)
    } else {
        stringResource(R.string.settings_alerts_paused)
    }
    val languageDisplay = when (state.securityPrefs.languageCode) {
        "hi" -> stringResource(R.string.lang_hindi_title)
        "mr" -> stringResource(R.string.lang_marathi_title)
        else -> stringResource(R.string.lang_english_title)
    }
    val pinLockSubtitle = if (state.securityPrefs.appLockEnabled && state.securityPrefs.hasPin) {
        stringResource(R.string.settings_pin_lock_on)
    } else {
        stringResource(R.string.settings_pin_lock_off)
    }

    SettingsBackdropBox {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .testTag("screen_settings"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Header with Back Arrow, Settings Title + Subtitle, and 3D Blue Gear Artwork
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                        .statusBarsPadding()
                        .padding(top = 10.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("settings_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = NavyPrimary
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_title),
                            style = MaterialTheme.typography.headlineMedium,
                            color = NavyPrimary,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = stringResource(R.string.settings_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    SettingsGearArtwork()
                }
            }

            // RentBillBook Branding Card
            item {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                        .testTag("settings_brand_card"),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, SettingsBlueBorder),
                    shadowElevation = 2.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(LightBlueCard, IceBlueSurface, SurfaceWhite)
                                )
                            )
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RentBillBookLogo(size = 56.dp)
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge,
                                color = NavyPrimary,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.app_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }

            // 1. Landlord Profile
            item {
                SettingsNavCard(
                    icon = Icons.Filled.Person,
                    iconTint = BrandBlue,
                    iconBg = IceBlueSurface,
                    title = stringResource(R.string.landlord_profile_title),
                    subtitle = state.landlord?.email?.ifBlank { state.landlord.fullName }
                        ?: stringResource(R.string.profile_not_added),
                    testTag = "settings_landlord_profile",
                    onClick = onOpenProfile
                )
            }

            // 2. Security & PIN Settings
            item {
                SettingsNavCard(
                    icon = Icons.Filled.Security,
                    iconTint = BrandBlue,
                    iconBg = IceBlueSurface,
                    title = stringResource(R.string.security_pin_title),
                    subtitle = pinLockSubtitle,
                    testTag = "settings_security_pin",
                    onClick = onOpenSecurity
                )
            }

            // 3. Device Management
            item {
                SettingsNavCard(
                    icon = Icons.Filled.Devices,
                    iconTint = StatusPurple,
                    iconBg = SoftPurpleSurface,
                    title = stringResource(R.string.device_management_title),
                    subtitle = stringResource(R.string.settings_active_devices_count, activeDeviceCount),
                    testTag = "settings_device_management",
                    onClick = onOpenDevices
                )
            }

            // 4. Theme & Appearance
            item {
                SettingsNavCard(
                    icon = Icons.Filled.Palette,
                    iconTint = BrandBlue,
                    iconBg = IceBlueSurface,
                    title = stringResource(R.string.theme_appearance_title),
                    subtitle = stringResource(R.string.theme_appearance_subtitle),
                    testTag = "settings_theme_appearance",
                    onClick = onOpenThemeAppearance
                )
            }

            // 5. App Language
            item {
                SettingsNavCard(
                    icon = Icons.Filled.Language,
                    iconTint = StatusGreen,
                    iconBg = SoftGreenSurface,
                    title = stringResource(R.string.app_language_title),
                    subtitle = languageDisplay,
                    testTag = "settings_app_language",
                    onClick = onOpenLanguage
                )
            }

            // 5. Notifications
            item {
                SettingsNavCard(
                    icon = Icons.Filled.Notifications,
                    iconTint = StatusOrange,
                    iconBg = SoftOrangeSurface,
                    title = stringResource(R.string.notifications_title),
                    subtitle = stringResource(
                        R.string.settings_notifications_summary,
                        unreadCount,
                        alertsStatusLabel
                    ),
                    testTag = "settings_notifications",
                    onClick = onOpenNotifications
                )
            }

            // 6. Reports & Analytics
            item {
                SettingsNavCard(
                    icon = Icons.Filled.BarChart,
                    iconTint = BrandBlue,
                    iconBg = IceBlueSurface,
                    title = stringResource(R.string.settings_reports_title),
                    subtitle = stringResource(R.string.settings_reports_subtitle),
                    testTag = "settings_reports",
                    onClick = onOpenReports
                )
            }

            // 7. Data & Sync Section (Auto Sync Setting + Backup, Restore & Export)
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                        .testTag("settings_section_data_sync"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.settings_section_data_sync),
                        style = MaterialTheme.typography.titleSmall,
                        color = NavyPrimary,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                    SettingsSurfaceCard(
                        contentPadding = 14.dp,
                        cornerRadius = 18.dp,
                        modifier = Modifier.testTag("settings_auto_sync_card")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PastelIconTile(
                                icon = if (autoSyncEnabled) Icons.Filled.CloudSync else Icons.Filled.CloudOff,
                                tint = if (autoSyncEnabled) BrandBlue else StatusOrange,
                                containerColor = if (autoSyncEnabled) IceBlueSurface else SoftOrangeSurface
                            )
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.auto_sync_title),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = NavyPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    SettingsPillBadge(
                                        text = if (autoSyncEnabled) {
                                            stringResource(R.string.auto_sync_status_enabled)
                                        } else {
                                            stringResource(R.string.auto_sync_status_disabled)
                                        },
                                        textColor = if (autoSyncEnabled) StatusGreen else StatusOrange,
                                        containerColor = if (autoSyncEnabled) SoftGreenSurface else SoftOrangeSurface,
                                        modifier = Modifier.testTag("settings_auto_sync_status_badge")
                                    )
                                }
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = stringResource(R.string.auto_sync_description),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Switch(
                                checked = autoSyncEnabled,
                                onCheckedChange = { wantEnabled ->
                                    if (!wantEnabled) {
                                        showTurnOffAutoSyncDialog = true
                                    } else if (pendingSyncCount > 0) {
                                        showReenableAutoSyncDialog = true
                                    } else {
                                        viewModel.setAutoSyncEnabled(true) {
                                            viewModel.showMessage(autoSyncEnabledFeedbackMsg)
                                        }
                                    }
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = SurfaceWhite,
                                    checkedTrackColor = BrandBlue
                                ),
                                modifier = Modifier.testTag("settings_auto_sync_switch")
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (autoSyncEnabled) SoftGreenSurface else SoftOrangeSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_auto_sync_status_banner")
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = if (autoSyncEnabled) {
                                        stringResource(R.string.auto_sync_enabled_feedback)
                                    } else {
                                        stringResource(R.string.auto_sync_disabled_feedback)
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (autoSyncEnabled) StatusGreen else StatusOrange,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (!autoSyncEnabled && pendingSyncCount > 0) {
                                    Text(
                                        text = "${stringResource(R.string.auto_sync_changes_waiting, pendingSyncCount)} ${stringResource(R.string.auto_sync_pending_while_off_hint)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextPrimary,
                                        modifier = Modifier.testTag("settings_auto_sync_pending_hint")
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 8. Backup, Restore & Export
            item {
                SettingsNavCard(
                    icon = Icons.Filled.CloudUpload,
                    iconTint = BrandBlue,
                    iconBg = IceBlueSurface,
                    title = stringResource(R.string.backup_restore_title),
                    subtitle = stringResource(R.string.settings_backup_subtitle),
                    testTag = "settings_backup_restore",
                    onClick = onOpenBackupExport
                )
            }

            // 7. About RentBillBook
            item {
                SettingsNavCard(
                    icon = Icons.Filled.Info,
                    iconTint = StatusPurple,
                    iconBg = SoftPurpleSurface,
                    title = stringResource(R.string.title_about_rentbillbook),
                    subtitle = stringResource(R.string.about_card_subtitle, BuildConfig.VERSION_NAME),
                    testTag = "settings_about",
                    onClick = onOpenAbout
                )
            }

            // Danger Zone Card (Clear All Data + Logout)
            item {
                Spacer(Modifier.height(4.dp))
                SettingsSurfaceCard(
                    containerColor = SoftRedSurface,
                    borderColor = SettingsDangerBorder,
                    cornerRadius = 20.dp,
                    shadowElevation = 1.dp,
                    modifier = Modifier.testTag("settings_danger_zone")
                ) {
                    Text(
                        text = stringResource(R.string.danger_zone_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = StatusRed,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.danger_zone_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary
                    )
                    Spacer(Modifier.height(14.dp))
                    OutlinedButton(
                        onClick = { showClearWarningDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("settings_clear_all_data"),
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(1.25.dp, StatusRed),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = SurfaceWhite,
                            contentColor = StatusRed
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteForever,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.title_clear_all_data),
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { showLogoutDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("settings_logout_button"),
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(1.25.dp, StatusRed),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = SurfaceWhite,
                            contentColor = StatusRed
                        )
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Logout,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.action_logout),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }

    // Step 1: Clear All Data Warning Summary
    if (showClearWarningDialog) {
        AlertDialog(
            onDismissRequest = { showClearWarningDialog = false },
            title = {
                Text(
                    text = "Clear All Data?",
                    color = StatusRed,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "This will permanently delete all properties, units, tenants, tenancies, electricity readings, bills, payments, receipts, security deposits, documents, and reminders from this device and your cloud account.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        "Currently stored: ${state.properties.size} properties, ${state.units.size} units, ${state.tenants.size} tenants, ${state.bills.size} bills, ${state.payments.size} payments.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Text(
                        "Your Google Sign-In session and landlord profile will remain signed in. This action cannot be undone.",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = StatusRed
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearWarningDialog = false
                        deleteConfirmPhrase = ""
                        deletePinInput = ""
                        deleteErrorText = null
                        showClearConfirmDialog = true
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusRed),
                    modifier = Modifier.testTag("clear_data_step1_continue")
                ) {
                    Text("Continue")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearWarningDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    // Step 2: Strong Confirmation (Type DELETE + Current PIN verification if enabled)
    if (showClearConfirmDialog) {
        val requirePin = state.securityPrefs.hasPin && state.securityPrefs.appLockEnabled
        val pinLen = state.securityPrefs.pinLength
        AlertDialog(
            onDismissRequest = { if (!isClearingData) showClearConfirmDialog = false },
            title = {
                Text(
                    text = "Confirm Permanent Deletion",
                    color = StatusRed,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Type DELETE below to confirm wiping all RentBillBook business data for ${state.landlord?.email ?: "this account"}.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = deleteConfirmPhrase,
                        onValueChange = {
                            deleteConfirmPhrase = it.trim().uppercase()
                            deleteErrorText = null
                        },
                        label = { Text("Type DELETE") },
                        singleLine = true,
                        enabled = !isClearingData,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("clear_data_phrase_input")
                    )
                    if (requirePin) {
                        OutlinedTextField(
                            value = deletePinInput,
                            onValueChange = { raw ->
                                deletePinInput = raw.filter { it.isDigit() }.take(pinLen)
                                deleteErrorText = null
                            },
                            label = { Text("Enter $pinLen-digit App PIN") },
                            singleLine = true,
                            enabled = !isClearingData,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("clear_data_pin_input")
                        )
                    }
                    if (!deleteErrorText.isNullOrBlank()) {
                        Text(deleteErrorText!!, color = StatusRed, style = MaterialTheme.typography.bodySmall)
                    }
                    if (isClearingData) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text("Clearing local and cloud records…", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !isClearingData &&
                        deleteConfirmPhrase == "DELETE" &&
                        (!requirePin || deletePinInput.length == pinLen),
                    onClick = {
                        fun runWipe() {
                            isClearingData = true
                            viewModel.clearAllBusinessData { res ->
                                isClearingData = false
                                res.onSuccess { outcome ->
                                    showClearConfirmDialog = false
                                    viewModel.showMessage(outcome.message)
                                }.onFailure { err ->
                                    deleteErrorText = err.message ?: "Failed to clear data."
                                }
                            }
                        }
                        if (requirePin) {
                            isClearingData = true
                            viewModel.verifyPin(deletePinInput) { pinRes ->
                                when (pinRes) {
                                    PinSecurityManager.PinVerifyResult.Success,
                                    PinSecurityManager.PinVerifyResult.NoPinSet -> runWipe()
                                    is PinSecurityManager.PinVerifyResult.WrongPin -> {
                                        isClearingData = false
                                        deleteErrorText = "Incorrect PIN. ${pinRes.remainingAttempts} attempts left."
                                    }
                                    is PinSecurityManager.PinVerifyResult.LockedOut -> {
                                        isClearingData = false
                                        deleteErrorText = "Too many attempts. Wait ${pinRes.remainingSeconds}s."
                                    }
                                }
                            }
                        } else {
                            runWipe()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusRed),
                    modifier = Modifier.testTag("clear_data_confirm_button")
                ) {
                    Text("Wipe All Data")
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isClearingData,
                    onClick = { showClearConfirmDialog = false }
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    // Logout Confirmation Dialog
    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            title = { Text("Logout from RentBillBook?", fontWeight = FontWeight.Bold, color = NavyPrimary) },
            text = {
                Text("Your local data and cloud records remain safe. You will need to sign in with Google again on this device.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showLogoutDialog = false
                        onLogout()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusRed),
                    modifier = Modifier.testTag("logout_confirm_button")
                ) {
                    Text(stringResource(R.string.action_logout))
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    // Turn Off Auto Sync Confirmation Dialog
    if (showTurnOffAutoSyncDialog) {
        AlertDialog(
            onDismissRequest = { showTurnOffAutoSyncDialog = false },
            modifier = Modifier.testTag("turn_off_auto_sync_dialog"),
            title = {
                Text(
                    text = stringResource(R.string.dialog_turn_off_auto_sync_title),
                    fontWeight = FontWeight.Bold,
                    color = NavyPrimary
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.dialog_turn_off_auto_sync_message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showTurnOffAutoSyncDialog = false
                        viewModel.setAutoSyncEnabled(false) {
                            viewModel.showMessage(autoSyncDisabledFeedbackMsg)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusOrange),
                    modifier = Modifier.testTag("confirm_turn_off_auto_sync_btn")
                ) {
                    Text(stringResource(R.string.action_turn_off))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showTurnOffAutoSyncDialog = false },
                    modifier = Modifier.testTag("cancel_turn_off_auto_sync_btn")
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    // Re-enable Auto Sync Confirmation Dialog (shown when pending local records exist)
    if (showReenableAutoSyncDialog) {
        AlertDialog(
            onDismissRequest = { showReenableAutoSyncDialog = false },
            modifier = Modifier.testTag("reenable_auto_sync_dialog"),
            title = {
                Text(
                    text = stringResource(R.string.auto_sync_title),
                    fontWeight = FontWeight.Bold,
                    color = NavyPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.auto_sync_reenabled_pending_msg),
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = stringResource(R.string.auto_sync_changes_waiting, pendingSyncCount),
                        style = MaterialTheme.typography.labelMedium,
                        color = BrandBlue,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showReenableAutoSyncDialog = false
                        viewModel.setAutoSyncEnabled(true) {
                            viewModel.showMessage(autoSyncReenabledPendingMsg)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BrandBlue),
                    modifier = Modifier.testTag("confirm_reenable_auto_sync_btn")
                ) {
                    Text(stringResource(R.string.auto_sync_status_enabled))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showReenableAutoSyncDialog = false },
                    modifier = Modifier.testTag("cancel_reenable_auto_sync_btn")
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun SettingsNavCard(
    icon: ImageVector,
    iconTint: Color,
    iconBg: Color,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit
) {
    SettingsSurfaceCard(
        onClick = onClick,
        contentPadding = 14.dp,
        cornerRadius = 18.dp,
        modifier = Modifier.testTag(testTag)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PastelIconTile(
                icon = icon,
                tint = iconTint,
                containerColor = iconBg
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = NavyPrimary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = NavyPrimary.copy(alpha = 0.65f)
            )
        }
    }
}

/**
 * Screen 43: Dedicated About RentBillBook screen matching the reference design.
 * Displays the actual BuildConfig.VERSION_NAME rather than a hardcoded string.
 */
@Composable
fun AboutRentBillBookScreen(
    onBack: () -> Unit
) {
    SettingsBackdropBox {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .testTag("screen_about_rentbillbook"),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            SettingsSubTopBar(
                title = stringResource(R.string.title_about_rentbillbook),
                onBack = onBack,
                backTestTag = "about_back_button"
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    RentBillBookLogo(size = 58.dp)
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineSmall,
                            color = NavyPrimary,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = stringResource(R.string.app_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }

                Spacer(Modifier.height(20.dp))

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = LightBlueCard,
                    border = BorderStroke(1.dp, SettingsBlueBorder),
                    shadowElevation = 2.dp
                ) {
                    Text(
                        text = stringResource(R.string.about_description),
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary,
                        textAlign = TextAlign.Start,
                        modifier = Modifier.padding(18.dp)
                    )
                }

                Spacer(Modifier.height(16.dp))

                Surface(
                    shape = CircleShape,
                    color = NavyContainer,
                    border = BorderStroke(1.dp, SettingsBlueBorder),
                    modifier = Modifier
                        .semantics(mergeDescendants = true) {}
                        .testTag("about_version_badge")
                ) {
                    Text(
                        text = stringResource(R.string.about_version_badge, BuildConfig.VERSION_NAME),
                        style = MaterialTheme.typography.labelLarge,
                        color = NavyPrimary,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}
