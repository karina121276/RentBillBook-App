package com.thecorporatedeveloper.rentbillbook.feature.settings

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.thecorporatedeveloper.rentbillbook.R
import com.thecorporatedeveloper.rentbillbook.core.common.AttachmentStorageManager
import com.thecorporatedeveloper.rentbillbook.core.common.rememberCameraCaptureController
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbPrimaryButton
import com.thecorporatedeveloper.rentbillbook.core.paymentqr.OwnerPaymentQrHelper
import com.thecorporatedeveloper.rentbillbook.core.paymentqr.PaymentQrDisplayMode
import com.thecorporatedeveloper.rentbillbook.core.paymentqr.UpiIdValidationError
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookUiState
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookViewModel
import com.thecorporatedeveloper.rentbillbook.ui.theme.BorderSubtle
import com.thecorporatedeveloper.rentbillbook.ui.theme.BrandBlue
import com.thecorporatedeveloper.rentbillbook.ui.theme.IceBlueSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.LightBlueCard
import com.thecorporatedeveloper.rentbillbook.ui.theme.NavyPrimary
import com.thecorporatedeveloper.rentbillbook.ui.theme.SettingsBlueBorder
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftGreenSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftOrangeSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftRedSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusGreen
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusOrange
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusRed
import com.thecorporatedeveloper.rentbillbook.ui.theme.SurfaceWhite
import com.thecorporatedeveloper.rentbillbook.ui.theme.TextPrimary
import com.thecorporatedeveloper.rentbillbook.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Payment QR & UPI Settings screen allowing the property owner to configure their
 * Owner Name, UPI ID (VPA), uploaded QR code image (PNG/JPG), and payment instructions.
 *
 * Configured details automatically render in the SCAN & PAY section of every generated Bill PDF.
 */
