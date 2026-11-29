package com.thecorporatedeveloper.rentbillbook.feature.auth

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import com.google.firebase.auth.FirebaseUser
import com.thecorporatedeveloper.rentbillbook.R
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbPrimaryButton
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbTopBar
import com.thecorporatedeveloper.rentbillbook.core.firebase.findActivity
import com.thecorporatedeveloper.rentbillbook.core.firebase.onGoogleSignInClicked
import com.thecorporatedeveloper.rentbillbook.core.security.BiometricAuthHelper
import com.thecorporatedeveloper.rentbillbook.core.security.BiometricAvailability
import com.thecorporatedeveloper.rentbillbook.core.security.PinSecurityManager
import com.thecorporatedeveloper.rentbillbook.ui.theme.BorderSubtle
import com.thecorporatedeveloper.rentbillbook.ui.theme.BrandBlue
import com.thecorporatedeveloper.rentbillbook.ui.theme.BrandGold
import com.thecorporatedeveloper.rentbillbook.ui.theme.IceBlueSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.NavyDeep
import com.thecorporatedeveloper.rentbillbook.ui.theme.NavyPrimary
import com.thecorporatedeveloper.rentbillbook.ui.theme.SettingsBlueBorder
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftGreenSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftRedSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.SplashYellowGold
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusGreen
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusRed
import com.thecorporatedeveloper.rentbillbook.ui.theme.SurfaceWhite
import com.thecorporatedeveloper.rentbillbook.ui.theme.TextPrimary
import com.thecorporatedeveloper.rentbillbook.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Screen 01: Redesigned dark-blue RentBillBook Splash Screen matching the reference design.
 * Waits for real auth/preferences initialization ([isReady]) without unnecessary artificial delays.
 */
