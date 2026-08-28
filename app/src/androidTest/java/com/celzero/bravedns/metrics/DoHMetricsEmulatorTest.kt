package com.celzero.bravedns.metrics

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.celzero.bravedns.database.DoHEndpoint
import com.celzero.bravedns.service.VpnController
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import com.celzero.firestack.backend.DNSMeasurement

@RunWith(AndroidJUnit4::class)
class DoHMetricsEmulatorTest {

    @Test
    fun testRealDoHMetrics() = runBlocking {
        val endpoint = DoHEndpoint(
            id = 1,
            dohName = "Rethink Sky",
            dohURL = "https://sky.rethinkdns.com/rs",
            dohExplanation = "Test endpoint",
            isSelected = true,
            isCustom = false,
            isSecure = true,
            modifiedDataTime = System.currentTimeMillis(),
            latency = 0
        )

        if (!VpnController.hasTunnel()) {
            println("VPN is not running. You must start the VPN in the app first.")
            return@runBlocking
        }

        val measurement = VpnController.measureDoHEndpoint(endpoint.dohURL)

        if (measurement != null) {
            android.util.Log.i("DoHMetrics", "=== Real-Time Metrics ===")
            android.util.Log.i("DoHMetrics", "Median Latency (P50): ${measurement.getP50()}ms")
            android.util.Log.i("DoHMetrics", "Max Latency: ${measurement.getMax()}ms")
            android.util.Log.i("DoHMetrics", "Success Rate: ${measurement.getSuccess()}%")
        } else {
            println("Measurement failed to execute.")
        }
    }
}