package com.example.fuckoff.service

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.PowerManager
import android.provider.AlarmClock
import android.provider.Settings
import android.telecom.TelecomManager
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.InputMethodManager
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import com.example.fuckoff.data.DynamicExemptions
import com.example.fuckoff.data.ProtectedApps
import com.example.fuckoff.data.RuleStore
import com.example.fuckoff.data.ScheduleManager
import com.example.fuckoff.data.UsageTracker
import com.example.fuckoff.ui.BlockScreenActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class FocusLockAccessibilityService : AccessibilityService() {

    private lateinit var usageTracker: UsageTracker
    private lateinit var ruleStore: RuleStore
    private lateinit var scheduleManager: ScheduleManager
    private lateinit var powerManager: PowerManager
    private lateinit var protectedApps: ProtectedApps

    private val serviceScope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private var pollingJob: Job? = null
    private var protectedAppsJob: Job? = null

    @Volatile private var currentForegroundPackage: String? = null

    private var cachedLauncherPackages = setOf<String>()
    private var cachedClockPackages = setOf<String>()
    private var cachedImePackages = setOf<String>()
    private var cachedDefaultDialer: String? = null
    private var lastExemptCacheTime = 0L

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> {
                    startContinuousCheckLoop()
                    currentForegroundPackage?.let { pkg ->
                        if (!isExemptPackage(pkg)) {
                            checkAndBlockIfNeeded(pkg)
                        }
                    }
                }
                Intent.ACTION_SCREEN_OFF -> {
                    currentForegroundPackage = null
                    stopContinuousCheckLoop()
                }
            }
        }
    }

    companion object {
        private val _isRunningState = mutableStateOf(false)
        val isRunningState: State<Boolean> get() = _isRunningState

        val isRunning: Boolean get() = _isRunningState.value
    }

    override fun onCreate() {
        super.onCreate()
        usageTracker = UsageTracker(this)
        ruleStore = RuleStore.getInstance(this)
        scheduleManager = ScheduleManager.getInstance(this)
        powerManager = getSystemService(POWER_SERVICE) as PowerManager
        protectedApps = ProtectedApps.getInstance(this)

        refreshExemptPackagesCache()
        startProtectedAppsRefreshLoop()

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        registerReceiver(screenReceiver, filter)

        startContinuousCheckLoop()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        _isRunningState.value = true
    }

    override fun onUnbind(intent: Intent?): Boolean {
        _isRunningState.value = false
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        super.onDestroy()
        _isRunningState.value = false
        stopContinuousCheckLoop()
        protectedAppsJob?.cancel()
        serviceScope.cancel()
        try {
            unregisterReceiver(screenReceiver)
        } catch (_: Exception) {}
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return

        val packageName = event.packageName?.toString() ?: return
        val eventText = event.text?.joinToString(" ") ?: ""
        val className = event.className?.toString() ?: ""

        // If launcher comes to front, clear currentForegroundPackage
        if (cachedLauncherPackages.contains(packageName)) {
            currentForegroundPackage = null
            return
        }

        // Do NOT overwrite currentForegroundPackage when an exempt package appears!
        if (isExemptPackage(packageName, eventText, className)) {
            return
        }

        // Only update currentForegroundPackage when a non-exempt app window appears
        currentForegroundPackage = packageName

        // Instant check on window state change
        checkAndBlockIfNeeded(packageName)
    }

    override fun onInterrupt() {}

    private fun checkAndBlockIfNeeded(packageName: String) {
        if (ruleStore.shouldBlock(packageName, usageTracker, scheduleManager)) {
            val reasonText = ruleStore.getBlockReason(packageName, usageTracker, scheduleManager)
            if (Settings.canDrawOverlays(this)) {
                BlockScreenActivity.start(
                    context = this,
                    blockedPackage = packageName,
                    reason = reasonText
                )
            } else {
                performGlobalAction(GLOBAL_ACTION_HOME)
            }
        }
    }

    private fun startContinuousCheckLoop() {
        if (pollingJob?.isActive == true) return

        pollingJob = serviceScope.launch {
            while (isActive) {
                delay(2000L) // Lightweight check loop

                val pkg = currentForegroundPackage
                if (pkg != null && powerManager.isInteractive && !isExemptPackage(pkg)) {
                    checkAndBlockIfNeeded(pkg)
                }
            }
        }
    }

    private fun stopContinuousCheckLoop() {
        pollingJob?.cancel()
        pollingJob = null
    }

    private fun startProtectedAppsRefreshLoop() {
        if (protectedAppsJob?.isActive == true) return

        protectedAppsJob = serviceScope.launch {
            while (isActive) {
                val dynamicExemptions = DynamicExemptions(
                    launchers = cachedLauncherPackages,
                    clocks = cachedClockPackages,
                    imes = cachedImePackages,
                    dialer = cachedDefaultDialer
                )
                protectedApps.refresh(ruleStore, dynamicExemptions)
                delay(60_000L)
            }
        }
    }

    private fun isExemptPackage(packageName: String, eventText: String = "", className: String = ""): Boolean {
        if (packageName == applicationContext.packageName) return true
        if (packageName == "android" || packageName == "com.android.systemui" || packageName == "com.android.emergency") return true
        if (packageName == "com.android.incallui" || packageName == "com.google.android.incallui" || packageName == "com.samsung.android.incallui") return true

        // Protected apps (Settings, package installers, etc.) are NEVER exempt!
        if (protectedApps.isProtected(packageName)) {
            return false
        }
        if (packageName.contains("settings", ignoreCase = true) && packageName != applicationContext.packageName) {
            return false
        }

        // Permission Controller handling:
        // Exempt for normal runtime permission dialogs, BUT NOT when attempting to uninstall FocusLock or deactivate Device Admin!
        if (packageName == "com.android.permissioncontroller" || packageName == "com.google.android.permissioncontroller") {
            val combinedText = (eventText + " " + className).lowercase()
            val ownPkg = applicationContext.packageName.lowercase()
            if (ruleStore.isAnyLockActive(scheduleManager)) {
                if (combinedText.contains("focuslock") || combinedText.contains(ownPkg) ||
                    combinedText.contains("uninstall") || combinedText.contains("deactivate") ||
                    combinedText.contains("deviceadmin") || combinedText.contains("remove") ||
                    combinedText.contains("uninstaller") || combinedText.contains("appdetails")
                ) {
                    return false // NOT exempt -> Block uninstall/deactivation attempt!
                }
            }
            return true // Exempt for standard runtime permission dialogs
        }

        val now = System.currentTimeMillis()
        if (now - lastExemptCacheTime > 60_000L) {
            refreshExemptPackagesCache()
        }

        if (cachedLauncherPackages.contains(packageName)) return true
        if (cachedClockPackages.contains(packageName)) return true
        if (cachedImePackages.contains(packageName)) return true
        if (packageName == cachedDefaultDialer) return true

        return false
    }

    private fun refreshExemptPackagesCache() {
        try {
            lastExemptCacheTime = System.currentTimeMillis()

            // 1. Home Launcher packages (MUST filter out settings packages)
            val intent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
            }
            val resolveInfos = packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
            cachedLauncherPackages = resolveInfos.map { it.activityInfo.packageName }
                .filter { !it.contains("settings", ignoreCase = true) && it != applicationContext.packageName }
                .toSet()

            // 2. Default Dialer package
            val telecomManager = getSystemService(TELECOM_SERVICE) as? TelecomManager
            cachedDefaultDialer = telecomManager?.defaultDialerPackage

            // 3. Enabled Input Methods / Keyboards
            val imm = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager
            val enabledImes = imm?.enabledInputMethodList ?: emptyList()
            cachedImePackages = enabledImes.map { it.packageName }.toSet()

            // 4. Clock / Alarm apps (MUST filter out settings packages)
            val clockPackages = mutableSetOf(
                "com.google.android.deskclock",
                "com.android.deskclock",
                "com.sec.android.app.clockpackage",
                "com.coloros.alarmclock",
                "com.oppo.alarmclock",
                "com.asus.deskclock"
            )
            val alarmIntent1 = Intent(AlarmClock.ACTION_SHOW_ALARMS)
            val alarmResolves1 = packageManager.queryIntentActivities(alarmIntent1, PackageManager.MATCH_DEFAULT_ONLY)
            clockPackages.addAll(alarmResolves1.map { it.activityInfo.packageName })

            val alarmIntent2 = Intent(AlarmClock.ACTION_SET_ALARM)
            val alarmResolves2 = packageManager.queryIntentActivities(alarmIntent2, PackageManager.MATCH_DEFAULT_ONLY)
            clockPackages.addAll(alarmResolves2.map { it.activityInfo.packageName })

            clockPackages.removeAll { it.contains("settings", ignoreCase = true) }
            cachedClockPackages = clockPackages
        } catch (_: Exception) {}
    }
}
