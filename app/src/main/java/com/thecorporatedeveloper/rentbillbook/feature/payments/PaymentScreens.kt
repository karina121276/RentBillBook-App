package com.thecorporatedeveloper.rentbillbook.feature.payments

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.thecorporatedeveloper.rentbillbook.R
import com.thecorporatedeveloper.rentbillbook.core.common.AttachmentStorageManager
import com.thecorporatedeveloper.rentbillbook.core.common.DateUtils
import com.thecorporatedeveloper.rentbillbook.core.common.MediaHelper
import com.thecorporatedeveloper.rentbillbook.core.common.MoneyFormatter
import com.thecorporatedeveloper.rentbillbook.core.common.PaymentDuplicateDetector
import com.thecorporatedeveloper.rentbillbook.core.common.PaymentOcrResult
import com.thecorporatedeveloper.rentbillbook.core.common.PaymentScreenshotOcrExtractor
import com.thecorporatedeveloper.rentbillbook.core.common.SharedPaymentIntake
import com.thecorporatedeveloper.rentbillbook.core.common.SharedPaymentIntentHandler
import com.thecorporatedeveloper.rentbillbook.core.common.rememberCameraCaptureController
import com.thecorporatedeveloper.rentbillbook.core.database.DocumentEntity
import com.thecorporatedeveloper.rentbillbook.core.designsystem.BillStatusPill
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbAmountField
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbBottomFormCtaBar
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbCard
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbDatePickerField
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbEmptyState
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbFilterChipsRow
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbFormField
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbFormHeaderBanner
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbKeyValueRow
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbMenuRow
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbOutlinedButton
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbPrimaryButton
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbTopBar
import com.thecorporatedeveloper.rentbillbook.core.common.WhatsAppPdfShareResult
import com.thecorporatedeveloper.rentbillbook.core.designsystem.EntityDeleteArchiveDialog
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RentBillBookLogo
import com.thecorporatedeveloper.rentbillbook.core.designsystem.StatusPill
import com.thecorporatedeveloper.rentbillbook.core.designsystem.WhatsAppFallbackPayload
import com.thecorporatedeveloper.rentbillbook.core.designsystem.WhatsAppShareFallbackDialog
import com.thecorporatedeveloper.rentbillbook.core.pdf.PdfExportService
import com.thecorporatedeveloper.rentbillbook.domain.model.EntityDeleteImpact
import com.thecorporatedeveloper.rentbillbook.domain.model.PaymentMethod
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookUiState
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookViewModel
import com.thecorporatedeveloper.rentbillbook.feature.tenants.formatFileSize
import com.thecorporatedeveloper.rentbillbook.feature.tenants.resolveUriMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import com.thecorporatedeveloper.rentbillbook.ui.theme.BorderSubtle
import com.thecorporatedeveloper.rentbillbook.ui.theme.BrandBlue
import com.thecorporatedeveloper.rentbillbook.ui.theme.DividerLight
import com.thecorporatedeveloper.rentbillbook.ui.theme.IceBlueSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.LightBlueCard
import com.thecorporatedeveloper.rentbillbook.ui.theme.NavyPrimary
import com.thecorporatedeveloper.rentbillbook.ui.theme.ScreenBackground
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftBeige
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

/**
 * Screen 27: Record Payment
 */
