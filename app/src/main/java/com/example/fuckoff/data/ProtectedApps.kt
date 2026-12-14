package com.example.fuckoff.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class DynamicExemptions(
    val launchers: Set<String> = emptySet(),
    val clocks: Set<String> = emptySet(),
    val imes: Set<String> = emptySet(),
    val dialer: String? = null
)

class ProtectedApps private constructor(private val context: Context) {

    @Volatile
    private var protectedAppsSet: Set<String> = STATIC_FALLBACK_PACKAGES

    companion object {
        val STATIC_FALLBACK_PACKAGES = setOf(
            "com.android.settings",
            "com.samsung.android.settings",
            "com.coloros.settings",
            "com.oplus.settings",
            "com.oppo.settings",
            "com.huawei.settings",
            "com.vivo.settings",
            "com.google.android.settings.intelligence",
            "com.google.android.apps.wellbeing",
            "com.miui.securitycenter",
            "com.miui.securityadd",
            "com.miui.guardprovider",
            "com.lbe.security.miui",
            "com.coloros.safecenter",
            "com.oplus.safecenter",
            "com.oplus.securitypermission",
            "com.huawei.systemmanager",
            "com.vivo.permissionmanager",
            "com.iqoo.secure",
            "com.samsung.android.lool",
            "com.android.packageinstaller",
            "com.google.android.packageinstaller",
            "com.samsung.android.packageinstaller",
            "com.miui.packageinstaller",
            "com.coloros.packageinstaller",
            "com.oppo.packageinstaller",
            "com.oplus.packageinstaller"
        )

        @Volatile
        private var INSTANCE: ProtectedApps? = null

        fun getInstance(context: Context): ProtectedApps {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: ProtectedApps(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    fun getProtectedApps(): Set<String> = protectedAppsSet

    fun isProtected(packageName: String): Boolean {
        if (packageName.isBlank()) return false
        val pkg = packageName.lowercase()
        val ownPkg = context.packageName.lowercase()

        // 0. Hard Exemptions MUST NOT be protected
        if (pkg == ownPkg || pkg == "android" || pkg == "com.android.systemui" || pkg == "com.android.emergency") return false
        if (pkg.contains("incallui") || pkg.contains("dialer") || pkg.contains("telecom")) return false

        // 1. Direct match in dynamic set or static fallback set
        if (protectedAppsSet.contains(packageName) || STATIC_FALLBACK_PACKAGES.contains(packageName)) return true

        // 2. Fail closed pattern matching for Settings, Installers & Security/Wellbeing
        if (pkg.contains("settings") && !pkg.contains("deskclock") && !pkg.contains("widget")) return true
        if (pkg.contains("packageinstaller") || pkg.contains("appinstaller")) return true
        if (pkg.contains("securitycenter") || pkg.contains("safecenter") || pkg.contains("securitypermission") || pkg.contains("wellbeing")) return true

        return false
    }

    suspend fun refresh(ruleStore: RuleStore, dynamicExemptions: DynamicExemptions) = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val ownPkg = context.packageName
        val foundPkgs = mutableSetOf<String>()

        // 1. Static fallback packages
        foundPkgs.addAll(STATIC_FALLBACK_PACKAGES)

        // 2. Dynamic intent queries
        fun queryIntent(intent: Intent) {
            try {
                val listDefault = pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
                for (info in listDefault) {
                    info.activityInfo?.packageName?.let { foundPkgs.add(it) }
                }
                val listAll = pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
                for (info in listAll) {
                    info.activityInfo?.packageName?.let { foundPkgs.add(it) }
                }
                pm.resolveActivity(intent, 0)?.activityInfo?.packageName?.let { foundPkgs.add(it) }
            } catch (_: Exception) {}
        }

        queryIntent(Intent(Settings.ACTION_SETTINGS))
        queryIntent(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        queryIntent(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        queryIntent(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$ownPkg")))
        queryIntent(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$ownPkg")))
        queryIntent(Intent(Settings.ACTION_MANAGE_ALL_APPLICATIONS_SETTINGS))
        queryIntent(Intent(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS))
        queryIntent(Intent(Settings.ACTION_SECURITY_SETTINGS))
        queryIntent(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
        queryIntent(Intent(Intent.ACTION_DELETE, Uri.parse("package:$ownPkg")))
        @Suppress("DEPRECATION")
        queryIntent(Intent(Intent.ACTION_UNINSTALL_PACKAGE, Uri.parse("package:$ownPkg")))

        // 3. User-defined Extra locked apps from RuleStore
        foundPkgs.addAll(ruleStore.getExtraLockedApps())

        // 4. Always SUBTRACT hard-exempt packages
        val hardExemptions = mutableSetOf(
            ownPkg,
            "android",
            "com.android.systemui",
            "com.android.emergency",
            "com.android.permissioncontroller",
            "com.google.android.permissioncontroller",
            "com.android.incallui",
            "com.google.android.incallui",
            "com.samsung.android.incallui"
        )

        hardExemptions.addAll(dynamicExemptions.launchers)
        hardExemptions.addAll(dynamicExemptions.clocks)
        hardExemptions.addAll(dynamicExemptions.imes)
        dynamicExemptions.dialer?.let { hardExemptions.add(it) }

        foundPkgs.removeAll(hardExemptions)

        protectedAppsSet = foundPkgs.toSet()
    }
}
