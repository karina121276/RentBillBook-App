package com.thecorporatedeveloper.rentbillbook

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.thecorporatedeveloper.rentbillbook.core.common.NotificationHelper
import com.thecorporatedeveloper.rentbillbook.core.common.ProvideAppLocale
import com.thecorporatedeveloper.rentbillbook.core.common.ReminderNavTarget
import com.thecorporatedeveloper.rentbillbook.core.common.SharedPaymentIntake
import com.thecorporatedeveloper.rentbillbook.core.common.SharedPaymentIntentHandler
import com.thecorporatedeveloper.rentbillbook.core.firebase.findActivity
import com.thecorporatedeveloper.rentbillbook.core.firebase.isFirebaseConfigured
import com.thecorporatedeveloper.rentbillbook.core.firebase.performSignOut
import com.thecorporatedeveloper.rentbillbook.core.firebase.safeCurrentUser
import com.thecorporatedeveloper.rentbillbook.core.reminder.MonthlyReminderScheduler
import com.thecorporatedeveloper.rentbillbook.core.security.PinSecurityManager
import com.thecorporatedeveloper.rentbillbook.core.security.SecurityPreferences
import com.thecorporatedeveloper.rentbillbook.core.sync.SyncWorker
import com.thecorporatedeveloper.rentbillbook.di.AppContainer
import com.thecorporatedeveloper.rentbillbook.feature.auth.CreatePinScreen
import com.thecorporatedeveloper.rentbillbook.feature.auth.GoogleSignInScreen
import com.thecorporatedeveloper.rentbillbook.feature.auth.PermissionsSetupScreen
import com.thecorporatedeveloper.rentbillbook.feature.auth.SplashScreen
import com.thecorporatedeveloper.rentbillbook.feature.auth.VerifyPinScreen
import com.thecorporatedeveloper.rentbillbook.feature.auth.isNotificationPermissionGranted
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookViewModel
import com.thecorporatedeveloper.rentbillbook.feature.navigation.RentBillBookNavHost
import com.thecorporatedeveloper.rentbillbook.ui.theme.RentBillBookTheme
import com.thecorporatedeveloper.rentbillbook.ui.theme.ThemeMode
import com.thecorporatedeveloper.rentbillbook.widget.RentBillBookWidgetIntents
import com.thecorporatedeveloper.rentbillbook.widget.WidgetQuickAction
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val pendingReminderNavState = mutableStateOf<ReminderNavTarget?>(null)
    private val pendingSharedPaymentState = mutableStateOf<SharedPaymentIntake?>(null)
    private val pendingWidgetActionState = mutableStateOf<WidgetQuickAction?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                AndroidColor.TRANSPARENT,
                AndroidColor.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.light(
                AndroidColor.TRANSPARENT,
                AndroidColor.TRANSPARENT
            )
        )

        captureIncomingIntent(intent)
        val container = (application as RentBillBookApp).container

        setContent {
            val securityPrefsOrNull by container.pinSecurityManager.preferencesFlow.collectAsStateWithLifecycle(
                initialValue = null
            )
            val securityPrefs = securityPrefsOrNull ?: SecurityPreferences()
            val systemDark = isSystemInDarkTheme()
            val isDark = when (securityPrefs.themeMode) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
                ThemeMode.SYSTEM -> systemDark
            }
            LaunchedEffect(isDark) {
                val barStyle = if (isDark) {
                    SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                } else {
                    SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
            }
            ProvideAppLocale(languageCode = securityPrefs.languageCode) {
                RentBillBookTheme(
                    themeMode = securityPrefs.themeMode,
                    primaryArgb = securityPrefs.themePrimaryArgb,
                    secondaryArgb = securityPrefs.themeSecondaryArgb
                ) {
                    RentBillBookRoot(
                        container = container,
                        securityPrefs = securityPrefs,
                        securityPrefsLoaded = securityPrefsOrNull != null,
                        pendingReminderNav = pendingReminderNavState.value,
                        onConsumeReminderNav = { pendingReminderNavState.value = null },
                        pendingSharedPayment = pendingSharedPaymentState.value,
                        onConsumeSharedPayment = { pendingSharedPaymentState.value = null },
                        pendingWidgetAction = pendingWidgetActionState.value,
                        onConsumeWidgetAction = { pendingWidgetActionState.value = null }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureIncomingIntent(intent)
    }

    private fun captureIncomingIntent(intent: Intent?) {
        val target = NotificationHelper.extractReminderTarget(intent)
        if (target != null) {
            pendingReminderNavState.value = target
            NotificationHelper.clearReminderExtras(intent)
        }
        val sharedPayment = SharedPaymentIntentHandler.extractAndPersistSharedImages(this, intent)
        if (sharedPayment != null) {
            pendingSharedPaymentState.value = sharedPayment
            SharedPaymentIntentHandler.clearSharedIntent(intent)
        }
        val widgetAction = RentBillBookWidgetIntents.extractWidgetAction(intent)
        if (widgetAction != null) {
            pendingWidgetActionState.value = widgetAction
            RentBillBookWidgetIntents.clearWidgetExtras(intent)
        }
    }
}

@Composable
private fun RentBillBookRoot(
    container: AppContainer,
    securityPrefs: SecurityPreferences,
    securityPrefsLoaded: Boolean,
    pendingReminderNav: ReminderNavTarget?,
    onConsumeReminderNav: () -> Unit,
    pendingSharedPayment: SharedPaymentIntake?,
    onConsumeSharedPayment: () -> Unit,
    pendingWidgetAction: WidgetQuickAction?,
    onConsumeWidgetAction: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) {
        CredentialManager.create(context.findActivity() ?: context)
    }

    var authUser by remember { mutableStateOf(safeCurrentUser(context)) }
    var authStateChecked by remember { mutableStateOf(!isFirebaseConfigured(context)) }
    DisposableEffect(Unit) {
        if (!isFirebaseConfigured(context)) {
            authStateChecked = true
            onDispose { }
        } else {
            val auth = runCatching { Firebase.auth }.getOrNull()
            if (auth == null) {
                authStateChecked = true
                onDispose { }
            } else {
                val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
                    authUser = firebaseAuth.currentUser
                    authStateChecked = true
                }
                auth.addAuthStateListener(listener)
                onDispose {
                    auth.removeAuthStateListener(listener)
                }
            }
        }
    }

    var splashDone by rememberSaveable { mutableStateOf(false) }
    var pinUnlockedForUid by rememberSaveable { mutableStateOf<String?>(null) }
    var lastBackgroundEpochMs by rememberSaveable { mutableLongStateOf(0L) }

    val lifecycleOwner = LocalLifecycleOwner.current
    val currentSecurityPrefs by rememberUpdatedState(securityPrefs)
    val currentAuthUser by rememberUpdatedState(authUser)
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    val uid = currentAuthUser?.uid
                    if (!uid.isNullOrBlank() &&
                        currentSecurityPrefs.hasPin &&
                        currentSecurityPrefs.appLockEnabled &&
                        pinUnlockedForUid == uid
                    ) {
                        lastBackgroundEpochMs = System.currentTimeMillis()
                    }
                }
                Lifecycle.Event.ON_START -> {
                    if (currentSecurityPrefs.hasPin &&
                        currentSecurityPrefs.appLockEnabled &&
                        pinUnlockedForUid != null &&
                        PinSecurityManager.shouldAutoLock(
                            lastBackgroundEpochMs = lastBackgroundEpochMs,
                            nowEpochMs = System.currentTimeMillis(),
                            autoLockMinutes = currentSecurityPrefs.autoLockMinutes
                        )
                    ) {
                        pinUnlockedForUid = null
                    }
                    lastBackgroundEpochMs = 0L
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Schedule periodic WorkManager background sync & monthly reminders whenever authenticated
    LaunchedEffect(authUser?.uid, securityPrefs.autoSyncEnabled, securityPrefsLoaded) {
        val uid = authUser?.uid
        if (!uid.isNullOrBlank()) {
            if (securityPrefsLoaded) {
                if (securityPrefs.autoSyncEnabled) {
                    SyncWorker.schedulePeriodic(context, uid)
                } else {
                    SyncWorker.cancelAllScheduledSync(context)
                }
            }
            MonthlyReminderScheduler.saveActiveLandlordId(context, uid)
            container.repository.reconcileAndProcessReminders(uid, emitDueNotifications = false)
        } else {
            pinUnlockedForUid = null
            lastBackgroundEpochMs = 0L
        }
    }

    when {
        !splashDone -> {
            // Screen 01: Splash Screen (waits for real DataStore & Auth initialization, shown once per session)
            SplashScreen(
                isReady = securityPrefsLoaded && authStateChecked,
                onFinished = { splashDone = true }
            )
        }

        authUser == null -> {
            // Screen 02: Google Sign-In Gate (Credential Manager exclusively)
            GoogleSignInScreen(
                onSignedIn = { signedInUser ->
                    authUser = signedInUser
                }
            )
        }

        !securityPrefs.hasPin -> {
            // Screen 03: Mandatory local device PIN creation after first sign-in
            CreatePinScreen(
                securityManager = container.pinSecurityManager,
                onPinCreated = {
                    pinUnlockedForUid = authUser?.uid
                }
            )
        }

        securityPrefs.appLockEnabled && pinUnlockedForUid != authUser?.uid -> {
            // Screen 04: Verify local device PIN (auto-unlocks on final digit) with Biometrics & Google recovery
            VerifyPinScreen(
                securityManager = container.pinSecurityManager,
                expectedPinLength = securityPrefs.pinLength,
                biometricEnabled = securityPrefs.biometricEnabled,
                onUnlocked = {
                    lastBackgroundEpochMs = 0L
                    pinUnlockedForUid = authUser?.uid
                },
                onRecoverWithGoogle = {
                    val prevUid = authUser?.uid
                    performSignOut(
                        credentialManager = credentialManager,
                        scope = scope,
                        beforeSignOut = {
                            if (!prevUid.isNullOrBlank()) {
                                MonthlyReminderScheduler.cancelAllForLandlord(context, prevUid)
                            }
                            MonthlyReminderScheduler.saveActiveLandlordId(context, null)
                            container.pinSecurityManager.clearPin()
                        },
                        onSignOutComplete = {
                            authUser = null
                            pinUnlockedForUid = null
                        }
                    )
                }
            )
        }

        !securityPrefs.permissionsPromptCompleted &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !isNotificationPermissionGranted(context) -> {
            // Compact first-run permission explanation (notifications only; zero storage permissions)
            PermissionsSetupScreen(
                onComplete = {
                    scope.launch {
                        container.pinSecurityManager.markPermissionsPromptCompleted()
                    }
                }
            )
        }

        else -> {
            LaunchedEffect(securityPrefs.permissionsPromptCompleted) {
                if (!securityPrefs.permissionsPromptCompleted) {
                    container.pinSecurityManager.markPermissionsPromptCompleted()
                }
            }
            val user = authUser!!
            AuthenticatedRentBillBookShell(
                user = user,
                container = container,
                pendingReminderNav = pendingReminderNav,
                onConsumeReminderNav = onConsumeReminderNav,
                pendingSharedPayment = pendingSharedPayment,
                onConsumeSharedPayment = onConsumeSharedPayment,
                pendingWidgetAction = pendingWidgetAction,
                onConsumeWidgetAction = onConsumeWidgetAction,
                onLogout = {
                    val prevUid = user.uid
                    performSignOut(
                        credentialManager = credentialManager,
                        scope = scope,
                        beforeSignOut = {
                            MonthlyReminderScheduler.cancelAllForLandlord(context, prevUid)
                            MonthlyReminderScheduler.saveActiveLandlordId(context, null)
                        },
                        onSignOutComplete = {
                            authUser = null
                            pinUnlockedForUid = null
                        }
                    )
                }
            )
        }
    }
}

