package com.thecorporatedeveloper.rentbillbook.core.pdf

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.thecorporatedeveloper.rentbillbook.R
import com.thecorporatedeveloper.rentbillbook.core.common.DateUtils
import com.thecorporatedeveloper.rentbillbook.core.common.MoneyFormatter
import com.thecorporatedeveloper.rentbillbook.core.common.withLocale
import com.thecorporatedeveloper.rentbillbook.core.database.BillEntity
import com.thecorporatedeveloper.rentbillbook.core.database.BillLineItemEntity
import com.thecorporatedeveloper.rentbillbook.core.database.DepositEntity
import com.thecorporatedeveloper.rentbillbook.core.database.LandlordEntity
import com.thecorporatedeveloper.rentbillbook.core.database.PaymentEntity
import com.thecorporatedeveloper.rentbillbook.core.database.PropertyEntity
import com.thecorporatedeveloper.rentbillbook.core.database.ReceiptEntity
import com.thecorporatedeveloper.rentbillbook.core.database.TenancyEntity
import com.thecorporatedeveloper.rentbillbook.core.database.TenantEntity
import com.thecorporatedeveloper.rentbillbook.core.database.UnitEntity
import com.thecorporatedeveloper.rentbillbook.core.paymentqr.OwnerPaymentQrHelper
import com.thecorporatedeveloper.rentbillbook.core.paymentqr.PaymentQrDisplayMode
import com.thecorporatedeveloper.rentbillbook.core.paymentqr.ResolvedBillPaymentQr
import com.thecorporatedeveloper.rentbillbook.domain.model.FinancialReportSummary
import com.thecorporatedeveloper.rentbillbook.domain.model.MonthlyCollectionReport
import com.thecorporatedeveloper.rentbillbook.domain.model.YearlyCollectionReport
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.Properties
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Generates professional RentBillBook PDFs (Bills, Receipts, Reports),
 * real Excel (.xlsx OOXML) exports, saves PDFs to Downloads/Documents without broad storage permissions,
 * and shares files via FileProvider + Android Sharesheet / WhatsApp.
 *
 * Naming conventions:
 * - Bill PDF:    Bill_<UnitName>[_<PropertyIfCollision>]_<Mon-YYYY>.pdf
 *                e.g. Bill_Room-101_Sep-2026.pdf, Bill_Shop-1_Oct-2026.pdf
 * - Receipt PDF: Receipt_<UnitName>[_<PropertyIfCollision>]_<Mon-YYYY>_<01|02|03>.pdf
 *                e.g. Receipt_Room-101_Sep-2026_01.pdf, Receipt_Shop-1_Oct-2026_01.pdf
 */
class PdfExportService(private val context: Context) {

    internal fun exportsDir(): File = File(context.cacheDir, "exports").apply { mkdirs() }

    fun clearCachedExports() {
        runCatching {
            exportsDir().listFiles()?.forEach { file ->
                file.deleteRecursively()
            }
        }
    }

    /**
     * Draws the official RentBillBook brand logo inside a PDF header band preserving its
     * 1:1 proportions and returns the horizontal text offset to place the brand title next to it.
     */
    private fun drawBrandLogo(canvas: Canvas, left: Float, top: Float, size: Float): Float {
        val bitmap = runCatching {
            BitmapFactory.decodeResource(context.resources, R.drawable.ic_rentbillbook_brand)
        }.getOrNull() ?: return 0f
        return try {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(bitmap, null, RectF(left, top, left + size, top + size), paint)
            size + 12f
        } finally {
            bitmap.recycle()
        }
    }

    private fun receiptOwnersFile(dir: File): File = File(dir, ".receipt_owners.properties")

    private fun loadReceiptOwners(dir: File): Properties {
        val props = Properties()
        val f = receiptOwnersFile(dir)
        if (f.exists()) {
            runCatching { FileInputStream(f).use { props.load(it) } }
        }
        return props
    }

    private fun saveReceiptOwners(dir: File, props: Properties) {
        runCatching {
            FileOutputStream(receiptOwnersFile(dir)).use { props.store(it, "RentBillBook receipt ownership index") }
        }
    }

    /**
     * Resolves a receipt PDF File inside [dir] such that:
     * - Re-exporting the SAME receipt reuses its existing filename deterministically.
     * - Exporting a DIFFERENT receipt NEVER overwrites an already-existing receipt file on disk.
     */
    internal fun resolveNonOverwritingReceiptFile(
        dir: File,
        payment: PaymentEntity,
        receipt: ReceiptEntity,
        bill: BillEntity?,
        unit: UnitEntity?,
        property: PropertyEntity?,
        initialSequence: Int,
        allUnits: List<UnitEntity>,
        allProperties: List<PropertyEntity>,
        isCompletingBill: Boolean = false
    ): File {
        val unitSeg = formatUnitLabelForFileName(unit)
        val propSeg = resolvePropertyDisambiguator(property, unit, allUnits, allProperties)
        val periodSeg = formatBillingPeriodForFileName(bill, fallbackDateIso = payment.paymentDate)
        val expectedPrefix = if (propSeg != null) {
            "Receipt_${unitSeg}_${propSeg}_${periodSeg}_"
        } else {
            "Receipt_${unitSeg}_${periodSeg}_"
        }
        val expectedPattern = Regex("^${Regex.escape(expectedPrefix)}\\d{2,}\\.pdf$")

        val owners = loadReceiptOwners(dir)
        // If this receipt already has an assigned file in the current naming format, reuse it deterministically.
        val previouslyOwned = owners.entries
            .firstOrNull { it.value?.toString() == receipt.receiptId }
            ?.key
            ?.toString()
        if (!previouslyOwned.isNullOrBlank()) {
            if (expectedPattern.matches(previouslyOwned)) {
                return File(dir, previouslyOwned)
            } else {
                owners.remove(previouslyOwned)
            }
        }

        var seq = initialSequence.coerceAtLeast(1)
        while (seq < 10_000) {
            val candidateName = buildReceiptPdfFileName(
                payment = payment,
                bill = bill,
                unit = unit,
                property = property,
                sequenceNumber = seq,
                allUnits = allUnits,
                allProperties = allProperties,
                isBillCompletedByThisPayment = false
            )
            val candidateFile = File(dir, candidateName)
            val owner = owners.getProperty(candidateName)
            val ownedByOther = owner != null && owner != receipt.receiptId
            val occupiedOnDiskByUnknown = owner == null && candidateFile.exists()
            if (!ownedByOther && !occupiedOnDiskByUnknown) {
                owners.setProperty(candidateName, receipt.receiptId)
                saveReceiptOwners(dir, owners)
                return candidateFile
            }
            seq++
        }
        val fallbackName = "Receipt_${sanitizeFileNameSegment(receipt.receiptNumber, "RBR")}_${sanitizeFileNameSegment(receipt.receiptId.takeLast(6), "id")}.pdf"
        owners.setProperty(fallbackName, receipt.receiptId)
        saveReceiptOwners(dir, owners)
        return File(dir, fallbackName)
    }

    fun generateBillPdf(
        landlord: LandlordEntity?,
        property: PropertyEntity?,
        unit: UnitEntity?,
        tenant: TenantEntity?,
        bill: BillEntity,
        lineItems: List<BillLineItemEntity>,
        allUnits: List<UnitEntity> = emptyList(),
        allProperties: List<PropertyEntity> = emptyList(),
        allBills: List<BillEntity> = emptyList()
    ): File {
        val fileName = buildBillPdfFileName(
            bill = bill,
            unit = unit,
            property = property,
            allUnits = allUnits,
            allProperties = allProperties,
            allBills = allBills
        )
        val outFile = File(exportsDir(), fileName)
        val localizedContext = landlord?.preferredLanguage?.takeIf { it.isNotBlank() }?.let { lang ->
            runCatching { context.withLocale(lang) }.getOrDefault(context)
        } ?: context
        val resolvedQr: ResolvedBillPaymentQr? = OwnerPaymentQrHelper.resolveQrForBill(context, landlord)
        val doc = PdfDocument()
        try {
            var pageNumber = 1
            var page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNumber).create())
            var c = page.canvas

