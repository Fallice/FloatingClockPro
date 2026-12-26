package com.floating.clock

import android.content.Context
import android.content.Intent
import android.graphics.BlurMaskFilter
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.floating.clock.data.ClockConfig
import com.floating.clock.data.ClockSkin
import com.floating.clock.ui.DisplayMonitorIcon
import com.floating.clock.ui.HapticCue
import com.floating.clock.ui.HomeClockWidget
import com.floating.clock.ui.LockIcon
import com.floating.clock.ui.PowerIcon
import com.floating.clock.ui.RemoveAdsScreen
import com.floating.clock.ui.SettingsGearIcon
import com.floating.clock.ui.SettingsScreen
import com.floating.clock.ui.ShieldAlertIcon
import com.floating.clock.ui.WarningTriangleIcon
import com.floating.clock.ui.neumorphicCircularShadow
import com.floating.clock.ui.neumorphicRectShadow
import com.floating.clock.ui.rememberChronosHaptic
import com.floating.clock.ui.theme.*
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.RequestConfiguration

class MainActivity : ComponentActivity() {

    companion object {
        private const val TAG = "MainActivity"
        const val EXTRA_QUICK_TOGGLE_FLOAT = "extra_quick_toggle_float"
    }

    private lateinit var clockManager: MultiClockManager
    private var pendingWidgetQuickFloat = false

