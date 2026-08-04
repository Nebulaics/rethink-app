package com.celzero.bravedns.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.celzero.bravedns.database.DoHEndpoint
import com.celzero.bravedns.service.DnsLatencyRepository
import com.celzero.bravedns.service.UpstreamLatency
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class DoHServerViewModel(
    private val configuredEndpoints: List<DoHEndpoint>
) : ViewModel() {

    val sortedEndpoints: StateFlow<List<DoHEndpoint>> = DnsLatencyRepository.latencyUpdates
        .map { _: Map<String, UpstreamLatency> ->
            configuredEndpoints
                .map { endpoint: DoHEndpoint ->
                    val trackedLatency = DnsLatencyRepository.getLatestLatency(endpoint.dohName)
                    val latencyMs = if (trackedLatency > 0) trackedLatency.toInt() else -1

                    DoHEndpoint(
                        id = endpoint.id,
                        dohName = endpoint.dohName,
                        dohURL = endpoint.dohURL,
                        dohExplanation = endpoint.dohExplanation,
                        isSelected = endpoint.isSelected,
                        isCustom = endpoint.isCustom,
                        isSecure = endpoint.isSecure,
                        modifiedDataTime = endpoint.modifiedDataTime,
                        latency = latencyMs
                    )
                }
                .sortedWith(
                    compareBy<DoHEndpoint>(
                        { endpoint -> endpoint.latency <= 0 }, // Unmeasured (-1) to bottom
                        { endpoint -> endpoint.latency }      // Lowest to highest ms
                    )
                )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )
}