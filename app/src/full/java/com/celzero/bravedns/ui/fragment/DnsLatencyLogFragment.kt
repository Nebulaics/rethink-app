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

package com.celzero.bravedns.ui.fragment

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.celzero.bravedns.R
import com.celzero.bravedns.service.DnsLatencyRepository
import com.celzero.bravedns.ui.adapter.DnsLatencyAdapter
import com.celzero.bravedns.ui.adapter.DnsLatencyUiModel
import com.celzero.bravedns.util.Constants
import com.celzero.bravedns.viewmodel.DoHServerViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import org.koin.androidx.viewmodel.ext.android.viewModel

class DnsLatencyLogFragment : Fragment() {

    private val dohServerViewModel: DoHServerViewModel by viewModel()
    private lateinit var adapter: DnsLatencyAdapter

    private lateinit var rvDnsLatency: RecyclerView
    private lateinit var tvEmptyState: TextView

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_dns_latency_logs, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        rvDnsLatency = view.findViewById(R.id.rv_dns_latency)
        tvEmptyState = view.findViewById(R.id.tv_empty_state)

        setupRecyclerView()
        observeLatencyData()
        triggerLatencyProbes()
    }

    private fun setupRecyclerView() {
        adapter = DnsLatencyAdapter()
        rvDnsLatency.layoutManager = LinearLayoutManager(requireContext())
        rvDnsLatency.adapter = adapter
    }

    private fun observeLatencyData() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                dohServerViewModel.sortedEndpoints.collect { endpoints ->
                    val uiList = endpoints.map { endpoint ->
                        DnsLatencyUiModel(
                            id = endpoint.id.toString(),
                            name = endpoint.dohName,
                            url = endpoint.dohURL,
                            latencyMs = endpoint.latency.toLong()
                        )
                    }

                    tvEmptyState.isVisible = uiList.isEmpty()
                    rvDnsLatency.isVisible = uiList.isNotEmpty()
                    adapter.submitList(uiList)
                }
            }
        }
    }

    private fun triggerLatencyProbes() {
        viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (isActive) {
                    val endpoints = dohServerViewModel.getAllEndpointsDirect()
                    endpoints.forEach { endpoint ->
                        DnsLatencyRepository.measureEndpointLatency(endpoint)
                    }

                    delay(5000)
                }
            }
        }
    }

    companion object {
        fun newInstance(param: String): DnsLatencyLogFragment {
            val args = Bundle()
            args.putString(Constants.SEARCH_QUERY, param)
            val fragment = DnsLatencyLogFragment()
            fragment.arguments = args
            return fragment
        }
    }
}