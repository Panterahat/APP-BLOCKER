package com.example.fuckoff.data

import androidx.compose.ui.graphics.ImageBitmap

data class AppUsageInfo(
    val packageName: String,
    val appName: String,
    val usageMinutes: Long,
    val limitMinutes: Int, // -1 = Unlimited, 0 = Blocked completely, >0 = Daily limit in minutes
    val pendingLimitMinutes: Int? = null, // Pending limit that takes effect at next midnight
    val iconBitmap: ImageBitmap? = null
)
