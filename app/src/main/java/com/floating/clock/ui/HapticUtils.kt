package com.floating.clock.ui

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView

enum class HapticCue {
    SWITCH_ON,
    SWITCH_OFF,
    SELECTION,
    DRAG_START,
    SNAP_EDGE,
    SUBTLE_TAP
}

fun View.performChronosHaptic(cue: HapticCue, enabled: Boolean) {
    if (!enabled) return
    val constant = when (cue) {
        HapticCue.SWITCH_ON -> when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> HapticFeedbackConstants.TOGGLE_ON
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> HapticFeedbackConstants.CONFIRM
            else -> HapticFeedbackConstants.CONTEXT_CLICK
        }
        HapticCue.SWITCH_OFF -> when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> HapticFeedbackConstants.TOGGLE_OFF
            else -> HapticFeedbackConstants.CLOCK_TICK
        }
        HapticCue.DRAG_START -> when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> HapticFeedbackConstants.GESTURE_START
            else -> HapticFeedbackConstants.VIRTUAL_KEY
        }
        HapticCue.SNAP_EDGE -> when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> HapticFeedbackConstants.GESTURE_END
            else -> HapticFeedbackConstants.CLOCK_TICK
        }
        HapticCue.SELECTION -> HapticFeedbackConstants.CLOCK_TICK
        HapticCue.SUBTLE_TAP -> HapticFeedbackConstants.VIRTUAL_KEY
    }
    @Suppress("DEPRECATION")
    runCatching {
        performHapticFeedback(constant, HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING)
    }
}

@Composable
fun rememberChronosHaptic(enabled: Boolean): (HapticCue) -> Unit {
    val view = LocalView.current
    return remember(view, enabled) {
        { cue -> view.performChronosHaptic(cue, enabled) }
    }
}
