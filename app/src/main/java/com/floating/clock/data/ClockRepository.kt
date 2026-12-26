package com.floating.clock.data

import android.content.Context
import android.content.SharedPreferences
import com.floating.clock.widget.ChronosWidgetUpdater
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.TimeZone

class ClockRepository(private val context: Context) {
    
    private val prefs: SharedPreferences = context.getSharedPreferences("floating_clock_prefs", Context.MODE_PRIVATE)
    private val gson = Gson()
    
    private val _clockConfigs = MutableStateFlow<List<ClockConfig>>(emptyList())
    val clockConfigs: StateFlow<List<ClockConfig>> = _clockConfigs.asStateFlow()
    
    private val _activeClocks = MutableStateFlow<Set<String>>(emptySet())
    val activeClocks: StateFlow<Set<String>> = _activeClocks.asStateFlow()

    private val _masterClock = MutableStateFlow(ClockConfig())
    val masterClock: StateFlow<ClockConfig> = _masterClock.asStateFlow()

    private val _isMasterActive = MutableStateFlow(false)
    val isMasterActive: StateFlow<Boolean> = _isMasterActive.asStateFlow()

    private val _themeMode = MutableStateFlow("system")
    val themeMode: StateFlow<String> = _themeMode.asStateFlow()

    private val _languageCode = MutableStateFlow("system")
    val languageCode: StateFlow<String> = _languageCode.asStateFlow()

    private val _timezoneMode = MutableStateFlow("system")
    val timezoneMode: StateFlow<String> = _timezoneMode.asStateFlow()

    private val _hapticEnabled = MutableStateFlow(true)
    val hapticEnabled: StateFlow<Boolean> = _hapticEnabled.asStateFlow()

    private val _isLocked = MutableStateFlow(false)
    val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()

    private val _ntpSyncEnabled = MutableStateFlow(true)
    val ntpSyncEnabled: StateFlow<Boolean> = _ntpSyncEnabled.asStateFlow()

    private val _notificationControlsEnabled = MutableStateFlow(false)
    val notificationControlsEnabled: StateFlow<Boolean> = _notificationControlsEnabled.asStateFlow()
    
    init {
        loadConfigs()
        loadActiveClocks()
    }
    
