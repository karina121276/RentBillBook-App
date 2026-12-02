package com.thecorporatedeveloper.rentbillbook.core.common

import android.Manifest
import android.app.Notification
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
    val action: String, // ACTION_RECORD_READING, ACTION_GENERATE_BILL, ACTION_PAYMENT_DETAILS, ACTION_BILL_DETAILS
    val propertyId: String? = null,
    val unitId: String? = null,
    val tenancyId: String? = null,
    val yearMonth: String? = null,
    val paymentId: String? = null,
    val billId: String? = null,
    val notificationId: String? = null
)

object NotificationHelper {
    const val CHANNEL_PAYMENTS = "rentbillbook_payments"
    const val CHANNEL_MONTHLY_REMINDERS = "rentbillbook_monthly_reminders"

    const val EXTRA_REMINDER_ACTION = "rbb_reminder_action"
    const val EXTRA_PROPERTY_ID = "rbb_property_id"
    const val EXTRA_UNIT_ID = "rbb_unit_id"
    const val EXTRA_TENANCY_ID = "rbb_tenancy_id"
    const val EXTRA_YEAR_MONTH = "rbb_year_month"
    const val EXTRA_PAYMENT_ID = "rbb_payment_id"
    const val EXTRA_BILL_ID = "rbb_bill_id"
    const val EXTRA_NOTIFICATION_ID = "rbb_notification_id"

    const val ACTION_RECORD_READING = "RECORD_READING"
    const val ACTION_GENERATE_BILL = "GENERATE_BILL"
    const val ACTION_PAYMENT_DETAILS = "PAYMENT_DETAILS"
    const val ACTION_BILL_DETAILS = "BILL_DETAILS"

