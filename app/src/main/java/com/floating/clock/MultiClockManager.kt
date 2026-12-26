package com.floating.clock

import android.content.Context
import android.util.Log
import com.floating.clock.data.ClockConfig
import com.floating.clock.data.ClockRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class MultiClockManager(private val context: Context) {
    
    companion object {
        private const val TAG = "MultiClockManager"
        
        @Volatile
        private var INSTANCE: MultiClockManager? = null
        
        fun getInstance(context: Context): MultiClockManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: MultiClockManager(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
    
    private val repository = ClockRepository(context)
    val ntpSyncManager = NtpTimeSyncManager.getInstance(context)
    private val activeViews = mutableMapOf<String, EnhancedFloatingClockView>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var foregroundNotified = false

    init {
        // 监听活跃时钟变化
        scope.launch {
            repository.activeClocks.collectLatest { activeClockIds ->
                updateActiveClocks(activeClockIds)
            }
        }

        // 监听配置变化
        scope.launch {
            repository.clockConfigs.collectLatest { configs ->
                updateClockConfigs(configs)
                if (activeViews.isNotEmpty()) {
                    FloatingClockService.updateNotificationIfActive(context)
                }
                ClockTileService.requestTileRefresh(context)
            }
        }

        // 监听 NTP 同步状态变化
        scope.launch {
            ntpSyncManager.syncState.collectLatest { state ->
                activeViews.values.forEach { it.updateNtpState(state) }
                if (activeViews.isNotEmpty()) {
                    FloatingClockService.updateNotificationIfActive(context)
                }
            }
        }
    }

    private fun updateActiveClocks(activeClockIds: Set<String>) {
        Log.d(TAG, "Updating active clocks: $activeClockIds")

        // 停止不再活跃的时钟
        val toRemove = activeViews.keys - activeClockIds
        toRemove.forEach { clockId ->
            activeViews[clockId]?.hide()
            activeViews.remove(clockId)
            Log.d(TAG, "Stopped clock: $clockId")
        }

        // 启动新活跃的时钟
        val toAdd = activeClockIds - activeViews.keys
        toAdd.forEach { clockId ->
            val config = repository.getConfig(clockId)
            if (config != null && config.isEnabled) {
                startClockInternal(config)
                Log.d(TAG, "Started clock: $clockId")
            }
        }

        syncServiceAndTileState()
    }

    private fun syncServiceAndTileState() {
        val hasActive = activeViews.isNotEmpty()
        if (hasActive && !foregroundNotified) {
            foregroundNotified = true
            FloatingClockService.syncForegroundNotification(context)
            if (repository.getMasterClock().isNtpSyncEnabled) {
                ntpSyncManager.syncIfNeeded(force = false)
            }
        } else if (!hasActive && foregroundNotified) {
            foregroundNotified = false
            FloatingClockService.stopService(context)
        }
        ClockTileService.requestTileRefresh(context)
        com.floating.clock.widget.ChronosWidgetUpdater.refreshAllWidgets(context)
    }

    private fun updateClockConfigs(configs: List<ClockConfig>) {
        // 更新已存在的时钟视图配置
        configs.forEach { config ->
            activeViews[config.id]?.updateConfig(config)
        }
    }

    private fun startClockInternal(config: ClockConfig) {
        try {
            if (!PermissionHelper.hasOverlayPermission(context)) {
                Log.e(TAG, "No overlay permission for starting clock ${config.name}")
                return
            }

            // 添加位置持久化与关闭回调，当用户在悬浮窗拖动或点击关闭时同步状态
            val clockView = EnhancedFloatingClockView(
                context = context,
                config = config,
                ntpSyncManager = ntpSyncManager,
                onPositionChanged = { newX, newY, isLandscape ->
                    repository.updateClockPosition(config.id, newX, newY, isLandscape)
                },
                onCloseCallback = {
                    // 悬浮时钟被关闭时的回调
                    Log.d(TAG, "Floating clock ${config.name} closed by user")
                    activeViews.remove(config.id)
                    repository.setClockActive(config.id, false)
                    syncServiceAndTileState()
                }
            )
            clockView.show()
            activeViews[config.id] = clockView
            Log.d(TAG, "Clock started: ${config.name}")
        } catch (e: Exception) {
            Log.e(TAG, "Error starting clock ${config.name}", e)
        }
    }

    fun startClock(clockId: String) {
        repository.setClockActive(clockId, true)
    }

    fun stopClock(clockId: String) {
        repository.setClockActive(clockId, false)
    }

    fun stopAllClocks() {
        stopAllClocksInternal(stopService = true)
    }

    fun stopAllClocksFromService() {
        stopAllClocksInternal(stopService = false)
    }

    private fun stopAllClocksInternal(stopService: Boolean) {
        activeViews.values.forEach { it.hide() }
        activeViews.clear()
        repository.activeClocks.value.forEach { clockId ->
            repository.setClockActive(clockId, false)
        }
        foregroundNotified = false
        if (stopService) {
            FloatingClockService.stopService(context)
        }
        ClockTileService.requestTileRefresh(context)
        com.floating.clock.widget.ChronosWidgetUpdater.refreshAllWidgets(context)
        Log.d(TAG, "All clocks stopped")
    }

    fun startAllClocks() {
        repository.clockConfigs.value
            .filter { it.isEnabled }
            .forEach { config ->
                repository.setClockActive(config.id, true)
            }
        Log.d(TAG, "All enabled clocks started")
    }

    fun syncNtpNow(force: Boolean = true) {
        ntpSyncManager.syncIfNeeded(force = force)
    }

    fun toggleLock() {
        val current = repository.getMasterClock().isLocked
        repository.setOverlayLocked(!current)
    }

    fun getRepository(): ClockRepository = repository

    fun isAnyClockActive(): Boolean = activeViews.isNotEmpty()

    fun getActiveClockCount(): Int = activeViews.size

    fun getActiveClockNames(): List<String> = activeViews.values.map { it.getConfig().name }
}