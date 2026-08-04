package com.celzero.bravedns.service

import android.util.Log
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import com.celzero.bravedns.net.doh.Transaction

data class UpstreamLatency(
    val latestMs: Long = -1L,
    val totalMs: Long = 0L,
    val sampleCount: Long = 0L
) {
    val averageMs: Long
        get() = if (sampleCount > 0) totalMs / sampleCount else -1L
}

object DnsLatencyRepository {

    private val latencyMap = ConcurrentHashMap<String, UpstreamLatency>()

    private val _latencyUpdates = MutableStateFlow<Map<String, UpstreamLatency>>(emptyMap())
    val latencyUpdates: StateFlow<Map<String, UpstreamLatency>> = _latencyUpdates

    /**
     * Call this whenever RethinkDNS receives a finished Transaction.
     */
    fun processTransaction(transaction: Transaction) {

        android.util.Log.d(
            "DnsLatencyTest",
            "Received -> Server: '${transaction.serverName}', Latency: ${transaction.latency}ms, Status: ${transaction.status}, Cached: ${transaction.isCached}"
        )
        if (transaction.isCached || transaction.latency <= 0) return
        if (transaction.status != Transaction.Status.COMPLETE) return

        val key = buildKey(transaction.serverName, transaction.relayName)

        val updatedLatency = latencyMap.compute(key) { _, current ->
            val existing = current ?: UpstreamLatency()
            UpstreamLatency(
                latestMs = transaction.latency,
                totalMs = existing.totalMs + transaction.latency,
                sampleCount = existing.sampleCount + 1
            )
        }

        Log.d("DnsLatencyTest", "Updated latency for $key: ${updatedLatency?.latestMs}ms (Avg: ${updatedLatency?.averageMs}ms over ${updatedLatency?.sampleCount} samples)")

        _latencyUpdates.value = HashMap(latencyMap)
    }

    fun getLatestLatency(serverName: String, relayName: String = ""): Long {
        return latencyMap[buildKey(serverName, relayName)]?.latestMs ?: -1L
    }

    fun getAverageLatency(serverName: String, relayName: String = ""): Long {
        return latencyMap[buildKey(serverName, relayName)]?.averageMs ?: -1L
    }

    private fun buildKey(serverName: String, relayName: String): String {
        return if (relayName.isEmpty()) serverName else "$serverName::$relayName"
    }

    fun clear() {
        latencyMap.clear()
        _latencyUpdates.value = emptyMap()
    }
}