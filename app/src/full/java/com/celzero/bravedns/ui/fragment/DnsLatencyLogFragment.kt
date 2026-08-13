package com.celzero.bravedns.ui.fragment

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import org.koin.androidx.viewmodel.ext.android.viewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.celzero.bravedns.R
import com.celzero.bravedns.ui.adapter.DnsLatencyAdapter
import com.celzero.bravedns.ui.adapter.DnsLatencyUiModel
import com.celzero.bravedns.viewmodel.DoHServerViewModel
import kotlinx.coroutines.launch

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

        // Bind views manually
        rvDnsLatency = view.findViewById(R.id.rv_dns_latency)
        tvEmptyState = view.findViewById(R.id.tv_empty_state)

        setupRecyclerView()
        observeLatencyData()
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

    companion object {
        private const val SEARCH_PARAM = "SEARCH_PARAM"

        fun newInstance(searchParam: String = ""): DnsLatencyLogFragment {
            val fragment = DnsLatencyLogFragment()
            val args = Bundle()
            args.putString(SEARCH_PARAM, searchParam)
            fragment.arguments = args
            return fragment
        }
    }
}