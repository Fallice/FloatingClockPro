package com.floating.clock.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.RemoteViews
import com.floating.clock.FloatingClockService
import com.floating.clock.MainActivity
import com.floating.clock.NtpSyncStatus
import com.floating.clock.NtpTimeSyncManager
import com.floating.clock.PermissionHelper
import com.floating.clock.R
import com.floating.clock.data.ClockConfig
import com.floating.clock.data.ClockRepository
import com.floating.clock.data.ClockSkin
import com.floating.clock.ui.theme.formatMainHeaderPillText
import com.floating.clock.ui.theme.getAppStrings
import com.floating.clock.ui.theme.hasEffectiveProAccess
import com.floating.clock.ui.theme.isSystemDarkMode
import com.floating.clock.ui.theme.resolveEffectiveClockSkin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.TimeZone

enum class ChronosWidgetSize(
    val layoutResId: Int,
    val providerClass: Class<out AppWidgetProvider>
) {
    COMPACT(R.layout.widget_clock_compact, ChronosCompactWidgetProvider::class.java),
    STANDARD(R.layout.widget_clock_standard, ChronosStandardWidgetProvider::class.java),
    LARGE(R.layout.widget_clock_large, ChronosLargeWidgetProvider::class.java)
}

abstract class BaseChronosWidgetProvider(
    private val defaultSize: ChronosWidgetSize
) : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ChronosWidgetUpdater.ACTION_WIDGET_SYNC_NTP) {
            ChronosWidgetUpdater.triggerWidgetNtpSync(context.applicationContext)
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val appCtx = context.applicationContext
        val config = ClockRepository(appCtx).getMasterClock()
        val ntpManager = NtpTimeSyncManager.getInstance(appCtx)
        for (widgetId in appWidgetIds) {
            val options = appWidgetManager.getAppWidgetOptions(widgetId)
            val resolvedSize = ChronosWidgetUpdater.resolveSizeFromOptions(options, defaultSize)
            val views = ChronosWidgetUpdater.buildRemoteViews(appCtx, resolvedSize, config, ntpManager, widgetOptions = options)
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
        val appCtx = context.applicationContext
        val config = ClockRepository(appCtx).getMasterClock()
        val ntpManager = NtpTimeSyncManager.getInstance(appCtx)
        val resolvedSize = ChronosWidgetUpdater.resolveSizeFromOptions(newOptions, defaultSize)
        val views = ChronosWidgetUpdater.buildRemoteViews(appCtx, resolvedSize, config, ntpManager, widgetOptions = newOptions)
        appWidgetManager.updateAppWidget(appWidgetId, views)
    }
}

class ChronosCompactWidgetProvider : BaseChronosWidgetProvider(ChronosWidgetSize.COMPACT)
class ChronosStandardWidgetProvider : BaseChronosWidgetProvider(ChronosWidgetSize.STANDARD)
class ChronosLargeWidgetProvider : BaseChronosWidgetProvider(ChronosWidgetSize.LARGE)

object ChronosWidgetUpdater {

    const val ACTION_WIDGET_SYNC_NTP = "com.floating.clock.ACTION_WIDGET_SYNC_NTP"
    private const val WIDGET_CALIBRATED_DWELL_MS = 1200L

    private val CENTIS_FLIPPER_DIGIT_IDS = intArrayOf(
        R.id.widget_c1_0, R.id.widget_c1_1, R.id.widget_c1_2, R.id.widget_c1_3, R.id.widget_c1_4,
        R.id.widget_c1_5, R.id.widget_c1_6, R.id.widget_c1_7, R.id.widget_c1_8, R.id.widget_c1_9,
        R.id.widget_c2_0, R.id.widget_c2_1, R.id.widget_c2_2, R.id.widget_c2_3, R.id.widget_c2_4,
        R.id.widget_c2_5, R.id.widget_c2_6, R.id.widget_c2_7, R.id.widget_c2_8, R.id.widget_c2_9
    )

    private val syncFeedbackScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var calibratedResetJob: Job? = null

