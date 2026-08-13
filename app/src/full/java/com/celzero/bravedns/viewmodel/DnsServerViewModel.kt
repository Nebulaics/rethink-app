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
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

class DoHServerViewModel(
    private val doHEndpointRepository: DoHEndpointRepository
) : ViewModel() {

    // Combine database endpoint updates with live latency updates
    val sortedEndpoints: StateFlow<List<DoHEndpoint>> = combine(
        doHEndpointRepository.getDoHEndpointsLiveData().asFlow(),
        DnsLatencyRepository.latencyUpdates
    ) { endpoints: List<DoHEndpoint>, _ ->
        endpoints.map { endpoint ->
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
        }.sortedWith(
            compareBy<DoHEndpoint>(
                { endpoint -> endpoint.latency <= 0 }, // Move -1 or unmeasured to bottom
                { endpoint -> endpoint.latency }      // Sort by lowest latency
            )
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )
}