package com.floating.clock.ui

import android.Manifest
import android.app.Activity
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
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Dp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.TextButton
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
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.floating.clock.NtpSyncState
import com.floating.clock.BillingManager
import com.floating.clock.NtpSyncStatus
import com.floating.clock.NtpTimeSyncManager
import com.floating.clock.ProTrialManager
import com.floating.clock.R
import com.floating.clock.RewardedAdManager
import com.floating.clock.data.ClockConfig
import com.floating.clock.data.ClockRepository
import com.floating.clock.data.ClockSkin
import com.floating.clock.ui.theme.*
import com.floating.clock.widget.ChronosWidgetSize
import com.floating.clock.widget.ChronosWidgetUpdater
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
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
    billingManager: BillingManager = BillingManager.getInstance(LocalContext.current),
    initialSubscreen: String = "main",
    onOpenStandby: () -> Unit = {},
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val masterConfig by repository.masterClock.collectAsState()
    val selectedThemeMode by repository.themeMode.collectAsState()
    val selectedLanguageCode by repository.languageCode.collectAsState()
    val selectedTimezoneMode by repository.timezoneMode.collectAsState()
    val isHapticEnabled by repository.hapticEnabled.collectAsState()
    val isLifetimePro by billingManager.isAdFree.collectAsState()
    val trialManager = remember { ProTrialManager.getInstance(context) }
    val isTrialActive by trialManager.isTrialActive.collectAsState()
    val isAdFree = isLifetimePro || isTrialActive

    val strings = LocalAppStrings.current
    val view = LocalView.current
    val mainScrollState = rememberScrollState()
    var currentSubscreen by remember(initialSubscreen) { mutableStateOf(initialSubscreen) }
    var pinnedWidgetCount by remember { mutableStateOf(ChronosWidgetUpdater.getPinnedWidgetCount(context)) }
    LaunchedEffect(currentSubscreen) {
        if (currentSubscreen == "main") {
            pinnedWidgetCount = ChronosWidgetUpdater.getPinnedWidgetCount(context)
        }
    }

    BackHandler(enabled = currentSubscreen != "main") {
        currentSubscreen = "main"
    }

    val rootBg = if (LocalIsDarkTheme.current) ChronosSurface else ChronosLightSettingsSurface

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(rootBg)
    ) {
        AnimatedContent(
            targetState = currentSubscreen,
            transitionSpec = {
                val isProModalForward = targetState == "remove_ads"
                val isProModalBackward = initialState == "remove_ads" && targetState == "main"
                val isForward = targetState != "main"
                when {
                    isProModalForward -> ContentTransform(
                        targetContentEnter = androidx.compose.animation.slideInVertically(
                            animationSpec = tween(300, easing = FastOutSlowInEasing)
                        ) { it },
                        initialContentExit = androidx.compose.animation.fadeOut(animationSpec = tween(220)),
                        targetContentZIndex = 2f
                    )
                    isProModalBackward -> ContentTransform(
                        targetContentEnter = androidx.compose.animation.fadeIn(animationSpec = tween(220)),
                        initialContentExit = androidx.compose.animation.slideOutVertically(
                            animationSpec = tween(280, easing = FastOutSlowInEasing)
                        ) { it },
                        targetContentZIndex = 0f
                    )
                    isForward -> ContentTransform(
                        targetContentEnter = slideInHorizontally(
                            animationSpec = tween(260, easing = FastOutSlowInEasing)
                        ) { it },
                        initialContentExit = slideOutHorizontally(
                            animationSpec = tween(260, easing = FastOutSlowInEasing)
                        ) { -it / 5 },
                        targetContentZIndex = 1f
                    )
                    else -> ContentTransform(
                        targetContentEnter = slideInHorizontally(
                            animationSpec = tween(260, easing = FastOutSlowInEasing)
                        ) { -it / 5 },
                        initialContentExit = slideOutHorizontally(
                            animationSpec = tween(260, easing = FastOutSlowInEasing)
                        ) { it },
                        targetContentZIndex = 0f
                    )
                }
            },
            label = "SettingsSubscreenTransition"
        ) { subscreen ->
        when (subscreen) {
            "main" -> {
            MainSettingsView(
                masterConfig = masterConfig,
                selectedThemeMode = selectedThemeMode,
                selectedLanguageCode = selectedLanguageCode,
                selectedTimezoneMode = selectedTimezoneMode,
                isHapticEnabled = isHapticEnabled,
                isAdFree = isAdFree,
                isLifetimePro = isLifetimePro,
                isTrialActive = isTrialActive,
                pinnedWidgetCount = pinnedWidgetCount,
                scrollState = mainScrollState,
                onNavigateToRemoveAds = { currentSubscreen = "remove_ads" },
                onNavigateToStandby = { currentSubscreen = "standby" },
                onNavigateToTheme = { currentSubscreen = "theme" },
                onNavigateToLanguage = { currentSubscreen = "language" },
                onNavigateToTimezone = { currentSubscreen = "timezone" },
                onNavigateToDisplay = { currentSubscreen = "display" },
                onNavigateToNotifications = { currentSubscreen = "notifications" },
                onNavigateToWidgets = { currentSubscreen = "widgets" },
                onNavigateToQuickTiles = { currentSubscreen = "quick_tiles" },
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
                onToggleSnapToEdge = { enabled ->
                    view.performChronosHaptic(if (enabled) HapticCue.SWITCH_ON else HapticCue.SWITCH_OFF, isHapticEnabled)
                    val res = repository.setSnapToEdgeEnabled(enabled)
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
        "widgets" -> {
            DesktopWidgetSettingsView(
                config = masterConfig,
                hasEffectivePro = isAdFree,
                ntpSyncManager = ntpSyncManager,
                isHapticEnabled = isHapticEnabled,
                onToggleWidgetCentiseconds = { show ->
                    view.performChronosHaptic(if (show) HapticCue.SWITCH_ON else HapticCue.SWITCH_OFF, isHapticEnabled)
                    val res = repository.setShowWidgetCentiseconds(show)
                    if (res.isFailure) {
                        val err = res.exceptionOrNull()?.localizedMessage ?: "Unknown error"
                        Toast.makeText(context, strings.toastSettingFailed(err), Toast.LENGTH_SHORT).show()
                    }
                },
                onBack = { currentSubscreen = "main" }
            )
        }
        "quick_tiles" -> {
            QuickTilesGuideView(
                onBack = { currentSubscreen = "main" }
            )
        }
        "remove_ads" -> {
            RemoveAdsScreen(
                billingManager = billingManager,
                onBack = { currentSubscreen = "main" }
            )
        }
        "standby" -> {
            StandbySettingsView(
                showCentiseconds = masterConfig.showStandbyCentiseconds,
                layoutStyle = masterConfig.standbyLayoutStyle,
                onToggleCentiseconds = { show ->
                    repository.setStandbyShowCentiseconds(show)
                },
                onSelectStyle = { style ->
                    repository.setStandbyLayoutStyle(style)
                },
                onLaunchStandby = onOpenStandby,
                onBack = { currentSubscreen = "main" }
            )
        }
        "theme" -> {
            ThemeSelectionView(
                config = masterConfig,
                hasEffectivePro = isAdFree,
                isHapticEnabled = isHapticEnabled,
                billingManager = billingManager,
                onToggleFollowSystem = { follow ->
                    val result = repository.setFollowSystemTheme(follow)
                    if (result.isFailure) {
                        val err = result.exceptionOrNull()?.localizedMessage ?: "Unknown error"
                        Toast.makeText(context, strings.toastSettingFailed(err), Toast.LENGTH_SHORT).show()
                    }
                },
                onSelectSkin = { skin ->
                    val result = repository.selectSkin(skin)
                    if (result.isSuccess) {
                        val label = skin.localizedName(strings)
                        Toast.makeText(context, strings.toastThemeUpdated(label), Toast.LENGTH_SHORT).show()
                    } else {
                        val err = result.exceptionOrNull()?.localizedMessage ?: "Unknown error"
                        Toast.makeText(context, strings.toastSettingFailed(err), Toast.LENGTH_SHORT).show()
                    }
                },
                onOpenProUpgrade = { currentSubscreen = "remove_ads" },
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
    }
}

@Composable
fun MainSettingsView(
    masterConfig: ClockConfig,
    selectedThemeMode: String,
    selectedLanguageCode: String,
    selectedTimezoneMode: String,
    isHapticEnabled: Boolean,
    isAdFree: Boolean = false,
    isLifetimePro: Boolean = false,
    isTrialActive: Boolean = false,
    pinnedWidgetCount: Int = 0,
    scrollState: androidx.compose.foundation.ScrollState = rememberScrollState(),
    onNavigateToRemoveAds: () -> Unit = {},
    onNavigateToStandby: () -> Unit = {},
    onNavigateToTheme: () -> Unit,
    onNavigateToLanguage: () -> Unit,
    onNavigateToTimezone: () -> Unit,
    onNavigateToDisplay: () -> Unit,
    onNavigateToNotifications: () -> Unit,
    onNavigateToWidgets: () -> Unit,
    onNavigateToQuickTiles: () -> Unit = {},
    onToggleHaptic: (Boolean) -> Unit,
    onBack: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val triggerHaptic = rememberChronosHaptic(isHapticEnabled)

    var hasNotifPermission by remember { mutableStateOf(hasSystemNotificationPermission(context)) }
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
    val displaySummary = ""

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
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Main Settings Cards Group (Cleanly Organized into 3 Groups + Top PRO Banner)
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Top Entry: PRO Membership Card (3 states: Free Trial, Lifetime Active, Trial Countdown)
                val trialManager = remember { ProTrialManager.getInstance(context) }
                val trialRemainingMs by trialManager.trialRemainingMs.collectAsState()
                LaunchedEffect(isTrialActive) {
                    if (isTrialActive) {
                        while (true) {
                            trialManager.refreshTrialState()
                            delay(1000L)
                        }
                    }
                }
                RemoveAdsSettingsBannerCard(
                    isLifetimePro = isLifetimePro,
                    isTrialActive = isTrialActive,
                    trialRemainingMs = trialRemainingMs,
                    onClick = {
                        triggerHaptic(HapticCue.SUBTLE_TAP)
                        onNavigateToRemoveAds()
                    }
                )

                // Group 1: Clock & Display
                SettingsSectionHeader(title = strings.settingsGroupClockDisplay)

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

                TactileSettingCard(
                    iconComposable = { DisplayMonitorIcon(tint = iconTint) },
                    title = strings.settingStandbyTitle,
                    subtitle = strings.settingStandbySubtitle,
                    value = if (masterConfig.standbyLayoutStyle == "dual") strings.standbyStyleDual else strings.standbyStyleClassic,
                    onClick = {
                        triggerHaptic(HapticCue.SUBTLE_TAP)
                        onNavigateToStandby()
                    }
                )

                // Group 2: Appearance & Preferences
                SettingsSectionHeader(title = strings.settingsGroupAppearance)

                TactileSettingCard(
                    iconComposable = { ThemeIcon(tint = iconTint) },
                    title = strings.settingThemeTitle,
                    subtitle = strings.settingThemeSubtitle,
                    value = themeLabel,
                    showProBadge = true,
                    onClick = {
                        triggerHaptic(HapticCue.SUBTLE_TAP)
                        onNavigateToTheme()
                    }
                )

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

                TactileSettingToggleCard(
                    iconComposable = { HapticIcon(tint = iconTint) },
                    title = strings.settingHapticTitle,
                    subtitle = strings.settingHapticSubtitle,
                    checked = isHapticEnabled,
                    onCheckedChange = onToggleHaptic
                )

                // Group 3: Desktop & Shortcuts
                SettingsSectionHeader(title = strings.settingsGroupSystem)

                TactileSettingCard(
                    iconComposable = { WidgetGridIcon(tint = iconTint) },
                    title = strings.settingWidgetTitle,
                    subtitle = strings.settingWidgetSubtitle,
                    value = if (pinnedWidgetCount == 0) strings.settingWidgetBadgeAdd else strings.settingWidgetCountUnit(pinnedWidgetCount),
                    onClick = {
                        triggerHaptic(HapticCue.SUBTLE_TAP)
                        onNavigateToWidgets()
                    }
                )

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

                TactileSettingCard(
                    iconComposable = { DisplayMonitorIcon(tint = iconTint) },
                    title = strings.settingQuickTilesTitle,
                    subtitle = strings.settingQuickTilesSubtitle,
                    value = "",
                    onClick = {
                        triggerHaptic(HapticCue.SUBTLE_TAP)
                        onNavigateToQuickTiles()
                    }
                )
            }

            // Soft Mechanical Footer Info Card (Requirement 6: Floating Clock vs Floating Clock [PRO])
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 36.dp, bottom = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "FLOATING CLOCK",
                        fontFamily = JetBrainsMono,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.5.sp,
                        color = footerPrimaryColor,
                        letterSpacing = 2.sp
                    )
                    if (isAdFree) {
                        ChronosAmberProBadge()
                    }
                }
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
fun ChronosAmberProBadge(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 9999.dp,
    hero: Boolean = false
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(Color(0xFFFF9F0A))
            .padding(
                horizontal = if (hero) 8.5.dp else 6.5.dp,
                vertical = if (hero) 2.dp else 1.dp
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "PRO",
            fontFamily = JetBrainsMono,
            fontWeight = FontWeight.ExtraBold,
            fontSize = if (hero) 11.sp else 9.5.sp,
            lineHeight = if (hero) 13.sp else 11.sp,
            letterSpacing = 0.8.sp,
            color = Color(0xFF121316),
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
fun TactileSettingCard(
    iconComposable: @Composable () -> Unit,
    title: String,
    subtitle: String,
    value: String,
    showProBadge: Boolean = false,
    onClick: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale = if (isPressed) 0.98f else 1f

    val cardBg = if (isDark) ChronosSurfaceContainer else Color.White
    val cardBorder = if (isDark) Color.White.copy(alpha = 0.08f) else Color(0xFFE6E9F0)
    val cardShadow = if (isDark) Color.Black.copy(alpha = 0.72f) else Color(0xFF94A3B8).copy(alpha = 0.24f)
    val cardHighlight = if (isDark) Color.White.copy(alpha = 0.05f) else Color.White
    val iconBoxBg = if (isDark) ChronosSurfaceContainerHigh else Color(0xFFF3F4F8)
    val iconBoxBorder = if (isDark) Color.White.copy(alpha = 0.10f) else Color.White
    val iconShadow = if (isDark) Color.Black.copy(alpha = 0.65f) else Color(0xFF94A3B8).copy(alpha = 0.28f)
    val titleColor = if (isDark) ChronosOnSurface else Color(0xFF1A1B1F)
    val subtitleColor = if (isDark) ChronosOnSurfaceVariant else Color(0xFF5A5D64)
    val valueColor = if (isDark) ChronosOnSurfaceVariant else Color(0xFF5A5D64)
    val chevronColor = if (isDark) ChronosOnSurfaceVariant.copy(alpha = 0.7f) else Color(0xFF8E929B)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .scale(scale)
            .neumorphicRectShadow(
                cornerRadius = 14.dp,
                shadowColor = cardShadow,
                highlightColor = cardHighlight,
                offsetY = if (isDark) 8.dp else 6.dp,
                blurRadius = if (isDark) 16.dp else 14.dp
            )
            .clip(RoundedCornerShape(14.dp))
            .background(cardBg)
            .border(
                width = 1.dp,
                color = cardBorder,
                shape = RoundedCornerShape(14.dp)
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
                // Raised Tactile Square Icon Keycap with Layered Shadow
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .neumorphicRectShadow(
                            cornerRadius = 10.dp,
                            shadowColor = iconShadow,
                            highlightColor = if (isDark) Color.White.copy(alpha = 0.06f) else Color.White,
                            offsetY = 3.dp,
                            blurRadius = 6.dp
                        )
                        .clip(RoundedCornerShape(10.dp))
                        .background(iconBoxBg)
                        .border(
                            width = 1.dp,
                            color = iconBoxBorder,
                            shape = RoundedCornerShape(10.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    iconComposable()
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = title,
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.5.sp,
                            lineHeight = 20.sp,
                            color = titleColor,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (showProBadge) {
                            ChronosAmberProBadge()
                        }
                    }
                    Text(
                        text = subtitle,
                        modifier = Modifier.widthIn(max = 175.dp),
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        color = subtitleColor,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (value.isNotEmpty()) {
                    Text(
                        text = value,
                        modifier = Modifier.widthIn(max = 120.dp),
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.5.sp,
                        lineHeight = 17.sp,
                        textAlign = TextAlign.End,
                        color = valueColor,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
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
    val cardBorder = if (isDark) Color.White.copy(alpha = 0.08f) else Color(0xFFE6E9F0)
    val cardShadow = if (isDark) Color.Black.copy(alpha = 0.72f) else Color(0xFF94A3B8).copy(alpha = 0.24f)
    val cardHighlight = if (isDark) Color.White.copy(alpha = 0.05f) else Color.White
    val iconBoxBg = if (isDark) ChronosSurfaceContainerHigh else Color(0xFFF3F4F8)
    val iconBoxBorder = if (isDark) Color.White.copy(alpha = 0.10f) else Color.White
    val iconShadow = if (isDark) Color.Black.copy(alpha = 0.65f) else Color(0xFF94A3B8).copy(alpha = 0.28f)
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
            .neumorphicRectShadow(
                cornerRadius = 14.dp,
                shadowColor = cardShadow,
                highlightColor = cardHighlight,
                offsetY = if (isDark) 8.dp else 6.dp,
                blurRadius = if (isDark) 16.dp else 14.dp
            )
            .clip(RoundedCornerShape(14.dp))
            .background(cardBg)
            .border(
                width = 1.dp,
                color = cardBorder,
                shape = RoundedCornerShape(14.dp)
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
                        .neumorphicRectShadow(
                            cornerRadius = 10.dp,
                            shadowColor = iconShadow,
                            highlightColor = if (isDark) Color.White.copy(alpha = 0.06f) else Color.White,
                            offsetY = 3.dp,
                            blurRadius = 6.dp
                        )
                        .clip(RoundedCornerShape(10.dp))
                        .background(iconBoxBg)
                        .border(
                            width = 1.dp,
                            color = iconBoxBorder,
                            shape = RoundedCornerShape(10.dp)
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
                        fontSize = 15.5.sp,
                        lineHeight = 20.sp,
                        color = titleColor,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        modifier = Modifier.widthIn(max = 175.dp),
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        color = subtitleColor,
                        maxLines = 2,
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
private fun RemoveAdsSettingsBannerCard(
    isLifetimePro: Boolean,
    isTrialActive: Boolean,
    trialRemainingMs: Long,
    onClick: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val strings = LocalAppStrings.current
    val proStrings = remember(strings.languageCode) { getProSkinStrings(strings.languageCode) }
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale = if (isPressed) 0.98f else 1f

    // Exact match to 35f1ff1e / f5836850 / 829f5acc: warm amber-obsidian gradient card with #FF9F0A border
    val bgBrush = if (isDark) {
        Brush.linearGradient(
            colors = listOf(Color(0xFF2A2112), Color(0xFF1F1B16), Color(0xFF18191D)),
            start = Offset.Zero,
            end = Offset.Infinite
        )
    } else {
        Brush.linearGradient(
            colors = listOf(Color(0xFFFFF4DE), Color(0xFFFFECCC), Color.White),
            start = Offset.Zero,
            end = Offset.Infinite
        )
    }
    val amberCol = Color(0xFFFF9F0A)
    val borderColor = amberCol.copy(alpha = 0.45f)
    val shadowColor = if (isDark) amberCol.copy(alpha = 0.20f) else Color(0xFFF59E0B).copy(alpha = 0.22f)
    val titleColor = if (isDark) Color(0xFFE3E2E6) else Color(0xFF1A1B1F)
    val chevronColor = if (isDark) Color(0xFFDAC3AD).copy(alpha = 0.70f) else Color(0xFF8E929B)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .scale(scale)
            .neumorphicRectShadow(
                cornerRadius = 12.dp,
                shadowColor = shadowColor,
                highlightColor = if (isDark) Color(0xFFFFD796).copy(alpha = 0.14f) else Color.White,
                offsetY = 6.dp,
                blurRadius = 18.dp
            )
            .clip(RoundedCornerShape(12.dp))
            .background(bgBrush)
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 18.dp, vertical = 18.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Left: Fixed Brand Lockup "Floating Clock [PRO]"
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f).padding(end = 10.dp)
            ) {
                Text(
                    text = "Floating Clock",
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                ChronosAmberProBadge(cornerRadius = 9999.dp)
            }

            // Right: 3 States (Free Trial / Lifetime Active / Trial Countdown)
            when {
                isLifetimePro -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = amberCol,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = proStrings.proLifetimeActiveStatus,
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.5.sp,
                            letterSpacing = 0.8.sp,
                            color = amberCol,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
                isTrialActive -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .shadow(6.dp, CircleShape, spotColor = amberCol)
                                .clip(CircleShape)
                                .background(amberCol)
                        )
                        Text(
                            text = ProTrialManager.formatCountdown(trialRemainingMs),
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            letterSpacing = 0.6.sp,
                            color = amberCol,
                            maxLines = 1,
                            softWrap = false
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = chevronColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                else -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = proStrings.proFreeTrialStatus,
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.5.sp,
                            color = amberCol,
                            maxLines = 1,
                            softWrap = false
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
    }
}

@Composable
private fun SettingsSectionHeader(title: String) {
    val isDark = LocalIsDarkTheme.current
    val textColor = if (isDark) ChronosOnSurfaceVariant.copy(alpha = 0.72f) else Color(0xFF6B7280)
    Text(
        text = title,
        fontFamily = JetBrainsMono,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        letterSpacing = 1.2.sp,
        color = textColor,
        modifier = Modifier.padding(start = 6.dp, top = 8.dp, bottom = 2.dp)
    )
}

@Composable
private fun StandbySettingsView(
    showCentiseconds: Boolean,
    layoutStyle: String,
    onToggleCentiseconds: (Boolean) -> Unit,
    onSelectStyle: (String) -> Unit,
    onLaunchStandby: () -> Unit,
    onBack: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val strings = LocalAppStrings.current
    val pageBg = if (isDark) ChronosSurface else ChronosLightSettingsSurface
    val cardBg = if (isDark) ChronosSurfaceContainer else Color.White
    val cardBorder = if (isDark) Color.White.copy(alpha = 0.08f) else Color(0xFFDCE1EA)
    val cardShadow = if (isDark) Color.Black.copy(alpha = 0.72f) else Color(0xFF94A3B8).copy(alpha = 0.24f)
    val accent = if (isDark) ChronosAmberFilament else Color(0xFFF97316)
    val greenAccent = if (isDark) ChronosPhosphorGreen else Color(0xFF059669)
    val titleColor = if (isDark) Color.White else Color(0xFF0F172A)
    val subColor = if (isDark) Color(0xFFA3AAB8) else Color(0xFF64748B)

    Scaffold(
        containerColor = pageBg,
        topBar = {
            SettingsTopBar(
                title = strings.standbyPageTitle,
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
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .neumorphicRectShadow(
                        cornerRadius = 14.dp,
                        shadowColor = cardShadow,
                        highlightColor = if (isDark) Color.White.copy(alpha = 0.05f) else Color.White,
                        offsetY = 6.dp,
                        blurRadius = 14.dp
                    )
                    .clip(RoundedCornerShape(14.dp))
                    .background(cardBg)
                    .border(1.dp, cardBorder, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = strings.standbyPreviewCaption,
                    fontFamily = JetBrainsMono,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 10.5.sp,
                    letterSpacing = 1.sp,
                    color = subColor
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(132.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isDark) Color(0xFF121316) else Color(0xFFF8F9FC))
                        .border(1.dp, if (isDark) Color.White.copy(alpha = 0.08f) else Color(0xFFDCE1EA), RoundedCornerShape(10.dp))
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    if (layoutStyle == "dual") {
                        Row(
                            modifier = Modifier.fillMaxSize().padding(bottom = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = "14:28",
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.Bold,
                                fontSize = 36.sp,
                                color = if (isDark) Color(0xFFE3E2E6) else Color(0xFF1E2229)
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Box(modifier = Modifier.width(1.dp).height(44.dp).background(cardBorder))
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(verticalArrangement = Arrangement.Center) {
                                Row(verticalAlignment = Alignment.Bottom) {
                                    Text(
                                        text = "36",
                                        fontFamily = JetBrainsMono,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 24.sp,
                                        color = if (isDark) ChronosPrimary else Color(0xFF1E2229)
                                    )
                                    if (showCentiseconds) {
                                        Text(
                                            text = ".58",
                                            fontFamily = JetBrainsMono,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 14.sp,
                                            color = greenAccent,
                                            modifier = Modifier.padding(bottom = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "THU · 12-24",
                                    fontFamily = JetBrainsMono,
                                    fontSize = 9.sp,
                                    color = subColor
                                )
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(bottom = 14.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(
                                    text = "14:28:36",
                                    fontFamily = JetBrainsMono,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 34.sp,
                                    color = if (isDark) Color(0xFFE3E2E6) else Color(0xFF1E2229)
                                )
                                if (showCentiseconds) {
                                    Text(
                                        text = ".58",
                                        fontFamily = JetBrainsMono,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 16.sp,
                                        color = greenAccent,
                                        modifier = Modifier.padding(bottom = 4.dp)
                                    )
                                }
                            }
                            Text(
                                text = "THU · 2026-12-24",
                                fontFamily = JetBrainsMono,
                                fontSize = 9.5.sp,
                                color = subColor
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Box(modifier = Modifier.size(5.dp).clip(CircleShape).background(greenAccent))
                            Text(
                                text = "UTC+8 24H",
                                fontFamily = JetBrainsMono,
                                fontSize = 8.5.sp,
                                color = subColor
                            )
                        }
                        Text(
                            text = "NTP ±1ms",
                            fontFamily = JetBrainsMono,
                            fontSize = 8.5.sp,
                            color = greenAccent
                        )
                    }
                }
            }

            TactileSettingToggleCard(
                iconComposable = { DisplayMonitorIcon(tint = accent) },
                title = strings.settingCentisecondsTitle,
                subtitle = strings.settingCentisecondsSubtitle,
                checked = showCentiseconds,
                onCheckedChange = onToggleCentiseconds
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .neumorphicRectShadow(
                        cornerRadius = 14.dp,
                        shadowColor = cardShadow,
                        highlightColor = if (isDark) Color.White.copy(alpha = 0.05f) else Color.White,
                        offsetY = 6.dp,
                        blurRadius = 14.dp
                    )
                    .clip(RoundedCornerShape(14.dp))
                    .background(cardBg)
                    .border(1.dp, cardBorder, RoundedCornerShape(14.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = strings.standbyPageStyleTitle,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = titleColor
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    listOf("classic" to strings.standbyStyleClassic, "dual" to strings.standbyStyleDual).forEach { (id, label) ->
                        val selected = layoutStyle == id
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) accent.copy(alpha = 0.16f) else Color.Transparent)
                                .border(1.dp, if (selected) accent else cardBorder, RoundedCornerShape(10.dp))
                                .clickable { onSelectStyle(id) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                color = if (selected) accent else titleColor,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .neumorphicRectShadow(
                        cornerRadius = 14.dp,
                        shadowColor = accent.copy(alpha = 0.30f),
                        highlightColor = Color.White.copy(alpha = 0.35f),
                        offsetY = 5.dp,
                        blurRadius = 12.dp
                    )
                    .clip(RoundedCornerShape(14.dp))
                    .background(accent)
                    .clickable { onLaunchStandby() },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = strings.standbyLaunchBtn,
                    color = Color(0xFF1A1000),
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }

            Text(
                text = strings.standbyHintGestures,
                fontSize = 12.sp,
                color = subColor,
                lineHeight = 18.sp
            )
        }
    }
}

@Composable
private fun QuickTilesGuideView(
    onBack: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val strings = LocalAppStrings.current
    val pageBg = if (isDark) ChronosSurface else ChronosLightSettingsSurface
    val cardBg = if (isDark) ChronosSurfaceContainer else Color.White
    val cardBorder = if (isDark) Color.White.copy(alpha = 0.08f) else Color(0xFFDCE1EA)
    val cardShadow = if (isDark) Color.Black.copy(alpha = 0.72f) else Color(0xFF94A3B8).copy(alpha = 0.24f)
    val titleColor = if (isDark) Color.White else Color(0xFF0F172A)
    val subColor = if (isDark) Color(0xFFA3AAB8) else Color(0xFF64748B)
    val accent = if (isDark) ChronosAmberFilament else Color(0xFFF97316)
    val greenAccent = if (isDark) ChronosPhosphorGreen else Color(0xFF10B981)

    Scaffold(
        containerColor = pageBg,
        topBar = {
            SettingsTopBar(
                title = strings.settingQuickTilesTitle,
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
            Text(
                text = strings.quickTilesPageDesc,
                fontSize = 13.5.sp,
                lineHeight = 20.sp,
                color = subColor
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .neumorphicRectShadow(
                        cornerRadius = 16.dp,
                        shadowColor = cardShadow,
                        highlightColor = if (isDark) Color.White.copy(alpha = 0.05f) else Color.White,
                        offsetY = 6.dp,
                        blurRadius = 14.dp
                    )
                    .clip(RoundedCornerShape(16.dp))
                    .background(cardBg)
                    .border(1.dp, cardBorder, RoundedCornerShape(16.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = strings.quickTilesPreviewCaption,
                    fontFamily = JetBrainsMono,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 10.5.sp,
                    letterSpacing = 1.sp,
                    color = subColor
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isDark) Color(0xFF101216) else Color(0xFFF1F3F8))
                        .border(1.dp, cardBorder, RoundedCornerShape(14.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (isDark) Color(0xFF23262D) else Color(0xFFE0E4EC))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.68f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(999.dp))
                                .background(accent.copy(alpha = 0.78f))
                        )
                    }

                    // Single Quick Tile: Floating Clock (Only Floating Clock tile is retained)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(greenAccent.copy(alpha = 0.16f))
                            .border(1.dp, greenAccent.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        TimezoneIcon(tint = greenAccent)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.tileLabel,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = titleColor,
                                maxLines = 1
                            )
                            Text(
                                text = strings.running,
                                fontFamily = JetBrainsMono,
                                fontSize = 10.5.sp,
                                color = greenAccent
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .neumorphicRectShadow(
                        cornerRadius = 16.dp,
                        shadowColor = cardShadow,
                        highlightColor = if (isDark) Color.White.copy(alpha = 0.05f) else Color.White,
                        offsetY = 6.dp,
                        blurRadius = 14.dp
                    )
                    .clip(RoundedCornerShape(16.dp))
                    .background(cardBg)
                    .border(1.dp, cardBorder, RoundedCornerShape(16.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                listOf(strings.quickTilesStep1, strings.quickTilesStep2, strings.quickTilesStep3).forEach { step ->
                    Text(
                        text = step,
                        fontSize = 13.5.sp,
                        lineHeight = 20.sp,
                        color = titleColor
                    )
                }
            }
        }
    }
}

@Composable
fun ThemeSelectionView(
    config: ClockConfig,
    hasEffectivePro: Boolean,
    isHapticEnabled: Boolean,
    billingManager: BillingManager,
    onToggleFollowSystem: (Boolean) -> Unit,
    onSelectSkin: (ClockSkin) -> Unit,
    onOpenProUpgrade: () -> Unit,
    onBack: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val strings = LocalAppStrings.current
    val proStrings = remember(strings.languageCode) { getProSkinStrings(strings.languageCode) }
    val context = LocalContext.current
    val view = LocalView.current
    val activity = context as? Activity
    val trialManager = remember { ProTrialManager.getInstance(context) }
    val rewardedAdManager = remember { RewardedAdManager.getInstance(context) }

    val pageBg = if (isDark) ChronosSurface else ChronosLightSettingsSurface
    val cardBg = if (isDark) ChronosSurfaceContainer else Color.White
    val cardBorder = if (isDark) Color.White.copy(alpha = 0.08f) else Color(0xFFE2E5EC)
    val titleCol = if (isDark) ChronosOnSurface else Color(0xFF1A1B1F)
    val subCol = if (isDark) ChronosOnSurfaceVariant else Color(0xFF5A5D64)
    val iconTint = if (isDark) ChronosPrimary else Color(0xFFF97316)
    val emeraldCol = if (isDark) ChronosEmeraldLaser else Color(0xFF059669)

    val followSystem = config.themeMode == "system"
    var previewProSkin by remember { mutableStateOf<ClockSkin?>(null) }
    var isLoadingVideo by remember { mutableStateOf(false) }

    // Auto-close & apply skin immediately after purchase succeeds (disable follow-system if currently daytime)
    LaunchedEffect(hasEffectivePro, previewProSkin) {
        val pendingSkin = previewProSkin
        if (hasEffectivePro && pendingSkin != null) {
            if (followSystem && pendingSkin.isDark && !isSystemDarkMode(context)) {
                onToggleFollowSystem(false)
            }
            onSelectSkin(pendingSkin)
            previewProSkin = null
        }
    }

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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top Switch: Follow System (Dual-Slot Mode)
            TactileSettingToggleCard(
                iconComposable = { ThemeIcon(tint = iconTint) },
                title = proStrings.skinFollowSystemTitle,
                subtitle = proStrings.skinFollowSystemSub,
                checked = followSystem,
                onCheckedChange = { checked ->
                    view.performChronosHaptic(if (checked) HapticCue.SWITCH_ON else HapticCue.SWITCH_OFF, isHapticEnabled)
                    onToggleFollowSystem(checked)
                }
            )

            SettingsSectionHeader(title = proStrings.skinGroupDark)

            val darkSkins = listOf(ClockSkin.OBSIDIAN_DARK, ClockSkin.RACING_CRIMSON)
            darkSkins.forEach { skin ->
                val isSelected = if (followSystem) {
                    config.darkSkinId == skin.id
                } else {
                    config.manualSkinId == skin.id
                }
                SkinOptionCard(
                    skin = skin,
                    title = skin.localizedName(strings),
                    subtitle = if (skin == ClockSkin.RACING_CRIMSON) proStrings.skinRacingCrimsonSub else proStrings.skinObsidianSub,
                    badgeText = if (skin.isPro) "PRO" else proStrings.skinBasicTag,
                    isProLocked = skin.isPro && !hasEffectivePro,
                    isSelected = isSelected,
                    onClick = {
                        view.performChronosHaptic(HapticCue.SELECTION, isHapticEnabled)
                        if (skin.isPro && !hasEffectivePro) {
                            previewProSkin = skin
                        } else {
                            onSelectSkin(skin)
                        }
                    }
                )
            }

            SettingsSectionHeader(title = proStrings.skinGroupLight)

            val lightSkins = listOf(ClockSkin.PORCELAIN_LIGHT)
            lightSkins.forEach { skin ->
                val isSelected = if (followSystem) {
                    config.lightSkinId == skin.id
                } else {
                    config.manualSkinId == skin.id
                }
                SkinOptionCard(
                    skin = skin,
                    title = skin.localizedName(strings),
                    subtitle = proStrings.skinPorcelainSub,
                    badgeText = proStrings.skinBasicTag,
                    isProLocked = false,
                    isSelected = isSelected,
                    onClick = {
                        view.performChronosHaptic(HapticCue.SELECTION, isHapticEnabled)
                        onSelectSkin(skin)
                    }
                )
            }
        }
    }

    // Full-Screen PRO Skin Preview Modal (1:1 Live Dynamic Replica matching a601d095)
    previewProSkin?.let { targetSkin ->
        val previewNtpManager = remember(context) { NtpTimeSyncManager.getInstance(context) }
        val formattedPrice by billingManager.formattedPrice.collectAsState()
        val isProductReady by billingManager.isProductReady.collectAsState()
        var livePreviewHms by remember { mutableStateOf("00:21:00") }
        var livePreviewMs by remember { mutableStateOf("96") }
        LaunchedEffect(targetSkin) {
            val sdf = SimpleDateFormat("HH:mm:ss", java.util.Locale.US)
            while (true) {
                val now = previewNtpManager.currentTimeMillis(config.isNtpSyncEnabled)
                livePreviewHms = sdf.format(java.util.Date(now))
                livePreviewMs = "%02d".format(((now % 1000L) / 10L).toInt())
                delay(16L)
            }
        }
        val amberCol = Color(0xFFFF9F0A)
        val onAmberDark = Color(0xFF2B1700)

        androidx.compose.ui.window.Dialog(
            onDismissRequest = { previewProSkin = null },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(if (isDark) Color(0xFF121316) else pageBg)
                    .systemBarsPadding()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 18.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    // 1. Top Modal Header: Skin Name + Amber PRO Tag + Circular Metal Close
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = targetSkin.localizedName(strings),
                                fontSize = 20.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = titleCol,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            ChronosAmberProBadge(hero = true)
                        }
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .neumorphicCircularShadow(
                                    shadowColor = if (isDark) Color.Black.copy(alpha = 0.82f) else Color(0xFF94A3B8).copy(alpha = 0.36f),
                                    highlightColor = if (isDark) Color.White.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.92f),
                                    contactShadowColor = if (isDark) Color.Black.copy(alpha = 0.90f) else Color(0xFF64748B).copy(alpha = 0.22f),
                                    offsetX = 2.dp,
                                    offsetY = 4.dp,
                                    blurRadius = 10.dp,
                                    highlightBlur = 6.dp
                                )
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(
                                        if (isDark) listOf(Color(0xFF2E3036), Color(0xFF1A1B1F))
                                        else listOf(Color.White, Color(0xFFE6EBF2))
                                    )
                                )
                                .border(
                                    1.dp,
                                    Brush.verticalGradient(
                                        if (isDark) listOf(Color.White.copy(alpha = 0.18f), Color.Black.copy(alpha = 0.65f))
                                        else listOf(Color.White, Color(0xFFCBD5E1))
                                    ),
                                    CircleShape
                                )
                                .clickable { previewProSkin = null },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = null,
                                tint = if (isDark) Color(0xFFDAC3AD) else Color(0xFF475569),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    // 2. Central 1:1 Live Dynamic Skin Stage (Main Dial + Ceramic White Floating Window)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        CompositionLocalProvider(
                            LocalClockSkin provides targetSkin,
                            LocalIsDarkTheme provides targetSkin.isDark
                        ) {
                            HomeClockWidget(
                                config = config.copy(showCentiseconds = true),
                                hasPermission = true,
                                isActive = true,
                                ntpSyncManager = previewNtpManager,
                                onFullscreenClick = null,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        Spacer(modifier = Modifier.height(18.dp))

                        // Live Ceramic White & Crimson Floating Window Replica
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.72f)
                                .shadow(18.dp, RoundedCornerShape(16.dp), spotColor = Color.Black.copy(alpha = 0.85f))
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(Color(0xFFF1F3F5), Color(0xFFE1E4E8), Color(0xFFCFD4DA))
                                    )
                                )
                                .border(1.dp, Color.White.copy(alpha = 0.75f), RoundedCornerShape(16.dp))
                                .padding(10.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(horizontal = 3.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .shadow(6.dp, CircleShape, spotColor = Color(0xFFFF3B30))
                                            .clip(CircleShape)
                                            .background(Color(0xFFFF3B30))
                                    )
                                    Text(
                                        text = strings.floatingHeaderTitle,
                                        fontFamily = JetBrainsMono,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 9.sp,
                                        letterSpacing = 0.8.sp,
                                        color = Color(0xFF334155)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0xFF0B0C0F))
                                        .border(1.dp, Color(0xFF262626), RoundedCornerShape(12.dp))
                                        .padding(vertical = 8.dp, horizontal = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Canvas(modifier = Modifier.matchParentSize()) {
                                        val step = 12.dp.toPx()
                                        val gCol = Color.White.copy(alpha = 0.03f)
                                        var x = step
                                        while (x < size.width) {
                                            drawLine(gCol, Offset(x, 0f), Offset(x, size.height), strokeWidth = 0.6.dp.toPx())
                                            x += step
                                        }
                                        var y = step
                                        while (y < size.height) {
                                            drawLine(gCol, Offset(0f, y), Offset(size.width, y), strokeWidth = 0.6.dp.toPx())
                                            y += step
                                        }
                                    }
                                    Row(verticalAlignment = Alignment.Bottom) {
                                        Text(
                                            text = livePreviewHms,
                                            fontFamily = JetBrainsMono,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 21.sp,
                                            color = Color.White
                                        )
                                        Text(
                                            text = ".$livePreviewMs",
                                            fontFamily = JetBrainsMono,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 14.sp,
                                            color = Color(0xFFFF3B30),
                                            modifier = Modifier.padding(bottom = 1.dp)
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 3.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = strings.floatingDragToMove,
                                        fontFamily = JetBrainsMono,
                                        fontSize = 8.sp,
                                        color = Color(0xFF475569)
                                    )
                                    Text(
                                        text = "±1ms",
                                        fontFamily = JetBrainsMono,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 8.sp,
                                        color = Color(0xFFFF3B30)
                                    )
                                }
                            }
                        }
                    }

                    // 3. Action Buttons Section + Footer
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        val buyLabel = if (isProductReady && !formattedPrice.isNullOrBlank()) {
                            "${proStrings.skinPreviewBuyProBtn} · $formattedPrice"
                        } else {
                            proStrings.skinPreviewBuyProBtn
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .neumorphicRectShadow(
                                    cornerRadius = 12.dp,
                                    shadowColor = amberCol.copy(alpha = if (isDark) 0.28f else 0.20f),
                                    highlightColor = Color.Transparent,
                                    contactShadowColor = amberCol.copy(alpha = 0.14f),
                                    offsetY = 3.dp,
                                    blurRadius = 12.dp
                                )
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(Color(0xFFFFB84D), Color(0xFFFF9F0A), Color(0xFFD97E00))
                                    )
                                )
                                .border(
                                    1.dp,
                                    Color(0xFFD98200).copy(alpha = 0.65f),
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable {
                                    view.performChronosHaptic(HapticCue.SWITCH_ON, isHapticEnabled)
                                    if (activity != null) {
                                        billingManager.launchRemoveAdsPurchase(activity)
                                    } else {
                                        previewProSkin = null
                                        onOpenProUpgrade()
                                    }
                                }
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .align(Alignment.TopCenter)
                                    .background(Color.White.copy(alpha = 0.50f))
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 13.dp, horizontal = 16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = buyLabel,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.5.sp,
                                    color = onAmberDark
                                )
                                Text(
                                    text = strings.removeAdsSubtitle,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = onAmberDark.copy(alpha = 0.8f)
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .neumorphicRectShadow(
                                    cornerRadius = 12.dp,
                                    shadowColor = if (isDark) Color.Black.copy(alpha = 0.75f) else Color(0xFF94A3B8).copy(alpha = 0.30f),
                                    highlightColor = if (isDark) Color.White.copy(alpha = 0.10f) else Color.White,
                                    contactShadowColor = if (isDark) Color.Black.copy(alpha = 0.85f) else Color(0xFF64748B).copy(alpha = 0.18f),
                                    offsetY = 5.dp,
                                    blurRadius = 12.dp
                                )
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    Brush.verticalGradient(
                                        if (isDark) listOf(Color(0xFF2D2E34), Color(0xFF1D1E22))
                                        else listOf(Color.White, Color(0xFFF1F5F9))
                                    )
                                )
                                .border(
                                    1.dp,
                                    if (isDark) Color.White.copy(alpha = 0.12f) else Color(0xFFD5DCE6),
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable(enabled = !isLoadingVideo) {
                                    view.performChronosHaptic(HapticCue.SUBTLE_TAP, isHapticEnabled)
                                    if (activity != null) {
                                        isLoadingVideo = true
                                        rewardedAdManager.showRewardedAd(
                                            activity = activity,
                                            onRewardEarned = {
                                                isLoadingVideo = false
                                                trialManager.grantTrial24Hours()
                                                if (followSystem && targetSkin.isDark && !isSystemDarkMode(context)) {
                                                    onToggleFollowSystem(false)
                                                }
                                                onSelectSkin(targetSkin)
                                                previewProSkin = null
                                                Toast.makeText(context, proStrings.proTrialUnlockedToast, Toast.LENGTH_SHORT).show()
                                            },
                                            onAdUnavailable = {
                                                isLoadingVideo = false
                                                Toast.makeText(context, proStrings.proTrialAdUnavailable, Toast.LENGTH_SHORT).show()
                                            }
                                        )
                                    }
                                }
                                .padding(vertical = 12.dp, horizontal = 14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)
                            ) {
                                VideoTrialBadgeIcon(isDark = isDark)
                                Column(horizontalAlignment = Alignment.Start) {
                                    Text(
                                        text = if (isLoadingVideo) proStrings.proTrialLoadingAd else proStrings.skinPreviewWatchVideoBtn,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.5.sp,
                                        color = titleCol,
                                        maxLines = 2
                                    )
                                    Text(
                                        text = proStrings.proTrialWatchSub,
                                        fontSize = 11.sp,
                                        lineHeight = 14.sp,
                                        color = if (isDark) Color(0xFFDAC3AD).copy(alpha = 0.78f) else Color(0xFF64748B),
                                        maxLines = 2
                                    )
                                }
                            }
                        }

                        Text(
                            text = strings.removeAdsRestoreBtn,
                            fontSize = 11.5.sp,
                            color = if (isDark) Color(0xFFDAC3AD).copy(alpha = 0.6f) else Color(0xFF64748B),
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable {
                                    view.performChronosHaptic(HapticCue.SUBTLE_TAP, isHapticEnabled)
                                    billingManager.restorePurchases(userInitiated = true)
                                }
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SkinOptionCard(
    skin: ClockSkin,
    title: String,
    subtitle: String,
    badgeText: String,
    isProLocked: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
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
    val titleColor = if (isDark) ChronosOnSurface else Color(0xFF1A1B1F)
    val subColor = if (isDark) ChronosOnSurfaceVariant else Color(0xFF5A5D64)
    val proSettingsAccent = if (isDark) ChronosPrimary else Color(0xFFF97316)
    val badgeBg = when {
        skin.isPro -> proSettingsAccent.copy(alpha = 0.16f)
        else -> if (isDark) Color.White.copy(alpha = 0.08f) else Color(0xFFF1F5F9)
    }
    val badgeColor = when {
        skin.isPro -> proSettingsAccent
        else -> subColor
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(cardBg)
            .border(1.dp, cardBorder, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Mini Visual Skin Swatch
        val swatchOuter = when (skin) {
            ClockSkin.OBSIDIAN_DARK -> Color(0xFF18191E)
            ClockSkin.RACING_CRIMSON -> Color(0xFFF3F4F6)
            ClockSkin.PORCELAIN_LIGHT -> Color(0xFFFFFFFF)
        }
        val swatchInner = when (skin) {
            ClockSkin.OBSIDIAN_DARK -> Color(0xFF0D0E11)
            ClockSkin.RACING_CRIMSON -> Color(0xFF111318)
            ClockSkin.PORCELAIN_LIGHT -> Color(0xFFEFF2F7)
        }
        val swatchAccent = when (skin) {
            ClockSkin.OBSIDIAN_DARK -> Color(0xFF34D399)
            ClockSkin.RACING_CRIMSON -> Color(0xFFEF4444)
            ClockSkin.PORCELAIN_LIGHT -> Color(0xFF059669)
        }
        Box(
            modifier = Modifier
                .size(width = 56.dp, height = 44.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(swatchOuter)
                .border(1.dp, Color.Gray.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                .padding(4.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(6.dp))
                    .background(swatchInner)
                    .padding(5.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(swatchAccent)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.75f)
                        .height(5.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(swatchAccent.copy(alpha = 0.85f))
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = titleColor
                )
                if (skin.isPro) {
                    ChronosAmberProBadge()
                }
            }
            Text(
                text = subtitle,
                fontSize = 11.5.sp,
                color = subColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (isSelected) {
            Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = if (isDark) ChronosPrimary else Color(0xFFF97316),
                modifier = Modifier.size(20.dp)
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
                    modifier = Modifier.weight(1f, fill = false),
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.5.sp,
                    lineHeight = 20.sp,
                    color = titleColor,
                    maxLines = 2,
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
                .imePadding()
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
                            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                Text(
                                    text = displayTitle,
                                    fontFamily = FontFamily.SansSerif,
                                    fontWeight = if (isSelected || option.isSystemDefault) FontWeight.SemiBold else FontWeight.Medium,
                                    fontSize = 15.5.sp,
                                    lineHeight = 20.sp,
                                    color = titleColor,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                // Only Follow System has a bottom subtitle (matching Stitch Screen 9 & Screen 2)
                                if (option.isSystemDefault) {
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = strings.languageFollowSystemSubtitle,
                                        fontSize = 12.sp,
                                        lineHeight = 16.sp,
                                        color = subtitleColor,
                                        maxLines = 2,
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
                .imePadding()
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

                                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                        Text(
                                            text = strings.followSystem,
                                            fontFamily = FontFamily.SansSerif,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.5.sp,
                                            lineHeight = 20.sp,
                                            color = titleColor,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = strings.timezoneFollowSystemSubtitle,
                                            fontSize = 12.sp,
                                            lineHeight = 16.sp,
                                            color = subtitleColor,
                                            maxLines = 2,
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
                                        lineHeight = 20.sp,
                                        color = titleColor,
                                        maxLines = 2,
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
    onToggleSnapToEdge: (Boolean) -> Unit,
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
                                lineHeight = 15.sp,
                                color = if (ntpState.status == NtpSyncStatus.SYNCING) accentColor else emeraldColor,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${strings.ntpDetailServer}: $serverStr",
                                fontFamily = JetBrainsMono,
                                fontSize = 10.5.sp,
                                lineHeight = 14.sp,
                                color = subtitleColor,
                                maxLines = 2,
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
                                lineHeight = 14.sp,
                                textAlign = TextAlign.Center,
                                color = accentColor,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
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
                                    fontSize = 12.5.sp,
                                    lineHeight = 16.sp,
                                    textAlign = TextAlign.Center,
                                    color = if (isSelected) accentColor else subtitleColor,
                                    maxLines = 2,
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

            // 7. Snap to Screen Edge Toggle
            TactileSettingToggleCard(
                iconComposable = { DisplayMonitorIcon(tint = iconTint, modifier = Modifier.size(22.dp)) },
                title = strings.settingSnapToEdgeTitle,
                subtitle = strings.settingSnapToEdgeSubtitle,
                checked = config.isSnapToEdgeEnabled,
                onCheckedChange = onToggleSnapToEdge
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
                                lineHeight = 18.sp,
                                color = titleColor,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "$tzPill • $syncPreview",
                                fontFamily = JetBrainsMono,
                                fontSize = 10.5.sp,
                                lineHeight = 14.sp,
                                color = emeraldColor,
                                maxLines = 2,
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
                                    .padding(vertical = 7.dp, horizontal = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = actionLabel,
                                    fontFamily = FontFamily.SansSerif,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.5.sp,
                                    lineHeight = 14.sp,
                                    textAlign = TextAlign.Center,
                                    color = titleColor,
                                    maxLines = 2,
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
fun DesktopWidgetSettingsView(
    config: ClockConfig,
    hasEffectivePro: Boolean = false,
    ntpSyncManager: NtpTimeSyncManager,
    isHapticEnabled: Boolean,
    onToggleWidgetCentiseconds: (Boolean) -> Unit,
    onBack: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val ntpState by ntpSyncManager.syncState.collectAsState()

    var selectedSize by remember { mutableStateOf(ChronosWidgetSize.STANDARD) }
    var pinnedCount by remember { mutableStateOf(ChronosWidgetUpdater.getPinnedWidgetCount(context)) }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                pinnedCount = ChronosWidgetUpdater.getPinnedWidgetCount(context)
                ChronosWidgetUpdater.refreshAllWidgets(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var liveHms by remember { mutableStateOf("12:34:56") }
    var liveCs by remember { mutableStateOf("00") }
    var liveAmPm by remember { mutableStateOf("") }
    var liveDate by remember { mutableStateOf("SUN 12-13") }

    LaunchedEffect(
        config.timezoneMode,
        config.timeZoneId,
        config.is24HourFormat,
        config.isNtpSyncEnabled,
        config.showWidgetCentiseconds,
        selectedSize
    ) {
        val effectiveTzId = if (config.timezoneMode == "system") {
            TimeZone.getDefault().id
        } else {
            config.timeZoneId
        }
        val tz = TimeZone.getTimeZone(effectiveTzId)
        val cal = Calendar.getInstance(tz)
        val dateFmt = SimpleDateFormat("EEE, yyyy-MM-dd", Locale.US).apply { timeZone = tz }
        val shortDateFmt = SimpleDateFormat("EEE MM-dd", Locale.US).apply { timeZone = tz }

        while (true) {
            val nowMs = ntpSyncManager.currentTimeMillis(config.isNtpSyncEnabled)
            cal.timeInMillis = nowMs
            val h = if (config.is24HourFormat) cal.get(Calendar.HOUR_OF_DAY) else cal.get(Calendar.HOUR).let { if (it == 0) 12 else it }
            liveHms = String.format(Locale.US, "%02d:%02d:%02d", h, cal.get(Calendar.MINUTE), cal.get(Calendar.SECOND))
            val cs = ((nowMs % 1000L).let { if (it < 0) it + 1000L else it } / 10L)
            liveCs = String.format(Locale.US, "%02d", cs)
            liveAmPm = if (config.is24HourFormat) "" else if (cal.get(Calendar.AM_PM) == Calendar.AM) "AM" else "PM"
            liveDate = if (selectedSize == ChronosWidgetSize.LARGE) {
                dateFmt.format(cal.time).uppercase(Locale.US)
            } else {
                shortDateFmt.format(cal.time).uppercase(Locale.US)
            }
            delay(if (config.showWidgetCentiseconds) 80L else 250L)
        }
    }

    var showManualGuideDialog by remember { mutableStateOf(false) }

    val pageBg = if (isDark) ChronosSurface else ChronosLightSettingsSurface
    val cardBg = if (isDark) ChronosSurfaceContainer else Color.White
    val cardBorder = if (isDark) Color.White.copy(alpha = 0.07f) else Color(0xFFE4E7EE)
    val wellBg = if (isDark) ChronosSurfaceContainerLowest else Color(0xFFE7E9EF)
    val wellBorder = if (isDark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.05f)
    val accentColor = if (isDark) ChronosPrimary else Color(0xFFF97316)
    val emeraldColor = if (isDark) ChronosEmeraldLaser else Color(0xFF059669)
    val titleColor = if (isDark) ChronosOnSurface else Color(0xFF1A1B1F)
    val subtitleColor = if (isDark) ChronosOnSurfaceVariant else Color(0xFF5A5D64)

    val sizeOptions = listOf(
        ChronosWidgetSize.COMPACT to strings.widgetSizeCompact,
        ChronosWidgetSize.STANDARD to strings.widgetSizeStandard,
        ChronosWidgetSize.LARGE to strings.widgetSizeLarge
    )

    val fullTzPill = formatMainHeaderPillText(config.timezoneMode, config.timeZoneId, config.is24HourFormat)
    val syncBadgeText = when {
        !config.isNtpSyncEnabled -> strings.ntpStatusLocal
        ntpState.status == NtpSyncStatus.SYNCING -> strings.ntpStatusSyncing
        ntpState.status == NtpSyncStatus.SYNCED || ntpState.hasCachedOffset -> {
            if (selectedSize == ChronosWidgetSize.LARGE) {
                "NTP ±${ntpState.accuracyMs}ms (${ntpSyncManager.formatSignedOffset(ntpState.offsetMs)})"
            } else {
                "±${ntpState.accuracyMs}ms"
            }
        }
        else -> strings.ntpStatusLocal
    }

    Scaffold(
        containerColor = pageBg,
        topBar = {
            SettingsTopBar(
                title = strings.settingWidgetTitle,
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
            // 1. Widget Size Segmented Selector
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(
                        elevation = if (isDark) 8.dp else 4.dp,
                        shape = RoundedCornerShape(12.dp),
                        ambientColor = if (isDark) Color.Black else Color.Black.copy(alpha = 0.22f)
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
                            text = strings.widgetSizeSelectorTitle,
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.5.sp,
                            color = titleColor
                        )
                        Text(
                            text = strings.widgetActiveCountLabel(pinnedCount),
                            fontFamily = JetBrainsMono,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = emeraldColor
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
                        sizeOptions.forEach { (sizeOption, label) ->
                            val isSelected = selectedSize == sizeOption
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
                                    .clickable {
                                        view.performChronosHaptic(HapticCue.SELECTION, isHapticEnabled)
                                        selectedSize = sizeOption
                                    }
                                    .padding(vertical = 10.dp, horizontal = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    fontFamily = FontFamily.SansSerif,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 11.5.sp,
                                    lineHeight = 14.5.sp,
                                    textAlign = TextAlign.Center,
                                    color = if (isSelected) accentColor else subtitleColor,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // 2. Live 1:1 Skin-Synced Widget Preview using exact real widget drawables & tokens
            val systemDarkNow = isSystemInDarkTheme()
            val effectiveWidgetSkin = resolveEffectiveClockSkin(config, systemDarkNow, hasEffectivePro)
            val wIsDark = effectiveWidgetSkin.isDark
            val wIsRacing = effectiveWidgetSkin == ClockSkin.RACING_CRIMSON

            val chassisDrawableRes = when {
                selectedSize == ChronosWidgetSize.COMPACT && wIsRacing -> R.drawable.chronos_widget_chassis_compact_racing
                selectedSize == ChronosWidgetSize.COMPACT && wIsDark -> R.drawable.chronos_widget_chassis_compact_dark
                selectedSize == ChronosWidgetSize.COMPACT -> R.drawable.chronos_widget_chassis_compact_light
                wIsRacing -> R.drawable.chronos_widget_chassis_racing
                wIsDark -> R.drawable.chronos_widget_chassis_dark
                else -> R.drawable.chronos_widget_chassis_light
            }
            val screenDrawableRes = when {
                selectedSize == ChronosWidgetSize.COMPACT && wIsRacing -> R.drawable.chronos_widget_screen_compact_racing
                selectedSize == ChronosWidgetSize.COMPACT && wIsDark -> R.drawable.chronos_widget_screen_compact_dark
                selectedSize == ChronosWidgetSize.COMPACT -> R.drawable.chronos_widget_screen_compact_light
                wIsRacing -> R.drawable.chronos_widget_screen_racing
                wIsDark -> R.drawable.chronos_widget_screen_dark
                else -> R.drawable.chronos_widget_screen_light
            }
            val dotDrawableRes = if (wIsRacing) R.drawable.chronos_widget_dot_crimson else R.drawable.chronos_widget_dot_emerald
            val pillDrawableRes = if (wIsRacing) R.drawable.chronos_widget_pill_crimson else R.drawable.chronos_widget_pill_emerald
            val btnDrawableRes = if (wIsRacing || !wIsDark) R.drawable.chronos_widget_float_btn_light else R.drawable.chronos_widget_float_btn_dark
            val btnIconTint = when {
                wIsRacing -> Color(0xFF374151)
                wIsDark -> Color(0xFFE5E7EB)
                else -> Color(0xFF1E293B)
            }
            val wTimeColor = if (wIsDark || wIsRacing) Color.White else Color(0xFF0F172A)
            val wAccentColor = when {
                wIsRacing -> Color(0xFFEF4444)
                wIsDark -> Color(0xFF34D399)
                else -> Color(0xFF059669)
            }
            val wPillTextColor = when {
                wIsRacing -> Color(0xFFB91C1C)
                wIsDark -> Color(0xFF34D399)
                else -> Color(0xFF059669)
            }
            val wTelemetryColor = when {
                wIsRacing -> Color(0xFFDC2626)
                wIsDark -> Color(0xFF34D399)
                else -> Color(0xFF059669)
            }
            val wMutedTextColor = when {
                wIsRacing -> Color(0xFF4B5563)
                wIsDark -> Color(0xFF737986)
                else -> Color(0xFF475569)
            }
            val wDotSepColor = if (wIsDark || wIsRacing) Color(0xFF717682) else Color(0xFF64748B)
            val previewWidthFraction = when (selectedSize) {
                ChronosWidgetSize.COMPACT -> 0.58f
                ChronosWidgetSize.STANDARD -> 0.80f
                ChronosWidgetSize.LARGE -> 1.0f
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(wellBg)
                    .border(1.dp, wellBorder, RoundedCornerShape(14.dp))
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "${strings.widgetPreviewTitle} · ${effectiveWidgetSkin.localizedName(strings)}",
                        fontFamily = JetBrainsMono,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.sp,
                        color = subtitleColor,
                        letterSpacing = 1.2.sp
                    )

                    // Real-drawable Desktop Widget Preview (1:1 parity with home-screen widget)
                    val chassisCorner = if (selectedSize == ChronosWidgetSize.COMPACT) 14.dp else 18.dp
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(previewWidthFraction)
                            .shadow(
                                elevation = if (isDark) 12.dp else 6.dp,
                                shape = RoundedCornerShape(chassisCorner),
                                spotColor = if (isDark) Color.Black else Color(0xFF0F172A).copy(alpha = 0.25f)
                            )
                    ) {
                        AndroidView(
                            factory = { ctx -> android.view.View(ctx) },
                            update = { v -> v.setBackgroundResource(chassisDrawableRes) },
                            modifier = Modifier.matchParentSize()
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    start = if (selectedSize == ChronosWidgetSize.COMPACT) 10.dp else 14.dp,
                                    end = if (selectedSize == ChronosWidgetSize.COMPACT) 10.dp else 14.dp,
                                    top = if (selectedSize == ChronosWidgetSize.COMPACT) 8.dp else 11.dp,
                                    bottom = if (selectedSize == ChronosWidgetSize.COMPACT) 10.dp else 12.dp
                                ),
                            verticalArrangement = Arrangement.spacedBy(
                                if (selectedSize == ChronosWidgetSize.COMPACT) 5.dp else 7.dp
                            )
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    AndroidView(
                                        factory = { ctx -> android.view.View(ctx) },
                                        update = { v -> v.setBackgroundResource(dotDrawableRes) },
                                        modifier = Modifier.size(7.dp)
                                    )
                                    if (selectedSize == ChronosWidgetSize.COMPACT) {
                                        Text(
                                            text = syncBadgeText,
                                            fontFamily = JetBrainsMono,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 8.sp,
                                            color = wTelemetryColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    } else {
                                        val pillShort = if (selectedSize == ChronosWidgetSize.LARGE) {
                                            fullTzPill
                                        } else {
                                            fullTzPill.substringAfter(" / ").ifBlank { fullTzPill }
                                        }
                                        Box(contentAlignment = Alignment.Center) {
                                            AndroidView(
                                                factory = { ctx -> android.view.View(ctx) },
                                                update = { v -> v.setBackgroundResource(pillDrawableRes) },
                                                modifier = Modifier.matchParentSize()
                                            )
                                            Text(
                                                text = pillShort,
                                                fontFamily = JetBrainsMono,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 8.sp,
                                                color = wPillTextColor,
                                                maxLines = 1,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Box(
                                        modifier = Modifier.size(width = 22.dp, height = 17.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        AndroidView(
                                            factory = { ctx -> android.view.View(ctx) },
                                            update = { v -> v.setBackgroundResource(btnDrawableRes) },
                                            modifier = Modifier.matchParentSize()
                                        )
                                        Icon(
                                            painter = painterResource(id = R.drawable.ic_widget_ntp_sync),
                                            contentDescription = null,
                                            tint = btnIconTint,
                                            modifier = Modifier.size(11.dp)
                                        )
                                    }

                                    Box(
                                        modifier = Modifier.size(width = 22.dp, height = 17.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        AndroidView(
                                            factory = { ctx -> android.view.View(ctx) },
                                            update = { v -> v.setBackgroundResource(btnDrawableRes) },
                                            modifier = Modifier.matchParentSize()
                                        )
                                        Icon(
                                            painter = painterResource(id = R.drawable.ic_widget_float_launch),
                                            contentDescription = null,
                                            tint = btnIconTint,
                                            modifier = Modifier.size(11.dp)
                                        )
                                    }
                                }
                            }

                            // Real Recessed Screen Drawable
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                AndroidView(
                                    factory = { ctx -> android.view.View(ctx) },
                                    update = { v -> v.setBackgroundResource(screenDrawableRes) },
                                    modifier = Modifier.matchParentSize()
                                )
                                Row(
                                    modifier = Modifier.padding(
                                        vertical = when (selectedSize) {
                                            ChronosWidgetSize.COMPACT -> 8.dp
                                            ChronosWidgetSize.STANDARD -> 10.dp
                                            ChronosWidgetSize.LARGE -> 12.dp
                                        },
                                        horizontal = 8.dp
                                    ),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = liveHms,
                                        fontFamily = JetBrainsMono,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = when (selectedSize) {
                                            ChronosWidgetSize.COMPACT -> 18.sp
                                            ChronosWidgetSize.STANDARD -> 24.sp
                                            ChronosWidgetSize.LARGE -> 31.sp
                                        },
                                        color = wTimeColor,
                                        maxLines = 1
                                    )
                                    if (config.showWidgetCentiseconds) {
                                        Text(
                                            text = ".",
                                            fontFamily = JetBrainsMono,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = when (selectedSize) {
                                                ChronosWidgetSize.COMPACT -> 12.sp
                                                ChronosWidgetSize.STANDARD -> 16.sp
                                                ChronosWidgetSize.LARGE -> 20.sp
                                            },
                                            color = wDotSepColor,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = liveCs,
                                            fontFamily = JetBrainsMono,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = when (selectedSize) {
                                                ChronosWidgetSize.COMPACT -> 12.sp
                                                ChronosWidgetSize.STANDARD -> 16.sp
                                                ChronosWidgetSize.LARGE -> 20.sp
                                            },
                                            color = wAccentColor,
                                            maxLines = 1
                                        )
                                    }
                                    if (liveAmPm.isNotEmpty()) {
                                        Text(
                                            text = liveAmPm,
                                            modifier = Modifier.padding(start = 3.dp),
                                            fontFamily = JetBrainsMono,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = if (selectedSize == ChronosWidgetSize.COMPACT) 9.sp else 11.sp,
                                            color = wAccentColor
                                        )
                                    }
                                }
                            }

                            if (selectedSize != ChronosWidgetSize.COMPACT) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = liveDate,
                                        fontFamily = JetBrainsMono,
                                        fontWeight = FontWeight.Normal,
                                        fontSize = 9.sp,
                                        color = wMutedTextColor
                                    )
                                    Text(
                                        text = syncBadgeText,
                                        fontFamily = JetBrainsMono,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 9.sp,
                                        color = wTelemetryColor
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2.5 Optional Desktop Widget Centiseconds (.00) Toggle
            TactileSettingToggleCard(
                iconComposable = { DisplayTuneIcon(tint = if (isDark) ChronosOnSurfaceVariant else Color(0xFF5A5D64)) },
                title = strings.widgetCentisecondsTitle,
                subtitle = strings.widgetCentisecondsSubtitle,
                checked = config.showWidgetCentiseconds,
                onCheckedChange = onToggleWidgetCentiseconds
            )

            // 3. One-Tap Pin to Home Screen Button
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(
                        elevation = if (isDark) 8.dp else 4.dp,
                        shape = RoundedCornerShape(12.dp),
                        spotColor = accentColor.copy(alpha = 0.35f)
                    )
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        Brush.horizontalGradient(
                            if (isDark) listOf(ChronosPrimary, ChronosPrimaryContainer)
                            else listOf(Color(0xFFF97316), Color(0xFFFB923C))
                        )
                    )
                    .clickable {
                        view.performChronosHaptic(HapticCue.SWITCH_ON, isHapticEnabled)
                        val sent = ChronosWidgetUpdater.requestPinWidget(context, selectedSize)
                        if (sent) {
                            Toast.makeText(
                                context,
                                strings.widgetPinSentToast,
                                Toast.LENGTH_LONG
                            ).show()
                        } else {
                            showManualGuideDialog = true
                        }
                    }
                    .padding(vertical = 14.dp, horizontal = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = strings.widgetPinBtn,
                    fontFamily = JetBrainsMono,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.5.sp,
                    color = if (isDark) Color(0xFF0A0A0A) else Color.White,
                    letterSpacing = 1.sp
                )
            }

            // 4. How to Add & Sync Explanation Card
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
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = strings.widgetGuideTitle,
                        fontFamily = JetBrainsMono,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = accentColor,
                        letterSpacing = 1.sp
                    )
                    Text(
                        text = strings.widgetGuideDesc,
                        fontSize = 12.5.sp,
                        lineHeight = 18.5.sp,
                        color = titleColor
                    )
                }
            }
        }
    }

    if (showManualGuideDialog) {
        ManualWidgetGuideDialog(
            onDismiss = { showManualGuideDialog = false }
        )
    }
}

@Composable
fun ManualWidgetGuideDialog(onDismiss: () -> Unit) {
    val isDark = LocalIsDarkTheme.current
    val strings = LocalAppStrings.current
    val cardBg = if (isDark) ChronosSurfaceContainer else Color.White
    val borderCol = if (isDark) Color.White.copy(alpha = 0.12f) else Color(0xFFE2E8F0)
    val titleCol = if (isDark) ChronosOnSurface else Color(0xFF0F172A)
    val subCol = if (isDark) ChronosOnSurfaceVariant else Color(0xFF475569)
    val accentCol = if (isDark) ChronosPrimary else Color(0xFFF97316)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = cardBg,
        titleContentColor = titleCol,
        textContentColor = subCol,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                WidgetGridIcon(tint = accentCol, modifier = Modifier.size(20.dp))
                Text(
                    text = strings.widgetGuideDialogTitle,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    color = titleCol
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isDark) ChronosSurfaceContainerLowest else Color(0xFFF1F5F9))
                        .border(1.dp, borderCol, RoundedCornerShape(12.dp))
                        .padding(14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(accentCol.copy(alpha = 0.14f))
                                .border(1.dp, accentCol.copy(alpha = 0.45f), RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            WidgetGridIcon(tint = accentCol, modifier = Modifier.size(22.dp))
                        }
                        Text(
                            text = "→",
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = accentCol
                        )
                        Box(
                            modifier = Modifier
                                .width(108.dp)
                                .height(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isDark) Color(0xFF17191E) else Color.White)
                                .border(1.dp, borderCol, RoundedCornerShape(10.dp))
                                .padding(horizontal = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "12:00:00.00",
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = if (isDark) ChronosPrimary else Color(0xFF0F172A)
                            )
                        }
                    }
                }
                Text(text = strings.widgetGuideStep1, fontSize = 13.sp, lineHeight = 19.sp, color = titleCol)
                Text(text = strings.widgetGuideStep2, fontSize = 13.sp, lineHeight = 19.sp, color = titleCol)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = strings.widgetGuideGotIt,
                    fontWeight = FontWeight.Bold,
                    color = accentCol
                )
            }
        }
    )
}
