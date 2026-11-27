package id.gangsar.kuotamonitor

import android.app.AppOpsManager
import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.NetworkCapabilities
import android.os.Process
import java.util.Calendar
import java.util.Locale

data class PeriodTotals(
    val mobileBytes: Long,
    val wifiBytes: Long
) {
    val totalBytes: Long get() = mobileBytes + wifiBytes
}

data class AppUsageItem(
    val uid: Int,
    val appName: String,
    val packageName: String,
    val icon: Drawable?,
    val mobileBytes: Long,
    val wifiBytes: Long
) {
    val totalBytes: Long get() = mobileBytes + wifiBytes
}

object DataUsageHelper {

    fun hasUsageAccess(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = appOps.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun getStartOfTodayMillis(): Long {
        return Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    fun getStartOfMonthMillis(): Long {
        return Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    fun getDeviceTotals(context: Context, startTime: Long, endTime: Long): PeriodTotals {
        if (!hasUsageAccess(context)) return PeriodTotals(0L, 0L)
        val nsm = context.getSystemService(Context.NETWORK_STATS_SERVICE) as NetworkStatsManager
        val mobile = queryDeviceBytes(nsm, NetworkCapabilities.TRANSPORT_CELLULAR, startTime, endTime)
        val wifi = queryDeviceBytes(nsm, NetworkCapabilities.TRANSPORT_WIFI, startTime, endTime)
        return PeriodTotals(mobileBytes = mobile, wifiBytes = wifi)
    }

    private fun queryDeviceBytes(
        nsm: NetworkStatsManager,
        networkType: Int,
        startTime: Long,
        endTime: Long
    ): Long {
        return try {
            val bucket = nsm.querySummaryForDevice(networkType, null, startTime, endTime)
            (bucket?.rxBytes ?: 0L) + (bucket?.txBytes ?: 0L)
        } catch (_: Exception) {
            sumBucketBytes(nsm, networkType, startTime, endTime)
        }
    }

    private fun sumBucketBytes(
        nsm: NetworkStatsManager,
        networkType: Int,
        startTime: Long,
        endTime: Long
    ): Long {
        var total = 0L
        var stats: NetworkStats? = null
        try {
            stats = nsm.querySummary(networkType, null, startTime, endTime)
            val bucket = NetworkStats.Bucket()
            while (stats.hasNextBucket()) {
                stats.getNextBucket(bucket)
                total += bucket.rxBytes + bucket.txBytes
            }
        } catch (_: Exception) {
        } finally {
            try {
                stats?.close()
            } catch (_: Exception) {
            }
        }
        return total
    }

    fun getPerAppUsage(context: Context, startTime: Long, endTime: Long): List<AppUsageItem> {
        if (!hasUsageAccess(context)) return emptyList()
        val nsm = context.getSystemService(Context.NETWORK_STATS_SERVICE) as NetworkStatsManager
        val mobileByUid = queryUidMap(nsm, NetworkCapabilities.TRANSPORT_CELLULAR, startTime, endTime)
        val wifiByUid = queryUidMap(nsm, NetworkCapabilities.TRANSPORT_WIFI, startTime, endTime)

        val allUids = (mobileByUid.keys + wifiByUid.keys).toSet()
        val pm = context.packageManager
        val installedApps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
        val uidToApp = HashMap<Int, ApplicationInfo>()

        for (app in installedApps) {
            val existing = uidToApp[app.uid]
            if (existing == null || (existing.flags and ApplicationInfo.FLAG_SYSTEM) != 0) {
                uidToApp[app.uid] = app
            }
        }

        val items = ArrayList<AppUsageItem>()
        for (uid in allUids) {
            val mBytes = mobileByUid[uid] ?: 0L
            val wBytes = wifiByUid[uid] ?: 0L
            if (mBytes + wBytes < 1024L) continue

            val appInfo = uidToApp[uid]
            val (name, pkg, icon) = when {
                uid == NetworkStats.Bucket.UID_REMOVED -> Triple(
                    "Aplikasi yang Dihapus",
                    "uid.removed",
                    null
                )
                uid == NetworkStats.Bucket.UID_TETHERING -> Triple(
                    "Hotspot & Tethering",
                    "uid.tethering",
                    null
                )
                uid == Process.SYSTEM_UID -> Triple(
                    "Sistem Android",
                    "android.system",
                    null
                )
                appInfo != null -> Triple(
                    pm.getApplicationLabel(appInfo).toString(),
                    appInfo.packageName,
                    try {
                        pm.getApplicationIcon(appInfo)
                    } catch (_: Exception) {
                        null
                    }
                )
                else -> Triple("Layanan Sistem (UID $uid)", "uid.$uid", null)
            }

            items.add(
                AppUsageItem(
                    uid = uid,
                    appName = name,
                    packageName = pkg,
                    icon = icon,
                    mobileBytes = mBytes,
                    wifiBytes = wBytes
                )
            )
        }

        return items.sortedByDescending { it.totalBytes }
    }

    private fun queryUidMap(
        nsm: NetworkStatsManager,
        networkType: Int,
        startTime: Long,
        endTime: Long
    ): Map<Int, Long> {
        val map = HashMap<Int, Long>()
        var stats: NetworkStats? = null
        try {
            stats = nsm.querySummary(networkType, null, startTime, endTime)
            val bucket = NetworkStats.Bucket()
            while (stats.hasNextBucket()) {
                stats.getNextBucket(bucket)
                val uid = bucket.uid
                val bytes = bucket.rxBytes + bucket.txBytes
                if (bytes > 0L) {
                    map[uid] = (map[uid] ?: 0L) + bytes
                }
            }
        } catch (_: Exception) {
        } finally {
            try {
                stats?.close()
            } catch (_: Exception) {
            }
        }
        return map
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 MB"
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
            bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
            else -> String.format(Locale.US, "%.0f KB", (bytes / kb).coerceAtLeast(1.0))
        }
    }
}