    private val overlayPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { _ ->
        Log.d(TAG, "Permission result received")
        val langCode = if (::clockManager.isInitialized) {
            clockManager.getRepository().languageCode.value
        } else {
            "system"
        }
        val strings = getAppStrings(langCode)
        if (PermissionHelper.hasOverlayPermission(this)) {
            Log.d(TAG, "Permission granted")
            Toast.makeText(this, strings.toastPermissionGranted, Toast.LENGTH_SHORT).show()
            if (pendingWidgetQuickFloat && ::clockManager.isInitialized) {
                pendingWidgetQuickFloat = false
                clockManager.startClock(clockManager.getRepository().getMasterClock().id)
            }
        } else {
            pendingWidgetQuickFloat = false
            Log.w(TAG, "Permission denied")
            Toast.makeText(this, strings.toastPermissionRequired, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleWidgetQuickFloatIntent(intent)
    }

    private fun handleWidgetQuickFloatIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_QUICK_TOGGLE_FLOAT, false) != true) return
        intent.removeExtra(EXTRA_QUICK_TOGGLE_FLOAT)
        if (!::clockManager.isInitialized) return
        if (PermissionHelper.hasOverlayPermission(this)) {
            if (clockManager.isAnyClockActive()) {
                clockManager.stopAllClocks()
            } else {
                clockManager.startClock(clockManager.getRepository().getMasterClock().id)
            }
        } else {
            pendingWidgetQuickFloat = true
            PermissionHelper.requestOverlayPermission(overlayPermissionLauncher)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Log.d(TAG, "MainActivity onCreate")

        clockManager = MultiClockManager.getInstance(this)
        handleWidgetQuickFloatIntent(intent)

        try {
            val requestConfig = MobileAds.getRequestConfiguration().toBuilder()
                .setTagForChildDirectedTreatment(RequestConfiguration.TAG_FOR_CHILD_DIRECTED_TREATMENT_FALSE)
                .setTagForUnderAgeOfConsent(RequestConfiguration.TAG_FOR_UNDER_AGE_OF_CONSENT_FALSE)
                .setMaxAdContentRating(RequestConfiguration.MAX_AD_CONTENT_RATING_G)
                .build()
            MobileAds.setRequestConfiguration(requestConfig)
            MobileAds.initialize(this) {}
        } catch (e: Exception) {
            Log.e(TAG, "Error initializing MobileAds", e)
        }

        try {
            WindowCompat.setDecorFitsSystemWindows(window, false)
            setContent {
                val repository = clockManager.getRepository()
                val billingManager = remember { BillingManager.getInstance(this@MainActivity) }
                LaunchedEffect(billingManager) {
                    billingManager.startConnection()
                }
                val isLifetimePro by billingManager.isAdFree.collectAsState()
                val trialManager = remember { ProTrialManager.getInstance(this@MainActivity) }
                val isTrialActive by trialManager.isTrialActive.collectAsState()
                val trialRemainingMs by trialManager.trialRemainingMs.collectAsState()
                val hasEffectivePro = isLifetimePro || isTrialActive
                val masterConfig by repository.masterClock.collectAsState()
                val themeMode by repository.themeMode.collectAsState()
                val languageCode by repository.languageCode.collectAsState()
                val hapticEnabled by repository.hapticEnabled.collectAsState()
                val systemDark = isSystemInDarkTheme()
                val effectiveSkin = resolveEffectiveClockSkin(masterConfig, systemDark, hasEffectivePro)
                LaunchedEffect(hasEffectivePro, masterConfig.darkSkinId, masterConfig.lightSkinId, masterConfig.manualSkinId) {
                    repository.resetProSkinIfRevoked(hasEffectivePro)
                }
                val settingsIsDark = resolveIsDarkTheme(themeMode, systemDark)
                val isDarkTheme = effectiveSkin.isDark
                val appStrings = remember(languageCode) { getAppStrings(languageCode) }

                LaunchedEffect(isDarkTheme, settingsIsDark) {
                    WindowCompat.setDecorFitsSystemWindows(window, false)
                    WindowInsetsControllerCompat(window, window.decorView).apply {
                        isAppearanceLightStatusBars = !isDarkTheme
                        isAppearanceLightNavigationBars = !isDarkTheme
                    }
                }

                MyApplicationTheme(
                    darkTheme = isDarkTheme,
                    appStrings = appStrings,
                    hapticEnabled = hapticEnabled
                ) {
                    var currentScreen by remember { mutableStateOf("home") }
                    var settingsInitialSubscreen by remember { mutableStateOf("main") }

                    BackHandler(enabled = currentScreen != "home") {
                        currentScreen = "home"
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(if (isDarkTheme) ChronosSurface else ChronosLightSettingsSurface)
                    ) {
                        AnimatedContent(
                            targetState = currentScreen,
                            transitionSpec = {
                                when {
                                    targetState == "remove_ads" -> ContentTransform(
                                        targetContentEnter = slideInVertically(
                                            animationSpec = tween(300, easing = FastOutSlowInEasing)
                                        ) { it },
                                        initialContentExit = fadeOut(animationSpec = tween(220)),
                                        targetContentZIndex = 2f
                                    )
                                    initialState == "remove_ads" && targetState == "home" -> ContentTransform(
                                        targetContentEnter = fadeIn(animationSpec = tween(220)),
                                        initialContentExit = slideOutVertically(
                                            animationSpec = tween(280, easing = FastOutSlowInEasing)
                                        ) { it },
                                        targetContentZIndex = 0f
                                    )
                                    targetState == "settings" -> ContentTransform(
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
                            label = "MainNavigationTransition"
                        ) { screen ->
                            when (screen) {
                                "home" -> {
                                    CompositionLocalProvider(LocalClockSkin provides effectiveSkin) {
                                        MainScreen(
                                            clockManager = clockManager,
                                            billingManager = billingManager,
                                            isAdFree = hasEffectivePro,
                                            isLifetimePro = isLifetimePro,
                                            isTrialActive = isTrialActive,
                                            trialRemainingMs = trialRemainingMs,
                                            onNavigateToPro = { currentScreen = "remove_ads" },
                                            onNavigateToSettings = {
                                                settingsInitialSubscreen = "main"
                                                currentScreen = "settings"
                                            },
                                            onNavigateToWidgets = {
                                                settingsInitialSubscreen = "widgets"
                                                currentScreen = "settings"
                                            },
                                            onLaunchStandby = {
                                                startActivity(Intent(this@MainActivity, StandbyClockActivity::class.java))
                                            },
                                            onRequestPermission = {
                                                if (!PermissionHelper.hasOverlayPermission(this@MainActivity)) {
                                                    PermissionHelper.requestOverlayPermission(overlayPermissionLauncher)
                                                }
                                            }
                                        )
                                    }
                                }
                                "remove_ads" -> {
                                    CompositionLocalProvider(LocalIsDarkTheme provides settingsIsDark) {
                                        RemoveAdsScreen(
                                            billingManager = billingManager,
                                            onBack = { currentScreen = "home" }
                                        )
                                    }
                                }
                                "settings" -> {
                                    CompositionLocalProvider(LocalIsDarkTheme provides settingsIsDark) {
                                        SettingsScreen(
                                            repository = repository,
                                            ntpSyncManager = clockManager.ntpSyncManager,
                                            billingManager = billingManager,
                                            initialSubscreen = settingsInitialSubscreen,
                                            onOpenStandby = {
                                                startActivity(Intent(this@MainActivity, StandbyClockActivity::class.java))
                                            },
                                            onBack = { currentScreen = "home" }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error in onCreate", e)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        // Active floating clock is managed by FloatingClockService foreground service,
        // so rotating or closing MainActivity preserves the user's running clock.
    }
}

@Composable
fun MainScreen(
    clockManager: MultiClockManager,
    billingManager: BillingManager,
    isAdFree: Boolean = false,
    isLifetimePro: Boolean = false,
    isTrialActive: Boolean = false,
    trialRemainingMs: Long = 0L,
    onNavigateToPro: () -> Unit = {},
    onNavigateToSettings: () -> Unit,
    onNavigateToWidgets: () -> Unit = {},
    onLaunchStandby: () -> Unit = {},
    onRequestPermission: () -> Unit
) {
    val repository = clockManager.getRepository()
    val masterConfig by repository.masterClock.collectAsState()
    val isMasterActive by repository.isMasterActive.collectAsState()
    val ntpState by clockManager.ntpSyncManager.syncState.collectAsState()
    val isDark = LocalIsDarkTheme.current
    val strings = LocalAppStrings.current
    val hapticEnabled = LocalHapticEnabled.current
    val triggerHaptic = rememberChronosHaptic(hapticEnabled)
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(masterConfig.isNtpSyncEnabled) {
        if (masterConfig.isNtpSyncEnabled) {
            clockManager.syncNtpNow(force = false)
        }
    }

    var hasPermission by remember { mutableStateOf(PermissionHelper.hasOverlayPermission(context)) }
    var pinnedWidgetCount by remember {
        mutableStateOf(com.floating.clock.widget.ChronosWidgetUpdater.getPinnedWidgetCount(context))
    }
    var homeWidgetPillDismissed by remember {
        mutableStateOf(repository.hasDismissedHomeWidgetPill())
    }
    var showPermissionBottomSheet by remember { mutableStateOf(false) }
    var showStoreReviewModal by remember { mutableStateOf(false) }
    var showWidgetRelayModal by remember { mutableStateOf(false) }
    var showManualWidgetGuide by remember { mutableStateOf(false) }
    var showCloseAdGuideModal by remember { mutableStateOf(false) }
    val proStrings = remember(strings.languageCode) { getProSkinStrings(strings.languageCode) }

    // Refresh permission and widget pin state cleanly whenever returning to foreground
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                pinnedWidgetCount = com.floating.clock.widget.ChronosWidgetUpdater.getPinnedWidgetCount(context)
                val currentPermission = PermissionHelper.hasOverlayPermission(context)
                if (currentPermission != hasPermission) {
                    hasPermission = currentPermission
                    if (currentPermission) {
                        showPermissionBottomSheet = false
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val surfaceColor = if (isDark) ChronosSurface else ChronosLightSurface

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = surfaceColor,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            modifier = Modifier.drawBehind {
                // 0. Micro-machined 24dp Titanium / Porcelain Dot Grid Texture
                val stepPx = 24.dp.toPx()
                val dotRadius = 0.85.dp.toPx()
                val dotColor = if (isDark) {
                    Color.White.copy(alpha = 0.032f)
                } else {
                    Color.Black.copy(alpha = 0.045f)
                }
                var y = stepPx / 2f
                while (y < size.height) {
                    var x = stepPx / 2f
                    while (x < size.width) {
                        drawCircle(
                            color = dotColor,
                            radius = dotRadius,
                            center = Offset(x, y)
                        )
                        x += stepPx
                    }
                    y += stepPx
                }

                // 1. Upper Radial Ambient Lighting behind Clock Card
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = if (isDark) listOf(
                            Color(0xFF2D3441).copy(alpha = 0.28f),
                            Color.Transparent
                        ) else listOf(
                            Color.White.copy(alpha = 0.80f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.5f, size.height * 0.20f),
                        radius = size.width * 0.85f
                    ),
                    center = Offset(size.width * 0.5f, size.height * 0.20f),
                    radius = size.width * 0.85f
                )

                // 2. Lower Radial Ambient Lighting behind START Button
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = if (isDark) listOf(
                            Color(0xFF1E232C).copy(alpha = 0.35f),
                            Color.Transparent
                        ) else listOf(
                            Color.White.copy(alpha = 0.75f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.5f, size.height * 0.68f),
                        radius = size.width * 0.85f
                    ),
                    center = Offset(size.width * 0.5f, size.height * 0.68f),
                    radius = size.width * 0.85f
                )

                // 3. Top Specular Accent Light Rim (Subtle Hardware Accent)
                drawLine(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            if (isDark) Color.White.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.90f),
                            Color.Transparent
                        )
                    ),
                    start = Offset(size.width * 0.25f, 1f),
                    end = Offset(size.width * 0.75f, 1f),
                    strokeWidth = 2.dp.toPx()
                )
            }
        ) { _ ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .displayCutoutPadding()
                    .padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Top Section - Timezone Header (Screen 15/3 Dark & Screen 8/12 Light)
                TimezoneHeader(
                    config = masterConfig,
                    ntpState = ntpState,
                    ntpSyncManager = clockManager.ntpSyncManager,
                    hasEffectivePro = isAdFree,
                    onProClick = {
                        triggerHaptic(HapticCue.SUBTLE_TAP)
                        onNavigateToPro()
                    },
                    onSyncNtpClick = {
                        if (masterConfig.isNtpSyncEnabled) {
                            triggerHaptic(HapticCue.SUBTLE_TAP)
                            clockManager.syncNtpNow(force = true)
                        }
                    },
                    onSettingsClick = onNavigateToSettings
                )

                Spacer(modifier = Modifier.weight(1.85f))

                // Central Inset Digital Clock Display Unit
                HomeClockWidget(
                    config = masterConfig,
                    hasPermission = hasPermission,
                    isActive = isMasterActive,
                    ntpSyncManager = clockManager.ntpSyncManager,
                    onFullscreenClick = {
                        triggerHaptic(HapticCue.SUBTLE_TAP)
                        onLaunchStandby()
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Direct Grant Notice Banner (Screen 3 / Screen 12) if permission is missing:
                // Fixed-height slot keeps HomeClockWidget and TactileFloatingTrigger locked in place
                if (!hasPermission) {
                    DirectGrantBanner(
                        onDirectNavigateToSettings = onRequestPermission
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        androidx.compose.animation.AnimatedVisibility(
                            visible = isMasterActive,
                            enter = fadeIn(animationSpec = tween(200)),
                            exit = fadeOut(animationSpec = tween(160))
                        ) {
                            OverlayQuickLockPill(
                                isLocked = masterConfig.isLocked,
                                onToggle = {
                                    val nextLocked = !masterConfig.isLocked
                                    triggerHaptic(if (nextLocked) HapticCue.SWITCH_ON else HapticCue.SWITCH_OFF)
                                    repository.setOverlayLocked(nextLocked)
                                }
                            )
                        }
                        androidx.compose.animation.AnimatedVisibility(
                            visible = !isMasterActive && pinnedWidgetCount == 0 && !homeWidgetPillDismissed,
                            enter = fadeIn(animationSpec = tween(200)),
                            exit = fadeOut(animationSpec = tween(160))
                        ) {
                            val pillBg = if (isDark) Color(0xFF1A1D24).copy(alpha = 0.92f) else Color.White.copy(alpha = 0.95f)
                            val pillBorder = if (isDark) Color.White.copy(alpha = 0.14f) else Color(0xFFE2E8F0)
                            val pillTextCol = if (isDark) ChronosOnSurfaceVariant else Color(0xFF475569)
                            val iconTint = if (isDark) ChronosPrimary else Color(0xFFF97316)
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(pillBg)
                                    .border(1.dp, pillBorder, RoundedCornerShape(50))
                                    .clickable {
                                        triggerHaptic(HapticCue.SUBTLE_TAP)
                                        homeWidgetPillDismissed = true
                                        repository.markHomeWidgetPillDismissed()
                                        onNavigateToWidgets()
                                    }
                                    .padding(horizontal = 14.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                com.floating.clock.ui.WidgetGridIcon(tint = iconTint, modifier = Modifier.size(13.dp))
                                Text(
                                    text = strings.homeWidgetPromptPill,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = pillTextCol,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = iconTint,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.weight(0.35f))

                // Tactile Circular Power / Floating Trigger + aligned helper / Close-Ad row
                TactileFloatingTrigger(
                    isMasterActive = isMasterActive,
                    hasPermission = hasPermission,
                    showCloseAdAction = !isLifetimePro && !isTrialActive,
                    closeAdText = proStrings.homeCloseAdBtn,
                    onCloseAdClick = {
                        triggerHaptic(HapticCue.SUBTLE_TAP)
                        showCloseAdGuideModal = true
                    },
                    onClick = {
                        if (!hasPermission) {
                            triggerHaptic(HapticCue.SUBTLE_TAP)
                            showPermissionBottomSheet = true
                        } else {
                            if (isMasterActive) {
                                triggerHaptic(HapticCue.SWITCH_OFF)
                                clockManager.stopClock(masterConfig.id)
                                val stopCount = repository.incrementOverlayStopCount()
                                if (stopCount == 1 && pinnedWidgetCount == 0 && !repository.hasShownWidgetPrompt()) {
                                    repository.markWidgetPromptShown()
                                    showWidgetRelayModal = true
                                } else if (stopCount == 3 && !repository.hasShownStoreReviewPrompt()) {
                                    repository.markStoreReviewPromptShown()
                                    showStoreReviewModal = true
                                }
                            } else {
                                triggerHaptic(HapticCue.SWITCH_ON)
                                clockManager.startClock(masterConfig.id)
                            }
                        }
                    }
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Fixed bottom slot directly inside Column (never pushed off screen, zero shift when ads toggle)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        !isLifetimePro && !isTrialActive -> {
                            BannerAdContainer()
                        }
                        !isLifetimePro && isTrialActive -> {
                            val trialAccent = if (LocalClockSkin.current == ClockSkin.RACING_CRIMSON) {
                                Color(0xFFEF4444)
                            } else if (isDark) {
                                ChronosEmeraldLaser
                            } else {
                                Color(0xFF059669)
                            }
                            val upgradeLabel = proStrings.proModalTitle
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = 320.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        Brush.verticalGradient(
                                            colors = if (isDark) listOf(
                                                Color.White.copy(alpha = 0.08f),
                                                Color.Transparent
                                            ) else listOf(
                                                Color(0xFFE2E8F0),
                                                Color(0xFFCBD5E1)
                                            )
                                        )
                                    )
                                    .padding(1.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(if (isDark) Color(0xFF111215).copy(alpha = 0.92f) else Color.White)
                                        .border(
                                            1.dp,
                                            if (isDark) Color.White.copy(alpha = 0.05f) else Color(0xFFE2E8F0),
                                            RoundedCornerShape(7.dp)
                                        )
                                        .clickable {
                                            triggerHaptic(HapticCue.SUBTLE_TAP)
                                            onNavigateToPro()
                                        }
                                        .padding(horizontal = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.5.dp)
                                                .shadow(6.dp, CircleShape, spotColor = trialAccent)
                                                .clip(CircleShape)
                                                .background(trialAccent)
                                        )
                                        Text(
                                            text = "${proStrings.homeTrialBannerPrefix} · ${ProTrialManager.formatCountdown(trialRemainingMs)}",
                                            fontFamily = JetBrainsMono,
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 11.5.sp,
                                            color = if (isDark) Color(0xFFE5E7EB) else Color(0xFF0F172A),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "$upgradeLabel ›",
                                        fontFamily = JetBrainsMono,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 11.sp,
                                        color = Color(0xFFFF9F0A),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
            }
        }

        // Half-screen BottomSheet Permission Guidance Modal (Screen 3 Dark & Screen 12 Light)
        OverlayPermissionBottomSheet(
            visible = showPermissionBottomSheet,
            onDismiss = { showPermissionBottomSheet = false },
            onOpenSettingsAndGrant = {
                showPermissionBottomSheet = false
                onRequestPermission()
            }
        )

        // First-stop Store Review Guidance Modal
        BackHandler(enabled = showStoreReviewModal) {
            showStoreReviewModal = false
        }
        StoreReviewBottomSheet(
            visible = showStoreReviewModal,
            onDismiss = { showStoreReviewModal = false },
            onRateNow = {
                showStoreReviewModal = false
                openAppStoreForReview(context, strings.reviewStoreUnavailableToast)
            }
        )

        // First-stop Desktop Widget BottomSheet (matching StoreReviewBottomSheet / OverlayPermissionBottomSheet)
        BackHandler(enabled = showWidgetRelayModal) {
            showWidgetRelayModal = false
        }
        WidgetRelayBottomSheet(
            visible = showWidgetRelayModal,
            onDismiss = { showWidgetRelayModal = false },
            onAddToHome = {
                showWidgetRelayModal = false
                val sent = com.floating.clock.widget.ChronosWidgetUpdater.requestPinWidget(
                    context,
                    com.floating.clock.widget.ChronosWidgetSize.STANDARD
                )
                if (sent) {
                    android.widget.Toast.makeText(
                        context,
                        strings.widgetPinSentToast,
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                } else {
                    showManualWidgetGuide = true
                }
            }
        )

        if (showManualWidgetGuide) {
            com.floating.clock.ui.ManualWidgetGuideDialog(
                onDismiss = { showManualWidgetGuide = false }
            )
        }

        if (showCloseAdGuideModal) {
            CloseAdFullScreenModal(
                billingManager = billingManager,
                onDismiss = { showCloseAdGuideModal = false },
                onTrialActivated = {
                    showCloseAdGuideModal = false
                }
            )
        }
    }
}

@Composable
fun TimezoneHeader(
    config: ClockConfig,
    ntpState: NtpSyncState,
    ntpSyncManager: NtpTimeSyncManager,
    hasEffectivePro: Boolean = false,
    onProClick: () -> Unit = {},
    onSyncNtpClick: () -> Unit,
    onSettingsClick: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val isRacing = LocalClockSkin.current == ClockSkin.RACING_CRIMSON
    val strings = LocalAppStrings.current

    // Synchronized with Settings Timezone Selection (no underscores, spaces used)
    val pillText = remember(config.timezoneMode, config.timeZoneId, config.is24HourFormat) {
        formatMainHeaderPillText(
            timezoneMode = config.timezoneMode,
            effectiveTimeZoneId = config.timeZoneId,
            is24HourFormat = config.is24HourFormat
        )
    }

    // Pulsing radar animation
    val infiniteTransition = rememberInfiniteTransition(label = "ping_transition")
    val pingScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 2.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ping_scale"
    )
    val pingAlpha by infiniteTransition.animateFloat(
        initialValue = 0.75f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ping_alpha"
    )

    val pillBg = if (isDark) Color(0xFF141519).copy(alpha = 0.8f) else Color.White.copy(alpha = 0.92f)
    val pillBorder = if (isDark) Color.White.copy(alpha = 0.05f) else Color(0xFFE2E8F0)
    val pillTextColor = if (isDark) ChronosOnSurface else Color(0xFF1E293B)
    val dotColor = if (isRacing) Color(0xFFEF4444) else if (isDark) ChronosSecondary else Color(0xFF10B981)

    val gearShadowColor = if (isDark) Color.Black.copy(alpha = 0.92f) else Color(0xFFB8C1CE).copy(alpha = 0.75f)
    val gearHighlightColor = if (isDark) Color.White.copy(alpha = 0.16f) else Color.White
    val gearBgBrush = if (isDark) {
        Brush.linearGradient(
            colors = listOf(
                Color(0xFF2C303A),
                Color(0xFF17181D),
                Color(0xFF0F1014)
            ),
            start = Offset.Zero,
            end = Offset.Infinite
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                Color(0xFFFFFFFF),
                Color(0xFFEAEEF4),
                Color(0xFFDDE3EC)
            ),
            start = Offset.Zero,
            end = Offset.Infinite
        )
    }
    val gearBorderBrush = if (isDark) {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.20f),
                Color.White.copy(alpha = 0.04f),
                Color.Black.copy(alpha = 0.60f)
            ),
            start = Offset.Zero,
            end = Offset.Infinite
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                Color.White,
                Color(0xFFD8E0EA),
                Color(0xFFBCC5D3)
            ),
            start = Offset.Zero,
            end = Offset.Infinite
        )
    }
    val gearIconTint = if (isDark) Color(0xFFA0A5B0) else Color(0xFF475569)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 18.dp, bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Empty placeholder for balance
            Spacer(modifier = Modifier.size(38.dp))

            // Center Pill (weighted so it NEVER squeezes the circular Settings button)
            Box(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .padding(horizontal = 8.dp)
                    .shadow(
                        elevation = if (isDark) 0.dp else 3.dp,
                        shape = RoundedCornerShape(9999.dp),
                        ambientColor = Color.Black.copy(alpha = 0.18f),
                        spotColor = Color.Black.copy(alpha = 0.14f)
                    )
                    .clip(RoundedCornerShape(9999.dp))
                    .background(pillBg)
                    .border(
                        width = 1.dp,
                        color = pillBorder,
                        shape = RoundedCornerShape(9999.dp)
                    )
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    // Pulsing indicator dot
                    Box(
                        modifier = Modifier.size(7.5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.5.dp)
                                .scale(pingScale)
                                .clip(CircleShape)
                                .background(dotColor.copy(alpha = pingAlpha))
                        )
                        Box(
                            modifier = Modifier
                                .size(7.5.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                                .shadow(6.dp, CircleShape, spotColor = dotColor)
                        )
                    }

                    Text(
                        text = pillText,
                        fontFamily = JetBrainsMono,
                        fontWeight = FontWeight.Medium,
                        fontSize = 10.5.sp,
                        color = pillTextColor,
                        letterSpacing = 0.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )

                    if (hasEffectivePro) {
                        val proTextColor = when {
                            isRacing -> Color(0xFFFCA5A5)
                            isDark -> Color(0xFF6EE7B7)
                            else -> Color(0xFF047857)
                        }
                        val proBgColor = when {
                            isRacing -> Color(0xFF450A0A).copy(alpha = 0.72f)
                            isDark -> Color(0xFF022C22).copy(alpha = 0.72f)
                            else -> Color(0xFFECFDF5)
                        }
                        val proBorderColor = when {
                            isRacing -> Color(0xFFEF4444).copy(alpha = 0.80f)
                            isDark -> Color(0xFF34D399).copy(alpha = 0.80f)
                            else -> Color(0xFF10B981).copy(alpha = 0.75f)
                        }
                        // Slim, static pill PRO badge (no breathing animation)
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(9999.dp))
                                .background(proBgColor)
                                .border(0.8.dp, proBorderColor, RoundedCornerShape(9999.dp))
                                .padding(horizontal = 6.dp, vertical = 1.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "PRO",
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.Bold,
                                fontSize = 9.sp,
                                lineHeight = 11.sp,
                                color = proTextColor,
                                letterSpacing = 0.8.sp,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            // Tactile Circular Settings Button (Screen 15 Dark / Screen 8 Light with true skeuomorphic shadow)
            val triggerHaptic = rememberChronosHaptic(LocalHapticEnabled.current)
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .neumorphicCircularShadow(
                        elevation = 8.dp,
                        shadowColor = gearShadowColor,
                        highlightColor = gearHighlightColor,
                        offsetX = 4.dp,
                        offsetY = 6.dp,
                        blurRadius = 12.dp,
                        highlightBlur = 8.dp
                    )
                    .clip(CircleShape)
                    .background(brush = gearBgBrush)
                    .border(
                        width = 1.dp,
                        brush = gearBorderBrush,
                        shape = CircleShape
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            triggerHaptic(HapticCue.SUBTLE_TAP)
                            onSettingsClick()
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                SettingsGearIcon(
                    tint = gearIconTint,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Interactive NTP Sync Subline (tap to trigger manual millisecond re-calibration)
        val syncBadgeText = when {
            !config.isNtpSyncEnabled -> strings.ntpStatusLocal
            ntpState.status == NtpSyncStatus.SYNCING -> strings.ntpStatusSyncing
            ntpState.status == NtpSyncStatus.SYNCED || ntpState.hasCachedOffset -> {
                val signedOffset = ntpSyncManager.formatSignedOffset(ntpState.offsetMs)
                "±${ntpState.accuracyMs}ms ($signedOffset)"
            }
            else -> strings.ntpStatusLocal
        }
        val syncBadgeColor = when {
            !config.isNtpSyncEnabled -> if (isDark) Color(0xFF6E7380) else Color(0xFF64748B)
            ntpState.status == NtpSyncStatus.SYNCING -> if (isDark) Color(0xFFFBBF24) else Color(0xFFD97706)
            ntpState.status == NtpSyncStatus.SYNCED || ntpState.hasCachedOffset ->
                if (isRacing) Color(0xFFEF4444) else if (isDark) ChronosEmeraldLaser else Color(0xFF059669)
            else -> if (isDark) Color(0xFF9CA3AF) else Color(0xFF64748B)
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(
                    enabled = config.isNtpSyncEnabled,
                    onClick = onSyncNtpClick
                )
                .padding(horizontal = 8.dp, vertical = 2.dp)
        ) {
            Text(
                text = if (config.isNtpSyncEnabled) strings.ntpSyncSubline else strings.localClockSubline,
                fontFamily = JetBrainsMono,
                fontSize = 10.sp,
                color = if (isDark) Color(0xFF6E7380) else Color(0xFF64748B),
                letterSpacing = 0.8.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "•",
                fontSize = 10.sp,
                color = if (isDark) Color(0xFF4A4E58) else Color(0xFF94A3B8)
            )
            Text(
                text = syncBadgeText,
                fontFamily = JetBrainsMono,
                fontWeight = FontWeight.SemiBold,
                fontSize = 10.sp,
                color = syncBadgeColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun DirectGrantBanner(
    onDirectNavigateToSettings: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val strings = LocalAppStrings.current

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val bannerScale by animateFloatAsState(
        targetValue = if (isPressed) 0.98f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "banner_press_scale"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "banner_amber_pulse")
    val dotPulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "banner_dot_alpha"
    )

    val shadowColor = if (isDark) Color.Black.copy(alpha = 0.78f) else Color(0xFFD97706).copy(alpha = 0.18f)
    val highlightColor = if (isDark) Color.White.copy(alpha = 0.08f) else Color.White
    val cardBg = if (isDark) Color(0xFF17181D) else Color(0xFFFFFBEB)
    val cardBorder = if (isDark) Color(0xFFF59E0B).copy(alpha = 0.26f) else Color(0xFFF59E0B).copy(alpha = 0.42f)
    val iconBoxBg = if (isDark) Color(0xFFF59E0B).copy(alpha = 0.10f) else Color(0xFFFEF3C7)
    val iconTint = if (isDark) Color(0xFFFBBF24) else Color(0xFFD97706)
    val titleColor = if (isDark) Color(0xFFFCD34D) else Color(0xFF92400E)
    val subtitleColor = if (isDark) Color(0xFF9CA3AF) else Color(0xFF64748B)
    val grantBadgeBg = if (isDark) Color(0xFFF59E0B).copy(alpha = 0.15f) else Color(0xFFFEF3C7)
    val grantBadgeText = if (isDark) Color(0xFFFCD34D) else Color(0xFFB45309)

    val triggerHaptic = rememberChronosHaptic(LocalHapticEnabled.current)

    // Exact match to Screen 3 Dark & Screen 12 Light (#direct-grant-banner):
    // Clicking anywhere on the card or the GRANT badge directly jumps to system overlay settings
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .scale(bannerScale)
            .neumorphicRectShadow(
                cornerRadius = 12.dp,
                shadowColor = shadowColor,
                highlightColor = highlightColor,
                offsetY = 6.dp,
                blurRadius = 18.dp
            )
            .clip(RoundedCornerShape(12.dp))
            .background(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color(0xFFF59E0B).copy(alpha = 0.38f),
                        if (isDark) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.85f),
                        Color(0xFFF59E0B).copy(alpha = 0.28f)
                    )
                )
            )
            .padding(1.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    triggerHaptic(HapticCue.SUBTLE_TAP)
                    onDirectNavigateToSettings()
                }
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(11.dp))
                .background(cardBg)
                .border(
                    width = 1.dp,
                    color = cardBorder,
                    shape = RoundedCornerShape(11.dp)
                )
                .padding(horizontal = 12.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Hollow Glowing Warning Triangle Box
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(iconBoxBg)
                        .border(
                            width = 1.dp,
                            color = Color(0xFFF59E0B).copy(alpha = 0.32f),
                            shape = RoundedCornerShape(8.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    WarningTriangleIcon(
                        tint = iconTint,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = strings.bannerPermissionTitle,
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            lineHeight = 14.5.sp,
                            color = titleColor,
                            letterSpacing = 0.8.sp,
                            modifier = Modifier.weight(1f, fill = false)
                        )

                        Spacer(modifier = Modifier.width(6.dp))

                        // Glowing amber pulse dot next to title
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFFBBF24).copy(alpha = dotPulseAlpha))
                                .shadow(6.dp, CircleShape, spotColor = Color(0xFFF59E0B))
                        )
                    }

                    Spacer(modifier = Modifier.height(3.dp))

                    Text(
                        text = strings.bannerPermissionSubtitle,
                        fontSize = 10.5.sp,
                        lineHeight = 14.sp,
                        color = subtitleColor
                    )
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            // Sleek translucent glowing GRANT badge (0371934ef4584dc4bbc5a1e818746f09)
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(grantBadgeBg)
                    .border(
                        width = 1.dp,
                        color = Color(0xFFF59E0B).copy(alpha = 0.42f),
                        shape = RoundedCornerShape(4.dp)
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            triggerHaptic(HapticCue.SUBTLE_TAP)
                            onDirectNavigateToSettings()
                        }
                    )
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = strings.bannerGrantBtn,
                    fontFamily = JetBrainsMono,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    color = grantBadgeText,
                    letterSpacing = 0.8.sp,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
fun OverlayQuickLockPill(
    isLocked: Boolean,
    onToggle: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val strings = LocalAppStrings.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium),
        label = "lock_pill_scale"
    )

    val pillBg = when {
        isLocked && isDark -> Color(0xFF2B2010)
        isLocked -> Color(0xFFFEF3C7)
        isDark -> Color(0xFF1A1C22)
        else -> Color.White
    }
    val pillBorder = when {
        isLocked -> Color(0xFFF59E0B).copy(alpha = 0.55f)
        isDark -> Color.White.copy(alpha = 0.10f)
        else -> Color(0xFFE2E8F0)
    }
    val contentTint = when {
        isLocked && isDark -> Color(0xFFFBBF24)
        isLocked -> Color(0xFFD97706)
        isDark -> Color(0xFF9CA3AF)
        else -> Color(0xFF475569)
    }

    Box(
        modifier = Modifier
            .scale(scale)
            .shadow(
                elevation = if (isDark) 6.dp else 3.dp,
                shape = RoundedCornerShape(999.dp),
                ambientColor = if (isLocked) Color(0xFFF59E0B).copy(alpha = 0.35f) else Color.Black.copy(alpha = 0.25f)
            )
            .clip(RoundedCornerShape(999.dp))
            .background(pillBg)
            .border(1.dp, pillBorder, RoundedCornerShape(999.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onToggle
            )
            .padding(horizontal = 16.dp, vertical = 9.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LockIcon(
                tint = contentTint,
                isLocked = isLocked,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = if (isLocked) strings.homeUnlockToggle else strings.homeLockToggle,
                fontFamily = JetBrainsMono,
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.sp,
                color = contentTint,
                letterSpacing = 0.9.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun TactileFloatingTrigger(
    isMasterActive: Boolean,
    hasPermission: Boolean,
    showCloseAdAction: Boolean = false,
    closeAdText: String = "",
    onCloseAdClick: () -> Unit = {},
    onClick: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val strings = LocalAppStrings.current

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    var isMicroBouncing by remember { mutableStateOf(false) }

    LaunchedEffect(isMicroBouncing) {
        if (isMicroBouncing) {
            kotlinx.coroutines.delay(140)
            isMicroBouncing = false
        }
    }

    val depressed = isPressed || isMicroBouncing

    // Breathing glow animation
    val infiniteTransition = rememberInfiniteTransition(label = "tactile_breathing")
    val standbyPulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.65f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(2800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "standby_pulse_alpha"
    )
    val activeLaserGlow by infiniteTransition.animateFloat(
        initialValue = 0.70f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "active_laser_glow"
    )
    val standbyShadowOffset by infiniteTransition.animateFloat(
        initialValue = 10f,
        targetValue = 14f,
        animationSpec = infiniteRepeatable(
            animation = tween(3600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "standby_shadow_offset"
    )
    val warningDotPulse by infiniteTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "warning_dot_pulse"
    )

    // Physical micro-switch depression & spring-back
    val buttonScale by animateFloatAsState(
        targetValue = if (depressed) 0.96f else 1f,
        animationSpec = spring(
            dampingRatio = 0.55f,
            stiffness = Spring.StiffnessMedium
        ),
        label = "button_spring_scale"
    )
    val capScale by animateFloatAsState(
        targetValue = if (depressed) 0.98f else 1f,
        animationSpec = tween(150),
        label = "cap_spring_scale"
    )

    val outerShadowColor = if (isDark) Color.Black.copy(alpha = 0.92f) else Color(0xFFB5BECA).copy(alpha = 0.80f)
    val outerHighlightColor = if (isDark) {
        Color.White.copy(alpha = if (depressed) 0.04f else 0.12f)
    } else {
        Color.White.copy(alpha = if (depressed) 0.65f else 0.98f)
    }

    val isRacing = LocalClockSkin.current == ClockSkin.RACING_CRIMSON
    val tier1Colors = when {
        isRacing -> listOf(Color(0xFFFFFFFF), Color(0xFFE6E9EF), Color(0xFFD0D5DF))
        isDark && isMasterActive -> listOf(Color(0xFF22362A), Color(0xFF132219), Color(0xFF0B140E))
        isDark -> listOf(Color(0xFF2E323C), Color(0xFF18191E), Color(0xFF0E0F13))
        isMasterActive -> listOf(Color(0xFFECFDF5), Color(0xFFD1FAE5), Color(0xFFA7F3D0))
        else -> listOf(Color(0xFFFFFFFF), Color(0xFFE6EAF0), Color(0xFFD5DCE6))
    }

    val activeAccent = if (isRacing) Color(0xFFEF4444) else ChronosEmeraldLaser
    val tier1BorderColors = when {
        isMasterActive -> listOf(
            activeAccent.copy(alpha = 0.85f * activeLaserGlow),
            activeAccent.copy(alpha = 0.25f),
            if (isRacing) Color.Black.copy(alpha = 0.70f)
            else if (isDark) Color.Black.copy(alpha = 0.70f)
            else Color(0xFF059669).copy(alpha = 0.35f)
        )
        isDark -> listOf(
            Color.White.copy(alpha = 0.22f),
            Color.White.copy(alpha = 0.04f),
            Color.Black.copy(alpha = 0.80f)
        )
        else -> listOf(
            Color.White,
            Color(0xFFD8E0EA),
            Color(0xFFBCC5D3)
        )
    }

    val tier2Colors = if (isDark) {
        listOf(Color(0xFF262932), Color(0xFF191B21), Color(0xFF121316))
    } else {
        listOf(Color(0xFFF8FAFC), Color(0xFFE2E8F0), Color(0xFFCBD5E1))
    }

    val tier3Colors = when {
        isRacing && isMasterActive -> listOf(Color(0xFF281216), Color(0xFF180B0D))
        isDark && isMasterActive -> listOf(Color(0xFF1D2F25), Color(0xFF111C16))
        isDark && depressed -> listOf(Color(0xFF14161B), Color(0xFF1C1E24))
        isDark -> listOf(Color(0xFF262932), Color(0xFF15161A))
        isMasterActive -> listOf(Color(0xFFFFFFFF), Color(0xFFECFDF5))
        depressed -> listOf(Color(0xFFE2E8F0), Color(0xFFF1F5F9))
        else -> listOf(Color(0xFFFFFFFF), Color(0xFFE8ECF2))
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        // Outer Stage Container holding the Button and its Unclipped Neumorphic / Emerald Glow
        Box(
            modifier = Modifier.size(236.dp),
            contentAlignment = Alignment.Center
        ) {
            // Active Ambient Bloom Halo OR Standby Subtle White Breathing Halo (9fcd6b06)
            if (isMasterActive) {
                androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val buttonRadius = 96.dp.toPx()
                    drawIntoCanvas { canvas ->
                        val native = canvas.nativeCanvas
                        val bloomPaint = android.graphics.Paint().apply {
                            isAntiAlias = true
                            color = android.graphics.Color.argb(
                                ((if (isDark) 0.40f else 0.28f) * activeLaserGlow * 255).toInt().coerceIn(0, 255),
                                if (isRacing) 239 else 16,
                                if (isRacing) 68 else 185,
                                if (isRacing) 68 else 129
                            )
                            maskFilter = BlurMaskFilter(28.dp.toPx(), BlurMaskFilter.Blur.NORMAL)
                        }
                        native.drawCircle(center.x, center.y, buttonRadius, bloomPaint)
                    }
                }
            } else if (isDark) {
                // Soft white standby breathing halo matching Stitch standbyBreathing
                androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val buttonRadius = 96.dp.toPx()
                    drawIntoCanvas { canvas ->
                        val native = canvas.nativeCanvas
                        val breatheFactor = ((standbyPulseAlpha - 0.65f) / 0.30f).coerceIn(0f, 1f)
                        val haloAlpha = (if (isRacing) 0.04f + 0.10f * breatheFactor else 0.02f + 0.05f * breatheFactor)
                        val haloPaint = android.graphics.Paint().apply {
                            isAntiAlias = true
                            color = android.graphics.Color.argb(
                                (haloAlpha * 255).toInt().coerceIn(0, 255),
                                255, 255, 255
                            )
                            maskFilter = BlurMaskFilter(22.dp.toPx(), BlurMaskFilter.Blur.NORMAL)
                        }
                        native.drawCircle(center.x, center.y, buttonRadius, haloPaint)
                    }
                }
            }

            // Tier 1: Raised Tactile Button Body (~192dp) with True Dual Neumorphic Shadow
            Box(
                modifier = Modifier
                    .size(192.dp)
                    .scale(buttonScale)
                    .neumorphicCircularShadow(
                        elevation = if (depressed) 6.dp else 16.dp,
                        shadowColor = outerShadowColor,
                        highlightColor = outerHighlightColor,
                        offsetX = if (depressed) 3.dp else 6.dp,
                        offsetY = if (depressed) 4.dp else standbyShadowOffset.dp,
                        blurRadius = if (depressed) 10.dp else 24.dp,
                        highlightBlur = if (depressed) 4.dp else 14.dp
                    )
                    .clip(CircleShape)
                    .background(
                        brush = Brush.linearGradient(
                            colors = tier1Colors,
                            start = Offset.Zero,
                            end = Offset.Infinite
                        )
                    )
                    .border(
                        width = 1.2.dp,
                        brush = Brush.linearGradient(
                            colors = tier1BorderColors,
                            start = Offset.Zero,
                            end = Offset.Infinite
                        ),
                        shape = CircleShape
                    )
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = {
                            isMicroBouncing = true
                            onClick()
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                // Tier 2: Lathe-Turned Brushed Metal Ring (tactile-ring-middle, 90% diameter ~172dp)
                Box(
                    modifier = Modifier
                        .fillMaxSize(0.90f)
                        .clip(CircleShape)
                        .background(
                            brush = Brush.radialGradient(colors = tier2Colors)
                        )
                        .border(
                            width = 1.dp,
                            color = if (isDark) Color.White.copy(alpha = 0.07f) else Color.White.copy(alpha = 0.85f),
                            shape = CircleShape
                        )
                        .drawBehind {
                            // Circular lathe-machined grooves
                            val r = size.minDimension / 2f
                            drawCircle(
                                color = if (isDark) Color.White.copy(alpha = 0.04f) else Color.White.copy(alpha = 0.7f),
                                radius = r * 0.92f,
                                style = Stroke(width = 1.dp.toPx())
                            )
                            drawCircle(
                                color = if (isDark) Color.Black.copy(alpha = 0.45f) else Color(0xFFCBD5E1).copy(alpha = 0.65f),
                                radius = r * 0.86f,
                                style = Stroke(width = 1.dp.toPx())
                            )
                            drawCircle(
                                color = if (isDark) Color.White.copy(alpha = 0.03f) else Color.White.copy(alpha = 0.6f),
                                radius = r * 0.80f,
                                style = Stroke(width = 1.dp.toPx())
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    // Tier 3: Convex Push Cap Core (tactile-button-cap, ~144dp)
                    Box(
                        modifier = Modifier
                            .fillMaxSize(0.91f)
                            .scale(capScale)
                            .clip(CircleShape)
                            .background(
                                brush = Brush.linearGradient(
                                    colors = tier3Colors,
                                    start = Offset.Zero,
                                    end = Offset.Infinite
                                )
                            )
                            .border(
                                width = 1.dp,
                                color = if (isDark) Color.White.copy(alpha = 0.05f) else Color.White.copy(alpha = 0.90f),
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        // Diagonal specular sheen across circular dome
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    brush = Brush.linearGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            Color.White.copy(alpha = if (isDark) 0.06f else 0.45f),
                                            Color.Transparent
                                        ),
                                        start = Offset(0f, Float.POSITIVE_INFINITY),
                                        end = Offset(Float.POSITIVE_INFINITY, 0f)
                                    )
                                )
                        )

                        // LED Halo Status Ring (82% width) with True Dual Neon Bloom
                        Box(
                            modifier = Modifier.fillMaxSize(0.82f),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isMasterActive) {
                                androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                                    val center = Offset(size.width / 2f, size.height / 2f)
                                    val ringRadius = size.minDimension / 2f

                                    drawIntoCanvas { canvas ->
                                        val native = canvas.nativeCanvas

                                        // Wide emerald outer bloom
                                        val outerGlowPaint = android.graphics.Paint().apply {
                                            isAntiAlias = true
                                            style = android.graphics.Paint.Style.STROKE
                                            strokeWidth = 6.dp.toPx()
                                            color = android.graphics.Color.argb(
                                                (0.60f * activeLaserGlow * 255).toInt().coerceIn(0, 255),
                                                if (isRacing) 239 else 16,
                                                if (isRacing) 68 else 185,
                                                if (isRacing) 68 else 129
                                            )
                                            maskFilter = BlurMaskFilter(16.dp.toPx(), BlurMaskFilter.Blur.NORMAL)
                                        }
                                        native.drawCircle(center.x, center.y, ringRadius, outerGlowPaint)

                                        // High-intensity edge neon bloom
                                        val edgeGlowPaint = android.graphics.Paint().apply {
                                            isAntiAlias = true
                                            style = android.graphics.Paint.Style.STROKE
                                            strokeWidth = 3.dp.toPx()
                                            color = android.graphics.Color.argb(
                                                (0.85f * activeLaserGlow * 255).toInt().coerceIn(0, 255),
                                                if (isRacing) 248 else 52,
                                                if (isRacing) 113 else 211,
                                                if (isRacing) 113 else 153
                                            )
                                            maskFilter = BlurMaskFilter(6.dp.toPx(), BlurMaskFilter.Blur.NORMAL)
                                        }
                                        native.drawCircle(center.x, center.y, ringRadius, edgeGlowPaint)
                                    }

                                    // Crisp bright neon core ring
                                    drawCircle(
                                        color = when {
                                            isRacing -> Color(0xFFFCA5A5)
                                            isDark -> Color(0xFFD1FAE5)
                                            else -> Color(0xFF10B981)
                                        },
                                        radius = ringRadius,
                                        style = Stroke(width = 1.8.dp.toPx())
                                    )

                                    // Soft inner radial glow fill
                                    val innerGlow = if (isRacing) Color(0xFFEF4444) else Color(0xFF10B981)
                                    drawCircle(
                                        brush = Brush.radialGradient(
                                            colors = listOf(
                                                Color.Transparent,
                                                innerGlow.copy(alpha = 0.08f * activeLaserGlow),
                                                innerGlow.copy(alpha = 0.22f * activeLaserGlow)
                                            ),
                                            center = center,
                                            radius = ringRadius
                                        ),
                                        radius = ringRadius
                                    )
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(CircleShape)
                                        .border(
                                            1.dp,
                                            if (isDark) Color(0xFF383C45) else Color(0xFFCBD5E1),
                                            CircleShape
                                        )
                                )
                            }
                        }

                        // Core Glyph & Labels
                        val powerTint = when {
                            isMasterActive && isRacing -> Color(0xFFEF4444)
                            isMasterActive && isDark -> ChronosEmeraldLaser
                            isMasterActive -> Color(0xFF10B981)
                            isDark -> Color(0xFFA6ACB8).copy(alpha = standbyPulseAlpha)
                            else -> Color(0xFF475569).copy(alpha = standbyPulseAlpha)
                        }
                        val mainCaptionColor = when {
                            isMasterActive && isRacing -> Color(0xFFE5E7EB)
                            isMasterActive && isDark -> ChronosEmeraldLaser
                            isMasterActive -> Color(0xFF059669)
                            isDark -> Color(0xFFE5E7EB)
                            else -> Color(0xFF1E293B)
                        }
                        val subCaptionColor = when {
                            isMasterActive && isRacing -> Color(0xFFFCA5A5).copy(alpha = 0.85f)
                            isMasterActive && isDark -> ChronosEmeraldLaser.copy(alpha = 0.85f)
                            isMasterActive -> Color(0xFF059669).copy(alpha = 0.85f)
                            isDark -> Color(0xFF8A909E)
                            else -> Color(0xFF64748B)
                        }

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        ) {
                            // Power Glyph Icon (zero green when Racing Crimson)
                            PowerIcon(
                                tint = powerTint,
                                isGlowing = isMasterActive,
                                glowAlpha = activeLaserGlow,
                                outerGlowColor = if (isRacing) Color(0xFFFF3B30) else Color(0xFF00F2FE),
                                innerGlowColor = if (isRacing) Color(0xFFEF4444) else Color(0xFF10B981),
                                coreGlowColor = if (isRacing) Color(0xFFFFE4E6) else Color(0xFFE6FFF5),
                                modifier = Modifier.size(44.dp)
                            )

                            Spacer(modifier = Modifier.height(4.dp))

                            // Tactile Status Caption (neutral white on Racing Crimson active state)
                            Text(
                                text = if (isMasterActive) strings.stopFloat else strings.startFloat,
                                fontFamily = FontFamily.SansSerif,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = mainCaptionColor,
                                letterSpacing = 1.0.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = androidx.compose.ui.text.TextStyle(
                                    shadow = if (isMasterActive && isDark && !isRacing) {
                                        androidx.compose.ui.graphics.Shadow(
                                            color = ChronosEmeraldLaser.copy(alpha = 0.85f * activeLaserGlow),
                                            blurRadius = 14f
                                        )
                                    } else null
                                )
                            )

                            Text(
                                text = if (isMasterActive) strings.tapToClose else strings.tapToActivate,
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.Medium,
                                fontSize = 9.sp,
                                color = subCaptionColor,
                                letterSpacing = 1.1.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Bottom Helper Warning / Status Prompt + Optional Right-Aligned Close-Ad Action (9cd7454b)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 320.dp)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (showCloseAdAction) Arrangement.SpaceBetween else Arrangement.Center
        ) {
            val statusDotColor = when {
                !hasPermission -> (if (isDark) Color(0xFFFBBF24) else Color(0xFFF59E0B)).copy(alpha = warningDotPulse)
                isMasterActive && isRacing -> Color(0xFFEF4444)
                isMasterActive && isDark -> ChronosEmeraldLaser
                isMasterActive -> Color(0xFF10B981)
                isDark -> Color(0xFF525660)
                else -> Color(0xFF94A3B8)
            }
            val statusText = when {
                !hasPermission -> strings.promptGrantPermission
                isMasterActive -> strings.promptOverlayActive
                else -> strings.promptTapToEnable
            }
            val statusTextColor = when {
                !hasPermission -> if (isDark) Color(0xFFFCD34D).copy(alpha = 0.90f) else Color(0xFFB45309)
                isMasterActive -> if (isDark) Color(0xFFD1D5DB) else Color(0xFF334155)
                else -> if (isDark) Color(0xFF8A909E) else Color(0xFF64748B)
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                modifier = if (showCloseAdAction) Modifier.weight(1f) else Modifier
            ) {
                Box(
                    modifier = Modifier
                        .size(6.5.dp)
                        .clip(CircleShape)
                        .background(statusDotColor)
                )
                Text(
                    text = statusText,
                    fontSize = 11.5.sp,
                    lineHeight = 15.sp,
                    color = statusTextColor,
                    letterSpacing = 0.2.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (showCloseAdAction) {
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = "$closeAdText ×",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (isDark) Color.White.copy(alpha = 0.62f) else Color(0xFF64748B),
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .clickable { onCloseAdClick() }
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
fun BannerAdContainer() {
    val isDark = LocalIsDarkTheme.current
    val bg = if (isDark) Color(0xFF111215).copy(alpha = 0.92f) else Color.White.copy(alpha = 0.92f)
    val borderBrush = if (isDark) {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.08f),
                Color.White.copy(alpha = 0.02f)
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFFE2E8F0),
                Color(0xFFCBD5E1)
            )
        )
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .border(
                width = 1.dp,
                brush = borderBrush,
                shape = RoundedCornerShape(8.dp)
            ),
        contentAlignment = Alignment.Center
    ) {
        AndroidView(
            modifier = Modifier.wrapContentSize(),
            factory = { ctx ->
                AdView(ctx).apply {
                    setAdSize(AdSize.BANNER)
                    adUnitId = "ca-app-pub-6181843121379628/6470905460"
                    loadAd(AdRequest.Builder().build())
                }
            }
        )
    }
}

/**
 * Half-screen BottomSheet Permission Guidance Modal matching Stitch Screen 3 Dark & Screen 12 Light (#permission-bottom-sheet)
 */
@Composable
fun OverlayPermissionBottomSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    onOpenSettingsAndGrant: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val strings = LocalAppStrings.current
    val triggerHaptic = rememberChronosHaptic(LocalHapticEnabled.current)

    Box(modifier = Modifier.fillMaxSize()) {
        // Scrim Backdrop
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(animationSpec = tween(280)),
            exit = fadeOut(animationSpec = tween(240)),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = if (isDark) 0.76f else 0.45f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
            )
        }

        // Sliding BottomSheet Panel (.bottom-sheet-panel)
        AnimatedVisibility(
            visible = visible,
            enter = slideInVertically(
                initialOffsetY = { it },
                animationSpec = tween(350, easing = FastOutSlowInEasing)
            ),
            exit = slideOutVertically(
                targetOffsetY = { it },
                animationSpec = tween(260, easing = FastOutSlowInEasing)
            ),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            val grantBtnInteraction = remember { MutableInteractionSource() }
            val isGrantPressed by grantBtnInteraction.collectIsPressedAsState()
            val grantBtnScale by animateFloatAsState(
                targetValue = if (isGrantPressed) 0.98f else 1f,
                animationSpec = tween(120),
                label = "grant_btn_scale"
            )

            val panelBrush = if (isDark) {
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF1A1C22), Color(0xFF121317))
                )
            } else {
                Brush.verticalGradient(
                    colors = listOf(Color(0xFFFFFFFF), Color(0xFFF4F6FA))
                )
            }
            val panelBorderBrush = if (isDark) {
                Brush.verticalGradient(
                    colors = listOf(Color.White.copy(alpha = 0.15f), Color.White.copy(alpha = 0.02f))
                )
            } else {
                Brush.verticalGradient(
                    colors = listOf(Color.White, Color(0xFFE2E8F0))
                )
            }
            val handleColor = if (isDark) Color(0xFF52525B).copy(alpha = 0.7f) else Color(0xFFCBD5E1)
            val badgeOuterBrush = if (isDark) {
                Brush.verticalGradient(colors = listOf(Color(0xFF2A2D36), Color(0xFF15171D)))
            } else {
                Brush.verticalGradient(colors = listOf(Color(0xFFFFFFFF), Color(0xFFF1F5F9)))
            }
            val badgeInnerBg = if (isDark) Color(0xFF16171C) else Color(0xFFFFFBEB)
            val titleColor = if (isDark) Color(0xFFF3F4F6) else Color(0xFF0F172A)
            val descColor = if (isDark) Color(0xFF9CA3AF) else Color(0xFF64748B)
            val previewBoxBg = if (isDark) Color(0xFF0F1013) else Color(0xFFF1F5F9)
            val previewBoxBorder = if (isDark) Color.White.copy(alpha = 0.06f) else Color(0xFFE2E8F0)
            val previewIconBg = if (isDark) Color(0xFF262626).copy(alpha = 0.8f) else Color.White
            val previewTitleColor = if (isDark) Color(0xFFE5E7EB) else Color(0xFF1E293B)
            val previewStatusColor = if (isDark) Color(0xFFFBBF24).copy(alpha = 0.90f) else Color(0xFFD97706)
            val mockSwitchBg = if (isDark) Color(0xFF262626) else Color(0xFFCBD5E1)
            val mockSwitchThumb = if (isDark) Color(0xFF737373) else Color.White

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(
                        elevation = 32.dp,
                        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                        spotColor = Color.Black
                    )
                    .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                    .background(brush = panelBrush)
                    .border(
                        width = 1.dp,
                        brush = panelBorderBrush,
                        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {} // Consume clicks on panel
                    )
                    .navigationBarsPadding()
                    .padding(top = 12.dp, bottom = 28.dp, start = 24.dp, end = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // 1. Top Drag Handle Bar
                Box(
                    modifier = Modifier
                        .size(width = 40.dp, height = 6.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(handleColor)
                        .clickable(onClick = onDismiss)
                )

                Spacer(modifier = Modifier.height(20.dp))

                // 2. App Icon / Permission Badge (64dp Amber skeuomorphic shield badge)
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .neumorphicRectShadow(
                            cornerRadius = 16.dp,
                            shadowColor = if (isDark) Color.Black.copy(alpha = 0.85f) else Color(0xFFD97706).copy(alpha = 0.22f),
                            highlightColor = if (isDark) Color.White.copy(alpha = 0.12f) else Color.White,
                            offsetY = 8.dp,
                            blurRadius = 20.dp
                        )
                        .clip(RoundedCornerShape(16.dp))
                        .background(brush = badgeOuterBrush)
                        .border(
                            width = 1.dp,
                            color = Color(0xFFF59E0B).copy(alpha = 0.40f),
                            shape = RoundedCornerShape(16.dp)
                        )
                        .padding(2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(14.dp))
                            .background(badgeInnerBg),
                        contentAlignment = Alignment.Center
                    ) {
                        ShieldAlertIcon(
                            tint = if (isDark) Color(0xFFFBBF24) else Color(0xFFD97706),
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // 3. Modal Title & Descriptive Explanation
                Text(
                    text = strings.modalTitle,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    color = titleColor,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = strings.modalDescription,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    color = descColor,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )

                Spacer(modifier = Modifier.height(16.dp))

                // 4. Toggle Status Preview Box
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(previewBoxBg)
                        .border(
                            width = 1.dp,
                            color = previewBoxBorder,
                            shape = RoundedCornerShape(12.dp)
                        )
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(previewIconBg)
                                .border(
                                    width = 1.dp,
                                    color = if (isDark) Color.White.copy(alpha = 0.05f) else Color(0xFFE2E8F0),
                                    shape = RoundedCornerShape(8.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            DisplayMonitorIcon(
                                tint = if (isDark) Color(0xFF9CA3AF) else Color(0xFF64748B),
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.modalDisplayOverApps,
                                fontWeight = FontWeight.Medium,
                                fontSize = 12.sp,
                                color = previewTitleColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = strings.modalStatusNotGranted,
                                fontFamily = JetBrainsMono,
                                fontSize = 10.sp,
                                color = previewStatusColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Mock Off Switch
                    Box(
                        modifier = Modifier
                            .size(width = 40.dp, height = 20.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(mockSwitchBg)
                            .border(
                                width = 1.dp,
                                color = if (isDark) Color.White.copy(alpha = 0.10f) else Color(0xFF94A3B8).copy(alpha = 0.4f),
                                shape = RoundedCornerShape(999.dp)
                            )
                            .padding(2.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Box(
                            modifier = Modifier
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(mockSwitchThumb)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                // 5. Primary Amber Action Button (#modal-grant-btn: OPEN SETTINGS & GRANT >)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .scale(grantBtnScale)
                        .neumorphicRectShadow(
                            cornerRadius = 12.dp,
                            shadowColor = Color(0xFFF59E0B).copy(alpha = 0.38f),
                            highlightColor = Color.White.copy(alpha = 0.15f),
                            offsetY = 4.dp,
                            blurRadius = 16.dp
                        )
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    Color(0xFFF59E0B),
                                    Color(0xFFFBBF24),
                                    Color(0xFFF59E0B)
                                )
                            )
                        )
                        .clickable(
                            interactionSource = grantBtnInteraction,
                            indication = null,
                            onClick = {
                                triggerHaptic(HapticCue.SUBTLE_TAP)
                                onOpenSettingsAndGrant()
                            }
                        )
                        .padding(vertical = 14.dp, horizontal = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = strings.modalOpenSettingsBtn,
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = Color(0xFF0A0A0A),
                            letterSpacing = 1.sp
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = Color(0xFF0A0A0A),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 6. Secondary Dismiss Button (#modal-later-btn: Later)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            triggerHaptic(HapticCue.SUBTLE_TAP)
                            onDismiss()
                        }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = strings.modalLaterBtn,
                        fontFamily = JetBrainsMono,
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.sp,
                        color = descColor
                    )
                }
            }
        }
    }
}

@Composable
fun StoreReviewBottomSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    onRateNow: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val strings = LocalAppStrings.current
    val triggerHaptic = rememberChronosHaptic(LocalHapticEnabled.current)

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(animationSpec = tween(280)),
            exit = fadeOut(animationSpec = tween(240)),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = if (isDark) 0.76f else 0.45f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
            )
        }

        AnimatedVisibility(
            visible = visible,
            enter = slideInVertically(
                initialOffsetY = { it },
                animationSpec = tween(350, easing = FastOutSlowInEasing)
            ),
            exit = slideOutVertically(
                targetOffsetY = { it },
                animationSpec = tween(260, easing = FastOutSlowInEasing)
            ),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            val rateBtnInteraction = remember { MutableInteractionSource() }
            val isRatePressed by rateBtnInteraction.collectIsPressedAsState()
            val rateBtnScale by animateFloatAsState(
                targetValue = if (isRatePressed) 0.98f else 1f,
                animationSpec = tween(120),
                label = "rate_btn_scale"
            )

            val panelBrush = if (isDark) {
                Brush.verticalGradient(colors = listOf(Color(0xFF1A1C22), Color(0xFF121317)))
            } else {
                Brush.verticalGradient(colors = listOf(Color(0xFFFFFFFF), Color(0xFFF4F6FA)))
            }
            val panelBorderBrush = if (isDark) {
                Brush.verticalGradient(colors = listOf(Color.White.copy(alpha = 0.15f), Color.White.copy(alpha = 0.02f)))
            } else {
                Brush.verticalGradient(colors = listOf(Color.White, Color(0xFFE2E8F0)))
            }
            val handleColor = if (isDark) Color(0xFF52525B).copy(alpha = 0.7f) else Color(0xFFCBD5E1)
            val badgeOuterBrush = if (isDark) {
                Brush.verticalGradient(colors = listOf(Color(0xFF2A2D36), Color(0xFF15171D)))
            } else {
                Brush.verticalGradient(colors = listOf(Color(0xFFFFFFFF), Color(0xFFF1F5F9)))
            }
            val badgeInnerBg = if (isDark) Color(0xFF10221C) else Color(0xFFECFDF5)
            val titleColor = if (isDark) Color(0xFFF3F4F6) else Color(0xFF0F172A)
            val descColor = if (isDark) Color(0xFF9CA3AF) else Color(0xFF64748B)
            val starsBoxBg = if (isDark) Color(0xFF0F1013) else Color(0xFFF1F5F9)
            val starsBoxBorder = if (isDark) Color.White.copy(alpha = 0.06f) else Color(0xFFE2E8F0)
            val emeraldColor = if (isDark) Color(0xFF34D399) else Color(0xFF059669)
            val starGold = if (isDark) Color(0xFFFBBF24) else Color(0xFFF59E0B)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(
                        elevation = 32.dp,
                        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                        spotColor = Color.Black
                    )
                    .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                    .background(brush = panelBrush)
                    .border(
                        width = 1.dp,
                        brush = panelBorderBrush,
                        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .navigationBarsPadding()
                    .padding(top = 12.dp, bottom = 28.dp, start = 24.dp, end = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 40.dp, height = 6.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(handleColor)
                        .clickable(onClick = onDismiss)
                )

                Spacer(modifier = Modifier.height(20.dp))

                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .neumorphicRectShadow(
                            cornerRadius = 16.dp,
                            shadowColor = if (isDark) Color.Black.copy(alpha = 0.85f) else Color(0xFF059669).copy(alpha = 0.22f),
                            highlightColor = if (isDark) Color.White.copy(alpha = 0.12f) else Color.White,
                            offsetY = 8.dp,
                            blurRadius = 20.dp
                        )
                        .clip(RoundedCornerShape(16.dp))
                        .background(brush = badgeOuterBrush)
                        .border(
                            width = 1.dp,
                            color = emeraldColor.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(16.dp)
                        )
                        .padding(2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(14.dp))
                            .background(badgeInnerBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription = null,
                            tint = starGold,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = strings.reviewModalTitle,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    color = titleColor,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = strings.reviewModalDescription,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    color = descColor,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(starsBoxBg)
                        .border(width = 1.dp, color = starsBoxBorder, shape = RoundedCornerShape(12.dp))
                        .padding(vertical = 12.dp, horizontal = 16.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(5) { idx ->
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription = null,
                            tint = starGold,
                            modifier = Modifier
                                .padding(horizontal = 4.dp)
                                .size(24.dp)
                        )
                        if (idx == 4) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "5.0",
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = emeraldColor
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .scale(rateBtnScale)
                        .neumorphicRectShadow(
                            cornerRadius = 12.dp,
                            shadowColor = Color(0xFF10B981).copy(alpha = 0.35f),
                            highlightColor = Color.White.copy(alpha = 0.15f),
                            offsetY = 4.dp,
                            blurRadius = 16.dp
                        )
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    Color(0xFF059669),
                                    Color(0xFF34D399),
                                    Color(0xFF10B981)
                                )
                            )
                        )
                        .clickable(
                            interactionSource = rateBtnInteraction,
                            indication = null,
                            onClick = {
                                triggerHaptic(HapticCue.SUBTLE_TAP)
                                onRateNow()
                            }
                        )
                        .padding(vertical = 14.dp, horizontal = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = strings.reviewModalActionBtn,
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = Color(0xFF04140E),
                            letterSpacing = 1.sp
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = Color(0xFF04140E),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            triggerHaptic(HapticCue.SUBTLE_TAP)
                            onDismiss()
                        }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = strings.reviewModalLaterBtn,
                        fontFamily = JetBrainsMono,
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.sp,
                        color = descColor
                    )
                }
            }
        }
    }
}

private fun openAppStoreForReview(context: Context, unavailableToast: String) {
    val storePackageId = context.packageName.removeSuffix(".debug")
    val marketUri = Uri.parse("market://details?id=$storePackageId")
    val webUri = Uri.parse("https://play.google.com/store/apps/details?id=$storePackageId")

    val playStoreIntent = Intent(Intent.ACTION_VIEW, marketUri).apply {
        setPackage("com.android.vending")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    if (runCatching { context.startActivity(playStoreIntent) }.isSuccess) {
        return
    }

    val genericMarketIntent = Intent(Intent.ACTION_VIEW, marketUri).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    if (runCatching { context.startActivity(genericMarketIntent) }.isSuccess) {
        return
    }

    val webIntent = Intent(Intent.ACTION_VIEW, webUri).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    if (runCatching { context.startActivity(webIntent) }.isFailure) {
        Toast.makeText(context, unavailableToast, Toast.LENGTH_SHORT).show()
    }
}

@Composable
fun WidgetRelayBottomSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    onAddToHome: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val strings = LocalAppStrings.current
    val triggerHaptic = rememberChronosHaptic(LocalHapticEnabled.current)

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(animationSpec = tween(280)),
            exit = fadeOut(animationSpec = tween(240)),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = if (isDark) 0.76f else 0.45f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
            )
        }

        AnimatedVisibility(
            visible = visible,
            enter = slideInVertically(
                initialOffsetY = { it },
                animationSpec = tween(350, easing = FastOutSlowInEasing)
            ),
            exit = slideOutVertically(
                targetOffsetY = { it },
                animationSpec = tween(260, easing = FastOutSlowInEasing)
            ),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            val btnInteraction = remember { MutableInteractionSource() }
            val isPressed by btnInteraction.collectIsPressedAsState()
            val btnScale by animateFloatAsState(
                targetValue = if (isPressed) 0.98f else 1f,
                animationSpec = tween(120),
                label = "widget_btn_scale"
            )

            val panelBrush = if (isDark) {
                Brush.verticalGradient(colors = listOf(Color(0xFF1A1C22), Color(0xFF121317)))
            } else {
                Brush.verticalGradient(colors = listOf(Color(0xFFFFFFFF), Color(0xFFF4F6FA)))
            }
            val panelBorderBrush = if (isDark) {
                Brush.verticalGradient(colors = listOf(Color.White.copy(alpha = 0.15f), Color.White.copy(alpha = 0.02f)))
            } else {
                Brush.verticalGradient(colors = listOf(Color.White, Color(0xFFE2E8F0)))
            }
            val handleColor = if (isDark) Color(0xFF52525B).copy(alpha = 0.7f) else Color(0xFFCBD5E1)
            val badgeOuterBrush = if (isDark) {
                Brush.verticalGradient(colors = listOf(Color(0xFF2A2D36), Color(0xFF15171D)))
            } else {
                Brush.verticalGradient(colors = listOf(Color(0xFFFFFFFF), Color(0xFFF1F5F9)))
            }
            val accentColor = if (isDark) ChronosPrimary else Color(0xFFF97316)
            val badgeInnerBg = if (isDark) Color(0xFF261D12) else Color(0xFFFFF7ED)
            val titleColor = if (isDark) Color(0xFFF3F4F6) else Color(0xFF0F172A)
            val descColor = if (isDark) Color(0xFF9CA3AF) else Color(0xFF64748B)
            val emeraldColor = if (isDark) ChronosEmeraldLaser else Color(0xFF059669)

            // Mini desktop widget preview palette
            val chassisBrush = if (isDark) {
                Brush.linearGradient(listOf(Color(0xFF2D3340), Color(0xFF1D2028), Color(0xFF101217)))
            } else {
                Brush.linearGradient(listOf(Color(0xFFF4F7FB), Color(0xFFE4E9F1), Color(0xFFD2DBE7)))
            }
            val chassisBorder = if (isDark) Color.White.copy(alpha = 0.22f) else Color(0xFF9AA8BC)
            val screenBrush = if (isDark) {
                Brush.linearGradient(listOf(Color(0xFF07080B), Color(0xFF0E1014), Color(0xFF15171E)))
            } else {
                Brush.linearGradient(listOf(Color(0xFFD9E0EC), Color(0xFFE3E9F2), Color(0xFFECF1F8)))
            }
            val screenBorder = if (isDark) Color.White.copy(alpha = 0.14f) else Color(0xFFB8C4D4)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(
                        elevation = 32.dp,
                        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                        spotColor = Color.Black
                    )
                    .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                    .background(brush = panelBrush)
                    .border(
                        width = 1.dp,
                        brush = panelBorderBrush,
                        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .navigationBarsPadding()
                    .padding(top = 12.dp, bottom = 28.dp, start = 24.dp, end = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 40.dp, height = 6.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(handleColor)
                        .clickable(onClick = onDismiss)
                )

                Spacer(modifier = Modifier.height(20.dp))

                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .neumorphicRectShadow(
                            cornerRadius = 16.dp,
                            shadowColor = if (isDark) Color.Black.copy(alpha = 0.85f) else accentColor.copy(alpha = 0.22f),
                            highlightColor = if (isDark) Color.White.copy(alpha = 0.12f) else Color.White,
                            offsetY = 8.dp,
                            blurRadius = 20.dp
                        )
                        .clip(RoundedCornerShape(16.dp))
                        .background(brush = badgeOuterBrush)
                        .border(
                            width = 1.dp,
                            color = accentColor.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(16.dp)
                        )
                        .padding(2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(14.dp))
                            .background(badgeInnerBg),
                        contentAlignment = Alignment.Center
                    ) {
                        com.floating.clock.ui.WidgetGridIcon(
                            tint = accentColor,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = strings.widgetModalTitle,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    color = titleColor,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = strings.widgetModalDesc,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    color = descColor,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Mini Desktop Widget Schematic Preview
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isDark) Color(0xFF0C0D11) else Color(0xFFEAEFF6))
                        .border(
                            1.dp,
                            if (isDark) Color.White.copy(alpha = 0.06f) else Color(0xFFD5DCE6),
                            RoundedCornerShape(14.dp)
                        )
                        .padding(vertical = 14.dp, horizontal = 20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.84f)
                            .shadow(
                                elevation = if (isDark) 10.dp else 5.dp,
                                shape = RoundedCornerShape(16.dp),
                                spotColor = Color.Black.copy(alpha = 0.3f)
                            )
                            .clip(RoundedCornerShape(16.dp))
                            .background(chassisBrush)
                            .border(1.dp, chassisBorder, RoundedCornerShape(16.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF10B981))
                                    )
                                    Text(
                                        text = "NTP ±13ms",
                                        fontFamily = JetBrainsMono,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 8.5.sp,
                                        color = emeraldColor
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .size(width = 20.dp, height = 15.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(if (isDark) Color(0xFF232833) else Color(0xFFEEF2F8))
                                            .border(
                                                1.dp,
                                                if (isDark) Color.White.copy(alpha = 0.18f) else Color(0xFFAAB7C9),
                                                RoundedCornerShape(4.dp)
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            painter = androidx.compose.ui.res.painterResource(id = R.drawable.ic_widget_ntp_sync),
                                            contentDescription = null,
                                            tint = if (isDark) Color(0xFFD1D5DB) else Color(0xFF334155),
                                            modifier = Modifier.size(10.dp)
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(width = 20.dp, height = 15.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(if (isDark) Color(0xFF232833) else Color(0xFFEEF2F8))
                                            .border(
                                                1.dp,
                                                if (isDark) Color.White.copy(alpha = 0.18f) else Color(0xFFAAB7C9),
                                                RoundedCornerShape(4.dp)
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            painter = androidx.compose.ui.res.painterResource(id = R.drawable.ic_widget_float_launch),
                                            contentDescription = null,
                                            tint = if (isDark) Color(0xFFD1D5DB) else Color(0xFF334155),
                                            modifier = Modifier.size(10.dp)
                                        )
                                    }
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(screenBrush)
                                    .border(1.dp, screenBorder, RoundedCornerShape(10.dp))
                                    .padding(vertical = 8.dp, horizontal = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(verticalAlignment = Alignment.Bottom) {
                                    Text(
                                        text = "12:00:00",
                                        fontFamily = JetBrainsMono,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 22.sp,
                                        color = if (isDark) Color(0xFFF9FAFB) else Color(0xFF0F172A)
                                    )
                                    Text(
                                        text = ".00",
                                        fontFamily = JetBrainsMono,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = emeraldColor,
                                        modifier = Modifier.padding(bottom = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .scale(btnScale)
                        .neumorphicRectShadow(
                            cornerRadius = 12.dp,
                            shadowColor = accentColor.copy(alpha = 0.35f),
                            highlightColor = Color.White.copy(alpha = 0.15f),
                            offsetY = 4.dp,
                            blurRadius = 16.dp
                        )
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            brush = Brush.horizontalGradient(
                                colors = if (isDark) {
                                    listOf(ChronosPrimary, ChronosPrimaryContainer)
                                } else {
                                    listOf(Color(0xFFF97316), Color(0xFFFB923C))
                                }
                            )
                        )
                        .clickable(
                            interactionSource = btnInteraction,
                            indication = null,
                            onClick = {
                                triggerHaptic(HapticCue.SWITCH_ON)
                                onAddToHome()
                            }
                        )
                        .padding(vertical = 14.dp, horizontal = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = strings.widgetModalActionBtn,
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = if (isDark) Color(0xFF0A0A0A) else Color.White,
                            letterSpacing = 1.sp
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = if (isDark) Color(0xFF0A0A0A) else Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            triggerHaptic(HapticCue.SUBTLE_TAP)
                            onDismiss()
                        }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = strings.reviewModalLaterBtn,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = descColor
                    )
                }
            }
        }
    }
}

@Composable
fun CloseAdFullScreenModal(
    billingManager: BillingManager,
    onDismiss: () -> Unit,
    onTrialActivated: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val strings = LocalAppStrings.current
    val proStrings = remember(strings.languageCode) { getProSkinStrings(strings.languageCode) }
    val hapticEnabled = LocalHapticEnabled.current
    val triggerHaptic = rememberChronosHaptic(hapticEnabled)
    val context = LocalContext.current
    val activity = context as? android.app.Activity
    val trialManager = remember { ProTrialManager.getInstance(context) }
    val rewardedAdManager = remember { RewardedAdManager.getInstance(context) }
    val formattedPrice by billingManager.formattedPrice.collectAsState()
    val isProductReady by billingManager.isProductReady.collectAsState()
    var isLoadingVideo by remember { mutableStateOf(false) }

    val pageBg = if (isDark) Color(0xFF121316) else ChronosLightSettingsSurface
    val cardBg = if (isDark) Color(0xFF1B1B1F) else Color.White
    val wellBg = if (isDark) {
        Brush.verticalGradient(listOf(Color(0xFF0A0B0E), Color(0xFF14161B)))
    } else {
        Brush.verticalGradient(listOf(Color(0xFFEEF2F7), Color(0xFFF8FAFC)))
    }
    val wellBorder = if (isDark) {
        Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.92f), Color.White.copy(alpha = 0.08f)))
    } else {
        Brush.verticalGradient(listOf(Color(0xFFCBD5E1), Color.White))
    }
    val titleCol = if (isDark) Color(0xFFE3E2E6) else Color(0xFF0F172A)
    val subCol = if (isDark) Color(0xFFDAC3AD).copy(alpha = 0.88f) else Color(0xFF475569)
    val amberCol = Color(0xFFFF9F0A)
    val onAmberDark = Color(0xFF2B1700)

    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(pageBg)
                .systemBarsPadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 22.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top Header: Title + Solid Amber PRO Pill on Left, Tactile Circular Close on Right (da9dc534)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = proStrings.homeCloseAdBtn,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            color = titleCol,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        com.floating.clock.ui.ChronosAmberProBadge(cornerRadius = 9999.dp, hero = true)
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
                            .clickable { onDismiss() },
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

                // Center Recessed Hardware Well with 4 Corner Torx Screws & Sapphire Glaze (da9dc534)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .padding(vertical = 16.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(wellBg)
                        .border(1.2.dp, wellBorder, RoundedCornerShape(14.dp))
                ) {
                    // Subtle diagonal sapphire glass glaze
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = if (isDark) 0.045f else 0.45f),
                                        Color.Transparent,
                                        Color.White.copy(alpha = if (isDark) 0.02f else 0.15f)
                                    ),
                                    start = Offset.Zero,
                                    end = Offset.Infinite
                                )
                            )
                    )

                    // 4 Corner Sunken Torx Screws
                    val screwColor = if (isDark) Color(0xFF2C2E33) else Color(0xFFCBD5E1)
                    val screwCore = if (isDark) Color(0xFF0A0B0D) else Color(0xFF94A3B8)
                    listOf(
                        Alignment.TopStart,
                        Alignment.TopEnd,
                        Alignment.BottomStart,
                        Alignment.BottomEnd
                    ).forEach { align ->
                        Box(
                            modifier = Modifier
                                .align(align)
                                .padding(12.dp)
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(screwColor),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(4.dp)
                                    .clip(CircleShape)
                                    .background(screwCore)
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 22.dp, vertical = 26.dp)
                    ) {
                        Text(
                            text = proStrings.closeAdModalTitle,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            color = titleCol
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = proStrings.closeAdModalDesc,
                            fontSize = 13.5.sp,
                            lineHeight = 20.sp,
                            color = subCol
                        )

                        Spacer(modifier = Modifier.height(18.dp))
                        HorizontalDivider(
                            color = if (isDark) Color(0xFF343538).copy(alpha = 0.65f) else Color(0xFFE2E8F0)
                        )
                        Spacer(modifier = Modifier.height(18.dp))

                        val benefits = listOf(
                            strings.removeAdsBenefit1 to strings.removeAdsBenefit1Desc,
                            strings.removeAdsBenefit2 to strings.removeAdsBenefit2Desc,
                            strings.removeAdsBenefit3 to strings.removeAdsBenefit3Desc
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            benefits.forEach { (bTitle, bSub) ->
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .padding(top = 2.dp)
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(if (isDark) Color(0xFF292A2D) else Color(0xFFFFF7ED))
                                            .border(1.dp, amberCol.copy(alpha = 0.45f), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = null,
                                            tint = amberCol,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = bTitle,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = titleCol
                                        )
                                        Text(
                                            text = bSub,
                                            fontSize = 11.5.sp,
                                            color = subCol.copy(alpha = 0.78f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Bottom Action Area (da9dc534): 3D Orange-Yellow Primary PRO CTA + Secondary Video CTA + Restore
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
                                triggerHaptic(HapticCue.SWITCH_ON)
                                if (activity != null) {
                                    billingManager.launchRemoveAdsPurchase(activity)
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
                                color = Color(0xFF673D00)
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
                                triggerHaptic(HapticCue.SUBTLE_TAP)
                                if (activity != null) {
                                    isLoadingVideo = true
                                    rewardedAdManager.showRewardedAd(
                                        activity = activity,
                                        onRewardEarned = {
                                            isLoadingVideo = false
                                            trialManager.grantTrial24Hours()
                                            Toast.makeText(context, proStrings.proTrialUnlockedToast, Toast.LENGTH_SHORT).show()
                                            onTrialActivated()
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
                            com.floating.clock.ui.VideoTrialBadgeIcon(isDark = isDark)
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
                                    color = subCol.copy(alpha = 0.82f),
                                    maxLines = 2
                                )
                            }
                        }
                    }

                    Text(
                        text = strings.removeAdsRestoreBtn,
                        fontSize = 11.5.sp,
                        color = subCol.copy(alpha = 0.65f),
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable {
                                triggerHaptic(HapticCue.SUBTLE_TAP)
                                billingManager.restorePurchases(userInitiated = true)
                            }
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}
