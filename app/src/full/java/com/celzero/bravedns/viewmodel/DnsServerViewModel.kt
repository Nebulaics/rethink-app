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

package com.celzero.bravedns.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.asFlow
import androidx.lifecycle.viewModelScope
import com.celzero.bravedns.database.DoHEndpoint
import com.celzero.bravedns.database.DoHEndpointRepository
import com.celzero.bravedns.service.DnsLatencyRepository
import com.celzero.bravedns.service.UpstreamLatency
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class DoHServerViewModel(
    private val doHEndpointRepository: DoHEndpointRepository,
    private val dnsLatencyRepository: DnsLatencyRepository
) : ViewModel() {

    val dohEndpoints: StateFlow<List<DoHEndpoint>> = doHEndpointRepository.getDoHEndpointsFlow()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    fun triggerCalibration(endpoint: DoHEndpoint) {
        viewModelScope.launch(Dispatchers.IO) {
            // 1. Run native Firestack measurement via DnsLatencyRepository
            val measurement = dnsLatencyRepository.measureDoHEndpoint(endpoint)

            // 2. Persist p50, p95, jitter, and success rate back to Room DB
            measurement?.let {
                doHEndpointRepository.updateLatencyMetrics(
                    id = endpoint.id,
                    p50 = it.latencyP50,
                    p95 = it.latencyP95,
                    jitter = it.jitter,
                    successRate = it.successRate
                )
            }
        }
    }

    val sortedEndpoints: StateFlow<List<DoHEndpoint>> = combine(
        doHEndpointRepository.getDoHEndpointsLiveData().asFlow(),
        DnsLatencyRepository.latencyUpdates
    ) { endpoints: List<DoHEndpoint>, latencyMap: Map<String, UpstreamLatency> ->
        endpoints.map { endpoint ->
            val latencyObj = latencyMap[endpoint.dohName] ?: latencyMap[endpoint.dohURL]
            val latencyMs = latencyObj?.latestMs?.takeIf { it > 0 }?.toInt() ?: -1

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
        }.sortedWith(
            compareBy<DoHEndpoint>(
                { endpoint -> endpoint.latency <= 0 },
                { endpoint -> endpoint.latency }
            )
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    suspend fun getAllEndpointsDirect(): List<DoHEndpoint> {
        return doHEndpointRepository.getAllDoHEndpoints()
    }
}