@Composable
fun SplashScreen(
    isReady: Boolean = true,
    minDisplayMs: Long = 450L,
    onFinished: () -> Unit
) {
    val alpha = remember { Animatable(0f) }
    var animDone by remember { mutableStateOf(false) }
    var finishedDispatched by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val fadeMs = minDisplayMs.coerceIn(150L, 420L).toInt()
        alpha.animateTo(1f, animationSpec = tween(fadeMs))
        val remaining = (minDisplayMs - fadeMs).coerceAtLeast(0L)
        if (remaining > 0L) delay(remaining)
        animDone = true
    }

    LaunchedEffect(animDone, isReady) {
        if (animDone && isReady && !finishedDispatched) {
            finishedDispatched = true
            onFinished()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("screen_splash")
    ) {
        SplashWaveBackground()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 18.dp)
                .alpha(alpha.value),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Brand Identity + 3 Frosted Feature Cards
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(Modifier.height(22.dp))

                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = SurfaceWhite,
                    border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.45f)),
                    shadowElevation = 10.dp,
                    modifier = Modifier
                        .size(106.dp)
                        .testTag("splash_logo")
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_rentbillbook_brand),
                        contentDescription = stringResource(R.string.app_name),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Spacer(Modifier.height(18.dp))

                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.ExtraBold)) {
                            append("Rent")
                        }
                        withStyle(SpanStyle(color = SplashYellowGold, fontWeight = FontWeight.ExtraBold)) {
                            append("Bill")
                        }
                        withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.ExtraBold)) {
                            append("Book")
                        }
                    },
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontSize = 36.sp,
                        letterSpacing = (-0.5).sp
                    ),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("splash_title")
                )

                Spacer(Modifier.height(4.dp))

                Text(
                    text = stringResource(R.string.app_subtitle),
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White.copy(alpha = 0.88f),
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(26.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SplashFeatureCard(
                        icon = Icons.Filled.Apartment,
                        label = stringResource(R.string.nav_properties),
                        testTag = "splash_card_properties",
                        modifier = Modifier.weight(1f)
                    )
                    SplashFeatureCard(
                        icon = Icons.Filled.Group,
                        label = stringResource(R.string.title_tenants),
                        testTag = "splash_card_tenants",
                        modifier = Modifier.weight(1f)
                    )
                    SplashFeatureCard(
                        icon = Icons.Filled.ReceiptLong,
                        label = stringResource(R.string.splash_bills_payments),
                        testTag = "splash_card_bills_payments",
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Bottom Residential Buildings Illustration + Loader + Version + Developer Footer
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(Modifier.height(14.dp))

                ResidentialBuildingsArtwork(
                    darkBackdrop = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(176.dp)
                        .testTag("splash_buildings_artwork")
                )

                Spacer(Modifier.height(14.dp))

                CircularProgressIndicator(
                    color = Color.White,
                    trackColor = Color.White.copy(alpha = 0.22f),
                    strokeWidth = 2.8.dp,
                    modifier = Modifier
                        .size(28.dp)
                        .testTag("splash_loading_indicator")
                )

                Spacer(Modifier.height(8.dp))

                Text(
                    text = stringResource(R.string.splash_loading),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.90f),
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.testTag("splash_loading_text")
                )

                Spacer(Modifier.height(18.dp))

                VersionAndDeveloperFooter(
                    darkMode = true,
                    versionTag = "splash_version_pill",
                    footerTag = "splash_developer_footer"
                )

                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun SplashFeatureCard(
    icon: ImageVector,
    label: String,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(94.dp)
            .testTag(testTag),
        shape = RoundedCornerShape(18.dp),
        color = Color.White.copy(alpha = 0.13f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.26f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(28.dp)
            )
            Spacer(Modifier.height(7.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(lineHeight = 15.sp),
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 2
            )
        }
    }
}

/**
 * Screen 02: Redesigned Authentication Screen matching the clean white & light-blue reference.
 * Preserves real Jetpack Credential Manager (GetSignInWithGoogleOption) + Firebase Google Auth.
 */
@Composable
fun GoogleSignInScreen(
    onSignedIn: (FirebaseUser) -> Unit,
    signInActionOverride: ((
        onSuccess: (FirebaseUser) -> Unit,
        onError: (String) -> Unit,
        onCancelled: () -> Unit
    ) -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) {
        CredentialManager.create(context.findActivity() ?: context)
    }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val cancelledMessage = stringResource(R.string.auth_sign_in_cancelled)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("screen_google_sign_in")
    ) {
        AuthWaveBackground()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Branding + Residential Artwork + Sign-In Heading & CTA
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(Modifier.height(28.dp))

                // Horizontal RentBillBook Brand Header matching reference
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.testTag("auth_brand_header")
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = SurfaceWhite,
                        border = BorderStroke(1.dp, SettingsBlueBorder),
                        shadowElevation = 4.dp,
                        modifier = Modifier.size(58.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_rentbillbook_brand),
                            contentDescription = stringResource(R.string.app_name),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = buildAnnotatedString {
                                withStyle(SpanStyle(color = NavyDeep, fontWeight = FontWeight.ExtraBold)) {
                                    append("Rent")
                                }
                                withStyle(SpanStyle(color = BrandGold, fontWeight = FontWeight.ExtraBold)) {
                                    append("Bill")
                                }
                                withStyle(SpanStyle(color = NavyDeep, fontWeight = FontWeight.ExtraBold)) {
                                    append("Book")
                                }
                            },
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontSize = 26.sp,
                                letterSpacing = (-0.4).sp
                            ),
                            maxLines = 1
                        )
                        Text(
                            text = stringResource(R.string.app_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 1
                        )
                    }
                }

                Spacer(Modifier.height(24.dp))

                // Soft Cloud-Halo Residential Buildings Artwork
                ResidentialBuildingsArtwork(
                    darkBackdrop = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(196.dp)
                        .testTag("auth_buildings_artwork")
                )

                Spacer(Modifier.height(22.dp))

                Text(
                    text = stringResource(R.string.auth_sign_in_title),
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontSize = 27.sp,
                        fontWeight = FontWeight.ExtraBold
                    ),
                    color = NavyDeep,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("auth_heading")
                )

                Spacer(Modifier.height(10.dp))

                Text(
                    text = stringResource(R.string.auth_sign_in_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 10.dp)
                )

                Spacer(Modifier.height(28.dp))

                if (!errorMessage.isNullOrBlank()) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 14.dp)
                            .testTag("auth_error_banner"),
                        shape = RoundedCornerShape(14.dp),
                        color = SoftRedSurface,
                        border = BorderStroke(1.dp, StatusRed.copy(alpha = 0.25f))
                    ) {
                        Text(
                            text = errorMessage!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusRed,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            textAlign = TextAlign.Center
                        )
                    }
                }

                // Continue with Google Pill Button with Official 4-Color G Emblem
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .clip(RoundedCornerShape(28.dp))
                        .clickable(enabled = !isLoading) {
                            errorMessage = null
                            isLoading = true
                            val onSuccessCb: (FirebaseUser) -> Unit = { user ->
                                isLoading = false
                                errorMessage = null
                                onSignedIn(user)
                            }
                            val onErrorCb: (String) -> Unit = { msg ->
                                isLoading = false
                                errorMessage = msg
                            }
                            val onCancelCb: () -> Unit = {
                                isLoading = false
                                errorMessage = cancelledMessage
                            }
                            if (signInActionOverride != null) {
                                signInActionOverride(onSuccessCb, onErrorCb, onCancelCb)
                            } else {
                                onGoogleSignInClicked(
                                    context = context,
                                    credentialManager = credentialManager,
                                    onAuthSuccess = onSuccessCb,
                                    onAuthError = onErrorCb,
                                    scope = scope,
                                    onAuthCancelled = onCancelCb
                                )
                            }
                        }
                        .testTag("google_sign_in_button"),
                    shape = RoundedCornerShape(28.dp),
                    color = SurfaceWhite,
                    border = BorderStroke(1.25.dp, SettingsBlueBorder),
                    shadowElevation = 3.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                color = NavyPrimary,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier
                                    .size(22.dp)
                                    .testTag("auth_loading_indicator")
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = stringResource(R.string.auth_signing_in),
                                style = MaterialTheme.typography.titleMedium,
                                color = NavyDeep,
                                fontWeight = FontWeight.SemiBold
                            )
                        } else {
                            GoogleColorGLogo(size = 24.dp)
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = stringResource(R.string.auth_continue_google),
                                style = MaterialTheme.typography.titleMedium,
                                color = NavyDeep,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.testTag("auth_security_message")
                ) {
                    Icon(
                        imageVector = Icons.Filled.VerifiedUser,
                        contentDescription = null,
                        tint = BrandBlue,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.auth_safe_secure),
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }

            // Bottom Version Pill & Developer Footer
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .padding(top = 28.dp, bottom = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                VersionAndDeveloperFooter(
                    darkMode = false,
                    versionTag = "auth_version_pill",
                    footerTag = "auth_developer_footer"
                )
            }
        }
    }
}

