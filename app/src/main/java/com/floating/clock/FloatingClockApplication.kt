package com.floating.clock

import android.app.Application
import com.floating.clock.widget.ChronosWidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Ensures desktop widget tickers and host views automatically recover whenever the OS wakes
 * the app process via any system broadcast, AppWidget update, or user interaction.
 */
class FloatingClockApplication : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        val appCtx = applicationContext
        appScope.launch {
            if (ChronosWidgetUpdater.getPinnedWidgetCount(appCtx) > 0) {
                ChronosWidgetUpdater.refreshAllWidgets(appCtx)
            }
        }
    }
}
