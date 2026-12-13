package com.thecorporatedeveloper.rentbillbook.core.common

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

object MoneyFormatter {

    /**
     * Converts integer paise to Indian currency display (e.g., 448000 -> "₹4,480", 54000000 -> "₹5,40,000").
     * Shows 2 decimals only when non-zero paise exist (e.g., 448050 -> "₹4,480.50").
     */
    fun formatRupees(paise: Long): String {
        val isNegative = paise < 0
        val absPaise = abs(paise)
        val rupees = absPaise / 100
        val remPaise = absPaise % 100
        val formattedInt = formatIndianInteger(rupees)
        val prefix = if (isNegative) "-₹" else "₹"
        return if (remPaise == 0L) {
            "$prefix$formattedInt"
        } else {
            val dec = remPaise.toString().padStart(2, '0')
            "$prefix$formattedInt.$dec"
        }
    }

    fun formatIndianInteger(value: Long): String {
        val s = value.toString()
        if (s.length <= 3) return s
        val lastThree = s.takeLast(3)
        val rest = s.dropLast(3)
        val grouped = StringBuilder()
        var i = rest.length
        while (i > 0) {
            val start = maxOf(0, i - 2)
            if (grouped.isNotEmpty()) grouped.insert(0, ',')
            grouped.insert(0, rest.substring(start, i))
            i = start
        }
        return "$grouped,$lastThree"
    }

    /**
     * Live input sanitizer for currency / decimal amount fields.
     * Strips negative signs, plus signs, letters, whitespace, extra decimal points,
     * and restricts fractional precision to [maxDecimals] digits (default 2 for paise).
     */
    fun sanitizeNonNegativeDecimal(input: String, maxDecimals: Int = 2): String {
        val sb = StringBuilder()
        var dotSeen = false
        var decimalsAfterDot = 0
        for (ch in input) {
            when {
                ch.isDigit() -> {
                    if (dotSeen) {
                        if (decimalsAfterDot < maxDecimals) {
                            sb.append(ch)
                            decimalsAfterDot++
                        }
                    } else {
                        sb.append(ch)
                    }
                }
                ch == '.' && !dotSeen && maxDecimals > 0 -> {
                    dotSeen = true
                    if (sb.isEmpty()) sb.append('0')
                    sb.append('.')
                }
            }
        }
        return sb.toString()
    }

    /**
     * Live input sanitizer for non-negative whole integer fields (meter readings, unit counts, floors).
     */
    fun sanitizeNonNegativeInteger(input: String): String =
        input.filter { it.isDigit() }

    /**
     * Parses a user-entered non-negative rupee string (e.g., "4500", "4,500.50") into exact integer paise.
     * Rejects negative values, signs, invalid characters, multiple decimal points, or >2 decimal places.
     */
    fun parseRupeesToPaise(input: String): Long? {
        val clean = input.trim().replace(",", "").replace("₹", "").trim()
        if (clean.isEmpty()) return null
        if (clean.any { !it.isDigit() && it != '.' }) return null
        val parts = clean.split(".")
        if (parts.size > 2) return null
        if (parts[0].isEmpty() && (parts.size == 1 || parts[1].isEmpty())) return null
        if (parts.size == 2 && parts[1].length > 2) return null
        val whole = parts[0].ifEmpty { "0" }.toLongOrNull() ?: return null
        if (whole < 0L) return null
        val frac = if (parts.size == 2 && parts[1].isNotEmpty()) {
            val f = parts[1].padEnd(2, '0')
            f.toLongOrNull() ?: return null
        } else 0L
        if (whole > Long.MAX_VALUE / 100L - 1L) return null
        return whole * 100L + frac
    }

    fun formatPaise(paise: Long): String = formatRupees(paise)

    fun paiseToInputString(paise: Long): String {
        val safe = maxOf(0L, paise)
        val rupees = safe / 100
        val rem = safe % 100
        return if (rem == 0L) rupees.toString() else "$rupees.${rem.toString().padStart(2, '0')}"
    }

    fun paiseToEditableRupees(paise: Long): String = paiseToInputString(paise)
}

object DateUtils {
    private val indiaTz: TimeZone = TimeZone.getTimeZone("Asia/Kolkata")
    private val utcTz: TimeZone = TimeZone.getTimeZone("UTC")

