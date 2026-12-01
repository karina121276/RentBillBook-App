package com.thecorporatedeveloper.rentbillbook.core.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.thecorporatedeveloper.rentbillbook.RentBillBookApp
import com.thecorporatedeveloper.rentbillbook.widget.RentBillBookQuickActionsWidgetProvider
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

/**
 * WorkManager-based offline-capable scheduler for RentBillBook's monthly electricity reading
 * and bill-generation reminders (11:00 AM and 5:00 PM local time).
 *
 * Uses NO network constraint so local reminders reliably fire offline, across app restarts,
 * app updates, timezone/clock changes, and device reboots.
 */
object MonthlyReminderScheduler {
    const val KEY_LANDLORD_ID = "landlord_id"
    const val KEY_EMIT_NOTIFICATIONS = "emit_notifications"

    private const val PREFS_NAME = "rentbillbook_reminder_prefs"
    private const val PREF_ACTIVE_LANDLORD_ID = "active_landlord_id"

    fun uniqueSlotWorkName(landlordId: String): String = "rentbillbook_reminder_slot_$landlordId"
    fun uniquePeriodicWorkName(landlordId: String): String = "rentbillbook_reminder_periodic_$landlordId"

    fun saveActiveLandlordId(context: Context, landlordId: String?) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (landlordId.isNullOrBlank()) {
            prefs.edit().remove(PREF_ACTIVE_LANDLORD_ID).apply()
        } else {
            prefs.edit().putString(PREF_ACTIVE_LANDLORD_ID, landlordId).apply()
        }
    }

    fun getActiveLandlordId(context: Context): String? {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(PREF_ACTIVE_LANDLORD_ID, null)?.takeIf { it.isNotBlank() }
    }

    @androidx.annotation.VisibleForTesting
    internal var testWorkEnqueueHook: ((action: String, landlordId: String, triggerAtMillis: Long?) -> Unit)? = null

    /**
     * Schedules the next exact WorkManager slot trigger (11:00 AM or 5:00 PM) plus a safety periodic
     * reconciliation worker every 6 hours (both offline-capable with zero network constraints).
     */
    fun scheduleNextSlot(
        context: Context,
        landlordId: String,
        nextTriggerAtMillis: Long?,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        saveActiveLandlordId(context, landlordId)
        testWorkEnqueueHook?.let { hook ->
            hook("SCHEDULE_NEXT_SLOT", landlordId, nextTriggerAtMillis)
            return
        }
        try {
            val wm = WorkManager.getInstance(context.applicationContext)
            if (nextTriggerAtMillis == null) {
                wm.cancelUniqueWork(uniqueSlotWorkName(landlordId))
                wm.cancelUniqueWork(uniquePeriodicWorkName(landlordId))
                return
            }

            val delayMs = maxOf(0L, nextTriggerAtMillis - nowMillis)
            val input = Data.Builder()
                .putString(KEY_LANDLORD_ID, landlordId)
                .putBoolean(KEY_EMIT_NOTIFICATIONS, true)
                .build()

            val oneTime = OneTimeWorkRequestBuilder<MonthlyReminderWorker>()
                .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                .setInputData(input)
                .addTag("rentbillbook_reminders")
                .build()

            wm.enqueueUniqueWork(
                uniqueSlotWorkName(landlordId),
                ExistingWorkPolicy.REPLACE,
                oneTime
            )

            // Safety periodic sweep so reminders always recover if OEM Doze delays a one-time job
            val periodic = PeriodicWorkRequestBuilder<MonthlyReminderWorker>(6, TimeUnit.HOURS)
                .setInputData(input)
                .addTag("rentbillbook_reminders_periodic")
                .build()

            wm.enqueueUniquePeriodicWork(
                uniquePeriodicWorkName(landlordId),
                ExistingPeriodicWorkPolicy.KEEP,
                periodic
            )
        } catch (_: Exception) {
            // Safe no-op in JVM unit test contexts where WorkManager isn't initialized
        }
    }

    /**
     * Enqueues an immediate background reconciliation & notification check (e.g., after reboot,
     * app update, timezone change, or data restore).
     */
    fun enqueueImmediateCheck(context: Context, landlordId: String, emitNotifications: Boolean = true) {
        saveActiveLandlordId(context, landlordId)
        testWorkEnqueueHook?.let { hook ->
            hook("ENQUEUE_IMMEDIATE", landlordId, null)
            return
        }
        try {
            val wm = WorkManager.getInstance(context.applicationContext)
            val input = Data.Builder()
                .putString(KEY_LANDLORD_ID, landlordId)
                .putBoolean(KEY_EMIT_NOTIFICATIONS, emitNotifications)
                .build()
            val req = OneTimeWorkRequestBuilder<MonthlyReminderWorker>()
                .setInputData(input)
                .addTag("rentbillbook_reminders")
                .build()
            wm.enqueueUniqueWork(
                uniqueSlotWorkName(landlordId),
                ExistingWorkPolicy.REPLACE,
                req
            )
        } catch (_: Exception) {
            // Safe no-op in JVM unit test contexts
        }
    }

    fun cancelAllForLandlord(context: Context, landlordId: String) {
        testWorkEnqueueHook?.let { hook ->
            hook("CANCEL_ALL", landlordId, null)
            return
        }
        try {
            val wm = WorkManager.getInstance(context.applicationContext)
            wm.cancelUniqueWork(uniqueSlotWorkName(landlordId))
            wm.cancelUniqueWork(uniquePeriodicWorkName(landlordId))
        } catch (_: Exception) {
            // Safe no-op in JVM unit test contexts
        }
    }
}

class MonthlyReminderWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val landlordId = inputData.getString(MonthlyReminderScheduler.KEY_LANDLORD_ID)
            ?: MonthlyReminderScheduler.getActiveLandlordId(applicationContext)
            ?: return Result.success()
        val emitNotifications = inputData.getBoolean(MonthlyReminderScheduler.KEY_EMIT_NOTIFICATIONS, true)
        val app = applicationContext as? RentBillBookApp ?: return Result.success()

        return try {
            app.container.repository.reconcileAndProcessReminders(
                landlordId = landlordId,
                emitDueNotifications = emitNotifications
            )
            Result.success()
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            Result.retry()
        }
    }
}

/**
 * Restores and reconciles monthly reminder WorkManager schedules after device reboot,
 * app update, clock adjustment, or timezone change — completely offline.
 */
class ReminderBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action !in SUPPORTED_ACTIONS) return
        RentBillBookQuickActionsWidgetProvider.refreshAllWidgets(context)
        val landlordId = MonthlyReminderScheduler.getActiveLandlordId(context) ?: return
        MonthlyReminderScheduler.enqueueImmediateCheck(context, landlordId, emitNotifications = true)
    }

    companion object {
        val SUPPORTED_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_TIME_CHANGED
        )
    }
}
