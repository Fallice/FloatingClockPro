package com.floating.clock.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.floating.clock.NtpTimeSyncManager
import com.floating.clock.data.ClockConfig
import com.floating.clock.data.ClockSkin
import com.floating.clock.ui.theme.*
import kotlinx.coroutines.delay
import java.util.*
import kotlin.math.roundToInt

@Composable
fun HomeClockWidget(
    config: ClockConfig,
    hasPermission: Boolean = true,
    isActive: Boolean = false,
    ntpSyncManager: NtpTimeSyncManager? = null,
    onFullscreenClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val currentSkin = LocalClockSkin.current
    val isRacing = currentSkin == ClockSkin.RACING_CRIMSON
    val strings = LocalAppStrings.current
    val localView = LocalView.current

    var timeHms by remember { mutableStateOf("16:37:12") }
    var timeMs by remember { mutableStateOf("56") }
    var timeAmPm by remember { mutableStateOf("") }

    // VSync-aligned zero-GC update when showing centiseconds; 1Hz whole-second aligned when hidden
    LaunchedEffect(config.timeZoneId, config.timezoneMode, config.is24HourFormat, config.showCentiseconds, config.isNtpSyncEnabled) {
        val effectiveTzId = if (config.timezoneMode == "system") {
            TimeZone.getDefault().id
        } else {
            config.timeZoneId
        }
        val timeZone = TimeZone.getTimeZone(effectiveTzId)
        val calendar = Calendar.getInstance(timeZone)
        var lastSecondEpoch = Long.MIN_VALUE
        var lastCentisecond = -1

        while (true) {
            val now = ntpSyncManager?.currentTimeMillis(config.isNtpSyncEnabled) ?: System.currentTimeMillis()
            val currentSecondEpoch = now / 1000L
            if (currentSecondEpoch != lastSecondEpoch) {
                lastSecondEpoch = currentSecondEpoch
                calendar.timeInMillis = now
                val hour = if (config.is24HourFormat) {
                    calendar.get(Calendar.HOUR_OF_DAY)
                } else {
                    calendar.get(Calendar.HOUR).let { if (it == 0) 12 else it }
                }
                val minute = calendar.get(Calendar.MINUTE)
                val second = calendar.get(Calendar.SECOND)
                val hStr = if (hour < 10) "0$hour" else "$hour"
                val mStr = if (minute < 10) "0$minute" else "$minute"
                val sStr = if (second < 10) "0$second" else "$second"
                timeHms = "$hStr:$mStr:$sStr"
                timeAmPm = if (config.is24HourFormat) {
                    ""
                } else if (calendar.get(Calendar.AM_PM) == Calendar.AM) {
                    "AM"
                } else {
                    "PM"
                }
            }

            val msIntoSec = (now % 1000L).let { if (it < 0L) it + 1000L else it }
            if (config.showCentiseconds) {
                val cs = (msIntoSec / 10L).toInt()
                if (cs != lastCentisecond) {
                    lastCentisecond = cs
                    timeMs = if (cs < 10) "0$cs" else "$cs"
                }
                withFrameNanos { }
            } else {
                delay((1000L - msIntoSec).coerceIn(16L, 1000L))
            }
        }
    }

    // Ping / breathing animation for status indicator
    val infiniteTransition = rememberInfiniteTransition(label = "indicator_pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.5f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )

    val outerShadowColor = if (isDark) Color.Black.copy(alpha = 0.95f) else Color(0xFFBDC5D2).copy(alpha = 0.78f)
    val outerHighlightColor = if (isDark) Color.White.copy(alpha = 0.10f) else Color.White
    val outerFrameBrush = when {
        isRacing -> Brush.linearGradient(
            colors = listOf(Color(0xFFFFFFFF), Color(0xFFE6E9EF), Color(0xFFD0D5DF))
        )
        isDark -> Brush.verticalGradient(
            colors = listOf(Color(0xFF2B2E36), Color(0xFF1C1D22), Color(0xFF121316))
        )
        else -> Brush.linearGradient(
            colors = listOf(Color(0xFFFFFFFF), Color(0xFFDFE3EA), Color(0xFFCDD3DC))
        )
    }
    val outerBorderBrush = when {
        isRacing -> Brush.verticalGradient(
            colors = listOf(Color.White, Color(0xFFD4D8E0), Color(0xFF9EA6B5))
        )
        isDark -> Brush.verticalGradient(
            colors = listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.04f), Color.Black.copy(alpha = 0.85f))
        )
        else -> Brush.verticalGradient(
            colors = listOf(Color.White.copy(alpha = 0.95f), Color(0xFFD5DBE4), Color(0xFFB8C0CC))
        )
    }

    val recessedChassisBrush = if (isDark) {
        Brush.linearGradient(
            colors = listOf(
                Color(0xFF0E0F12),
                Color(0xFF18191E)
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFFE4E7EC),
                Color(0xFFEDF0F5),
                Color(0xFFF4F6FA)
            )
        )
    }
    val recessedBorderColor = if (isDark) Color.White.copy(alpha = 0.05f) else Color.Black.copy(alpha = 0.06f)
    val glassReflectionBrush = if (isDark) {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.07f),
                Color.White.copy(alpha = 0.005f)
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.65f),
                Color.White.copy(alpha = 0.05f)
            )
        )
    }

    val ghostColor = if (isDark) Color.White.copy(alpha = 0.042f) else Color(0xFF0F172A).copy(alpha = 0.055f)
    val hmsColor = if (isDark) Color(0xFFFFFFFF) else Color(0xFF0F172A)
    val dotColor = if (isDark) Color(0xFF717682) else Color(0xFF94A3B8)
    val msColor = when {
        isRacing -> Color(0xFFEF4444)
        isDark -> Color(0xFFD1D5DB)
        else -> Color(0xFF475569)
    }
    val dividerColor = if (isDark) Color.White.copy(alpha = 0.04f) else Color(0xFFCBD5E1).copy(alpha = 0.70f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Milled Outer Beveled Frame with Deep Neumorphic Elevation (Matching Stitch Screen 15 Dark & Screen 8 Light)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .neumorphicRectShadow(
                    cornerRadius = 20.dp,
                    shadowColor = outerShadowColor,
                    highlightColor = outerHighlightColor,
                    offsetY = 16.dp,
                    blurRadius = 30.dp
                )
                .clip(RoundedCornerShape(20.dp))
                .background(brush = outerFrameBrush)
                .border(
                    width = 1.2.dp,
                    brush = outerBorderBrush,
                    shape = RoundedCornerShape(20.dp)
                )
                .padding(3.5.dp)
        ) {
            // Deep Sunken Inset Digital Glass Core (clock-recessed-chassis)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(brush = recessedChassisBrush)
                    .border(
                        width = 1.dp,
                        color = recessedBorderColor,
                        shape = RoundedCornerShape(16.dp)
                    )
            ) {
                // Racing Crimson: subtle micro-grid texture + uniform crisp white top/bottom bezel ticks (9fcd6b06)
                if (isRacing) {
                    Canvas(
                        modifier = Modifier
                            .matchParentSize()
                            .clip(RoundedCornerShape(16.dp))
                    ) {
                        val gridStep = 16.dp.toPx()
                        val gridCol = Color.White.copy(alpha = 0.03f)
                        var x = gridStep
                        while (x < size.width) {
                            drawLine(gridCol, Offset(x, 0f), Offset(x, size.height), strokeWidth = 0.6.dp.toPx())
                            x += gridStep
                        }
                        var y = gridStep
                        while (y < size.height) {
                            drawLine(gridCol, Offset(0f, y), Offset(size.width, y), strokeWidth = 0.6.dp.toPx())
                            y += gridStep
                        }
                        // Top & bottom precision bezel tick marks (uniform white, no red)
                        val tickStep = 8.dp.toPx()
                        val tickCol = Color.White.copy(alpha = 0.14f)
                        val tickH = 5.5.dp.toPx()
                        var tx = 16.dp.toPx()
                        while (tx < size.width - 16.dp.toPx()) {
                            drawLine(tickCol, Offset(tx, 5.dp.toPx()), Offset(tx, 5.dp.toPx() + tickH), strokeWidth = 1.dp.toPx())
                            drawLine(tickCol, Offset(tx, size.height - 5.dp.toPx() - tickH), Offset(tx, size.height - 5.dp.toPx()), strokeWidth = 1.dp.toPx())
                            tx += tickStep
                        }
                    }
                }

                // Glass optical reflection across upper 48% of the LCD face
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(80.dp)
                        .align(Alignment.TopCenter)
                        .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                        .background(brush = glassReflectionBrush)
                )

                // Tactile Circular Fullscreen Entry Button at top-right inside LCD core (Stitch 9cd7454b & 1c3285fe)
                if (onFullscreenClick != null) {
                    val fsBg = if (isDark) {
                        Brush.linearGradient(
                            colors = listOf(Color(0xFF2A2D36), Color(0xFF17181C), Color(0xFF101114))
                        )
                    } else {
                        Brush.linearGradient(
                            colors = listOf(Color.White, Color(0xFFECEFF4))
                        )
                    }
                    val fsBorder = if (isDark) Color.White.copy(alpha = 0.08f) else Color(0xFFD2D8E2)
                    val fsIconTint = if (isDark) Color(0xFFA3A8B4) else Color(0xFF475569)
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 12.dp, end = 12.dp)
                            .size(28.dp)
                            .neumorphicCircularShadow(
                                elevation = 4.dp,
                                shadowColor = if (isDark) Color.Black.copy(alpha = 0.85f) else Color(0xFF94A3B8).copy(alpha = 0.45f),
                                highlightColor = if (isDark) Color.White.copy(alpha = 0.08f) else Color.White,
                                offsetX = 2.dp,
                                offsetY = 3.dp,
                                blurRadius = 6.dp,
                                highlightBlur = 4.dp
                            )
                            .clip(CircleShape)
                            .background(brush = fsBg)
                            .border(0.8.dp, fsBorder, CircleShape)
                            .clickable { onFullscreenClick() },
                        contentAlignment = Alignment.Center
                    ) {
                        DisplayMonitorIcon(
                            tint = fsIconTint,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }

                // Main Content Column: Active Digital Readout + Ghost Segments + Divider + Subline
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 30.dp, bottom = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Shared Readout Box so 88:88:88.88 and active time digits share the exact same anchor
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        // Background Faint LED Ghost Segment Grid (Authentic hardware feel from Stitch:
                        // translate-y-3 scale-y-110 so upper half overlaps lower half of numerals)
                        Text(
                            text = if (config.showCentiseconds) "88:88:88.88" else "88:88:88",
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.Bold,
                            fontSize = 40.sp,
                            letterSpacing = (-1.5).sp,
                            color = ghostColor,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            modifier = Modifier
                                .offset(y = 12.dp)
                                .scale(scaleX = 1f, scaleY = 1.08f)
                        )

                        val hmsShadow = if (isDark) {
                            Shadow(
                                color = Color.Black.copy(alpha = 0.96f),
                                offset = Offset(0f, 3.5f),
                                blurRadius = 9f
                            )
                        } else {
                            Shadow(
                                color = Color.White.copy(alpha = 0.92f),
                                offset = Offset(0f, 2f),
                                blurRadius = 2f
                            )
                        }
                        val msShadow = if (isRacing) {
                            Shadow(
                                color = Color(0xFFFF3B30).copy(alpha = 0.65f),
                                offset = Offset.Zero,
                                blurRadius = 14f
                            )
                        } else {
                            hmsShadow
                        }

                        val activeTimeText = buildAnnotatedString {
                            withStyle(
                                SpanStyle(
                                    fontSize = 42.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = JetBrainsMono,
                                    color = hmsColor,
                                    letterSpacing = (-1.5).sp,
                                    shadow = hmsShadow
                                )
                            ) {
                                append(timeHms)
                            }
                            if (config.showCentiseconds) {
                                withStyle(
                                    SpanStyle(
                                        fontSize = 30.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = JetBrainsMono,
                                        color = dotColor,
                                        letterSpacing = 1.sp,
                                        shadow = if (isRacing) msShadow else hmsShadow
                                    )
                                ) {
                                    append(".")
                                }
                                withStyle(
                                    SpanStyle(
                                        fontSize = 30.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFamily = JetBrainsMono,
                                        color = msColor,
                                        letterSpacing = (-0.5).sp,
                                        shadow = msShadow
                                    )
                                ) {
                                    append(timeMs)
                                }
                            }
                            if (timeAmPm.isNotEmpty()) {
                                withStyle(
                                    SpanStyle(
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = JetBrainsMono,
                                        color = msColor,
                                        letterSpacing = 0.5.sp,
                                        shadow = msShadow
                                    )
                                ) {
                                    append(" $timeAmPm")
                                }
                            }
                        }

                        Text(
                            text = activeTimeText,
                            textAlign = TextAlign.Center,
                            maxLines = 1
                        )
                    }

                    Spacer(modifier = Modifier.height(22.dp))

                    // Hairline divider matching Stitch
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(dividerColor)
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // Bottom Micro-Subline Details inside Panel (Screen 15/3 Dark & Screen 8/12 Light)
                    if (!hasPermission) {
                        val missingColor = if (isDark) Color(0xFFFBBF24).copy(alpha = 0.92f) else Color(0xFFB45309)
                        val badgeTextColor = if (isDark) ChronosAmberFilament else Color(0xFFB45309)
                        val badgeBgColor = if (isDark) ChronosAmberFilament.copy(alpha = 0.12f) else Color(0xFFF59E0B).copy(alpha = 0.14f)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f, fill = false),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier.size(8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .scale(pulseScale)
                                            .clip(CircleShape)
                                            .background(ChronosAmberFilament.copy(alpha = pulseAlpha * 0.6f))
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(if (isDark) Color(0xFFFBBF24) else Color(0xFFF59E0B))
                                            .shadow(6.dp, CircleShape, spotColor = ChronosAmberFilament)
                                    )
                                }
                                Text(
                                    text = strings.overlayPermissionMissing,
                                    fontFamily = JetBrainsMono,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 10.5.sp,
                                    color = missingColor,
                                    letterSpacing = 0.8.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Spacer(modifier = Modifier.width(6.dp))

                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(badgeBgColor)
                                    .border(
                                        width = 1.dp,
                                        color = ChronosAmberFilament.copy(alpha = 0.28f),
                                        shape = RoundedCornerShape(4.dp)
                                    )
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = strings.unauthorized,
                                    fontFamily = JetBrainsMono,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 9.sp,
                                    lineHeight = 11.sp,
                                    color = badgeTextColor,
                                    letterSpacing = 0.8.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    } else {
                        val readyTextColor = if (isDark) Color(0xFFA0A5B0) else Color(0xFF64748B)
                        val activeStatusColor = when {
                            isRacing -> Color(0xFFEF4444)
                            isDark -> ChronosPhosphorGreen
                            else -> Color(0xFF059669)
                        }
                        val dotActiveColor = when {
                            isRacing -> Color(0xFFEF4444)
                            isDark -> ChronosPhosphorGreen
                            else -> Color(0xFF10B981)
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f, fill = false),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(dotActiveColor)
                                        .shadow(4.dp, CircleShape, spotColor = dotActiveColor)
                                )
                                Text(
                                    text = if (isActive) strings.activeOverlay else strings.floatWindowReady,
                                    fontFamily = JetBrainsMono,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 10.5.sp,
                                    color = readyTextColor,
                                    letterSpacing = 0.8.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Spacer(modifier = Modifier.width(6.dp))

                            Text(
                                text = if (isActive) strings.running else strings.standby,
                                fontFamily = JetBrainsMono,
                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 10.5.sp,
                                color = if (isActive) activeStatusColor else readyTextColor,
                                letterSpacing = 1.sp
                            )
                        }
                    }
                }
            }
        }

        // Skin name + real accuracy & refresh rate caption underneath frame
        val specColor = if (isDark) Color(0xFF6B7280) else Color(0xFF64748B)
        val skinName = currentSkin.localizedName(strings)
        val accuracyText = if (config.showCentiseconds) strings.hardwareAccuracy001 else strings.hardwareAccuracy1
        val screenHz = (localView.display?.refreshRate ?: 60f).roundToInt().coerceAtLeast(1)
        val effectiveHz = if (!config.showCentiseconds) 1 else screenHz.coerceAtMost(100)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "$skinName • $accuracyText",
                fontFamily = JetBrainsMono,
                fontSize = 9.5.sp,
                color = specColor,
                letterSpacing = 0.8.sp
            )
            Text(
                text = "${strings.hardwareRefreshPrefix} ${effectiveHz}Hz",
                fontFamily = JetBrainsMono,
                fontSize = 9.5.sp,
                color = specColor,
                letterSpacing = 0.8.sp
            )
        }
    }
}
