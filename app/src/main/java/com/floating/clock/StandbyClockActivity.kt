package com.floating.clock

import android.content.pm.ActivityInfo
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.floating.clock.data.ClockSkin
import com.floating.clock.ui.theme.*
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

/**
 * Frameless fullscreen landscape StandBy clock directly on the micro-dot background.
 * Follows current Dark/Light/System theme, supports 1-COL / 2-COL layouts, green status dot,
 * full 9-language localization, OLED pixel shift, and brightness/control gestures.
 */
class StandbyClockActivity : ComponentActivity() {

    private var originalBrightness: Float = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        originalBrightness = window.attributes.screenBrightness

        WindowCompat.setDecorFitsSystemWindows(window, false)
        hideSystemBars()

        val clockManager = MultiClockManager.getInstance(this)
        val repository = clockManager.getRepository()

        setContent {
            val masterConfig by repository.masterClock.collectAsState()
            val ntpState by clockManager.ntpSyncManager.syncState.collectAsState()
            val themeMode by repository.themeMode.collectAsState()
            val languageCode by repository.languageCode.collectAsState()
            val systemDark = isSystemInDarkTheme()
            val hasPro = hasEffectiveProAccess(this@StandbyClockActivity)
            val effectiveSkin = resolveEffectiveClockSkin(masterConfig, systemDark, hasPro)
            val isDark = effectiveSkin.isDark
            val isRacing = effectiveSkin == ClockSkin.RACING_CRIMSON
            val appStrings = remember(languageCode) { getAppStrings(languageCode) }

            MyApplicationTheme(
                darkTheme = isDark,
                appStrings = appStrings,
                hapticEnabled = masterConfig.isHapticEnabled
            ) {
                CompositionLocalProvider(LocalClockSkin provides effectiveSkin) {
                    StandbyClockContent(
                        isDark = isDark,
                        isRacing = isRacing,
                        languageCode = languageCode,
                    timeZoneMode = masterConfig.timezoneMode,
                    timeZoneId = masterConfig.timeZoneId,
                    is24Hour = masterConfig.is24HourFormat,
                    showCentiseconds = masterConfig.showStandbyCentiseconds,
                    layoutStyle = masterConfig.standbyLayoutStyle,
                    isNtpEnabled = masterConfig.isNtpSyncEnabled,
                    ntpState = ntpState,
                    ntpSyncManager = clockManager.ntpSyncManager,
                    onToggleCentiseconds = { next -> repository.setStandbyShowCentiseconds(next) },
                    onSwitchStyle = { nextStyle -> repository.setStandbyLayoutStyle(nextStyle) },
                    onAdjustBrightness = { delta ->
                        val lp = window.attributes
                        val current = if (lp.screenBrightness < 0f) 0.5f else lp.screenBrightness
                        val next = (current + delta).coerceIn(0.05f, 1.0f)
                        lp.screenBrightness = next
                        window.attributes = lp
                        (next * 100f).roundToInt()
                    },
                    onExit = { finish() }
                )
                }
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    override fun onDestroy() {
        val lp = window.attributes
        lp.screenBrightness = originalBrightness
        window.attributes = lp
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        super.onDestroy()
    }

    private fun hideSystemBars() {
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }
}

@Composable
private fun StandbyClockContent(
    isDark: Boolean,
    isRacing: Boolean = false,
    languageCode: String,
    timeZoneMode: String,
    timeZoneId: String,
    is24Hour: Boolean,
    showCentiseconds: Boolean,
    layoutStyle: String,
    isNtpEnabled: Boolean,
    ntpState: NtpSyncState,
    ntpSyncManager: NtpTimeSyncManager,
    onToggleCentiseconds: (Boolean) -> Unit,
    onSwitchStyle: (String) -> Unit,
    onAdjustBrightness: (Float) -> Int,
    onExit: () -> Unit
) {
    val strings = LocalAppStrings.current

    val bgColor = when {
        isRacing -> Color(0xFF0E1014)
        isDark -> Color(0xFF121316)
        else -> Color(0xFFF8F9FC)
    }
    val dotGridColor = if (isDark) Color.White.copy(alpha = 0.048f) else Color(0xFF191C1E).copy(alpha = 0.075f)
    val dividerColor = if (isDark) Color.White.copy(alpha = 0.08f) else Color(0xFFC6C6CB).copy(alpha = 0.55f)
    val primaryDigitColor = if (isDark) Color(0xFFE3E2E6) else Color(0xFF1E2229)
    val secColor = when {
        isRacing -> Color(0xFFF8FAFC)
        isDark -> Color(0xFFFFC688)
        else -> Color(0xFF1E2229)
    }
    val msColor = when {
        isRacing -> Color(0xFFEF4444)
        isDark -> Color(0xFF47E266)
        else -> Color(0xFF059669)
    }
    val variantTextColor = if (isRacing) Color(0xFFE2E8F0) else if (isDark) Color(0xFFDAC3AD) else Color(0xFF45474B)
    val mutedTextColor = if (isDark) Color(0xFFA28D79) else Color(0xFF76777C)
    val statusDotColor = when {
        isRacing -> Color(0xFFEF4444)
        isDark -> Color(0xFF47E266)
        else -> Color(0xFF10B981)
    }
    val barBg = if (isDark) Color(0xFF1F1F23).copy(alpha = 0.90f) else Color.White.copy(alpha = 0.92f)
    val barBorder = if (isDark) Color(0xFF343538) else Color(0xFFC6C6CB).copy(alpha = 0.75f)
    val chipBg = if (isDark) Color(0xFF292A2D) else Color(0xFFF2F3F6)
    val exitBg = if (isDark) Color(0xFF0D0E11) else Color.White
    val exitColor = if (isDark) Color(0xFFFFB4AB) else Color(0xFFBA1A1A)

    var timeHm by remember { mutableStateOf("00:00") }
    var timeSec by remember { mutableStateOf("00") }
    var timeHms by remember { mutableStateOf("00:00:00") }
    var timeMs by remember { mutableStateOf("00") }
    var timeAmPm by remember { mutableStateOf("") }
    var dateText by remember { mutableStateOf("") }
    var showControls by remember { mutableStateOf(true) }
    var lastInteractionMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var brightnessPct by remember { mutableStateOf<Int?>(null) }

    val shiftSteps = remember { listOf(0 to 0, 3 to 2, -2 to 3, -3 to -2, 2 to -2) }
    var shiftIndex by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000L)
            shiftIndex = (shiftIndex + 1) % shiftSteps.size
        }
    }
    val (shiftX, shiftY) = shiftSteps[shiftIndex]

    LaunchedEffect(showControls, lastInteractionMs) {
        if (showControls) {
            delay(3500L)
            showControls = false
            brightnessPct = null
        }
    }

    val effectiveLocale = remember(languageCode) {
        when (languageCode) {
            "system" -> Locale.getDefault()
            "zh-CN" -> Locale.SIMPLIFIED_CHINESE
            "zh-TW" -> Locale.TRADITIONAL_CHINESE
            else -> Locale.forLanguageTag(languageCode)
        }
    }

    LaunchedEffect(timeZoneMode, timeZoneId, is24Hour, showCentiseconds, isNtpEnabled, effectiveLocale) {
        val effectiveTzId = if (timeZoneMode == "system") TimeZone.getDefault().id else timeZoneId
        val tz = TimeZone.getTimeZone(effectiveTzId)
        val cal = Calendar.getInstance(tz)
        val df = SimpleDateFormat("EEE · yyyy-MM-dd", effectiveLocale).apply { timeZone = tz }
        var lastSecondEpoch = Long.MIN_VALUE
        var lastDayIndex = Long.MIN_VALUE
        var lastCentisecond = -1

        while (true) {
            val nowMs = ntpSyncManager.currentTimeMillis(isNtpEnabled)
            val currentSecondEpoch = nowMs / 1000L
            if (currentSecondEpoch != lastSecondEpoch) {
                lastSecondEpoch = currentSecondEpoch
                cal.timeInMillis = nowMs
                val hour = if (is24Hour) {
                    cal.get(Calendar.HOUR_OF_DAY)
                } else {
                    cal.get(Calendar.HOUR).let { if (it == 0) 12 else it }
                }
                val minute = cal.get(Calendar.MINUTE)
                val second = cal.get(Calendar.SECOND)
                val hStr = if (hour < 10) "0$hour" else "$hour"
                val mStr = if (minute < 10) "0$minute" else "$minute"
                val sStr = if (second < 10) "0$second" else "$second"
                timeHm = "$hStr:$mStr"
                timeSec = sStr
                timeHms = "$hStr:$mStr:$sStr"
                timeAmPm = if (is24Hour) "" else if (cal.get(Calendar.AM_PM) == Calendar.AM) "AM" else "PM"

                val dayIndex = (nowMs + tz.getOffset(nowMs)) / 86_400_000L
                if (dayIndex != lastDayIndex) {
                    lastDayIndex = dayIndex
                    dateText = df.format(cal.time).uppercase(effectiveLocale)
                }
            }

            if (showCentiseconds) {
                val cs = (((nowMs % 1000L).let { if (it < 0L) it + 1000L else it }) / 10L).toInt()
                if (cs != lastCentisecond) {
                    lastCentisecond = cs
                    timeMs = if (cs < 10) "0$cs" else "$cs"
                }
                withFrameNanos { }
            } else {
                val msIntoSec = (nowMs % 1000L).let { if (it < 0L) it + 1000L else it }
                delay((1000L - msIntoSec).coerceIn(16L, 1000L))
            }
        }
    }

    val tzLabel = remember(timeZoneMode, timeZoneId, is24Hour) {
        val raw = if (timeZoneMode == "system") TimeZone.getDefault().id else timeZoneId
        val pretty = raw.replace("_", " ").uppercase(Locale.US)
        val offsetH = TimeZone.getTimeZone(raw).getOffset(System.currentTimeMillis()) / 3600000
        val sign = if (offsetH >= 0) "+" else ""
        val hTag = if (is24Hour) "24H" else "12H"
        "$pretty UTC$sign$offsetH $hTag"
    }

    val ntpLabel = when {
        !isNtpEnabled -> strings.ntpStatusLocal
        ntpState.status == NtpSyncStatus.SYNCED -> "${strings.ntpStatusSyncing.take(0)}NTP ±${ntpState.accuracyMs.coerceAtLeast(1)}ms"
        else -> "NTP ±1ms"
    }

    var accumulatedDragX by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
            .drawBehind {
                val step = 16.dp.toPx()
                val r = 0.9.dp.toPx()
                var y = step / 2f
                while (y < size.height) {
                    var x = step / 2f
                    while (x < size.width) {
                        drawCircle(dotGridColor, r, Offset(x, y))
                        x += step
                    }
                    y += step
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = {
                        showControls = !showControls
                        lastInteractionMs = System.currentTimeMillis()
                    },
                    onDoubleTap = { onExit() }
                )
            }
            .pointerInput(layoutStyle) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        if (accumulatedDragX > 80f || accumulatedDragX < -80f) {
                            onSwitchStyle(if (layoutStyle == "classic") "dual" else "classic")
                        }
                        accumulatedDragX = 0f
                    },
                    onHorizontalDrag = { _, dragAmount -> accumulatedDragX += dragAmount }
                )
            }
            .pointerInput(Unit) {
                detectVerticalDragGestures { _, dragAmount ->
                    val pct = onAdjustBrightness(-dragAmount / 900f)
                    brightnessPct = pct
                    showControls = true
                    lastInteractionMs = System.currentTimeMillis()
                }
            }
    ) {
        // Frameless Fullscreen Clock & Telemetry directly on background
        Column(
            modifier = Modifier
                .fillMaxSize()
                .displayCutoutPadding()
                .offset { IntOffset(shiftX.dp.roundToPx(), shiftY.dp.roundToPx()) }
                .padding(horizontal = 36.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(4.dp))

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                if (layoutStyle == "dual") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = timeHm,
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.Bold,
                            fontSize = 114.sp,
                            letterSpacing = (-4).sp,
                            color = primaryDigitColor,
                            style = TextStyle(
                                shadow = if (isDark) {
                                    Shadow(Color(0xFFFFC688).copy(alpha = 0.22f), Offset.Zero, 18f)
                                } else {
                                    Shadow(Color.White.copy(alpha = 0.85f), Offset(0f, 1f), 2f)
                                }
                            ),
                            maxLines = 1
                        )

                        Spacer(modifier = Modifier.width(34.dp))

                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(104.dp)
                                .background(dividerColor)
                        )

                        Spacer(modifier = Modifier.width(34.dp))

                        Column(
                            horizontalAlignment = Alignment.Start,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(
                                    text = timeSec,
                                    fontFamily = JetBrainsMono,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 72.sp,
                                    color = secColor,
                                    style = TextStyle(
                                        shadow = if (isDark) {
                                            Shadow(Color(0xFFFFC688).copy(alpha = 0.24f), Offset.Zero, 14f)
                                        } else {
                                            Shadow(Color.White.copy(alpha = 0.85f), Offset(0f, 1f), 2f)
                                        }
                                    ),
                                    maxLines = 1
                                )
                                if (showCentiseconds) {
                                    Text(
                                        text = ".$timeMs",
                                        fontFamily = JetBrainsMono,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 34.sp,
                                        color = msColor,
                                        modifier = Modifier.padding(start = 4.dp, bottom = 10.dp),
                                        style = TextStyle(
                                            shadow = if (isDark) {
                                                Shadow(Color(0xFF47E266).copy(alpha = 0.35f), Offset.Zero, 12f)
                                            } else {
                                                Shadow(Color.White.copy(alpha = 0.85f), Offset(0f, 1f), 2f)
                                            }
                                        ),
                                        maxLines = 1
                                    )
                                }
                                if (timeAmPm.isNotEmpty()) {
                                    Text(
                                        text = " $timeAmPm",
                                        fontFamily = JetBrainsMono,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        color = variantTextColor,
                                        modifier = Modifier.padding(bottom = 12.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = dateText,
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.Medium,
                                fontSize = 15.sp,
                                letterSpacing = 0.8.sp,
                                color = variantTextColor
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        val readout = buildAnnotatedString {
                            withStyle(
                                SpanStyle(
                                    fontFamily = JetBrainsMono,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = if (showCentiseconds) 94.sp else 112.sp,
                                    letterSpacing = (-3).sp,
                                    color = primaryDigitColor
                                )
                            ) {
                                append(timeHms)
                            }
                            if (showCentiseconds) {
                                withStyle(
                                    SpanStyle(
                                        fontFamily = JetBrainsMono,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 38.sp,
                                        color = msColor
                                    )
                                ) {
                                    append(".$timeMs")
                                }
                            }
                            if (timeAmPm.isNotEmpty()) {
                                withStyle(
                                    SpanStyle(
                                        fontFamily = JetBrainsMono,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 18.sp,
                                        color = variantTextColor
                                    )
                                ) {
                                    append(" $timeAmPm")
                                }
                            }
                        }
                        Text(
                            text = readout,
                            maxLines = 1,
                            textAlign = TextAlign.Center,
                            style = TextStyle(
                                shadow = if (isDark) {
                                    Shadow(Color(0xFFFFC688).copy(alpha = 0.22f), Offset.Zero, 18f)
                                } else {
                                    Shadow(Color.White.copy(alpha = 0.85f), Offset(0f, 1f), 2f)
                                }
                            )
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = dateText,
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            letterSpacing = 1.6.sp,
                            color = variantTextColor.copy(alpha = 0.85f)
                        )
                    }
                }
            }

            // Clean Bottom Status Line (Green dot in both Dark & Light mode)
            Column(modifier = Modifier.fillMaxWidth()) {
                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(dividerColor))
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(statusDotColor)
                        )
                        Text(
                            text = tzLabel,
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp,
                            letterSpacing = 1.2.sp,
                            color = variantTextColor
                        )
                    }
                    Text(
                        text = ntpLabel,
                        fontFamily = JetBrainsMono,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp,
                        letterSpacing = 1.2.sp,
                        color = msColor
                    )
                }
            }
        }

        brightnessPct?.let { pct ->
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 18.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(barBg)
                    .border(1.dp, barBorder, RoundedCornerShape(999.dp))
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "${strings.standbyBrightness} $pct%",
                    fontFamily = JetBrainsMono,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = primaryDigitColor
                )
            }
        }

        AnimatedVisibility(
            visible = showControls,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 18.dp)
        ) {
            Row(
                modifier = Modifier
                    .shadow(16.dp, RoundedCornerShape(14.dp))
                    .clip(RoundedCornerShape(14.dp))
                    .background(barBg)
                    .border(1.dp, barBorder, RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(chipBg)
                        .border(1.dp, barBorder, RoundedCornerShape(8.dp))
                        .clickable {
                            onToggleCentiseconds(!showCentiseconds)
                            lastInteractionMs = System.currentTimeMillis()
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (showCentiseconds) msColor else mutedTextColor)
                    )
                    Text(
                        text = if (showCentiseconds) strings.standbyMsOn else strings.standbyMsOff,
                        fontFamily = JetBrainsMono,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp,
                        letterSpacing = 0.8.sp,
                        color = primaryDigitColor
                    )
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(chipBg)
                        .border(1.dp, barBorder, RoundedCornerShape(8.dp))
                        .clickable {
                            onSwitchStyle(if (layoutStyle == "classic") "dual" else "classic")
                            lastInteractionMs = System.currentTimeMillis()
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Canvas(modifier = Modifier.size(14.dp)) {
                        val tint = if (isDark) Color(0xFFFFC688) else Color(0xFF904D00)
                        val stroke = 1.5.dp.toPx()
                        drawRoundRect(tint, style = Stroke(stroke))
                        drawLine(tint, Offset(size.width / 2f, 0f), Offset(size.width / 2f, size.height), stroke)
                    }
                    Text(
                        text = if (layoutStyle == "classic") strings.standbyCol1 else strings.standbyCol2,
                        fontFamily = JetBrainsMono,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp,
                        letterSpacing = 0.8.sp,
                        color = primaryDigitColor
                    )
                }

                Box(modifier = Modifier.width(1.dp).height(22.dp).background(dividerColor))

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(exitBg)
                        .border(1.dp, barBorder, RoundedCornerShape(8.dp))
                        .clickable { onExit() }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = null,
                        tint = exitColor,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = strings.standbyExitLabel,
                        fontFamily = JetBrainsMono,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp,
                        letterSpacing = 0.8.sp,
                        color = exitColor
                    )
                }
            }
        }
    }
}