    @Volatile
    private var calibratedUntilElapsedMs: Long = 0L

    fun triggerWidgetNtpSync(context: Context) {
        val appCtx = context.applicationContext
        calibratedResetJob?.cancel()
        calibratedUntilElapsedMs = 0L

        val repo = ClockRepository(appCtx)
        if (!repo.getMasterClock().isNtpSyncEnabled) {
            repo.setNtpSyncEnabled(true)
        }
        val ntpManager = NtpTimeSyncManager.getInstance(appCtx)
        ntpManager.syncIfNeeded(force = true) { success ->
            if (success) {
                calibratedUntilElapsedMs = SystemClock.elapsedRealtime() + WIDGET_CALIBRATED_DWELL_MS
                refreshAllWidgets(appCtx)
                calibratedResetJob?.cancel()
                calibratedResetJob = syncFeedbackScope.launch {
                    delay(WIDGET_CALIBRATED_DWELL_MS + 50L)
                    calibratedUntilElapsedMs = 0L
                    refreshAllWidgets(appCtx)
                }
            }
        }
        refreshAllWidgets(appCtx)
    }

    fun resolveSizeFromOptions(options: Bundle?, fallback: ChronosWidgetSize): ChronosWidgetSize {
        if (options == null) return fallback
        val minW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
        val maxW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0)
        val minH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
        val maxH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
        if (minW <= 0 && maxW <= 0) return fallback

        // On portrait launchers (including Xiaomi HyperOS), rendered height is OPTION_APPWIDGET_MAX_HEIGHT
        val portraitW = if (minW > 0) minW else maxW
        val portraitH = if (maxH > 0) maxH else minH