@Composable
fun PaymentQrSettingsScreen(
    state: RentBillBookUiState,
    viewModel: RentBillBookViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val landlord = state.landlord
    val landlordId = landlord?.landlordId.orEmpty()

    var ownerName by remember(landlord?.landlordId) {
        mutableStateOf(landlord?.paymentOwnerName ?: landlord?.fullName.orEmpty())
    }
    var upiId by remember(landlord?.landlordId) {
        mutableStateOf(landlord?.paymentUpiId.orEmpty())
    }
    var instructions by remember(landlord?.landlordId) {
        mutableStateOf(landlord?.paymentInstructions.orEmpty())
    }

    // Track local staged QR changes before saving
    var stagedQrUri by remember(landlord?.landlordId) { mutableStateOf<Uri?>(null) }
    var markedRemoveQr by remember(landlord?.landlordId) { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var qrUploadError by remember { mutableStateOf<String?>(null) }

    val savedQrFile: File? = remember(landlord?.paymentQrImagePath, landlord?.paymentQrFileName, landlordId) {
        if (!landlord?.paymentQrImagePath.isNullOrBlank() || !landlord?.paymentQrFileName.isNullOrBlank()) {
            AttachmentStorageManager.findOwnerPaymentQrFile(context, landlordId, landlord.paymentQrImagePath)
        } else {
            null
        }
    }

    val hasActiveUploadedQr = stagedQrUri != null || (!markedRemoveQr && savedQrFile != null)
    val upiError = remember(upiId) { OwnerPaymentQrHelper.validateUpiId(upiId) }
    val validUpiUri = remember(upiId, ownerName) {
        OwnerPaymentQrHelper.buildStaticUpiUri(upiId, ownerName)
    }

    val unsupportedImageMsg = stringResource(R.string.payment_qr_error_invalid_image)
    val cameraDeniedMsg = stringResource(R.string.payment_qr_camera_permission_denied)
    val savedSuccessMsg = stringResource(R.string.payment_qr_saved_success)
    val defaultInstructionText = stringResource(R.string.payment_qr_default_instructions)

    fun handlePickedQrUri(uri: Uri) {
        val bytes = AttachmentStorageManager.readBytesFromLocalUriOrPath(context, uri.toString())
        val mime = bytes?.let { AttachmentStorageManager.detectPngOrJpegMime(it) }
        if (mime == null) {
            qrUploadError = unsupportedImageMsg
        } else {
            qrUploadError = null
            stagedQrUri = uri
            markedRemoveQr = false
        }
    }

    val galleryPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            handlePickedQrUri(uri)
        }
    }

    val cameraCapture = rememberCameraCaptureController(
        prefix = "owner_payment_qr_capture",
        onCaptured = { uri -> handlePickedQrUri(uri) },
        onPermissionDenied = { viewModel.showMessage(cameraDeniedMsg) }
    )

    // Decode uploaded preview OR generate static UPI QR preview asynchronously
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var previewMode by remember { mutableStateOf(PaymentQrDisplayMode.NONE) }

    LaunchedEffect(stagedQrUri, markedRemoveQr, savedQrFile?.absolutePath, validUpiUri) {
        val (newBitmap, newMode) = withContext(Dispatchers.IO) {
            when {
                stagedQrUri != null -> {
                    val bmp = runCatching {
                        context.contentResolver.openInputStream(stagedQrUri!!)?.use { input ->
                            val bytes = input.readBytes()
                            android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        }
                    }.getOrNull()?.takeIf { OwnerPaymentQrHelper.isValidQrBitmap(it) }
                    bmp to if (bmp != null) PaymentQrDisplayMode.UPLOADED_QR else PaymentQrDisplayMode.NONE
                }
                !markedRemoveQr && savedQrFile != null -> {
                    val bmp = OwnerPaymentQrHelper.decodeLocalQrBitmap(savedQrFile, maxDimensionPx = 768)
                    bmp to if (bmp != null) PaymentQrDisplayMode.UPLOADED_QR else PaymentQrDisplayMode.NONE
                }
                validUpiUri != null -> {
                    val bmp = OwnerPaymentQrHelper.generateUpiQrBitmap(validUpiUri, sizePx = 512)
                    bmp to if (bmp != null) PaymentQrDisplayMode.GENERATED_UPI_QR else PaymentQrDisplayMode.NONE
                }
                else -> null to PaymentQrDisplayMode.NONE
            }
        }
        val old = previewBitmap
        previewBitmap = newBitmap
        previewMode = newMode
        if (old != null && old !== newBitmap && !old.isRecycled) {
            old.recycle()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            previewBitmap?.takeIf { !it.isRecycled }?.recycle()
        }
    }

    SettingsBackdropBox {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .imePadding()
                .testTag("screen_payment_qr_settings"),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            SettingsSubTopBar(
                title = stringResource(R.string.payment_qr_settings_title),
                onBack = onBack,
                backTestTag = "payment_qr_back_button"
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header info banner
                SettingsSurfaceCard(
                    containerColor = LightBlueCard,
                    borderColor = SettingsBlueBorder,
                    contentPadding = 14.dp,
                    cornerRadius = 18.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PastelIconTile(
                            icon = Icons.Filled.QrCode2,
                            tint = BrandBlue,
                            containerColor = SurfaceWhite
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.payment_qr_header_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = NavyPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.payment_qr_header_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }

                // 1. Owner UPI & Payment Details Form Card
                SettingsSurfaceCard(
                    contentPadding = 16.dp,
                    cornerRadius = 20.dp,
                    modifier = Modifier.testTag("payment_qr_form_card")
                ) {
                    Text(
                        text = stringResource(R.string.payment_qr_details_section_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = NavyPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(12.dp))

                    OutlinedTextField(
                        value = ownerName,
                        onValueChange = {
                            if (it.length <= OwnerPaymentQrHelper.MAX_OWNER_NAME_LENGTH) {
                                ownerName = it
                            }
                        },
                        label = { Text(stringResource(R.string.payment_qr_owner_name_label)) },
                        placeholder = { Text(stringResource(R.string.payment_qr_owner_name_hint)) },
                        leadingIcon = {
                            Icon(Icons.Filled.Person, contentDescription = null, tint = BrandBlue)
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("payment_qr_owner_name_input")
                    )

                    Spacer(Modifier.height(12.dp))

                    val upiErrorText = when (upiError) {
                        UpiIdValidationError.INVALID_FORMAT -> stringResource(R.string.payment_qr_upi_invalid_error)
                        UpiIdValidationError.TOO_LONG -> stringResource(R.string.payment_qr_upi_too_long_error)
                        UpiIdValidationError.NONE -> null
                    }

                    OutlinedTextField(
                        value = upiId,
                        onValueChange = { raw ->
                            upiId = raw.replace("\n", "")
                        },
                        label = { Text(stringResource(R.string.payment_qr_upi_id_label)) },
                        placeholder = { Text(stringResource(R.string.payment_qr_upi_id_hint)) },
                        leadingIcon = {
                            Icon(Icons.Filled.AccountBalanceWallet, contentDescription = null, tint = BrandBlue)
                        },
                        isError = upiErrorText != null,
                        supportingText = {
                            Text(
                                text = upiErrorText ?: stringResource(R.string.payment_qr_upi_helper),
                                color = if (upiErrorText != null) StatusRed else TextSecondary
                            )
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("payment_qr_upi_id_input")
                    )

                    Spacer(Modifier.height(12.dp))

                    OutlinedTextField(
                        value = instructions,
                        onValueChange = {
                            if (it.length <= OwnerPaymentQrHelper.MAX_INSTRUCTIONS_LENGTH) {
                                instructions = it
                            }
                        },
                        label = { Text(stringResource(R.string.payment_qr_instructions_label)) },
                        placeholder = { Text(defaultInstructionText) },
                        minLines = 2,
                        maxLines = 4,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("payment_qr_instructions_input")
                    )
                }

                // 2. QR Code Image Management Card
                SettingsSurfaceCard(
                    contentPadding = 16.dp,
                    cornerRadius = 20.dp,
                    modifier = Modifier.testTag("payment_qr_image_card")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.payment_qr_image_section_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = NavyPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        SettingsPillBadge(
                            text = when (previewMode) {
                                PaymentQrDisplayMode.UPLOADED_QR -> stringResource(R.string.payment_qr_badge_uploaded)
                                PaymentQrDisplayMode.GENERATED_UPI_QR -> stringResource(R.string.payment_qr_badge_auto_upi)
                                PaymentQrDisplayMode.NONE -> stringResource(R.string.payment_qr_badge_not_set)
                            },
                            textColor = when (previewMode) {
                                PaymentQrDisplayMode.UPLOADED_QR -> StatusGreen
                                PaymentQrDisplayMode.GENERATED_UPI_QR -> BrandBlue
                                PaymentQrDisplayMode.NONE -> StatusOrange
                            },
                            containerColor = when (previewMode) {
                                PaymentQrDisplayMode.UPLOADED_QR -> SoftGreenSurface
                                PaymentQrDisplayMode.GENERATED_UPI_QR -> IceBlueSurface
                                PaymentQrDisplayMode.NONE -> SoftOrangeSurface
                            },
                            modifier = Modifier.testTag("payment_qr_mode_badge")
                        )
                    }

                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.payment_qr_image_formats_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )

                    if (!qrUploadError.isNullOrBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Surface(
                            color = SoftRedSurface,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = qrUploadError!!,
                                color = StatusRed,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                galleryPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, BrandBlue),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = IceBlueSurface,
                                contentColor = NavyPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("payment_qr_upload_gallery_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PhotoLibrary,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.payment_qr_upload_gallery),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2
                            )
                        }

                        OutlinedButton(
                            onClick = { cameraCapture.capture() },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, BrandBlue),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = SurfaceWhite,
                                contentColor = NavyPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("payment_qr_capture_camera_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CameraAlt,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.payment_qr_scan_or_capture),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2
                            )
                        }
                    }

                    if (hasActiveUploadedQr) {
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    galleryPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, BorderSubtle),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("payment_qr_replace_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.payment_qr_replace),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    stagedQrUri = null
                                    markedRemoveQr = true
                                    qrUploadError = null
                                },
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, StatusRed),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = SoftRedSurface,
                                    contentColor = StatusRed
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("payment_qr_remove_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DeleteOutline,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.payment_qr_remove),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                // 3. Live Bill PDF Payment Preview Card
                SettingsSurfaceCard(
                    contentPadding = 16.dp,
                    cornerRadius = 20.dp,
                    borderColor = SettingsBlueBorder,
                    modifier = Modifier.testTag("payment_qr_preview_card")
                ) {
                    Text(
                        text = stringResource(R.string.payment_qr_preview_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = NavyPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(10.dp))

                    val bmp = previewBitmap
                    if (bmp != null && !bmp.isRecycled && previewMode != PaymentQrDisplayMode.NONE) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = IceBlueSurface,
                            border = BorderStroke(1.dp, SettingsBlueBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.pdf_scan_and_pay_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = NavyPrimary,
                                    fontWeight = FontWeight.ExtraBold
                                )

                                // Aspect-ratio-preserving crisp white QR container
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color.White,
                                    border = BorderStroke(1.dp, BorderSubtle),
                                    modifier = Modifier
                                        .size(184.dp)
                                        .testTag("payment_qr_preview_image")
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = stringResource(R.string.payment_qr_preview_cd),
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }

                                val displayOwner = ownerName.trim()
                                if (displayOwner.isNotEmpty()) {
                                    Text(
                                        text = stringResource(R.string.payment_qr_preview_owner, displayOwner),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                        textAlign = TextAlign.Center
                                    )
                                }

                                val displayUpi = upiId.trim()
                                if (displayUpi.isNotEmpty() && upiError == UpiIdValidationError.NONE) {
                                    Text(
                                        text = stringResource(R.string.payment_qr_preview_upi, displayUpi),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = BrandBlue,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    )
                                }

                                Text(
                                    text = instructions.trim().ifEmpty { defaultInstructionText },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = IceBlueSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("payment_qr_empty_preview")
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.QrCode2,
                                    contentDescription = null,
                                    tint = BrandBlue.copy(alpha = 0.6f),
                                    modifier = Modifier.size(40.dp)
                                )
                                Text(
                                    text = stringResource(R.string.payment_qr_empty_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = NavyPrimary,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = stringResource(R.string.payment_qr_empty_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }

                // Payment safety & storage transparency note
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = IceBlueSurface,
                    border = BorderStroke(1.dp, SettingsBlueBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Info,
                            contentDescription = null,
                            tint = BrandBlue,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.payment_qr_safety_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }

                // 4. Save Payment Details CTA
                RbbPrimaryButton(
                    text = if (isSaving) {
                        stringResource(R.string.payment_qr_saving)
                    } else {
                        stringResource(R.string.payment_qr_save_button)
                    },
                    enabled = !isSaving && upiError == UpiIdValidationError.NONE,
                    onClick = {
                        isSaving = true
                        viewModel.updateOwnerPaymentSettings(
                            ownerName = ownerName,
                            upiId = upiId,
                            paymentInstructions = instructions,
                            newQrSourceUriOrPath = stagedQrUri?.toString(),
                            removeQrImage = markedRemoveQr && stagedQrUri == null
                        ) { res ->
                            isSaving = false
                            res.onSuccess {
                                stagedQrUri = null
                                markedRemoveQr = false
                                qrUploadError = null
                                viewModel.showMessage(savedSuccessMsg)
                            }.onFailure { err ->
                                viewModel.showMessage(err.message ?: unsupportedImageMsg)
                            }
                        }
                    },
                    testTag = "payment_qr_save_btn",
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                )

                Spacer(Modifier.height(12.dp))
            }
        }
    }
}
