package com.example.fuckoff.data

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Process
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.concurrent.ConcurrentHashMap

class UsageTracker(private val context: Context) {

    private val usageStatsManager = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager

    @Volatile private var cachedUsageStatsMap: Map<String, Long> = emptyMap()
    @Volatile private var lastUsageQueryTimeMs: Long = 0L

    private val iconCache = ConcurrentHashMap<String, ImageBitmap>()
    private val appNameCache = ConcurrentHashMap<String, String>()

    fun hasUsageStatsPermission(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = appOps.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    /**
     * Event-based usage calculation via UsageStatsManager.queryEvents.
     * Computes today's exact per-package foreground time from midnight.
     * An app currently in the foreground counts up to "now".
     */
    @Synchronized
    fun getTodayUsageMap(): Map<String, Long> {
        val now = System.currentTimeMillis()
        if (now - lastUsageQueryTimeMs < 10_000L && cachedUsageStatsMap.isNotEmpty()) {
            return cachedUsageStatsMap
        }
        if (!hasUsageStatsPermission()) return emptyMap()

        val calendar = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val midnightMs = calendar.timeInMillis

        val usageEvents = usageStatsManager.queryEvents(midnightMs, now) ?: return emptyMap()
        val accumulatedUsage = mutableMapOf<String, Long>()
        val lastResumedMap = mutableMapOf<String, Long>()

        val event = UsageEvents.Event()
        while (usageEvents.hasNextEvent()) {
            usageEvents.getNextEvent(event)
            val pkg = event.packageName ?: continue
            val time = event.timeStamp.coerceAtLeast(midnightMs)

            when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> {
                    lastResumedMap[pkg] = time
                }
                UsageEvents.Event.ACTIVITY_PAUSED, UsageEvents.Event.ACTIVITY_STOPPED -> {
                    val start = lastResumedMap.remove(pkg)
                    if (start != null && time > start) {
                        val duration = time - start
                        accumulatedUsage[pkg] = (accumulatedUsage[pkg] ?: 0L) + duration
                    }
                }
            }
        }

        // Account for apps currently in the foreground up to "now"
        for ((pkg, start) in lastResumedMap) {
            if (now > start) {
                val duration = now - start
                accumulatedUsage[pkg] = (accumulatedUsage[pkg] ?: 0L) + duration
            }
        }

        cachedUsageStatsMap = accumulatedUsage
        lastUsageQueryTimeMs = now
        return accumulatedUsage
    }

    /**
     * Returns total foreground time in minutes for today (since midnight).
     */
    fun getTodayUsageInMinutes(packageName: String): Long {
        val totalMs = getTodayUsageInMs(packageName)
        return totalMs / (1000 * 60)
    }

    fun getTodayUsageInMs(packageName: String): Long {
        return getTodayUsageMap()[packageName] ?: 0L
    }

    /**
     * Queries usage stats for all installed launchable applications for today off the main thread.
     * Caches app names and icons safely without storing null in ConcurrentHashMap.
     */
    suspend fun getTodayInstalledAppsUsageAsync(ruleStore: RuleStore): List<AppUsageInfo> = withContext(Dispatchers.IO) {
        if (!hasUsageStatsPermission()) return@withContext emptyList()

        val pm = context.packageManager
        val usageMap = getTodayUsageMap()

        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveInfos = pm.queryIntentActivities(mainIntent, 0)

        val resultList = mutableListOf<AppUsageInfo>()
        val seenPackages = mutableSetOf<String>()

        for (resolveInfo in resolveInfos) {
            val pkgName = resolveInfo.activityInfo.packageName
            if (pkgName == context.packageName || seenPackages.contains(pkgName)) continue
            seenPackages.add(pkgName)

            val appName = appNameCache.getOrPut(pkgName) {
                try {
                    resolveInfo.loadLabel(pm).toString()
                } catch (_: Exception) {
                    pkgName
                }
            }

            val cachedIcon = iconCache[pkgName]
            val iconBitmap = if (cachedIcon != null) {
                cachedIcon
            } else {
                try {
                    val bitmap = resolveInfo.loadIcon(pm).toBitmap().asImageBitmap()
                    iconCache[pkgName] = bitmap
                    bitmap
                } catch (_: Exception) {
                    null
                }
            }

            val usageMs = usageMap[pkgName] ?: 0L
            val usageMinutes = usageMs / (1000 * 60)
            val limit = ruleStore.getLimitMinutes(pkgName)
            val pendingLimit = ruleStore.getPendingLimitMinutes(pkgName)

            resultList.add(
                AppUsageInfo(
                    packageName = pkgName,
                    appName = appName,
                    usageMinutes = usageMinutes,
                    limitMinutes = limit,
                    pendingLimitMinutes = pendingLimit,
                    iconBitmap = iconBitmap
                )
            )
        }

        resultList.sortedWith(compareByDescending<AppUsageInfo> { it.limitMinutes >= 0 }.thenByDescending { it.usageMinutes })
    }
}