    private const val PREFS_NAME = "rentbillbook_notification_schedule_prefs"
    private const val KEY_PENDING_PAY_DATE_PREFIX = "pending_pay_sent_date_"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            val paymentsChannel = NotificationChannel(
                CHANNEL_PAYMENTS,
                "Payment Received",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Instant confirmations when tenant payments are recorded."
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            }
            val reminderChannel = NotificationChannel(
                CHANNEL_MONTHLY_REMINDERS,
                "Reading, Bill & Payment Reminders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Scheduled reminders to record electricity readings, generate bills, and follow up on pending payments."
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            }
            manager.createNotificationChannel(paymentsChannel)
            manager.createNotificationChannel(reminderChannel)
        }
    }

    fun reminderNotificationId(tenancyId: String, cycleKey: String): Int {
        val raw = "${tenancyId}_${cycleKey}".hashCode()
        return 200_000 + (raw and 0x7FFFFFFF) % 300_000
    }

    fun paymentNotificationId(paymentId: String): Int {
        val raw = "pay_$paymentId".hashCode()
        return 500_000 + (raw and 0x7FFFFFFF) % 200_000
    }

    fun pendingPaymentNotificationId(billId: String): Int {
        val raw = "due_$billId".hashCode()
        return 700_000 + (raw and 0x7FFFFFFF) % 200_000
    }

    fun buildReminderIntent(
        context: Context,
        action: String,
        propertyId: String,
        unitId: String,
        tenancyId: String,
        yearMonth: String,
        notificationId: String? = null
    ): Intent {
        return Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
            putExtra(EXTRA_REMINDER_ACTION, action)
            putExtra(EXTRA_PROPERTY_ID, propertyId)
            putExtra(EXTRA_UNIT_ID, unitId)
            putExtra(EXTRA_TENANCY_ID, tenancyId)
            putExtra(EXTRA_YEAR_MONTH, yearMonth)
            if (!notificationId.isNullOrBlank()) putExtra(EXTRA_NOTIFICATION_ID, notificationId)
        }
    }

    fun buildPaymentDetailsIntent(
        context: Context,
        paymentId: String,
        notificationId: String? = null
    ): Intent {
        return Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
            putExtra(EXTRA_REMINDER_ACTION, ACTION_PAYMENT_DETAILS)
            putExtra(EXTRA_PAYMENT_ID, paymentId)
            if (!notificationId.isNullOrBlank()) putExtra(EXTRA_NOTIFICATION_ID, notificationId)
        }
    }

    fun buildBillDetailsIntent(
        context: Context,
        billId: String,
        notificationId: String? = null
    ): Intent {
        return Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
            putExtra(EXTRA_REMINDER_ACTION, ACTION_BILL_DETAILS)
            putExtra(EXTRA_BILL_ID, billId)
            if (!notificationId.isNullOrBlank()) putExtra(EXTRA_NOTIFICATION_ID, notificationId)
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
            yearMonth = intent.getStringExtra(EXTRA_YEAR_MONTH)?.takeIf { it.isNotBlank() },
            paymentId = intent.getStringExtra(EXTRA_PAYMENT_ID)?.takeIf { it.isNotBlank() },
            billId = intent.getStringExtra(EXTRA_BILL_ID)?.takeIf { it.isNotBlank() },
            notificationId = intent.getStringExtra(EXTRA_NOTIFICATION_ID)?.takeIf { it.isNotBlank() }
        )
    }

    fun clearReminderExtras(intent: Intent?) {
        intent?.removeExtra(EXTRA_REMINDER_ACTION)
        intent?.removeExtra(EXTRA_PROPERTY_ID)
        intent?.removeExtra(EXTRA_UNIT_ID)
        intent?.removeExtra(EXTRA_TENANCY_ID)
        intent?.removeExtra(EXTRA_YEAR_MONTH)
        intent?.removeExtra(EXTRA_PAYMENT_ID)
        intent?.removeExtra(EXTRA_BILL_ID)
        intent?.removeExtra(EXTRA_NOTIFICATION_ID)
    }

    private fun loadBrandLargeIcon(context: Context): Bitmap? {
        return runCatching {
            BitmapFactory.decodeResource(context.resources, R.drawable.ic_rentbillbook_brand)
        }.getOrNull()
    }

    /**
     * Generic privacy-safe lock-screen notification that hides tenant names and financial balances
     * when the Android device is locked.
     */
    private fun buildPublicLockScreenNotification(
        context: Context,
        channelId: String,
        genericBody: String
    ): Notification {
        return NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification_rentbillbook)
            .setContentTitle("RentBillBook")
            .setContentText(genericBody)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()
    }

    fun showPaymentReceivedNotification(
        context: Context,
        title: String,
        message: String,
        paymentId: String,
        notificationId: String? = NotificationContract.paymentNotificationId(paymentId)
    ): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureChannel(context)
        val notifId = paymentNotificationId(paymentId)
        val tapIntent = buildPaymentDetailsIntent(context, paymentId, notificationId)
        val pendingIntent = PendingIntent.getActivity(
            context,
            notifId,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_PAYMENTS)
            .setSmallIcon(R.drawable.ic_notification_rentbillbook)
            .apply { loadBrandLargeIcon(context)?.let { setLargeIcon(it) } }
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(
                buildPublicLockScreenNotification(
                    context,
                    CHANNEL_PAYMENTS,
                    "A tenant payment update is available in RentBillBook."
                )
            )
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
        billYearMonth: String,
        notificationId: String? = null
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
            yearMonth = billYearMonth,
            notificationId = notificationId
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
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(
                buildPublicLockScreenNotification(
                    context,
                    CHANNEL_MONTHLY_REMINDERS,
                    "You have a rental reminder waiting in RentBillBook."
                )
            )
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

    fun showPendingPaymentNotification(
        context: Context,
        title: String,
        message: String,
        billId: String,
        notificationId: String? = NotificationContract.pendingPaymentNotificationId(billId)
    ): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureChannel(context)
        val notifId = pendingPaymentNotificationId(billId)
        val tapIntent = buildBillDetailsIntent(context, billId, notificationId)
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
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(
                buildPublicLockScreenNotification(
                    context,
                    CHANNEL_MONTHLY_REMINDERS,
                    "You have a pending payment follow-up reminder."
                )
            )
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

    fun cancelPaymentNotification(context: Context, paymentId: String) {
        try {
            NotificationManagerCompat.from(context).cancel(paymentNotificationId(paymentId))
        } catch (_: Exception) {
            // Safe no-op
        }
    }

    fun cancelPendingPaymentNotification(context: Context, billId: String) {
        try {
            NotificationManagerCompat.from(context).cancel(pendingPaymentNotificationId(billId))
        } catch (_: Exception) {
            // Safe no-op
        }
    }

    /**
     * Conservative daily duplicate-prevention guard for Pending Payment Android tray alerts:
     * sends at most 1 tray notification per unpaid bill per local calendar day.
     */
    fun shouldSendPendingPaymentTrayAlert(context: Context, billId: String, todayIso: String): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val lastSentDate = prefs.getString("$KEY_PENDING_PAY_DATE_PREFIX$billId", null)
        return lastSentDate != todayIso
    }

    fun markPendingPaymentTrayAlertSent(context: Context, billId: String, todayIso: String) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString("$KEY_PENDING_PAY_DATE_PREFIX$billId", todayIso).apply()
    }

    fun clearPendingPaymentTrayAlert(context: Context, billId: String) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().remove("$KEY_PENDING_PAY_DATE_PREFIX$billId").apply()
    }

    fun hasNotificationPermission(context: Context): Boolean {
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
