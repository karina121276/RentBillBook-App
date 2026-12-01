package com.thecorporatedeveloper.rentbillbook

import android.app.Application
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.thecorporatedeveloper.rentbillbook.ads.InMobiManager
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
        InMobiManager.initialize(this)
        NotificationHelper.ensureChannel(this)
        RentBillBookQuickActionsWidgetProvider.refreshAllWidgets(this)
        // Automatically resume pending cloud sync & attachment uploads after app restart
        val currentUid = runCatching { Firebase.auth.currentUser?.uid }.getOrNull()
        if (!currentUid.isNullOrBlank()) {
            SyncWorker.enqueueNow(this, currentUid)
            SyncWorker.schedulePeriodic(this, currentUid)
        }
    }
}
