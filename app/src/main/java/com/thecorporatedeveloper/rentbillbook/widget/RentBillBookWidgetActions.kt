package com.thecorporatedeveloper.rentbillbook.widget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.thecorporatedeveloper.rentbillbook.MainActivity

enum class WidgetQuickAction(
    val intentAction: String,
    val requestCode: Int
) {
    OPEN_APP(
        intentAction = "com.thecorporatedeveloper.rentbillbook.widget.ACTION_OPEN_APP",
        requestCode = 4101
    ),
    SETTINGS(
        intentAction = "com.thecorporatedeveloper.rentbillbook.widget.ACTION_SETTINGS",
        requestCode = 4102
    ),
    ADD_PROPERTY(
        intentAction = "com.thecorporatedeveloper.rentbillbook.widget.ACTION_ADD_PROPERTY",
        requestCode = 4103
    ),
    ADD_UNIT(
        intentAction = "com.thecorporatedeveloper.rentbillbook.widget.ACTION_ADD_UNIT",
        requestCode = 4104
    ),
    ADD_TENANT(
        intentAction = "com.thecorporatedeveloper.rentbillbook.widget.ACTION_ADD_TENANT",
        requestCode = 4105
    ),
    GENERATE_BILL(
        intentAction = "com.thecorporatedeveloper.rentbillbook.widget.ACTION_GENERATE_BILL",
        requestCode = 4106
    ),
    RECORD_READING(
        intentAction = "com.thecorporatedeveloper.rentbillbook.widget.ACTION_RECORD_READING",
        requestCode = 4107
    ),
    RECORD_PAYMENT(
        intentAction = "com.thecorporatedeveloper.rentbillbook.widget.ACTION_RECORD_PAYMENT",
        requestCode = 4108
    );

    companion object {
        fun fromActionOrName(raw: String?): WidgetQuickAction? {
            if (raw.isNullOrBlank()) return null
            return entries.firstOrNull { it.name == raw || it.intentAction == raw }
        }
    }
}

object RentBillBookWidgetIntents {
    const val EXTRA_WIDGET_ACTION = "rbb_widget_quick_action"

    fun buildLaunchIntent(
        context: Context,
        action: WidgetQuickAction
    ): Intent {
        return Intent(context, MainActivity::class.java).apply {
            this.action = action.intentAction
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_WIDGET_ACTION, action.name)
        }
    }

    fun buildPendingIntent(
        context: Context,
        action: WidgetQuickAction
    ): PendingIntent {
        val intent = buildLaunchIntent(context, action)
        return PendingIntent.getActivity(
            context,
            action.requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun extractWidgetAction(intent: Intent?): WidgetQuickAction? {
        if (intent == null) return null
        val fromExtra = WidgetQuickAction.fromActionOrName(intent.getStringExtra(EXTRA_WIDGET_ACTION))
        if (fromExtra != null) return fromExtra
        return WidgetQuickAction.fromActionOrName(intent.action)
    }

    fun clearWidgetExtras(intent: Intent?) {
        if (intent == null) return
        intent.removeExtra(EXTRA_WIDGET_ACTION)
        if (WidgetQuickAction.fromActionOrName(intent.action) != null) {
            intent.action = Intent.ACTION_MAIN
        }
    }
}