@Composable
fun RecordPaymentScreen(
    preselectedBillId: String?,
    preselectedTenantId: String?,
    state: RentBillBookUiState,
    viewModel: RentBillBookViewModel,
    onBack: () -> Unit,
    onSavedOpenReceipt: (String) -> Unit,
    fromSharedOcr: Boolean = false
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val pendingIntake by viewModel.pendingSharedPaymentIntake.collectAsStateWithLifecycle()

    var activeIntake by remember { mutableStateOf<SharedPaymentIntake?>(null) }
    val isSharedOcrMode = fromSharedOcr || pendingIntake != null || activeIntake != null

    val unitsById = remember(state.units) { state.units.associateBy { it.unitId } }
    val propsById = remember(state.properties) { state.properties.associateBy { it.propertyId } }
    val tenantsById = remember(state.tenants) { state.tenants.associateBy { it.tenantId } }
    val activeTenanciesByTenant = remember(state.tenancies) {
        state.tenancies.filter { it.tenancyStatus == "ACTIVE" }.groupBy { it.tenantId }
    }

    var selectedTenantId by remember(preselectedTenantId, isSharedOcrMode) {
        mutableStateOf(preselectedTenantId ?: "")
    }

    val allUnpaidBills = remember(state.bills, preselectedBillId) {
        state.bills.filter { b ->
            b.remainingAmountPaise > 0L || b.billId == preselectedBillId
        }.sortedWith(
            compareByDescending<com.thecorporatedeveloper.rentbillbook.core.database.BillEntity> { it.billingPeriodStart }
                .thenByDescending { it.billDate }
        )
    }

    val unpaidBills = remember(allUnpaidBills, selectedTenantId, preselectedBillId) {
        if (selectedTenantId.isBlank()) allUnpaidBills
        else allUnpaidBills.filter { it.tenantId == selectedTenantId || it.billId == preselectedBillId }
    }

    val selectableTenants = remember(state.tenants, allUnpaidBills) {
        val tenantsWithUnpaid = allUnpaidBills.map { it.tenantId }.toSet()
        state.tenants.sortedWith(
            compareByDescending<com.thecorporatedeveloper.rentbillbook.core.database.TenantEntity> { it.tenantId in tenantsWithUnpaid }
                .thenBy { it.fullName.lowercase() }
        )
    }

    var selectedBillId by remember(preselectedBillId, isSharedOcrMode) {
        mutableStateOf(
            when {
                !preselectedBillId.isNullOrBlank() -> preselectedBillId
                isSharedOcrMode -> ""
                else -> unpaidBills.firstOrNull()?.billId ?: ""
            }
        )
    }

    // In standard (non-OCR) flow, if bills load asynchronously after initial composition, auto-select the first unpaid bill.
    LaunchedEffect(unpaidBills, isSharedOcrMode, preselectedBillId) {
        if (!isSharedOcrMode && selectedBillId.isBlank() && unpaidBills.isNotEmpty()) {
            selectedBillId = preselectedBillId ?: unpaidBills.first().billId
        }
    }

    val selectedBill = unpaidBills.firstOrNull { it.billId == selectedBillId }
        ?: state.bills.firstOrNull { it.billId == selectedBillId }

    var amountText by remember {
        mutableStateOf(
            if (isSharedOcrMode) ""
            else selectedBill?.let { MoneyFormatter.paiseToInputString(it.remainingAmountPaise) } ?: ""
        )
    }
    var paymentMethod by remember { mutableStateOf(if (isSharedOcrMode) "" else "UPI") }
    var paymentDate by remember { mutableStateOf(if (isSharedOcrMode) "" else DateUtils.todayIso()) }
    var referenceNo by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var stagedAttachments by remember { mutableStateOf<List<RentBillBookViewModel.StagedAttachment>>(emptyList()) }
    var stagedFingerprints by remember { mutableStateOf<Map<String, String>>(emptyMap()) }

    var isExtractingOcr by remember { mutableStateOf(false) }
    var ocrResult by remember { mutableStateOf<PaymentOcrResult?>(null) }
    var ocrError by remember { mutableStateOf<String?>(null) }

    var showTenantMenu by remember { mutableStateOf(false) }
    var showBillMenu by remember { mutableStateOf(false) }
    var showDuplicateConfirmDialog by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    // Keep standard flow amount synced when selectedBill loads initially (never overwrite OCR or user input)
    LaunchedEffect(selectedBill?.billId, isSharedOcrMode) {
        if (!isSharedOcrMode && selectedBill != null && amountText.isBlank()) {
            amountText = MoneyFormatter.paiseToInputString(selectedBill.remainingAmountPaise)
        }
    }

    // Consume shared payment screenshot intake and run ML Kit OCR extraction
    LaunchedEffect(pendingIntake?.receivedAtMs) {
        val intake = pendingIntake ?: return@LaunchedEffect
        if (activeIntake?.receivedAtMs == intake.receivedAtMs) return@LaunchedEffect

        activeIntake = intake
        // Leave tenant and bill explicitly unselected for landlord review
        if (preselectedTenantId.isNullOrBlank()) selectedTenantId = ""
        if (preselectedBillId.isNullOrBlank()) selectedBillId = ""
        errorText = null
        ocrError = null
        ocrResult = null

        val newStaged = intake.images.map { img ->
            val fileUri = Uri.fromFile(File(img.localFilePath)).toString()
            RentBillBookViewModel.StagedAttachment(
                uriString = fileUri,
                fileName = img.fileName,
                mimeType = img.mimeType,
                fileSize = maxOf(1L, img.fileSizeBytes)
            )
        }
        val existingUris = stagedAttachments.map { it.uriString }.toSet()
        stagedAttachments = stagedAttachments + newStaged.filter { it.uriString !in existingUris }
        stagedFingerprints = stagedFingerprints + intake.images.associate { img ->
            Uri.fromFile(File(img.localFilePath)).toString() to img.sha256Fingerprint
        }

        val primaryImage = intake.images.firstOrNull()
        if (primaryImage != null) {
            isExtractingOcr = true
            val result = PaymentScreenshotOcrExtractor.extractFromFile(context, primaryImage.localFilePath)
            isExtractingOcr = false
            result.onSuccess { parsed ->
                ocrResult = parsed
                amountText = parsed.amountPaise?.let { MoneyFormatter.paiseToInputString(it) } ?: ""
                paymentDate = parsed.paymentDateIso ?: ""
                referenceNo = parsed.transactionReference ?: ""
                paymentMethod = parsed.paymentMethod ?: ""
            }.onFailure { err ->
                ocrError = err.message ?: "Could not read screenshot text. Please enter the payment details manually."
                amountText = ""
                paymentDate = ""
                referenceNo = ""
                paymentMethod = ""
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            viewModel.clearPendingSharedPaymentIntake()
        }
    }

    // Precompute SHA-256 hashes of existing payment proof documents on IO dispatcher for duplicate screenshot detection
    var existingDocFingerprints by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    LaunchedEffect(state.documents) {
        val proofDocs = state.documents.filter { !it.paymentId.isNullOrBlank() && it.storagePath.isNotBlank() }
        if (proofDocs.isEmpty()) {
            existingDocFingerprints = emptyMap()
        } else {
            existingDocFingerprints = withContext(Dispatchers.IO) {
                buildMap {
                    proofDocs.forEach { doc ->
                        SharedPaymentIntentHandler.computeSha256ForLocalFile(doc.storagePath)?.let { hash ->
                            put(doc.documentId, hash)
                        }
                    }
                }
            }
        }
    }

    val potentialDuplicates = remember(
        amountText,
        paymentDate,
        referenceNo,
        selectedBill?.billId,
        selectedBill?.tenantId,
        selectedTenantId,
        stagedFingerprints,
        state.payments,
        state.documents,
        existingDocFingerprints
    ) {
        val candidatePaise = MoneyFormatter.parseRupeesToPaise(amountText)
        PaymentDuplicateDetector.findPotentialDuplicates(
            candidateAmountPaise = candidatePaise,
            candidateDateIso = paymentDate,
            candidateReference = referenceNo,
            candidateBillId = selectedBill?.billId,
            candidateTenantId = selectedBill?.tenantId ?: selectedTenantId.ifBlank { null },
            candidateImageFingerprints = stagedFingerprints.values.toSet(),
            existingPayments = state.payments,
            existingDocuments = state.documents,
            existingDocFingerprintsByDocId = existingDocFingerprints
        )
    }

    fun stageUri(uri: Uri) {
        val meta = MediaHelper.resolveUriMetadata(context, uri)
        if (meta.fileSizeBytes > 10 * 1024 * 1024L) {
            errorText = "Attachment exceeds 10 MB limit (${meta.fileName})."
            return
        }
        errorText = null
        val uriStr = uri.toString()
        stagedAttachments = stagedAttachments + RentBillBookViewModel.StagedAttachment(
            uriString = uriStr,
            fileName = meta.fileName,
            mimeType = meta.mimeType,
            fileSize = maxOf(1L, meta.fileSizeBytes)
        )
        SharedPaymentIntentHandler.computeSha256ForLocalFile(uriStr)?.let { hash ->
            stagedFingerprints = stagedFingerprints + (uriStr to hash)
        }
    }

    val cameraCapture = rememberCameraCaptureController(
        prefix = "payment_proof",
        onCaptured = { uri -> stageUri(uri) },
        onPermissionDenied = {
            viewModel.showMessage("Camera permission denied. You can choose an image or PDF file instead.")
        }
    )

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            stageUri(uri)
        }
    }

    fun executePaymentSave(amountPaise: Long, validatedDate: String) {
        val billToPay = selectedBill ?: return
        if (isSaving) return
        isSaving = true
        errorText = null
        viewModel.recordPaymentWithAttachments(
            billId = billToPay.billId,
            amountPaise = amountPaise,
            paymentMethod = paymentMethod,
            paymentDate = validatedDate,
            transactionReference = referenceNo.trim().ifBlank { null },
            notes = notes.trim().ifBlank { null },
            attachments = stagedAttachments
        ) { res ->
            isSaving = false
            res.onSuccess { (payment, _) ->
                viewModel.clearPendingSharedPaymentIntake()
                viewModel.showMessage("Payment recorded!")
                onSavedOpenReceipt(payment.paymentId)
            }.onFailure { err ->
                errorText = err.message ?: "Could not record payment"
            }
        }
    }

    fun submitPayment(confirmDuplicateOverride: Boolean = false) {
        if (isSaving) return
        keyboardController?.hide()
        focusManager.clearFocus()
        if (selectedBill == null) {
            errorText = "Select a bill to record payment."
            return
        }
        val amountPaise = MoneyFormatter.parseRupeesToPaise(amountText)
        if (amountPaise == null || amountPaise <= 0L) {
            errorText = "Payment amount must be greater than zero."
            return
        }
        if (amountPaise > selectedBill.remainingAmountPaise) {
            errorText = "Overpayment is not allowed. Maximum allowed is ${MoneyFormatter.formatRupees(selectedBill.remainingAmountPaise)}."
            return
        }
        if (paymentMethod.isBlank()) {
            errorText = "Select a payment method before saving."
            return
        }
        val cleanDate = paymentDate.trim()
        val dateParts = cleanDate.split("-")
        val validIso = if (dateParts.size == 3) {
            PaymentScreenshotOcrExtractor.buildValidatedIsoDate(
                dateParts[0].toIntOrNull(),
                dateParts[1].toIntOrNull(),
                dateParts[2].toIntOrNull()
            )
        } else null
        if (validIso == null) {
            errorText = "Select a valid payment date before saving."
            return
        }
        if (potentialDuplicates.isNotEmpty() && !confirmDuplicateOverride) {
            showDuplicateConfirmDialog = true
            return
        }
        executePaymentSave(amountPaise, validIso)
    }

    Scaffold(
        containerColor = ScreenBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            RbbFormHeaderBanner(
                title = stringResource(R.string.record_payment_title),
                subtitle = stringResource(R.string.subtitle_record_payment),
                illustrationRes = R.drawable.ill_qa_record_payment,
                onBack = {
                    viewModel.clearPendingSharedPaymentIntake()
                    onBack()
                },
                bannerTestTag = "record_payment_hero_banner"
            )
        },
        bottomBar = {
            RbbBottomFormCtaBar {
                RbbPrimaryButton(
                    text = if (isSaving) "Saving..." else stringResource(R.string.action_save_payment),
                    icon = Icons.Filled.CheckCircle,
                    enabled = !isSaving && !isExtractingOcr,
                    onClick = { submitPayment(confirmDuplicateOverride = false) },
                    testTag = "save_payment_btn"
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // OCR Extraction Progress Card
            if (isExtractingOcr) {
                RbbCard(
                    containerColor = IceBlueSurface,
                    modifier = Modifier.testTag("ocr_loading_card")
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.5.dp,
                            color = BrandBlue
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = stringResource(R.string.ocr_extracting_payment),
                            style = MaterialTheme.typography.bodyMedium,
                            color = NavyPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // Shared Screenshot OCR Review Card (always requires manual confirmation; never auto-saves)
            if (!isExtractingOcr && (ocrResult != null || ocrError != null || activeIntake != null)) {
                val parsed = ocrResult
                RbbCard(
                    containerColor = LightBlueCard,
                    modifier = Modifier.testTag("ocr_review_card")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.ocr_review_banner_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = NavyPrimary,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        parsed?.detectedApp?.takeIf { it.isNotBlank() }?.let { appName ->
                            StatusPill(appName, SoftGreenSurface, StatusGreen)
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.ocr_review_disclaimer),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )

                    if (ocrError != null) {
                        Spacer(Modifier.height(8.dp))
                        Surface(shape = RoundedCornerShape(10.dp), color = SoftOrangeSurface) {
                            Text(
                                text = ocrError!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = StatusOrange,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    if (parsed != null) {
                        if (!parsed.payerInfo.isNullOrBlank() || !parsed.payeeInfo.isNullOrBlank()) {
                            Spacer(Modifier.height(8.dp))
                            if (!parsed.payerInfo.isNullOrBlank()) {
                                RbbKeyValueRow("Detected Payer", parsed.payerInfo)
                            }
                            if (!parsed.payeeInfo.isNullOrBlank()) {
                                RbbKeyValueRow("Detected Payee", parsed.payeeInfo)
                            }
                        }

                        if (parsed.missingFields.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = SoftOrangeSurface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ocr_missing_fields_banner")
                            ) {
                                Text(
                                    text = "Not detected — please review/enter: ${parsed.missingFields.joinToString(", ")}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = StatusOrange,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        if (parsed.warnings.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            parsed.warnings.forEach { warn ->
                                Text(
                                    text = "• $warn",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StatusOrange
                                )
                            }
                        }
                    }

                    val skipped = activeIntake?.skippedCount ?: 0
                    if (skipped > 0) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "$skipped unsupported or oversized file(s) were skipped.",
                            style = MaterialTheme.typography.labelSmall,
                            color = StatusOrange
                        )
                    }
                }
            }

            // Potential Duplicate Payment Warning Card
            if (potentialDuplicates.isNotEmpty()) {
                RbbCard(
                    containerColor = SoftOrangeSurface,
                    modifier = Modifier.testTag("duplicate_payment_warning_card")
                ) {
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(
                            imageVector = Icons.Filled.Warning,
                            contentDescription = "Duplicate payment warning",
                            tint = StatusOrange,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.ocr_duplicate_warning_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = StatusOrange,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(4.dp))
                            potentialDuplicates.forEach { dup ->
                                Text(
                                    text = "• ${dup.reason}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextPrimary
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "You will be asked to confirm before saving to avoid duplicate payment entries.",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }

            // Tenant Selector (shown in Shared OCR flow or when no specific bill was preselected)
            if (isSharedOcrMode || (preselectedBillId.isNullOrBlank() && preselectedTenantId.isNullOrBlank())) {
                val chosenTenant = selectedTenantId.takeIf { it.isNotBlank() }?.let { tenantsById[it] }
                    ?: selectedBill?.let { tenantsById[it.tenantId] }
                val chosenTenancies = chosenTenant?.let { activeTenanciesByTenant[it.tenantId].orEmpty() }.orEmpty()
                val chosenRoomNames = chosenTenancies.mapNotNull { unitsById[it.unitId]?.unitName }.distinct().joinToString(", ").ifBlank { null }
                val chosenPropNames = chosenTenancies.mapNotNull { propsById[it.propertyId]?.propertyName }.distinct().joinToString(", ").ifBlank { null }

                Box {
                    RbbCard(
                        containerColor = SurfaceWhite,
                        onClick = { showTenantMenu = true },
                        modifier = Modifier.testTag("select_tenant_for_payment_card")
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(IceBlueSurface),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Filled.Person, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(20.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = chosenTenant?.fullName ?: stringResource(R.string.ocr_select_tenant_prompt),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (chosenTenant != null) NavyPrimary else TextSecondary,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (chosenTenant != null) {
                                        listOfNotNull(
                                            chosenRoomNames,
                                            chosenPropNames,
                                            chosenTenant.mobileNumber.takeIf { it.isNotBlank() }
                                        ).joinToString(" • ").ifBlank { "Selected tenant" }
                                    } else {
                                        "Choose tenant to filter unpaid bills, or select a bill directly below"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = NavyPrimary)
                        }
                    }
                    DropdownMenu(expanded = showTenantMenu, onDismissRequest = { showTenantMenu = false }) {
                        DropdownMenuItem(
                            text = { Text("All Tenants (${allUnpaidBills.size} unpaid bills)") },
                            onClick = {
                                selectedTenantId = ""
                                showTenantMenu = false
                            },
                            modifier = Modifier.testTag("tenant_option_all")
                        )
                        selectableTenants.forEach { t ->
                            val tUnpaidCount = allUnpaidBills.count { it.tenantId == t.tenantId }
                            val tUnit = activeTenanciesByTenant[t.tenantId].orEmpty()
                                .mapNotNull { unitsById[it.unitId]?.unitName }
                                .distinct()
                                .joinToString(", ")
                                .ifBlank { null }
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        buildString {
                                            append(t.fullName)
                                            if (!tUnit.isNullOrBlank()) append(" • $tUnit")
                                            append(" ($tUnpaidCount unpaid)")
                                        }
                                    )
                                },
                                onClick = {
                                    selectedTenantId = t.tenantId
                                    if (selectedBill?.tenantId != t.tenantId) {
                                        selectedBillId = ""
                                    }
                                    errorText = null
                                    showTenantMenu = false
                                },
                                modifier = Modifier.testTag("tenant_option_${t.tenantId}")
                            )
                        }
                    }
                }
            }

            // Bill Selector Card
            Box {
                RbbCard(
                    containerColor = LightBlueCard,
                    onClick = { showBillMenu = true },
                    modifier = Modifier.testTag("select_bill_for_payment_card")
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(SurfaceWhite),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.MeetingRoom, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(22.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            val unit = selectedBill?.let { unitsById[it.unitId] }
                            val prop = unit?.let { propsById[it.propertyId] }
                            val tenant = selectedBill?.let { tenantsById[it.tenantId] }
                            Text(
                                text = when {
                                    unit != null -> unit.unitName
                                    unpaidBills.isNotEmpty() -> stringResource(R.string.ocr_select_bill_prompt)
                                    else -> "No unpaid bills available"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = NavyPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = when {
                                    tenant != null -> listOfNotNull(tenant.fullName, prop?.propertyName).joinToString(" • ")
                                    unpaidBills.isNotEmpty() -> "Tap to choose unit & billing period (${unpaidBills.size} unpaid)"
                                    else -> "Generate a bill first to record a payment"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = NavyPrimary)
                    }
                }
                DropdownMenu(expanded = showBillMenu, onDismissRequest = { showBillMenu = false }) {
                    unpaidBills.forEach { b ->
                        val u = unitsById[b.unitId]?.unitName ?: "Unit"
                        val p = unitsById[b.unitId]?.let { propsById[it.propertyId]?.propertyName }
                        val t = tenantsById[b.tenantId]?.fullName ?: "Tenant"
                        val period = DateUtils.formatStoredBillPeriodLabel(b.billingPeriodStart, b.billingPeriodEnd)
                        DropdownMenuItem(
                            text = {
                                Text(
                                    listOfNotNull(
                                        "$u • $t",
                                        p,
                                        "$period (${MoneyFormatter.formatRupees(b.remainingAmountPaise)} due)"
                                    ).joinToString(" • ")
                                )
                            },
                            onClick = {
                                selectedBillId = b.billId
                                selectedTenantId = b.tenantId
                                if (!isSharedOcrMode || amountText.isBlank()) {
                                    amountText = MoneyFormatter.paiseToInputString(b.remainingAmountPaise)
                                }
                                errorText = null
                                showBillMenu = false
                            },
                            modifier = Modifier.testTag("bill_option_${b.billId}")
                        )
                    }
                }
            }

            if (selectedBill != null) {
                RbbCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            val periodLabel = DateUtils.formatStoredBillPeriodLabel(
                                selectedBill.billingPeriodStart,
                                selectedBill.billingPeriodEnd
                            )
                            Text(periodLabel, style = MaterialTheme.typography.titleSmall, color = NavyPrimary, fontWeight = FontWeight.Bold)
                            Text("Bill No: ${selectedBill.billNumber}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        }
                        BillStatusPill(selectedBill.status)
                    }
                    Spacer(Modifier.height(10.dp))
                    RbbKeyValueRow("Total Payable", MoneyFormatter.formatRupees(selectedBill.totalPayablePaise))
                    RbbKeyValueRow("Already Paid", MoneyFormatter.formatRupees(selectedBill.totalPaidPaise), valueColor = StatusGreen)
                    HorizontalDivider(color = DividerLight, modifier = Modifier.padding(vertical = 4.dp))
                    RbbKeyValueRow("Remaining Balance", MoneyFormatter.formatRupees(selectedBill.remainingAmountPaise), valueColor = StatusRed, boldValue = true)
                }
            }

            RbbCard {
                Text("Payment Details", style = MaterialTheme.typography.titleSmall, color = NavyPrimary, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))

                RbbAmountField(
                    label = "Payment Amount (₹)",
                    value = amountText,
                    onValueChange = { amountText = it; errorText = null },
                    required = true,
                    prefixText = "₹ ",
                    imeAction = ImeAction.Next,
                    keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Next) }),
                    testTag = "payment_amount_input"
                )

                if (selectedBill != null && selectedBill.remainingAmountPaise > 0L) {
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .clickable {
                                amountText = MoneyFormatter.paiseToInputString(selectedBill.remainingAmountPaise)
                                errorText = null
                            }
                            .testTag("pay_full_balance_chip"),
                        shape = RoundedCornerShape(18.dp),
                        color = IceBlueSurface,
                        border = BorderStroke(1.dp, BrandBlue.copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = "Pay Full Balance (${MoneyFormatter.formatRupees(selectedBill.remainingAmountPaise)})",
                            style = MaterialTheme.typography.labelSmall,
                            color = NavyPrimary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text("Payment Method *", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                if (paymentMethod.isBlank()) {
                    Text(
                        text = "Method not detected from screenshot — please select below",
                        style = MaterialTheme.typography.labelSmall,
                        color = StatusOrange
                    )
                }
                Spacer(Modifier.height(8.dp))
                RbbFilterChipsRow(
                    options = PaymentMethod.entries.map { it.name to it.label },
                    selectedKey = paymentMethod,
                    onSelect = { paymentMethod = it; errorText = null }
                )

                Spacer(Modifier.height(14.dp))
                RbbDatePickerField(
                    label = "Payment Date",
                    isoDate = paymentDate,
                    onDateSelected = { paymentDate = it; errorText = null },
                    required = true,
                    testTag = "payment_date_input"
                )
                if (paymentDate.isBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Date not detected — please select payment date",
                        style = MaterialTheme.typography.labelSmall,
                        color = StatusOrange
                    )
                }

                Spacer(Modifier.height(14.dp))
                RbbFormField(
                    label = "Payment Note (Optional)",
                    value = notes,
                    onValueChange = { notes = it },
                    placeholder = "Remarks if any...",
                    imeAction = ImeAction.Done,
                    keyboardActions = KeyboardActions(
                        onDone = {
                            keyboardController?.hide()
                            focusManager.clearFocus()
                        }
                    ),
                    singleLine = false,
                    testTag = "payment_notes_input"
                )
            }

            // Optional Payment Attachment Section (Camera or File/Image Picker + auto-attached shared screenshots)
            RbbCard(modifier = Modifier.testTag("payment_attachments_card")) {
                Text(
                    stringResource(R.string.label_payment_attachments),
                    style = MaterialTheme.typography.titleSmall,
                    color = NavyPrimary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Attach UPI screenshot, bank transfer slip, cheque photo, or PDF confirmation.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { cameraCapture.capture() }
                            .testTag("payment_capture_photo_btn"),
                        shape = RoundedCornerShape(12.dp),
                        color = IceBlueSurface,
                        border = BorderStroke(1.dp, BrandBlue.copy(alpha = 0.35f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Filled.CameraAlt, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                stringResource(R.string.action_capture_photo),
                                style = MaterialTheme.typography.labelMedium,
                                color = NavyPrimary,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { filePicker.launch(arrayOf("image/*", "application/pdf")) }
                            .testTag("payment_pick_file_btn"),
                        shape = RoundedCornerShape(12.dp),
                        color = SoftPurpleSurface,
                        border = BorderStroke(1.dp, StatusPurple.copy(alpha = 0.3f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Filled.UploadFile, contentDescription = null, tint = StatusPurple, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                stringResource(R.string.action_choose_file_image),
                                style = MaterialTheme.typography.labelMedium,
                                color = NavyPrimary,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (stagedAttachments.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        stagedAttachments.forEachIndexed { idx, att ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = ScreenBackground,
                                border = BorderStroke(1.dp, BorderSubtle),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("staged_attachment_row_$idx")
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (att.mimeType.startsWith("image/")) {
                                        AsyncImage(
                                            model = Uri.parse(att.uriString),
                                            contentDescription = att.fileName,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(IceBlueSurface)
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(SoftOrangeSurface),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Filled.Description, contentDescription = null, tint = StatusOrange, modifier = Modifier.size(22.dp))
                                        }
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            att.fileName,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            formatFileSize(att.fileSize),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondary
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            val removedUri = att.uriString
                                            stagedAttachments = stagedAttachments.filterIndexed { i, _ -> i != idx }
                                            stagedFingerprints = stagedFingerprints - removedUri
                                        },
                                        modifier = Modifier.testTag("remove_staged_attachment_$idx")
                                    ) {
                                        Icon(Icons.Filled.Close, contentDescription = "Remove attachment", tint = StatusRed)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (errorText != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SoftRedSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("record_payment_error_banner")
                ) {
                    Text(
                        errorText!!,
                        color = StatusRed,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }

    if (showDuplicateConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showDuplicateConfirmDialog = false },
            modifier = Modifier.testTag("duplicate_payment_confirm_dialog"),
            title = {
                Text(
                    text = stringResource(R.string.ocr_duplicate_warning_title),
                    color = StatusOrange,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "This payment looks similar to an existing recorded payment:",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary
                    )
                    potentialDuplicates.forEach { dup ->
                        Text(
                            text = "• ${dup.reason}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    Text(
                        text = "Do you still want to record this payment?",
                        style = MaterialTheme.typography.bodySmall,
                        color = NavyPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDuplicateConfirmDialog = false
                        submitPayment(confirmDuplicateOverride = true)
                    },
                    modifier = Modifier.testTag("confirm_duplicate_payment_btn")
                ) {
                    Text(stringResource(R.string.ocr_duplicate_confirm_action), color = StatusOrange, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDuplicateConfirmDialog = false },
                    modifier = Modifier.testTag("cancel_duplicate_payment_btn")
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

/**
 * Screen 28: Payment Details
 */
@Composable
fun PaymentDetailsScreen(
    paymentId: String,
    state: RentBillBookUiState,
    viewModel: RentBillBookViewModel,
    onBack: () -> Unit,
    onViewReceipt: () -> Unit,
    onOpenProofs: () -> Unit,
    onEditTenant: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val payment = state.payments.firstOrNull { it.paymentId == paymentId }
    val receipt = state.receipts.firstOrNull { it.paymentId == paymentId }
    val bill = payment?.let { p -> state.bills.firstOrNull { it.billId == p.billId } }
    val unit = payment?.let { p -> state.units.firstOrNull { it.unitId == p.unitId } }
    val tenant = payment?.let { p -> state.tenants.firstOrNull { it.tenantId == p.tenantId } }
    val proofCount = state.documents.count { it.paymentId == paymentId }
    val autoSyncEnabled = state.securityPrefs.autoSyncEnabled
    var showReverseDialog by remember { mutableStateOf(false) }
    var showEditPaymentDialog by remember { mutableStateOf(false) }
    var paymentDeleteImpact by remember { mutableStateOf<EntityDeleteImpact?>(null) }
    var isDeletingPayment by remember { mutableStateOf(false) }
    var whatsAppFallback by remember { mutableStateOf<WhatsAppFallbackPayload?>(null) }

    Scaffold(
        containerColor = ScreenBackground,
        topBar = {
            RbbTopBar(
                title = stringResource(R.string.payment_details_title),
                onBack = onBack,
                actions = {
                    if (payment != null) {
                        if (payment.paymentStatus != "REVERSED") {
                            IconButton(
                                onClick = { showEditPaymentDialog = true },
                                modifier = Modifier.testTag("edit_payment_btn")
                            ) {
                                Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.action_edit_payment), tint = NavyPrimary)
                            }
                            IconButton(
                                onClick = { showReverseDialog = true },
                                modifier = Modifier.testTag("reverse_payment_btn")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Reverse payment", tint = StatusOrange)
                            }
                        }
                        IconButton(
                            onClick = {
                                viewModel.getPaymentDeleteImpact(payment.paymentId) { impact ->
                                    paymentDeleteImpact = impact
                                }
                            },
                            modifier = Modifier.testTag("delete_payment_btn")
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.action_delete_payment), tint = StatusRed)
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        if (payment == null) {
            Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
                Text("Payment not found.", color = TextSecondary)
            }
            return@Scaffold
        }

        val isPendingSync = autoSyncEnabled && payment.syncStatus != "SYNCED" && payment.paymentStatus != "REVERSED"
        val isReversed = payment.paymentStatus == "REVERSED"

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                val (bannerBg, bannerFg, bannerTitle, bannerSub) = when {
                    isReversed -> Quad4(SoftRedSurface, StatusRed, "Payment Reversed", "This payment was reversed and balances were restored.")
                    isPendingSync -> Quad4(SoftOrangeSurface, StatusOrange, "Pending Cloud Sync", "Saved locally on this device. Receipt is provisional until synced.")
                    autoSyncEnabled -> Quad4(SoftGreenSurface, StatusGreen, "Payment Received", "Confirmed and synced with RentBillBook Cloud.")
                    else -> Quad4(SoftGreenSurface, StatusGreen, "Payment Received", stringResource(R.string.payment_saved_locally_subtitle))
                }
                RbbCard(containerColor = bannerBg) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (isReversed || isPendingSync) Icons.Filled.Warning else Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = bannerFg,
                            modifier = Modifier.size(30.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(bannerTitle, style = MaterialTheme.typography.titleMedium, color = bannerFg, fontWeight = FontWeight.Bold)
                            Text(bannerSub, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                        }
                    }
                }
            }

            item {
                RbbCard(containerColor = LightBlueCard) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.MeetingRoom, contentDescription = null, tint = BrandBlue)
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(unit?.unitName ?: "Unit", style = MaterialTheme.typography.titleMedium, color = NavyPrimary)
                            Text(tenant?.fullName ?: "Tenant", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                    }
                }
            }

            item {
                RbbCard {
                    RbbKeyValueRow("Payment No.", payment.paymentNumber)
                    if (bill != null) {
                        RbbKeyValueRow("Billing Period", DateUtils.formatStoredBillPeriodLabel(bill.billingPeriodStart, bill.billingPeriodEnd))
                        RbbKeyValueRow("Bill No.", bill.billNumber)
                        RbbKeyValueRow("Total Bill Amount", MoneyFormatter.formatRupees(bill.totalPayablePaise))
                    }
                    RbbKeyValueRow(
                        "Paid Amount",
                        MoneyFormatter.formatRupees(payment.amountPaise),
                        valueColor = if (isReversed) StatusRed else StatusGreen,
                        boldValue = true
                    )
                    RbbKeyValueRow("Payment Method", PaymentMethod.fromString(payment.paymentMethod).label)
                    RbbKeyValueRow("Payment Date", DateUtils.formatDisplayDate(payment.paymentDate))
                    RbbKeyValueRow("Recorded On", DateUtils.formatEpochToDisplay(payment.createdAt))
                    if (!payment.transactionReference.isNullOrBlank()) {
                        RbbKeyValueRow("Reference No.", payment.transactionReference)
                    }
                    if (!payment.notes.isNullOrBlank()) {
                        RbbKeyValueRow("Notes", payment.notes)
                    }
                    if (autoSyncEnabled) {
                        RbbKeyValueRow("Sync Status", payment.syncStatus.replace("_", " "))
                    }
                }
            }

            item {
                RbbMenuRow(
                    icon = Icons.Filled.AttachFile,
                    iconTint = StatusPurple,
                    iconBg = SoftPurpleSurface,
                    title = stringResource(R.string.payment_proof_title),
                    subtitle = "$proofCount attachment(s)",
                    onClick = onOpenProofs,
                    testTag = "open_payment_proofs_row"
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (receipt != null && !isReversed) {
                        RbbPrimaryButton(
                            text = stringResource(R.string.action_share_via_whatsapp),
                            icon = Icons.AutoMirrored.Filled.Chat,
                            containerColor = StatusGreen,
                            onClick = {
                                viewModel.sharePaymentDirectWhatsApp(context, payment, receipt) { result, pdfFile, message, tId ->
                                    if (result !is WhatsAppPdfShareResult.LaunchedDirect) {
                                        whatsAppFallback = WhatsAppFallbackPayload(
                                            result = result,
                                            pdfFile = pdfFile,
                                            message = message,
                                            tenantId = tId,
                                            rawMobile = tenant?.mobileNumber,
                                            shareTitle = pdfFile.name
                                        )
                                    }
                                }
                            },
                            testTag = "payment_details_share_whatsapp_btn"
                        )
                    }
                    RbbOutlinedButton(
                        text = stringResource(R.string.action_view_receipt),
                        icon = Icons.Filled.Receipt,
                        onClick = onViewReceipt,
                        testTag = "view_receipt_btn"
                    )
                }
            }
        }
    }

    if (showEditPaymentDialog && payment != null) {
        EditPaymentDialog(
            initialDate = payment.paymentDate,
            initialMethod = payment.paymentMethod,
            initialNotes = payment.notes.orEmpty(),
            onDismiss = { showEditPaymentDialog = false },
            onSave = { newDate, newMethod, newNotes ->
                viewModel.updatePaymentDetails(payment.paymentId, newDate, newMethod, newNotes) { res ->
                    res.onSuccess {
                        showEditPaymentDialog = false
                        viewModel.showMessage("Payment details updated.")
                    }.onFailure { err ->
                        viewModel.showMessage(err.message ?: "Update failed")
                    }
                }
            }
        )
    }

    if (showReverseDialog && payment != null) {
        ReversePaymentDialog(
            onDismiss = { showReverseDialog = false },
            onConfirm = { reason ->
                viewModel.reversePayment(payment.paymentId, reason) { res ->
                    res.onSuccess {
                        showReverseDialog = false
                        viewModel.showMessage("Payment reversed and bill balance restored.")
                    }.onFailure {
                        viewModel.showMessage(it.message ?: "Reversal failed")
                    }
                }
            }
        )
    }

    if (paymentDeleteImpact != null && payment != null) {
        EntityDeleteArchiveDialog(
            entityLabel = stringResource(R.string.label_payment),
            impact = paymentDeleteImpact!!,
            isProcessing = isDeletingPayment,
            onConfirm = {
                if (isDeletingPayment) return@EntityDeleteArchiveDialog
                isDeletingPayment = true
                viewModel.deletePaymentCascade(payment.paymentId) { res ->
                    isDeletingPayment = false
                    res.onSuccess {
                        paymentDeleteImpact = null
                        viewModel.showMessage(context.getString(R.string.msg_payment_deleted, payment.paymentNumber))
                        onBack()
                    }.onFailure { err ->
                        paymentDeleteImpact = null
                        viewModel.showMessage(err.message ?: context.getString(R.string.msg_payment_delete_failed))
                    }
                }
            },
            onDismiss = { if (!isDeletingPayment) paymentDeleteImpact = null }
        )
    }

    if (whatsAppFallback != null) {
        WhatsAppShareFallbackDialog(
            payload = whatsAppFallback!!,
            context = context,
            onEditTenant = onEditTenant,
            onDismiss = { whatsAppFallback = null }
        )
    }
}

@Composable
private fun EditPaymentDialog(
    initialDate: String,
    initialMethod: String,
    initialNotes: String,
    onDismiss: () -> Unit,
    onSave: (String, String, String?) -> Unit
) {
    var paymentDate by remember { mutableStateOf(initialDate) }
    var paymentMethod by remember { mutableStateOf(initialMethod) }
    var notes by remember { mutableStateOf(initialNotes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("edit_payment_dialog"),
        title = {
            Text(
                stringResource(R.string.action_edit_payment),
                color = NavyPrimary,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                RbbDatePickerField(
                    label = stringResource(R.string.label_payment_date),
                    isoDate = paymentDate,
                    onDateSelected = { paymentDate = it },
                    required = true,
                    testTag = "edit_payment_date_input"
                )
                Text(stringResource(R.string.label_payment_method), style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                RbbFilterChipsRow(
                    options = PaymentMethod.entries.map { it.name to it.label },
                    selectedKey = paymentMethod,
                    onSelect = { paymentMethod = it }
                )
                RbbFormField(
                    label = stringResource(R.string.label_notes_optional),
                    value = notes,
                    onValueChange = { notes = it },
                    singleLine = false,
                    testTag = "edit_payment_notes_input"
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (paymentDate.isNotBlank() && paymentMethod.isNotBlank()) {
                        onSave(paymentDate.trim(), paymentMethod, notes.trim().ifBlank { null })
                    }
                },
                modifier = Modifier.testTag("confirm_edit_payment_btn")
            ) {
                Text(stringResource(R.string.action_save), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

private data class Quad4<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

@Composable
private fun ReversePaymentDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var reason by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Reverse Payment") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("This will mark the payment as REVERSED, void its receipt, restore bill balances, and write an audit log.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                RbbFormField("Reversal Reason", reason, { reason = it }, required = true, placeholder = "e.g. Cheque bounced / duplicate entry")
            }
        },
        confirmButton = {
            TextButton(onClick = { if (reason.isNotBlank()) onConfirm(reason.trim()) }) {
                Text("Reverse Payment", color = StatusRed)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

/**
 * Screen 29: Payment Receipt
 * Honest provisional banner whenever offline / pending sync!
 */
@Composable
fun PaymentReceiptScreen(
    paymentId: String,
    state: RentBillBookUiState,
    viewModel: RentBillBookViewModel,
    onBack: () -> Unit,
    onEditTenant: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val payment = state.payments.firstOrNull { it.paymentId == paymentId }
    val receipt = state.receipts.firstOrNull { it.paymentId == paymentId }
    val bill = payment?.let { p -> state.bills.firstOrNull { it.billId == p.billId } }
    val unit = payment?.let { p -> state.units.firstOrNull { it.unitId == p.unitId } }
    val property = unit?.let { u -> state.properties.firstOrNull { it.propertyId == u.propertyId } }
    val tenant = payment?.let { p -> state.tenants.firstOrNull { it.tenantId == p.tenantId } }
    var whatsAppFallback by remember { mutableStateOf<WhatsAppFallbackPayload?>(null) }

    Scaffold(
        containerColor = ScreenBackground,
        topBar = {
            RbbTopBar(
                title = stringResource(R.string.payment_receipt_title),
                onBack = onBack,
                actions = {
                    if (payment != null && receipt != null) {
                        IconButton(onClick = { viewModel.downloadReceiptPdf(payment, receipt) }) {
                            Icon(Icons.Filled.Download, contentDescription = "Save receipt PDF", tint = NavyPrimary)
                        }
                        IconButton(onClick = { viewModel.shareReceiptPdf(payment, receipt) }) {
                            Icon(Icons.Filled.Share, contentDescription = "Share receipt", tint = NavyPrimary)
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        if (payment == null || receipt == null) {
            Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
                Text("Receipt not found.", color = TextSecondary)
            }
            return@Scaffold
        }

        val isVoided = receipt.status == "VOIDED" || payment.paymentStatus == "REVERSED"
        val isProvisional = state.securityPrefs.autoSyncEnabled &&
            !isVoided &&
            (payment.syncStatus != "SYNCED" || receipt.status == "PROVISIONAL")

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (isProvisional) {
                RbbCard(containerColor = SoftOrangeSurface, modifier = Modifier.testTag("provisional_receipt_banner")) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Warning, contentDescription = null, tint = StatusOrange)
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text("PROVISIONAL — PENDING SYNC", style = MaterialTheme.typography.labelLarge, color = StatusOrange, fontWeight = FontWeight.Bold)
                            Text(
                                "This payment was recorded offline and has not yet been accepted by the cloud server.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextPrimary
                            )
                        }
                    }
                }
            } else if (isVoided) {
                RbbCard(containerColor = SoftRedSurface) {
                    Text("VOIDED RECEIPT — PAYMENT REVERSED", style = MaterialTheme.typography.labelLarge, color = StatusRed, fontWeight = FontWeight.Bold)
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = SurfaceWhite,
                shadowElevation = 4.dp,
                border = BorderStroke(1.dp, BorderSubtle)
            ) {
                Column(modifier = Modifier.padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RentBillBookLogo(size = 40.dp)
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("RentBillBook", style = MaterialTheme.typography.titleMedium, color = NavyPrimary, fontWeight = FontWeight.Bold)
                            Text("Rental Property Management", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Payment Receipt", style = MaterialTheme.typography.headlineSmall, color = NavyPrimary, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            if (isVoided) Icons.Filled.Warning else Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = when {
                                isVoided -> StatusRed
                                isProvisional -> StatusOrange
                                else -> StatusGreen
                            }
                        )
                    }

                    Spacer(Modifier.height(14.dp))
                    RbbKeyValueRow("Receipt No.", receipt.receiptNumber, boldValue = true)
                    RbbKeyValueRow("Payment Date", DateUtils.formatDisplayDate(payment.paymentDate))
                    RbbKeyValueRow("Tenant", tenant?.fullName ?: "—", boldValue = true)
                    RbbKeyValueRow("Unit", unit?.unitName ?: "—", boldValue = true)
                    RbbKeyValueRow("Property", property?.propertyName ?: "—")

                    Spacer(Modifier.height(12.dp))
                    Surface(shape = RoundedCornerShape(12.dp), color = IceBlueSurface) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("Payment Details", style = MaterialTheme.typography.titleSmall, color = NavyPrimary)
                            Spacer(Modifier.height(6.dp))
                            if (bill != null) {
                                RbbKeyValueRow(
                                    "Billing Period",
                                    DateUtils.formatStoredBillPeriodLabel(bill.billingPeriodStart, bill.billingPeriodEnd)
                                )
                                RbbKeyValueRow("Bill No.", bill.billNumber)
                            }
                            RbbKeyValueRow("Paid Amount", MoneyFormatter.formatRupees(payment.amountPaise), valueColor = NavyPrimary, boldValue = true)
                            RbbKeyValueRow("Payment Method", PaymentMethod.fromString(payment.paymentMethod).label)
                            if (!payment.transactionReference.isNullOrBlank()) {
                                RbbKeyValueRow("Transaction ID", payment.transactionReference)
                            }
                            val receiptSeq = remember(payment, bill, state.payments, state.bills) {
                                PdfExportService.computeReceiptSequenceForBill(payment, bill, state.payments, state.bills)
                            }
                            val isFinalPayment = remember(payment, bill, state.payments) {
                                PdfExportService.isFinalCompletingPayment(payment, bill, state.payments)
                            }
                            val previewFileName = remember(payment, bill, unit, property, receiptSeq, isFinalPayment, state.units, state.properties) {
                                PdfExportService.buildReceiptPdfFileName(
                                    payment = payment,
                                    bill = bill,
                                    unit = unit,
                                    property = property,
                                    sequenceNumber = receiptSeq,
                                    allUnits = state.units,
                                    allProperties = state.properties,
                                    isBillCompletedByThisPayment = isFinalPayment
                                )
                            }
                            HorizontalDivider(color = DividerLight, modifier = Modifier.padding(vertical = 4.dp))
                            Text(
                                text = "PDF File: $previewFileName",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                modifier = Modifier.testTag("receipt_pdf_filename_preview")
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = when {
                            isVoided -> SoftRedSurface
                            isProvisional -> SoftOrangeSurface
                            else -> SoftGreenSurface
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = when {
                                isVoided -> "Receipt voided due to payment reversal."
                                isProvisional -> "Provisional offline receipt — awaiting cloud confirmation."
                                else -> "Payment received successfully!"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = when {
                                isVoided -> StatusRed
                                isProvisional -> StatusOrange
                                else -> StatusGreen
                            },
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 12.dp)
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                RbbPrimaryButton(
                    text = stringResource(R.string.action_share_via_whatsapp),
                    icon = Icons.AutoMirrored.Filled.Chat,
                    containerColor = StatusGreen,
                    onClick = {
                        viewModel.sharePaymentDirectWhatsApp(context, payment, receipt) { result, pdfFile, message, tId ->
                            if (result !is WhatsAppPdfShareResult.LaunchedDirect) {
                                whatsAppFallback = WhatsAppFallbackPayload(
                                    result = result,
                                    pdfFile = pdfFile,
                                    message = message,
                                    tenantId = tId,
                                    rawMobile = tenant?.mobileNumber,
                                    shareTitle = pdfFile.name
                                )
                            }
                        }
                    },
                    modifier = Modifier.weight(1.25f),
                    testTag = "share_receipt_whatsapp_btn"
                )
                RbbOutlinedButton(
                    text = stringResource(R.string.action_share),
                    icon = Icons.Filled.Print,
                    onClick = { viewModel.shareReceiptPdf(payment, receipt, preferWhatsApp = false) },
                    modifier = Modifier.weight(0.75f),
                    testTag = "share_receipt_pdf_btn"
                )
            }
        }
    }

    if (whatsAppFallback != null) {
        WhatsAppShareFallbackDialog(
            payload = whatsAppFallback!!,
            context = context,
            onEditTenant = onEditTenant,
            onDismiss = { whatsAppFallback = null }
        )
    }
}

/**
 * Screen 30: Payment Proof & Attachments
 */
@Composable
fun PaymentProofScreen(
    paymentId: String,
    state: RentBillBookUiState,
    viewModel: RentBillBookViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val payment = state.payments.firstOrNull { it.paymentId == paymentId }
    val unit = payment?.let { p -> state.units.firstOrNull { it.unitId == p.unitId } }
    val bill = payment?.let { p -> state.bills.firstOrNull { it.billId == p.billId } }
    val proofs = remember(state.documents, paymentId) {
        state.documents.filter { it.paymentId == paymentId }
    }
    var docToDelete by remember { mutableStateOf<DocumentEntity?>(null) }
    var docToPreview by remember { mutableStateOf<DocumentEntity?>(null) }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val (name, size, mime) = resolveUriMetadata(context, uri)
            if (size > 10 * 1024 * 1024L) {
                viewModel.showMessage("Attachment exceeds 10 MB limit.")
                return@rememberLauncherForActivityResult
            }
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {
            }
            viewModel.saveDocument(
                documentType = "PAYMENT_PROOF",
                fileName = name,
                uriString = uri.toString(),
                mimeType = mime,
                fileSize = size,
                paymentId = paymentId,
                tenantId = payment?.tenantId,
                unitId = payment?.unitId,
                propertyId = unit?.propertyId
            ) { res ->
                res.onSuccess { viewModel.showMessage("Payment proof attached.") }
                    .onFailure { viewModel.showMessage(it.message ?: "Could not attach file") }
            }
        }
    }

    Scaffold(
        containerColor = ScreenBackground,
        topBar = {
            RbbTopBar(title = stringResource(R.string.payment_proof_title), onBack = onBack)
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (payment != null) {
                item {
                    RbbCard(containerColor = LightBlueCard) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.MeetingRoom, contentDescription = null, tint = BrandBlue)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(unit?.unitName ?: "Unit", style = MaterialTheme.typography.titleMedium, color = NavyPrimary)
                                Text(
                                    "Bill: ${bill?.let { DateUtils.formatBillPeriodSummaryLabel(it.billingPeriodStart, it.billingPeriodEnd, fallbackDateIso = it.billDate) } ?: "—"} • ${MoneyFormatter.formatRupees(payment.amountPaise)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                            StatusPill(payment.paymentStatus, SoftGreenSurface, StatusGreen)
                        }
                    }
                }
            }

            item {
                Text("Attachments (${proofs.size})", style = MaterialTheme.typography.titleMedium, color = NavyPrimary)
            }

            items(proofs, key = { it.documentId }) { doc ->
                RbbCard(onClick = { docToPreview = doc }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(IceBlueSurface),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.Description, contentDescription = null, tint = BrandBlue)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(doc.fileName, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Text(
                                "${formatFileSize(doc.fileSize)} • ${DateUtils.formatEpochToDisplay(doc.uploadedAt)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        IconButton(onClick = { docToDelete = doc }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete attachment", tint = StatusRed)
                        }
                    }
                }
            }

            item {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { picker.launch(arrayOf("application/pdf", "image/jpeg", "image/png", "image/*")) }
                        .testTag("add_payment_proof_btn"),
                    shape = RoundedCornerShape(16.dp),
                    color = IceBlueSurface,
                    border = BorderStroke(1.2.dp, BrandBlue.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 22.dp, horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Filled.CloudUpload, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(34.dp))
                        Spacer(Modifier.height(8.dp))
                        Text("Add Attachment", style = MaterialTheme.typography.titleMedium, color = NavyPrimary)
                        Text("Upload UPI screenshot, bank slip, or PDF (Max 10 MB)", style = MaterialTheme.typography.bodySmall, color = TextSecondary, textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }

    docToDelete?.let { doc ->
        AlertDialog(
            onDismissRequest = { docToDelete = null },
            title = { Text("Remove Attachment") },
            text = { Text("Delete ${doc.fileName}?") },
            confirmButton = {
                TextButton(onClick = { viewModel.deleteDocument(doc.documentId); docToDelete = null }) {
                    Text("Delete", color = StatusRed)
                }
            },
            dismissButton = { TextButton(onClick = { docToDelete = null }) { Text("Cancel") } }
        )
    }

    docToPreview?.let { doc ->
        AlertDialog(
            onDismissRequest = { docToPreview = null },
            title = { Text(doc.fileName) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Size: ${formatFileSize(doc.fileSize)}", style = MaterialTheme.typography.bodySmall)
                    val previewModel = remember(doc.documentId, doc.storagePath) {
                        AttachmentStorageManager.resolveImageModel(context, doc)
                    }
                    if (doc.mimeType.startsWith("image/") && previewModel != null) {
                        AsyncImage(
                            model = previewModel,
                            contentDescription = doc.fileName,
                            modifier = Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(10.dp)),
                            contentScale = ContentScale.Fit
                        )
                    }
                }
            },
            confirmButton = {
                Row {
                    TextButton(
                        onClick = {
                            runCatching {
                                val openUri = AttachmentStorageManager.resolveOpenUri(context, doc)
                                    ?: error("Attachment file not found locally.")
                                val openIntent = Intent(Intent.ACTION_VIEW).apply {
                                    setDataAndType(openUri, doc.mimeType.ifBlank { "*/*" })
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(openIntent)
                            }.onFailure {
                                viewModel.showMessage("No compatible viewer app found for this file.")
                            }
                        }
                    ) { Text("Open") }
                    TextButton(onClick = { docToPreview = null }) { Text("Close") }
                }
            }
        )
    }
}

/**
 * Screen 31: Security Deposit Details & History
 * Deposits are strictly separate from rent & electricity collection totals.
 */
@Composable
fun DepositDetailsScreen(
    tenancyIdFilter: String?,
    tenantIdFilter: String?,
    state: RentBillBookUiState,
    onBack: () -> Unit,
    onOpenMoveOut: (String) -> Unit
) {
    val unitsById = remember(state.units) { state.units.associateBy { it.unitId } }
    val tenantsById = remember(state.tenants) { state.tenants.associateBy { it.tenantId } }

    val scopedDeposits = remember(state.deposits, tenancyIdFilter, tenantIdFilter) {
        state.deposits.filter { d ->
            (tenancyIdFilter.isNullOrBlank() || d.tenancyId == tenancyIdFilter) &&
                (tenantIdFilter.isNullOrBlank() || d.tenantId == tenantIdFilter)
        }
    }

    val totalHeld = remember(scopedDeposits) {
        scopedDeposits.filter { it.status == "ACTIVE" }.sumOf { it.depositAmountPaise }
    }

    Scaffold(
        containerColor = ScreenBackground,
        topBar = {
            RbbTopBar(title = stringResource(R.string.security_deposit), onBack = onBack)
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                RbbCard(containerColor = SoftBeige) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Savings, contentDescription = null, tint = StatusOrange, modifier = Modifier.size(32.dp))
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("Active Deposits Held", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            Text(
                                MoneyFormatter.formatRupees(totalHeld),
                                style = MaterialTheme.typography.headlineMedium,
                                color = NavyPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text("Tracked separately from monthly rent & electricity income.", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        }
                    }
                }
            }

            if (scopedDeposits.isEmpty()) {
                val scopedTenancy = tenancyIdFilter?.let { id -> state.tenancies.firstOrNull { it.tenancyId == id } }
                val isMarkedUnpaid = scopedTenancy != null && scopedTenancy.depositStatus != "PAID" && scopedTenancy.depositAmountPaise <= 0L
                item {
                    RbbEmptyState(
                        icon = Icons.Filled.Savings,
                        title = if (isMarkedUnpaid) "Security Deposit: Unpaid" else "No Security Deposits",
                        subtitle = if (isMarkedUnpaid) {
                            "This tenancy's security deposit is currently marked Unpaid. You can mark it Paid in Edit Tenancy when collected."
                        } else {
                            "Security deposits marked Paid during tenancy setup appear here."
                        }
                    )
                }
            } else {
                items(scopedDeposits, key = { it.depositId }) { dep ->
                    val tenant = tenantsById[dep.tenantId]
                    val unit = unitsById[dep.unitId]
                    RbbCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Deposit Amount", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                Text(
                                    MoneyFormatter.formatRupees(dep.depositAmountPaise),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = NavyPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            when (dep.status) {
                                "ACTIVE" -> StatusPill("Paid • Active", SoftGreenSurface, StatusGreen)
                                "REFUNDED" -> StatusPill("Refunded", IceBlueSurface, BrandBlue)
                                else -> StatusPill("Partially Refunded", SoftOrangeSurface, StatusOrange)
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        RbbKeyValueRow("Received On", DateUtils.formatDisplayDate(dep.receivedDate))
                        RbbKeyValueRow("Unit", unit?.unitName ?: "—")
                        RbbKeyValueRow("Tenant", tenant?.fullName ?: "—")
                        if (dep.refundAmountPaise > 0L || !dep.refundDate.isNullOrBlank()) {
                            HorizontalDivider(color = DividerLight, modifier = Modifier.padding(vertical = 6.dp))
                            RbbKeyValueRow("Refunded Amount", MoneyFormatter.formatRupees(dep.refundAmountPaise), valueColor = BrandBlue, boldValue = true)
                            RbbKeyValueRow("Refund Date", DateUtils.formatDisplayDate(dep.refundDate))
                        }
                        if (dep.status == "ACTIVE") {
                            Spacer(Modifier.height(10.dp))
                            RbbOutlinedButton(
                                text = "Refund / Settle on Move Out",
                                onClick = { onOpenMoveOut(dep.tenancyId) }
                            )
                        }
                    }
                }
            }
        }
    }
}
