package com.floating.clock.ui

import android.app.Activity
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.floating.clock.BillingManager
import com.floating.clock.BillingUiEvent
import com.floating.clock.ProTrialManager
import com.floating.clock.RewardedAdManager
import com.floating.clock.ui.theme.*
import kotlinx.coroutines.flow.collectLatest

@Composable
fun RemoveAdsScreen(
    billingManager: BillingManager,
    onBack: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val strings = LocalAppStrings.current
    val proStrings = remember(strings.languageCode) { getProSkinStrings(strings.languageCode) }
    val hapticEnabled = LocalHapticEnabled.current
    val context = LocalContext.current
    val view = LocalView.current
    val activity = context as? Activity

    val isLifetimePro by billingManager.isAdFree.collectAsState()
    val formattedPrice by billingManager.formattedPrice.collectAsState()
    val isProductReady by billingManager.isProductReady.collectAsState()
    val isPurchasing by billingManager.isPurchasing.collectAsState()

    val trialManager = remember { ProTrialManager.getInstance(context) }
    val isTrialActive by trialManager.isTrialActive.collectAsState()
    val trialRemainingMs by trialManager.trialRemainingMs.collectAsState()

    val rewardedAdManager = remember { RewardedAdManager.getInstance(context) }
    val isLoadingAd by rewardedAdManager.isLoadingAd.collectAsState()
    var isRequestingVideo by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        trialManager.refreshTrialState()
        billingManager.events.collectLatest { event ->
            when (event) {
                is BillingUiEvent.PurchaseSuccess -> {
                    Toast.makeText(context, strings.removeAdsPurchasedSuccess, Toast.LENGTH_SHORT).show()
                }
                is BillingUiEvent.RestoredSuccess -> {
                    Toast.makeText(context, strings.removeAdsRestoredSuccess, Toast.LENGTH_SHORT).show()
                }
                is BillingUiEvent.NoPurchasesFound -> {
                    Toast.makeText(context, strings.removeAdsNoPurchasesFound, Toast.LENGTH_SHORT).show()
                }
                is BillingUiEvent.UserCancelled -> {
                    Toast.makeText(context, strings.removeAdsCancelledToast, Toast.LENGTH_SHORT).show()
                }
                is BillingUiEvent.ProductUnavailable -> {
                    Toast.makeText(context, strings.removeAdsProductUnavailableToast, Toast.LENGTH_SHORT).show()
                }
                is BillingUiEvent.BillingUnavailable -> {
                    Toast.makeText(context, strings.removeAdsBillingUnavailableToast, Toast.LENGTH_SHORT).show()
                }
                is BillingUiEvent.Error -> {
                    Toast.makeText(context, event.message, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    // Strictly Settings page dark/light warm amber-gold palette (never green)
    val pageBg = if (isDark) ChronosSurface else ChronosLightSettingsSurface
    val cardBg = if (isDark) ChronosSurfaceContainer else Color.White
    val cardBorder = if (isDark) Color.White.copy(alpha = 0.08f) else Color(0xFFE4E7EE)
    val titleCol = if (isDark) ChronosOnSurface else Color(0xFF0F172A)
    val subCol = if (isDark) ChronosOnSurfaceVariant else Color(0xFF64748B)
    val accentCol = if (isDark) ChronosPrimary else Color(0xFFF97316)
    val accentTextOnFill = if (isDark) Color(0xFF1A1104) else Color.White

    Scaffold(
        containerColor = pageBg,
        topBar = {
            // Centered title + right circular tactile close button (ae2e09de / 3101b682 / fbfcda05)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                if (isLifetimePro) {
                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Text(
                            text = "Floating Clock",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = titleCol
                        )
                        ChronosAmberProBadge(cornerRadius = 9999.dp)
                    }
                } else {
                    Text(
                        text = proStrings.proModalTitle,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = titleCol,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .size(36.dp)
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
                                if (isDark) listOf(Color(0xFF2C2E35), Color(0xFF18191D))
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
                        .clickable {
                            view.performChronosHaptic(HapticCue.SUBTLE_TAP, hapticEnabled)
                            onBack()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = null,
                        tint = if (isDark) Color(0xFFD4D4D8) else Color(0xFF475569),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    ) { paddingValues ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(pageBg)
        ) {
            val minBodyHeight = maxHeight
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = minBodyHeight)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Centered main content group
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = if (isLifetimePro) 28.dp else 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Headline: Floating Clock [PRO] (proportionally scaled badge)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Floating Clock",
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            color = titleCol
                        )
                        ChronosAmberProBadge(hero = true)
                    }

            if (isLifetimePro) {
                // Lifetime Purchased Layout matching user's reference (media_1798223203096_1a871723.jpg)
                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = strings.removeAdsActiveBadge,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = titleCol,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = strings.removeAdsPageDesc,
                    fontSize = 12.5.sp,
                    color = subCol,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(22.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(
                            elevation = if (isDark) 16.dp else 6.dp,
                            shape = RoundedCornerShape(16.dp),
                            spotColor = if (isDark) Color(0xFFD4AF37).copy(alpha = 0.25f) else Color.Black.copy(alpha = 0.18f),
                            ambientColor = if (isDark) Color(0xFFD4AF37).copy(alpha = 0.15f) else Color.Black.copy(alpha = 0.10f)
                        )
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            if (isDark) {
                                Brush.linearGradient(
                                    colors = listOf(Color(0xFF212228), Color(0xFF17181C), Color(0xFF131418))
                                )
                            } else {
                                Brush.verticalGradient(listOf(Color.White, Color(0xFFFAFBFD)))
                            }
                        )
                        .border(
                            1.dp,
                            if (isDark) Color.White.copy(alpha = 0.10f) else Color(0xFFE4E7EE),
                            RoundedCornerShape(16.dp)
                        )
                        .padding(20.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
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
                                        .background(accentCol)
                                )
                                Text(
                                    text = proStrings.proOwnedStatusTitle,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = titleCol
                                )
                            }
                            Text(
                                text = strings.removeAdsTag,
                                fontFamily = JetBrainsMono,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = accentCol
                            )
                        }

                        HorizontalDivider(color = cardBorder)

                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            ProFeatureLine(proStrings.proUnlockedBenefit1, accentCol, titleCol, proStrings.proUnlockedBenefit1Desc, subCol)
                            ProFeatureLine(proStrings.proUnlockedBenefit2, accentCol, titleCol, proStrings.proUnlockedBenefit2Desc, subCol)
                            ProFeatureLine(proStrings.proUnlockedBenefit3, accentCol, titleCol, proStrings.proUnlockedBenefit3Desc, subCol)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(cardBg)
                        .border(1.dp, cardBorder, RoundedCornerShape(14.dp))
                        .padding(vertical = 15.dp, horizontal = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = proStrings.proOwnedRestoreHint,
                        fontSize = 12.5.sp,
                        color = subCol,
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(modifier = Modifier.weight(1f, fill = false))
            } else {
                // Unpurchased / Active 24h Trial State
                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = strings.removeAdsPageDesc,
                    fontSize = 12.5.sp,
                    color = subCol,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(20.dp))

                // Lifetime Card with Gunmetal Sheen & perched top-right pill (3101b682 & fbfcda05)
                Box(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 9.dp)
                            .shadow(
                                elevation = if (isDark) 18.dp else 6.dp,
                                shape = RoundedCornerShape(16.dp),
                                spotColor = if (isDark) Color(0xFFD4AF37).copy(alpha = 0.28f) else Color(0xFFF59E0B).copy(alpha = 0.18f),
                                ambientColor = if (isDark) Color(0xFFFF9F0A).copy(alpha = 0.15f) else Color.Black.copy(alpha = 0.10f)
                            )
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                if (isDark) {
                                    Brush.linearGradient(
                                        colors = listOf(Color(0xFF212228), Color(0xFF17181C), Color(0xFF131418))
                                    )
                                } else {
                                    Brush.verticalGradient(listOf(Color.White, Color(0xFFFAFBFD)))
                                }
                            )
                            .border(1.dp, Color(0xFFFF9F0A).copy(alpha = 0.60f), RoundedCornerShape(16.dp))
                            .padding(20.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Text(
                                    text = proStrings.proLifetimeCardTitle,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = titleCol,
                                    modifier = Modifier.padding(top = 4.dp)
                                )

                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = if (isProductReady && !formattedPrice.isNullOrBlank()) {
                                            formattedPrice!!
                                        } else {
                                            strings.removeAdsBuyPriceUnavailable
                                        },
                                        fontFamily = JetBrainsMono,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = if (isProductReady && !formattedPrice.isNullOrBlank()) 22.sp else 12.sp,
                                        color = titleCol
                                    )
                                    Text(
                                        text = strings.removeAdsSubtitle,
                                        fontSize = 10.5.sp,
                                        color = subCol
                                    )
                                }
                            }

                            HorizontalDivider(color = cardBorder)

                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                ProFeatureLine(strings.removeAdsBenefit1, accentCol, titleCol, strings.removeAdsBenefit1Desc, subCol)
                                ProFeatureLine(strings.removeAdsBenefit2, accentCol, titleCol, strings.removeAdsBenefit2Desc, subCol)
                                ProFeatureLine(strings.removeAdsBenefit3, accentCol, titleCol, strings.removeAdsBenefit3Desc, subCol)
                            }

                            // 3D Beveled Amber-Gold CTA Button (3101b682 & fbfcda05)
                            val ctaLabel = if (isProductReady && !formattedPrice.isNullOrBlank()) {
                                "${strings.removeAdsBuyBtn} · $formattedPrice"
                            } else {
                                strings.removeAdsBuyBtn
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .neumorphicRectShadow(
                                        cornerRadius = 12.dp,
                                        shadowColor = Color(0xFFFF9F0A).copy(alpha = if (isDark) 0.28f else 0.20f),
                                        highlightColor = Color.Transparent,
                                        contactShadowColor = Color(0xFFFF9F0A).copy(alpha = 0.14f),
                                        offsetY = 3.dp,
                                        blurRadius = 12.dp
                                    )
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        Brush.verticalGradient(
                                            colors = listOf(Color(0xFFFFB84D), Color(0xFFFF9F0A), Color(0xFFE08600))
                                        )
                                    )
                                    .border(
                                        1.dp,
                                        Color(0xFFD98200).copy(alpha = 0.65f),
                                        RoundedCornerShape(12.dp)
                                    )
                                    .clickable(enabled = !isPurchasing) {
                                        view.performChronosHaptic(HapticCue.SWITCH_ON, hapticEnabled)
                                        if (activity != null) {
                                            billingManager.launchRemoveAdsPurchase(activity)
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                // Top specular highlight hairline
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(1.dp)
                                        .align(Alignment.TopCenter)
                                        .background(Color.White.copy(alpha = 0.48f))
                                )
                                Text(
                                    text = ctaLabel,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = Color(0xFF121316)
                                )
                            }
                        }
                    }

                    // Perched top-right slim pill badge matching 3101b682 & fbfcda05
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(end = 18.dp)
                            .shadow(6.dp, RoundedCornerShape(9999.dp), spotColor = Color(0xFFFF9F0A).copy(alpha = 0.5f))
                            .clip(RoundedCornerShape(9999.dp))
                            .background(Color(0xFFFF9F0A))
                            .padding(horizontal = 10.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = proStrings.proLifetimeBadge,
                            fontSize = 9.5.sp,
                            lineHeight = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.8.sp,
                            color = Color(0xFF121316)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HorizontalDivider(modifier = Modifier.weight(1f), color = cardBorder)
                    Text(
                        text = if (isTrialActive) proStrings.proCurrentTrialDivider else proStrings.proOrTryFreeDivider,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = subCol
                    )
                    HorizontalDivider(modifier = Modifier.weight(1f), color = cardBorder)
                }

                Spacer(modifier = Modifier.height(14.dp))

                if (isTrialActive) {
                    val progress = (trialRemainingMs.toFloat() / ProTrialManager.TRIAL_DURATION_MS.toFloat()).coerceIn(0f, 1f)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .neumorphicRectShadow(
                                cornerRadius = 14.dp,
                                shadowColor = if (isDark) Color.Black.copy(alpha = 0.78f) else Color(0xFF94A3B8).copy(alpha = 0.30f),
                                highlightColor = if (isDark) Color.White.copy(alpha = 0.08f) else Color.White,
                                contactShadowColor = if (isDark) Color.Black.copy(alpha = 0.88f) else Color(0xFF64748B).copy(alpha = 0.18f),
                                offsetY = 6.dp,
                                blurRadius = 16.dp
                            )
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                Brush.verticalGradient(
                                    if (isDark) listOf(Color(0xFF23252C), Color(0xFF16171C))
                                    else listOf(Color.White, Color(0xFFF5F7FB))
                                )
                            )
                            .border(
                                1.dp,
                                Brush.verticalGradient(
                                    if (isDark) listOf(accentCol.copy(alpha = 0.55f), Color.Black.copy(alpha = 0.72f))
                                    else listOf(accentCol.copy(alpha = 0.50f), Color(0xFFCBD5E1))
                                ),
                                RoundedCornerShape(14.dp)
                            )
                            .padding(18.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(accentCol)
                                )
                                Text(
                                    text = proStrings.proTrialActiveStatus,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = accentCol
                                )
                            }

                            Text(
                                text = ProTrialManager.formatCountdown(trialRemainingMs),
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.Bold,
                                fontSize = 32.sp,
                                color = titleCol,
                                letterSpacing = 1.sp
                            )

                            // Custom sleek 8dp rounded-full countdown progress bar (fbfcda05)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(9999.dp))
                                    .background(if (isDark) Color.Black.copy(alpha = 0.50f) else Color(0xFFE2E8F0))
                                    .padding(1.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(progress)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(9999.dp))
                                        .background(Color(0xFFFF9F0A))
                                )
                            }

                            Text(
                                text = proStrings.proTrialActiveHint,
                                fontSize = 11.sp,
                                color = subCol,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .neumorphicRectShadow(
                                cornerRadius = 14.dp,
                                shadowColor = if (isDark) Color.Black.copy(alpha = 0.72f) else Color(0xFF94A3B8).copy(alpha = 0.28f),
                                highlightColor = if (isDark) Color.White.copy(alpha = 0.08f) else Color.White,
                                contactShadowColor = if (isDark) Color.Black.copy(alpha = 0.85f) else Color(0xFF64748B).copy(alpha = 0.18f),
                                offsetY = 5.dp,
                                blurRadius = 12.dp
                            )
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                Brush.verticalGradient(
                                    if (isDark) listOf(Color(0xFF28292F), Color(0xFF1A1B20))
                                    else listOf(Color.White, Color(0xFFF3F5F9))
                                )
                            )
                            .border(
                                1.dp,
                                if (isDark) Color.White.copy(alpha = 0.12f) else Color(0xFFD5DCE6),
                                RoundedCornerShape(14.dp)
                            )
                            .clickable(enabled = !isRequestingVideo) {
                                view.performChronosHaptic(HapticCue.SUBTLE_TAP, hapticEnabled)
                                if (activity != null) {
                                    isRequestingVideo = true
                                    rewardedAdManager.showRewardedAd(
                                        activity = activity,
                                        onRewardEarned = {
                                            isRequestingVideo = false
                                            trialManager.grantTrial24Hours()
                                            Toast.makeText(context, proStrings.proTrialUnlockedToast, Toast.LENGTH_SHORT).show()
                                        },
                                        onAdUnavailable = {
                                            isRequestingVideo = false
                                            Toast.makeText(context, proStrings.proTrialAdUnavailable, Toast.LENGTH_SHORT).show()
                                        }
                                    )
                                }
                            }
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        VideoTrialBadgeIcon(isDark = isDark)
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = if (isRequestingVideo || isLoadingAd) {
                                    proStrings.proTrialLoadingAd
                                } else {
                                    proStrings.proTrialWatchTitle
                                },
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = titleCol
                            )
                            Text(
                                text = proStrings.proTrialWatchSub,
                                fontSize = 11.5.sp,
                                lineHeight = 15.sp,
                                color = subCol,
                                maxLines = 2
                            )
                        }
                    }
                }
                } // end centered main content group

                // Footer pinned cleanly to bottom of viewport
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = strings.removeAdsDisclaimer,
                        fontSize = 11.sp,
                        color = subCol,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = strings.removeAdsRestoreBtn,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = accentCol,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                view.performChronosHaptic(HapticCue.SUBTLE_TAP, hapticEnabled)
                                billingManager.restorePurchases(userInitiated = true)
                            }
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}
}

@Composable
private fun ProFeatureLine(
    text: String,
    checkColor: Color,
    textColor: Color,
    subtitle: String? = null,
    subtitleColor: Color = textColor.copy(alpha = 0.68f)
) {
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.Check,
            contentDescription = null,
            tint = checkColor,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(16.dp)
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = text,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = textColor
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    fontSize = 11.5.sp,
                    lineHeight = 15.sp,
                    color = subtitleColor.copy(alpha = 0.80f)
                )
            }
        }
    }
}
