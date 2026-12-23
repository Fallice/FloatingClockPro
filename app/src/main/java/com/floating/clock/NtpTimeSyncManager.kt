package com.floating.clock

import android.content.Context
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import kotlin.math.abs

enum class NtpSyncStatus {
    IDLE,
    SYNCING,
    SYNCED,
    ERROR
}

data class NtpSyncState(
    val status: NtpSyncStatus = NtpSyncStatus.IDLE,
    val offsetMs: Long = 0L,
    val accuracyMs: Long = 1L,
    val roundTripMs: Long = 0L,
    val serverHost: String = "",
    val lastSyncWallMs: Long = 0L,
    val syncedEpochAtSync: Long = 0L,
    val syncedElapsedAtSync: Long = 0L,
    val hasCachedOffset: Boolean = false,
    val errorMessage: String? = null
)

/**
 * Pure RFC 4330/5905 SNTP millisecond time synchronizer backed by monotonic elapsedRealtime()
 * to avoid device wall-clock jitter.
 */
class NtpTimeSyncManager private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("floating_clock_prefs", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeSyncJob: Job? = null
    private val completionCallbacks = mutableListOf<(Boolean) -> Unit>()

    private val _syncState = MutableStateFlow(loadInitialState())
    val syncState: StateFlow<NtpSyncState> = _syncState.asStateFlow()

    companion object {
        private const val TAG = "NtpTimeSyncManager"
        private const val NTP_PACKET_SIZE = 48
        private const val NTP_PORT = 123
        private const val NTP_MODE_CLIENT = 3
        private const val NTP_VERSION = 3
        private const val ORIGINATE_TIME_OFFSET = 24
        private const val RECEIVE_TIME_OFFSET = 32
        private const val TRANSMIT_TIME_OFFSET = 40
        private const val OFFSET_1900_TO_1970_SEC = ((365L * 70L) + 17L) * 86400L
        private const val AUTO_RESYNC_INTERVAL_MS = 10 * 60 * 1000L // 10 minutes
        private const val TIMEOUT_MS = 2500

        private val DEFAULT_NTP_SERVERS = listOf(
            "ntp.aliyun.com",
            "time.apple.com",
            "time.google.com",
            "time.cloudflare.com",
            "pool.ntp.org"
        )

        @Volatile
        private var INSTANCE: NtpTimeSyncManager? = null

        fun getInstance(context: Context): NtpTimeSyncManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: NtpTimeSyncManager(context.applicationContext).also { INSTANCE = it }
            }
        }

        internal fun readTimeStamp(buffer: ByteArray, offset: Int): Long {
            val seconds = read32(buffer, offset)
            val fraction = read32(buffer, offset + 4)
            if (seconds == 0L && fraction == 0L) return 0L
            return ((seconds - OFFSET_1900_TO_1970_SEC) * 1000L) + ((fraction * 1000L) / 0x100000000L)
        }

        internal fun writeTimeStamp(buffer: ByteArray, offset: Int, timeMs: Long) {
            if (timeMs <= 0L) {
                for (i in 0 until 8) buffer[offset + i] = 0
                return
            }
            val seconds = (timeMs / 1000L) + OFFSET_1900_TO_1970_SEC
            val millis = timeMs % 1000L
            val fraction = (millis * 0x100000000L) / 1000L
            write32(buffer, offset, seconds)
            write32(buffer, offset + 4, fraction)
        }

        private fun read32(buffer: ByteArray, offset: Int): Long {
            val b0 = buffer[offset].toLong() and 0xFFL
            val b1 = buffer[offset + 1].toLong() and 0xFFL
            val b2 = buffer[offset + 2].toLong() and 0xFFL
            val b3 = buffer[offset + 3].toLong() and 0xFFL
            return (b0 shl 24) or (b1 shl 16) or (b2 shl 8) or b3
        }

        private fun write32(buffer: ByteArray, offset: Int, value: Long) {
            buffer[offset] = ((value ushr 24) and 0xFFL).toByte()
            buffer[offset + 1] = ((value ushr 16) and 0xFFL).toByte()
            buffer[offset + 2] = ((value ushr 8) and 0xFFL).toByte()
            buffer[offset + 3] = (value and 0xFFL).toByte()
        }
    }

    private fun loadInitialState(): NtpSyncState {
        val cachedOffset = prefs.getLong("pref_ntp_offset_ms", 0L)
        val cachedAccuracy = prefs.getLong("pref_ntp_accuracy_ms", 1L).coerceAtLeast(1L)
        val cachedServer = prefs.getString("pref_ntp_server", "") ?: ""
        val cachedSyncWall = prefs.getLong("pref_ntp_sync_wall_ms", 0L)
        val hasCached = cachedSyncWall > 0L && cachedServer.isNotBlank()
        return if (hasCached) {
            NtpSyncState(
                status = NtpSyncStatus.IDLE,
                offsetMs = cachedOffset,
                accuracyMs = cachedAccuracy,
                serverHost = cachedServer,
                lastSyncWallMs = cachedSyncWall,
                hasCachedOffset = true
            )
        } else {
            NtpSyncState()
        }
    }

    fun currentTimeMillis(ntpEnabled: Boolean): Long {
        if (!ntpEnabled) return System.currentTimeMillis()
        val state = _syncState.value
        return when {
            state.syncedElapsedAtSync > 0L && state.syncedEpochAtSync > 0L -> {
                state.syncedEpochAtSync + (SystemClock.elapsedRealtime() - state.syncedElapsedAtSync)
            }
            state.hasCachedOffset -> {
                System.currentTimeMillis() + state.offsetMs
            }
            else -> System.currentTimeMillis()
        }
    }

    fun syncIfNeeded(force: Boolean = false, onSyncCompleted: ((Boolean) -> Unit)? = null) {
        if (onSyncCompleted != null) {
            synchronized(completionCallbacks) {
                completionCallbacks.add(onSyncCompleted)
            }
        }
        val current = _syncState.value
        if (current.status == NtpSyncStatus.SYNCING && activeSyncJob?.isActive == true) {
            return
        }
        val now = System.currentTimeMillis()
        val recentlySynced = current.status == NtpSyncStatus.SYNCED &&
            current.syncedElapsedAtSync > 0L &&
            (now - current.lastSyncWallMs) in 0L..AUTO_RESYNC_INTERVAL_MS
        if (!force && recentlySynced) {
            dispatchCompletionCallbacks(true)
            return
        }

        activeSyncJob = scope.launch {
            performSync(minSyncingDisplayMs = if (force) 1100L else 0L)
        }
    }

    private fun dispatchCompletionCallbacks(success: Boolean) {
        val pending = synchronized(completionCallbacks) {
            if (completionCallbacks.isEmpty()) {
                emptyList()
            } else {
                completionCallbacks.toList().also { completionCallbacks.clear() }
            }
        }
        pending.forEach { callback ->
            runCatching { callback(success) }
        }
    }

    private data class NtpSample(
        val host: String,
        val offsetMs: Long,
        val rttMs: Long,
        val serverEpochAtResponse: Long,
        val elapsedAtResponse: Long
    )

    private suspend fun performSync(minSyncingDisplayMs: Long = 0L) {
        val syncStartedElapsed = SystemClock.elapsedRealtime()
        val previous = _syncState.value
        _syncState.value = previous.copy(status = NtpSyncStatus.SYNCING, errorMessage = null)
        com.floating.clock.widget.ChronosWidgetUpdater.refreshAllWidgets(appContext)

        var bestOverall: NtpSample? = null
        var lastError: String? = null

        for (host in DEFAULT_NTP_SERVERS) {
            try {
                // Take 3 quick samples against the first reachable host and keep the lowest-RTT one
                var bestForHost: NtpSample? = null
                repeat(3) {
                    val sample = querySingleNtpServer(host)
                    if (bestForHost == null || sample.rttMs < bestForHost!!.rttMs) {
                        bestForHost = sample
                    }
                }
                if (bestForHost != null) {
                    bestOverall = bestForHost
                    break
                }
            } catch (e: Exception) {
                lastError = e.localizedMessage ?: e.javaClass.simpleName
                Log.w(TAG, "SNTP query failed for $host: $lastError")
            }
        }

        if (minSyncingDisplayMs > 0L) {
            val remaining = minSyncingDisplayMs - (SystemClock.elapsedRealtime() - syncStartedElapsed)
            if (remaining > 0L) {
                delay(remaining)
            }
        }

        val winner = bestOverall
        if (winner != null) {
            val accuracy = (winner.rttMs / 2L).coerceAtLeast(1L)
            val nowWall = System.currentTimeMillis()
            prefs.edit()
                .putLong("pref_ntp_offset_ms", winner.offsetMs)
                .putLong("pref_ntp_accuracy_ms", accuracy)
                .putString("pref_ntp_server", winner.host)
                .putLong("pref_ntp_sync_wall_ms", nowWall)
                .apply()

            _syncState.value = NtpSyncState(
                status = NtpSyncStatus.SYNCED,
                offsetMs = winner.offsetMs,
                accuracyMs = accuracy,
                roundTripMs = winner.rttMs,
                serverHost = winner.host,
                lastSyncWallMs = nowWall,
                syncedEpochAtSync = winner.serverEpochAtResponse,
                syncedElapsedAtSync = winner.elapsedAtResponse,
                hasCachedOffset = true,
                errorMessage = null
            )
            dispatchCompletionCallbacks(true)
            com.floating.clock.widget.ChronosWidgetUpdater.refreshAllWidgets(appContext)
            Log.d(
                TAG,
                "NTP synced via ${winner.host}: offset=${winner.offsetMs}ms, rtt=${winner.rttMs}ms, acc=±${accuracy}ms"
            )
        } else {
            _syncState.value = previous.copy(
                status = NtpSyncStatus.ERROR,
                errorMessage = lastError ?: "Network unreachable"
            )
            dispatchCompletionCallbacks(false)
            com.floating.clock.widget.ChronosWidgetUpdater.refreshAllWidgets(appContext)
        }
    }

    private fun querySingleNtpServer(host: String): NtpSample {
        var socket: DatagramSocket? = null
        try {
            socket = DatagramSocket().apply { soTimeout = TIMEOUT_MS }
            val address = InetAddress.getByName(host)
            val buffer = ByteArray(NTP_PACKET_SIZE)
            buffer[0] = ((NTP_VERSION shl 3) or NTP_MODE_CLIENT).toByte()

            val requestTime = System.currentTimeMillis()
            val requestTicks = SystemClock.elapsedRealtime()
            writeTimeStamp(buffer, TRANSMIT_TIME_OFFSET, requestTime)

            val requestPacket = DatagramPacket(buffer, buffer.size, address, NTP_PORT)
            socket.send(requestPacket)

            val responsePacket = DatagramPacket(buffer, buffer.size)
            socket.receive(responsePacket)
            val responseTicks = SystemClock.elapsedRealtime()

            val stratum = buffer[1].toInt() and 0xFF
            if (stratum == 0) {
                throw IllegalStateException("Kiss-o'-Death stratum 0 from $host")
            }

            val originateTime = readTimeStamp(buffer, ORIGINATE_TIME_OFFSET)
            val receiveTime = readTimeStamp(buffer, RECEIVE_TIME_OFFSET)
            val transmitTime = readTimeStamp(buffer, TRANSMIT_TIME_OFFSET)
            if (receiveTime <= 0L || transmitTime <= 0L) {
                throw IllegalStateException("Invalid NTP timestamp from $host")
            }

            val t1 = if (originateTime > 0L) originateTime else requestTime
            val elapsedMs = (responseTicks - requestTicks).coerceAtLeast(0L)
            val t4 = requestTime + elapsedMs
            val serverProcessing = (transmitTime - receiveTime).coerceAtLeast(0L)
            val rtt = (elapsedMs - serverProcessing).coerceAtLeast(1L)
            val offset = ((receiveTime - t1) + (transmitTime - t4)) / 2L

            return NtpSample(
                host = host,
                offsetMs = offset,
                rttMs = rtt,
                serverEpochAtResponse = t4 + offset,
                elapsedAtResponse = responseTicks
            )
        } finally {
            socket?.close()
        }
    }

    fun formatSignedOffset(offsetMs: Long = _syncState.value.offsetMs): String {
        val sign = if (offsetMs >= 0) "+" else "-"
        return "$sign${abs(offsetMs)}ms"
    }
}