    private fun loadConfigs() {
        val savedTheme = prefs.getString("pref_theme_mode", "system") ?: "system"
        val savedDarkSkin = prefs.getString("pref_dark_skin_id", ClockSkin.OBSIDIAN_DARK.id) ?: ClockSkin.OBSIDIAN_DARK.id
        val savedLightSkin = prefs.getString("pref_light_skin_id", ClockSkin.PORCELAIN_LIGHT.id) ?: ClockSkin.PORCELAIN_LIGHT.id
        val defaultManual = if (savedTheme == "light") savedLightSkin else savedDarkSkin
        val savedManualSkin = prefs.getString("pref_manual_skin_id", defaultManual) ?: defaultManual
        val savedLanguage = prefs.getString("pref_language_code", "system") ?: "system"
        val savedTimezoneMode = prefs.getString("pref_timezone_mode", "system") ?: "system"
        val savedHapticEnabled = prefs.getBoolean("pref_haptic_enabled", true)
        val savedIs24HourFormat = prefs.getBoolean("pref_is_24h", true)
        val savedShowCentiseconds = prefs.getBoolean("pref_show_centiseconds", true)
        val savedWidgetCentiseconds = prefs.getBoolean("pref_widget_show_centiseconds", true)
        val savedStandbyCentiseconds = prefs.getBoolean("pref_standby_show_centiseconds", true)
        val savedStandbyLayoutStyle = prefs.getString("pref_standby_layout_style", "classic") ?: "classic"
        val savedOverlayScale = prefs.getFloat("pref_overlay_scale", 1.0f).coerceIn(0.75f, 1.30f)
        val savedTransparency = prefs.getFloat("pref_transparency", 0.95f).coerceIn(0.35f, 1.0f)
        val savedIsLocked = prefs.getBoolean("pref_overlay_locked", false)
        val savedSnapToEdge = prefs.getBoolean("pref_snap_to_edge", false)
        val savedNtpSyncEnabled = prefs.getBoolean("pref_ntp_sync_enabled", true)
        val savedNotifControlsEnabled = prefs.getBoolean("pref_notification_controls_enabled", false)

        _themeMode.value = savedTheme
        _languageCode.value = savedLanguage
        _timezoneMode.value = savedTimezoneMode
        _hapticEnabled.value = savedHapticEnabled
        _isLocked.value = savedIsLocked
        _ntpSyncEnabled.value = savedNtpSyncEnabled
        _notificationControlsEnabled.value = savedNotifControlsEnabled

        val effectiveTzId = if (savedTimezoneMode == "system") {
            TimeZone.getDefault().id
        } else {
            savedTimezoneMode
        }

        val masterJson = prefs.getString("master_clock_config", null)
        if (masterJson != null) {
            try {
                val rawConfig = gson.fromJson(masterJson, ClockConfig::class.java)
                val normalized = normalizeConfig(
                    rawConfig,
                    savedTheme,
                    savedDarkSkin,
                    savedLightSkin,
                    savedManualSkin,
                    savedLanguage,
                    savedTimezoneMode,
                    effectiveTzId,
                    savedHapticEnabled,
                    savedIs24HourFormat,
                    savedShowCentiseconds,
                    savedWidgetCentiseconds,
                    savedOverlayScale,
                    savedTransparency,
                    savedIsLocked,
                    savedSnapToEdge,
                    savedNtpSyncEnabled,
                    savedNotifControlsEnabled
                )
                _masterClock.value = normalized
                _clockConfigs.value = listOf(normalized)
                return
            } catch (e: Exception) {
                // Ignore and try fallback
            }
        }

        val configsJson = prefs.getString("clock_configs", null)
        val configs = if (configsJson != null) {
            try {
                val type = object : TypeToken<List<ClockConfig>>() {}.type
                gson.fromJson<List<ClockConfig>>(configsJson, type)
            } catch (e: Exception) {
                ClockPresets.getDefaultConfigs()
            }
        } else {
            ClockPresets.getDefaultConfigs()
        }

        val primaryConfig = normalizeConfig(
            configs.firstOrNull() ?: ClockConfig(),
            savedTheme,
            savedDarkSkin,
            savedLightSkin,
            savedManualSkin,
            savedLanguage,
            savedTimezoneMode,
            effectiveTzId,
            savedHapticEnabled,
            savedIs24HourFormat,
            savedShowCentiseconds,
            savedWidgetCentiseconds,
            savedOverlayScale,
            savedTransparency,
            savedIsLocked,
            savedSnapToEdge,
            savedNtpSyncEnabled,
            savedNotifControlsEnabled
        )
        _masterClock.value = primaryConfig
        _clockConfigs.value = listOf(primaryConfig)
        saveMasterConfig(primaryConfig)
    }