        return when {
            portraitW >= 260 && portraitH >= 95 -> ChronosWidgetSize.LARGE
            portraitW >= 175 && portraitH >= 95 -> ChronosWidgetSize.STANDARD
            else -> ChronosWidgetSize.COMPACT
        }
    }

    fun getPinnedWidgetCount(context: Context): Int {
        val manager = AppWidgetManager.getInstance(context) ?: return 0
        return ChronosWidgetSize.entries.sumOf { size ->
            runCatching {
                manager.getAppWidgetIds(ComponentName(context, size.providerClass)).size
            }.getOrDefault(0)
        }
    }

    fun isRequestPinSupported(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val manager = AppWidgetManager.getInstance(context) ?: return false
        return runCatching { manager.isRequestPinAppWidgetSupported }.getOrDefault(false)
    }

    fun requestPinWidget(context: Context, size: ChronosWidgetSize): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val manager = AppWidgetManager.getInstance(context) ?: return false
        if (!runCatching { manager.isRequestPinAppWidgetSupported }.getOrDefault(false)) {
            return false
        }
        val provider = ComponentName(context, size.providerClass)
        val preview = buildRemoteViews(context, size)
        val extras = Bundle().apply {
            putParcelable(AppWidgetManager.EXTRA_APPWIDGET_PREVIEW, preview)
        }
        val callbackIntent = PendingIntent.getActivity(
            context,
            300 + size.ordinal,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return runCatching {
            manager.requestPinAppWidget(provider, extras, callbackIntent)
        }.getOrDefault(false)
    }

    fun refreshAllWidgets(context: Context) {
        val appCtx = context.applicationContext
        val manager = AppWidgetManager.getInstance(appCtx) ?: return
        val repo = ClockRepository(appCtx)
        val config = repo.getMasterClock()
        val ntpManager = NtpTimeSyncManager.getInstance(appCtx)
        val isFloatingActive = repo.activeClocks.value.isNotEmpty()

        ChronosWidgetSize.entries.forEach { size ->
            val component = ComponentName(appCtx, size.providerClass)
            val ids = runCatching { manager.getAppWidgetIds(component) }.getOrNull() ?: intArrayOf()
            for (id in ids) {
                val options = manager.getAppWidgetOptions(id)
                val resolvedSize = resolveSizeFromOptions(options, size)
                val views = buildRemoteViews(
                    appCtx,
                    resolvedSize,
                    config,
                    ntpManager,
                    isFloatingActive,
                    options
                )
                manager.updateAppWidget(id, views)
            }
        }
    }

    fun buildRemoteViews(
        context: Context,
        size: ChronosWidgetSize,
        configOverride: ClockConfig? = null,
        ntpManagerOverride: NtpTimeSyncManager? = null,
        floatingActiveOverride: Boolean? = null,
        widgetOptions: Bundle? = null
    ): RemoteViews {
        val appCtx = context.applicationContext
        val repo by lazy { ClockRepository(appCtx) }
        val config = configOverride ?: repo.getMasterClock()
        val ntpManager = ntpManagerOverride ?: NtpTimeSyncManager.getInstance(appCtx)
        val isFloatingActive = floatingActiveOverride ?: repo.activeClocks.value.isNotEmpty()
        val strings = getAppStrings(config.languageCode)
        val effectiveSkin = resolveEffectiveClockSkin(config, isSystemDarkMode(appCtx), hasEffectiveProAccess(appCtx))
        val isDark = effectiveSkin.isDark
        val isRacing = effectiveSkin == ClockSkin.RACING_CRIMSON
        val ntpState = ntpManager.syncState.value

        val effectiveTzId = if (config.timezoneMode == "system") {
            TimeZone.getDefault().id
        } else {
            config.timeZoneId
        }

        val views = RemoteViews(appCtx.packageName, size.layoutResId)

        // Keep Compact widget at compact width when stretched horizontally (e.g. 4x1), without forcing host height
        if (size == ChronosWidgetSize.COMPACT && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val minW = widgetOptions?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0) ?: 0
            if (minW > 185) {
                views.setViewLayoutWidth(R.id.widget_chassis, 168f, TypedValue.COMPLEX_UNIT_DIP)
            } else {
                views.setViewLayoutWidth(R.id.widget_chassis, ViewGroup.LayoutParams.MATCH_PARENT.toFloat(), TypedValue.COMPLEX_UNIT_PX)
            }
        }

        // Outer skeuomorphic chassis (compact-specific 13.5dp corners vs standard/large 18dp corners)
        val chassisDrawableRes = when {
            size == ChronosWidgetSize.COMPACT && isRacing -> R.drawable.chronos_widget_chassis_compact_racing
            size == ChronosWidgetSize.COMPACT && isDark -> R.drawable.chronos_widget_chassis_compact_dark
            size == ChronosWidgetSize.COMPACT -> R.drawable.chronos_widget_chassis_compact_light
            isRacing -> R.drawable.chronos_widget_chassis_racing
            isDark -> R.drawable.chronos_widget_chassis_dark
            else -> R.drawable.chronos_widget_chassis_light
        }
        views.setInt(R.id.widget_chassis, "setBackgroundResource", chassisDrawableRes)
        val screenDrawableRes = when {
            size == ChronosWidgetSize.COMPACT && isRacing -> R.drawable.chronos_widget_screen_compact_racing
            size == ChronosWidgetSize.COMPACT && isDark -> R.drawable.chronos_widget_screen_compact_dark
            size == ChronosWidgetSize.COMPACT -> R.drawable.chronos_widget_screen_compact_light
            isRacing -> R.drawable.chronos_widget_screen_racing
            isDark -> R.drawable.chronos_widget_screen_dark
            else -> R.drawable.chronos_widget_screen_light
        }
        views.setInt(R.id.widget_screen, "setBackgroundResource", screenDrawableRes)

        val timeColor = if (isDark || isRacing) Color.WHITE else Color.parseColor("#0F172A")
        val accentEmerald = when {
            isRacing -> Color.parseColor("#EF4444")
            isDark -> Color.parseColor("#34D399")
            else -> Color.parseColor("#059669")
        }
        val pillTextColor = when {
            isRacing -> Color.parseColor("#B91C1C")
            isDark -> Color.parseColor("#34D399")
            else -> Color.parseColor("#059669")
        }
        val telemetryAccentColor = when {
            isRacing -> Color.parseColor("#DC2626")
            isDark -> Color.parseColor("#34D399")
            else -> Color.parseColor("#059669")
        }
        val mutedTextColor = when {
            isRacing -> Color.parseColor("#4B5563")
            isDark -> Color.parseColor("#737986")
            else -> Color.parseColor("#475569")
        }
        val dotSeparatorColor = if (isDark || isRacing) Color.parseColor("#717682") else Color.parseColor("#64748B")
        views.setImageViewResource(
            R.id.widget_status_dot,
            if (isRacing) R.drawable.chronos_widget_dot_crimson else R.drawable.chronos_widget_dot_emerald
        )
        if (size != ChronosWidgetSize.COMPACT) {
            views.setInt(
                R.id.widget_tz_pill,
                "setBackgroundResource",
                if (isRacing) R.drawable.chronos_widget_pill_crimson else R.drawable.chronos_widget_pill_emerald
            )
        }

        val isSyncing = config.isNtpSyncEnabled && ntpState.status == NtpSyncStatus.SYNCING
        val isCalibratedBanner = config.isNtpSyncEnabled &&
            !isSyncing &&
            ntpState.status == NtpSyncStatus.SYNCED &&
            SystemClock.elapsedRealtime() < calibratedUntilElapsedMs

        // NTP Sync button on ALL 3 widget sizes (Compact, Standard, Large)
        views.setImageViewResource(
            R.id.widget_sync_bg,
            when {
                isSyncing && isRacing -> R.drawable.chronos_widget_float_btn_active_racing
                isSyncing -> R.drawable.chronos_widget_float_btn_active
                isRacing || !isDark -> R.drawable.chronos_widget_float_btn_light
                else -> R.drawable.chronos_widget_float_btn_dark
            }
        )
        views.setInt(
            R.id.widget_sync_icon,
            "setColorFilter",
            when {
                isSyncing -> accentEmerald
                isRacing -> Color.parseColor("#374151")
                isDark -> Color.parseColor("#E5E7EB")
                else -> Color.parseColor("#1E293B")
            }
        )
        views.setContentDescription(R.id.widget_sync_btn, strings.ntpSyncNowBtn)
        val syncIntent = Intent(appCtx, size.providerClass).apply {
            action = ACTION_WIDGET_SYNC_NTP
        }
        val syncPendingIntent = PendingIntent.getBroadcast(
            appCtx,
            600 + size.ordinal,
            syncIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_sync_btn, syncPendingIntent)

        // Quick Floating Clock launch/toggle button
        views.setImageViewResource(
            R.id.widget_float_bg,
            when {
                isFloatingActive && isRacing -> R.drawable.chronos_widget_float_btn_active_racing
                isFloatingActive -> R.drawable.chronos_widget_float_btn_active
                isRacing || !isDark -> R.drawable.chronos_widget_float_btn_light
                else -> R.drawable.chronos_widget_float_btn_dark
            }
        )
        views.setInt(
            R.id.widget_float_icon,
            "setColorFilter",
            when {
                isFloatingActive -> accentEmerald
                isRacing -> Color.parseColor("#374151")
                isDark -> Color.parseColor("#E5E7EB")
                else -> Color.parseColor("#1E293B")
            }
        )
        views.setContentDescription(R.id.widget_float_btn, strings.widgetQuickFloatCd)

        val floatPendingIntent = if (PermissionHelper.hasOverlayPermission(appCtx)) {
            val svcIntent = Intent(appCtx, FloatingClockService::class.java).apply {
                action = FloatingClockService.ACTION_TOGGLE_FROM_WIDGET
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                PendingIntent.getForegroundService(
                    appCtx,
                    500 + size.ordinal,
                    svcIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            } else {
                PendingIntent.getService(
                    appCtx,
                    500 + size.ordinal,
                    svcIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            }
        } else {
            val reqIntent = Intent(appCtx, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_QUICK_TOGGLE_FLOAT, true)
            }
            PendingIntent.getActivity(
                appCtx,
                550 + size.ordinal,
                reqIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
        views.setOnClickPendingIntent(R.id.widget_float_btn, floatPendingIntent)

        // Scheme A2: Launcher-driven TextClock (HH:mm:ss) + optional animated ProgressBar (.XX)
        // Continues running seamlessly even if the app process is killed or cleared from recents.
        val showMs = config.showWidgetCentiseconds
        val timePattern = if (config.is24HourFormat) "HH:mm:ss" else "hh:mm:ss"

        views.setString(R.id.widget_clock_time, "setTimeZone", effectiveTzId)
        views.setCharSequence(R.id.widget_clock_time, "setFormat24Hour", timePattern)
        views.setCharSequence(R.id.widget_clock_time, "setFormat12Hour", timePattern)
        views.setTextColor(R.id.widget_clock_time, timeColor)

        views.setViewVisibility(
            R.id.widget_fallback_ms_group,
            if (showMs) View.VISIBLE else View.GONE
        )
        if (showMs) {
            views.setInt(R.id.widget_fallback_dot, "setColorFilter", dotSeparatorColor)
            for (digitViewId in CENTIS_FLIPPER_DIGIT_IDS) {
                views.setInt(digitViewId, "setColorFilter", accentEmerald)
            }
        }

        views.setViewVisibility(
            R.id.widget_clock_ampm,
            if (config.is24HourFormat) View.GONE else View.VISIBLE
        )
        if (!config.is24HourFormat) {
            views.setString(R.id.widget_clock_ampm, "setTimeZone", effectiveTzId)
            views.setCharSequence(R.id.widget_clock_ampm, "setFormat24Hour", "a")
            views.setCharSequence(R.id.widget_clock_ampm, "setFormat12Hour", "a")
            views.setTextColor(R.id.widget_clock_ampm, accentEmerald)
        }

        // Sync badge text
        val syncText = when {
            !config.isNtpSyncEnabled -> strings.ntpStatusLocal
            isSyncing -> strings.ntpStatusSyncing
            isCalibratedBanner -> strings.widgetSyncCalibrated
            ntpState.status == NtpSyncStatus.SYNCED || ntpState.hasCachedOffset -> {
                if (size == ChronosWidgetSize.LARGE) {
                    "NTP ±${ntpState.accuracyMs}ms (${ntpManager.formatSignedOffset(ntpState.offsetMs)})"
                } else {
                    "±${ntpState.accuracyMs}ms"
                }
            }
            else -> strings.ntpStatusLocal
        }
        val syncColor = when {
            isSyncing -> Color.parseColor("#F59E0B")
            isCalibratedBanner -> telemetryAccentColor
            config.isNtpSyncEnabled &&
                (ntpState.status == NtpSyncStatus.SYNCED || ntpState.hasCachedOffset) -> telemetryAccentColor
            else -> mutedTextColor
        }
        views.setTextViewText(R.id.widget_sync_text, syncText)
        views.setTextColor(R.id.widget_sync_text, syncColor)

        // Standard & Large-only fields (timezone pill + live unbolded date)
        if (size == ChronosWidgetSize.STANDARD || size == ChronosWidgetSize.LARGE) {
            val fullPill = formatMainHeaderPillText(config.timezoneMode, config.timeZoneId, config.is24HourFormat)
            val pillLabel = if (size == ChronosWidgetSize.LARGE) {
                fullPill
            } else {
                fullPill.substringAfter(" / ").ifBlank { fullPill }
            }
            views.setTextViewText(R.id.widget_tz_pill, pillLabel)
            views.setTextColor(R.id.widget_tz_pill, pillTextColor)

            views.setString(R.id.widget_date_text, "setTimeZone", effectiveTzId)
            views.setTextColor(R.id.widget_date_text, mutedTextColor)
        }

        // Open MainActivity when tapping the main widget body
        val launchIntent = Intent(appCtx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            appCtx,
            400 + size.ordinal,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_chassis, pendingIntent)

        return views
    }
}
