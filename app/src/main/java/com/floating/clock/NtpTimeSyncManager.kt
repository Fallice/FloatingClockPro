package com.floating.clock

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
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
    val syncedElapsedNanosAtSync: Long = 0L,
    val hasCachedOffset: Boolean = false,
    val errorMessage: String? = null
)

/**
 * Pure RFC 4330/5905 SNTP millisecond time synchronizer backed by monotonic
 * elapsedRealtimeNanos() and concurrent multi-server racing for minimal latency.
 */
class NtpTimeSyncManager private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("floating_clock_prefs", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeSyncJob: Job? = null
    private val completionCallbacks = mutableListOf<(Boolean) -> Unit>()
    private var lastNetworkResyncElapsedMs: Long = 0L

    private val _syncState = MutableStateFlow(loadInitialState())
    val syncState: StateFlow<NtpSyncState> = _syncState.asStateFlow()

    init {
        registerNetworkCallback()
    }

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
        private const val NETWORK_CHANGE_DEBOUNCE_MS = 30 * 1000L // 30 seconds
        private const val SOCKET_TIMEOUT_MS = 1200
        private const val RACE_GRACE_AFTER_FIRST_MS = 180L
        private const val OVERALL_RACE_TIMEOUT_MS = 1600L
        private const val PROBES_PER_HOST = 3
        private const val PROBE_SPACING_MS = 15L
        private const val PREF_FASTEST_HOST = "pref_ntp_fastest_host"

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

        internal fun selectLowestRttSampleIndex(rttNanosList: List<Long>): Int {
            if (rttNanosList.isEmpty()) return -1
            var bestIdx = 0
            var bestRtt = rttNanosList[0]
            for (i in 1 until rttNanosList.size) {
                if (rttNanosList[i] < bestRtt) {
                    bestRtt = rttNanosList[i]
                    bestIdx = i
                }
            }
            return bestIdx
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

    private fun registerNetworkCallback() {
        runCatching {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(request, object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    val nowElapsed = SystemClock.elapsedRealtime()
                    if (nowElapsed - lastNetworkResyncElapsedMs >= NETWORK_CHANGE_DEBOUNCE_MS) {
                        lastNetworkResyncElapsedMs = nowElapsed
                        if (prefs.getBoolean("pref_ntp_sync_enabled", true)) {
                            syncIfNeeded(force = true)
                        }
                    }
                }
            })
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
            state.syncedElapsedNanosAtSync > 0L && state.syncedEpochAtSync > 0L -> {
                val deltaMs = (SystemClock.elapsedRealtimeNanos() - state.syncedElapsedNanosAtSync + 500_000L) / 1_000_000L
                state.syncedEpochAtSync + deltaMs
            }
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
            performSync()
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
        val rttNanos: Long,
        val rttMs: Long,
        val serverEpochAtResponse: Long,
        val elapsedAtResponseMs: Long,
        val elapsedAtResponseNanos: Long
    )

    private fun orderedCandidateServers(): List<String> {
        val preferred = prefs.getString(PREF_FASTEST_HOST, null)?.takeIf { it.isNotBlank() }
        return if (preferred != null && preferred in DEFAULT_NTP_SERVERS) {
            listOf(preferred) + DEFAULT_NTP_SERVERS.filterNot { it == preferred }
        } else {
            DEFAULT_NTP_SERVERS
        }
    }

    private suspend fun performSync() {
        val previous = _syncState.value
        _syncState.value = previous.copy(status = NtpSyncStatus.SYNCING, errorMessage = null)
        com.floating.clock.widget.ChronosWidgetUpdater.refreshAllWidgets(appContext)

        var bestOverall: NtpSample? = null
        var lastError: String? = null
        val candidates = orderedCandidateServers()

        coroutineScope {
            val firstSuccess = CompletableDeferred<Unit>()
            val lock = Any()
            val jobs = candidates.map { host ->
                async {
                    try {
                        val sample = queryHostBurst(host)
                        if (sample != null) {
                            synchronized(lock) {
                                if (bestOverall == null || sample.rttNanos < bestOverall!!.rttNanos) {
                                    bestOverall = sample
                                }
                            }
                            firstSuccess.complete(Unit)
                        }
                    } catch (e: Exception) {
                        val msg = e.localizedMessage ?: e.javaClass.simpleName
                        synchronized(lock) {
                            lastError = msg
                        }
                        Log.w(TAG, "SNTP query failed for $host: $msg")
                    }
                }
            }

            // Wait for the first host to succeed (up to OVERALL_RACE_TIMEOUT_MS),
            // then give concurrent peers a short grace window to beat its RTT.
            val gotFirst = withTimeoutOrNull(OVERALL_RACE_TIMEOUT_MS) {
                firstSuccess.await()
                true
            } ?: false

            if (gotFirst) {
                delay(RACE_GRACE_AFTER_FIRST_MS)
            }
            jobs.forEach { it.cancel() }
        }

        val winner = bestOverall
        if (winner != null) {
            val accuracy = (winner.rttMs / 2L).coerceAtLeast(1L)
            val nowWall = System.currentTimeMillis()
            prefs.edit()
                .putLong("pref_ntp_offset_ms", winner.offsetMs)
                .putLong("pref_ntp_accuracy_ms", accuracy)
                .putString("pref_ntp_server", winner.host)
                .putString(PREF_FASTEST_HOST, winner.host)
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
                syncedElapsedAtSync = winner.elapsedAtResponseMs,
                syncedElapsedNanosAtSync = winner.elapsedAtResponseNanos,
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

    /**
     * Resolves DNS once and reuses one DatagramSocket for a quick multi-packet burst,
     * returning the lowest-RTT sample to reject first-packet network wakeup jitter.
     */
    private suspend fun queryHostBurst(host: String): NtpSample? {
        val address = InetAddress.getByName(host)
        var socket: DatagramSocket? = null
        val samples = mutableListOf<NtpSample>()
        try {
            socket = DatagramSocket().apply { soTimeout = SOCKET_TIMEOUT_MS }
            val requestBuffer = ByteArray(NTP_PACKET_SIZE)
            val responseBuffer = ByteArray(NTP_PACKET_SIZE)

            repeat(PROBES_PER_HOST) { attempt ->
                if (attempt > 0) {
                    delay(PROBE_SPACING_MS)
                }
                requestBuffer.fill(0)
                requestBuffer[0] = ((NTP_VERSION shl 3) or NTP_MODE_CLIENT).toByte()

                val requestTime = System.currentTimeMillis()
                val requestNanos = SystemClock.elapsedRealtimeNanos()
                writeTimeStamp(requestBuffer, TRANSMIT_TIME_OFFSET, requestTime)

                val requestPacket = DatagramPacket(requestBuffer, requestBuffer.size, address, NTP_PORT)
                socket.send(requestPacket)

                val responsePacket = DatagramPacket(responseBuffer, responseBuffer.size)
                socket.receive(responsePacket)
                val responseNanos = SystemClock.elapsedRealtimeNanos()
                val responseMs = SystemClock.elapsedRealtime()

                val stratum = responseBuffer[1].toInt() and 0xFF
                if (stratum == 0) {
                    throw IllegalStateException("Kiss-o'-Death stratum 0 from $host")
                }

                val originateTime = readTimeStamp(responseBuffer, ORIGINATE_TIME_OFFSET)
                val receiveTime = readTimeStamp(responseBuffer, RECEIVE_TIME_OFFSET)
                val transmitTime = readTimeStamp(responseBuffer, TRANSMIT_TIME_OFFSET)
                if (receiveTime <= 0L || transmitTime <= 0L) {
                    throw IllegalStateException("Invalid NTP timestamp from $host")
                }

                val t1 = if (originateTime > 0L) originateTime else requestTime
                val elapsedNanos = (responseNanos - requestNanos).coerceAtLeast(0L)
                val elapsedMs = (elapsedNanos + 500_000L) / 1_000_000L
                val t4 = requestTime + elapsedMs
                val serverProcessingMs = (transmitTime - receiveTime).coerceAtLeast(0L)
                val rttNanos = (elapsedNanos - serverProcessingMs * 1_000_000L).coerceAtLeast(1_000_000L)
                val rttMs = ((rttNanos + 500_000L) / 1_000_000L).coerceAtLeast(1L)
                val offset = ((receiveTime - t1) + (transmitTime - t4)) / 2L

                samples.add(
                    NtpSample(
                        host = host,
                        offsetMs = offset,
                        rttNanos = rttNanos,
                        rttMs = rttMs,
                        serverEpochAtResponse = t4 + offset,
                        elapsedAtResponseMs = responseMs,
                        elapsedAtResponseNanos = responseNanos
                    )
                )
            }
        } finally {
            socket?.close()
        }

        val bestIdx = selectLowestRttSampleIndex(samples.map { it.rttNanos })
        return if (bestIdx >= 0) samples[bestIdx] else null
    }

    fun formatSignedOffset(offsetMs: Long = _syncState.value.offsetMs): String {
        val sign = if (offsetMs >= 0) "+" else "-"
        return "$sign${abs(offsetMs)}ms"
    }
}