    @Suppress("SENSELESS_COMPARISON")
    private fun normalizeConfig(
        raw: ClockConfig,
        theme: String,
        darkSkinId: String,
        lightSkinId: String,
        manualSkinId: String,
        language: String,
        tzMode: String,
        effectiveTzId: String,
        hapticEnabled: Boolean,
        is24HourFormat: Boolean,
        showCentiseconds: Boolean,
        showWidgetCentiseconds: Boolean,
        overlayScale: Float,
        transparency: Float,
        isLocked: Boolean,
        isSnapToEdgeEnabled: Boolean,
        ntpSyncEnabled: Boolean,
        notifControlsEnabled: Boolean
    ): ClockConfig {
        val safeId = if (raw.id != null) raw.id else "master_clock"
        val safeName = if (raw.name != null) raw.name else "Chronos Clock"
        return raw.copy(
            id = safeId,
            name = safeName,
            timeZoneId = effectiveTzId,
            timezoneMode = tzMode,
            themeMode = theme,
            darkSkinId = ClockSkin.fromId(darkSkinId).takeIf { it.isDark }?.id ?: ClockSkin.OBSIDIAN_DARK.id,
            lightSkinId = ClockSkin.fromId(lightSkinId).takeIf { !it.isDark }?.id ?: ClockSkin.PORCELAIN_LIGHT.id,
            manualSkinId = ClockSkin.fromId(manualSkinId).id,
            languageCode = language,
            isHapticEnabled = hapticEnabled,
            is24HourFormat = is24HourFormat,
            showCentiseconds = showCentiseconds,
            showWidgetCentiseconds = showWidgetCentiseconds,
            overlayScale = overlayScale.coerceIn(0.75f, 1.30f),
            transparency = transparency.coerceIn(0.35f, 1.0f),
            isLocked = isLocked,
            isSnapToEdgeEnabled = isSnapToEdgeEnabled,
            isNtpSyncEnabled = ntpSyncEnabled,
            isNotificationControlsEnabled = notifControlsEnabled
        )
    }
    
    private fun loadActiveClocks() {
        val activeClocksJson = prefs.getString("active_clocks", null)
        val activeClocks = if (activeClocksJson != null) {
            try {
                val type = object : TypeToken<Set<String>>() {}.type
                gson.fromJson<Set<String>>(activeClocksJson, type)
            } catch (e: Exception) {
                emptySet()
            }
        } else {
            emptySet()
        }
        _activeClocks.value = activeClocks
        _isMasterActive.value = activeClocks.contains(_masterClock.value.id)
    }
    
    fun saveConfigs() {
        saveMasterConfig(_masterClock.value)
    }

    fun saveMasterConfig(config: ClockConfig): Boolean {
        return try {
            _masterClock.value = config
            _clockConfigs.value = listOf(config)
            val masterJson = gson.toJson(config)
            prefs.edit()
                .putString("master_clock_config", masterJson)
                .putString("clock_configs", gson.toJson(listOf(config)))
                .putString("pref_theme_mode", config.themeMode)
                .putString("pref_dark_skin_id", config.darkSkinId)
                .putString("pref_light_skin_id", config.lightSkinId)
                .putString("pref_manual_skin_id", config.manualSkinId)
                .putString("pref_language_code", config.languageCode)
                .putString("pref_timezone_mode", config.timezoneMode)
                .putBoolean("pref_haptic_enabled", config.isHapticEnabled)
                .putBoolean("pref_is_24h", config.is24HourFormat)
                .putBoolean("pref_show_centiseconds", config.showCentiseconds)
                .putBoolean("pref_widget_show_centiseconds", config.showWidgetCentiseconds)
                .putBoolean("pref_standby_show_centiseconds", config.showStandbyCentiseconds)
                .putString("pref_standby_layout_style", config.standbyLayoutStyle)
                .putFloat("pref_overlay_scale", config.overlayScale)
                .putFloat("pref_transparency", config.transparency)
                .putBoolean("pref_overlay_locked", config.isLocked)
                .putBoolean("pref_snap_to_edge", config.isSnapToEdgeEnabled)
                .putBoolean("pref_ntp_sync_enabled", config.isNtpSyncEnabled)
                .putBoolean("pref_notification_controls_enabled", config.isNotificationControlsEnabled)
                .commit()
            ChronosWidgetUpdater.refreshAllWidgets(context)
            true
        } catch (e: Exception) {
            false
        }
    }

