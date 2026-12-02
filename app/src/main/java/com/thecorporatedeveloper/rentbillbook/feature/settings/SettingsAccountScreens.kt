package com.thecorporatedeveloper.rentbillbook.feature.settings

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.thecorporatedeveloper.rentbillbook.R
import com.thecorporatedeveloper.rentbillbook.core.common.AttachmentStorageManager
import com.thecorporatedeveloper.rentbillbook.core.common.DateUtils
import com.thecorporatedeveloper.rentbillbook.core.common.MediaHelper
import com.thecorporatedeveloper.rentbillbook.core.common.withLocale
import com.thecorporatedeveloper.rentbillbook.core.database.UserDeviceEntity
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbEmptyState
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbPrimaryButton
import com.thecorporatedeveloper.rentbillbook.core.security.BiometricAuthHelper
import com.thecorporatedeveloper.rentbillbook.core.security.BiometricAvailability
import com.thecorporatedeveloper.rentbillbook.core.security.PinSecurityManager
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookUiState
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookViewModel
import com.thecorporatedeveloper.rentbillbook.ui.theme.BorderSubtle
import com.thecorporatedeveloper.rentbillbook.ui.theme.BrandBlue
import com.thecorporatedeveloper.rentbillbook.ui.theme.DividerLight
import com.thecorporatedeveloper.rentbillbook.ui.theme.IceBlueSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.LightBlueCard
import com.thecorporatedeveloper.rentbillbook.ui.theme.NavyContainer
import com.thecorporatedeveloper.rentbillbook.ui.theme.NavyPrimary
import com.thecorporatedeveloper.rentbillbook.ui.theme.SettingsAmberBorder
import com.thecorporatedeveloper.rentbillbook.ui.theme.SettingsAmberSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.SettingsBlueBorder
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftGreenSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftOrangeSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftPurpleSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftRedSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusGreen
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusOrange
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusPurple
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusRed
import com.thecorporatedeveloper.rentbillbook.ui.theme.SurfaceWhite
import com.thecorporatedeveloper.rentbillbook.ui.theme.TextMuted
import com.thecorporatedeveloper.rentbillbook.ui.theme.TextPrimary
import com.thecorporatedeveloper.rentbillbook.ui.theme.TextSecondary
import kotlinx.coroutines.launch
import java.io.File

/**
 * Screen 38: Redesigned Landlord Profile screen matching the visual reference.
 * Supports editing name, phone, and profile photo (via zero-permission Android Photo Picker)
 * while keeping the authenticated Google email read-only.
 */
