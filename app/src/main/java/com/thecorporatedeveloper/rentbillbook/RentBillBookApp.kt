package com.thecorporatedeveloper.rentbillbook

import android.app.Application
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.thecorporatedeveloper.rentbillbook.core.common.NotificationHelper
import com.thecorporatedeveloper.rentbillbook.core.sync.SyncWorker
import com.thecorporatedeveloper.rentbillbook.di.AppContainer
import com.thecorporatedeveloper.rentbillbook.widget.RentBillBookQuickActionsWidgetProvider

class RentBillBookApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        NotificationHelper.ensureChannel(this)
        RentBillBookQuickActionsWidgetProvider.refreshAllWidgets(this)
        // Automatically resume pending Firestore cloud sync after app restart only when Auto Sync is enabled
        val currentUid = runCatching { Firebase.auth.currentUser?.uid }.getOrNull()
        if (!currentUid.isNullOrBlank()) {
            val autoSync = runCatching {
                kotlinx.coroutines.runBlocking { container.pinSecurityManager.isAutoSyncEnabled() }
            }.getOrDefault(true)
            if (autoSync) {
                SyncWorker.enqueueNow(this, currentUid)
                SyncWorker.schedulePeriodic(this, currentUid)
            } else {
                SyncWorker.cancelAllScheduledSync(this)
            }
        }
    }
}
