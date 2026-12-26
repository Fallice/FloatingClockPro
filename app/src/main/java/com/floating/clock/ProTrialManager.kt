package com.floating.clock

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Manages 24-hour Rewarded-Ad PRO trial with anti-clock-tampering protection:
 * uses monotonic SystemClock.elapsedRealtime() within the same boot session, and
 * BOOT_COUNT + max(NTP, lastSeenWall) across device reboots.
 */
class ProTrialManager private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("floating_clock_prefs", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var tickerJob: Job? = null

    private val _trialRemainingMs = MutableStateFlow(0L)
    val trialRemainingMs: StateFlow<Long> = _trialRemainingMs.asStateFlow()

    private val _isTrialActive = MutableStateFlow(false)
    val isTrialActive: StateFlow<Boolean> = _isTrialActive.asStateFlow()

    init {
        refreshTrialState()
    }

    companion object {
        const val TRIAL_DURATION_MS = 24L * 60L * 60L * 1000L

        private const val KEY_ACTIVE = "pref_pro_trial_active"
        private const val KEY_BOOT_COUNT = "pref_pro_trial_boot_count"
        private const val KEY_START_ELAPSED = "pref_pro_trial_start_elapsed"
        private const val KEY_START_WALL = "pref_pro_trial_start_wall"
        private const val KEY_LAST_SEEN_WALL = "pref_pro_trial_last_seen_wall"
        private const val KEY_DURATION_MS = "pref_pro_trial_duration_ms"

        @Volatile
        private var INSTANCE: ProTrialManager? = null

        fun getInstance(context: Context): ProTrialManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: ProTrialManager(context.applicationContext).also { INSTANCE = it }
            }
        }

        fun formatCountdown(remainingMs: Long): String {
            val totalSec = (remainingMs.coerceAtLeast(0L) / 1000L)
            val h = totalSec / 3600L
            val m = (totalSec % 3600L) / 60L
            val s = totalSec % 60L
            val hs = if (h < 10) "0$h" else "$h"
            val ms = if (m < 10) "0$m" else "$m"
            val ss = if (s < 10) "0$s" else "$s"
            return "$hs:$ms:$ss"
        }
    }

    private fun readBootCount(): Int {
        return runCatching {
            Settings.Global.getInt(appContext.contentResolver, Settings.Global.BOOT_COUNT, 0)
        }.getOrDefault(0)
    }

    private fun currentTrustedWallMs(): Long {
        val ntpMgr = NtpTimeSyncManager.getInstance(appContext)
        val ntpState = ntpMgr.syncState.value
        val sysWall = System.currentTimeMillis()
        return if (ntpState.status == NtpSyncStatus.SYNCED || ntpState.hasCachedOffset) {
            maxOf(ntpMgr.currentTimeMillis(true), sysWall)
        } else {
            sysWall
        }
    }

    fun grantTrial24Hours() {
        val bootCount = readBootCount()
        val elapsedNow = SystemClock.elapsedRealtime()
        val wallNow = currentTrustedWallMs()
        prefs.edit()
            .putBoolean(KEY_ACTIVE, true)
            .putInt(KEY_BOOT_COUNT, bootCount)
            .putLong(KEY_START_ELAPSED, elapsedNow)
            .putLong(KEY_START_WALL, wallNow)
            .putLong(KEY_LAST_SEEN_WALL, wallNow)
            .putLong(KEY_DURATION_MS, TRIAL_DURATION_MS)
            .apply()
        refreshTrialState()
    }

    fun refreshTrialState() {
        val remaining = computeRemainingMs()
        _trialRemainingMs.value = remaining
        val active = remaining > 0L
        if (_isTrialActive.value != active) {
            _isTrialActive.value = active
        }
        if (active) {
            startTickerIfNeeded()
        } else {
            tickerJob?.cancel()
            tickerJob = null
        }
    }

    private fun computeRemainingMs(): Long {
        if (!prefs.getBoolean(KEY_ACTIVE, false)) return 0L

        val savedBootCount = prefs.getInt(KEY_BOOT_COUNT, -1)
        val savedStartElapsed = prefs.getLong(KEY_START_ELAPSED, 0L)
        val savedStartWall = prefs.getLong(KEY_START_WALL, 0L)
        val savedLastSeenWall = prefs.getLong(KEY_LAST_SEEN_WALL, savedStartWall)
        val savedDuration = prefs.getLong(KEY_DURATION_MS, TRIAL_DURATION_MS).coerceIn(0L, TRIAL_DURATION_MS)

        val currentBootCount = readBootCount()
        val currentElapsed = SystemClock.elapsedRealtime()
        val trustedNowWall = maxOf(currentTrustedWallMs(), savedLastSeenWall)

        val remaining: Long
        if (currentBootCount == savedBootCount && currentElapsed >= savedStartElapsed) {
            // Same boot session: immune to wall-clock tampering
            val usedMs = currentElapsed - savedStartElapsed
            remaining = (savedDuration - usedMs).coerceAtLeast(0L)
            if (trustedNowWall > savedLastSeenWall) {
                prefs.edit().putLong(KEY_LAST_SEEN_WALL, trustedNowWall).apply()
            }
        } else {
            // Device rebooted: rebase onto new boot session using monotonic wall floor
            val wallElapsed = (trustedNowWall - savedStartWall).coerceAtLeast(0L)
            remaining = (savedDuration - wallElapsed).coerceAtLeast(0L)
            if (remaining > 0L) {
                prefs.edit()
                    .putInt(KEY_BOOT_COUNT, currentBootCount)
                    .putLong(KEY_START_ELAPSED, currentElapsed)
                    .putLong(KEY_START_WALL, trustedNowWall)
                    .putLong(KEY_LAST_SEEN_WALL, trustedNowWall)
                    .putLong(KEY_DURATION_MS, remaining)
                    .apply()
            }
        }

        if (remaining <= 0L) {
            prefs.edit().putBoolean(KEY_ACTIVE, false).apply()
            return 0L
        }
        return remaining
    }

    private fun startTickerIfNeeded() {
        if (tickerJob?.isActive == true) return
        tickerJob = scope.launch {
            while (true) {
                val rem = computeRemainingMs()
                _trialRemainingMs.value = rem
                val active = rem > 0L
                if (_isTrialActive.value != active) {
                    _isTrialActive.value = active
                }
                if (!active) break
                delay(1000L)
            }
        }
    }
}
