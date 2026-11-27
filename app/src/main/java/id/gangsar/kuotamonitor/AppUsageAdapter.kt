package id.gangsar.kuotamonitor

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class AppUsageAdapter : RecyclerView.Adapter<AppUsageAdapter.ViewHolder>() {

    private var items: List<AppUsageItem> = emptyList()
    private var maxBytes: Long = 1L

    fun submitList(newItems: List<AppUsageItem>) {
        items = newItems
        maxBytes = (newItems.maxOfOrNull { it.totalBytes } ?: 1L).coerceAtLeast(1L)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_app_usage, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(items[position], maxBytes)
    }

    override fun getItemCount(): Int = items.size

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val iconView: ImageView = view.findViewById(R.id.item_icon)
        private val nameView: TextView = view.findViewById(R.id.item_name)
        private val totalView: TextView = view.findViewById(R.id.item_total)
        private val detailView: TextView = view.findViewById(R.id.item_detail)
        private val progressBar: ProgressBar = view.findViewById(R.id.item_progress)

        fun bind(item: AppUsageItem, maxBytes: Long) {
            nameView.text = item.appName
            totalView.text = DataUsageHelper.formatBytes(item.totalBytes)
            detailView.text = "Seluler: ${DataUsageHelper.formatBytes(item.mobileBytes)}  ·  Wi-Fi: ${DataUsageHelper.formatBytes(item.wifiBytes)}"

            if (item.icon != null) {
                iconView.setImageDrawable(item.icon)
            } else {
                iconView.setImageResource(R.drawable.ic_app_logo)
            }

            val totalPct = ((item.totalBytes * 100L) / maxBytes).toInt().coerceIn(4, 100)
            val mobilePct = ((item.mobileBytes * 100L) / maxBytes).toInt().coerceIn(0, totalPct)
            progressBar.progress = mobilePct
            progressBar.secondaryProgress = totalPct
        }
    }
}
