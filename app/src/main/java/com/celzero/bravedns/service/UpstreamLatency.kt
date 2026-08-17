/*
Copyright 2026 RethinkDNS and its authors

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

https://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
See the License for the specific language governing permissions and
limitations under the License.
*/

package com.celzero.bravedns.service

import android.util.Log
import com.celzero.bravedns.database.DoHEndpoint
import com.celzero.bravedns.net.doh.Transaction
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

data class UpstreamLatency(
    val latestMs: Long = -1L,
    val totalMs: Long = 0L,
    val sampleCount: Long = 0L
) {
    val averageMs: Long
        get() = if (sampleCount > 0) totalMs / sampleCount else -1L
}

object DnsLatencyRepository {

    // Standard RFC 8484 base64url DNS query payload for 'a.root-servers.net'
    private const val DUMMY_DNS_QUERY_PAYLOAD = "AAABAAABAAAAAAAABGFyb290LXNlcnZlcnMBbmV0AAAAAQAB"

    private val latencyMap = ConcurrentHashMap<String, UpstreamLatency>()

    private val _latencyUpdates = MutableStateFlow<Map<String, UpstreamLatency>>(emptyMap())
    val latencyUpdates: StateFlow<Map<String, UpstreamLatency>> = _latencyUpdates

    /**
     * Executes an RFC 8484 GET probe to a DoH URL and updates the state flow.
     */
    suspend fun measureEndpointLatency(endpoint: DoHEndpoint) = withContext(Dispatchers.IO) {
        val baseUrl = endpoint.dohURL.trim()
        if (baseUrl.isEmpty()) return@withContext

        val probeUrlStr = if (baseUrl.contains("?")) {
            "$baseUrl&dns=$DUMMY_DNS_QUERY_PAYLOAD"
        } else {
            "$baseUrl?dns=$DUMMY_DNS_QUERY_PAYLOAD"
        }

        val startTime = System.currentTimeMillis()
        var status = Transaction.Status.COMPLETE
        var latency = -1L
        var connection: HttpsURLConnection? = null

        try {
            val url = URL(probeUrlStr)
            connection = url.openConnection() as HttpsURLConnection
            connection.connectTimeout = 3000
            connection.readTimeout = 3000
            connection.requestMethod = "GET"
            connection.setRequestProperty("Accept", "application/dns-message")
            connection.doInput = true

            val responseCode = connection.responseCode
            if (responseCode == HttpURLConnection.HTTP_OK) {
                latency = System.currentTimeMillis() - startTime
            } else {
                Log.w("DnsLatencyTest", "Probe failed for ${endpoint.dohName}: HTTP $responseCode")
                status = Transaction.Status.SEND_FAIL
            }
        } catch (e: Exception) {
            Log.e("DnsLatencyTest", "Probe exception for ${endpoint.dohName}: ${e.localizedMessage}")
            status = Transaction.Status.SEND_FAIL
        } finally {
            connection?.disconnect()
        }

        val transaction = Transaction().apply {
            this.serverName = endpoint.dohName
            this.relayName = ""
            this.latency = if (status == Transaction.Status.COMPLETE) latency else -1L
            this.status = status
            this.isCached = false
        }

        processTransaction(transaction, endpoint.dohURL)
    }

    /**
     * Updates the latency records and triggers StateFlow updates.
     */
    fun processTransaction(transaction: Transaction, dohUrl: String = "") {
        if (transaction.isCached || transaction.latency <= 0) return
        if (transaction.status != Transaction.Status.COMPLETE) return

        val primaryKey = buildKey(transaction.serverName, transaction.relayName)
        val newEntry = UpstreamLatency(
            latestMs = transaction.latency,
            totalMs = (latencyMap[primaryKey]?.totalMs ?: 0L) + transaction.latency,
            sampleCount = (latencyMap[primaryKey]?.sampleCount ?: 0L) + 1
        )

        latencyMap[primaryKey] = newEntry
        if (dohUrl.isNotEmpty()) {
            latencyMap[dohUrl] = newEntry
        }

        _latencyUpdates.value = HashMap(latencyMap)
    }

    fun getLatestLatency(serverName: String, relayName: String = ""): Long {
        return latencyMap[buildKey(serverName, relayName)]?.latestMs ?: -1L
    }

    private fun buildKey(serverName: String, relayName: String): String {
        return if (relayName.isEmpty()) serverName else "$serverName::$relayName"
    }

    fun clear() {
        latencyMap.clear()
        _latencyUpdates.value = emptyMap()
    }
}