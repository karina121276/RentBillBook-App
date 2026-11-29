package com.thecorporatedeveloper.rentbillbook.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.widget.RemoteViews
import androidx.annotation.LayoutRes
import com.thecorporatedeveloper.rentbillbook.R

/**
 * Home-screen AppWidgetProvider for RentBillBook Quick Actions.
 * Exposes zero private tenant or financial details and routes all actions
 * through MainActivity so Auth & PIN Lock gates are always enforced.
 */
class RentBillBookQuickActionsWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val appContext = context.applicationContext
        appWidgetIds.forEach { widgetId ->
            val options = runCatching { appWidgetManager.getAppWidgetOptions(widgetId) }.getOrNull()
            val views = buildWidgetRemoteViews(appContext, options)
            appWidgetManager.updateAppWidget(widgetId, views)
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        val appContext = context.applicationContext
        val views = buildWidgetRemoteViews(appContext, newOptions)
        appWidgetManager.updateAppWidget(appWidgetId, views)
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        refreshAllWidgets(context)
    }

    override fun onRestored(context: Context, oldWidgetIds: IntArray?, newWidgetIds: IntArray?) {
        super.onRestored(context, oldWidgetIds, newWidgetIds)
        refreshAllWidgets(context)
    }

    companion object {
        private const val COMPACT_MAX_HEIGHT_DP = 210
        private const val COMPACT_MAX_WIDTH_DP = 235

        fun refreshAllWidgets(context: Context) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext) ?: return
            val component = ComponentName(appContext, RentBillBookQuickActionsWidgetProvider::class.java)
            val ids = runCatching { manager.getAppWidgetIds(component) }.getOrNull() ?: return
            if (ids.isEmpty()) return
            ids.forEach { widgetId ->
                val options = runCatching { manager.getAppWidgetOptions(widgetId) }.getOrNull()
                val views = buildWidgetRemoteViews(appContext, options)
                manager.updateAppWidget(widgetId, views)
            }
        }

        fun shouldUseCompactLayout(options: Bundle?): Boolean {
            if (options == null) return false
            val minWidth = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
            val minHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
            return (minHeight in 1 until COMPACT_MAX_HEIGHT_DP) ||
                (minWidth in 1 until COMPACT_MAX_WIDTH_DP)
        }

        fun buildWidgetRemoteViews(context: Context, options: Bundle? = null): RemoteViews {
            val appContext = context.applicationContext
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val compact = buildSingleLayoutRemoteViews(appContext, R.layout.widget_quick_actions_compact)
                val regular = buildSingleLayoutRemoteViews(appContext, R.layout.widget_quick_actions)
                RemoteViews(
                    mapOf(
                        SizeF(180f, 140f) to compact,
                        SizeF(250f, 215f) to regular
                    )
                )
            } else {
                val layoutRes = if (shouldUseCompactLayout(options)) {
                    R.layout.widget_quick_actions_compact
                } else {
                    R.layout.widget_quick_actions
                }
                buildSingleLayoutRemoteViews(appContext, layoutRes)
            }
        }

        fun buildSingleLayoutRemoteViews(
            context: Context,
            @LayoutRes layoutRes: Int
        ): RemoteViews {
            val views = RemoteViews(context.packageName, layoutRes)
            bindAction(context, views, R.id.widget_btn_open_app, WidgetQuickAction.OPEN_APP)
            bindAction(context, views, R.id.widget_btn_settings, WidgetQuickAction.SETTINGS)
            bindAction(context, views, R.id.widget_btn_add_property, WidgetQuickAction.ADD_PROPERTY)
            bindAction(context, views, R.id.widget_btn_add_unit, WidgetQuickAction.ADD_UNIT)
            bindAction(context, views, R.id.widget_btn_add_tenant, WidgetQuickAction.ADD_TENANT)
            bindAction(context, views, R.id.widget_btn_generate_bill, WidgetQuickAction.GENERATE_BILL)
            bindAction(context, views, R.id.widget_btn_record_reading, WidgetQuickAction.RECORD_READING)
            bindAction(context, views, R.id.widget_btn_record_payment, WidgetQuickAction.RECORD_PAYMENT)
            return views
        }

        private fun bindAction(
            context: Context,
            views: RemoteViews,
            viewId: Int,
            action: WidgetQuickAction
        ) {
            views.setOnClickPendingIntent(
                viewId,
                RentBillBookWidgetIntents.buildPendingIntent(context, action)
            )
        }
    }
}
