package com.example.fuckoff.ui

import android.app.AppOpsManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import android.text.TextUtils
import com.example.fuckoff.admin.FocusLockAdminReceiver
import com.example.fuckoff.service.FocusLockAccessibilityService

enum class PermissionType {
    USAGE_STATS,
    OVERLAY,
    ACCESSIBILITY,
    BATTERY_OPTIMIZATION,
    DEVICE_ADMIN
}

class PermissionManager(private val context: Context) {

    companion object {
        val REQUIRED_PERMISSIONS = listOf(
            PermissionType.USAGE_STATS,
            PermissionType.OVERLAY,
            PermissionType.ACCESSIBILITY
        )
        val RECOMMENDED_PERMISSIONS = listOf(
            PermissionType.BATTERY_OPTIMIZATION,
            PermissionType.DEVICE_ADMIN
        )
    }

    fun isPermissionGranted(type: PermissionType): Boolean {
        return when (type) {
            PermissionType.USAGE_STATS -> hasUsageStatsPermission()
            PermissionType.OVERLAY -> hasOverlayPermission()
            PermissionType.ACCESSIBILITY -> hasAccessibilityPermission()
            PermissionType.BATTERY_OPTIMIZATION -> isBatteryOptimizationIgnored()
            PermissionType.DEVICE_ADMIN -> isDeviceAdminActive()
        }
    }

    fun getPermissionName(type: PermissionType): String {
        return when (type) {
            PermissionType.USAGE_STATS -> "Usage Stats Access"
            PermissionType.OVERLAY -> "Display Over Other Apps"
            PermissionType.ACCESSIBILITY -> "Accessibility Service"
            PermissionType.BATTERY_OPTIMIZATION -> "Ignore Battery Optimization"
            PermissionType.DEVICE_ADMIN -> "Device Admin"
        }
    }

    fun missingRequired(): List<String> {
        return REQUIRED_PERMISSIONS.filter { !isPermissionGranted(it) }.map { getPermissionName(it) }
    }

    fun missingRecommended(): List<String> {
        return RECOMMENDED_PERMISSIONS.filter { !isPermissionGranted(it) }.map { getPermissionName(it) }
    }

    fun hasAllRequired(): Boolean {
        return REQUIRED_PERMISSIONS.all { isPermissionGranted(it) }
    }

    fun hasUsageStatsPermission(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = appOps.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun openUsageStatsSettings() {
        val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
    }

    fun hasOverlayPermission(): Boolean {
        return Settings.canDrawOverlays(context)
    }

    fun openOverlaySettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        ).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
    }

    fun hasAccessibilityPermission(): Boolean {
        val expectedComponentName = ComponentName(context, FocusLockAccessibilityService::class.java)
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false

        val colonSplitter = TextUtils.SimpleStringSplitter(':')
        colonSplitter.setString(enabledServices)

        while (colonSplitter.hasNext()) {
            val componentNameString = colonSplitter.next()
            val enabledComponent = ComponentName.unflattenFromString(componentNameString)
            if (enabledComponent != null && enabledComponent == expectedComponentName) {
                return true
            }
        }
        return false
    }

    fun openAccessibilitySettings() {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
    }

    fun isBatteryOptimizationIgnored(): Boolean {
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        return powerManager.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun requestIgnoreBatteryOptimizations() {
        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
    }

    fun isDeviceAdminActive(): Boolean {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val adminComponent = ComponentName(context, FocusLockAdminReceiver::class.java)
        return dpm.isAdminActive(adminComponent)
    }

    fun openDeviceAdminSettings() {
        val adminComponent = ComponentName(context, FocusLockAdminReceiver::class.java)
        val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
            putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent)
            putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Enable Device Admin to protect FocusLock from unauthorized deletion.")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
    }
}
