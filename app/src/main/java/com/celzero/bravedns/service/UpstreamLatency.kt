package com.celzero.bravedns.service

import android.util.Log
import com.celzero.bravedns.database.DoHEndpoint
import com.celzero.firestack.backend.Backend
import com.celzero.firestack.backend.Client
import com.celzero.firestack.backend.DNSResolver
import com.celzero.firestack.backend.DNSTransport
import com.celzero.firestack.backend.GoMetrics
import com.celzero.firestack.backend.NetStat
import com.celzero.firestack.backend.Proxies
import com.celzero.firestack.backend.Proxy
import com.celzero.firestack.backend.RDNS
import com.celzero.firestack.backend.RouterStats
import com.celzero.firestack.backend.RpnEntitlement
import com.celzero.firestack.backend.RpnOps
import com.celzero.firestack.backend.RpnProxy
import com.celzero.firestack.backend.RpnServer
import com.celzero.firestack.backend.RpnServers
import com.celzero.firestack.intra.Controller
import com.celzero.firestack.intra.DefaultDNS
import com.celzero.firestack.intra.Intra
import com.celzero.firestack.intra.Tunnel
import com.celzero.firestack.settings.Settings
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class MeasurementResult(
    val latencyP50: Long = -1L,
    val latencyP95: Long = -1L,
    val minLatency: Long = -1L,
    val maxLatency: Long = -1L,
    val jitter: Long = -1L,
    val successRate: Int = 0,
    val errors: String = ""
)

object DnsLatencyRepository {

    private const val TAG = "DnsLatencyRepository"

    suspend fun measureDoHEndpoint(endpoint: DoHEndpoint): MeasurementResult? = withContext(Dispatchers.IO) {
        if (!VpnController.hasTunnel()) {
            Log.w(TAG, "Cannot run latency probe: VPN tunnel is not active")
            return@withContext null
        }

        try {
            val probeId = "probe_${endpoint.id}"

            // 1. Retrieve the active native tunnel reference
            val activeTunnel = VpnController.getProtocol()

            // 2. Register/replace the DoH transport in the Go engine state
            Intra.addDoHTransport(activeTunnel, probeId, endpoint.dohURL, "")

            // 3. Query VpnController to retrieve the registered DNSTransport interface
            val transport: DNSTransport = VpnController.getPlusTransportById(probeId)
                ?: run {
                    Log.e(TAG, "Failed to retrieve registered DNSTransport for ID: $probeId")
                    return@withContext null
                }

            val mid = UUID.randomUUID().toString().replace("-", "").take(16)

            // 4. Run Measure(mid string, n int32, seconds int32)
            // Note: 3 queries (n), 10 seconds timeout
            val measurement: DNSMeasurement? = transport.measure(mid, 3, 10)
            if (measurement == null) {
                Log.w(TAG, "Measurement returned null for endpoint ${endpoint.dohName}")
                return@withContext null
            }

            // 5. Map fields directly from the Go struct properties
            return@withContext MeasurementResult(
                latencyP50 = measurement.p50,
                latencyP95 = measurement.p95,
                minLatency = measurement.min,
                maxLatency = measurement.max,
                jitter = measurement.jitter,
                successRate = measurement.success,
                errors = measurement.errors.orEmpty()
            )
        } catch (e: Exception) {
            Log.e(TAG, "Probe execution failed for ${endpoint.dohName}: ${e.localizedMessage}")
            return@withContext null
        }
    }
}