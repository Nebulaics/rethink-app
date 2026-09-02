package com.celzero.bravedns.ui.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.celzero.bravedns.R

data class DnsLatencyUiModel(
    val id: String,
    val name: String,
    val url: String,
    val latencyMs: Long
)

class DnsLatencyAdapter : ListAdapter<DnsLatencyUiModel, DnsLatencyAdapter.LatencyViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): LatencyViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(
            R.layout.item_dns_latency, parent, false
        )
        return LatencyViewHolder(view)
    }

    override fun onBindViewHolder(holder: LatencyViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class LatencyViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvServerName: TextView = itemView.findViewById(R.id.tv_server_name)
        private val tvServerDetails: TextView = itemView.findViewById(R.id.tv_server_details)
        private val tvLatency: TextView = itemView.findViewById(R.id.tv_latency)

        fun bind(item: DnsLatencyUiModel) {
            tvServerName.text = item.name
            tvServerDetails.text = item.url

            if (item.latencyMs > 0) {
                tvLatency.text = "${item.latencyMs} ms"
                tvLatency.isVisible = true
            } else {
                tvLatency.text = "Unreachable"
                tvLatency.isVisible = true
            }
        }
    }

    private object DiffCallback : DiffUtil.ItemCallback<DnsLatencyUiModel>() {
        override fun areItemsTheSame(oldItem: DnsLatencyUiModel, newItem: DnsLatencyUiModel): Boolean {
            return oldItem.id == newItem.id
        }

        override fun areContentsTheSame(oldItem: DnsLatencyUiModel, newItem: DnsLatencyUiModel): Boolean {
            return oldItem == newItem
        }
    }

    class DnsLatencyDiffCallback : DiffUtil.ItemCallback<DnsLatencyUiModel>() {
        override fun areItemsTheSame(oldItem: DnsLatencyUiModel, newItem: DnsLatencyUiModel): Boolean {
            return oldItem.id == newItem.id
        }

        override fun areContentsTheSame(oldItem: DnsLatencyUiModel, newItem: DnsLatencyUiModel): Boolean {
            return oldItem == newItem // Data class comparison checks name, url, AND latencyMs
        }
    }
}