/**
 * Screen 03: Create or Change App PIN (4-digit or 6-digit with confirm step, Android Keystore-backed).
 * When [requireCurrentPinVerification] is true, requires verifying the existing PIN before setting a new one.
 */
@Composable
fun CreatePinScreen(
    securityManager: PinSecurityManager,
    requireCurrentPinVerification: Boolean = false,
    currentPinLength: Int = 4,
    onBack: (() -> Unit)? = null,
    onPinCreated: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val existingLength = if (currentPinLength == 6) 6 else 4
    var step by remember(requireCurrentPinVerification) {
        mutableStateOf(if (requireCurrentPinVerification) 0 else 1) // 0=Verify Current, 1=Enter New, 2=Confirm New
    }
    var currentPinInput by remember { mutableStateOf("") }
    var pinLength by remember { mutableStateOf(existingLength) }
    var firstPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var isVerifyingCurrent by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val activeTargetLength = if (step == 0) existingLength else pinLength
    val activeValue = when (step) {
        0 -> currentPinInput
        1 -> firstPin
        else -> confirmPin
    }
    val mismatchMsg = stringResource(R.string.pin_mismatch_error)
    val wrongFmt = stringResource(R.string.pin_wrong_error)
    val lockedFmt = stringResource(R.string.pin_locked_error)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SurfaceWhite)
            .navigationBarsPadding()
            .imePadding()
            .testTag("screen_create_pin"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        RbbTopBar(
            title = if (requireCurrentPinVerification) {
                stringResource(R.string.security_change_pin)
            } else {
                stringResource(R.string.pin_create_title)
            },
            onBack = when (step) {
                2 -> {
                    { step = 1; confirmPin = ""; errorText = null }
                }
                1 -> if (requireCurrentPinVerification) {
                    { step = 0; firstPin = ""; currentPinInput = ""; errorText = null }
                } else onBack
                else -> onBack
            }
        )

        Spacer(Modifier.height(12.dp))
        Box(
            modifier = Modifier
                .size(84.dp)
                .clip(CircleShape)
                .background(if (step == 0) SoftGreenSurface else IceBlueSurface),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (step == 0) Icons.Filled.Shield else Icons.Filled.Lock,
                contentDescription = null,
                tint = if (step == 0) StatusGreen else BrandBlue,
                modifier = Modifier.size(40.dp)
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = when (step) {
                0 -> stringResource(R.string.pin_verify_current_heading)
                1 -> if (requireCurrentPinVerification) {
                    stringResource(R.string.pin_enter_new_heading, pinLength)
                } else {
                    stringResource(R.string.pin_create_heading)
                }
                else -> stringResource(R.string.pin_confirm_heading)
            },
            style = MaterialTheme.typography.headlineSmall,
            color = NavyPrimary
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = if (step == 0) {
                stringResource(R.string.pin_verify_current_subtitle)
            } else {
                stringResource(R.string.pin_create_subtitle)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 32.dp)
        )
        Spacer(Modifier.height(10.dp))
        if (step == 1) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(4, 6).forEach { len ->
                    val sel = pinLength == len
                    Surface(
                        modifier = Modifier
                            .clickable {
                                pinLength = len; firstPin = ""; confirmPin = ""; errorText = null
                            }
                            .testTag("pin_length_$len"),
                        shape = RoundedCornerShape(18.dp),
                        color = if (sel) NavyPrimary else IceBlueSurface
                    ) {
                        Text(
                            text = "$len Digits",
                            color = if (sel) Color.White else NavyPrimary,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(20.dp))
        PinDotsRow(length = activeTargetLength, filledCount = activeValue.length)

        if (isVerifyingCurrent) {
            Spacer(Modifier.height(10.dp))
            CircularProgressIndicator(
                color = NavyPrimary,
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(22.dp)
            )
        } else if (!errorText.isNullOrBlank()) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = errorText!!,
                color = StatusRed,
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 24.dp)
            )
        }

        Spacer(Modifier.weight(1f))

        PinNumberPad(
            onDigit = { digit ->
                if (isVerifyingCurrent) return@PinNumberPad
                errorText = null
                when (step) {
                    0 -> if (currentPinInput.length < existingLength) currentPinInput += digit
                    1 -> if (firstPin.length < pinLength) firstPin += digit
                    else -> if (confirmPin.length < pinLength) confirmPin += digit
                }
            },
            onBackspace = {
                if (isVerifyingCurrent) return@PinNumberPad
                errorText = null
                when (step) {
                    0 -> if (currentPinInput.isNotEmpty()) currentPinInput = currentPinInput.dropLast(1)
                    1 -> if (firstPin.isNotEmpty()) firstPin = firstPin.dropLast(1)
                    else -> if (confirmPin.isNotEmpty()) confirmPin = confirmPin.dropLast(1)
                }
            }
        )

        Box(modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp)) {
            RbbPrimaryButton(
                text = when (step) {
                    0 -> stringResource(R.string.pin_verify_continue)
                    1 -> stringResource(R.string.action_continue)
                    else -> stringResource(R.string.pin_create_action)
                },
                enabled = !isVerifyingCurrent && activeValue.length == activeTargetLength,
                testTag = "create_pin_submit",
                onClick = {
                    when (step) {
                        0 -> {
                            isVerifyingCurrent = true
                            scope.launch {
                                when (val res = securityManager.verifyPin(currentPinInput)) {
                                    PinSecurityManager.PinVerifyResult.Success,
                                    PinSecurityManager.PinVerifyResult.NoPinSet -> {
                                        isVerifyingCurrent = false
                                        errorText = null
                                        step = 1
                                    }
                                    is PinSecurityManager.PinVerifyResult.WrongPin -> {
                                        isVerifyingCurrent = false
                                        currentPinInput = ""
                                        errorText = String.format(wrongFmt, res.remainingAttempts)
                                    }
                                    is PinSecurityManager.PinVerifyResult.LockedOut -> {
                                        isVerifyingCurrent = false
                                        currentPinInput = ""
                                        errorText = String.format(lockedFmt, res.remainingSeconds)
                                    }
                                }
                            }
                        }
                        1 -> {
                            step = 2
                        }
                        else -> {
                            if (confirmPin != firstPin) {
                                errorText = mismatchMsg
                                confirmPin = ""
                            } else {
                                scope.launch {
                                    securityManager.savePin(firstPin)
                                    onPinCreated()
                                }
                            }
                        }
                    }
                }
            )
        }
    }
}

