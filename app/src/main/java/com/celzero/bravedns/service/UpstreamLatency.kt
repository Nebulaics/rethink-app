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

        // Minimal 12-byte raw DNS query payload (Header only: ID=0x1234, Flags=Standard Query, QDCOUNT=1)
        // Querying root server 'a.root-servers.net' A record
        val rawDnsQuery = byteArrayOf(
            0x12.toByte(), 0x34.toByte(), // Transaction ID
            0x01.toByte(), 0x00.toByte(), // Standard Query
            0x00.toByte(), 0x01.toByte(), // Questions: 1
            0x00.toByte(), 0x00.toByte(), // Answer RRs: 0
            0x00.toByte(), 0x00.toByte(), // Authority RRs: 0
            0x00.toByte(), 0x00.toByte(), // Additional RRs: 0
            // QNAME: a.root-servers.net
            0x01.toByte(), 'a'.code.toByte(),
            0x0C.toByte(), 'r'.code.toByte(), 'o'.code.toByte(), 'o'.code.toByte(), 't'.code.toByte(),
            '-'.code.toByte(), 's'.code.toByte(), 'e'.code.toByte(), 'r'.code.toByte(), 'v'.code.toByte(),
            'e'.code.toByte(), 'r'.code.toByte(), 's'.code.toByte(),
            0x03.toByte(), 'n'.code.toByte(), 'e'.code.toByte(), 't'.code.toByte(),
            0x00.toByte(),                // End of string
            0x00.toByte(), 0x01.toByte(), // Type A
            0x00.toByte(), 0x01.toByte()  // Class IN
        )

        val startTime = System.currentTimeMillis()
        var status = Transaction.Status.COMPLETE
        var latency = -1L
        var connection: HttpsURLConnection? = null

        try {
            val url = URL(baseUrl)
            connection = (url.openConnection() as HttpsURLConnection).apply {
                connectTimeout = 3000
                readTimeout = 3000
                requestMethod = "POST"
                doOutput = true
                doInput = true
                setRequestProperty("Content-Type", "application/dns-message")
                setRequestProperty("Accept", "application/dns-message")
                setRequestProperty("User-Agent", "RethinkDNS/1.0 (Android)")
            }

            connection.outputStream.use { os ->
                os.write(rawDnsQuery)
                os.flush()
            }

            val responseCode = connection.responseCode
            if (responseCode == HttpURLConnection.HTTP_OK) {
                latency = System.currentTimeMillis() - startTime
                Log.d("DnsLatencyTest", "Probe SUCCESS for ${endpoint.dohName}: ${latency}ms")
            } else {
                Log.w("DnsLatencyTest", "Probe HTTP $responseCode for ${endpoint.dohName}")
                status = Transaction.Status.SEND_FAIL
            }
        } catch (e: Exception) {
            Log.e("DnsLatencyTest", "Probe EXCEPTION for ${endpoint.dohName}: ${e.localizedMessage}")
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