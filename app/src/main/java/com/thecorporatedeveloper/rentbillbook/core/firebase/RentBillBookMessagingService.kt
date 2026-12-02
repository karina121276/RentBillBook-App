package com.thecorporatedeveloper.rentbillbook.core.firebase

import android.util.Log
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.thecorporatedeveloper.rentbillbook.core.common.NotificationHelper
import com.thecorporatedeveloper.rentbillbook.core.common.NotificationTypes

/**
 * Firebase Cloud Messaging service strictly restricted to RentBillBook's four allowed
 * notification types (Payment Received, Reading Reminder, Bill Reminder, Pending Payment Reminder).
 * Respects Android 13+ POST_NOTIFICATIONS runtime permission via NotificationHelper.
 */
class RentBillBookMessagingService : FirebaseMessagingService() {

    @Suppress("OVERRIDE_DEPRECATION")
    override fun onNewToken(token: String) {
        Log.d(TAG, "FCM registration token refreshed (length=${token.length})")
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val type = message.data["notificationType"] ?: return
        if (!NotificationTypes.isAllowed(type)) return

        val title = message.notification?.title ?: message.data["title"] ?: "RentBillBook"
        val body = message.notification?.body ?: message.data["message"] ?: return
        val relatedId = message.data["relatedEntityId"]

        when (type) {
            NotificationTypes.PAYMENT_RECEIVED -> {
                val paymentId = message.data["paymentId"] ?: relatedId ?: return
                NotificationHelper.showPaymentReceivedNotification(
                    context = applicationContext,
                    title = title,
                    message = body,
                    paymentId = paymentId
                )
            }
            NotificationTypes.PENDING_PAYMENT_REMINDER -> {
                val billId = message.data["billId"] ?: relatedId ?: return
                NotificationHelper.showPendingPaymentNotification(
                    context = applicationContext,
                    title = title,
                    message = body,
                    billId = billId
                )
            }
            NotificationTypes.READING_REMINDER, NotificationTypes.BILL_REMINDER -> {
                val propertyId = message.data["propertyId"] ?: ""
                val unitId = message.data["unitId"] ?: ""
                val tenancyId = message.data["tenancyId"] ?: relatedId ?: ""
                val yearMonth = message.data["billingPeriod"] ?: ""
                val cycleKey = message.data["cycleKey"] ?: yearMonth
                val action = if (type == NotificationTypes.READING_REMINDER) {
                    NotificationHelper.ACTION_RECORD_READING
                } else {
                    NotificationHelper.ACTION_GENERATE_BILL
                }
                NotificationHelper.showReminderNotification(
                    context = applicationContext,
                    title = title,
                    message = body,
                    action = action,
                    propertyId = propertyId,
                    unitId = unitId,
                    tenancyId = tenancyId,
                    cycleKey = cycleKey,
                    billYearMonth = yearMonth
                )
            }
        }
    }

    companion object {
        private const val TAG = "RentBillBookFCM"
    }
}
