package com.thecorporatedeveloper.rentbillbook.core.reminder

import com.thecorporatedeveloper.rentbillbook.core.common.DateUtils
import com.thecorporatedeveloper.rentbillbook.core.database.BillEntity
import com.thecorporatedeveloper.rentbillbook.core.database.MeterReadingEntity
import com.thecorporatedeveloper.rentbillbook.core.database.TenancyEntity
import com.thecorporatedeveloper.rentbillbook.core.database.TenancyReminderEntity
import com.thecorporatedeveloper.rentbillbook.core.database.TenantEntity
import com.thecorporatedeveloper.rentbillbook.core.database.UnitEntity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Pure, deterministic scheduling & state-transition engine for RentBillBook's
 * Automatic Monthly Electricity Reading & Bill-Generation Reminder System.
 *
 * Rules implemented:
 * - Anchored on each active tenancy's moveInDate with month-end clamping (e.g. Jan 31 -> Feb 28/29 -> Mar 31).
 * - Two-stage workflow per billing cycle:
 *   1. READING_PENDING: triggers on anniversary date to record electricity reading (skipped if !unit.meterApplicable).
 *   2. BILL_PENDING: once reading is recorded, stops reading reminders and triggers bill-generation reminders.
 *   3. COMPLETED: once bill is generated for that billing period, stops all reminders for that cycle.
 *   4. CANCELLED: if tenancy is MOVED_OUT / vacant / deleted, cancels immediately.
 * - Schedule: strictly 2 daily slots while incomplete — 11:00 AM and 5:00 PM (local timezone, defaulting to Asia/Kolkata).
 * - Maximum 2 notifications per tenancy per day; zero duplicate notifications per scheduled slot.
 * - Continues on subsequent days if still incomplete.
 * - Completely pure and timezone/clock injectable for deterministic testing.
 */
object ReminderEngine {

    const val STAGE_READING_PENDING = "READING_PENDING"
    const val STAGE_BILL_PENDING = "BILL_PENDING"
    const val STAGE_COMPLETED = "COMPLETED"
    const val STAGE_CANCELLED = "CANCELLED"

    const val SLOT_MORNING_HOUR = 11
    const val SLOT_EVENING_HOUR = 17
    const val MAX_REMINDERS_PER_DAY = 2

    val DEFAULT_TIME_ZONE: TimeZone = TimeZone.getTimeZone("Asia/Kolkata")

    enum class DailySlot(val suffix: String, val hourOfDay: Int) {
        MORNING_11AM("11", SLOT_MORNING_HOUR),
        EVENING_5PM("17", SLOT_EVENING_HOUR)
    }

    data class CycleWindow(
        val cycleIndex: Int, // 1 = first monthly anniversary after move-in
        val cycleKey: String, // YYYY-MM of dueDate (e.g. 2026-09)
        val billYearMonth: String, // YYYY-MM of billingPeriodStart (e.g. 2026-08)
        val billingPeriodStart: String, // e.g. 2026-08-12
        val billingPeriodEnd: String, // e.g. 2026-09-11
        val dueDate: String, // e.g. 2026-09-12
        val nextDueDate: String // e.g. 2026-10-12
    )

    data class DispatchDirective(
        val reminder: TenancyReminderEntity,
        val stage: String, // STAGE_READING_PENDING or STAGE_BILL_PENDING
        val title: String,
        val message: String,
        val unitName: String,
        val tenantName: String,
        val propertyId: String,
        val unitId: String,
        val tenancyId: String,
        val billYearMonth: String,
        val slotKey: String
    )

    data class EvaluationResult(
        val upserts: List<TenancyReminderEntity>,
        val dispatches: List<DispatchDirective>,
        val cancelledTenancyCycles: List<Pair<String, String>>, // (tenancyId, cycleKey) to clear notifications
        val nextTriggerAtMillis: Long?
    )

    fun resolveTimeZone(override: TimeZone? = null): TimeZone {
        if (override != null) return override
        val sys = TimeZone.getDefault()
        return if (sys != null && sys.id.isNotBlank()) sys else DEFAULT_TIME_ZONE
    }