/**
 * Screen 04: Verify App PIN (auto-unlocks on final digit, with real BiometricPrompt, rate limiting & Google recovery)
 */
@Composable
fun VerifyPinScreen(
    securityManager: PinSecurityManager,
    expectedPinLength: Int = 4,
    biometricEnabled: Boolean = false,
    onUnlocked: () -> Unit,
    onRecoverWithGoogle: () -> Unit
) {
    val context = LocalContext.current
    val targetLength = if (expectedPinLength == 6) 6 else 4
    var enteredPin by remember { mutableStateOf("") }
    var isVerifying by remember { mutableStateOf(false) }
    var hasUnlocked by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var showRecoveryConfirm by remember { mutableStateOf(false) }
    var biometricPromptedOnce by remember { mutableStateOf(false) }

    val biometricAvailable = remember(context, biometricEnabled) {
        biometricEnabled && BiometricAuthHelper.checkAvailability(context) == BiometricAvailability.AVAILABLE
    }
    val bioTitle = stringResource(R.string.biometric_prompt_unlock_title)
    val bioSubtitle = stringResource(R.string.biometric_prompt_unlock_subtitle)
    val bioUsePin = stringResource(R.string.biometric_use_pin)

    val launchBiometricPrompt = {
        if (!hasUnlocked) {
            BiometricAuthHelper.authenticate(
                context = context,
                title = bioTitle,
                subtitle = bioSubtitle,
                negativeButtonText = bioUsePin,
                onSuccess = {
                    if (!hasUnlocked) {
                        hasUnlocked = true
                        onUnlocked()
                    }
                },
                onError = { msg -> errorText = msg },
                onCancelled = { /* User chose to enter PIN */ }
            )
        }
    }

    LaunchedEffect(biometricAvailable) {
        if (biometricAvailable && !biometricPromptedOnce && !hasUnlocked) {
            biometricPromptedOnce = true
            launchBiometricPrompt()
        }
    }

    val wrongFmt = stringResource(R.string.pin_wrong_error)
    val lockedFmt = stringResource(R.string.pin_locked_error)

    LaunchedEffect(enteredPin, targetLength) {
        if (enteredPin.length == targetLength && !isVerifying && !hasUnlocked) {
            isVerifying = true
            when (val res = securityManager.verifyPin(enteredPin)) {
                PinSecurityManager.PinVerifyResult.Success,
                PinSecurityManager.PinVerifyResult.NoPinSet -> {
                    hasUnlocked = true
                    isVerifying = false
                    onUnlocked()
                }
                is PinSecurityManager.PinVerifyResult.WrongPin -> {
                    enteredPin = ""
                    errorText = String.format(wrongFmt, res.remainingAttempts)
                    isVerifying = false
                }
                is PinSecurityManager.PinVerifyResult.LockedOut -> {
                    enteredPin = ""
                    errorText = String.format(lockedFmt, res.remainingSeconds)
                    isVerifying = false
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SurfaceWhite)
            .navigationBarsPadding()
            .imePadding()
            .testTag("screen_verify_pin"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        RbbTopBar(title = stringResource(R.string.pin_verify_title))

        Spacer(Modifier.height(14.dp))
        Box(
            modifier = Modifier
                .size(84.dp)
                .clip(CircleShape)
                .background(SoftGreenSurface),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.Shield, contentDescription = null, tint = StatusGreen, modifier = Modifier.size(42.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.pin_verify_heading_dynamic, targetLength),
            style = MaterialTheme.typography.headlineSmall,
            color = NavyPrimary
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.pin_verify_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
        )
        Spacer(Modifier.height(22.dp))

        PinDotsRow(length = targetLength, filledCount = enteredPin.length)

        if (isVerifying) {
            Spacer(Modifier.height(12.dp))
            CircularProgressIndicator(
                color = NavyPrimary,
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(22.dp)
            )
        } else if (!errorText.isNullOrBlank()) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = errorText!!,
                color = StatusRed,
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 24.dp)
            )
        }

        Spacer(Modifier.height(8.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (biometricAvailable) {
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .clickable { launchBiometricPrompt() }
                        .testTag("verify_pin_biometric_button"),
                    shape = RoundedCornerShape(20.dp),
                    color = SoftGreenSurface,
                    border = BorderStroke(1.dp, StatusGreen.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Filled.Fingerprint,
                            contentDescription = stringResource(R.string.biometric_unlock_action),
                            tint = StatusGreen,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.biometric_unlock_action),
                            style = MaterialTheme.typography.labelMedium,
                            color = StatusGreen,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
            TextButton(
                onClick = { showRecoveryConfirm = !showRecoveryConfirm },
                modifier = Modifier.testTag("forgot_pin_button")
            ) {
                Text(stringResource(R.string.pin_forgot), color = BrandBlue, fontWeight = FontWeight.SemiBold)
            }
        }

        if (showRecoveryConfirm) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                shape = RoundedCornerShape(12.dp),
                color = IceBlueSurface
            ) {
                Column(modifier = Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        stringResource(R.string.pin_recovery_notice),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = onRecoverWithGoogle) {
                        Text(stringResource(R.string.pin_recover_google), color = NavyPrimary, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        Spacer(Modifier.weight(1f))

        PinNumberPad(
            onDigit = { digit ->
                if (!isVerifying && !hasUnlocked && enteredPin.length < targetLength) {
                    errorText = null
                    enteredPin += digit
                }
            },
            onBackspace = {
                if (!isVerifying && !hasUnlocked && enteredPin.isNotEmpty()) {
                    errorText = null
                    enteredPin = enteredPin.dropLast(1)
                }
            }
        )

        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun PinDotsRow(length: Int, filledCount: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        repeat(length) { idx ->
            val filled = idx < filledCount
            Surface(
                modifier = Modifier.size(52.dp),
                shape = RoundedCornerShape(14.dp),
                color = SurfaceWhite,
                border = BorderStroke(1.5.dp, if (filled) NavyPrimary else BorderSubtle)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (filled) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(NavyPrimary)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PinNumberPad(
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit
) {
    val rows = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9"),
        listOf("", "0", "DEL")
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 36.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                row.forEach { key ->
                    if (key.isEmpty()) {
                        Spacer(Modifier.size(64.dp))
                    } else if (key == "DEL") {
                        Surface(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onBackspace)
                                .testTag("pin_key_backspace"),
                            shape = CircleShape,
                            color = IceBlueSurface
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.AutoMirrored.Filled.Backspace, contentDescription = "Backspace", tint = NavyPrimary)
                            }
                        }
                    } else {
                        Surface(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .clickable { onDigit(key) }
                                .testTag("pin_key_$key"),
                            shape = CircleShape,
                            color = IceBlueSurface
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(key, style = MaterialTheme.typography.titleLarge, color = NavyPrimary)
                            }
                        }
                    }
                }
            }
        }
    }
}