    fun todayIso(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = indiaTz }
        return sdf.format(Date())
    }

    fun nowUtcIso(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply { timeZone = utcTz }
        return sdf.format(Date())
    }

    fun currentYearMonth(): String {
        val sdf = SimpleDateFormat("yyyy-MM", Locale.US).apply { timeZone = indiaTz }
        return sdf.format(Date())
    }

    fun currentYear(): Int {
        val cal = Calendar.getInstance(indiaTz)
        return cal.get(Calendar.YEAR)
    }

    private fun String.normalizeAsciiDigits(): String {
        val sb = StringBuilder(length)
        for (ch in this) {
            if (ch in '\u0966'..'\u096F') {
                sb.append(('0'.code + (ch.code - '\u0966'.code)).toChar())
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun formatDisplayDate(
        isoDate: String?,
        locale: Locale = AppLocaleState.currentDateLocale
    ): String {
        if (isoDate.isNullOrBlank()) return "—"
        return try {
            val inFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val outFmt = SimpleDateFormat("dd MMM yyyy", locale)
            val parsed = inFmt.parse(isoDate.take(10))
            if (parsed != null) outFmt.format(parsed).normalizeAsciiDigits() else isoDate
        } catch (_: Exception) {
            isoDate
        }
    }

    fun formatMonthLabel(
        yearMonth: String,
        locale: Locale = AppLocaleState.currentDateLocale
    ): String {
        return try {
            val inFmt = SimpleDateFormat("yyyy-MM", Locale.US)
            val outFmt = SimpleDateFormat("MMM yyyy", locale)
            val parsed = inFmt.parse(yearMonth.take(7))
            if (parsed != null) outFmt.format(parsed).normalizeAsciiDigits() else yearMonth
        } catch (_: Exception) {
            yearMonth
        }
    }

    fun formatFullMonthLabel(
        yearMonth: String,
        locale: Locale = AppLocaleState.currentDateLocale
    ): String {
        return try {
            val inFmt = SimpleDateFormat("yyyy-MM", Locale.US)
            val outFmt = SimpleDateFormat("MMMM yyyy", locale)
            val parsed = inFmt.parse(yearMonth.take(7))
            if (parsed != null) outFmt.format(parsed).normalizeAsciiDigits() else yearMonth
        } catch (_: Exception) {
            yearMonth
        }
    }

    fun shiftYearMonth(yearMonth: String, deltaMonths: Int): String {
        val parts = yearMonth.take(7).split("-")
        val y = parts.getOrNull(0)?.toIntOrNull() ?: currentYear()
        val m = (parts.getOrNull(1)?.toIntOrNull() ?: 1) - 1
        val cal = Calendar.getInstance(utcTz).apply {
            clear()
            set(Calendar.YEAR, y)
            set(Calendar.MONTH, m)
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, deltaMonths)
        }
        return String.format(Locale.US, "%04d-%02d", cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1)
    }

    fun yearMonthOf(year: Int, month1to12: Int): String {
        val clamped = month1to12.coerceIn(1, 12)
        return String.format(Locale.US, "%04d-%02d", year, clamped)
    }

    fun formatPercent(value: Double): String {
        val safe = if (value.isNaN() || value.isInfinite()) 0.0 else maxOf(0.0, value)
        return String.format(Locale.US, "%.1f%%", safe)
    }

    fun formatEpochToDisplay(
        epochMs: Long,
        locale: Locale = AppLocaleState.currentDateLocale
    ): String {
        if (epochMs <= 0L) return "Never"
        val sdf = SimpleDateFormat("dd MMM yyyy, hh:mm a", locale).apply { timeZone = indiaTz }
        return sdf.format(Date(epochMs)).normalizeAsciiDigits()
    }

    fun formatEpochTimeOnly(
        epochMs: Long,
        locale: Locale = AppLocaleState.currentDateLocale
    ): String {
        val sdf = SimpleDateFormat("hh:mm a", locale).apply { timeZone = indiaTz }
        return sdf.format(Date(epochMs)).normalizeAsciiDigits()
    }

    fun formatEpochShortDateTime(
        epochMs: Long,
        locale: Locale = AppLocaleState.currentDateLocale
    ): String {
        val sdf = SimpleDateFormat("dd MMM, hh:mm a", locale).apply { timeZone = indiaTz }
        return sdf.format(Date(epochMs)).normalizeAsciiDigits()
    }

    enum class NotificationDayBucket { TODAY, YESTERDAY, EARLIER }

    /**
     * Classifies [epochMs] against actual local calendar day boundaries (midnight-to-midnight)
     * in [timeZone] rather than naive 24-hour intervals.
     */
    fun classifyNotificationDayBucket(
        epochMs: Long,
        nowMs: Long = System.currentTimeMillis(),
        timeZone: TimeZone = indiaTz
    ): NotificationDayBucket {
        val startOfToday = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val todayStartMs = startOfToday.timeInMillis
        val yesterdayStartMs = (startOfToday.clone() as Calendar).apply {
            add(Calendar.DAY_OF_YEAR, -1)
        }.timeInMillis
        return when {
            epochMs >= todayStartMs -> NotificationDayBucket.TODAY
            epochMs >= yesterdayStartMs -> NotificationDayBucket.YESTERDAY
            else -> NotificationDayBucket.EARLIER
        }
    }

    fun getRecentYearMonths(count: Int = 12): List<String> {
        val cal = Calendar.getInstance(indiaTz)
        val fmt = SimpleDateFormat("yyyy-MM", Locale.US).apply { timeZone = indiaTz }
        return List(count) { idx ->
            val copy = cal.clone() as Calendar
            copy.add(Calendar.MONTH, -idx)
            fmt.format(copy.time)
        }
    }

    fun greetingHour(): Int = Calendar.getInstance(indiaTz).get(Calendar.HOUR_OF_DAY)

    /**
     * Deterministic month-end anniversary calculator.
     * E.g., move-in on 2026-01-31:
     *   cycleIndex = 0 -> 2026-01-31 to 2026-02-27 (or end-1)
     *   cycleStart(1) -> 2026-02-28 (clamped to Feb max day), cycleStart(2) -> 2026-03-31 (returns to 31st!).
     */
    fun anniversaryDate(moveInIso: String, monthsToAdd: Int): String {
        val parts = moveInIso.take(10).split("-")
        if (parts.size != 3) return moveInIso
        val startYear = parts[0].toIntOrNull() ?: return moveInIso
        val startMonth = (parts[1].toIntOrNull() ?: return moveInIso) - 1
        val anchorDay = parts[2].toIntOrNull() ?: return moveInIso

        val totalMonths = startYear * 12 + startMonth + monthsToAdd
        val targetYear = totalMonths / 12
        val targetMonth = totalMonths % 12

        val cal = Calendar.getInstance(utcTz).apply {
            clear()
            set(Calendar.YEAR, targetYear)
            set(Calendar.MONTH, targetMonth)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val clampedDay = minOf(anchorDay, maxDay)
        return String.format(Locale.US, "%04d-%02d-%02d", targetYear, targetMonth + 1, clampedDay)
    }

    fun addDays(isoDate: String, days: Int): String {
        val parts = isoDate.take(10).split("-")
        if (parts.size != 3) return isoDate
        val y = parts[0].toIntOrNull() ?: return isoDate
        val m = (parts[1].toIntOrNull() ?: return isoDate) - 1
        val d = parts[2].toIntOrNull() ?: return isoDate
        val cal = Calendar.getInstance(utcTz).apply {
            clear()
            set(y, m, d)
            add(Calendar.DAY_OF_MONTH, days)
        }
        return String.format(
            Locale.US,
            "%04d-%02d-%02d",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    /**
     * Returns (periodStart, periodEnd) for the billing cycle corresponding to targetYearMonth ("YYYY-MM")
     * anchored on moveInIso ("YYYY-MM-DD").
     */
    fun billingPeriodForMonth(moveInIso: String, targetYearMonth: String): Pair<String, String> {
        val moveParts = moveInIso.take(10).split("-")
        val targetParts = targetYearMonth.take(7).split("-")
        if (moveParts.size != 3 || targetParts.size != 2) {
            return "$targetYearMonth-01" to "$targetYearMonth-28"
        }
        val moveYear = moveParts[0].toIntOrNull() ?: 2026
        val moveMonth = moveParts[1].toIntOrNull() ?: 1
        val targetYear = targetParts[0].toIntOrNull() ?: moveYear
        val targetMonth = targetParts[1].toIntOrNull() ?: moveMonth
        val diffMonths = maxOf(0, (targetYear - moveYear) * 12 + (targetMonth - moveMonth))
        val start = anniversaryDate(moveInIso, diffMonths)
        val nextStart = anniversaryDate(moveInIso, diffMonths + 1)
        val end = addDays(nextStart, -1)
        return start to end
    }

    /**
     * Formats an anniversary-to-anniversary billing period cleanly, e.g.:
     * - "15 Jul – 15 Aug 2026" (same year)
     * - "15 Dec 2026 – 15 Jan 2027" (cross-year)
     */
    fun formatBillingPeriodLabel(
        startIso: String,
        endAnniversaryIso: String,
        locale: Locale = AppLocaleState.currentDateLocale
    ): String {
        return try {
            val inFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val dayMonFmt = SimpleDateFormat("d MMM", locale)
            val fullFmt = SimpleDateFormat("d MMM yyyy", locale)
            val startDate = inFmt.parse(startIso.take(10))
            val endDate = inFmt.parse(endAnniversaryIso.take(10))
            if (startDate != null && endDate != null) {
                if (startIso.take(4) == endAnniversaryIso.take(4)) {
                    "${dayMonFmt.format(startDate)} – ${fullFmt.format(endDate)}".normalizeAsciiDigits()
                } else {
                    "${fullFmt.format(startDate)} – ${fullFmt.format(endDate)}".normalizeAsciiDigits()
                }
            } else {
                "$startIso – $endAnniversaryIso"
            }
        } catch (_: Exception) {
            "$startIso – $endAnniversaryIso"
        }
    }

    private val isoDatePattern = Regex("^\\d{4}-\\d{2}-\\d{2}$")

    /**
     * Returns true when [billingPeriodStart]..[billingPeriodEnd] represents a single regular
     * monthly billing cycle (either stored inclusive as `anniversary - 1 day`, e.g. `2026-09-01`..`2026-09-30`
     * or `2026-09-03`..`2026-10-02`, or exact 1-month anniversary `2026-09-03`..`2026-10-03`).
     * Multi-month or custom-range periods (e.g. `2026-09-03`..`2026-12-03`, `2027-01-01`..`2027-03-31`)
     * return false.
     */
    fun isRegularMonthlyPeriod(
        billingPeriodStart: String?,
        billingPeriodEnd: String?
    ): Boolean {
        val start = billingPeriodStart?.trim()?.take(10).orEmpty()
        val end = billingPeriodEnd?.trim()?.take(10).orEmpty()
        if (!isoDatePattern.matches(start) || !isoDatePattern.matches(end) || end < start) {
            return false
        }
        val expectedAnniv = anniversaryDate(start, 1)
        val expectedStoredEnd = addDays(expectedAnniv, -1)
        return end == expectedStoredEnd || end == expectedAnniv
    }

    /**
     * Formats an exact full-date range where BOTH start and end dates are displayed verbatim
     * with year (e.g. `"3 Sep 2026 – 3 Dec 2026"`, `"1 Jan 2027 – 31 Mar 2027"`).
     */
    fun formatFullDateRangeLabel(
        startIso: String,
        endIso: String,
        locale: Locale = AppLocaleState.currentDateLocale
    ): String {
        return try {
            val inFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
            val fullFmt = SimpleDateFormat("d MMM yyyy", locale)
            val startDate = inFmt.parse(startIso.take(10))
            val endDate = inFmt.parse(endIso.take(10))
            if (startDate != null && endDate != null) {
                "${fullFmt.format(startDate)} – ${fullFmt.format(endDate)}".normalizeAsciiDigits()
            } else {
                "$startIso – $endIso"
            }
        } catch (_: Exception) {
            "$startIso – $endIso"
        }
    }

    /**
     * Given stored [billingPeriodStart] and [billingPeriodEnd]:
     * - For regular monthly anniversary cycles stored as `endAnniversary - 1 day`
     *   (e.g. `2026-07-15`..`2026-08-14`), displays `"15 Jul – 15 Aug 2026"`.
     * - For custom-period or multi-month bills (e.g. `2026-09-03`..`2026-12-03`),
     *   displays the exact stored start and end dates: `"3 Sep 2026 – 3 Dec 2026"`.
     */
    fun formatStoredBillPeriodLabel(
        billingPeriodStart: String,
        billingPeriodEnd: String,
        locale: Locale = AppLocaleState.currentDateLocale
    ): String {
        val cleanStart = billingPeriodStart.trim().take(10)
        val cleanEnd = billingPeriodEnd.trim().take(10)
        if (!isoDatePattern.matches(cleanStart) || !isoDatePattern.matches(cleanEnd)) {
            val fallback = cleanStart.ifBlank { cleanEnd }
            return if (fallback.length >= 7) formatMonthLabel(fallback.take(7), locale) else "—"
        }
        if (isRegularMonthlyPeriod(cleanStart, cleanEnd)) {
            val expectedAnniv = anniversaryDate(cleanStart, 1)
            val endAnniversary = if (cleanEnd == expectedAnniv) cleanEnd else addDays(cleanEnd, 1)
            return formatBillingPeriodLabel(cleanStart, endAnniversary, locale)
        }
        return formatFullDateRangeLabel(cleanStart, cleanEnd, locale)
    }

    /**
     * Compact yet accurate period label for bill/reading list rows and summaries:
     * - Custom-period or multi-month records (e.g. `2026-09-03`..`2026-12-03`) ALWAYS show
     *   the complete start and end dates (`"3 Sep 2026 – 3 Dec 2026"`).
     * - Single calendar-month bills (e.g. `2026-12-01`..`2026-12-31`) retain the concise
     *   month label (`"Dec 2026"`).
     * - Regular mid-month anniversary bills (e.g. `2026-09-03`..`2026-10-02`) show the full
     *   anniversary range (`"3 Sep – 3 Oct 2026"`).
     * - Legacy records lacking period bounds fall back to [fallbackDateIso].
     */
    fun formatBillPeriodSummaryLabel(
        billingPeriodStart: String?,
        billingPeriodEnd: String?,
        fallbackDateIso: String? = null,
        locale: Locale = AppLocaleState.currentDateLocale
    ): String {
        val cleanStart = billingPeriodStart?.trim()?.take(10).orEmpty()
        val cleanEnd = billingPeriodEnd?.trim()?.take(10).orEmpty()
        if (isoDatePattern.matches(cleanStart) && isoDatePattern.matches(cleanEnd) && cleanEnd >= cleanStart) {
            if (isRegularMonthlyPeriod(cleanStart, cleanEnd) && cleanStart.take(7) == cleanEnd.take(7)) {
                return formatMonthLabel(cleanStart.take(7), locale)
            }
            return formatStoredBillPeriodLabel(cleanStart, cleanEnd, locale)
        }
        val fallback = cleanStart.ifBlank { fallbackDateIso?.trim().orEmpty() }
        return if (fallback.length >= 7) formatMonthLabel(fallback.take(7), locale) else "—"
    }

    /**
     * Generates all completed monthly anniversary-to-anniversary billing periods for a tenancy
     * starting from [moveInIso] whose end anniversary date has been reached as of [cutoffDateIso]
     * (bounded by [moveOutIso] when the tenancy is closed).
     * Never returns periods before move-in or future/incomplete periods.
     */
    fun generateEligibleBillingPeriods(
        moveInIso: String,
        cutoffDateIso: String = todayIso(),
        moveOutIso: String? = null
    ): List<com.thecorporatedeveloper.rentbillbook.domain.model.BillingPeriod> {
        val isoRegex = Regex("^\\d{4}-\\d{2}-\\d{2}$")
        val cleanMoveIn = moveInIso.take(10)
        val cleanCutoff = cutoffDateIso.take(10)
        if (!isoRegex.matches(cleanMoveIn) || !isoRegex.matches(cleanCutoff)) return emptyList()

        val cleanMoveOut = moveOutIso?.take(10)?.takeIf { isoRegex.matches(it) }
        val effectiveCutoff = if (cleanMoveOut != null && cleanMoveOut < cleanCutoff) cleanMoveOut else cleanCutoff
        if (effectiveCutoff <= cleanMoveIn) return emptyList()

        val result = mutableListOf<com.thecorporatedeveloper.rentbillbook.domain.model.BillingPeriod>()
        var cycleIndex = 1
        while (cycleIndex <= 600) { // safety guard (50 years)
            val start = anniversaryDate(cleanMoveIn, cycleIndex - 1)
            val endAnniv = anniversaryDate(cleanMoveIn, cycleIndex)
            if (endAnniv > effectiveCutoff) break
            val storedPeriodEnd = addDays(endAnniv, -1)
            result.add(
                com.thecorporatedeveloper.rentbillbook.domain.model.BillingPeriod(
                    cycleIndex = cycleIndex,
                    startDate = start,
                    endAnniversaryDate = endAnniv,
                    billingPeriodEnd = storedPeriodEnd,
                    yearMonth = start.take(7),
                    displayLabel = formatBillingPeriodLabel(start, endAnniv),
                    isMovedOutCycle = cleanMoveOut != null
                )
            )
            cycleIndex++
        }
        return result
    }
}