    fun reminderIdFor(tenancyId: String, cycleKey: String): String {
        val cleanKey = cycleKey.replace("-", "_")
        return "rem_${tenancyId}_${cleanKey}"
    }

    fun formatLocalIsoDate(epochMillis: Long, timeZone: TimeZone = DEFAULT_TIME_ZONE): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { this.timeZone = timeZone }
        return fmt.format(Date(epochMillis))
    }

    /**
     * Returns the exact epoch millis for [isoDate] ("YYYY-MM-DD") at [hourOfDay]:[minute]:00.000 in [timeZone].
     */
    fun epochMillisForLocalDateTime(
        isoDate: String,
        hourOfDay: Int,
        minute: Int = 0,
        timeZone: TimeZone = DEFAULT_TIME_ZONE
    ): Long {
        val parts = isoDate.take(10).split("-")
        val y = parts.getOrNull(0)?.toIntOrNull() ?: 2026
        val m = (parts.getOrNull(1)?.toIntOrNull() ?: 1) - 1
        val d = parts.getOrNull(2)?.toIntOrNull() ?: 1
        return Calendar.getInstance(timeZone).apply {
            clear()
            set(Calendar.YEAR, y)
            set(Calendar.MONTH, m)
            set(Calendar.DAY_OF_MONTH, d)
            set(Calendar.HOUR_OF_DAY, hourOfDay)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    /**
     * Computes CycleWindow [cycleIndex] (>= 1) for a tenancy anchored on [moveInIso].
     * Example: moveInIso = "2026-08-12", cycleIndex = 1:
     * - billingPeriodStart = "2026-08-12"
     * - billingPeriodEnd   = "2026-09-11"
     * - dueDate            = "2026-09-12"
     * - nextDueDate        = "2026-10-12"
     * - cycleKey           = "2026-09"
     * - billYearMonth      = "2026-08"
     */
    fun cycleWindowForIndex(moveInIso: String, cycleIndex: Int): CycleWindow {
        val safeIdx = cycleIndex.coerceAtLeast(1)
        val periodStart = DateUtils.anniversaryDate(moveInIso, safeIdx - 1)
        val dueDate = DateUtils.anniversaryDate(moveInIso, safeIdx)
        val periodEnd = DateUtils.addDays(dueDate, -1)
        val nextDueDate = DateUtils.anniversaryDate(moveInIso, safeIdx + 1)
        return CycleWindow(
            cycleIndex = safeIdx,
            cycleKey = dueDate.take(7),
            billYearMonth = periodStart.take(7),
            billingPeriodStart = periodStart,
            billingPeriodEnd = periodEnd,
            dueDate = dueDate,
            nextDueDate = nextDueDate
        )
    }

    /**
     * Returns the latest due CycleWindow for [moveInIso] as of [todayIso] (i.e. largest cycleIndex >= 1
     * with dueDate <= todayIso), or null if the first monthly anniversary has not yet arrived.
     */
    fun activeDueCycle(moveInIso: String, todayIso: String): CycleWindow? {
        if (!isValidIsoDate(moveInIso) || !isValidIsoDate(todayIso)) return null
        val firstDue = DateUtils.anniversaryDate(moveInIso, 1)
        if (todayIso < firstDue) return null

        val mParts = moveInIso.take(10).split("-")
        val tParts = todayIso.take(10).split("-")
        val moveYear = mParts[0].toInt()
        val moveMonth = mParts[1].toInt()
        val todayYear = tParts[0].toInt()
        val todayMonth = tParts[1].toInt()

        var idx = maxOf(1, (todayYear - moveYear) * 12 + (todayMonth - moveMonth))
        while (DateUtils.anniversaryDate(moveInIso, idx + 1) <= todayIso) {
            idx++
        }
        while (idx > 1 && DateUtils.anniversaryDate(moveInIso, idx) > todayIso) {
            idx--
        }
        return if (DateUtils.anniversaryDate(moveInIso, idx) <= todayIso) {
            cycleWindowForIndex(moveInIso, idx)
        } else {
            null
        }
    }

    /**
     * Computes the billing cycle window that a given [readingDateIso] belongs to for duplicate reading checks.
     * - If readingDateIso is on/after the 1st monthly anniversary, maps to the activeDueCycle at readingDateIso.
     * - If readingDateIso is before the 1st monthly anniversary (manual early reading), maps to cycle 1.
     */
    fun cycleWindowForReadingDate(moveInIso: String, readingDateIso: String): CycleWindow? {
        if (!isValidIsoDate(moveInIso) || !isValidIsoDate(readingDateIso)) return null
        return activeDueCycle(moveInIso, readingDateIso) ?: cycleWindowForIndex(moveInIso, 1)
    }

    /**
     * Finds the matching electricity meter reading for a tenancy's billing period
     * ([periodStart]..[periodEnd]).
     *
     * Priority:
     * 1. Explicit period association (r.billingPeriodStart == periodStart && r.billingPeriodEnd == periodEnd).
     * 2. Legacy/anniversary readings without an explicit mismatched period:
     *    - recorded on/after dueDate (= periodEnd + 1) up to the next anniversary, OR
     *    - recorded inside [periodStart..periodEnd] or matching yearMonth.
     */
    fun findReadingForBillingPeriod(
        tenancy: TenancyEntity,
        periodStart: String,
        periodEnd: String,
        readings: List<MeterReadingEntity>,
        onlyUnbilled: Boolean = true
    ): MeterReadingEntity? {
        val candidates = readings.filter { r ->
            r.tenancyId == tenancy.tenancyId &&
                r.unitId == tenancy.unitId &&
                (!onlyUnbilled || r.billId == null)
        }

        // Priority 0: Explicit period match
        val explicitMatch = candidates
            .filter { it.billingPeriodStart == periodStart && it.billingPeriodEnd == periodEnd }
            .maxWithOrNull(compareBy<MeterReadingEntity> { it.readingDate }.thenBy { it.createdAt })
        if (explicitMatch != null) return explicitMatch

        // Exclude readings explicitly bound to a different billing period
        val legacyCandidates = candidates.filter {
            it.billingPeriodStart.isNullOrBlank() || it.billingPeriodEnd.isNullOrBlank()
        }

        val dueDate = DateUtils.addDays(periodEnd, 1)
        val moveParts = tenancy.moveInDate.take(10).split("-")
        val startParts = periodStart.take(10).split("-")
        val diffMonths = if (moveParts.size == 3 && startParts.size == 3) {
            maxOf(
                0,
                ((startParts[0].toIntOrNull() ?: 0) - (moveParts[0].toIntOrNull() ?: 0)) * 12 +
                    ((startParts[1].toIntOrNull() ?: 0) - (moveParts[1].toIntOrNull() ?: 0))
            )
        } else 0
        val nextDueDate = DateUtils.anniversaryDate(tenancy.moveInDate, diffMonths + 2)
        val yearMonth = periodStart.take(7)

        // Priority 1: Anniversary-window reading recorded on/after dueDate and before nextDueDate
        val anniversaryMatch = legacyCandidates
            .filter { it.readingDate >= dueDate && it.readingDate < nextDueDate }
            .maxWithOrNull(compareBy<MeterReadingEntity> { it.readingDate }.thenBy { it.createdAt })
        if (anniversaryMatch != null) return anniversaryMatch

        // Priority 2: Reading recorded inside the billing period or in the target yearMonth
        return legacyCandidates
            .filter {
                (it.readingDate >= periodStart && it.readingDate <= periodEnd) ||
                    it.readingDate.startsWith(yearMonth)
            }
            .maxWithOrNull(compareBy<MeterReadingEntity> { it.readingDate }.thenBy { it.createdAt })
    }

    /**
     * Finds the matching electricity meter reading for a tenancy's billing cycle identified by [yearMonth].
     */
    fun findReadingForBillingCycle(
        tenancy: TenancyEntity,
        yearMonth: String,
        readings: List<MeterReadingEntity>,
        onlyUnbilled: Boolean = true
    ): MeterReadingEntity? {
        val (periodStart, periodEnd) = DateUtils.billingPeriodForMonth(tenancy.moveInDate, yearMonth)
        return findReadingForBillingPeriod(tenancy, periodStart, periodEnd, readings, onlyUnbilled)
    }

    /**
     * Checks whether a non-reset meter reading has already been recorded for [tenancy] in the specified
     * billing period ([periodStart]..[periodEnd]), ignoring [excludeReadingId] during edits.
     */
    fun findDuplicateReadingForPeriod(
        tenancy: TenancyEntity,
        periodStart: String,
        periodEnd: String,
        existingReadings: List<MeterReadingEntity>,
        excludeReadingId: String? = null
    ): MeterReadingEntity? {
        val dueDate = DateUtils.addDays(periodEnd, 1)
        val moveParts = tenancy.moveInDate.take(10).split("-")
        val startParts = periodStart.take(10).split("-")
        val diffMonths = if (moveParts.size == 3 && startParts.size == 3) {
            maxOf(
                0,
                ((startParts[0].toIntOrNull() ?: 0) - (moveParts[0].toIntOrNull() ?: 0)) * 12 +
                    ((startParts[1].toIntOrNull() ?: 0) - (moveParts[1].toIntOrNull() ?: 0))
            )
        } else 0
        val nextDueDate = DateUtils.anniversaryDate(tenancy.moveInDate, diffMonths + 2)

        return existingReadings.firstOrNull { r ->
            if (r.readingId == excludeReadingId) return@firstOrNull false
            if (r.tenancyId != tenancy.tenancyId || r.unitId != tenancy.unitId) return@firstOrNull false
            if (r.correctionStatus == "METER_RESET") return@firstOrNull false
            if (!r.billingPeriodStart.isNullOrBlank() && !r.billingPeriodEnd.isNullOrBlank()) {
                r.billingPeriodStart == periodStart && r.billingPeriodEnd == periodEnd
            } else {
                (r.readingDate >= dueDate && r.readingDate < nextDueDate) ||
                    (r.readingDate >= periodStart && r.readingDate <= periodEnd)
            }
        }
    }

    /**
     * Resolves the previous meter reading value for [tenancy] when recording/editing [periodStart].
     * Uses the chronologically latest reading prior to [periodStart], or [tenancy.initialMeterReading].
     */
    fun resolvePreviousReadingForPeriod(
        tenancy: TenancyEntity,
        periodStart: String,
        existingReadings: List<MeterReadingEntity>,
        excludeReadingId: String? = null
    ): Long {
        val prior = existingReadings
            .filter { r ->
                r.readingId != excludeReadingId &&
                    r.tenancyId == tenancy.tenancyId &&
                    r.unitId == tenancy.unitId &&
                    (
                        (!r.billingPeriodEnd.isNullOrBlank() && r.billingPeriodEnd < periodStart) ||
                            (r.billingPeriodEnd.isNullOrBlank() && r.readingDate <= periodStart)
                    )
            }
            .maxWithOrNull(
                compareBy<MeterReadingEntity> { it.billingPeriodEnd ?: it.readingDate }
                    .thenBy { it.readingDate }
                    .thenBy { it.createdAt }
            )
        return prior?.currentReading ?: tenancy.initialMeterReading
    }

    /**
     * Checks whether a non-reset meter reading has already been recorded for [tenancy] in the same
     * billing period as [readingDateIso] to prevent duplicate readings for the same billing cycle.
     */
    fun findDuplicateReadingForCycle(
        tenancy: TenancyEntity,
        readingDateIso: String,
        existingReadings: List<MeterReadingEntity>
    ): MeterReadingEntity? {
        val targetCycle = cycleWindowForReadingDate(tenancy.moveInDate, readingDateIso) ?: return null
        val isPreFirstAnniversary = readingDateIso < DateUtils.anniversaryDate(tenancy.moveInDate, 1)

        return existingReadings.firstOrNull { r ->
            if (r.tenancyId != tenancy.tenancyId || r.unitId != tenancy.unitId) return@firstOrNull false
            if (r.correctionStatus == "METER_RESET") return@firstOrNull false
            if (isPreFirstAnniversary) {
                r.readingDate >= targetCycle.billingPeriodStart && r.readingDate < targetCycle.dueDate
            } else {
                r.readingDate >= targetCycle.dueDate && r.readingDate < targetCycle.nextDueDate
            }
        }
    }

    /**
     * Determines which daily reminder slot (11:00 AM or 5:00 PM) is currently active for [nowMillis] in [timeZone].
     * Returns null before 11:00 AM local time.
     */
    fun currentDailySlot(nowMillis: Long, timeZone: TimeZone = DEFAULT_TIME_ZONE): DailySlot? {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = nowMillis }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        return when {
            hour < SLOT_MORNING_HOUR -> null
            hour < SLOT_EVENING_HOUR -> DailySlot.MORNING_11AM
            else -> DailySlot.EVENING_5PM
        }
    }

    fun formatReadingReminderCopy(unitName: String, cycle: CycleWindow): Pair<String, String> {
        val dueMonthFull = formatMonthName(cycle.dueDate, full = true)
        val title = "Electricity Reading Reminder — $unitName"
        val message = "Please record $dueMonthFull reading for $unitName."
        return title to message
    }

    fun formatBillReminderCopy(
        unitName: String,
        cycle: CycleWindow,
        meterApplicable: Boolean
    ): Pair<String, String> {
        val startShort = formatMonthName(cycle.billingPeriodStart, full = false)
        val endShort = formatMonthName(cycle.dueDate, full = false)
        val rangeLabel = if (startShort == endShort) startShort else "$startShort-$endShort"
        val title = "Monthly Bill Reminder — $unitName"
        val message = if (meterApplicable) {
            "Electricity reading recorded for $unitName. Please generate the $rangeLabel bill."
        } else {
            "Monthly billing due for $unitName. Please generate the $rangeLabel bill."
        }
        return title to message
    }

    private fun formatMonthName(isoDate: String, full: Boolean): String {
        return try {
            val inFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val outFmt = SimpleDateFormat(if (full) "MMMM" else "MMM", Locale.ENGLISH)
            val parsed = inFmt.parse(isoDate.take(10))
            if (parsed != null) outFmt.format(parsed) else isoDate.take(7)
        } catch (_: Exception) {
            isoDate.take(7)
        }
    }

    /**
     * Reconciles all tenancies and reminders for a landlord at [nowMillis] in [timeZone].
     *
     * When [emitDueNotifications] is true (e.g., inside MonthlyReminderWorker), marks eligible
     * 11:00 AM / 5:00 PM slots as dispatched and returns [DispatchDirective] items to display.
     * When [emitDueNotifications] is false (e.g., immediate reconciliation after tenancy edit/move-out/reading/bill),
     * updates persistent states & cancellations and calculates [nextTriggerAtMillis] without firing out-of-band alerts.
     */
    fun evaluateAll(
        landlordId: String,
        tenancies: List<TenancyEntity>,
        units: List<UnitEntity>,
        tenants: List<TenantEntity>,
        readings: List<MeterReadingEntity>,
        bills: List<BillEntity>,
        existingReminders: List<TenancyReminderEntity>,
        nowMillis: Long,
        deviceId: String? = null,
        timeZone: TimeZone = DEFAULT_TIME_ZONE,
        emitDueNotifications: Boolean = true
    ): EvaluationResult {
        val todayIso = formatLocalIsoDate(nowMillis, timeZone)
        val activeSlot = currentDailySlot(nowMillis, timeZone)
        val unitsById = units.associateBy { it.unitId }
        val tenantsById = tenants.associateBy { it.tenantId }
        val tenanciesById = tenancies.associateBy { it.tenancyId }
        val existingById = existingReminders.associateBy { it.reminderId }

        val upserts = mutableMapOf<String, TenancyReminderEntity>()
        val dispatches = mutableListOf<DispatchDirective>()
        val cancelledPairs = mutableListOf<Pair<String, String>>()
        val candidateTriggerMillis = mutableListOf<Long>()

        val activeTenancyIds = tenancies
            .filter { it.landlordId == landlordId && it.tenancyStatus == "ACTIVE" }
            .map { it.tenancyId }
            .toSet()

        // 1. Cancel any active reminders belonging to moved-out or deleted tenancies
        existingReminders.forEach { rem ->
            val tenancy = tenanciesById[rem.tenancyId]
            val unit = unitsById[rem.unitId]
            val isStillActive = tenancy != null &&
                tenancy.tenancyStatus == "ACTIVE" &&
                rem.tenancyId in activeTenancyIds &&
                unit != null
            if (!isStillActive && rem.stage != STAGE_CANCELLED && rem.stage != STAGE_COMPLETED) {
                val cancelled = rem.copy(stage = STAGE_CANCELLED, updatedAt = nowMillis)
                upserts[cancelled.reminderId] = cancelled
                cancelledPairs.add(rem.tenancyId to rem.cycleKey)
            }
        }

        // 2. Evaluate each active tenancy independently
        for (tenancy in tenancies.filter { it.landlordId == landlordId && it.tenancyStatus == "ACTIVE" }) {
            val unit = unitsById[tenancy.unitId] ?: continue
            val tenant = tenantsById[tenancy.tenantId]
            if (!isValidIsoDate(tenancy.moveInDate)) continue

            val dueCycle = activeDueCycle(tenancy.moveInDate, todayIso)
            if (dueCycle == null) {
                // First anniversary hasn't arrived yet (or move-in date moved forward) -> cancel any stale pending reminders
                existingReminders
                    .filter { it.tenancyId == tenancy.tenancyId && it.stage != STAGE_CANCELLED && it.stage != STAGE_COMPLETED }
                    .forEach { stale ->
                        val cancelled = stale.copy(stage = STAGE_CANCELLED, updatedAt = nowMillis)
                        upserts[cancelled.reminderId] = cancelled
                        cancelledPairs.add(stale.tenancyId to stale.cycleKey)
                    }
                val firstDue = DateUtils.anniversaryDate(tenancy.moveInDate, 1)
                candidateTriggerMillis.add(epochMillisForLocalDateTime(firstDue, SLOT_MORNING_HOUR, 0, timeZone))
                continue
            }

            // Cancel any older/mismatched pending cycles for this tenancy (e.g., after move-in date edit or cycle rollover)
            val currentReminderId = reminderIdFor(tenancy.tenancyId, dueCycle.cycleKey)
            existingReminders
                .filter {
                    it.tenancyId == tenancy.tenancyId &&
                        it.reminderId != currentReminderId &&
                        it.stage != STAGE_CANCELLED &&
                        it.stage != STAGE_COMPLETED
                }
                .forEach { oldRem ->
                    val cancelled = oldRem.copy(stage = STAGE_CANCELLED, updatedAt = nowMillis)
                    upserts[cancelled.reminderId] = cancelled
                    cancelledPairs.add(oldRem.tenancyId to oldRem.cycleKey)
                }

            val existing = existingById[currentReminderId]

            // Check bill completion first (bill generated => whole cycle complete)
            val matchingBill = bills.firstOrNull { b ->
                b.tenancyId == tenancy.tenancyId &&
                    b.billingPeriodStart == dueCycle.billingPeriodStart &&
                    b.billingPeriodEnd == dueCycle.billingPeriodEnd
            }

            // Check reading completion for this cycle
            val matchingReading = if (matchingBill != null) {
                readings.firstOrNull { it.billId == matchingBill.billId }
            } else {
                findReadingForBillingCycle(
                    tenancy = tenancy,
                    yearMonth = dueCycle.billYearMonth,
                    readings = readings,
                    onlyUnbilled = true
                )
            }

            val billCompleted = matchingBill != null || (existing?.billCompleted == true && existing.dueDate == dueCycle.dueDate)
            val readingCompleted = billCompleted ||
                !unit.meterApplicable ||
                matchingReading != null ||
                (existing?.readingCompleted == true && existing.dueDate == dueCycle.dueDate)

            val newStage = when {
                billCompleted -> STAGE_COMPLETED
                readingCompleted -> STAGE_BILL_PENDING
                else -> STAGE_READING_PENDING
            }

            // Preserve daily notification tracking cleanly (reset if date rolled over or move-in dueDate shifted)
            val sameCycleDueDate = existing != null &&
                existing.dueDate == dueCycle.dueDate &&
                existing.billingPeriodStart == dueCycle.billingPeriodStart
            val prevSlotKey = if (sameCycleDueDate) existing?.lastNotifiedSlotKey else null
            val prevDate = if (sameCycleDueDate) existing?.lastNotifiedDate else null
            val prevCountToday = if (sameCycleDueDate && prevDate == todayIso) existing?.dailySentCount ?: 0 else 0
            val prevDeviceId = if (sameCycleDueDate) existing?.lastNotifiedDeviceId else null

            var updated = TenancyReminderEntity(
                reminderId = currentReminderId,
                landlordId = landlordId,
                tenancyId = tenancy.tenancyId,
                propertyId = tenancy.propertyId,
                unitId = tenancy.unitId,
                tenantId = tenancy.tenantId,
                cycleKey = dueCycle.cycleKey,
                billingPeriodStart = dueCycle.billingPeriodStart,
                billingPeriodEnd = dueCycle.billingPeriodEnd,
                dueDate = dueCycle.dueDate,
                stage = newStage,
                readingCompleted = readingCompleted,
                billCompleted = billCompleted,
                readingId = matchingReading?.readingId ?: if (sameCycleDueDate) existing?.readingId else null,
                billId = matchingBill?.billId ?: if (sameCycleDueDate) existing?.billId else null,
                lastNotifiedSlotKey = prevSlotKey,
                lastNotifiedDate = prevDate,
                dailySentCount = if (prevDate == todayIso) prevCountToday else 0,
                lastNotifiedDeviceId = prevDeviceId,
                createdAt = existing?.createdAt ?: nowMillis,
                updatedAt = existing?.updatedAt ?: nowMillis
            )

            if (newStage == STAGE_COMPLETED) {
                if (existing == null || existing.stage != STAGE_COMPLETED || !existing.billCompleted) {
                    updated = updated.copy(updatedAt = nowMillis)
                    upserts[updated.reminderId] = updated
                    cancelledPairs.add(tenancy.tenancyId to dueCycle.cycleKey)
                }
                // Schedule next month's anniversary at 11:00 AM
                candidateTriggerMillis.add(
                    epochMillisForLocalDateTime(dueCycle.nextDueDate, SLOT_MORNING_HOUR, 0, timeZone)
                )
                continue
            }

            // Stage is READING_PENDING or BILL_PENDING
            // If stage transitioned (e.g. READING_PENDING -> BILL_PENDING), cancel old tray notification if needed
            val stageChanged = existing != null && existing.stage != newStage
            if (stageChanged && newStage == STAGE_BILL_PENDING) {
                cancelledPairs.add(tenancy.tenancyId to dueCycle.cycleKey)
            }

            val shouldFireNow = emitDueNotifications &&
                activeSlot != null &&
                todayIso >= dueCycle.dueDate &&
                prevCountToday < MAX_REMINDERS_PER_DAY &&
                prevSlotKey != "${todayIso}_${activeSlot.suffix}"

            if (shouldFireNow && activeSlot != null) {
                val slotKey = "${todayIso}_${activeSlot.suffix}"
                val newDailyCount = (prevCountToday + 1).coerceAtMost(MAX_REMINDERS_PER_DAY)
                updated = updated.copy(
                    lastNotifiedSlotKey = slotKey,
                    lastNotifiedDate = todayIso,
                    dailySentCount = newDailyCount,
                    lastNotifiedDeviceId = deviceId ?: prevDeviceId,
                    updatedAt = nowMillis
                )
                upserts[updated.reminderId] = updated

                val (title, message) = if (newStage == STAGE_READING_PENDING) {
                    formatReadingReminderCopy(unit.unitName, dueCycle)
                } else {
                    formatBillReminderCopy(unit.unitName, dueCycle, unit.meterApplicable)
                }
                dispatches.add(
                    DispatchDirective(
                        reminder = updated,
                        stage = newStage,
                        title = title,
                        message = message,
                        unitName = unit.unitName,
                        tenantName = tenant?.fullName ?: "Tenant",
                        propertyId = tenancy.propertyId,
                        unitId = tenancy.unitId,
                        tenancyId = tenancy.tenancyId,
                        billYearMonth = dueCycle.billYearMonth,
                        slotKey = slotKey
                    )
                )
            } else if (existing == null || hasMeaningfulChange(existing, updated)) {
                updated = updated.copy(updatedAt = nowMillis)
                upserts[updated.reminderId] = updated
            }

            // Compute next trigger slot for this incomplete tenancy
            val nextSlotEpoch = computeNextIncompleteSlotMillis(
                todayIso = todayIso,
                nowMillis = nowMillis,
                lastNotifiedSlotKey = updated.lastNotifiedSlotKey,
                dailySentCountToday = if (updated.lastNotifiedDate == todayIso) updated.dailySentCount else 0,
                timeZone = timeZone
            )
            candidateTriggerMillis.add(nextSlotEpoch)
        }

        val nextTrigger = candidateTriggerMillis.minOrNull()?.let { maxOf(nowMillis, it) }
        return EvaluationResult(
            upserts = upserts.values.toList(),
            dispatches = dispatches,
            cancelledTenancyCycles = cancelledPairs.distinct(),
            nextTriggerAtMillis = nextTrigger
        )
    }

    private fun computeNextIncompleteSlotMillis(
        todayIso: String,
        nowMillis: Long,
        lastNotifiedSlotKey: String?,
        dailySentCountToday: Int,
        timeZone: TimeZone
    ): Long {
        val morningToday = epochMillisForLocalDateTime(todayIso, SLOT_MORNING_HOUR, 0, timeZone)
        val eveningToday = epochMillisForLocalDateTime(todayIso, SLOT_EVENING_HOUR, 0, timeZone)
        val tomorrowIso = DateUtils.addDays(todayIso, 1)
        val morningTomorrow = epochMillisForLocalDateTime(tomorrowIso, SLOT_MORNING_HOUR, 0, timeZone)

        if (dailySentCountToday >= MAX_REMINDERS_PER_DAY) {
            return morningTomorrow
        }
        return when {
            nowMillis < morningToday -> morningToday
            nowMillis < eveningToday -> {
                if (lastNotifiedSlotKey != "${todayIso}_${DailySlot.MORNING_11AM.suffix}") {
                    nowMillis
                } else {
                    eveningToday
                }
            }
            else -> {
                if (lastNotifiedSlotKey != "${todayIso}_${DailySlot.EVENING_5PM.suffix}") {
                    nowMillis
                } else {
                    morningTomorrow
                }
            }
        }
    }

    private fun hasMeaningfulChange(old: TenancyReminderEntity, new: TenancyReminderEntity): Boolean {
        return old.propertyId != new.propertyId ||
            old.unitId != new.unitId ||
            old.tenantId != new.tenantId ||
            old.billingPeriodStart != new.billingPeriodStart ||
            old.billingPeriodEnd != new.billingPeriodEnd ||
            old.dueDate != new.dueDate ||
            old.stage != new.stage ||
            old.readingCompleted != new.readingCompleted ||
            old.billCompleted != new.billCompleted ||
            old.readingId != new.readingId ||
            old.billId != new.billId ||
            old.lastNotifiedSlotKey != new.lastNotifiedSlotKey ||
            old.lastNotifiedDate != new.lastNotifiedDate ||
            old.dailySentCount != new.dailySentCount
    }

    private fun isValidIsoDate(value: String): Boolean {
        if (!Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(value.take(10))) return false
        return try {
            SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }.parse(value.take(10)) != null
        } catch (_: Exception) {
            false
        }
    }
}
