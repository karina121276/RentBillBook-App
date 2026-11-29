package com.thecorporatedeveloper.rentbillbook.feature.auth

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbCard
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbOutlinedButton
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbPrimaryButton
import com.thecorporatedeveloper.rentbillbook.ui.theme.BrandBlue
import com.thecorporatedeveloper.rentbillbook.ui.theme.IceBlueSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.NavyPrimary
import com.thecorporatedeveloper.rentbillbook.ui.theme.ScreenBackground
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftGreenSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftOrangeSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusGreen
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusOrange
import com.thecorporatedeveloper.rentbillbook.ui.theme.TextPrimary
import com.thecorporatedeveloper.rentbillbook.ui.theme.TextSecondary

/**
 * Helper to check whether POST_NOTIFICATIONS runtime permission is granted.
 * On Android 12 and lower (< API 33), notification permission is granted at install time.
 */
fun isNotificationPermissionGranted(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
}

/**
 * Opens Android's App Notification Settings screen directly for RentBillBook.
 */
fun openAppNotificationSettings(context: Context) {
    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    } else {
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = android.net.Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
    try {
        context.startActivity(intent)
    } catch (_: Exception) {
        // Fallback silently if device has no settings handler
    }
}

/**
 * Compact single-screen first-run permissions explanation shown once after PIN creation/unlock
 * on Android 13+ when notification permission has not yet been granted.
 *
 * Requests ONLY genuinely required runtime permissions (POST_NOTIFICATIONS).
 * Zero broad storage, camera, or location permissions are requested; photos and documents use
 * Android's zero-permission Photo Picker & Storage Access Framework (SAF).
 */
@Composable
fun PermissionsSetupScreen(
    onComplete: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var granted by remember { mutableStateOf(isNotificationPermissionGranted(context)) }
    var deniedOnce by remember { mutableStateOf(false) }

    // Refresh permission state if user returns from Android App Notification Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val nowGranted = isNotificationPermissionGranted(context)
                granted = nowGranted
                if (nowGranted) {
                    onComplete()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        granted = isGranted
        if (isGranted) {
            onComplete()
        } else {
            deniedOnce = true
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ScreenBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 18.dp)
            .testTag("screen_permissions_setup"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Spacer(Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(CircleShape)
                    .background(if (granted) SoftGreenSurface else IceBlueSurface),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (granted) Icons.Filled.CheckCircle else Icons.Filled.NotificationsActive,
                    contentDescription = null,
                    tint = if (granted) StatusGreen else BrandBlue,
                    modifier = Modifier.size(38.dp)
                )
            }

            Text(
                text = "App Permissions",
                style = MaterialTheme.typography.headlineSmall,
                color = NavyPrimary,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                text = "RentBillBook only asks for permissions it genuinely needs to help you track rent and bills reliably.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                textAlign = TextAlign.Center
            )

            RbbCard {
                Row(verticalAlignment = Alignment.Top) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(SoftOrangeSurface),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.NotificationsActive,
                            contentDescription = null,
                            tint = StatusOrange,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Notifications (Recommended)",
                            style = MaterialTheme.typography.titleSmall,
                            color = NavyPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Receive timely alerts for generated monthly bills, rent payments received, overdue reminders, and cloud sync updates.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }

            RbbCard(containerColor = IceBlueSurface) {
                Row(verticalAlignment = Alignment.Top) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(SoftGreenSurface),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.FolderOpen,
                            contentDescription = null,
                            tint = StatusGreen,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "No Storage Permission Needed",
                            style = MaterialTheme.typography.titleSmall,
                            color = NavyPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Photos, PDF receipts, Excel exports, and JSON backups use Android's secure built-in picker and share sheet without accessing your device storage.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary
                        )
                    }
                }
            }

            if (deniedOnce && !granted) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SoftOrangeSurface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Notifications are currently disabled",
                            style = MaterialTheme.typography.titleSmall,
                            color = StatusOrange,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "You can still use every RentBillBook feature normally, or enable alerts anytime in Android Notification Settings.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary
                        )
                        RbbOutlinedButton(
                            text = "Open Notification Settings",
                            icon = Icons.Filled.Settings,
                            borderColor = StatusOrange,
                            contentColor = StatusOrange,
                            onClick = { openAppNotificationSettings(context) },
                            testTag = "permissions_open_settings_btn"
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        if (!granted && !deniedOnce) {
            RbbPrimaryButton(
                text = "Allow Notifications",
                icon = Icons.Filled.NotificationsActive,
                onClick = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        onComplete()
                    }
                },
                testTag = "permissions_allow_notifications_btn"
            )
            Spacer(Modifier.height(6.dp))
            TextButton(
                onClick = onComplete,
                modifier = Modifier.testTag("permissions_skip_btn")
            ) {
                Text("Not Now, Continue to App", color = TextSecondary, fontWeight = FontWeight.SemiBold)
            }
        } else {
            RbbPrimaryButton(
                text = "Continue to RentBillBook",
                onClick = onComplete,
                testTag = "permissions_continue_btn"
            )
        }
    }
}
