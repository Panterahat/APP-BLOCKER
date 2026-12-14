package com.example.fuckoff.data

import android.content.Context
import android.content.SharedPreferences
import java.util.Calendar
import java.util.concurrent.ConcurrentHashMap

enum class LockType { MANUAL, FOCUS, BEDTIME, STUDY }

enum class ProfileMode { BLOCK_ALL_EXCEPT_ALLOWED, BLOCK_ONLY_SELECTED }

data class LockProfile(
    val mode: ProfileMode = ProfileMode.BLOCK_ALL_EXCEPT_ALLOWED,
    val packages: Set<String> = emptySet()
)

class RuleStore private constructor(private val context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences("focus_lock_rules", Context.MODE_PRIVATE)

    // Fast in-memory caches
    private val rulesCache = ConcurrentHashMap<String, Int>()
    private val pendingRulesCache = ConcurrentHashMap<String, Int>()
    private val alwaysAllowedCache = ConcurrentHashMap.newKeySet<String>()
    private val extraLockedAppsCache = ConcurrentHashMap.newKeySet<String>()
    private val lockProfilesCache = ConcurrentHashMap<LockType, LockProfile>()

    @Volatile private var lastCheckedDateStr = ""
    @Volatile private var isGlobalLockedCache = false
    @Volatile private var focusSessionEndCache = 0L
    @Volatile private var strictModeCache = false
    @Volatile private var emergencyPassUntilCache = 0L

    init {
        isGlobalLockedCache = prefs.getBoolean(KEY_GLOBAL_LOCKED, false)
        focusSessionEndCache = prefs.getLong(KEY_FOCUS_SESSION_END, 0L)
        strictModeCache = prefs.getBoolean(KEY_STRICT_MODE, false)
        emergencyPassUntilCache = prefs.getLong(KEY_EMERGENCY_PASS_UNTIL, 0L)

        val savedAlwaysAllowed = prefs.getStringSet(KEY_ALWAYS_ALLOWED, emptySet()) ?: emptySet()
        alwaysAllowedCache.addAll(savedAlwaysAllowed)

        val savedExtraLocked = prefs.getStringSet(KEY_EXTRA_LOCKED_APPS, emptySet()) ?: emptySet()
        extraLockedAppsCache.addAll(savedExtraLocked)

        for (type in LockType.values()) {
            val modeStr = prefs.getString(PREFIX_PROFILE_MODE + type.name, ProfileMode.BLOCK_ALL_EXCEPT_ALLOWED.name)
            val mode = try { ProfileMode.valueOf(modeStr!!) } catch (_: Exception) { ProfileMode.BLOCK_ALL_EXCEPT_ALLOWED }
            val pkgs = prefs.getStringSet(PREFIX_PROFILE_PKGS + type.name, emptySet()) ?: emptySet()
            lockProfilesCache[type] = LockProfile(mode, pkgs)
        }

        loadRulesAndApplyPendingMidnight()
    }

    companion object {
        private const val KEY_GLOBAL_LOCKED = "global_locked"
        private const val KEY_FOCUS_SESSION_END = "focus_session_end"
        private const val KEY_STRICT_MODE = "strict_mode"
        private const val KEY_EMERGENCY_PASS_UNTIL = "emergency_pass_until"
        private const val KEY_EMERGENCY_PASSES_USED = "emergency_passes_used_"
        private const val KEY_ALWAYS_ALLOWED = "always_allowed_apps"
        private const val KEY_EXTRA_LOCKED_APPS = "extra_locked_apps"
        private const val PREFIX_RULE = "rule_"
        private const val PREFIX_PENDING_RULE = "pending_rule_"
        private const val PREFIX_PENDING_DATE = "pending_date_"
        private const val PREFIX_PROFILE_MODE = "profile_mode_"
        private const val PREFIX_PROFILE_PKGS = "profile_pkgs_"

        @Volatile
        private var INSTANCE: RuleStore? = null

        fun getInstance(context: Context): RuleStore {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: RuleStore(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    private fun loadRulesAndApplyPendingMidnight() {
        val todayStr = getTodayDateString()
        val editor = prefs.edit()
        var needApply = false

        for ((key, value) in prefs.all) {
            if (key.startsWith(PREFIX_RULE) && value is Int) {
                val pkg = key.removePrefix(PREFIX_RULE)
                rulesCache[pkg] = value
            } else if (key.startsWith(PREFIX_PENDING_RULE) && value is Int) {
                val pkg = key.removePrefix(PREFIX_PENDING_RULE)
                val setDate = prefs.getString(PREFIX_PENDING_DATE + pkg, "") ?: ""
                if (setDate.isNotEmpty() && setDate != todayStr) {
                    if (value < 0) {
                        rulesCache.remove(pkg)
                        editor.remove(PREFIX_RULE + pkg)
                    } else {
                        rulesCache[pkg] = value
                        editor.putInt(PREFIX_RULE + pkg, value)
                    }
                    editor.remove(PREFIX_PENDING_RULE + pkg)
                    editor.remove(PREFIX_PENDING_DATE + pkg)
                    needApply = true
                } else {
                    pendingRulesCache[pkg] = value
                }
            }
        }

        if (needApply) {
            editor.apply()
        }
        lastCheckedDateStr = todayStr
    }

    private fun checkMidnightRollover() {
        val todayStr = getTodayDateString()
        if (todayStr != lastCheckedDateStr) {
            loadRulesAndApplyPendingMidnight()
        }
    }

    fun isAnyLockActive(scheduleManager: ScheduleManager): Boolean {
        return isGlobalLockedCache ||
                System.currentTimeMillis() < focusSessionEndCache ||
                scheduleManager.isBedtimeActiveNow() ||
                scheduleManager.isStudyActiveNow()
    }

    fun getExtraLockedApps(): Set<String> {
        return HashSet(extraLockedAppsCache)
    }

    fun setExtraLockedApps(packages: Set<String>, scheduleManager: ScheduleManager): Boolean {
        val removed = extraLockedAppsCache - packages
        if (removed.isNotEmpty() && isAnyLockActive(scheduleManager) && isStrictModeActive(scheduleManager)) {
            return false
        }
        extraLockedAppsCache.clear()
        extraLockedAppsCache.addAll(packages)
        prefs.edit().putStringSet(KEY_EXTRA_LOCKED_APPS, packages).apply()
        return true
    }

    fun getAlwaysAllowed(): Set<String> {
        return HashSet(alwaysAllowedCache)
    }

    fun setAlwaysAllowed(packages: Set<String>, scheduleManager: ScheduleManager): Boolean {
        if (isStrictModeActive(scheduleManager)) {
            val added = packages - alwaysAllowedCache
            if (added.isNotEmpty()) {
                return false
            }
        }
        alwaysAllowedCache.clear()
        alwaysAllowedCache.addAll(packages)
        prefs.edit().putStringSet(KEY_ALWAYS_ALLOWED, packages).apply()
        return true
    }

    fun getLockProfile(type: LockType): LockProfile {
        val profile = lockProfilesCache[type] ?: LockProfile()
        if (type == LockType.MANUAL && profile.packages.isEmpty() && profile.mode == ProfileMode.BLOCK_ALL_EXCEPT_ALLOWED) {
            return lockProfilesCache[LockType.FOCUS] ?: profile
        }
        return profile
    }

    fun setLockProfile(type: LockType, profile: LockProfile, scheduleManager: ScheduleManager): Boolean {
        val isTypeActive = isLockTypeActive(type, scheduleManager)
        if (isTypeActive && isStrictModeActive(scheduleManager)) {
            val currentProfile = getLockProfile(type)
            if (currentProfile.mode == ProfileMode.BLOCK_ALL_EXCEPT_ALLOWED) {
                if (profile.mode == ProfileMode.BLOCK_ONLY_SELECTED) return false
                val addedAllowed = profile.packages - currentProfile.packages
                if (addedAllowed.isNotEmpty()) return false
            } else {
                val removedBlocked = currentProfile.packages - profile.packages
                if (removedBlocked.isNotEmpty()) return false
            }
        }

        lockProfilesCache[type] = profile
        prefs.edit()
            .putString(PREFIX_PROFILE_MODE + type.name, profile.mode.name)
            .putStringSet(PREFIX_PROFILE_PKGS + type.name, profile.packages)
            .apply()

        if (type == LockType.FOCUS) {
            lockProfilesCache[LockType.MANUAL] = profile
            prefs.edit()
                .putString(PREFIX_PROFILE_MODE + LockType.MANUAL.name, profile.mode.name)
                .putStringSet(PREFIX_PROFILE_PKGS + LockType.MANUAL.name, profile.packages)
                .apply()
        }

        return true
    }

    private fun isLockTypeActive(type: LockType, scheduleManager: ScheduleManager): Boolean {
        return when (type) {
            LockType.MANUAL -> isGlobalLockedCache
            LockType.FOCUS -> System.currentTimeMillis() < focusSessionEndCache
            LockType.BEDTIME -> scheduleManager.isBedtimeActiveNow()
            LockType.STUDY -> scheduleManager.isStudyActiveNow()
        }
    }

    /**
     * Central blocking function.
     * 1. Protected Apps check -> runs FIRST before exemptions, emergency pass, profiles & budgets.
     * 2. Emergency Pass active -> pause normal locks & limits.
     * 3. Always Allowed -> NEVER blocked by ANY lock or limit.
     * 4. Active locks -> blocked unless in allowed list / whitelist.
     * 5. Per-app limit -> blocked if daily limit reached.
     */
    fun shouldBlock(
        packageName: String,
        usageTracker: UsageTracker,
        scheduleManager: ScheduleManager
    ): Boolean {
        checkMidnightRollover()

        // 1. Protected Apps check - runs FIRST. A protected package is blocked iff a lock is active AND not in Always Allowed
        if (isAnyLockActive(scheduleManager) && ProtectedApps.getInstance(context).isProtected(packageName)) {
            if (!alwaysAllowedCache.contains(packageName)) {
                return true
            }
        }

        // 2. Emergency Pass active -> pause ALL locks & limits (does not lift protected apps)
        if (isEmergencyPassActive()) return false

        // 3. Always Allowed -> NEVER blocked by ANY lock or limit!
        if (alwaysAllowedCache.contains(packageName)) return false

        // 4. Check each active lock type
        for (type in LockType.values()) {
            if (isLockTypeActive(type, scheduleManager)) {
                val profile = getLockProfile(type)
                if (profile.mode == ProfileMode.BLOCK_ALL_EXCEPT_ALLOWED) {
                    if (!profile.packages.contains(packageName)) {
                        return true
                    }
                } else {
                    if (profile.packages.contains(packageName)) {
                        return true
                    }
                }
            }
        }

        // 5. Per-App Daily Limit check
        val limitMinutes = getLimitMinutes(packageName)
        if (limitMinutes >= 0) {
            if (limitMinutes == 0) return true
            val usageMinutes = usageTracker.getTodayUsageInMinutes(packageName)
            if (usageMinutes >= limitMinutes) return true
        }

        return false
    }

    fun getBlockReason(packageName: String, usageTracker: UsageTracker, scheduleManager: ScheduleManager): String {
        checkMidnightRollover()

        if (isAnyLockActive(scheduleManager) && ProtectedApps.getInstance(context).isProtected(packageName) && !alwaysAllowedCache.contains(packageName)) {
            return "Settings locked"
        }

        if (System.currentTimeMillis() < focusSessionEndCache && isLockTypeBlocking(LockType.FOCUS, packageName, scheduleManager)) {
            return "Focus session"
        }
        if (scheduleManager.isBedtimeActiveNow() && isLockTypeBlocking(LockType.BEDTIME, packageName, scheduleManager)) {
            return "Bedtime schedule"
        }
        if (scheduleManager.isStudyActiveNow() && isLockTypeBlocking(LockType.STUDY, packageName, scheduleManager)) {
            return "Study schedule"
        }
        if (isGlobalLockedCache && isLockTypeBlocking(LockType.MANUAL, packageName, scheduleManager)) {
            return "Manual lock"
        }

        val limitMinutes = getLimitMinutes(packageName)
        if (limitMinutes == 0) return "App is fully blocked by per-app rule (0m limit)."
        if (limitMinutes > 0) {
            val usageMinutes = usageTracker.getTodayUsageInMinutes(packageName)
            if (usageMinutes >= limitMinutes) return "Daily limit reached ($usageMinutes/$limitMinutes min today)."
        }

        return "FocusLock: App is restricted."
    }

    private fun isLockTypeBlocking(type: LockType, packageName: String, scheduleManager: ScheduleManager): Boolean {
        if (!isLockTypeActive(type, scheduleManager)) return false
        if (alwaysAllowedCache.contains(packageName)) return false

        val profile = getLockProfile(type)
        return if (profile.mode == ProfileMode.BLOCK_ALL_EXCEPT_ALLOWED) {
            !profile.packages.contains(packageName)
        } else {
            profile.packages.contains(packageName)
        }
    }

    fun setLimitMinutes(packageName: String, limitMinutes: Int, scheduleManager: ScheduleManager): Boolean {
        checkMidnightRollover()
        if (isStrictModeActive(scheduleManager)) {
            val currentLimit = getLimitMinutes(packageName)
            if (currentLimit >= 0) {
                if (limitMinutes > currentLimit || limitMinutes < 0) {
                    return false
                }
            }
        }

        val currentLimit = getLimitMinutes(packageName)
        val isTightening = currentLimit == -1 || (limitMinutes >= 0 && limitMinutes < currentLimit)

        if (isTightening) {
            rulesCache[packageName] = limitMinutes
            pendingRulesCache.remove(packageName)
            prefs.edit()
                .putInt(PREFIX_RULE + packageName, limitMinutes)
                .remove(PREFIX_PENDING_RULE + packageName)
                .remove(PREFIX_PENDING_DATE + packageName)
                .apply()
        } else {
            pendingRulesCache[packageName] = limitMinutes
            prefs.edit()
                .putInt(PREFIX_PENDING_RULE + packageName, limitMinutes)
                .putString(PREFIX_PENDING_DATE + packageName, getTodayDateString())
                .apply()
        }

        return true
    }

    fun getLimitMinutes(packageName: String): Int {
        checkMidnightRollover()
        return rulesCache[packageName] ?: prefs.getInt(PREFIX_RULE + packageName, -1)
    }

    fun getPendingLimitMinutes(packageName: String): Int? {
        checkMidnightRollover()
        return pendingRulesCache[packageName]
    }

    fun cancelPendingLimit(packageName: String) {
        pendingRulesCache.remove(packageName)
        prefs.edit()
            .remove(PREFIX_PENDING_RULE + packageName)
            .remove(PREFIX_PENDING_DATE + packageName)
            .apply()
    }

    fun removeLimit(packageName: String, scheduleManager: ScheduleManager): Boolean {
        return setLimitMinutes(packageName, -1, scheduleManager)
    }

    fun setGloballyLocked(locked: Boolean) {
        isGlobalLockedCache = locked
        prefs.edit().putBoolean(KEY_GLOBAL_LOCKED, locked).apply()

        if (!locked) {
            focusSessionEndCache = 0L
            prefs.edit().putLong(KEY_FOCUS_SESSION_END, 0L).apply()
        }
    }

    fun isGloballyLocked(): Boolean {
        if (isEmergencyPassActive()) return false
        if (isGlobalLockedCache) return true
        if (System.currentTimeMillis() < focusSessionEndCache) return true
        return false
    }

    fun startFocusSession(durationMinutes: Int) {
        val endTimestamp = System.currentTimeMillis() + (durationMinutes * 60 * 1000L)
        focusSessionEndCache = endTimestamp
        prefs.edit().putLong(KEY_FOCUS_SESSION_END, endTimestamp).apply()
    }

    fun stopFocusSession(scheduleManager: ScheduleManager): Boolean {
        if (isStrictModeActive(scheduleManager)) return false
        isGlobalLockedCache = false
        focusSessionEndCache = 0L
        prefs.edit().putBoolean(KEY_GLOBAL_LOCKED, false).apply()
        prefs.edit().putLong(KEY_FOCUS_SESSION_END, 0L).apply()
        return true
    }

    fun getFocusSessionSecondsRemaining(): Long {
        val remainingMs = focusSessionEndCache - System.currentTimeMillis()
        return (remainingMs / 1000L).coerceAtLeast(0L)
    }

    fun getFocusSessionMinutesRemaining(): Int {
        val seconds = getFocusSessionSecondsRemaining()
        if (seconds <= 0) return 0
        return ((seconds / 60) + 1).toInt()
    }

    fun setStrictModeEnabled(enabled: Boolean, scheduleManager: ScheduleManager): Boolean {
        if (!enabled && isStrictModeActive(scheduleManager)) {
            return false
        }
        strictModeCache = enabled
        prefs.edit().putBoolean(KEY_STRICT_MODE, enabled).apply()
        return true
    }

    fun isStrictModeActive(scheduleManager: ScheduleManager): Boolean {
        return strictModeCache && (getFocusSessionMinutesRemaining() > 0 || scheduleManager.isScheduleActiveNow())
    }

    fun isStrictModeConfigured(): Boolean {
        return strictModeCache
    }

    fun useEmergencyPass(): Boolean {
        val todayStr = getTodayDateString()
        val usedCount = prefs.getInt(KEY_EMERGENCY_PASSES_USED + todayStr, 0)
        if (usedCount >= 2) return false

        prefs.edit().putInt(KEY_EMERGENCY_PASSES_USED + todayStr, usedCount + 1).apply()
        val passUntil = System.currentTimeMillis() + (5 * 60 * 1000L)
        emergencyPassUntilCache = passUntil
        prefs.edit().putLong(KEY_EMERGENCY_PASS_UNTIL, passUntil).apply()
        return true
    }

    fun isEmergencyPassActive(): Boolean {
        return System.currentTimeMillis() < emergencyPassUntilCache
    }

    fun getEmergencyPassSecondsRemaining(): Long {
        val remainingMs = emergencyPassUntilCache - System.currentTimeMillis()
        return (remainingMs / 1000L).coerceAtLeast(0L)
    }

    fun getRemainingEmergencyPasses(): Int {
        val todayStr = getTodayDateString()
        val usedCount = prefs.getInt(KEY_EMERGENCY_PASSES_USED + todayStr, 0)
        return (2 - usedCount).coerceAtLeast(0)
    }

    fun resetAllRulesAndUnlock(scheduleManager: ScheduleManager): Boolean {
        if (isStrictModeActive(scheduleManager)) return false
        isGlobalLockedCache = false
        focusSessionEndCache = 0L
        emergencyPassUntilCache = 0L
        rulesCache.clear()
        pendingRulesCache.clear()

        val editor = prefs.edit()
        for (key in prefs.all.keys) {
            if (key.startsWith(PREFIX_RULE) || key.startsWith(PREFIX_PENDING_RULE) || key.startsWith(PREFIX_PENDING_DATE) ||
                key == KEY_GLOBAL_LOCKED || key == KEY_FOCUS_SESSION_END || key == KEY_EMERGENCY_PASS_UNTIL) {
                editor.remove(key)
            }
        }
        editor.apply()
        return true
    }

    fun getAllRules(): Map<String, Int> {
        checkMidnightRollover()
        return HashMap(rulesCache)
    }

    private fun getTodayDateString(): String {
        val cal = Calendar.getInstance()
        return "${cal.get(Calendar.YEAR)}-${cal.get(Calendar.MONTH) + 1}-${cal.get(Calendar.DAY_OF_MONTH)}"
    }
}