@Composable
private fun AuthenticatedRentBillBookShell(
    user: FirebaseUser,
    container: AppContainer,
    pendingReminderNav: ReminderNavTarget?,
    onConsumeReminderNav: () -> Unit,
    pendingSharedPayment: SharedPaymentIntake?,
    onConsumeSharedPayment: () -> Unit,
    pendingWidgetAction: WidgetQuickAction?,
    onConsumeWidgetAction: () -> Unit,
    onLogout: () -> Unit
) {
    // Scope ViewModel strictly to user.uid so switching accounts never leaks state
    key(user.uid) {
        val viewModel: RentBillBookViewModel = viewModel(
            key = user.uid,
            factory = RentBillBookViewModel.Factory(
                landlordId = user.uid,
                displayName = user.displayName ?: "Landlord",
                email = user.email ?: "",
                repository = container.repository,
                securityManager = container.pinSecurityManager,
                pdfService = container.pdfExportService
            )
        )
        RentBillBookNavHost(
            viewModel = viewModel,
            pendingReminderNav = pendingReminderNav,
            onConsumeReminderNav = onConsumeReminderNav,
            pendingSharedPayment = pendingSharedPayment,
            onConsumeSharedPayment = onConsumeSharedPayment,
            pendingWidgetAction = pendingWidgetAction,
            onConsumeWidgetAction = onConsumeWidgetAction,
            onLogout = onLogout
        )
    }
}
