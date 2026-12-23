package com.floating.clock.data

import android.content.Context
import androidx.compose.ui.graphics.Color
import com.floating.clock.R
import java.util.*

data class ClockConfig(
    val id: String = "master_clock",
    val name: String = "Chronos Clock",
    val timeZoneId: String = TimeZone.getDefault().id,
    val timezoneMode: String = "system",    // "system" or specific TimeZone ID
    val themeMode: String = "system",       // "system", "dark", "light"
    val languageCode: String = "system",    // "system", "en", "zh-CN", "zh-TW", "ja", "es", "de", "fr"
    val is24HourFormat: Boolean = true,
    val showDate: Boolean = true,
    val showWeekday: Boolean = true,
    val showCentiseconds: Boolean = true,
    val showWidgetCentiseconds: Boolean = true,
    val isHapticEnabled: Boolean = true,
    val isLocked: Boolean = false,
    val isNtpSyncEnabled: Boolean = true,
    val isNotificationControlsEnabled: Boolean = false,
    
    // 样式配置
    val textColor: Long = 0xFFFFC688,       // Amber Filament
    val backgroundColor: Long = 0xFF121316, // Anodized Obsidian
    val borderColor: Long = 0xFF544433,     // Bevel Rim
    val textSize: Float = 28f,
    val transparency: Float = 0.95f,
    val overlayScale: Float = 1.0f,
    val cornerRadius: Float = 16f,
    val borderWidth: Float = 2f,
    
    // 位置配置
    val x: Int = 50,
    val y: Int = 200,
    
    // 显示配置
    val isEnabled: Boolean = true
) {
    fun getDisplayColor(colorLong: Long): Color {
        return Color(colorLong)
    }
    
    fun getAndroidColor(colorLong: Long): Int {
        return colorLong.toInt()
    }

    fun getLocalizedName(context: Context): String {
        return when (name) {
            "本地时钟", "Local Clock", "clock_local", "Chronos Clock" -> "Chronos Clock"
            "UTC时钟", "UTC Clock", "clock_utc" -> "UTC Clock"
            "纽约时钟", "New York Clock", "clock_newyork" -> "New York Clock"
            else -> name
        }
    }
}

enum class ClockTheme(
    val stringResId: Int,
    val displayName: String,
    val textColor: Long,
    val backgroundColor: Long,
    val borderColor: Long
) {
    DARK(R.string.theme_dark, "Dark Mode", 0xFFFFC688, 0xFF121316, 0xFF544433),
    LIGHT(R.string.theme_light, "Light Mode", 0xFF111215, 0xFFF5F5F7, 0xFFD0D0D5),
    AMBER_TACTILE(R.string.theme_blue, "Amber Filament", 0xFFFF9F0A, 0xFF0D0E11, 0xFF885200),
    PHOSPHOR_GREEN(R.string.theme_green, "Gauge Phosphor", 0xFF30D158, 0xFF0B0C0E, 0xFF004615);

    fun getLocalizedDisplayName(context: Context): String {
        return displayName
    }
}

object ClockPresets {
    fun getDefaultConfigs(): List<ClockConfig> {
        return listOf(
            ClockConfig(
                id = "master_clock",
                name = "Chronos Clock",
                timeZoneId = TimeZone.getDefault().id,
                timezoneMode = "system",
                themeMode = "system",
                languageCode = "system"
            )
        )
    }
    
    fun applyTheme(config: ClockConfig, theme: ClockTheme): ClockConfig {
        return config.copy(
            textColor = theme.textColor,
            backgroundColor = theme.backgroundColor,
            borderColor = theme.borderColor
        )
    }
}
