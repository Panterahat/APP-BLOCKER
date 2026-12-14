package com.example.fuckoff.ui

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.fuckoff.data.LockType
import com.example.fuckoff.data.ProfileMode
import com.example.fuckoff.data.RuleStore
import com.example.fuckoff.data.ScheduleManager
import com.example.fuckoff.data.UsageTracker
import com.example.fuckoff.ui.theme.FUCKOFFTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

data class AllowedAppItem(
    val packageName: String,
    val appName: String,
    val iconBitmap: ImageBitmap? = null
)

class BlockScreenActivity : ComponentActivity() {

    private var blockedPackage by mutableStateOf("")
    private var blockReason by mutableStateOf("")

    companion object {
        const val EXTRA_BLOCKED_PACKAGE = "extra_blocked_package"
        const val EXTRA_REASON = "extra_reason"

        fun start(context: Context, blockedPackage: String, reason: String) {
            val intent = Intent(context, BlockScreenActivity::class.java).apply {
                putExtra(EXTRA_BLOCKED_PACKAGE, blockedPackage)
                putExtra(EXTRA_REASON, reason)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            context.startActivity(intent)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                        WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                goToHomeScreen()
            }
        })

        updateStateFromIntent(intent)

        setContent {
            FUCKOFFTheme {
                BlockScreenContent(
                    blockedPackage = blockedPackage,
                    reason = blockReason,
                    onGoHome = { goToHomeScreen() },
                    onLaunchApp = { pkg -> launchAllowedApp(pkg) }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        updateStateFromIntent(intent)
    }

    private fun updateStateFromIntent(intent: Intent) {
        blockedPackage = intent.getStringExtra(EXTRA_BLOCKED_PACKAGE) ?: "App"
        blockReason = intent.getStringExtra(EXTRA_REASON) ?: "Daily limit exceeded"
    }

    private fun goToHomeScreen() {
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        startActivity(homeIntent)
        finish()
    }

    private fun launchAllowedApp(pkg: String) {
        val launchIntent = packageManager.getLaunchIntentForPackage(pkg)
        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(launchIntent)
            finish()
        }
    }
}

@Composable
fun BlockScreenContent(
    blockedPackage: String,
    reason: String,
    onGoHome: () -> Unit,
    onLaunchApp: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val ruleStore = remember { RuleStore.getInstance(context) }
    val scheduleManager = remember { ScheduleManager.getInstance(context) }
    val usageTracker = remember { UsageTracker(context) }

    var appLabel by remember { mutableStateOf(blockedPackage) }
    var appIconBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    var allowedAppsList by remember { mutableStateOf<List<AllowedAppItem>>(emptyList()) }

    var liveCountdownText by remember { mutableStateOf("") }
    var chipTitle by remember { mutableStateOf("App Blocked") }
    var chipColor by remember { mutableStateOf(Color(0xFFD32F2F)) }

    // Resolve app label, icon, and allowed apps list off main thread
    LaunchedEffect(blockedPackage) {
        withContext(Dispatchers.IO) {
            val pm = context.packageManager
            try {
                val appInfo = pm.getApplicationInfo(blockedPackage, 0)
                appLabel = pm.getApplicationLabel(appInfo).toString()
                appIconBitmap = pm.getApplicationIcon(appInfo).toBitmap().asImageBitmap()
            } catch (_: Exception) {
                appLabel = blockedPackage
                appIconBitmap = null
            }

            // Compute currently allowed apps
            val alwaysAllowed = ruleStore.getAlwaysAllowed()
            val activeAllowedPkgs = mutableSetOf<String>()
            activeAllowedPkgs.addAll(alwaysAllowed)

            for (type in LockType.values()) {
                val profile = ruleStore.getLockProfile(type)
                if (profile.mode == ProfileMode.BLOCK_ALL_EXCEPT_ALLOWED) {
                    activeAllowedPkgs.addAll(profile.packages)
                }
            }

            val items = mutableListOf<AllowedAppItem>()
            for (pkg in activeAllowedPkgs.take(6)) {
                if (pkg == blockedPackage || pkg == context.packageName) continue
                try {
                    val info = pm.getApplicationInfo(pkg, 0)
                    val label = pm.getApplicationLabel(info).toString()
                    val bmp = pm.getApplicationIcon(info).toBitmap().asImageBitmap()
                    items.add(AllowedAppItem(pkg, label, bmp))
                } catch (_: Exception) {}
            }
            allowedAppsList = items
        }
    }

    // Lifecycle-aware 1-second countdown ticker
    LaunchedEffect(lifecycleOwner, blockedPackage, reason) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                val now = System.currentTimeMillis()
                val focusSecs = ruleStore.getFocusSessionSecondsRemaining()
                val isBedtime = scheduleManager.isBedtimeActiveNow()
                val isStudy = scheduleManager.isStudyActiveNow()
                val isManual = ruleStore.isGloballyLocked()
                val limitMins = ruleStore.getLimitMinutes(blockedPackage)

                when {
                    reason == "Settings locked" -> {
                        chipTitle = "Settings locked"
                        chipColor = Color(0xFFD32F2F)
                        liveCountdownText = "Settings, app installers and app stores are locked during sessions. Quick Settings tiles still work."
                    }
                    focusSecs > 0 -> {
                        chipTitle = "Focus session"
                        chipColor = Color(0xFF7B1FA2)
                        val mins = focusSecs / 60
                        val secs = focusSecs % 60
                        liveCountdownText = "Ends in ${mins}m ${secs}s"
                    }
                    isBedtime -> {
                        chipTitle = "Bedtime schedule"
                        chipColor = Color(0xFF3F51B5)
                        val endHr = scheduleManager.getBedtimeEndHour()
                        val endMin = scheduleManager.getBedtimeEndMin()
                        val timeStr = String.format("%02d:%02d", endHr, endMin)
                        liveCountdownText = "Ends at $timeStr"
                    }
                    isStudy -> {
                        chipTitle = "Study schedule"
                        chipColor = Color(0xFF00796B)
                        val endHr = scheduleManager.getStudyEndHour()
                        val endMin = scheduleManager.getStudyEndMin()
                        val timeStr = String.format("%02d:%02d", endHr, endMin)
                        liveCountdownText = "Ends at $timeStr"
                    }
                    isManual -> {
                        chipTitle = "Manual lock"
                        chipColor = Color(0xFFD32F2F)
                        liveCountdownText = "Locked until you unlock it in FocusLock"
                    }
                    limitMins == 0 -> {
                        chipTitle = "App blocked"
                        chipColor = Color(0xFFB71C1C)
                        liveCountdownText = "This app is completely blocked"
                    }
                    limitMins > 0 -> {
                        chipTitle = "Daily limit"
                        chipColor = Color(0xFFF57C00)
                        val usageMins = usageTracker.getTodayUsageInMinutes(blockedPackage)
                        val cal = Calendar.getInstance().apply {
                            set(Calendar.HOUR_OF_DAY, 24)
                            set(Calendar.MINUTE, 0)
                            set(Calendar.SECOND, 0)
                        }
                        val secsToMidnight = ((cal.timeInMillis - now) / 1000).coerceAtLeast(0)
                        val hrs = secsToMidnight / 3600
                        val mins = (secsToMidnight % 3600) / 60
                        liveCountdownText = "Limit resets at midnight (in ${hrs}h ${mins}m)\nUsed $usageMins of $limitMins min today"
                    }
                    else -> {
                        chipTitle = "Restricted"
                        chipColor = Color(0xFFD32F2F)
                        liveCountdownText = reason
                    }
                }

                delay(1000L)
            }
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color(0xFF121212)
    ) {
        Scaffold(
            containerColor = Color.Transparent
        ) { paddingValues ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                // Large App Icon
                if (appIconBitmap != null) {
                    Image(
                        bitmap = appIconBitmap!!,
                        contentDescription = appLabel,
                        modifier = Modifier.size(96.dp)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(96.dp)
                            .background(Color(0xFF2D2D2D), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = appLabel.take(1),
                            fontSize = 40.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                // App Name
                Text(
                    text = appLabel,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Lock Type Chip
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = chipColor)
                ) {
                    Text(
                        text = chipTitle,
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Live Countdown & Sentence Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1E1E1E))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = liveCountdownText,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFFFFB74D),
                            textAlign = TextAlign.Center
                        )
                    }
                }

                // Allowed Right Now Row (hidden for Settings locked)
                if (allowedAppsList.isNotEmpty() && chipTitle != "Settings locked" && reason != "Settings locked") {
                    Spacer(modifier = Modifier.height(24.dp))
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Allowed right now",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.Gray,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(allowedAppsList, key = { it.packageName }) { allowedApp ->
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .clickable { onLaunchApp(allowedApp.packageName) }
                                        .padding(4.dp)
                                ) {
                                    if (allowedApp.iconBitmap != null) {
                                        Image(
                                            bitmap = allowedApp.iconBitmap,
                                            contentDescription = allowedApp.appName,
                                            modifier = Modifier.size(44.dp)
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .size(44.dp)
                                                .background(Color.Gray, CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(allowedApp.appName.take(1), color = Color.White)
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = allowedApp.appName,
                                        fontSize = 10.sp,
                                        color = Color.White,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(32.dp))

                // Primary Action Button
                Button(
                    onClick = onGoHome,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32))
                ) {
                    Text(
                        text = "Go to Home Screen",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        }
    }
}
