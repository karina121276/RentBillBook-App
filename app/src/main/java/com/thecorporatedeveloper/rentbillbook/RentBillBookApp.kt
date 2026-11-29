package com.thecorporatedeveloper.rentbillbook

import android.app.Application
import com.thecorporatedeveloper.rentbillbook.core.common.NotificationHelper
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
    }
}
