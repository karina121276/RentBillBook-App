package com.thecorporatedeveloper.rentbillbook.core.firebase

import android.util.Log
import com.thecorporatedeveloper.rentbillbook.core.common.NotificationHelper
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

/**
 * Firebase Cloud Messaging service for landlord notifications (sync alerts, payment/bill notices).
 * Respects Android 13+ POST_NOTIFICATIONS runtime permission via NotificationHelper.
 */
class RentBillBookMessagingService : FirebaseMessagingService() {

    @Suppress("OVERRIDE_DEPRECATION")
    override fun onNewToken(token: String) {
        Log.d(TAG, "FCM registration token refreshed (length=${token.length})")
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val title = message.notification?.title ?: message.data["title"] ?: "RentBillBook"
        val body = message.notification?.body ?: message.data["message"] ?: return
        NotificationHelper.showLocalNotification(applicationContext, title, body)
    }

    companion object {
        private const val TAG = "RentBillBookFCM"
    }
}
