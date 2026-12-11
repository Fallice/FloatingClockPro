package com.floating.clock.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.floating.clock.NtpSyncState
import com.floating.clock.NtpSyncStatus
import com.floating.clock.NtpTimeSyncManager
import com.floating.clock.data.ClockConfig
import com.floating.clock.data.ClockRepository
import com.floating.clock.ui.theme.*
import kotlin.math.roundToInt

private fun hasSystemNotificationPermission(context: Context): Boolean {
    val runtimeGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
    return runtimeGranted && NotificationManagerCompat.from(context).areNotificationsEnabled()
}

private fun openAppNotificationSettings(context: Context) {
    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
    } else {
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
        }
    }
    runCatching {
        context.startActivity(intent)
    }.onFailure {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", context.packageName, null)
                }
            )
        }
    }
}

@Composable
fun SettingsScreen(
    repository: ClockRepository,
    ntpSyncManager: NtpTimeSyncManager = NtpTimeSyncManager.getInstance(LocalContext.current),
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val masterConfig by repository.masterClock.collectAsState()
    val selectedThemeMode by repository.themeMode.collectAsState()
    val selectedLanguageCode by repository.languageCode.collectAsState()
    val selectedTimezoneMode by repository.timezoneMode.collectAsState()
    val isHapticEnabled by repository.hapticEnabled.collectAsState()

    val strings = LocalAppStrings.current
    val view = LocalView.current
    var currentSubscreen by remember { mutableStateOf("main") } // "main", "theme", "language", "timezone", "display", "notifications"

    BackHandler(enabled = currentSubscreen != "main") {
        currentSubscreen = "main"
    }

    when (currentSubscreen) {
        "main" -> {
            MainSettingsView(
                masterConfig = masterConfig,
                selectedThemeMode = selectedThemeMode,
                selectedLanguageCode = selectedLanguageCode,
                selectedTimezoneMode = selectedTimezoneMode,
                isHapticEnabled = isHapticEnabled,
                onNavigateToTheme = { currentSubscreen = "theme" },
                onNavigateToLanguage = { currentSubscreen = "language" },
                onNavigateToTimezone = { currentSubscreen = "timezone" },
                onNavigateToDisplay = { currentSubscreen = "display" },
                onNavigateToNotifications = { currentSubscreen = "notifications" },
                onToggleHaptic = { newValue ->
                    if (newValue) {
                        val result = repository.setHapticEnabled(true)
                        if (result.isSuccess) {
                            // Fire immediate tactile confirmation when enabling
                            view.performChronosHaptic(HapticCue.SWITCH_ON, enabled = true)
                        } else {
                            val err = result.exceptionOrNull()?.localizedMessage ?: "Unknown error"
                            Toast.makeText(context, strings.toastSettingFailed(err), Toast.LENGTH_SHORT).show()
                        }
                    } else {
                        view.performChronosHaptic(HapticCue.SWITCH_OFF, enabled = true)
                        val result = repository.setHapticEnabled(false)
                        if (result.isFailure) {
                            val err = result.exceptionOrNull()?.localizedMessage ?: "Unknown error"
                            Toast.makeText(context, strings.toastSettingFailed(err), Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                onBack = onBack
            )
        }
        "display" -> {
            OverlayDisplayView(
                config = masterConfig,
                ntpSyncManager = ntpSyncManager,
                onToggle24Hour = { is24h ->
                    view.performChronosHaptic(if (is24h) HapticCue.SWITCH_ON else HapticCue.SWITCH_OFF, isHapticEnabled)
                    val res = repository.set24HourFormat(is24h)
                    if (res.isFailure) {
                        val err = res.exceptionOrNull()?.localizedMessage ?: "Unknown error"
                        Toast.makeText(context, strings.toastSettingFailed(err), Toast.LENGTH_SHORT).show()
                    }
                },
                onToggleCentiseconds = { show ->
                    view.performChronosHaptic(if (show) HapticCue.SWITCH_ON else HapticCue.SWITCH_OFF, isHapticEnabled)
                    val res = repository.setShowCentiseconds(show)
                    if (res.isFailure) {
                        val err = res.exceptionOrNull()?.localizedMessage ?: "Unknown error"
                        Toast.makeText(context, strings.toastSettingFailed(err), Toast.LENGTH_SHORT).show()
                    }
                },
                onSelectScale = { scale ->
                    view.performChronosHaptic(HapticCue.SELECTION, isHapticEnabled)
                    val res = repository.setOverlayScale(scale)
                    if (res.isFailure) {
                        val err = res.exceptionOrNull()?.localizedMessage ?: "Unknown error"
                        Toast.makeText(context, strings.toastSettingFailed(err), Toast.LENGTH_SHORT).show()
                    }
                },
                onChangeOpacity = { alpha ->
                    val res = repository.setTransparency(alpha)
                    if (res.isFailure) {
                        val err = res.exceptionOrNull()?.localizedMessage ?: "Unknown error"
                        Toast.makeText(context, strings.toastSettingFailed(err), Toast.LENGTH_SHORT).show()
                    }
                },
                onToggleLock = { locked ->
                    view.performChronosHaptic(if (locked) HapticCue.SWITCH_ON else HapticCue.SWITCH_OFF, isHapticEnabled)
                    val res = repository.setOverlayLocked(locked)
                    if (res.isFailure) {
                        val err = res.exceptionOrNull()?.localizedMessage ?: "Unknown error"
                        Toast.makeText(context, strings.toastSettingFailed(err), Toast.LENGTH_SHORT).show()
                    }
                },
                onToggleNtp = { enabled ->
                    view.performChronosHaptic(if (enabled) HapticCue.SWITCH_ON else HapticCue.SWITCH_OFF, isHapticEnabled)
                    val res = repository.setNtpSyncEnabled(enabled)
                    if (res.isSuccess) {
                        if (enabled) ntpSyncManager.syncIfNeeded(force = true)
                    } else {
                        val err = res.exceptionOrNull()?.localizedMessage ?: "Unknown error"
                        Toast.makeText(context, strings.toastSettingFailed(err), Toast.LENGTH_SHORT).show()
                    }
                },
                onSyncNtpNow = {
                    view.performChronosHaptic(HapticCue.SUBTLE_TAP, isHapticEnabled)
                    ntpSyncManager.syncIfNeeded(force = true)
                },
                onBack = { currentSubscreen = "main" }
            )
        }
        "notifications" -> {
            NotificationSettingsView(
                config = masterConfig,
                ntpSyncManager = ntpSyncManager,
                isHapticEnabled = isHapticEnabled,
                onSaveEnabled = { enabled ->
                    val res = repository.setNotificationControlsEnabled(enabled)
                    if (res.isFailure) {
                        val err = res.exceptionOrNull()?.localizedMessage ?: "Unknown error"
                        Toast.makeText(context, strings.toastSettingFailed(err), Toast.LENGTH_SHORT).show()
                        false
                    } else {
                        true
                    }
                },
                onBack = { currentSubscreen = "main" }
            )
        }
        "theme" -> {
            ThemeSelectionView(
                selectedThemeMode = selectedThemeMode,
                onSelectTheme = { mode ->
                    val result = repository.setThemeMode(mode)
                    if (result.isSuccess) {
                        val label = getThemeDisplayLabel(mode, strings)
                        Toast.makeText(context, strings.toastThemeUpdated(label), Toast.LENGTH_SHORT).show()
                        currentSubscreen = "main"
                    } else {
                        val err = result.exceptionOrNull()?.localizedMessage ?: "Unknown error"
                        Toast.makeText(context, strings.toastSettingFailed(err), Toast.LENGTH_SHORT).show()
                    }
                },
                onBack = { currentSubscreen = "main" }
            )
        }
        "language" -> {
            LanguageSelectionView(
                selectedLanguageCode = selectedLanguageCode,
                onSelectLanguage = { code ->
                    val result = repository.setLanguageCode(code)
                    if (result.isSuccess) {
                        val newStrings = getAppStrings(code)
                        val label = getLanguageDisplayLabel(code, newStrings)
                        Toast.makeText(context, newStrings.toastLanguageUpdated(label), Toast.LENGTH_SHORT).show()
                        currentSubscreen = "main"
                    } else {
                        val err = result.exceptionOrNull()?.localizedMessage ?: "Unknown error"
                        Toast.makeText(context, strings.toastSettingFailed(err), Toast.LENGTH_SHORT).show()
                    }
                },
                onBack = { currentSubscreen = "main" }
            )
        }
        "timezone" -> {
            TimezoneSelectionView(
                selectedTimezoneMode = selectedTimezoneMode,
                onSelectTimezone = { tzMode ->
                    val result = repository.setTimezoneMode(tzMode)
                    if (result.isSuccess) {
                        val label = formatTimezoneSummaryLabel(tzMode, strings)
                        Toast.makeText(context, strings.toastTimezoneUpdated(label), Toast.LENGTH_SHORT).show()
                        currentSubscreen = "main"
                    } else {
                        val err = result.exceptionOrNull()?.localizedMessage ?: "Unknown error"
                        Toast.makeText(context, strings.toastSettingFailed(err), Toast.LENGTH_SHORT).show()
                    }
                },
                onBack = { currentSubscreen = "main" }
            )
        }
    }
}

@Composable
fun MainSettingsView(
    masterConfig: ClockConfig,
    selectedThemeMode: String,
    selectedLanguageCode: String,
    selectedTimezoneMode: String,
    isHapticEnabled: Boolean,
    onNavigateToTheme: () -> Unit,
    onNavigateToLanguage: () -> Unit,
    onNavigateToTimezone: () -> Unit,
    onNavigateToDisplay: () -> Unit,
    onNavigateToNotifications: () -> Unit,
    onToggleHaptic: (Boolean) -> Unit,
    onBack: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val triggerHaptic = rememberChronosHaptic(isHapticEnabled)

    var hasNotifPermission by remember { mutableStateOf(hasSystemNotificationPermission(context)) }
    var showWidgetPinDialog by remember { mutableStateOf(false) }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotifPermission = hasSystemNotificationPermission(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val appVersionName = remember(context) {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: "1.4.0"
    }

    val pageBg = if (isDark) ChronosSurface else ChronosLightSettingsSurface
    val iconTint = if (isDark) ChronosPrimary else Color(0xFFF97316)
    val footerPrimaryColor = if (isDark) ChronosOnSurfaceVariant.copy(alpha = 0.55f) else Color(0xFF8E929B)
    val footerSecondaryColor = if (isDark) ChronosOnSurfaceVariant.copy(alpha = 0.35f) else Color(0xFFA0A4AD)

    val themeLabel = getThemeDisplayLabel(selectedThemeMode, strings)
    val languageLabel = getLanguageDisplayLabel(selectedLanguageCode, strings)
    val tzLabel = formatTimezoneSummaryLabel(selectedTimezoneMode, strings)
    val displaySummary = remember(
        masterConfig.is24HourFormat,
        masterConfig.isNtpSyncEnabled,
        masterConfig.transparency
    ) {
        val fmt = if (masterConfig.is24HourFormat) "24H" else "12H"
        val opacityPct = (masterConfig.transparency.coerceIn(0.35f, 1.0f) * 100f).roundToInt()
        if (masterConfig.isNtpSyncEnabled) "$fmt • NTP • $opacityPct%" else "$fmt • $opacityPct%"
    }

    Scaffold(
        containerColor = pageBg,
        topBar = {
            SettingsTopBar(
                title = strings.settingsTitle,
                onBack = onBack
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(pageBg)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Main Settings Cards Group (Stitch Screen 16 Dark / Screen 7 Light)
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Card 1: Theme
                TactileSettingCard(
                    iconComposable = { ThemeIcon(tint = iconTint) },
                    title = strings.settingThemeTitle,
                    subtitle = strings.settingThemeSubtitle,
                    value = themeLabel,
                    onClick = {
                        triggerHaptic(HapticCue.SUBTLE_TAP)
                        onNavigateToTheme()
                    }
                )

                // Card 2: Language
                TactileSettingCard(
                    iconComposable = { LanguageIcon(tint = iconTint) },
                    title = strings.settingLanguageTitle,
                    subtitle = strings.settingLanguageSubtitle,
                    value = languageLabel,
                    onClick = {
                        triggerHaptic(HapticCue.SUBTLE_TAP)
                        onNavigateToLanguage()
                    }
                )

                // Card 3: Timezone
                TactileSettingCard(
                    iconComposable = { TimezoneIcon(tint = iconTint) },
                    title = strings.settingTimezoneTitle,
                    subtitle = strings.settingTimezoneSubtitle,
                    value = tzLabel,
                    onClick = {
                        triggerHaptic(HapticCue.SUBTLE_TAP)
                        onNavigateToTimezone()
                    }
                )

                // Card 4: Display & Overlay (24H, Centiseconds, Scale, Opacity, Lock)
                TactileSettingCard(
                    iconComposable = { DisplayTuneIcon(tint = iconTint) },
                    title = strings.settingDisplayTitle,
                    subtitle = strings.settingDisplaySubtitle,
                    value = displaySummary,
                    onClick = {
                        triggerHaptic(HapticCue.SUBTLE_TAP)
                        onNavigateToDisplay()
                    }
                )

                // Card 5: Notification Bar Controls (explains purpose & requests permission only when user opts in)
                val notifSummary = if (masterConfig.isNotificationControlsEnabled && hasNotifPermission) {
                    strings.notifStatusEnabled
                } else {
                    strings.notifStatusDisabled
                }
                TactileSettingCard(
                    iconComposable = { NotificationBellIcon(tint = iconTint) },
                    title = strings.settingNotificationTitle,
                    subtitle = strings.settingNotificationSubtitle,
                    value = notifSummary,
                    onClick = {
                        triggerHaptic(HapticCue.SUBTLE_TAP)
                        onNavigateToNotifications()
                    }
                )

                // Card 6: Haptic Feedback Toggle
                TactileSettingToggleCard(
                    iconComposable = { HapticIcon(tint = iconTint) },
                    title = strings.settingHapticTitle,
                    subtitle = strings.settingHapticSubtitle,
                    checked = isHapticEnabled,
                    onCheckedChange = onToggleHaptic
                )

                // Card 7: Desktop Widget Management & Pin to Home Screen
                TactileSettingCard(
                    iconComposable = { WidgetGridIcon(tint = iconTint) },
                    title = strings.settingWidgetTitle,
                    subtitle = strings.settingWidgetSubtitle,
                    value = "Pin",
                    onClick = {
                        triggerHaptic(HapticCue.SUBTLE_TAP)
                        showWidgetPinDialog = true
                    }
                )
            }

            if (showWidgetPinDialog) {
                ChronosWidgetPinDialog(
                    onDismiss = { showWidgetPinDialog = false },
                    onPinWidget = {
                        triggerHaptic(HapticCue.SUBTLE_TAP)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            val appWidgetManager = android.appwidget.AppWidgetManager.getInstance(context)
                            val myProvider = android.content.ComponentName(context, com.floating.clock.widget.ChronosClockWidgetReceiver::class.java)
                            if (appWidgetManager.isRequestPinAppWidgetSupported) {
                                appWidgetManager.requestPinAppWidget(myProvider, null, null)
                                Toast.makeText(context, strings.widgetPinSuccessToast, Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, strings.widgetManualInstruction, Toast.LENGTH_LONG).show()
                            }
                        } else {
                            Toast.makeText(context, strings.widgetManualInstruction, Toast.LENGTH_LONG).show()
                        }
                        showWidgetPinDialog = false
                    }
                )
            }

            // Soft Mechanical Footer Info Card (Exact match to Stitch Screen 16 & Screen 7)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "FLOATING CLOCK PRO",
                    fontFamily = JetBrainsMono,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.5.sp,
                    color = footerPrimaryColor,
                    letterSpacing = 2.sp
                )
                Text(
                    text = "v$appVersionName",
                    fontFamily = JetBrainsMono,
                    fontSize = 10.5.sp,
                    color = footerSecondaryColor,
                    letterSpacing = 1.sp
                )
            }
        }
    }
}

@Composable
fun SettingsTopBar(
    title: String,
    onBack: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val triggerHaptic = rememberChronosHaptic(LocalHapticEnabled.current)
    val barBg = if (isDark) ChronosSurface.copy(alpha = 0.95f) else ChronosLightSettingsSurface.copy(alpha = 0.95f)
    val btnBg = if (isDark) ChronosSurfaceContainerHigh else Color.White
    val btnBorder = if (isDark) Color.White.copy(alpha = 0.08f) else Color(0xFFE2E5EC)
    val titleColor = if (isDark) ChronosOnSurface else Color(0xFF1A1B1F)

    Surface(
        color = barBg,
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Beveled Back Button (w-11 h-11)
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .shadow(
                        elevation = if (isDark) 4.dp else 3.dp,
                        shape = RoundedCornerShape(8.dp),
                        ambientColor = if (isDark) Color.Black else Color.Black.copy(alpha = 0.35f),
                        spotColor = if (isDark) Color.Black else Color.Black.copy(alpha = 0.25f)
                    )
                    .clip(RoundedCornerShape(8.dp))
                    .background(btnBg)
                    .border(
                        width = 1.dp,
                        color = btnBorder,
                        shape = RoundedCornerShape(8.dp)
                    )
                    .clickable {
                        triggerHaptic(HapticCue.SUBTLE_TAP)
                        onBack()
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = titleColor,
                    modifier = Modifier.size(20.dp)
                )
            }

            Text(
                text = title,
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                color = titleColor,
                letterSpacing = (-0.5).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun TactileSettingCard(
    iconComposable: @Composable () -> Unit,
    title: String,
    subtitle: String,
    value: String,
    onClick: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale = if (isPressed) 0.98f else 1f

    val cardBg = if (isDark) ChronosSurfaceContainer else Color.White
    val cardBorder = if (isDark) Color.White.copy(alpha = 0.07f) else Color(0xFFE4E7EE)
    val iconBoxBg = if (isDark) ChronosSurfaceContainerHigh else Color(0xFFEDEEF2)
    val iconBoxBorder = if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.04f)
    val titleColor = if (isDark) ChronosOnSurface else Color(0xFF1A1B1F)
    val subtitleColor = if (isDark) ChronosOnSurfaceVariant else Color(0xFF5A5D64)
    val valueColor = if (isDark) ChronosOnSurfaceVariant else Color(0xFF5A5D64)
    val chevronColor = if (isDark) ChronosOnSurfaceVariant.copy(alpha = 0.7f) else Color(0xFF8E929B)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .scale(scale)
            .shadow(
                elevation = if (isDark) 8.dp else 4.dp,
                shape = RoundedCornerShape(12.dp),
                ambientColor = if (isDark) Color.Black else Color.Black.copy(alpha = 0.25f),
                spotColor = if (isDark) Color.Black else Color.Black.copy(alpha = 0.20f)
            )
            .clip(RoundedCornerShape(12.dp))
            .background(cardBg)
            .border(
                width = 1.dp,
                color = cardBorder,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Square Icon Box
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(iconBoxBg)
                        .border(
                            width = 1.dp,
                            color = iconBoxBorder,
                            shape = RoundedCornerShape(8.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    iconComposable()
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.sp,
                        color = titleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        fontSize = 12.sp,
                        color = subtitleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = value,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.sp,
                    color = valueColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = chevronColor,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
fun TactileSettingToggleCard(
    iconComposable: @Composable () -> Unit,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale = if (isPressed) 0.98f else 1f

    val cardBg = if (isDark) ChronosSurfaceContainer else Color.White
    val cardBorder = if (isDark) Color.White.copy(alpha = 0.07f) else Color(0xFFE4E7EE)
    val iconBoxBg = if (isDark) ChronosSurfaceContainerHigh else Color(0xFFEDEEF2)
    val iconBoxBorder = if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.04f)
    val titleColor = if (isDark) ChronosOnSurface else Color(0xFF1A1B1F)
    val subtitleColor = if (isDark) ChronosOnSurfaceVariant else Color(0xFF5A5D64)

    val trackBg by animateColorAsState(
        targetValue = when {
            checked && isDark -> ChronosPrimaryContainer.copy(alpha = 0.28f)
            checked -> Color(0xFFF97316).copy(alpha = 0.22f)
            isDark -> ChronosSurfaceContainerLowest
            else -> Color(0xFFE5E7ED)
        },
        label = "toggle_track_bg"
    )
    val trackBorder by animateColorAsState(
        targetValue = when {
            checked && isDark -> ChronosPrimary.copy(alpha = 0.65f)
            checked -> Color(0xFFF97316).copy(alpha = 0.65f)
            isDark -> Color.White.copy(alpha = 0.08f)
            else -> Color.Black.copy(alpha = 0.08f)
        },
        label = "toggle_track_border"
    )
    val thumbColor by animateColorAsState(
        targetValue = when {
            checked && isDark -> ChronosPrimary
            checked -> Color(0xFFF97316)
            isDark -> Color(0xFF6B7280)
            else -> Color.White
        },
        label = "toggle_thumb_color"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 22.dp else 0.dp,
        animationSpec = spring(
            dampingRatio = 0.65f,
            stiffness = Spring.StiffnessMedium
        ),
        label = "toggle_thumb_offset"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .scale(scale)
            .shadow(
                elevation = if (isDark) 8.dp else 4.dp,
                shape = RoundedCornerShape(12.dp),
                ambientColor = if (isDark) Color.Black else Color.Black.copy(alpha = 0.25f),
                spotColor = if (isDark) Color.Black else Color.Black.copy(alpha = 0.20f)
            )
            .clip(RoundedCornerShape(12.dp))
            .background(cardBg)
            .border(
                width = 1.dp,
                color = cardBorder,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = { onCheckedChange(!checked) }
            )
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(iconBoxBg)
                        .border(
                            width = 1.dp,
                            color = iconBoxBorder,
                            shape = RoundedCornerShape(8.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    iconComposable()
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.sp,
                        color = titleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        fontSize = 12.sp,
                        color = subtitleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Recessed Mechanical Toggle Track (48dp x 26dp)
            Box(
                modifier = Modifier
                    .size(width = 48.dp, height = 26.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(trackBg)
                    .border(1.dp, trackBorder, RoundedCornerShape(999.dp))
                    .padding(3.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Box(
                    modifier = Modifier
                        .offset(x = thumbOffset)
                        .size(20.dp)
                        .shadow(
                            elevation = if (checked) 6.dp else 3.dp,
                            shape = CircleShape,
                            spotColor = if (checked) thumbColor else Color.Black
                        )
                        .clip(CircleShape)
                        .background(thumbColor)
                )
            }
        }
    }
}

// -------------------------------------------------------------
// Screen 6 (Dark) & Screen 5 (Light): Theme Selection
// No bottom subtitles on secondary items!
// -------------------------------------------------------------
@Composable
fun ThemeSelectionView(
    selectedThemeMode: String,
    onSelectTheme: (String) -> Unit,
    onBack: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val strings = LocalAppStrings.current
    val pageBg = if (isDark) ChronosSurface else ChronosLightSettingsSurface
    val swatchOuterBg = if (isDark) ChronosSurfaceContainerLowest else Color(0xFFE4E6EB)
    val swatchOuterBorder = if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.06f)

    Scaffold(
        containerColor = pageBg,
        topBar = {
            SettingsTopBar(
                title = strings.settingThemeTitle,
                onBack = onBack
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(pageBg)
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Option 1: Follow System
            ThemeSelectionCard(
                title = strings.followSystem,
                isSelected = selectedThemeMode == "system",
                onClick = { onSelectTheme("system") },
                previewSwatch = {
                    // Dual Substrate Split Swatch (56dp x 44dp matching Stitch)
                    Box(
                        modifier = Modifier
                            .size(width = 56.dp, height = 44.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(swatchOuterBg)
                            .border(1.dp, swatchOuterBorder, RoundedCornerShape(8.dp))
                            .padding(3.5.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(5.dp))
                        ) {
                            // Dark Half
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .background(Color(0xFF282A30)),
                                contentAlignment = Alignment.Center
                            ) {
                                MoonIcon(
                                    tint = ChronosPrimary,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                            // Light Half
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .background(Color(0xFFD6D8DC)),
                                contentAlignment = Alignment.Center
                            ) {
                                SunIcon(
                                    tint = if (isDark) Color(0xFF482900) else Color(0xFFEA580C),
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }
                    }
                }
            )

            // Option 2: Dark Mode
            ThemeSelectionCard(
                title = strings.themeDark,
                isSelected = selectedThemeMode == "dark",
                onClick = { onSelectTheme("dark") },
                previewSwatch = {
                    // Tactile Obsidian Swatch
                    Box(
                        modifier = Modifier
                            .size(width = 56.dp, height = 44.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF0D0E11))
                            .border(1.dp, swatchOuterBorder, RoundedCornerShape(8.dp))
                            .padding(4.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(0xFF25262B))
                                .padding(5.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                MoonIcon(
                                    tint = ChronosPrimary,
                                    modifier = Modifier.size(12.dp)
                                )
                                Box(
                                    modifier = Modifier
                                        .size(5.dp)
                                        .clip(CircleShape)
                                        .background(ChronosAmberFilament)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(Color(0xFF0D0E11))
                                    .padding(horizontal = 2.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(width = 12.dp, height = 2.5.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(ChronosPrimary.copy(alpha = 0.55f))
                                )
                            }
                        }
                    }
                }
            )

            // Option 3: Light Mode
            ThemeSelectionCard(
                title = strings.themeLight,
                isSelected = selectedThemeMode == "light",
                onClick = { onSelectTheme("light") },
                previewSwatch = {
                    // Ceramic White Plate Swatch
                    Box(
                        modifier = Modifier
                            .size(width = 56.dp, height = 44.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(swatchOuterBg)
                            .border(1.dp, swatchOuterBorder, RoundedCornerShape(8.dp))
                            .padding(4.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(0xFFE8E9EC))
                                .padding(5.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SunIcon(
                                    tint = Color(0xFFF97316),
                                    modifier = Modifier.size(12.dp)
                                )
                                Box(
                                    modifier = Modifier
                                        .size(5.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFF97316))
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(Color(0xFFC9CBD1))
                                    .padding(horizontal = 2.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(width = 12.dp, height = 2.5.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(Color(0xFF673D00).copy(alpha = 0.4f))
                                )
                            }
                        }
                    }
                }
            )
        }
    }
}

@Composable
fun ThemeSelectionCard(
    title: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    previewSwatch: @Composable () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val triggerHaptic = rememberChronosHaptic(LocalHapticEnabled.current)
    val cardBg = when {
        isDark && isSelected -> ChronosSurfaceContainerHigh
        isDark -> ChronosSurfaceContainer
        isSelected -> Color.White
        else -> Color.White.copy(alpha = 0.92f)
    }
    val cardBorder = when {
        isDark && isSelected -> ChronosPrimaryContainer.copy(alpha = 0.55f)
        isDark -> Color.White.copy(alpha = 0.08f)
        isSelected -> Color(0xFFF97316).copy(alpha = 0.55f)
        else -> Color(0xFFE2E5EC)
    }
    val radioWellBg = if (isDark) ChronosSurfaceContainerLowest else Color(0xFFE4E6EB)
    val radioWellBorder = if (isDark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.06f)
    val pipColor = if (isDark) ChronosPrimaryContainer else Color(0xFFF97316)
    val titleColor = if (isDark) ChronosOnSurface else Color(0xFF1A1B1F)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(
                elevation = if (isSelected) (if (isDark) 8.dp else 5.dp) else (if (isDark) 4.dp else 2.dp),
                shape = RoundedCornerShape(12.dp),
                ambientColor = if (isDark) Color.Black else Color.Black.copy(alpha = 0.25f),
                spotColor = if (isSelected && !isDark) Color(0xFFF97316).copy(alpha = 0.25f) else Color.Black.copy(alpha = 0.25f)
            )
            .clip(RoundedCornerShape(12.dp))
            .background(cardBg)
            .border(
                width = 1.dp,
                color = cardBorder,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable {
                triggerHaptic(HapticCue.SELECTION)
                onClick()
            }
            .padding(horizontal = 16.dp, vertical = 15.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.weight(1f)
            ) {
                // Recessed Radio Well (28dp)
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(radioWellBg)
                        .border(1.dp, radioWellBorder, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(pipColor)
                                .shadow(8.dp, CircleShape, spotColor = pipColor)
                        )
                    }
                }

                Text(
                    text = title,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp,
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            previewSwatch()
        }
    }
}

// -------------------------------------------------------------
// Screen 9 (Dark) & Screen 2 (Light): Language Selection
// Only "Follow System" has a bottom subtitle; individual languages have NO subtitle!
// -------------------------------------------------------------
@Composable
fun LanguageSelectionView(
    selectedLanguageCode: String,
    onSelectLanguage: (String) -> Unit,
    onBack: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val strings = LocalAppStrings.current
    var searchQuery by remember { mutableStateOf("") }

    val pageBg = if (isDark) ChronosSurface else ChronosLightSettingsSurface
    val searchBg = if (isDark) ChronosSurfaceContainerLowest else Color(0xFFE6E8EF)
    val searchBorder = if (isDark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.05f)
    val searchIconTint = if (isDark) ChronosOutline else Color(0xFF7B7F87)
    val searchPlaceholderColor = if (isDark) ChronosOutlineVariant else Color(0xFF8E929B)
    val searchTextColor = if (isDark) ChronosOnSurface else Color(0xFF1A1B1F)

    val filteredLanguages = remember(searchQuery, strings) {
        if (searchQuery.isBlank()) {
            SupportedLanguageOptions
        } else {
            SupportedLanguageOptions.filter { option ->
                val displayTitle = if (option.isSystemDefault) strings.followSystem else option.nativeName
                displayTitle.contains(searchQuery, ignoreCase = true) ||
                    option.nativeName.contains(searchQuery, ignoreCase = true) ||
                    option.searchKeywords.contains(searchQuery, ignoreCase = true)
            }
        }
    }

    Scaffold(
        containerColor = pageBg,
        topBar = {
            SettingsTopBar(
                title = strings.settingLanguageTitle,
                onBack = onBack
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(pageBg)
                .padding(horizontal = 16.dp)
        ) {
            // Search Module: Recessed Machined Slot (Screen 9 Dark / Screen 2 Light)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp)
                    .height(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(searchBg)
                    .border(1.dp, searchBorder, RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = searchIconTint,
                        modifier = Modifier.size(20.dp)
                    )

                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        textStyle = TextStyle(
                            color = searchTextColor,
                            fontSize = 14.sp,
                            fontFamily = FontFamily.SansSerif
                        ),
                        cursorBrush = SolidColor(if (isDark) ChronosPrimary else Color(0xFFF97316)),
                        decorationBox = { innerTextField ->
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = strings.languageSearchPlaceholder,
                                    color = searchPlaceholderColor,
                                    fontSize = 14.sp
                                )
                            }
                            innerTextField()
                        }
                    )

                    if (searchQuery.isNotEmpty()) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Clear",
                            tint = searchIconTint,
                            modifier = Modifier
                                .size(18.dp)
                                .clickable { searchQuery = "" }
                        )
                    }
                }
            }

            // Language Options List
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                items(filteredLanguages, key = { it.code }) { option ->
                    val isSelected = selectedLanguageCode == option.code
                    val displayTitle = if (option.isSystemDefault) strings.followSystem else option.nativeName

                    val cardBg = when {
                        isDark && isSelected -> ChronosSurfaceContainerHigh
                        isDark -> ChronosSurfaceContainer
                        isSelected -> Color.White
                        else -> Color.White.copy(alpha = 0.92f)
                    }
                    val cardBorder = when {
                        isDark && isSelected -> ChronosPrimaryContainer.copy(alpha = 0.45f)
                        isDark -> Color.White.copy(alpha = 0.06f)
                        isSelected -> Color(0xFFF97316).copy(alpha = 0.50f)
                        else -> Color(0xFFE4E7EE)
                    }
                    val titleColor = when {
                        isDark && isSelected -> ChronosPrimary
                        isDark -> ChronosOnSurface
                        isSelected -> Color(0xFFEA580C)
                        else -> Color(0xFF1A1B1F)
                    }
                    val subtitleColor = if (isDark) ChronosOnSurfaceVariant else Color(0xFF686B73)
                    val radioWellBg = if (isDark) ChronosSurfaceContainerLowest else Color(0xFFE5E7ED)
                    val radioWellBorder = if (isDark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.06f)
                    val pipColor = if (isDark) ChronosPrimary else Color(0xFFF97316)

                    val triggerHaptic = rememberChronosHaptic(LocalHapticEnabled.current)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .shadow(
                                elevation = if (isSelected) (if (isDark) 6.dp else 4.dp) else (if (isDark) 3.dp else 2.dp),
                                shape = RoundedCornerShape(12.dp),
                                ambientColor = if (isDark) Color.Black else Color.Black.copy(alpha = 0.22f)
                            )
                            .clip(RoundedCornerShape(12.dp))
                            .background(cardBg)
                            .border(
                                width = 1.dp,
                                color = cardBorder,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable {
                                triggerHaptic(HapticCue.SELECTION)
                                onSelectLanguage(option.code)
                            }
                            .padding(horizontal = 16.dp, vertical = if (option.isSystemDefault) 14.dp else 16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = displayTitle,
                                    fontFamily = FontFamily.SansSerif,
                                    fontWeight = if (isSelected || option.isSystemDefault) FontWeight.SemiBold else FontWeight.Medium,
                                    fontSize = 15.5.sp,
                                    color = titleColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                // Only Follow System has a bottom subtitle (matching Stitch Screen 9 & Screen 2)
                                if (option.isSystemDefault) {
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = strings.languageFollowSystemSubtitle,
                                        fontSize = 12.sp,
                                        color = subtitleColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            // Radio Well
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(radioWellBg)
                                    .border(1.dp, radioWellBorder, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSelected) {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(pipColor)
                                            .shadow(8.dp, CircleShape, spotColor = pipColor)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// -------------------------------------------------------------
// Screen 11 (Dark) & Screen 1 (Light): Timezone Selection
// "SYSTEM DEFAULT" section + "STANDARD HUBS" section (spaces instead of underscores,
// recessed UTC+XX:00 badge on the right, NO bottom subtitles on hub items!)
// -------------------------------------------------------------
@Composable
fun TimezoneSelectionView(
    selectedTimezoneMode: String,
    onSelectTimezone: (String) -> Unit,
    onBack: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val strings = LocalAppStrings.current
    var searchQuery by remember { mutableStateOf("") }

    val pageBg = if (isDark) ChronosSurface else ChronosLightSettingsSurface
    val searchBg = if (isDark) ChronosSurfaceContainerLowest else Color(0xFFE6E8EF)
    val searchBorder = if (isDark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.05f)
    val searchIconTint = if (isDark) ChronosOutline else Color(0xFF7B7F87)
    val searchPlaceholderColor = if (isDark) ChronosOutlineVariant else Color(0xFF8E929B)
    val searchTextColor = if (isDark) ChronosOnSurface else Color(0xFF1A1B1F)
    val sectionHeaderColor = if (isDark) ChronosOutline else Color(0xFF71757F)

    val showSystemDefault = remember(searchQuery, strings) {
        searchQuery.isBlank() ||
            strings.followSystem.contains(searchQuery, ignoreCase = true) ||
            "follow system local default".contains(searchQuery, ignoreCase = true)
    }

    val filteredHubs = remember(searchQuery) {
        if (searchQuery.isBlank()) {
            StandardTimezoneHubs
        } else {
            StandardTimezoneHubs.filter { hub ->
                hub.displayName.contains(searchQuery, ignoreCase = true) ||
                    hub.utcBadge.contains(searchQuery, ignoreCase = true) ||
                    hub.searchKeywords.contains(searchQuery, ignoreCase = true)
            }
        }
    }

    Scaffold(
        containerColor = pageBg,
        topBar = {
            SettingsTopBar(
                title = strings.settingTimezoneTitle,
                onBack = onBack
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(pageBg)
                .padding(horizontal = 16.dp)
        ) {
            // Search Bar (Screen 11 Dark / Screen 1 Light)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp)
                    .height(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(searchBg)
                    .border(1.dp, searchBorder, RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = searchIconTint,
                        modifier = Modifier.size(20.dp)
                    )

                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        textStyle = TextStyle(
                            color = searchTextColor,
                            fontSize = 14.sp,
                            fontFamily = FontFamily.SansSerif
                        ),
                        cursorBrush = SolidColor(if (isDark) ChronosPrimary else Color(0xFFF97316)),
                        decorationBox = { innerTextField ->
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = strings.timezoneSearchPlaceholder,
                                    color = searchPlaceholderColor,
                                    fontSize = 14.sp
                                )
                            }
                            innerTextField()
                        }
                    )

                    if (searchQuery.isNotEmpty()) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Clear",
                            tint = searchIconTint,
                            modifier = Modifier
                                .size(18.dp)
                                .clickable { searchQuery = "" }
                        )
                    }
                }
            }

            // Timezones List with Section Headers matching Stitch Screen 11 & Screen 1
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                if (showSystemDefault) {
                    item(key = "header_system_default") {
                        Text(
                            text = strings.timezoneSystemDefaultSection,
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp,
                            color = sectionHeaderColor,
                            letterSpacing = 1.6.sp,
                            modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 2.dp)
                        )
                    }

                    item(key = "item_system_default") {
                        val isSelected = selectedTimezoneMode == "system"
                        val cardBg = when {
                            isDark && isSelected -> ChronosSurfaceContainerHigh
                            isDark -> ChronosSurfaceContainer
                            isSelected -> Color.White
                            else -> Color.White.copy(alpha = 0.92f)
                        }
                        val cardBorder = when {
                            isDark && isSelected -> ChronosPrimaryContainer.copy(alpha = 0.50f)
                            isDark -> Color.White.copy(alpha = 0.06f)
                            isSelected -> Color(0xFFF97316).copy(alpha = 0.55f)
                            else -> Color(0xFFE4E7EE)
                        }
                        val titleColor = if (isDark) ChronosOnSurface else Color(0xFF1A1B1F)
                        val subtitleColor = if (isDark) ChronosOnSurfaceVariant else Color(0xFF686B73)
                        val radioWellBg = if (isDark) ChronosSurfaceContainerLowest else Color(0xFFE5E7ED)
                        val radioWellBorder = if (isDark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.06f)
                        val pipColor = if (isDark) ChronosPrimaryContainer else Color(0xFFF97316)

                        val triggerHaptic = rememberChronosHaptic(LocalHapticEnabled.current)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .shadow(
                                    elevation = if (isSelected) (if (isDark) 6.dp else 4.dp) else (if (isDark) 3.dp else 2.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    ambientColor = if (isDark) Color.Black else Color.Black.copy(alpha = 0.22f)
                                )
                                .clip(RoundedCornerShape(12.dp))
                                .background(cardBg)
                                .border(1.dp, cardBorder, RoundedCornerShape(12.dp))
                                .clickable {
                                    triggerHaptic(HapticCue.SELECTION)
                                    onSelectTimezone("system")
                                }
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    // Left Radio Well
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(CircleShape)
                                            .background(radioWellBg)
                                            .border(1.dp, radioWellBorder, CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isSelected) {
                                            Box(
                                                modifier = Modifier
                                                    .size(11.dp)
                                                    .clip(CircleShape)
                                                    .background(pipColor)
                                                    .shadow(8.dp, CircleShape, spotColor = pipColor)
                                            )
                                        }
                                    }

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = strings.followSystem,
                                            fontFamily = FontFamily.SansSerif,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.5.sp,
                                            color = titleColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = strings.timezoneFollowSystemSubtitle,
                                            fontSize = 12.sp,
                                            color = subtitleColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = if (isDark) ChronosPrimary else Color(0xFFF97316),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                if (filteredHubs.isNotEmpty()) {
                    item(key = "header_standard_hubs") {
                        Text(
                            text = strings.timezoneStandardHubsSection,
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp,
                            color = sectionHeaderColor,
                            letterSpacing = 1.6.sp,
                            modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 2.dp)
                        )
                    }

                    items(filteredHubs, key = { it.id }) { hub ->
                        val isSelected = selectedTimezoneMode.equals(hub.id, ignoreCase = true)
                        val cardBg = when {
                            isDark && isSelected -> ChronosSurfaceContainerHigh
                            isDark -> ChronosSurfaceContainer
                            isSelected -> Color.White
                            else -> Color.White.copy(alpha = 0.92f)
                        }
                        val cardBorder = when {
                            isDark && isSelected -> ChronosPrimaryContainer.copy(alpha = 0.50f)
                            isDark -> Color.White.copy(alpha = 0.06f)
                            isSelected -> Color(0xFFF97316).copy(alpha = 0.55f)
                            else -> Color(0xFFE4E7EE)
                        }
                        val titleColor = if (isDark) ChronosOnSurface else Color(0xFF1A1B1F)
                        val radioWellBg = if (isDark) ChronosSurfaceContainerLowest else Color(0xFFE5E7ED)
                        val radioWellBorder = if (isDark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.06f)
                        val pipColor = if (isDark) ChronosPrimaryContainer else Color(0xFFF97316)

                        val badgeBg = if (isDark) ChronosSurfaceContainerLowest else Color(0xFFE7E9EF)
                        val badgeBorder = if (isDark) Color.White.copy(alpha = 0.05f) else Color.Black.copy(alpha = 0.05f)
                        val badgeTextColor = if (isDark) ChronosOnSurfaceVariant else Color(0xFF5A5D64)

                        val triggerHaptic = rememberChronosHaptic(LocalHapticEnabled.current)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .shadow(
                                    elevation = if (isSelected) (if (isDark) 6.dp else 4.dp) else (if (isDark) 3.dp else 2.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    ambientColor = if (isDark) Color.Black else Color.Black.copy(alpha = 0.22f)
                                )
                                .clip(RoundedCornerShape(12.dp))
                                .background(cardBg)
                                .border(1.dp, cardBorder, RoundedCornerShape(12.dp))
                                .clickable {
                                    triggerHaptic(HapticCue.SELECTION)
                                    onSelectTimezone(hub.id)
                                }
                                .padding(horizontal = 16.dp, vertical = 15.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    // Left Radio Well
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(CircleShape)
                                            .background(radioWellBg)
                                            .border(1.dp, radioWellBorder, CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isSelected) {
                                            Box(
                                                modifier = Modifier
                                                    .size(11.dp)
                                                    .clip(CircleShape)
                                                    .background(pipColor)
                                                    .shadow(8.dp, CircleShape, spotColor = pipColor)
                                            )
                                        }
                                    }

                                    // Clean Display Name without underscores and NO bottom subtitle
                                    Text(
                                        text = hub.displayName,
                                        fontFamily = FontFamily.SansSerif,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 15.5.sp,
                                        color = titleColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                // Right Recessed UTC Badge (e.g. "UTC+08:00")
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(badgeBg)
                                        .border(1.dp, badgeBorder, RoundedCornerShape(6.dp))
                                        .padding(horizontal = 10.dp, vertical = 5.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = hub.utcBadge,
                                        fontFamily = JetBrainsMono,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 11.5.sp,
                                        color = badgeTextColor
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun OverlayDisplayView(
    config: ClockConfig,
    ntpSyncManager: NtpTimeSyncManager,
    onToggle24Hour: (Boolean) -> Unit,
    onToggleCentiseconds: (Boolean) -> Unit,
    onSelectScale: (Float) -> Unit,
    onChangeOpacity: (Float) -> Unit,
    onToggleLock: (Boolean) -> Unit,
    onToggleNtp: (Boolean) -> Unit,
    onSyncNtpNow: () -> Unit,
    onBack: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val strings = LocalAppStrings.current
    val triggerHaptic = rememberChronosHaptic(LocalHapticEnabled.current)
    val ntpState by ntpSyncManager.syncState.collectAsState()

    val pageBg = if (isDark) ChronosSurface else ChronosLightSettingsSurface
    val cardBg = if (isDark) ChronosSurfaceContainer else Color.White
    val cardBorder = if (isDark) Color.White.copy(alpha = 0.07f) else Color(0xFFE4E7EE)
    val iconTint = if (isDark) ChronosPrimary else Color(0xFFF97316)
    val titleColor = if (isDark) ChronosOnSurface else Color(0xFF1A1B1F)
    val subtitleColor = if (isDark) ChronosOnSurfaceVariant else Color(0xFF5A5D64)
    val wellBg = if (isDark) ChronosSurfaceContainerLowest else Color(0xFFE7E9EF)
    val wellBorder = if (isDark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.05f)
    val accentColor = if (isDark) ChronosPrimary else Color(0xFFF97316)
    val emeraldColor = if (isDark) ChronosEmeraldLaser else Color(0xFF059669)

    var opacityDraft by remember(config.transparency) {
        mutableStateOf(config.transparency.coerceIn(0.35f, 1.0f))
    }
    var lastTickStep by remember { mutableStateOf((opacityDraft * 20f).roundToInt()) }

    val scalePresets = listOf(
        0.80f to strings.sizeCompact,
        1.00f to strings.sizeStandard,
        1.20f to strings.sizeLarge
    )

    Scaffold(
        containerColor = pageBg,
        topBar = {
            SettingsTopBar(
                title = strings.settingDisplayTitle,
                onBack = onBack
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(pageBg)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. NTP Millisecond Sync Calibration Toggle + Live Status Card
            TactileSettingToggleCard(
                iconComposable = { TimezoneIcon(tint = iconTint) },
                title = strings.settingNtpTitle,
                subtitle = strings.settingNtpSubtitle,
                checked = config.isNtpSyncEnabled,
                onCheckedChange = onToggleNtp
            )

            if (config.isNtpSyncEnabled) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(
                            elevation = if (isDark) 6.dp else 3.dp,
                            shape = RoundedCornerShape(12.dp),
                            ambientColor = if (isDark) Color.Black else Color.Black.copy(alpha = 0.20f)
                        )
                        .clip(RoundedCornerShape(12.dp))
                        .background(cardBg)
                        .border(1.dp, cardBorder, RoundedCornerShape(12.dp))
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f).padding(end = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            val offsetStr = if (ntpState.status == NtpSyncStatus.SYNCED || ntpState.hasCachedOffset) {
                                ntpSyncManager.formatSignedOffset(ntpState.offsetMs)
                            } else {
                                "--"
                            }
                            val accStr = if (ntpState.status == NtpSyncStatus.SYNCED || ntpState.hasCachedOffset) {
                                "±${ntpState.accuracyMs}ms"
                            } else {
                                "--"
                            }
                            val serverStr = ntpState.serverHost.ifBlank { "--" }

                            Text(
                                text = "${strings.ntpDetailOffset}: $offsetStr  •  ${strings.ntpDetailAccuracy}: $accStr",
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.5.sp,
                                color = if (ntpState.status == NtpSyncStatus.SYNCING) accentColor else emeraldColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${strings.ntpDetailServer}: $serverStr",
                                fontFamily = JetBrainsMono,
                                fontSize = 10.5.sp,
                                color = subtitleColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(wellBg)
                                .border(1.dp, accentColor.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                                .clickable(
                                    enabled = ntpState.status != NtpSyncStatus.SYNCING,
                                    onClick = onSyncNtpNow
                                )
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (ntpState.status == NtpSyncStatus.SYNCING) strings.ntpStatusSyncing else strings.ntpSyncNowBtn,
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.sp,
                                color = accentColor,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // 2. 24-Hour Format Toggle
            TactileSettingToggleCard(
                iconComposable = { TimezoneIcon(tint = iconTint) },
                title = strings.setting24HourTitle,
                subtitle = strings.setting24HourSubtitle,
                checked = config.is24HourFormat,
                onCheckedChange = onToggle24Hour
            )

            // 3. Show Centiseconds Toggle
            TactileSettingToggleCard(
                iconComposable = { DisplayTuneIcon(tint = iconTint) },
                title = strings.settingCentisecondsTitle,
                subtitle = strings.settingCentisecondsSubtitle,
                checked = config.showCentiseconds,
                onCheckedChange = onToggleCentiseconds
            )

            // 4. Floating Window Size Segmented Control
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(
                        elevation = if (isDark) 8.dp else 4.dp,
                        shape = RoundedCornerShape(12.dp),
                        ambientColor = if (isDark) Color.Black else Color.Black.copy(alpha = 0.25f),
                        spotColor = if (isDark) Color.Black else Color.Black.copy(alpha = 0.20f)
                    )
                    .clip(RoundedCornerShape(12.dp))
                    .background(cardBg)
                    .border(1.dp, cardBorder, RoundedCornerShape(12.dp))
                    .padding(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.settingOverlaySizeTitle,
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 16.sp,
                            color = titleColor
                        )
                        Text(
                            text = "${(config.overlayScale * 100f).roundToInt()}%",
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp,
                            color = accentColor
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(wellBg)
                            .border(1.dp, wellBorder, RoundedCornerShape(10.dp))
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        scalePresets.forEach { (presetScale, label) ->
                            val isSelected = kotlin.math.abs(config.overlayScale - presetScale) < 0.05f
                            val pillBg = when {
                                isSelected && isDark -> ChronosSurfaceContainerHigh
                                isSelected -> Color.White
                                else -> Color.Transparent
                            }
                            val pillBorder = when {
                                isSelected && isDark -> ChronosPrimaryContainer.copy(alpha = 0.55f)
                                isSelected -> Color(0xFFF97316).copy(alpha = 0.50f)
                                else -> Color.Transparent
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(pillBg)
                                    .border(1.dp, pillBorder, RoundedCornerShape(8.dp))
                                    .clickable { onSelectScale(presetScale) }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    fontFamily = FontFamily.SansSerif,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 13.sp,
                                    color = if (isSelected) accentColor else subtitleColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // 5. Floating Window Opacity Slider
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(
                        elevation = if (isDark) 8.dp else 4.dp,
                        shape = RoundedCornerShape(12.dp),
                        ambientColor = if (isDark) Color.Black else Color.Black.copy(alpha = 0.25f),
                        spotColor = if (isDark) Color.Black else Color.Black.copy(alpha = 0.20f)
                    )
                    .clip(RoundedCornerShape(12.dp))
                    .background(cardBg)
                    .border(1.dp, cardBorder, RoundedCornerShape(12.dp))
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.settingOpacityTitle,
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 16.sp,
                            color = titleColor
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(wellBg)
                                .border(1.dp, wellBorder, RoundedCornerShape(6.dp))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "${(opacityDraft * 100f).roundToInt()}%",
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp,
                                color = accentColor
                            )
                        }
                    }

                    Slider(
                        value = opacityDraft,
                        onValueChange = { newVal ->
                            opacityDraft = newVal.coerceIn(0.35f, 1.0f)
                            val step = (opacityDraft * 20f).roundToInt()
                            if (step != lastTickStep) {
                                lastTickStep = step
                                triggerHaptic(HapticCue.SELECTION)
                            }
                        },
                        onValueChangeFinished = {
                            onChangeOpacity(opacityDraft)
                        },
                        valueRange = 0.35f..1.0f,
                        colors = SliderDefaults.colors(
                            thumbColor = accentColor,
                            activeTrackColor = accentColor,
                            inactiveTrackColor = wellBg
                        )
                    )
                }
            }

            // 6. Lock Touch-Through Mode Toggle
            TactileSettingToggleCard(
                iconComposable = { LockIcon(tint = iconTint, isLocked = config.isLocked, modifier = Modifier.size(22.dp)) },
                title = strings.settingLockTitle,
                subtitle = strings.settingLockSubtitle,
                checked = config.isLocked,
                onCheckedChange = onToggleLock
            )
        }
    }
}

@Composable
fun NotificationSettingsView(
    config: ClockConfig,
    ntpSyncManager: NtpTimeSyncManager,
    isHapticEnabled: Boolean,
    onSaveEnabled: (Boolean) -> Boolean,
    onBack: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val ntpState by ntpSyncManager.syncState.collectAsState()

    var hasSystemPerm by remember { mutableStateOf(hasSystemNotificationPermission(context)) }
    var showSystemSettingsCard by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val nowGranted = hasSystemNotificationPermission(context)
                hasSystemPerm = nowGranted
                if (nowGranted) {
                    showSystemSettingsCard = false
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val enabledNow = granted && NotificationManagerCompat.from(context).areNotificationsEnabled()
        hasSystemPerm = enabledNow
        if (enabledNow) {
            showSystemSettingsCard = false
            if (onSaveEnabled(true)) {
                view.performChronosHaptic(HapticCue.SWITCH_ON, isHapticEnabled)
                Toast.makeText(context, strings.notifPermissionEnabledToast, Toast.LENGTH_SHORT).show()
            }
        } else {
            showSystemSettingsCard = true
            Toast.makeText(context, strings.notifPermissionDeniedToast, Toast.LENGTH_LONG).show()
        }
    }

    val effectiveChecked = config.isNotificationControlsEnabled && hasSystemPerm

    val pageBg = if (isDark) ChronosSurface else ChronosLightSettingsSurface
    val cardBg = if (isDark) ChronosSurfaceContainer else Color.White
    val cardBorder = if (isDark) Color.White.copy(alpha = 0.07f) else Color(0xFFE4E7EE)
    val wellBg = if (isDark) ChronosSurfaceContainerLowest else Color(0xFFE7E9EF)
    val wellBorder = if (isDark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.05f)
    val iconTint = if (isDark) ChronosPrimary else Color(0xFFF97316)
    val titleColor = if (isDark) ChronosOnSurface else Color(0xFF1A1B1F)
    val subtitleColor = if (isDark) ChronosOnSurfaceVariant else Color(0xFF5A5D64)
    val emeraldColor = if (isDark) ChronosEmeraldLaser else Color(0xFF059669)

    val tzPill = formatMainHeaderPillText(config.timezoneMode, config.timeZoneId, config.is24HourFormat)
    val syncPreview = if (config.isNtpSyncEnabled && (ntpState.status == NtpSyncStatus.SYNCED || ntpState.hasCachedOffset)) {
        "±${ntpState.accuracyMs}ms (${ntpSyncManager.formatSignedOffset(ntpState.offsetMs)})"
    } else {
        "±1ms"
    }

    Scaffold(
        containerColor = pageBg,
        topBar = {
            SettingsTopBar(
                title = strings.settingNotificationTitle,
                onBack = onBack
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(pageBg)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Visual Notification Shade Mockup Preview
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(
                        elevation = if (isDark) 8.dp else 4.dp,
                        shape = RoundedCornerShape(14.dp),
                        ambientColor = if (isDark) Color.Black else Color.Black.copy(alpha = 0.22f)
                    )
                    .clip(RoundedCornerShape(14.dp))
                    .background(cardBg)
                    .border(1.dp, cardBorder, RoundedCornerShape(14.dp))
                    .padding(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(wellBg)
                                .border(1.dp, wellBorder, RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            NotificationBellIcon(tint = iconTint, modifier = Modifier.size(20.dp))
                        }

                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = strings.notifTitleRunning,
                                fontFamily = FontFamily.SansSerif,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                color = titleColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "$tzPill • $syncPreview",
                                fontFamily = JetBrainsMono,
                                fontSize = 10.5.sp,
                                color = emeraldColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Simulated Quick Action Pills in Notification Shade
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            strings.notifActionLock,
                            strings.notifActionSync,
                            strings.notifActionStop
                        ).forEach { actionLabel ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(wellBg)
                                    .border(1.dp, wellBorder, RoundedCornerShape(8.dp))
                                    .padding(vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = actionLabel,
                                    fontFamily = FontFamily.SansSerif,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.5.sp,
                                    color = titleColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // 2. Opt-in Toggle Card (Requests POST_NOTIFICATIONS only when user actively turns ON)
            TactileSettingToggleCard(
                iconComposable = { NotificationBellIcon(tint = iconTint) },
                title = strings.notifPageToggleTitle,
                subtitle = if (effectiveChecked) strings.notifPageToggleSubOn else strings.notifPageToggleSubOff,
                checked = effectiveChecked,
                onCheckedChange = { wantEnable ->
                    if (!wantEnable) {
                        view.performChronosHaptic(HapticCue.SWITCH_OFF, isHapticEnabled)
                        onSaveEnabled(false)
                    } else {
                        val runtimeGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.POST_NOTIFICATIONS
                            ) == PackageManager.PERMISSION_GRANTED
                        } else {
                            true
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !runtimeGranted) {
                            view.performChronosHaptic(HapticCue.SUBTLE_TAP, isHapticEnabled)
                            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) {
                            view.performChronosHaptic(HapticCue.SUBTLE_TAP, isHapticEnabled)
                            showSystemSettingsCard = true
                            Toast.makeText(context, strings.notifPermissionDeniedToast, Toast.LENGTH_LONG).show()
                        } else {
                            if (onSaveEnabled(true)) {
                                view.performChronosHaptic(HapticCue.SWITCH_ON, isHapticEnabled)
                                Toast.makeText(context, strings.notifPermissionEnabledToast, Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }
            )

            // 3. Direct Jump to System Notification Settings (shown if permission denied or disabled in OS)
            if (showSystemSettingsCard || !hasSystemPerm) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(cardBg)
                        .border(1.dp, iconTint.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                        .clickable {
                            view.performChronosHaptic(HapticCue.SUBTLE_TAP, isHapticEnabled)
                            openAppNotificationSettings(context)
                        }
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.notifOpenSystemSettingsBtn,
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            color = iconTint,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = iconTint,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // 4. Purpose & Benefit Explanation Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(
                        elevation = if (isDark) 6.dp else 3.dp,
                        shape = RoundedCornerShape(12.dp),
                        ambientColor = if (isDark) Color.Black else Color.Black.copy(alpha = 0.18f)
                    )
                    .clip(RoundedCornerShape(12.dp))
                    .background(cardBg)
                    .border(1.dp, cardBorder, RoundedCornerShape(12.dp))
                    .padding(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = strings.notifPurposeTitle,
                        fontFamily = JetBrainsMono,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = iconTint,
                        letterSpacing = 1.sp
                    )
                    listOf(
                        strings.notifFeature1,
                        strings.notifFeature2,
                        strings.notifFeature3
                    ).forEach { desc ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 6.dp)
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(emeraldColor)
                            )
                            Text(
                                text = desc,
                                fontSize = 12.5.sp,
                                lineHeight = 18.sp,
                                color = titleColor
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(wellBg)
                            .border(1.dp, wellBorder, RoundedCornerShape(8.dp))
                            .padding(10.dp)
                    ) {
                        Text(
                            text = strings.notifTileHint,
                            fontSize = 11.5.sp,
                            lineHeight = 16.5.sp,
                            color = subtitleColor
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ChronosWidgetPinDialog(
    onDismiss: () -> Unit,
    onPinWidget: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val strings = LocalAppStrings.current
    val dlgBg = if (isDark) ChronosSurfaceContainer else Color.White
    val titleColor = if (isDark) ChronosOnSurface else Color(0xFF1A1B1F)
    val bodyColor = if (isDark) ChronosOnSurfaceVariant else Color(0xFF5A5D64)
    val previewBg = if (isDark) ChronosSurfaceContainerLowest else Color(0xFFF3F4F6)

    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = dlgBg,
        titleContentColor = titleColor,
        textContentColor = bodyColor,
        shape = RoundedCornerShape(20.dp),
        icon = {
            WidgetGridIcon(
                tint = if (isDark) ChronosPrimary else Color(0xFFF97316),
                modifier = Modifier.size(36.dp)
            )
        },
        title = {
            Text(
                text = strings.widgetPinDialogTitle,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                color = titleColor
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = strings.widgetPinDialogSubtitle,
                    fontSize = 14.sp,
                    color = bodyColor
                )

                Surface(
                    color = previewBg,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "CHRONOS CLOCK • PREVIEW",
                            fontSize = 11.sp,
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.Bold,
                            color = if (isDark) ChronosPrimary else Color(0xFFF97316)
                        )
                        Surface(
                            color = Color(0xFF0B0C0E),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "14:52:38",
                                    fontSize = 26.sp,
                                    fontFamily = JetBrainsMono,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFFFC688)
                                )
                            }
                        }
                    }
                }

                Text(
                    text = strings.widgetManualInstruction,
                    fontSize = 12.sp,
                    color = bodyColor.copy(alpha = 0.8f)
                )
            }
        },
        confirmButton = {
            androidx.compose.material3.Button(
                onClick = onPinWidget,
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = if (isDark) ChronosPrimary else Color(0xFFF97316),
                    contentColor = if (isDark) ChronosOnPrimary else Color.White
                ),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(strings.widgetPinBtn, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) {
                Text(strings.modalLaterBtn, color = bodyColor)
            }
        }
    )
}