@Composable
fun LandlordProfileScreen(
    state: RentBillBookUiState,
    viewModel: RentBillBookViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val landlord = state.landlord
    var isEditing by remember { mutableStateOf(false) }
    var fullName by remember(landlord?.fullName) { mutableStateOf(landlord?.fullName ?: "") }
    var phone by remember(landlord?.phone) { mutableStateOf(landlord?.phone ?: "") }
    var draftPhotoPath by remember(landlord?.profilePhotoPath) { mutableStateOf(landlord?.profilePhotoPath) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            val savedPath = MediaHelper.copyImageUriToAppStorage(context, uri, "landlord_avatar")
            if (savedPath != null) {
                draftPhotoPath = savedPath
                if (!isEditing) {
                    val currentName = landlord?.fullName?.ifBlank { fullName } ?: fullName
                    if (currentName.isNotBlank()) {
                        viewModel.updateProfile(
                            fullName = currentName,
                            phone = landlord?.phone,
                            profilePhotoPath = savedPath
                        ) { res ->
                            res.onSuccess { viewModel.showMessage("Profile photo updated.") }
                                .onFailure { viewModel.showMessage(it.message ?: "Unable to update photo.") }
                        }
                    }
                }
            } else {
                viewModel.showMessage("Unable to load selected photo.")
            }
        }
    }

    SettingsBackdropBox {
        Box(modifier = Modifier.fillMaxSize()) {
            ProfileWaveBackdrop(modifier = Modifier.align(Alignment.TopCenter))

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .imePadding()
                    .testTag("screen_landlord_profile"),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                SettingsSubTopBar(
                    title = stringResource(R.string.landlord_profile_title),
                    onBack = onBack,
                    backTestTag = "profile_back_button"
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Circular Profile Avatar with Floating Blue Camera Badge
                    Box(
                        modifier = Modifier.size(116.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        val photoModel = remember(draftPhotoPath, landlord?.landlordId) {
                            AttachmentStorageManager.resolvePhotoModel(
                                context,
                                draftPhotoPath,
                                "landlord_avatar",
                                landlord?.landlordId.orEmpty()
                            )
                        }
                        Surface(
                            modifier = Modifier
                                .size(104.dp)
                                .testTag("profile_avatar"),
                            shape = CircleShape,
                            color = LightBlueCard,
                            border = BorderStroke(3.dp, SurfaceWhite),
                            shadowElevation = 4.dp
                        ) {
                            if (photoModel != null) {
                                AsyncImage(
                                    model = photoModel,
                                    contentDescription = stringResource(R.string.landlord_profile_title),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                    Text(
                                        text = (landlord?.fullName?.firstOrNull() ?: 'L').uppercaseChar().toString(),
                                        style = MaterialTheme.typography.displaySmall,
                                        color = NavyPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        Surface(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(40.dp)
                                .clip(CircleShape)
                                .clickable {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                                .testTag("profile_change_photo_button"),
                            shape = CircleShape,
                            color = SurfaceWhite,
                            border = BorderStroke(1.5.dp, IceBlueSurface),
                            shadowElevation = 3.dp
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.CameraAlt,
                                    contentDescription = stringResource(R.string.profile_change_photo),
                                    tint = BrandBlue,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(20.dp))

                    if (!isEditing) {
                        // Read-only Profile Card matching the reference layout
                        SettingsSurfaceCard(
                            contentPadding = 16.dp,
                            cornerRadius = 20.dp
                        ) {
                            ProfileDetailRow(
                                icon = Icons.Filled.Person,
                                iconTint = BrandBlue,
                                label = stringResource(R.string.profile_label_name),
                                value = landlord?.fullName?.ifBlank { stringResource(R.string.profile_not_added) }
                                    ?: stringResource(R.string.profile_not_added),
                                valueTag = "profile_name_value"
                            )
                            HorizontalDivider(
                                color = DividerLight,
                                modifier = Modifier.padding(vertical = 12.dp)
                            )
                            ProfileDetailRow(
                                icon = Icons.Filled.Email,
                                iconTint = BrandBlue,
                                label = stringResource(R.string.profile_label_email),
                                value = landlord?.email?.ifBlank { "—" } ?: "—",
                                valueTag = "profile_email_value"
                            )
                            HorizontalDivider(
                                color = DividerLight,
                                modifier = Modifier.padding(vertical = 12.dp)
                            )
                            ProfileDetailRow(
                                icon = Icons.Filled.Phone,
                                iconTint = BrandBlue,
                                label = stringResource(R.string.profile_label_phone),
                                value = landlord?.phone?.ifBlank { null }
                                    ?: stringResource(R.string.profile_not_added),
                                valueColor = if (landlord?.phone.isNullOrBlank()) TextSecondary else TextPrimary,
                                valueTag = "profile_phone_value"
                            )
                            HorizontalDivider(
                                color = DividerLight,
                                modifier = Modifier.padding(vertical = 12.dp)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.VerifiedUser,
                                    contentDescription = null,
                                    tint = StatusGreen,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = stringResource(R.string.profile_label_status),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                    modifier = Modifier.weight(1f)
                                )
                                SettingsPillBadge(
                                    text = landlord?.accountStatus ?: "ACTIVE",
                                    textColor = StatusGreen,
                                    containerColor = SoftGreenSurface
                                )
                            }
                        }

                        Spacer(Modifier.height(22.dp))

                        Button(
                            onClick = {
                                fullName = landlord?.fullName ?: ""
                                phone = landlord?.phone ?: ""
                                draftPhotoPath = landlord?.profilePhotoPath
                                errorText = null
                                isEditing = true
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("profile_edit_button"),
                            shape = RoundedCornerShape(26.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Edit,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.profile_edit_action),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    } else {
                        // Inline Edit Mode
                        SettingsSurfaceCard(
                            contentPadding = 16.dp,
                            cornerRadius = 20.dp
                        ) {
                            OutlinedTextField(
                                value = fullName,
                                onValueChange = { fullName = it; errorText = null },
                                label = { Text("${stringResource(R.string.profile_label_name)} *") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("profile_name_input")
                            )
                            Spacer(Modifier.height(12.dp))
                            OutlinedTextField(
                                value = landlord?.email ?: "",
                                onValueChange = {},
                                readOnly = true,
                                enabled = false,
                                label = { Text(stringResource(R.string.profile_label_email)) },
                                supportingText = { Text(stringResource(R.string.profile_email_readonly_hint)) },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("profile_email_readonly")
                            )
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = phone,
                                onValueChange = { phone = it.filter { ch -> ch.isDigit() || ch == '+' || ch == ' ' }.take(16) },
                                label = { Text(stringResource(R.string.profile_label_phone)) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("profile_phone_input")
                            )
                            if (!draftPhotoPath.isNullOrBlank()) {
                                Spacer(Modifier.height(8.dp))
                                TextButton(
                                    onClick = { draftPhotoPath = null },
                                    modifier = Modifier.testTag("profile_remove_photo_button")
                                ) {
                                    Text(stringResource(R.string.profile_remove_photo), color = StatusRed)
                                }
                            }
                            if (!errorText.isNullOrBlank()) {
                                Spacer(Modifier.height(6.dp))
                                Text(errorText!!, color = StatusRed, style = MaterialTheme.typography.bodySmall)
                            }
                        }

                        Spacer(Modifier.height(18.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    isEditing = false
                                    draftPhotoPath = landlord?.profilePhotoPath
                                    errorText = null
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("profile_cancel_edit_button"),
                                shape = RoundedCornerShape(25.dp),
                                border = BorderStroke(1.dp, BorderSubtle)
                            ) {
                                Text(stringResource(R.string.action_cancel), color = NavyPrimary, fontWeight = FontWeight.SemiBold)
                            }
                            Button(
                                onClick = {
                                    if (fullName.isBlank()) {
                                        errorText = "Full name is required."
                                        return@Button
                                    }
                                    viewModel.updateProfile(
                                        fullName = fullName,
                                        phone = phone.ifBlank { null },
                                        profilePhotoPath = draftPhotoPath,
                                        clearProfilePhoto = draftPhotoPath == null && landlord?.profilePhotoPath != null
                                    ) { res ->
                                        res.onSuccess {
                                            isEditing = false
                                            viewModel.showMessage("Profile updated.")
                                        }.onFailure { err ->
                                            errorText = err.message ?: "Unable to save profile."
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("profile_save_button"),
                                shape = RoundedCornerShape(25.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                )
                            ) {
                                Text(stringResource(R.string.profile_save_changes), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileDetailRow(
    icon: ImageVector,
    iconTint: Color,
    label: String,
    value: String,
    valueColor: Color = TextPrimary,
    valueTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = valueColor,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .testTag(valueTag),
            textAlign = androidx.compose.ui.text.style.TextAlign.End
        )
    }
}

/**
 * Screen 39: Redesigned Security & PIN Settings screen.
 * - Disabling App Lock requires verifying the current device PIN.
 * - Enabling App Lock when no PIN exists opens PIN setup.
 * - Change App PIN opens 3-step verified Change PIN screen.
 * - Biometric Unlock inspects real Android biometric capability & invokes BiometricPrompt on enable.
 * - Auto-Lock Timeout persists and is enforced on background/foreground transitions.
 */
@Composable
fun SecurityPinSettingsScreen(
    state: RentBillBookUiState,
    viewModel: RentBillBookViewModel,
    onBack: () -> Unit,
    onChangePin: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = state.securityPrefs

    val biometricAvailability = remember(context) {
        BiometricAuthHelper.checkAvailability(context)
    }
    val canUseBiometrics = biometricAvailability == BiometricAvailability.AVAILABLE

    var showDisableLockDialog by remember { mutableStateOf(false) }
    var disablePinInput by remember { mutableStateOf("") }
    var disablePinError by remember { mutableStateOf<String?>(null) }

    val bioEnableTitle = stringResource(R.string.biometric_prompt_enable_title)
    val bioEnableSubtitle = stringResource(R.string.biometric_prompt_enable_subtitle)
    val bioCancel = stringResource(R.string.action_cancel)

    // If hardware became unavailable while pref was previously true, show actual effective toggle off
    val effectiveBiometricChecked = prefs.biometricEnabled && canUseBiometrics

    Box(modifier = Modifier.fillMaxSize()) {
        SettingsBackdropBox {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .testTag("screen_security_pin"),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            SettingsSubTopBar(
                title = stringResource(R.string.security_pin_title),
                onBack = onBack,
                backTestTag = "security_back_button"
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 1. App Lock (Device PIN) Toggle Card
                SettingsSurfaceCard(contentPadding = 14.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PastelIconTile(
                            icon = Icons.Filled.Lock,
                            tint = BrandBlue,
                            containerColor = IceBlueSurface
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.security_app_lock_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = NavyPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.security_app_lock_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Switch(
                            checked = prefs.appLockEnabled && prefs.hasPin,
                            onCheckedChange = { wantEnabled ->
                                if (wantEnabled) {
                                    if (!prefs.hasPin) {
                                        onChangePin()
                                    } else {
                                        scope.launch {
                                            viewModel.securityManager.setAppLockEnabled(true)
                                        }
                                    }
                                } else {
                                    if (prefs.hasPin) {
                                        disablePinInput = ""
                                        disablePinError = null
                                        showDisableLockDialog = true
                                    } else {
                                        scope.launch {
                                            viewModel.securityManager.setAppLockEnabled(false)
                                        }
                                    }
                                }
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = SurfaceWhite,
                                checkedTrackColor = NavyPrimary
                            ),
                            modifier = Modifier.testTag("security_app_lock_switch")
                        )
                    }
                }

                // 2. Change App PIN Card
                SettingsSurfaceCard(
                    onClick = onChangePin,
                    contentPadding = 14.dp,
                    modifier = Modifier.testTag("security_change_pin_card")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PastelIconTile(
                            icon = Icons.Filled.Security,
                            tint = BrandBlue,
                            containerColor = IceBlueSurface
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.security_change_pin),
                                style = MaterialTheme.typography.titleMedium,
                                color = NavyPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.security_change_pin_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = NavyPrimary.copy(alpha = 0.65f)
                        )
                    }
                }

                // 3. Biometric Unlock Card
                val bioSubtitle = when (biometricAvailability) {
                    BiometricAvailability.AVAILABLE -> stringResource(R.string.security_biometric_subtitle)
                    BiometricAvailability.NOT_ENROLLED -> stringResource(R.string.security_biometric_not_enrolled)
                    BiometricAvailability.TEMPORARILY_UNAVAILABLE -> stringResource(R.string.security_biometric_unavailable)
                    BiometricAvailability.NOT_SUPPORTED -> stringResource(R.string.security_biometric_not_supported)
                }
                SettingsSurfaceCard(contentPadding = 14.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PastelIconTile(
                            icon = Icons.Filled.Fingerprint,
                            tint = if (canUseBiometrics) StatusGreen else TextMuted,
                            containerColor = if (canUseBiometrics) SoftGreenSurface else DividerLight
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.security_biometric_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = NavyPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = bioSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (canUseBiometrics) TextSecondary else StatusOrange
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Switch(
                            checked = effectiveBiometricChecked,
                            enabled = canUseBiometrics && prefs.hasPin,
                            onCheckedChange = { wantEnabled ->
                                if (!wantEnabled) {
                                    scope.launch { viewModel.securityManager.setBiometricEnabled(false) }
                                } else {
                                    BiometricAuthHelper.authenticate(
                                        context = context,
                                        title = bioEnableTitle,
                                        subtitle = bioEnableSubtitle,
                                        negativeButtonText = bioCancel,
                                        onSuccess = {
                                            scope.launch {
                                                viewModel.securityManager.setBiometricEnabled(true)
                                                viewModel.showMessage("Biometric unlock enabled.")
                                            }
                                        },
                                        onError = { err ->
                                            viewModel.showMessage(err)
                                        },
                                        onCancelled = {
                                            viewModel.showMessage("Biometric verification cancelled.")
                                        }
                                    )
                                }
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = SurfaceWhite,
                                checkedTrackColor = NavyPrimary
                            ),
                            modifier = Modifier.testTag("security_biometric_switch")
                        )
                    }
                }

                // 4. Auto-Lock Timeout Card with 5 Pill Chips
                SettingsSurfaceCard(contentPadding = 16.dp) {
                    Text(
                        text = stringResource(R.string.security_auto_lock_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = NavyPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(12.dp))
                    val timeoutOptions = listOf(
                        0 to stringResource(R.string.auto_lock_immediate),
                        1 to stringResource(R.string.auto_lock_1_min),
                        5 to stringResource(R.string.auto_lock_5_min),
                        10 to stringResource(R.string.auto_lock_10_min),
                        30 to stringResource(R.string.auto_lock_30_min)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        timeoutOptions.forEach { (minutes, label) ->
                            val selected = prefs.autoLockMinutes == minutes
                            Surface(
                                modifier = Modifier
                                    .weight(if (minutes == 0) 1.35f else 1f)
                                    .height(40.dp)
                                    .clip(RoundedCornerShape(20.dp))
                                    .clickable {
                                        scope.launch { viewModel.securityManager.setAutoLockMinutes(minutes) }
                                    }
                                    .testTag("auto_lock_option_$minutes"),
                                shape = RoundedCornerShape(20.dp),
                                color = if (selected) NavyPrimary else SurfaceWhite,
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (selected) NavyPrimary else BorderSubtle
                                )
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) Color.White else NavyPrimary,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // 5. Security Info Notice Banner
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = LightBlueCard,
                    border = BorderStroke(1.dp, SettingsBlueBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Info,
                            contentDescription = null,
                            tint = BrandBlue,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = stringResource(R.string.security_keystore_notice),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary
                        )
                    }
                }
            }
        }
        }

        // Current PIN Verification Dialog when disabling App Lock
        if (showDisableLockDialog) {
            val pinLen = prefs.pinLength
            BackHandler { showDisableLockDialog = false }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { showDisableLockDialog = false }
                    )
                    .imePadding()
                    .padding(horizontal = 24.dp, vertical = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 420.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                        .testTag("disable_lock_pin_dialog"),
                    shape = RoundedCornerShape(24.dp),
                    color = SurfaceWhite,
                    shadowElevation = 10.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.security_disable_pin_dialog_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = NavyPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.security_disable_pin_dialog_message),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        OutlinedTextField(
                            value = disablePinInput,
                            onValueChange = { raw ->
                                disablePinInput = raw.filter { it.isDigit() }.take(pinLen)
                                disablePinError = null
                            },
                            label = { Text("Enter $pinLen-digit App PIN") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("disable_lock_pin_input")
                        )
                        if (!disablePinError.isNullOrBlank()) {
                            Text(
                                text = disablePinError!!,
                                color = StatusRed,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(onClick = { showDisableLockDialog = false }) {
                                Text(stringResource(R.string.action_cancel), color = TextSecondary)
                            }
                            Spacer(Modifier.width(8.dp))
                            Button(
                                enabled = disablePinInput.length == pinLen,
                                onClick = {
                                    viewModel.verifyPin(disablePinInput) { res ->
                                        when (res) {
                                            PinSecurityManager.PinVerifyResult.Success,
                                            PinSecurityManager.PinVerifyResult.NoPinSet -> {
                                                scope.launch {
                                                    viewModel.securityManager.setAppLockEnabled(false)
                                                    viewModel.securityManager.setBiometricEnabled(false)
                                                }
                                                showDisableLockDialog = false
                                                viewModel.showMessage("App Lock disabled.")
                                            }
                                            is PinSecurityManager.PinVerifyResult.WrongPin -> {
                                                disablePinError = "Incorrect PIN. ${res.remainingAttempts} attempts left."
                                                disablePinInput = ""
                                            }
                                            is PinSecurityManager.PinVerifyResult.LockedOut -> {
                                                disablePinError = "Too many attempts. Wait ${res.remainingSeconds}s."
                                                disablePinInput = ""
                                            }
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier.testTag("disable_lock_confirm_button")
                            ) {
                                Text(stringResource(R.string.action_confirm))
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Screen 40: Redesigned Device Management screen matching the reference design.
 * Lists real registered devices, highlights current device, and revokes cloud access for removed devices.
 */
@Composable
fun DeviceManagementScreen(
    state: RentBillBookUiState,
    viewModel: RentBillBookViewModel,
    onBack: () -> Unit
) {
    val currentDeviceId = state.securityPrefs.deviceId
    var pendingRevokeDevice by remember { mutableStateOf<UserDeviceEntity?>(null) }

    SettingsBackdropBox {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .testTag("screen_device_management"),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            SettingsSubTopBar(
                title = stringResource(R.string.device_management_title),
                onBack = onBack,
                backTestTag = "devices_back_button"
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Soft Warm Amber Info Banner
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = SettingsAmberSurface,
                        border = BorderStroke(1.dp, SettingsAmberBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PhoneAndroid,
                                contentDescription = null,
                                tint = StatusOrange,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = stringResource(R.string.devices_info_banner),
                                style = MaterialTheme.typography.bodySmall,
                                color = TextPrimary
                            )
                        }
                    }
                }

                if (state.devices.isEmpty()) {
                    item {
                        RbbEmptyState(
                            icon = Icons.Filled.PhoneAndroid,
                            title = stringResource(R.string.devices_empty),
                            subtitle = stringResource(R.string.devices_info_banner)
                        )
                    }
                } else {
                    items(state.devices, key = { it.deviceId }) { dev ->
                        val isCurrent = dev.deviceId == currentDeviceId
                        val isActive = dev.status == "ACTIVE"
                        SettingsSurfaceCard(
                            contentPadding = 14.dp,
                            modifier = Modifier.testTag("device_card_${dev.deviceId}")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                PastelIconTile(
                                    icon = Icons.Filled.PhoneAndroid,
                                    tint = if (isActive) StatusGreen else StatusRed,
                                    containerColor = if (isActive) SoftGreenSurface else SoftRedSurface,
                                    size = 46.dp,
                                    iconSize = 24.dp
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = dev.deviceName.ifBlank { "Android Device" },
                                            style = MaterialTheme.typography.titleMedium,
                                            color = NavyPrimary,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (isCurrent) {
                                            SettingsPillBadge(
                                                text = stringResource(R.string.devices_this_device),
                                                textColor = StatusGreen,
                                                containerColor = SoftGreenSurface
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = stringResource(
                                            R.string.devices_last_sync,
                                            DateUtils.formatEpochToDisplay(dev.lastSuccessfulSyncAt.takeIf { it > 0L } ?: dev.lastActiveAt)
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = stringResource(R.string.devices_status_label, dev.status),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isActive) StatusGreen else StatusRed,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                if (!isCurrent && isActive) {
                                    Spacer(Modifier.width(8.dp))
                                    OutlinedButton(
                                        onClick = { pendingRevokeDevice = dev },
                                        shape = RoundedCornerShape(18.dp),
                                        border = BorderStroke(1.dp, StatusRed),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusRed),
                                        modifier = Modifier.testTag("revoke_device_${dev.deviceId}")
                                    ) {
                                        Text(
                                            text = stringResource(R.string.devices_remove_action),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingRevokeDevice?.let { dev ->
        AlertDialog(
            onDismissRequest = { pendingRevokeDevice = null },
            title = {
                Text(
                    text = stringResource(R.string.devices_remove_dialog_title, dev.deviceName),
                    color = NavyPrimary,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(stringResource(R.string.devices_remove_dialog_message))
            },
            confirmButton = {
                Button(
                    onClick = {
                        val targetId = dev.deviceId
                        pendingRevokeDevice = null
                        viewModel.revokeDevice(targetId)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusRed),
                    modifier = Modifier.testTag("confirm_revoke_device_button")
                ) {
                    Text(stringResource(R.string.devices_remove_action))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRevokeDevice = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

/**
 * Screen 42: Redesigned App Language screen matching the visual reference.
 * Dynamically switches app locale between English, Hindi, and Marathi without resetting data.
 */
@Composable
fun AppLanguageScreen(
    state: RentBillBookUiState,
    viewModel: RentBillBookViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val activeCode = state.securityPrefs.languageCode
    var selectedCode by remember(activeCode) { mutableStateOf(activeCode) }

    LaunchedEffect(activeCode) {
        selectedCode = activeCode
    }

    data class LanguageCardModel(
        val code: String,
        val title: String,
        val preview: String,
        val iconTint: Color,
        val iconBg: Color
    )

    val options = listOf(
        LanguageCardModel(
            code = "en",
            title = stringResource(R.string.lang_english_title),
            preview = stringResource(R.string.lang_english_preview),
            iconTint = BrandBlue,
            iconBg = IceBlueSurface
        ),
        LanguageCardModel(
            code = "hi",
            title = stringResource(R.string.lang_hindi_title),
            preview = stringResource(R.string.lang_hindi_preview),
            iconTint = StatusOrange,
            iconBg = SoftOrangeSurface
        ),
        LanguageCardModel(
            code = "mr",
            title = stringResource(R.string.lang_marathi_title),
            preview = stringResource(R.string.lang_marathi_preview),
            iconTint = StatusPurple,
            iconBg = SoftPurpleSurface
        )
    )

    SettingsBackdropBox {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .testTag("screen_app_language"),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            SettingsSubTopBar(
                title = stringResource(R.string.app_language_title),
                onBack = onBack,
                backTestTag = "language_back_button"
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                options.forEach { opt ->
                    val isSelected = selectedCode == opt.code
                    SettingsSurfaceCard(
                        containerColor = if (isSelected) LightBlueCard else SurfaceWhite,
                        borderColor = if (isSelected) BrandBlue.copy(alpha = 0.55f) else BorderSubtle,
                        cornerRadius = 18.dp,
                        contentPadding = 15.dp,
                        onClick = {
                            selectedCode = opt.code
                            viewModel.setLanguage(opt.code)
                            val localizedMsg = context.withLocale(opt.code)
                                .getString(R.string.lang_selected_message, opt.title)
                            viewModel.showMessage(localizedMsg)
                        },
                        modifier = Modifier.testTag("lang_option_${opt.code}")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PastelIconTile(
                                icon = Icons.Filled.Translate,
                                tint = opt.iconTint,
                                containerColor = opt.iconBg,
                                size = 44.dp
                            )
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = opt.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = NavyPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = opt.preview,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            if (isSelected) {
                                val badgeFill = MaterialTheme.colorScheme.secondary
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(badgeFill)
                                        .testTag("lang_selected_check_${opt.code}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = stringResource(R.string.cd_selected),
                                        tint = MaterialTheme.colorScheme.onSecondary,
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
            }
        }
    }
}