            val navyPaint = Paint().apply { color = Color.rgb(20, 47, 110); isAntiAlias = true }
            val textDark = Paint().apply { color = Color.rgb(15, 30, 66); textSize = 13f; isAntiAlias = true }
            val textBold = Paint().apply {
                color = Color.rgb(15, 30, 66); textSize = 14f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); isAntiAlias = true
            }
            val textMuted = Paint().apply { color = Color.rgb(90, 103, 130); textSize = 11f; isAntiAlias = true }
            val greenBg = Paint().apply { color = Color.rgb(233, 251, 240); isAntiAlias = true }
            val iceBg = Paint().apply { color = Color.rgb(238, 244, 255); isAntiAlias = true }
            val greenBold = Paint().apply {
                color = Color.rgb(22, 163, 74); textSize = 18f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); isAntiAlias = true
            }
            val footerText = "Thank you for your timely payment! Generated via RentBillBook."

            fun drawPageFooter(canvas: Canvas) {
                canvas.drawText(footerText, 140f, 804f, textMuted)
            }

            fun startContinuationPage(): Canvas {
                drawPageFooter(c)
                doc.finishPage(page)
                pageNumber += 1
                page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNumber).create())
                c = page.canvas
                c.drawRect(0f, 0f, 595f, 56f, navyPaint)
                c.drawText(
                    "RentBillBook — Bill No: ${bill.billNumber}",
                    36f,
                    34f,
                    Paint().apply {
                        color = Color.WHITE; textSize = 14f
                        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); isAntiAlias = true
                    }
                )
                c.drawText(
                    "Page $pageNumber",
                    510f,
                    34f,
                    Paint().apply { color = Color.rgb(220, 232, 255); textSize = 11f; isAntiAlias = true }
                )
                return c
            }

            // Top Navy Header Band (preserves internal billNumber unchanged)
            c.drawRect(0f, 0f, 595f, 96f, navyPaint)
            val brandOffset = drawBrandLogo(c, left = 32f, top = 24f, size = 48f)
            val whiteTitle = Paint().apply {
                color = Color.WHITE; textSize = 24f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); isAntiAlias = true
            }
            val whiteSub = Paint().apply { color = Color.rgb(220, 232, 255); textSize = 11f; isAntiAlias = true }
            c.drawText("RentBillBook", 36f + brandOffset, 48f, whiteTitle)
            c.drawText("Rental Property Management", 36f + brandOffset, 68f, whiteSub)
            c.drawText("MONTHLY BILL", 430f, 44f, Paint(whiteTitle).apply { textSize = 16f })
            c.drawText("Bill No: ${bill.billNumber}", 410f, 64f, whiteSub)
            c.drawText("Date: ${DateUtils.formatDisplayDate(bill.billDate)}", 410f, 80f, whiteSub)

            // Landlord & Tenant Info Box
            c.drawRoundRect(36f, 118f, 559f, 238f, 12f, 12f, iceBg)
            c.drawText("Landlord: ${landlord?.fullName ?: "Property Owner"}", 52f, 144f, textBold)
            c.drawText("Property: ${property?.propertyName ?: "—"} (${property?.address ?: ""})", 52f, 164f, textMuted)
            c.drawText("Tenant: ${tenant?.fullName ?: "—"}  |  Mobile: ${tenant?.mobileNumber ?: "—"}", 52f, 190f, textDark)
            val displayPeriod = if (bill.billingPeriodStart.isNotBlank() && bill.billingPeriodEnd.isNotBlank()) {
                DateUtils.formatStoredBillPeriodLabel(bill.billingPeriodStart, bill.billingPeriodEnd)
            } else {
                DateUtils.formatDisplayDate(bill.billingPeriodStart.ifBlank { bill.billDate })
            }
            c.drawText("Unit: ${unit?.unitName ?: "—"}  |  Period: $displayPeriod", 52f, 212f, textDark)

            // Table Header
            var y = 274f
            c.drawRect(36f, y - 20f, 559f, y + 10f, iceBg)
            c.drawText("Particulars", 52f, y, textBold)
            c.drawText("Amount", 460f, y, textBold)
            y += 32f

            if (lineItems.isNotEmpty()) {
                lineItems.forEach { item ->
                    if (y > 720f) {
                        startContinuationPage()
                        y = 92f
                    }
                    c.drawText(item.description, 52f, y, textDark)
                    c.drawText(MoneyFormatter.formatRupees(item.amountPaise), 460f, y, textDark)
                    y += 26f
                }
            } else {
                c.drawText("Monthly Rent", 52f, y, textDark)
                c.drawText(MoneyFormatter.formatRupees(bill.rentAmountPaise), 460f, y, textDark)
                y += 26f
                c.drawText("Electricity Charge", 52f, y, textDark)
                c.drawText(MoneyFormatter.formatRupees(bill.electricityAmountPaise), 460f, y, textDark)
                y += 26f
                c.drawText("Previous Outstanding", 52f, y, textDark)
                c.drawText(MoneyFormatter.formatRupees(bill.previousOutstandingPaise), 460f, y, textDark)
                y += 26f
            }

            // Keep totals + balance + status together without overlapping footer
            if (y > 650f) {
                startContinuationPage()
                y = 96f
            }

            // Total Payable highlight
            y += 12f
            c.drawRoundRect(36f, y - 24f, 559f, y + 22f, 10f, 10f, greenBg)
            c.drawText("Total Payable", 52f, y + 5f, Paint(textBold).apply { textSize = 16f })
            c.drawText(MoneyFormatter.formatRupees(bill.totalPayablePaise), 430f, y + 6f, greenBold)

            y += 52f
            c.drawText("Amount Paid: ${MoneyFormatter.formatRupees(bill.totalPaidPaise)}", 52f, y, textDark)
            c.drawText("Remaining Balance: ${MoneyFormatter.formatRupees(bill.remainingAmountPaise)}", 320f, y, textBold)
            y += 26f
            val statusText = when (bill.status) {
                "PAID" -> "Paid"
                "PARTIALLY_PAID" -> "Partially Paid"
                else -> "Not Paid"
            }
            c.drawText("Bill Status: $statusText", 52f, y, textBold)

            // Conditional SCAN & PAY section: rendered ONLY when uploaded QR or valid UPI ID exists
            if (resolvedQr != null) {
                val sectionTitle = localizedContext.getString(R.string.pdf_scan_and_pay_title)
                val defaultInstruction = localizedContext.getString(R.string.payment_qr_default_instructions)
                val instructionText = resolvedQr.instructions?.takeIf { it.isNotBlank() } ?: defaultInstruction

                val instructionPaint = Paint().apply {
                    color = Color.rgb(72, 85, 112); textSize = 10.5f; isAntiAlias = true
                }
                val wrappedInstructionLines = wrapPdfText(instructionText, instructionPaint, maxWidth = 334f, maxLines = 4)
                val qrBoxSize = 136f
                val cardHeight = computeScanPayCardHeight(
                    hasOwnerName = !resolvedQr.ownerName.isNullOrBlank(),
                    hasUpiId = !resolvedQr.upiId.isNullOrBlank(),
                    instructionLineCount = wrappedInstructionLines.size,
                    qrBoxSize = qrBoxSize
                )

                val topGap = 24f
                val cardTop = if (shouldBreakPageForScanPay(y + topGap, cardHeight)) {
                    startContinuationPage()
                    84f
                } else {
                    y + topGap
                }

                drawScanAndPaySection(
                    canvas = c,
                    top = cardTop,
                    cardHeight = cardHeight,
                    qrBoxSize = qrBoxSize,
                    resolvedQr = resolvedQr,
                    sectionTitle = sectionTitle,
                    ownerLabel = resolvedQr.ownerName?.let {
                        localizedContext.getString(R.string.pdf_scan_and_pay_owner, it)
                    },
                    upiLabel = resolvedQr.upiId?.let {
                        localizedContext.getString(R.string.pdf_scan_and_pay_upi, it)
                    },
                    instructionLines = wrappedInstructionLines,
                    instructionPaint = instructionPaint
                )
            }

            drawPageFooter(c)
            doc.finishPage(page)
            FileOutputStream(outFile).use { doc.writeTo(it) }
            return outFile
        } catch (e: RuntimeException) {
            if (e is IllegalStateException) {
                val fallbackPeriod = if (bill.billingPeriodStart.isNotBlank() && bill.billingPeriodEnd.isNotBlank()) {
                    DateUtils.formatStoredBillPeriodLabel(bill.billingPeriodStart, bill.billingPeriodEnd)
                } else {
                    DateUtils.formatDisplayDate(bill.billingPeriodStart.ifBlank { bill.billDate })
                }
                val fallbackLines = mutableListOf(
                    "RentBillBook - Monthly Bill",
                    "Bill No: ${bill.billNumber}",
                    "Period: $fallbackPeriod",
                    "Landlord: ${landlord?.fullName ?: "Property Owner"}",
                    "Property: ${property?.propertyName ?: "—"}",
                    "Unit: ${unit?.unitName ?: "—"}",
                    "Tenant: ${tenant?.fullName ?: "—"}",
                    "Total Payable: ${MoneyFormatter.formatRupees(bill.totalPayablePaise)}",
                    "Paid: ${MoneyFormatter.formatRupees(bill.totalPaidPaise)} | Remaining: ${MoneyFormatter.formatRupees(bill.remainingAmountPaise)}"
                )
                if (resolvedQr != null) {
                    fallbackLines += localizedContext.getString(R.string.pdf_scan_and_pay_title)
                    resolvedQr.ownerName?.let {
                        fallbackLines += localizedContext.getString(R.string.pdf_scan_and_pay_owner, it)
                    }
                    resolvedQr.upiId?.let {
                        fallbackLines += localizedContext.getString(R.string.pdf_scan_and_pay_upi, it)
                    }
                    fallbackLines += resolvedQr.instructions?.takeIf { it.isNotBlank() }
                        ?: localizedContext.getString(R.string.payment_qr_default_instructions)
                }
                writeFallbackTextPdf(outFile = outFile, lines = fallbackLines)
                return outFile
            }
            throw e
        } finally {
            resolvedQr?.bitmap?.takeIf { !it.isRecycled }?.recycle()
            runCatching { doc.close() }
        }
    }

    private fun wrapPdfText(
        text: String,
        paint: Paint,
        maxWidth: Float,
        maxLines: Int = 4
    ): List<String> {
        val cleaned = text.trim().replace(Regex("\\s+"), " ")
        if (cleaned.isEmpty()) return emptyList()
        val words = cleaned.split(" ")
        val lines = mutableListOf<String>()
        var current = StringBuilder()
        for (word in words) {
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (paint.measureText(candidate) <= maxWidth || current.isEmpty()) {
                current = StringBuilder(candidate)
            } else {
                lines += current.toString()
                if (lines.size >= maxLines) break
                current = StringBuilder(word)
            }
        }
        if (current.isNotEmpty() && lines.size < maxLines) {
            lines += current.toString()
        }
        return lines
    }

    private fun drawScanAndPaySection(
        canvas: Canvas,
        top: Float,
        cardHeight: Float,
        qrBoxSize: Float,
        resolvedQr: ResolvedBillPaymentQr,
        sectionTitle: String,
        ownerLabel: String?,
        upiLabel: String?,
        instructionLines: List<String>,
        instructionPaint: Paint
    ) {
        val cardLeft = 36f
        val cardRight = 559f
        val cardBottom = top + cardHeight

        val cardBgPaint = Paint().apply {
            color = Color.rgb(244, 248, 255)
            isAntiAlias = true
        }
        val cardBorderPaint = Paint().apply {
            color = Color.rgb(196, 214, 242)
            style = Paint.Style.STROKE
            strokeWidth = 1.25f
            isAntiAlias = true
        }
        canvas.drawRoundRect(cardLeft, top, cardRight, cardBottom, 12f, 12f, cardBgPaint)
        canvas.drawRoundRect(cardLeft, top, cardRight, cardBottom, 12f, 12f, cardBorderPaint)

        // Left: Crisp white QR box with generous quiet-zone padding and exact aspect-ratio preservation
        val qrBoxLeft = cardLeft + 16f
        val qrBoxTop = top + (cardHeight - qrBoxSize) / 2f
        val qrBoxRight = qrBoxLeft + qrBoxSize
        val qrBoxBottom = qrBoxTop + qrBoxSize
        canvas.drawRoundRect(
            qrBoxLeft,
            qrBoxTop,
            qrBoxRight,
            qrBoxBottom,
            8f,
            8f,
            Paint().apply { color = Color.WHITE; isAntiAlias = true }
        )
        canvas.drawRoundRect(
            qrBoxLeft,
            qrBoxTop,
            qrBoxRight,
            qrBoxBottom,
            8f,
            8f,
            Paint().apply {
                color = Color.rgb(212, 224, 244)
                style = Paint.Style.STROKE
                strokeWidth = 1f
                isAntiAlias = true
            }
        )

        val quietZonePad = 8f
        val innerSize = qrBoxSize - quietZonePad * 2f
        val drawRect = OwnerPaymentQrHelper.computeAspectPreservingRect(
            srcWidth = resolvedQr.bitmap.width,
            srcHeight = resolvedQr.bitmap.height,
            boxLeft = qrBoxLeft + quietZonePad,
            boxTop = qrBoxTop + quietZonePad,
            boxWidth = innerSize,
            boxHeight = innerSize
        )
        val bitmapPaint = Paint().apply {
            isAntiAlias = resolvedQr.mode == PaymentQrDisplayMode.UPLOADED_QR
            isFilterBitmap = resolvedQr.mode == PaymentQrDisplayMode.UPLOADED_QR
        }
        canvas.drawBitmap(resolvedQr.bitmap, null, drawRect, bitmapPaint)

        // Right: SCAN & PAY header, Owner Name, UPI ID, and wrapped payment instructions
        val textLeft = qrBoxRight + 18f
        var textY = top + 30f

        val headingPaint = Paint().apply {
            color = Color.rgb(20, 47, 110)
            textSize = 14.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val ownerPaint = Paint().apply {
            color = Color.rgb(15, 30, 66)
            textSize = 12.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val upiPaint = Paint().apply {
            color = Color.rgb(29, 108, 224)
            textSize = 12.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }

        canvas.drawText(sectionTitle, textLeft, textY, headingPaint)
        textY += 10f
        canvas.drawLine(
            textLeft,
            textY,
            cardRight - 16f,
            textY,
            Paint().apply { color = Color.rgb(214, 226, 246); strokeWidth = 1f; isAntiAlias = true }
        )
        textY += 20f

        if (!ownerLabel.isNullOrBlank()) {
            canvas.drawText(ownerLabel, textLeft, textY, ownerPaint)
            textY += 20f
        }
        if (!upiLabel.isNullOrBlank()) {
            canvas.drawText(upiLabel, textLeft, textY, upiPaint)
            textY += 20f
        }

        textY += 4f
        instructionLines.forEach { line ->
            canvas.drawText(line, textLeft, textY, instructionPaint)
            textY += 15f
        }
    }

    fun generateReceiptPdf(
        landlord: LandlordEntity?,
        property: PropertyEntity?,
        unit: UnitEntity?,
        tenant: TenantEntity?,
        bill: BillEntity?,
        payment: PaymentEntity,
        receipt: ReceiptEntity,
        allPayments: List<PaymentEntity> = emptyList(),
        allBills: List<BillEntity> = emptyList(),
        allUnits: List<UnitEntity> = emptyList(),
        allProperties: List<PropertyEntity> = emptyList(),
        autoSyncEnabled: Boolean = true
    ): File {
        val seqInitial = computeReceiptSequenceForBill(
            payment = payment,
            bill = bill,
            allPayments = allPayments,
            allBills = allBills
        )
        val isCompletingInitial = isFinalCompletingPayment(
            payment = payment,
            bill = bill,
            allPayments = allPayments
        )
        val outFile = resolveNonOverwritingReceiptFile(
            dir = exportsDir(),
            payment = payment,
            receipt = receipt,
            bill = bill,
            unit = unit,
            property = property,
            initialSequence = seqInitial,
            allUnits = allUnits,
            allProperties = allProperties,
            isCompletingBill = isCompletingInitial
        )
        val doc = PdfDocument()
        try {
            val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
            val page = doc.startPage(pageInfo)
            val c = page.canvas

        val navyPaint = Paint().apply { color = Color.rgb(20, 47, 110); isAntiAlias = true }
        val textDark = Paint().apply { color = Color.rgb(15, 30, 66); textSize = 13f; isAntiAlias = true }
        val textBold = Paint().apply {
            color = Color.rgb(15, 30, 66); textSize = 14f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); isAntiAlias = true
        }
        val textMuted = Paint().apply { color = Color.rgb(90, 103, 130); textSize = 11f; isAntiAlias = true }
        val isPendingSync = autoSyncEnabled && (payment.syncStatus != "SYNCED" || receipt.status == "PROVISIONAL")

        c.drawRect(0f, 0f, 595f, 96f, navyPaint)
        val receiptLogoOffset = drawBrandLogo(c, left = 32f, top = 24f, size = 48f)
        val whiteTitle = Paint().apply {
            color = Color.WHITE; textSize = 22f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); isAntiAlias = true
        }
        c.drawText("RentBillBook — Payment Receipt", 36f + receiptLogoOffset, 48f, whiteTitle)
        c.drawText("Receipt No: ${receipt.receiptNumber}", 36f + receiptLogoOffset, 72f, Paint().apply { color = Color.rgb(220, 232, 255); textSize = 12f; isAntiAlias = true })

        var y = 138f
        if (isPendingSync) {
            val warnBg = Paint().apply { color = Color.rgb(255, 244, 229); isAntiAlias = true }
            val warnTxt = Paint().apply {
                color = Color.rgb(217, 119, 6); textSize = 13f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); isAntiAlias = true
            }
            c.drawRoundRect(36f, y - 22f, 559f, y + 18f, 10f, 10f, warnBg)
            c.drawText("PROVISIONAL RECEIPT — PENDING CLOUD SYNC (Awaiting Server Verification)", 52f, y + 3f, warnTxt)
            y += 46f
        }

        val seq = computeReceiptSequenceForBill(
            payment = payment,
            bill = bill,
            allPayments = allPayments,
            allBills = allBills
        )
        val isCompletingBill = isFinalCompletingPayment(
            payment = payment,
            bill = bill,
            allPayments = allPayments
        )
        val displayPeriod = if (bill != null && bill.billingPeriodStart.isNotBlank() && bill.billingPeriodEnd.isNotBlank()) {
            DateUtils.formatStoredBillPeriodLabel(bill.billingPeriodStart, bill.billingPeriodEnd)
        } else {
            DateUtils.formatDisplayDate(payment.paymentDate)
        }
        val billSettlementLabel = when {
            payment.paymentStatus == "REVERSED" -> "Reversed"
            isCompletingBill -> "Paid in Full"
            bill != null && bill.remainingAmountPaise > 0L ->
                "Partial Payment #$seq (Remaining: ${MoneyFormatter.formatRupees(bill.remainingAmountPaise)})"
            else -> "Payment #$seq"
        }

        val rows = listOf(
            "Receipt Number" to receipt.receiptNumber,
            "Payment Number" to payment.paymentNumber,
            "Payment Date" to DateUtils.formatDisplayDate(payment.paymentDate),
            "Landlord" to (landlord?.fullName ?: "Property Owner"),
            "Tenant" to listOfNotNull(tenant?.fullName, tenant?.mobileNumber?.takeIf { it.isNotBlank() }).joinToString(" • ").ifBlank { "—" },
            "Property & Unit" to "${property?.propertyName ?: "—"} — ${unit?.unitName ?: "—"}",
            "Related Bill" to (bill?.billNumber ?: "—"),
            "Billing Period" to displayPeriod,
            "Amount Received" to MoneyFormatter.formatRupees(payment.amountPaise),
            "Bill Settlement" to billSettlementLabel,
            "Payment Method" to payment.paymentMethod,
            "Reference No." to (payment.transactionReference ?: "—"),
            "Sync Status" to if (isPendingSync) "Pending Sync (Provisional)" else "Verified & Synced"
        )
        rows.forEach { (label, value) ->
            c.drawText(label, 52f, y, textMuted)
            c.drawText(value, 220f, y, if (label == "Amount Received") textBold else textDark)
            y += 26f
        }

        // Payment audit history for this bill
        val billPayments = if (bill != null) {
            allPayments
                .filter { it.billId == bill.billId }
                .let { list -> if (list.any { it.paymentId == payment.paymentId }) list else list + payment }
                .sortedWith(compareBy<PaymentEntity> { it.createdAt }.thenBy { it.paymentDate }.thenBy { it.paymentId })
        } else {
            listOf(payment)
        }
        if (billPayments.isNotEmpty() && y < 650f) {
            y += 10f
            c.drawText("Payment History on This Bill", 52f, y, textBold)
            y += 20f
            billPayments.take(6).forEachIndexed { idx, p ->
                val marker = if (p.paymentId == payment.paymentId) " (This Receipt)" else ""
                val ref = p.transactionReference?.takeIf { it.isNotBlank() }?.let { " • Ref: $it" } ?: ""
                val statusTag = if (p.paymentStatus == "REVERSED") " [REVERSED]" else ""
                c.drawText(
                    "${idx + 1}. ${DateUtils.formatDisplayDate(p.paymentDate)} • ${MoneyFormatter.formatRupees(p.amountPaise)} • ${p.paymentMethod}$ref$statusTag$marker",
                    52f,
                    y,
                    textMuted
                )
                y += 18f
            }
        }

        val bannerBg = Paint().apply {
            color = if (isPendingSync) Color.rgb(255, 244, 229) else Color.rgb(233, 251, 240)
            isAntiAlias = true
        }
        val bannerTxt = Paint().apply {
            color = if (isPendingSync) Color.rgb(217, 119, 6) else Color.rgb(22, 163, 74)
            textSize = 14f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); isAntiAlias = true
        }
        y = maxOf(y + 18f, 700f).coerceAtMost(770f)
        c.drawRoundRect(36f, y - 22f, 559f, y + 20f, 10f, 10f, bannerBg)
        c.drawText(
            if (isPendingSync) "Recorded offline locally. Final server confirmation pending." else "Payment received successfully!",
            52f, y + 4f, bannerTxt
        )

        doc.finishPage(page)
        FileOutputStream(outFile).use { doc.writeTo(it) }
        return outFile
        } catch (e: RuntimeException) {
            if (e is IllegalStateException) {
                writeFallbackTextPdf(
                    outFile = outFile,
                    lines = listOf(
                        "RentBillBook - Payment Receipt",
                        "Receipt No: ${receipt.receiptNumber}",
                        "Payment No: ${payment.paymentNumber}",
                        "Property: ${property?.propertyName ?: "—"} | Unit: ${unit?.unitName ?: "—"}",
                        "Tenant: ${tenant?.fullName ?: "—"}",
                        "Amount Received: ${MoneyFormatter.formatRupees(payment.amountPaise)}",
                        "Method: ${payment.paymentMethod} | Ref: ${payment.transactionReference ?: "—"}"
                    )
                )
                return outFile
            }
            throw e
        } finally {
            runCatching { doc.close() }
        }
    }

    /**
     * Saves a generated PDF to the user's Downloads/RentBillBook folder via MediaStore (API 29+,
     * zero storage permissions required) or app-scoped Documents/RentBillBook on older devices.
     * Preserves the exact filename (e.g., Bill_Room-101_Sep-2026.pdf / Receipt_Room-101_Sep-2026_01.pdf).
     */
    fun savePdfToDownloads(sourceFile: File): Result<String> {
        return try {
            val fileName = sourceFile.name
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/RentBillBook")
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                if (uri != null) {
                    resolver.openOutputStream(uri)?.use { out ->
                        FileInputStream(sourceFile).use { input -> input.copyTo(out) }
                    }
                    return Result.success(fileName)
                }
            }
            val docsRoot = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: context.filesDir
            val targetDir = File(docsRoot, "RentBillBook").apply { mkdirs() }
            val targetFile = File(targetDir, fileName)
            sourceFile.copyTo(targetFile, overwrite = true)
            Result.success(targetFile.name)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun generateMonthlyReportPdf(report: MonthlyCollectionReport, landlordName: String): File {
        val doc = PdfDocument()
        try {
            val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
            val page = doc.startPage(pageInfo)
            val c = page.canvas
            val navyPaint = Paint().apply { color = Color.rgb(20, 47, 110); isAntiAlias = true }
            val textBold = Paint().apply {
                color = Color.rgb(15, 30, 66); textSize = 14f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); isAntiAlias = true
            }
            val textDark = Paint().apply { color = Color.rgb(15, 30, 66); textSize = 13f; isAntiAlias = true }

            c.drawRect(0f, 0f, 595f, 88f, navyPaint)
            val logoOffset = drawBrandLogo(c, left = 32f, top = 20f, size = 44f)
            c.drawText("RentBillBook — Monthly Collection Report", 36f + logoOffset, 44f, Paint().apply {
                color = Color.WHITE; textSize = 19f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); isAntiAlias = true
            })
            c.drawText("Month: ${DateUtils.formatMonthLabel(report.yearMonth)}  |  Landlord: $landlordName", 36f + logoOffset, 68f, Paint().apply {
                color = Color.rgb(220, 232, 255); textSize = 12f; isAntiAlias = true
            })

            var y = 136f
            val lines = listOf(
                "Rent Collected" to MoneyFormatter.formatRupees(report.rentCollectedPaise),
                "Electricity Collected" to MoneyFormatter.formatRupees(report.electricityCollectedPaise),
                "Total Collection" to MoneyFormatter.formatRupees(report.totalCollectedPaise),
                "Outstanding Balance" to MoneyFormatter.formatRupees(report.outstandingPaise),
                "Total Units" to report.totalUnits.toString(),
                "Occupied Units" to report.occupiedUnits.toString()
            )
            lines.forEach { (k, v) ->
                c.drawText(k, 48f, y, textDark)
                c.drawText(v, 360f, y, textBold)
                y += 32f
            }
            y += 16f
            c.drawText("Payment Method Breakdown", 48f, y, textBold)
            y += 28f
            report.paymentMethodBreakdown.forEach { (method, amt) ->
                c.drawText(method, 48f, y, textDark)
                c.drawText(MoneyFormatter.formatRupees(amt), 360f, y, textDark)
                y += 26f
            }

            doc.finishPage(page)
            val outFile = File(exportsDir(), "Monthly_Report_${report.yearMonth}.pdf")
            FileOutputStream(outFile).use { doc.writeTo(it) }
            return outFile
        } finally {
            doc.close()
        }
    }

    fun generateYearlyReportPdf(report: YearlyCollectionReport, landlordName: String): File {
        val doc = PdfDocument()
        try {
            val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
            val page = doc.startPage(pageInfo)
            val c = page.canvas
            val navyPaint = Paint().apply { color = Color.rgb(20, 47, 110); isAntiAlias = true }
            val textBold = Paint().apply {
                color = Color.rgb(15, 30, 66); textSize = 13f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); isAntiAlias = true
            }
            val textDark = Paint().apply { color = Color.rgb(15, 30, 66); textSize = 12f; isAntiAlias = true }

            c.drawRect(0f, 0f, 595f, 88f, navyPaint)
            val logoOffset = drawBrandLogo(c, left = 32f, top = 20f, size = 44f)
            c.drawText("RentBillBook — Yearly Collection Report (${report.year})", 36f + logoOffset, 44f, Paint().apply {
                color = Color.WHITE; textSize = 17.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); isAntiAlias = true
            })
            c.drawText("Landlord: $landlordName", 36f + logoOffset, 68f, Paint().apply {
                color = Color.rgb(220, 232, 255); textSize = 12f; isAntiAlias = true
            })

            var y = 130f
            c.drawText("Month", 48f, y, textBold)
            c.drawText("Rent", 180f, y, textBold)
            c.drawText("Electricity", 320f, y, textBold)
            c.drawText("Total", 460f, y, textBold)
            y += 28f

            report.buckets.forEach { b ->
                c.drawText(b.monthLabel, 48f, y, textDark)
                c.drawText(MoneyFormatter.formatRupees(b.rentPaise), 180f, y, textDark)
                c.drawText(MoneyFormatter.formatRupees(b.electricityPaise), 320f, y, textDark)
                c.drawText(MoneyFormatter.formatRupees(b.totalPaise), 460f, y, textBold)
                y += 24f
            }
            y += 20f
            c.drawText("TOTAL (${report.year})", 48f, y, textBold)
            c.drawText(MoneyFormatter.formatRupees(report.totalRentPaise), 180f, y, textBold)
            c.drawText(MoneyFormatter.formatRupees(report.totalElectricityPaise), 320f, y, textBold)
            c.drawText(MoneyFormatter.formatRupees(report.totalCollectionPaise), 460f, y, textBold)

            doc.finishPage(page)
            val outFile = File(exportsDir(), "Yearly_Report_${report.year}.pdf")
            FileOutputStream(outFile).use { doc.writeTo(it) }
            return outFile
        } finally {
            doc.close()
        }
    }

    /**
     * Generates a professional Financial Report PDF for Monthly, Yearly, Tenant-wise, or Unit-wise tabs
     * with RentBillBook branding, 3 financial metric boxes, Collection vs Pending donut chart, and breakdown.
     */
    fun generateFinancialReportPdf(
        report: FinancialReportSummary,
        landlordName: String
    ): File {
        val outFile = File(exportsDir(), buildFinancialReportPdfFileName(report))
        val doc = PdfDocument()
        try {
            val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
            val page = doc.startPage(pageInfo)
            val c = page.canvas

        val navyPaint = Paint().apply { color = Color.rgb(20, 47, 110); isAntiAlias = true }
        val whiteTitle = Paint().apply {
            color = Color.WHITE; textSize = 22f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); isAntiAlias = true
        }
        val whiteSub = Paint().apply { color = Color.rgb(220, 232, 255); textSize = 11.5f; isAntiAlias = true }
        val textDark = Paint().apply { color = Color.rgb(15, 30, 66); textSize = 13f; isAntiAlias = true }
        val textBold = Paint().apply {
            color = Color.rgb(15, 30, 66); textSize = 14f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); isAntiAlias = true
        }
        val textMuted = Paint().apply { color = Color.rgb(90, 103, 130); textSize = 11f; isAntiAlias = true }

        // Top Branding Bar
        c.drawRect(0f, 0f, 595f, 102f, navyPaint)
        val reportLogoOffset = drawBrandLogo(c, left = 32f, top = 26f, size = 48f)
        c.drawText("RentBillBook — Financial Report", 36f + reportLogoOffset, 44f, whiteTitle)
        c.drawText(
            "Landlord: ${landlordName.ifBlank { "Property Owner" }}   |   Generated: ${DateUtils.formatDisplayDate(DateUtils.todayIso())}",
            36f + reportLogoOffset,
            70f,
            whiteSub
        )

        // Report Scope Banner
        val scopeBg = Paint().apply { color = Color.rgb(236, 244, 255); isAntiAlias = true }
        c.drawRoundRect(36f, 122f, 559f, 182f, 12f, 12f, scopeBg)
        c.drawText("Report Type: ${report.reportType.label}", 52f, 147f, textBold)
        c.drawText("Scope: ${report.periodOrSubjectLabel}", 52f, 168f, textDark)

        // 3 Financial Summary Cards (Total Collection, Total Billed, Total Pending)
        val cardTop = 204f
        val cardBottom = 296f
        val cardWidth = 164f
        val gap = 15.5f

        data class PdfCardSpec(
            val title: String,
            val amount: String,
            val bgColor: Int,
            val accentColor: Int
        )

        val cards = listOf(
            PdfCardSpec(
                "Total Collection",
                MoneyFormatter.formatRupees(report.totalCollectionPaise),
                Color.rgb(233, 251, 240),
                Color.rgb(22, 163, 74)
            ),
            PdfCardSpec(
                "Total Billed",
                MoneyFormatter.formatRupees(report.totalBilledPaise),
                Color.rgb(238, 244, 255),
                Color.rgb(37, 99, 235)
            ),
            PdfCardSpec(
                "Total Pending",
                MoneyFormatter.formatRupees(report.totalPendingPaise),
                Color.rgb(254, 236, 236),
                Color.rgb(220, 38, 38)
            )
        )

        cards.forEachIndexed { index, spec ->
            val left = 36f + index * (cardWidth + gap)
            val right = left + cardWidth
            c.drawRoundRect(left, cardTop, right, cardBottom, 12f, 12f, Paint().apply {
                color = spec.bgColor; isAntiAlias = true
            })
            c.drawText(spec.title, left + 14f, cardTop + 30f, Paint(textBold).apply { textSize = 12f })
            c.drawText(
                spec.amount,
                left + 14f,
                cardTop + 66f,
                Paint().apply {
                    color = spec.accentColor
                    textSize = 18f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    isAntiAlias = true
                }
            )
        }

        // Donut Chart & Breakdown Section
        val sectionTop = 324f
        val borderPaint = Paint().apply {
            color = Color.rgb(220, 228, 242)
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
            isAntiAlias = true
        }
        c.drawRoundRect(36f, sectionTop, 559f, 566f, 14f, 14f, Paint().apply {
            color = Color.WHITE; isAntiAlias = true
        })
        c.drawRoundRect(36f, sectionTop, 559f, 566f, 14f, 14f, borderPaint)
        c.drawText("Collection vs Pending Summary", 54f, sectionTop + 32f, textBold)

        val cx = 148f
        val cy = sectionTop + 140f
        val radius = 72f
        val strokeW = 28f
        val arcRect = RectF(cx - radius, cy - radius, cx + radius, cy + radius)

        val trackPaint = Paint().apply {
            color = Color.rgb(225, 230, 240)
            style = Paint.Style.STROKE
            strokeWidth = strokeW
            isAntiAlias = true
        }
        val bluePaint = Paint().apply {
            color = Color.rgb(29, 108, 224)
            style = Paint.Style.STROKE
            strokeWidth = strokeW
            isAntiAlias = true
        }

        c.drawArc(arcRect, 0f, 360f, false, trackPaint)
        val sweepAngle = when {
            report.totalBilledPaise <= 0L && report.totalCollectionPaise <= 0L -> 0f
            report.totalPendingPaise == 0L && report.totalCollectionPaise > 0L -> 360f
            else -> {
                val denom = maxOf(
                    report.totalCollectionPaise + report.totalPendingPaise,
                    report.totalBilledPaise,
                    1L
                )
                ((report.totalCollectionPaise.toDouble() / denom.toDouble()) * 360.0)
                    .toFloat()
                    .coerceIn(0f, 360f)
            }
        }
        if (sweepAngle > 0f) {
            c.drawArc(arcRect, -90f, sweepAngle, false, bluePaint)
        }

        val centerAlignBold = Paint(textBold).apply {
            textAlign = Paint.Align.CENTER
            textSize = 15f
        }
        val centerAlignMuted = Paint(textMuted).apply {
            textAlign = Paint.Align.CENTER
            textSize = 10.5f
        }
        c.drawText(MoneyFormatter.formatRupees(report.totalCollectionPaise), cx, cy - 4f, centerAlignBold)
        c.drawText("Collected", cx, cy + 14f, centerAlignMuted)
        c.drawText("of ${MoneyFormatter.formatRupees(report.totalBilledPaise)}", cx, cy + 28f, centerAlignMuted)

        // Legend Breakdown Box
        val legendLeft = 266f
        c.drawRoundRect(legendLeft, sectionTop + 64f, 538f, sectionTop + 210f, 12f, 12f, Paint().apply {
            color = Color.rgb(248, 250, 254); isAntiAlias = true
        })
        c.drawRoundRect(legendLeft, sectionTop + 64f, 538f, sectionTop + 210f, 12f, 12f, borderPaint)

        // Collected legend row
        c.drawRoundRect(
            legendLeft + 16f,
            sectionTop + 92f,
            legendLeft + 30f,
            sectionTop + 106f,
            4f,
            4f,
            Paint().apply { color = Color.rgb(29, 108, 224); isAntiAlias = true }
        )
        c.drawText("Collected Amount", legendLeft + 40f, sectionTop + 104f, textDark)
        c.drawText(
            "${MoneyFormatter.formatRupees(report.totalCollectionPaise)} (${DateUtils.formatPercent(report.collectedPercent)})",
            legendLeft + 40f,
            sectionTop + 124f,
            textBold
        )

        // Pending legend row
        c.drawRoundRect(
            legendLeft + 16f,
            sectionTop + 150f,
            legendLeft + 30f,
            sectionTop + 164f,
            4f,
            4f,
            Paint().apply { color = Color.rgb(216, 223, 236); isAntiAlias = true }
        )
        c.drawText("Pending Amount", legendLeft + 40f, sectionTop + 162f, textDark)
        c.drawText(
            "${MoneyFormatter.formatRupees(report.totalPendingPaise)} (${DateUtils.formatPercent(report.pendingPercent)})",
            legendLeft + 40f,
            sectionTop + 182f,
            textBold
        )

        // Activity counts footer note
        c.drawText(
            "Bills in scope: ${report.billCount}   |   Payments recorded: ${report.paymentCount}",
            54f,
            sectionTop + 230f,
            textMuted
        )
        c.drawText("Generated by RentBillBook — Rental Property Management", 136f, 792f, textMuted)

        doc.finishPage(page)
        FileOutputStream(outFile).use { doc.writeTo(it) }
        return outFile
        } catch (e: RuntimeException) {
            if (e is IllegalStateException) {
                writeFallbackFinancialReportPdf(outFile, report, landlordName)
                return outFile
            }
            throw e
        } finally {
            runCatching { doc.close() }
        }
    }

    private fun writeFallbackFinancialReportPdf(
        outFile: File,
        report: FinancialReportSummary,
        landlordName: String
    ) {
        fun esc(text: String): String =
            text.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)")

        val lines = listOf(
            "RentBillBook - Financial Report",
            "Landlord: ${landlordName.ifBlank { "Property Owner" }}",
            "Report Type: ${report.reportType.label}",
            "Scope: ${report.periodOrSubjectLabel}",
            "Generated Date: ${DateUtils.formatDisplayDate(DateUtils.todayIso())}",
            "Total Collection: ${MoneyFormatter.formatRupees(report.totalCollectionPaise)} (${DateUtils.formatPercent(report.collectedPercent)})",
            "Total Billed: ${MoneyFormatter.formatRupees(report.totalBilledPaise)}",
            "Total Pending: ${MoneyFormatter.formatRupees(report.totalPendingPaise)} (${DateUtils.formatPercent(report.pendingPercent)})",
            "Bills: ${report.billCount} | Payments: ${report.paymentCount}"
        )
        writeFallbackTextPdf(outFile, lines)
    }

    private fun writeFallbackTextPdf(
        outFile: File,
        lines: List<String>
    ) {
        fun esc(text: String): String =
            text.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)")

        val streamBody = buildString {
            append("BT\n/F1 12 Tf\n50 780 Td\n")
            lines.forEachIndexed { idx, line ->
                if (idx > 0) append("0 -20 Td\n")
                append("(${esc(line)}) Tj\n")
            }
            append("ET\n")
        }
        val pdfBytes = buildString {
            append("%PDF-1.4\n")
            append("1 0 obj << /Type /Catalog /Pages 2 0 R >> endobj\n")
            append("2 0 obj << /Type /Pages /Kids [3 0 R] /Count 1 >> endobj\n")
            append("3 0 obj << /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Contents 4 0 R /Resources << /Font << /F1 5 0 R >> >> >> endobj\n")
            append("4 0 obj << /Length ${streamBody.toByteArray(Charsets.UTF_8).size} >> stream\n$streamBody\nendstream endobj\n")
            append("5 0 obj << /Type /Font /Subtype /Type1 /BaseFont /Helvetica >> endobj\n")
            append("trailer << /Root 1 0 R >>\n%%EOF\n")
        }.toByteArray(Charsets.UTF_8)
        outFile.writeBytes(pdfBytes)
    }

    /**
     * Generates a standards-compliant multi-sheet Excel .xlsx (OOXML) workbook containing
     * Properties, Units, Tenants, Bills, Payments, and Deposits sheets with proper XML escaping.
     */
    fun generateExcelExport(
        bills: List<BillEntity>,
        tenantsById: Map<String, TenantEntity>,
        unitsById: Map<String, UnitEntity>,
        properties: List<PropertyEntity> = emptyList(),
        tenancies: List<TenancyEntity> = emptyList(),
        payments: List<PaymentEntity> = emptyList(),
        deposits: List<DepositEntity> = emptyList()
    ): File {
        val outFile = File(exportsDir(), "RentBillBook_Export_${DateUtils.todayIso()}.xlsx")
        val propsById = properties.associateBy { it.propertyId }
        val billsById = bills.associateBy { it.billId }

        fun escXml(raw: String): String = buildString(raw.length) {
            raw.forEach { ch ->
                when (ch) {
                    '&' -> append("&amp;")
                    '<' -> append("&lt;")
                    '>' -> append("&gt;")
                    '"' -> append("&quot;")
                    '\'' -> append("&apos;")
                    else -> if (ch.code >= 0x20 || ch == '\t' || ch == '\n' || ch == '\r') append(ch)
                }
            }
        }

        fun colName(colIdx: Int): String {
            var n = colIdx + 1
            val sb = StringBuilder()
            while (n > 0) {
                val rem = (n - 1) % 26
                sb.insert(0, ('A'.code + rem).toChar())
                n = (n - 1) / 26
            }
            return sb.toString()
        }

        fun buildWorksheetXml(header: List<String>, rows: List<List<String>>): String {
            val sb = StringBuilder()
            sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
            fun writeRow(rowNum: Int, cells: List<String>) {
                sb.append("<row r=\"").append(rowNum).append("\">")
                cells.forEachIndexed { cIdx, v ->
                    sb.append("<c r=\"").append(colName(cIdx)).append(rowNum)
                        .append("\" t=\"inlineStr\"><is><t>").append(escXml(v)).append("</t></is></c>")
                }
                sb.append("</row>")
            }
            writeRow(1, header)
            rows.forEachIndexed { idx, row -> writeRow(idx + 2, row) }
            sb.append("</sheetData></worksheet>")
            return sb.toString()
        }

        val sheets = listOf(
            "Bills" to buildWorksheetXml(
                header = listOf(
                    "Bill No", "Billing Period", "Bill Date", "Tenant", "Unit", "Property",
                    "Rent (INR)", "Electricity (INR)", "Prev Outstanding", "Total Payable", "Paid", "Remaining", "Status"
                ),
                rows = bills.map { b ->
                    listOf(
                        b.billNumber,
                        "${b.billingPeriodStart} to ${b.billingPeriodEnd}",
                        b.billDate,
                        tenantsById[b.tenantId]?.fullName ?: "",
                        unitsById[b.unitId]?.unitName ?: "",
                        propsById[b.propertyId]?.propertyName ?: "",
                        MoneyFormatter.paiseToInputString(b.rentAmountPaise),
                        MoneyFormatter.paiseToInputString(b.electricityAmountPaise),
                        MoneyFormatter.paiseToInputString(b.previousOutstandingPaise),
                        MoneyFormatter.paiseToInputString(b.totalPayablePaise),
                        MoneyFormatter.paiseToInputString(b.totalPaidPaise),
                        MoneyFormatter.paiseToInputString(b.remainingAmountPaise),
                        b.status
                    )
                }
            ),
            "Payments" to buildWorksheetXml(
                header = listOf("Payment No", "Date", "Tenant", "Unit", "Bill No", "Amount (INR)", "Method", "Reference", "Status"),
                rows = payments.map { p ->
                    listOf(
                        p.paymentNumber,
                        p.paymentDate,
                        tenantsById[p.tenantId]?.fullName ?: "",
                        unitsById[p.unitId]?.unitName ?: "",
                        billsById[p.billId]?.billNumber ?: "",
                        MoneyFormatter.paiseToInputString(p.amountPaise),
                        p.paymentMethod,
                        p.transactionReference ?: "",
                        p.paymentStatus
                    )
                }
            ),
            "Properties" to buildWorksheetXml(
                header = listOf("Property Name", "Type", "Address", "Total Units", "Floors"),
                rows = properties.map { p ->
                    listOf(
                        p.propertyName,
                        p.propertyType,
                        p.address,
                        p.totalUnits.toString(),
                        p.floorCount?.toString() ?: ""
                    )
                }
            ),
            "Units" to buildWorksheetXml(
                header = listOf("Unit Name", "Property", "Type", "Floor", "Monthly Rent (INR)", "Elec Rate (INR)", "Occupancy"),
                rows = unitsById.values.sortedBy { it.unitName }.map { u ->
                    listOf(
                        u.unitName,
                        propsById[u.propertyId]?.propertyName ?: "",
                        u.unitType,
                        u.floor ?: "",
                        MoneyFormatter.paiseToInputString(u.monthlyRentPaise),
                        MoneyFormatter.paiseToInputString(u.electricityRatePaise),
                        u.occupancyStatus
                    )
                }
            ),
            "Tenants" to buildWorksheetXml(
                header = listOf("Full Name", "Mobile", "Type", "Members", "Active Unit", "Tenancy Status"),
                rows = tenantsById.values.sortedBy { it.fullName }.map { t ->
                    val activeTcy = tenancies.firstOrNull { it.tenantId == t.tenantId && it.tenancyStatus == "ACTIVE" }
                    listOf(
                        t.fullName,
                        t.mobileNumber,
                        t.tenantType,
                        t.memberCount.toString(),
                        activeTcy?.let { unitsById[it.unitId]?.unitName } ?: "",
                        if (activeTcy != null) "ACTIVE" else "INACTIVE"
                    )
                }
            ),
            "Deposits" to buildWorksheetXml(
                header = listOf("Tenant", "Unit", "Deposit (INR)", "Received Date", "Refunded (INR)", "Refund Date", "Status"),
                rows = deposits.map { d ->
                    listOf(
                        tenantsById[d.tenantId]?.fullName ?: "",
                        unitsById[d.unitId]?.unitName ?: "",
                        MoneyFormatter.paiseToInputString(d.depositAmountPaise),
                        d.receivedDate,
                        MoneyFormatter.paiseToInputString(d.refundAmountPaise),
                        d.refundDate ?: "",
                        d.status
                    )
                }
            )
        )

        val sheetsXml = sheets.mapIndexed { idx, (name, _) ->
            """<sheet name="${escXml(name)}" sheetId="${idx + 1}" r:id="rId${idx + 1}"/>"""
        }.joinToString("")
        val workbookXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets>$sheetsXml</sheets></workbook>"""

        val relsEntries = sheets.mapIndexed { idx, _ ->
            """<Relationship Id="rId${idx + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet${idx + 1}.xml"/>"""
        }.joinToString("")
        val workbookRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">$relsEntries</Relationships>"""

        val rootRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>"""

        val overridesXml = sheets.mapIndexed { idx, _ ->
            """<Override PartName="/xl/worksheets/sheet${idx + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>"""
        }.joinToString("")
        val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>$overridesXml</Types>"""

        ZipOutputStream(FileOutputStream(outFile)).use { zos ->
            fun putEntry(name: String, content: String) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
            putEntry("[Content_Types].xml", contentTypes)
            putEntry("_rels/.rels", rootRels)
            putEntry("xl/workbook.xml", workbookXml)
            putEntry("xl/_rels/workbook.xml.rels", workbookRels)
            sheets.forEachIndexed { idx, (_, xml) ->
                putEntry("xl/worksheets/sheet${idx + 1}.xml", xml)
            }
        }
        return outFile
    }

    fun writeJsonBackupFile(jsonContent: String): File {
        val outFile = File(exportsDir(), "RentBillBook_Backup_${DateUtils.todayIso()}.json")
        outFile.writeText(jsonContent, Charsets.UTF_8)
        return outFile
    }

    fun getShareUri(file: File) =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    fun shareFile(file: File, mimeType: String, title: String, preferWhatsApp: Boolean = false) {
        val uri = getShareUri(file)
        val baseIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (preferWhatsApp) {
            val waIntent = Intent(baseIntent).setPackage("com.whatsapp")
            if (waIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(waIntent)
                return
            }
        }
        val chooser = Intent.createChooser(baseIntent, title).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    companion object {
        private val UNIT_TYPE_PREFIX_REGEX =
            Regex("^(room|shop|flat|office|unit|studio|hall|floor|house|godown|warehouse)\\b", RegexOption.IGNORE_CASE)
        private val INVALID_FILENAME_CHARS = Regex("[^A-Za-z0-9-]+")
        private val MULTI_DASH = Regex("-{2,}")

        /**
         * Removes invalid filesystem characters (spaces, slashes, colons, etc.) and normalizes separators to '-'.
         */
        fun sanitizeFileNameSegment(raw: String, fallback: String = "Unit"): String {
            val cleaned = raw.trim()
                .replace(INVALID_FILENAME_CHARS, "-")
                .replace(MULTI_DASH, "-")
                .trim('-')
            return cleaned.ifBlank { fallback }
        }

        /**
         * Formats unit type and number cleanly for filenames:
         * - "Room 101" (ROOM) -> "Room-101"
         * - "Shop 1" (SHOP) -> "Shop-1"
         * - "101" (ROOM) -> "Room-101"
         * - "1" (SHOP) -> "Shop-1"
         */
        fun formatUnitLabelForFileName(unit: UnitEntity?): String {
            if (unit == null) return "Unit"
            val trimmedName = unit.unitName.trim()
            if (trimmedName.isBlank()) {
                return sanitizeFileNameSegment(formatUnitTypeLabel(unit.unitType), "Unit")
            }
            val combined = if (UNIT_TYPE_PREFIX_REGEX.containsMatchIn(trimmedName)) {
                trimmedName
            } else {
                "${formatUnitTypeLabel(unit.unitType)} $trimmedName"
            }
            return sanitizeFileNameSegment(combined, "Unit")
        }

        private fun formatUnitTypeLabel(unitType: String): String {
            val clean = unitType.trim().uppercase(Locale.US)
            return when (clean) {
                "ROOM" -> "Room"
                "SHOP" -> "Shop"
                "FLAT" -> "Flat"
                "OFFICE" -> "Office"
                else -> clean.lowercase(Locale.US).replaceFirstChar { it.uppercaseChar() }.ifBlank { "Unit" }
            }
        }

        /**
         * Formats a billing month ("YYYY-MM" or "YYYY-MM-DD") consistently as "Mon-YYYY" (e.g. "Nov-2026", "Oct-2026").
         */
        fun formatBillingMonthForFileName(yearMonthOrIsoDate: String?): String {
            val ym = yearMonthOrIsoDate?.trim()?.take(7).orEmpty()
            if (!Regex("^\\d{4}-\\d{2}$").matches(ym)) {
                return sanitizeFileNameSegment(ym, "Unknown-Month")
            }
            return try {
                val inFmt = SimpleDateFormat("yyyy-MM", Locale.US).apply { isLenient = false }
                val outFmt = SimpleDateFormat("MMM-yyyy", Locale.ENGLISH)
                val parsed = inFmt.parse(ym)
                if (parsed != null) outFmt.format(parsed) else sanitizeFileNameSegment(ym, "Unknown-Month")
            } catch (_: Exception) {
                sanitizeFileNameSegment(ym, "Unknown-Month")
            }
        }

        /**
         * Returns a sanitized property identifier ONLY when another unit in a different property
         * under the same landlord account has an identical normalized unit name.
         */
        fun resolvePropertyDisambiguator(
            property: PropertyEntity?,
            unit: UnitEntity?,
            allUnits: List<UnitEntity>,
            allProperties: List<PropertyEntity> = emptyList()
        ): String? {
            if (unit == null || property == null) return null
            val targetNormalized = formatUnitLabelForFileName(unit).lowercase(Locale.US)
            val hasCollision = allUnits.any { other ->
                other.landlordId == unit.landlordId &&
                    other.unitId != unit.unitId &&
                    other.propertyId != unit.propertyId &&
                    formatUnitLabelForFileName(other).lowercase(Locale.US) == targetNormalized
            }
            if (!hasCollision) return null

            val basePropSegment = sanitizeFileNameSegment(
                property.propertyName,
                fallback = property.propertyId.takeLast(6)
            )
            val propNameAlsoCollides = allProperties.any { otherProp ->
                otherProp.landlordId == property.landlordId &&
                    otherProp.propertyId != property.propertyId &&
                    sanitizeFileNameSegment(otherProp.propertyName, "").equals(basePropSegment, ignoreCase = true)
            }
            return if (propNameAlsoCollides) {
                "${basePropSegment}-${sanitizeFileNameSegment(property.propertyId.takeLast(4), "id")}"
            } else {
                basePropSegment
            }
        }

        private val ISO_DATE_REGEX = Regex("^\\d{4}-\\d{2}-\\d{2}$")

        /**
         * Formats an ISO date ("YYYY-MM-DD") for custom-period PDF filenames:
         * - `includeYear = false`: `"3Sep"`, `"1Jan"`, `"31Mar"`
         * - `includeYear = true`: `"3Dec-2026"`, `"31Mar-2027"`
         */
        internal fun formatCustomDateForFileName(isoDate: String, includeYear: Boolean): String {
            val clean = isoDate.trim().take(10)
            if (!ISO_DATE_REGEX.matches(clean)) return sanitizeFileNameSegment(clean, "Date")
            return try {
                val inFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
                val outFmt = SimpleDateFormat(if (includeYear) "dMMM-yyyy" else "dMMM", Locale.ENGLISH)
                val parsed = inFmt.parse(clean)
                if (parsed != null) outFmt.format(parsed) else sanitizeFileNameSegment(clean, "Date")
            } catch (_: Exception) {
                sanitizeFileNameSegment(clean, "Date")
            }
        }

        /**
         * Formats a bill's billing period into a safe filename segment:
         * - Regular monthly bills (e.g. `2026-09-01`..`2026-09-30` or `2026-11-01`..`2026-11-30`):
         *   ending month `Mon-YYYY`, e.g. `Oct-2026`, `Dec-2026`.
         * - Custom-period or multi-month bills:
         *   - Same year (`2026-09-03`..`2026-12-03`) -> `3Sep-to-3Dec-2026`
         *   - Same year (`2027-01-01`..`2027-03-31`) -> `1Jan-to-31Mar-2027`
         *   - Cross year (`2026-11-03`..`2027-02-03`) -> `3Nov-2026-to-3Feb-2027`
         * Always uses the bill's saved `billingPeriodStart`/`billingPeriodEnd` (never payment or PDF creation date).
         */
        fun formatBillingPeriodForFileName(
            bill: BillEntity?,
            fallbackDateIso: String? = null
        ): String {
            val rawStart = bill?.billingPeriodStart?.trim()?.take(10).orEmpty()
            val rawEnd = bill?.billingPeriodEnd?.trim()?.take(10).orEmpty()
            if (ISO_DATE_REGEX.matches(rawStart) && ISO_DATE_REGEX.matches(rawEnd) && rawEnd >= rawStart) {
                if (DateUtils.isRegularMonthlyPeriod(rawStart, rawEnd)) {
                    val expectedAnniv = DateUtils.anniversaryDate(rawStart, 1)
                    val endAnniversary = if (rawEnd == expectedAnniv) rawEnd else DateUtils.addDays(rawEnd, 1)
                    return formatBillingMonthForFileName(endAnniversary)
                }
                val sameYear = rawStart.take(4) == rawEnd.take(4)
                val startSeg = formatCustomDateForFileName(rawStart, includeYear = !sameYear)
                val endSeg = formatCustomDateForFileName(rawEnd, includeYear = true)
                return "${startSeg}-to-${endSeg}"
            }
            if (ISO_DATE_REGEX.matches(rawStart)) {
                return formatBillingMonthForFileName(DateUtils.anniversaryDate(rawStart, 1))
            }
            if (ISO_DATE_REGEX.matches(rawEnd)) {
                return formatBillingMonthForFileName(rawEnd)
            }
            val fallback = bill?.billDate?.takeIf { it.isNotBlank() } ?: fallbackDateIso
            return formatBillingMonthForFileName(fallback)
        }

        internal fun formatPeriodRangeForFileName(startIso: String, endAnniversaryIso: String): String {
            return formatBillingMonthForFileName(endAnniversaryIso)
        }

        /**
         * Builds standardized Bill PDF filename:
         * - Bill_Room-101_Sep-2026.pdf
         * - Bill_Room-104_Oct-2026.pdf
         * - Bill_Shop-1_Oct-2026.pdf
         * - Bill_Room-101_Sunrise-Heights_Sep-2026.pdf (when duplicate unit names exist across properties)
         */
        fun buildBillPdfFileName(
            bill: BillEntity,
            unit: UnitEntity?,
            property: PropertyEntity? = null,
            allUnits: List<UnitEntity> = emptyList(),
            allProperties: List<PropertyEntity> = emptyList(),
            allBills: List<BillEntity> = emptyList()
        ): String {
            val unitSeg = formatUnitLabelForFileName(unit)
            val propSeg = resolvePropertyDisambiguator(property, unit, allUnits, allProperties)
            val periodSeg = formatBillingPeriodForFileName(bill, fallbackDateIso = bill.billDate)
            val hasPeriodCollision = allBills.any { other ->
                other.landlordId == bill.landlordId &&
                    other.billId != bill.billId &&
                    other.unitId == bill.unitId &&
                    formatBillingPeriodForFileName(other, fallbackDateIso = other.billDate) == periodSeg
            }
            val disambigSuffix = if (hasPeriodCollision) {
                "_${sanitizeFileNameSegment(bill.billNumber.ifBlank { bill.billId.takeLast(6) }, "bill")}"
            } else ""
            return if (propSeg != null) {
                "Bill_${unitSeg}_${propSeg}_${periodSeg}${disambigSuffix}.pdf"
            } else {
                "Bill_${unitSeg}_${periodSeg}${disambigSuffix}.pdf"
            }
        }

        /**
         * Determines whether [payment] is the final payment that completed [bill]'s balance.
         * Earlier partial payments on a now-paid bill ALWAYS return false so their sequential
         * receipts (-0001, -0002) remain stable and never collide with the final -Paid receipt.
         */
        fun isFinalCompletingPayment(
            payment: PaymentEntity,
            bill: BillEntity?,
            allPayments: List<PaymentEntity>
        ): Boolean {
            if (bill == null) return false
            if (payment.paymentStatus == "REVERSED" || payment.paymentStatus == "REJECTED") return false
            val billIsFullyPaid = bill.status == "PAID" || bill.remainingAmountPaise <= 0L
            if (!billIsFullyPaid) return false

            val activeBillPayments = allPayments
                .filter { p ->
                    p.landlordId == payment.landlordId &&
                        p.billId == bill.billId &&
                        p.paymentStatus != "REVERSED" &&
                        p.paymentStatus != "REJECTED"
                }
                .let { list ->
                    if (list.any { it.paymentId == payment.paymentId }) list else list + payment
                }
                .sortedWith(compareBy<PaymentEntity> { it.createdAt }.thenBy { it.paymentDate }.thenBy { it.paymentId })

            return activeBillPayments.lastOrNull()?.paymentId == payment.paymentId
        }

        /**
         * Computes deterministic 1-based sequential payment receipt index within the bill
         * (falling back to unit + billing period when bill is null).
         */
        fun computeReceiptSequenceForBill(
            payment: PaymentEntity,
            bill: BillEntity?,
            allPayments: List<PaymentEntity>,
            allBills: List<BillEntity> = emptyList()
        ): Int {
            val matching = if (bill != null) {
                allPayments
                    .filter { p ->
                        p.landlordId == payment.landlordId &&
                            p.billId == bill.billId &&
                            (p.paymentId == payment.paymentId ||
                                (p.paymentStatus != "REVERSED" && p.paymentStatus != "REJECTED"))
                    }
            } else {
                val billsById = allBills.associateBy { it.billId }
                val targetPeriod = formatBillingPeriodForFileName(null, fallbackDateIso = payment.paymentDate)
                allPayments.filter { p ->
                    p.landlordId == payment.landlordId &&
                        p.unitId == payment.unitId &&
                        formatBillingPeriodForFileName(billsById[p.billId], fallbackDateIso = p.paymentDate) == targetPeriod &&
                        (p.paymentId == payment.paymentId ||
                            (p.paymentStatus != "REVERSED" && p.paymentStatus != "REJECTED"))
                }
            }
                .let { list ->
                    if (list.any { it.paymentId == payment.paymentId }) list else list + payment
                }
                .sortedWith(compareBy<PaymentEntity> { it.createdAt }.thenBy { it.paymentDate }.thenBy { it.paymentId })

            val idx = matching.indexOfFirst { it.paymentId == payment.paymentId }
            return if (idx >= 0) idx + 1 else 1
        }

        /**
         * Backwards-compatible delegate to [computeReceiptSequenceForBill].
         */
        fun computeReceiptSequenceForMonth(
            payment: PaymentEntity,
            bill: BillEntity?,
            allPayments: List<PaymentEntity>,
            allBills: List<BillEntity>
        ): Int = computeReceiptSequenceForBill(payment, bill, allPayments, allBills)

        /**
         * Builds standardized Payment Receipt PDF filename:
         * - Receipt_Room-101_Sep-2026_01.pdf
         * - Receipt_Room-101_Sep-2026_02.pdf
         * - Receipt_Room-101_Sep-2026_03.pdf
         * - Receipt_Shop-1_Oct-2026_01.pdf
         */
        fun buildReceiptPdfFileName(
            payment: PaymentEntity,
            bill: BillEntity?,
            unit: UnitEntity?,
            property: PropertyEntity? = null,
            sequenceNumber: Int = 1,
            allUnits: List<UnitEntity> = emptyList(),
            allProperties: List<PropertyEntity> = emptyList(),
            @Suppress("UNUSED_PARAMETER") isBillCompletedByThisPayment: Boolean = false
        ): String {
            val unitSeg = formatUnitLabelForFileName(unit)
            val propSeg = resolvePropertyDisambiguator(property, unit, allUnits, allProperties)
            val periodSeg = formatBillingPeriodForFileName(bill, fallbackDateIso = payment.paymentDate)
            val seqSeg = sequenceNumber.coerceAtLeast(1).toString().padStart(2, '0')
            return if (propSeg != null) {
                "Receipt_${unitSeg}_${propSeg}_${periodSeg}_${seqSeg}.pdf"
            } else {
                "Receipt_${unitSeg}_${periodSeg}_${seqSeg}.pdf"
            }
        }

        fun buildFinancialReportPdfFileName(report: FinancialReportSummary): String {
            val typeSeg = sanitizeFileNameSegment(report.reportType.label, "Report")
            val tagSeg = sanitizeFileNameSegment(report.fileTag, "Summary")
            return "RentBillBook_Report_${typeSeg}_${tagSeg}.pdf"
        }

        internal fun computeScanPayCardHeight(
            hasOwnerName: Boolean,
            hasUpiId: Boolean,
            instructionLineCount: Int,
            qrBoxSize: Float = 136f
        ): Float {
            var textHeight = 30f + 10f + 20f
            if (hasOwnerName) textHeight += 20f
            if (hasUpiId) textHeight += 20f
            textHeight += 4f + instructionLineCount.coerceAtLeast(1) * 15f + 16f
            return maxOf(qrBoxSize + 32f, textHeight)
        }

        internal fun shouldBreakPageForScanPay(
            cardTopY: Float,
            cardHeight: Float,
            pageFooterLimitY: Float = 772f
        ): Boolean = (cardTopY + cardHeight) > pageFooterLimitY
    }
}
