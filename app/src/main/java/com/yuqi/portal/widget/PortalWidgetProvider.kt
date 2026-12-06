package com.yuqi.portal.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context

class PortalWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        PortalWidget.publishFromCache(context)
    }

    override fun onEnabled(context: Context) {
        PortalWidget.publishFromCache(context)
    }
}