    fun setFollowSystemTheme(followSystem: Boolean): Result<Unit> {
        return try {
            val current = _masterClock.value
            val currentManual = ClockSkin.fromId(current.manualSkinId)
            val newThemeMode = if (followSystem) "system" else if (currentManual.isDark) "dark" else "light"
            val updated = current.copy(themeMode = newThemeMode)
            val saved = saveMasterConfig(updated)
            if (!saved) {
                Result.failure(IllegalStateException("Storage write failed"))
            } else {
                _themeMode.value = newThemeMode
                Result.success(Unit)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun selectSkin(skin: ClockSkin): Result<Unit> {
        return try {
            val current = _masterClock.value
            val isFollowSystem = current.themeMode == "system"
            val updated = if (isFollowSystem) {
                if (skin.isDark) {
                    current.copy(darkSkinId = skin.id)
                } else {
                    current.copy(lightSkinId = skin.id)
                }
            } else {
                val clockTheme = if (skin.isDark) ClockTheme.DARK else ClockTheme.LIGHT
                val mode = if (skin.isDark) "dark" else "light"
                ClockPresets.applyTheme(current, clockTheme).copy(
                    themeMode = mode,
                    manualSkinId = skin.id,
                    darkSkinId = if (skin.isDark) skin.id else current.darkSkinId,
                    lightSkinId = if (!skin.isDark) skin.id else current.lightSkinId
                )
            }
            val saved = saveMasterConfig(updated)
            if (!saved) {
                Result.failure(IllegalStateException("Storage write failed"))
            } else {
                _themeMode.value = updated.themeMode
                Result.success(Unit)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * When PRO entitlement is revoked or the 24h trial expires, automatically reset
     * any persisted PRO skin selection back to the corresponding default free skin.
     */
    fun resetProSkinIfRevoked(hasEffectivePro: Boolean) {
        if (hasEffectivePro) return
        val current = _masterClock.value
        val darkPro = ClockSkin.fromId(current.darkSkinId).isPro
        val lightPro = ClockSkin.fromId(current.lightSkinId).isPro
        val manualSkin = ClockSkin.fromId(current.manualSkinId)
        val manualPro = manualSkin.isPro
        if (!darkPro && !lightPro && !manualPro) return

        val fallbackManual = if (manualSkin.isDark) ClockSkin.OBSIDIAN_DARK.id else ClockSkin.PORCELAIN_LIGHT.id
        val updated = current.copy(
            darkSkinId = if (darkPro) ClockSkin.OBSIDIAN_DARK.id else current.darkSkinId,
            lightSkinId = if (lightPro) ClockSkin.PORCELAIN_LIGHT.id else current.lightSkinId,
            manualSkinId = if (manualPro) fallbackManual else current.manualSkinId
        )
        saveMasterConfig(updated)
    }

    fun setThemeMode(mode: String): Result<Unit> {
        return try {
            if (mode !in listOf("system", "dark", "light")) {
                return Result.failure(IllegalArgumentException("Unsupported theme mode: $mode"))
            }
            val clockTheme = when (mode) {
                "light" -> ClockTheme.LIGHT
                else -> ClockTheme.DARK
            }
            val updated = ClockPresets.applyTheme(_masterClock.value, clockTheme).copy(
                themeMode = mode
            )
            val saved = saveMasterConfig(updated)
            if (!saved) {
                Result.failure(IllegalStateException("Storage write failed"))
            } else {
                _themeMode.value = mode
                Result.success(Unit)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun setLanguageCode(code: String): Result<Unit> {
        return try {
            val validCodes = setOf("system", "en", "zh-CN", "zh-TW", "ja", "es", "de", "fr", "id", "ms")
            if (code !in validCodes) {
                return Result.failure(IllegalArgumentException("Unsupported language code: $code"))
            }
            val updated = _masterClock.value.copy(languageCode = code)
            val saved = saveMasterConfig(updated)
            if (!saved) {
                Result.failure(IllegalStateException("Storage write failed"))
            } else {
                _languageCode.value = code
                Result.success(Unit)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun setTimezoneMode(tzMode: String): Result<Unit> {
        return try {
            if (tzMode.isBlank()) {
                return Result.failure(IllegalArgumentException("Empty timezone ID"))
            }
            val effectiveTzId = if (tzMode == "system") {
                TimeZone.getDefault().id
            } else {
                tzMode
            }
            val updated = _masterClock.value.copy(
                timezoneMode = tzMode,
                timeZoneId = effectiveTzId
            )
            val saved = saveMasterConfig(updated)
            if (!saved) {
                Result.failure(IllegalStateException("Storage write failed"))
            } else {
                _timezoneMode.value = tzMode
                Result.success(Unit)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun setHapticEnabled(enabled: Boolean): Result<Unit> {
        return try {
            val updated = _masterClock.value.copy(isHapticEnabled = enabled)
            val saved = saveMasterConfig(updated)
            if (!saved) {
                Result.failure(IllegalStateException("Storage write failed"))
            } else {
                _hapticEnabled.value = enabled
                Result.success(Unit)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun set24HourFormat(is24Hour: Boolean): Result<Unit> {
        return try {
            val updated = _masterClock.value.copy(is24HourFormat = is24Hour)
            if (saveMasterConfig(updated)) Result.success(Unit)
            else Result.failure(IllegalStateException("Storage write failed"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun setShowCentiseconds(show: Boolean): Result<Unit> {
        return try {
            val updated = _masterClock.value.copy(showCentiseconds = show)
            if (saveMasterConfig(updated)) Result.success(Unit)
            else Result.failure(IllegalStateException("Storage write failed"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun setShowWidgetCentiseconds(show: Boolean): Result<Unit> {
        return try {
            val updated = _masterClock.value.copy(showWidgetCentiseconds = show)
            if (saveMasterConfig(updated)) Result.success(Unit)
            else Result.failure(IllegalStateException("Storage write failed"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun setOverlayScale(scale: Float): Result<Unit> {
        return try {
            val clamped = scale.coerceIn(0.75f, 1.30f)
            val updated = _masterClock.value.copy(overlayScale = clamped)
            if (saveMasterConfig(updated)) Result.success(Unit)
            else Result.failure(IllegalStateException("Storage write failed"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun setTransparency(alpha: Float): Result<Unit> {
        return try {
            val clamped = alpha.coerceIn(0.35f, 1.0f)
            val updated = _masterClock.value.copy(transparency = clamped)
            if (saveMasterConfig(updated)) Result.success(Unit)
            else Result.failure(IllegalStateException("Storage write failed"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun setOverlayLocked(locked: Boolean): Result<Unit> {
        return try {
            val updated = _masterClock.value.copy(isLocked = locked)
            if (saveMasterConfig(updated)) {
                _isLocked.value = locked
                Result.success(Unit)
            } else {
                Result.failure(IllegalStateException("Storage write failed"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun setSnapToEdgeEnabled(enabled: Boolean): Result<Unit> {
        return try {
            val updated = _masterClock.value.copy(isSnapToEdgeEnabled = enabled)
            if (saveMasterConfig(updated)) {
                Result.success(Unit)
            } else {
                Result.failure(IllegalStateException("Storage write failed"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun setNtpSyncEnabled(enabled: Boolean): Result<Unit> {
        return try {
            val updated = _masterClock.value.copy(isNtpSyncEnabled = enabled)
            if (saveMasterConfig(updated)) {
                _ntpSyncEnabled.value = enabled
                Result.success(Unit)
            } else {
                Result.failure(IllegalStateException("Storage write failed"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun setNotificationControlsEnabled(enabled: Boolean): Result<Unit> {
        return try {
            val updated = _masterClock.value.copy(isNotificationControlsEnabled = enabled)
            if (saveMasterConfig(updated)) {
                _notificationControlsEnabled.value = enabled
                Result.success(Unit)
            } else {
                Result.failure(IllegalStateException("Storage write failed"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun setStandbyShowCentiseconds(show: Boolean): Result<Unit> {
        return try {
            val updated = _masterClock.value.copy(showStandbyCentiseconds = show)
            if (saveMasterConfig(updated)) {
                Result.success(Unit)
            } else {
                Result.failure(IllegalStateException("Storage write failed"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun setStandbyLayoutStyle(style: String): Result<Unit> {
        return try {
            val safeStyle = if (style == "dual") "dual" else "classic"
            val updated = _masterClock.value.copy(standbyLayoutStyle = safeStyle)
            if (saveMasterConfig(updated)) {
                Result.success(Unit)
            } else {
                Result.failure(IllegalStateException("Storage write failed"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun updateClockPosition(configId: String, x: Int, y: Int, isLandscape: Boolean = false) {
        val current = _masterClock.value
        val updated = if (isLandscape) {
            if (current.hasLandscapePosition && current.landscapeX == x && current.landscapeY == y) return
            current.copy(landscapeX = x, landscapeY = y, hasLandscapePosition = true)
        } else {
            if (current.x == x && current.y == y) return
            current.copy(x = x, y = y)
        }
        _masterClock.value = updated
        _clockConfigs.value = listOf(updated)
        try {
            val masterJson = gson.toJson(updated)
            prefs.edit()
                .putString("master_clock_config", masterJson)
                .putString("clock_configs", gson.toJson(listOf(updated)))
                .apply()
        } catch (_: Exception) {
        }
    }
    
    private fun saveActiveClocks() {
        val activeClocksJson = gson.toJson(_activeClocks.value)
        prefs.edit().putString("active_clocks", activeClocksJson).apply()
    }
    
    fun addConfig(config: ClockConfig) {
        saveMasterConfig(config)
    }
    
    fun updateConfig(config: ClockConfig) {
        saveMasterConfig(config)
    }

    fun updateMasterClock(config: ClockConfig) {
        saveMasterConfig(config)
    }
    
    fun deleteConfig(configId: String) {
        setClockActive(configId, false)
    }
    
    fun getConfig(configId: String): ClockConfig {
        return _masterClock.value
    }

    fun getMasterClock(): ClockConfig {
        return _masterClock.value
    }
    
    fun setClockActive(configId: String, active: Boolean) {
        val masterId = _masterClock.value.id
        val currentActive = if (active) setOf(masterId) else emptySet()
        _activeClocks.value = currentActive
        _isMasterActive.value = active
        saveActiveClocks()
    }

    fun setMasterActive(active: Boolean) {
        setClockActive(_masterClock.value.id, active)
    }
    
    fun isClockActive(configId: String): Boolean {
        return _isMasterActive.value
    }
    
    fun getActiveConfigs(): List<ClockConfig> {
        return if (_isMasterActive.value) listOf(_masterClock.value) else emptyList()
    }

    fun hasShownStoreReviewPrompt(): Boolean {
        return prefs.getBoolean("pref_store_review_prompt_shown", false)
    }

    fun markStoreReviewPromptShown() {
        prefs.edit().putBoolean("pref_store_review_prompt_shown", true).apply()
    }

    fun hasShownWidgetPrompt(): Boolean {
        return prefs.getBoolean("pref_widget_retention_prompt_shown", false)
    }

    fun markWidgetPromptShown() {
        prefs.edit().putBoolean("pref_widget_retention_prompt_shown", true).apply()
    }

    fun hasDismissedHomeWidgetPill(): Boolean {
        return prefs.getBoolean("pref_home_widget_pill_dismissed", false)
    }

    fun markHomeWidgetPillDismissed() {
        prefs.edit().putBoolean("pref_home_widget_pill_dismissed", true).apply()
    }

    fun incrementOverlayStopCount(): Int {
        val next = prefs.getInt("pref_overlay_stop_count", 0) + 1
        prefs.edit().putInt("pref_overlay_stop_count", next).apply()
        return next
    }
}
