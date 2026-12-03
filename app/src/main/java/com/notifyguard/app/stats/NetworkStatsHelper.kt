package com.notifyguard.app.stats

import android.app.AppOpsManager
import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.net.ConnectivityManager
import android.os.Build
import android.os.Process

data class Usage(val wifi: Long = 0, val mobile: Long = 0) {
    val total get() = wifi + mobile
    operator fun plus(o: Usage) = Usage(wifi + o.wifi, mobile + o.mobile)
}

data class UsageSnapshot(
    val weekly: Map<Int, Usage> = emptyMap(),
    val monthly: Map<Int, Usage> = emptyMap(),
    val available: Boolean = false,
) {
    fun weeklyTotal() = weekly.values.fold(Usage()) { a, b -> a + b }
    fun monthlyTotal() = monthly.values.fold(Usage()) { a, b -> a + b }
}

/** NetworkStatsManager.querySummary ile UID bazlı Wi-Fi / mobil veri (son 7 ve 30 gün). */
object NetworkStatsHelper {
    private const val DAY = 24L * 3600 * 1000

    fun hasUsageAccess(context: Context): Boolean {
        val ops = context.getSystemService(AppOpsManager::class.java)
        val mode = if (Build.VERSION.SDK_INT >= 29)
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        else @Suppress("DEPRECATION") ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private fun query(nsm: NetworkStatsManager, type: Int, start: Long, end: Long): Map<Int, Long> {
        val out = HashMap<Int, Long>()
        val stats: NetworkStats = try {
            nsm.querySummary(type, null, start, end)
        } catch (_: Exception) { return out }
        val b = NetworkStats.Bucket()
        try {
            while (stats.hasNextBucket()) {
                stats.getNextBucket(b)
                out[b.uid] = (out[b.uid] ?: 0L) + b.rxBytes + b.txBytes
            }
        } finally { stats.close() }
        return out
    }

    private fun combine(wifi: Map<Int, Long>, mobile: Map<Int, Long>): Map<Int, Usage> =
        (wifi.keys + mobile.keys).associateWith { Usage(wifi[it] ?: 0, mobile[it] ?: 0) }

    fun snapshot(context: Context): UsageSnapshot {
        if (!hasUsageAccess(context)) return UsageSnapshot()
        val nsm = context.getSystemService(NetworkStatsManager::class.java) ?: return UsageSnapshot()
        val now = System.currentTimeMillis()
        @Suppress("DEPRECATION") val wifiT = ConnectivityManager.TYPE_WIFI
        @Suppress("DEPRECATION") val mobT = ConnectivityManager.TYPE_MOBILE
        val w7 = query(nsm, wifiT, now - 7 * DAY, now)
        val m7 = query(nsm, mobT, now - 7 * DAY, now)
        val w30 = query(nsm, wifiT, now - 30 * DAY, now)
        val m30 = query(nsm, mobT, now - 30 * DAY, now)
        return UsageSnapshot(combine(w7, m7), combine(w30, m30), true)
    }

    fun format(bytes: Long): String = when {
        bytes >= 1L shl 30 -> "%.2f GB".format(bytes / (1024.0 * 1024 * 1024))
        bytes >= 1L shl 20 -> "%.1f MB".format(bytes / (1024.0 * 1024))
        bytes >= 1L shl 10 -> "%.0f KB".format(bytes / 1024.0)
        else -> "$bytes B"
    }
}
