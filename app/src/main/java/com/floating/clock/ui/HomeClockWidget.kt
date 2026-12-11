package com.floating.clock.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import com.floating.clock.ui.theme.*
import kotlinx.coroutines.delay
import java.util.*

@Composable
fun HomeClockWidget(
    config: ClockConfig,
    hasPermission: Boolean = true,
    isActive: Boolean = false,
    ntpSyncManager: NtpTimeSyncManager? = null,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val strings = LocalAppStrings.current

    var timeHms by remember { mutableStateOf("16:37:12") }
    var timeMs by remember { mutableStateOf("56") }
    var timeAmPm by remember { mutableStateOf("") }

    // Precision update (50Hz when showing centiseconds, 10Hz when hidden)
    LaunchedEffect(config.timeZoneId, config.timezoneMode, config.is24HourFormat, config.showCentiseconds, config.isNtpSyncEnabled) {
        val effectiveTzId = if (config.timezoneMode == "system") {
            TimeZone.getDefault().id
        } else {
            config.timeZoneId
        }
        val timeZone = TimeZone.getTimeZone(effectiveTzId)
        val calendar = Calendar.getInstance(timeZone)
        val refreshMs = if (config.showCentiseconds) 20L else 100L

        while (true) {
            val now = ntpSyncManager?.currentTimeMillis(config.isNtpSyncEnabled) ?: System.currentTimeMillis()
            calendar.timeInMillis = now

            val hour = if (config.is24HourFormat) {
                calendar.get(Calendar.HOUR_OF_DAY)
            } else {
                calendar.get(Calendar.HOUR).let { if (it == 0) 12 else it }
            }
            val minute = calendar.get(Calendar.MINUTE)
            val second = calendar.get(Calendar.SECOND)
            val millisecond = calendar.get(Calendar.MILLISECOND)
            val centisecond = (millisecond / 10) % 100

            timeHms = String.format(Locale.US, "%02d:%02d:%02d", hour, minute, second)
            timeAmPm = if (config.is24HourFormat) {
                ""
            } else if (calendar.get(Calendar.AM_PM) == Calendar.AM) {
                "AM"
            } else {
                "PM"
            }
            timeMs = String.format(Locale.US, "%02d", centisecond)

            delay(refreshMs)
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
    val outerFrameBrush = if (isDark) {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFF2B2E36),
                Color(0xFF1C1D22),
                Color(0xFF121316)
            )
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                Color(0xFFFFFFFF),
                Color(0xFFDFE3EA),
                Color(0xFFCDD3DC)
            )
        )
    }
    val outerBorderBrush = if (isDark) {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.22f),
                Color.White.copy(alpha = 0.04f),
                Color.Black.copy(alpha = 0.85f)
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.95f),
                Color(0xFFD5DBE4),
                Color(0xFFB8C0CC)
            )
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
    val msColor = if (isDark) Color(0xFFD1D5DB) else Color(0xFF475569)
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
                // Glass optical reflection across upper 48% of the LCD face
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(80.dp)
                        .align(Alignment.TopCenter)
                        .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                        .background(brush = glassReflectionBrush)
                )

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

                        val activeTimeText = buildAnnotatedString {
                            withStyle(
                                SpanStyle(
                                    fontSize = 42.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = JetBrainsMono,
                                    color = hmsColor,
                                    letterSpacing = (-1.5).sp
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
                                        letterSpacing = 1.sp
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
                                        letterSpacing = (-0.5).sp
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
                                        letterSpacing = 0.5.sp
                                    )
                                ) {
                                    append(" $timeAmPm")
                                }
                            }
                        }

                        Text(
                            text = activeTimeText,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            style = TextStyle(
                                shadow = if (isDark) {
                                    Shadow(
                                        color = Color.Black.copy(alpha = 0.92f),
                                        offset = Offset(0f, 4f),
                                        blurRadius = 8f
                                    )
                                } else {
                                    Shadow(
                                        color = Color.White.copy(alpha = 0.9f),
                                        offset = Offset(0f, 2f),
                                        blurRadius = 2f
                                    )
                                }
                            )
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
                                        color = ChronosAmberFilament.copy(alpha = 0.35f),
                                        shape = RoundedCornerShape(4.dp)
                                    )
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = strings.unauthorized,
                                    fontFamily = JetBrainsMono,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 9.sp,
                                    color = badgeTextColor,
                                    letterSpacing = 1.sp
                                )
                            }
                        }
                    } else {
                        val readyTextColor = if (isDark) Color(0xFFA0A5B0) else Color(0xFF64748B)
                        val activeStatusColor = if (isDark) ChronosPhosphorGreen else Color(0xFF059669)
                        val dotActiveColor = if (isDark) ChronosPhosphorGreen else Color(0xFF10B981)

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

        // Hardware specification caption underneath frame
        val specColor = if (isDark) Color(0xFF6B7280) else Color(0xFF64748B)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = strings.hardwareSpecLeft,
                fontFamily = JetBrainsMono,
                fontSize = 9.5.sp,
                color = specColor,
                letterSpacing = 0.8.sp
            )
            Text(
                text = strings.hardwareSpecRight,
                fontFamily = JetBrainsMono,
                fontSize = 9.5.sp,
                color = specColor,
                letterSpacing = 0.8.sp
            )
        }
    }
}
