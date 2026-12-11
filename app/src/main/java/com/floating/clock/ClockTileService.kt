package com.floating.clock

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.util.Log
import androidx.annotation.RequiresApi
import com.floating.clock.ui.theme.getAppStrings

@RequiresApi(Build.VERSION_CODES.N)
class ClockTileService : TileService() {

    companion object {
        private const val TAG = "ClockTileService"

        fun requestTileRefresh(context: Context) {
            runCatching {
                requestListeningState(
                    context.applicationContext,
                    ComponentName(context.applicationContext, ClockTileService::class.java)
                )
            }
        }
    }

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        try {
            val clockManager = MultiClockManager.getInstance(applicationContext)
            val isActive = clockManager.isAnyClockActive()

            if (isActive) {
                clockManager.stopAllClocks()
            } else {
                if (!PermissionHelper.hasOverlayPermission(this)) {
                    openMainActivityForPermission()
                    return
                }
                val masterId = clockManager.getRepository().getMasterClock().id
                clockManager.startClock(masterId)
            }
            refreshTile()
        } catch (e: Exception) {
            Log.e(TAG, "Error handling Quick Settings tile click", e)
        }
    }

    private fun openMainActivityForPermission() {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pendingIntent = PendingIntent.getActivity(
                this,
                201,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pendingIntent)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val clockManager = MultiClockManager.getInstance(applicationContext)
        val repo = clockManager.getRepository()
        val config = repo.getMasterClock()
        val isActive = repo.isMasterActive.value || clockManager.isAnyClockActive()
        val strings = getAppStrings(config.languageCode)

        tile.icon = Icon.createWithResource(this, R.drawable.ic_stat_clock)
        tile.label = strings.tileLabel
        tile.state = when {
            !PermissionHelper.hasOverlayPermission(this) -> Tile.STATE_INACTIVE
            isActive -> Tile.STATE_ACTIVE
            else -> Tile.STATE_INACTIVE
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = when {
                !PermissionHelper.hasOverlayPermission(this) -> strings.unauthorized
                isActive && config.isLocked -> strings.notifActionLock
                isActive -> strings.running
                else -> strings.standby
            }
        }
        tile.updateTile()
    }
}
