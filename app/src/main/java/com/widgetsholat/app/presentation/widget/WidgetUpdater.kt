package com.widgetsholat.app.presentation.widget

import android.content.Context
import android.util.Log
import androidx.glance.appwidget.updateAll

object WidgetUpdater {
    private const val TAG = "WidgetUpdater"

    suspend fun updateAll(context: Context) {
        runCatching { PrayerGlanceWidget().updateAll(context) }
            .onFailure { Log.e(TAG, "Failed updating PrayerGlanceWidget", it) }
        runCatching { AnalogPrayerGlanceWidget.updateAllWithTick(context) }
            .onFailure { Log.e(TAG, "Failed updating AnalogPrayerGlanceWidget", it) }
    }
}
