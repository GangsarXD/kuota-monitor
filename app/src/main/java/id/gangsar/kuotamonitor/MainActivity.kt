package id.gangsar.kuotamonitor

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private val executor = Executors.newSingleThreadExecutor()
    private lateinit var adapter: AppUsageAdapter
    private var selectedPeriod = PERIOD_TODAY
    private var selectedFilter = FILTER_ALL
    private var cachedApps: List<AppUsageItem> = emptyList()

    private lateinit var permissionCard: LinearLayout
    private lateinit var btnGrantPermission: Button
    private lateinit var tabToday: TextView
    private lateinit var tabMonth: TextView
    private lateinit var tvMobileValue: TextView
    private lateinit var tvWifiValue: TextView
    private lateinit var tvTotalValue: TextView
    private lateinit var ratioBar: ProgressBar
    private lateinit var filterAll: TextView
    private lateinit var filterMobile: TextView
    private lateinit var filterWifi: TextView
    private lateinit var tvAppCount: TextView
    private lateinit var progressBar: ProgressBar
    private lateinit var tvEmpty: TextView
    private lateinit var recyclerView: RecyclerView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        permissionCard = findViewById(R.id.card_permission)
        btnGrantPermission = findViewById(R.id.btn_grant_permission)
        tabToday = findViewById(R.id.tab_today)
        tabMonth = findViewById(R.id.tab_month)
        tvMobileValue = findViewById(R.id.tv_mobile_value)
        tvWifiValue = findViewById(R.id.tv_wifi_value)
        tvTotalValue = findViewById(R.id.tv_total_value)
        ratioBar = findViewById(R.id.ratio_bar)
        filterAll = findViewById(R.id.filter_all)
        filterMobile = findViewById(R.id.filter_mobile)
        filterWifi = findViewById(R.id.filter_wifi)
        tvAppCount = findViewById(R.id.tv_app_count)
        progressBar = findViewById(R.id.loading_bar)
        tvEmpty = findViewById(R.id.tv_empty)
        recyclerView = findViewById(R.id.rv_apps)

        adapter = AppUsageAdapter()
        recyclerView.layoutManager = LinearLayoutManager(this)
        recyclerView.adapter = adapter

        btnGrantPermission.setOnClickListener {
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        }

        findViewById<View>(R.id.btn_refresh).setOnClickListener {
            loadUsageData()
        }

        tabToday.setOnClickListener {
            if (selectedPeriod != PERIOD_TODAY) {
                selectedPeriod = PERIOD_TODAY
                updateTabUi()
                loadUsageData()
            }
        }

        tabMonth.setOnClickListener {
            if (selectedPeriod != PERIOD_MONTH) {
                selectedPeriod = PERIOD_MONTH
                updateTabUi()
                loadUsageData()
            }
        }

        filterAll.setOnClickListener {
            selectedFilter = FILTER_ALL
            updateFilterUi()
            applyAppFilter()
        }

        filterMobile.setOnClickListener {
            selectedFilter = FILTER_MOBILE
            updateFilterUi()
            applyAppFilter()
        }

        filterWifi.setOnClickListener {
            selectedFilter = FILTER_WIFI
            updateFilterUi()
            applyAppFilter()
        }

        updateTabUi()
        updateFilterUi()
    }

    override fun onResume() {
        super.onResume()
        loadUsageData()
    }

    private fun updateTabUi() {
        val isToday = selectedPeriod == PERIOD_TODAY
        tabToday.setBackgroundResource(if (isToday) R.drawable.bg_tab_active else android.R.color.transparent)
        tabToday.setTextColor(getColor(if (isToday) R.color.text_primary else R.color.text_muted))

        tabMonth.setBackgroundResource(if (!isToday) R.drawable.bg_tab_active else android.R.color.transparent)
        tabMonth.setTextColor(getColor(if (!isToday) R.color.text_primary else R.color.text_muted))
    }

    private fun updateFilterUi() {
        filterAll.setBackgroundResource(if (selectedFilter == FILTER_ALL) R.drawable.bg_chip_active else R.drawable.bg_chip_idle)
        filterMobile.setBackgroundResource(if (selectedFilter == FILTER_MOBILE) R.drawable.bg_chip_active else R.drawable.bg_chip_idle)
        filterWifi.setBackgroundResource(if (selectedFilter == FILTER_WIFI) R.drawable.bg_chip_active else R.drawable.bg_chip_idle)
    }

    private fun loadUsageData() {
        val hasAccess = DataUsageHelper.hasUsageAccess(this)
        permissionCard.visibility = if (hasAccess) View.GONE else View.VISIBLE

        if (!hasAccess) {
            tvMobileValue.text = "0 MB"
            tvWifiValue.text = "0 MB"
            tvTotalValue.text = "Total gabungan: 0 MB"
            ratioBar.progress = 0
            ratioBar.secondaryProgress = 0
            cachedApps = emptyList()
            applyAppFilter()
            return
        }

        progressBar.visibility = View.VISIBLE
        val startTime = if (selectedPeriod == PERIOD_TODAY) {
            DataUsageHelper.getStartOfTodayMillis()
        } else {
            DataUsageHelper.getStartOfMonthMillis()
        }
        val endTime = System.currentTimeMillis()
        val appContext = applicationContext

        executor.execute {
            val totals = DataUsageHelper.getDeviceTotals(appContext, startTime, endTime)
            val apps = DataUsageHelper.getPerAppUsage(appContext, startTime, endTime)
            QuotaWidgetProvider.refreshAllWidgets(appContext)

            runOnUiThread {
                progressBar.visibility = View.GONE
                tvMobileValue.text = DataUsageHelper.formatBytes(totals.mobileBytes)
                tvWifiValue.text = DataUsageHelper.formatBytes(totals.wifiBytes)
                tvTotalValue.text = "Total gabungan: ${DataUsageHelper.formatBytes(totals.totalBytes)}"

                if (totals.totalBytes > 0L) {
                    val mobilePct = ((totals.mobileBytes * 100L) / totals.totalBytes).toInt().coerceIn(0, 100)
                    ratioBar.progress = mobilePct
                    ratioBar.secondaryProgress = 100
                } else {
                    ratioBar.progress = 0
                    ratioBar.secondaryProgress = 0
                }

                cachedApps = apps
                applyAppFilter()
            }
        }
    }

    private fun applyAppFilter() {
        val filtered = when (selectedFilter) {
            FILTER_MOBILE -> cachedApps.filter { it.mobileBytes > 0L }.sortedByDescending { it.mobileBytes }
            FILTER_WIFI -> cachedApps.filter { it.wifiBytes > 0L }.sortedByDescending { it.wifiBytes }
            else -> cachedApps.sortedByDescending { it.totalBytes }
        }

        tvAppCount.text = "${filtered.size} aplikasi"
        adapter.submitList(filtered)
        tvEmpty.visibility = if (filtered.isEmpty() && progressBar.visibility == View.GONE) View.VISIBLE else View.GONE
    }

    override fun onDestroy() {
        super.onDestroy()
        executor.shutdownNow()
    }

    companion object {
        private const val PERIOD_TODAY = 0
        private const val PERIOD_MONTH = 1
        private const val FILTER_ALL = 0
        private const val FILTER_MOBILE = 1
        private const val FILTER_WIFI = 2
    }
}
