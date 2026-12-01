package com.thecorporatedeveloper.rentbillbook.core.common

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.thecorporatedeveloper.rentbillbook.MainActivity
import com.thecorporatedeveloper.rentbillbook.R

data class ReminderNavTarget(
    val action: String, // ACTION_RECORD_READING or ACTION_GENERATE_BILL
    val propertyId: String?,
    val unitId: String?,
    val tenancyId: String?,
    val yearMonth: String?
)

object NotificationHelper {
    private const val CHANNEL_ID = "rentbillbook_activity"
    const val CHANNEL_MONTHLY_REMINDERS = "rentbillbook_monthly_reminders"

    const val EXTRA_REMINDER_ACTION = "rbb_reminder_action"
    const val EXTRA_PROPERTY_ID = "rbb_property_id"
    const val EXTRA_UNIT_ID = "rbb_unit_id"
    const val EXTRA_TENANCY_ID = "rbb_tenancy_id"
    const val EXTRA_YEAR_MONTH = "rbb_year_month"

    const val ACTION_RECORD_READING = "RECORD_READING"
    const val ACTION_GENERATE_BILL = "GENERATE_BILL"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            val activityChannel = NotificationChannel(
                CHANNEL_ID,
                "RentBillBook Activity & Sync",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Payments received, bills generated, readings, deposits, and sync status."
            }
            val reminderChannel = NotificationChannel(
                CHANNEL_MONTHLY_REMINDERS,
                "Monthly Reading & Bill Reminders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Automatic monthly reminders to record electricity readings and generate bills."
            }
            manager.createNotificationChannel(activityChannel)
            manager.createNotificationChannel(reminderChannel)
        }
    }

    fun reminderNotificationId(tenancyId: String, cycleKey: String): Int {
        val raw = "${tenancyId}_${cycleKey}".hashCode()
        // Keep strictly positive and separated from generic activity IDs
        return 200_000 + (raw and 0x7FFFFFFF) % 700_000
    }

    fun buildReminderIntent(
        context: Context,
        action: String,
        propertyId: String,
        unitId: String,
        tenancyId: String,
        yearMonth: String
    ): Intent {
        return Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
            putExtra(EXTRA_REMINDER_ACTION, action)
            putExtra(EXTRA_PROPERTY_ID, propertyId)
            putExtra(EXTRA_UNIT_ID, unitId)
            putExtra(EXTRA_TENANCY_ID, tenancyId)
            putExtra(EXTRA_YEAR_MONTH, yearMonth)
        }
    }

    fun extractReminderTarget(intent: Intent?): ReminderNavTarget? {
        if (intent == null) return null
        val action = intent.getStringExtra(EXTRA_REMINDER_ACTION)?.takeIf { it.isNotBlank() } ?: return null
        return ReminderNavTarget(
            action = action,
            propertyId = intent.getStringExtra(EXTRA_PROPERTY_ID)?.takeIf { it.isNotBlank() },
            unitId = intent.getStringExtra(EXTRA_UNIT_ID)?.takeIf { it.isNotBlank() },
            tenancyId = intent.getStringExtra(EXTRA_TENANCY_ID)?.takeIf { it.isNotBlank() },
            yearMonth = intent.getStringExtra(EXTRA_YEAR_MONTH)?.takeIf { it.isNotBlank() }
        )
    }

    fun clearReminderExtras(intent: Intent?) {
        intent?.removeExtra(EXTRA_REMINDER_ACTION)
        intent?.removeExtra(EXTRA_PROPERTY_ID)
        intent?.removeExtra(EXTRA_UNIT_ID)
        intent?.removeExtra(EXTRA_TENANCY_ID)
        intent?.removeExtra(EXTRA_YEAR_MONTH)
    }

    private fun loadBrandLargeIcon(context: Context): Bitmap? {
        return runCatching {
            BitmapFactory.decodeResource(context.resources, R.drawable.ic_rentbillbook_brand)
        }.getOrNull()
    }

    fun showLocalNotification(
        context: Context,
        title: String,
        message: String,
        id: Int = (System.currentTimeMillis() % 100000).toInt()
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannel(context)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_rentbillbook)
            .apply { loadBrandLargeIcon(context)?.let { setLargeIcon(it) } }
            .setContentTitle(title)
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (_: SecurityException) {
            // Permission revoked at runtime
        }
    }

    /**
     * Displays a monthly reading or bill-generation reminder notification with a direct PendingIntent
     * to open the pre-populated RecordReadingScreen or GenerateIndividualBillScreen.
     */
    fun showReminderNotification(
        context: Context,
        title: String,
        message: String,
        action: String,
        propertyId: String,
        unitId: String,
        tenancyId: String,
        cycleKey: String,
        billYearMonth: String
    ): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureChannel(context)
        val notifId = reminderNotificationId(tenancyId, cycleKey)
        val tapIntent = buildReminderIntent(
            context = context,
            action = action,
            propertyId = propertyId,
            unitId = unitId,
            tenancyId = tenancyId,
            yearMonth = billYearMonth
        )
        val pendingIntent = PendingIntent.getActivity(
            context,
            notifId,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_MONTHLY_REMINDERS)
            .setSmallIcon(R.drawable.ic_notification_rentbillbook)
            .apply { loadBrandLargeIcon(context)?.let { setLargeIcon(it) } }
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()
        return try {
            NotificationManagerCompat.from(context).notify(notifId, notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun cancelReminderNotification(context: Context, tenancyId: String, cycleKey: String) {
        try {
            val notifId = reminderNotificationId(tenancyId, cycleKey)
            NotificationManagerCompat.from(context).cancel(notifId)
        } catch (_: Exception) {
            // Safe no-op in unit test contexts
        }
    }

    private fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }
}
