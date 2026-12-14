package com.example.fuckoff.ui

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.fuckoff.data.AppUsageInfo
import com.example.fuckoff.data.LockProfile
import com.example.fuckoff.data.LockType
import com.example.fuckoff.data.ProfileMode
import com.example.fuckoff.data.ProtectedApps
import com.example.fuckoff.data.RuleStore
import com.example.fuckoff.data.ScheduleManager
import com.example.fuckoff.data.UsageTracker
import com.example.fuckoff.service.FocusLockAccessibilityService
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()

    val permissionManager = remember { PermissionManager(context) }
    val ruleStore = remember { RuleStore.getInstance(context) }
    val scheduleManager = remember { ScheduleManager.getInstance(context) }
    val usageTracker = remember { UsageTracker(context) }
    val protectedApps = remember { ProtectedApps.getInstance(context) }

    val isServiceRunning by FocusLockAccessibilityService.isRunningState

    var selectedTab by remember { mutableIntStateOf(0) }
    var appsList by remember { mutableStateOf<List<AppUsageInfo>>(emptyList()) }
    var searchQuery by remember { mutableStateOf("") }

    var showResetDialog by remember { mutableStateOf(false) }
    var showPermissionGateDialog by remember { mutableStateOf(false) }
    var pendingLongSessionDuration by remember { mutableIntStateOf(0) }

    var pickerTargetLockType by remember { mutableStateOf<LockType?>(null) }
    var pickerTargetAlwaysAllowed by remember { mutableStateOf(false) }
    var pickerTargetExtraLocked by remember { mutableStateOf(false) }

    var isManualLocked by remember { mutableStateOf(ruleStore.isGloballyLocked()) }
    var isEmergencyPassActive by remember { mutableStateOf(ruleStore.isEmergencyPassActive()) }
    var isScheduleActive by remember { mutableStateOf(scheduleManager.isScheduleActiveNow()) }
    var focusMinsRemaining by remember { mutableIntStateOf(ruleStore.getFocusSessionMinutesRemaining()) }
    var focusSecsRemaining by remember { mutableLongStateOf(ruleStore.getFocusSessionSecondsRemaining()) }
    var passSecsRemaining by remember { mutableLongStateOf(ruleStore.getEmergencyPassSecondsRemaining()) }
    var isAnyLockActive by remember { mutableStateOf(ruleStore.isAnyLockActive(scheduleManager)) }
    var isSystemLocked by remember { mutableStateOf(isManualLocked || isScheduleActive || focusSecsRemaining > 0) }

    var isStrictModeConfigured by remember { mutableStateOf(ruleStore.isStrictModeConfigured()) }
    var isStrictModeActive by remember { mutableStateOf(ruleStore.isStrictModeActive(scheduleManager)) }

    var isBedtimeActive by remember { mutableStateOf(scheduleManager.isBedtimeScheduleEnabled()) }
    var isStudyActive by remember { mutableStateOf(scheduleManager.isStudyScheduleEnabled()) }

    var hasUsageAccess by remember { mutableStateOf(permissionManager.hasUsageStatsPermission()) }
    var hasOverlay by remember { mutableStateOf(permissionManager.hasOverlayPermission()) }
    var hasAccessibility by remember { mutableStateOf(permissionManager.hasAccessibilityPermission()) }
    var isBatteryOptimized by remember { mutableStateOf(permissionManager.isBatteryOptimizationIgnored()) }
    var isDeviceAdmin by remember { mutableStateOf(permissionManager.isDeviceAdminActive()) }

    var missingRequired by remember { mutableStateOf(permissionManager.missingRequired()) }
    var missingRecommended by remember { mutableStateOf(permissionManager.missingRecommended()) }

    fun refreshCheapState() {
        hasUsageAccess = permissionManager.hasUsageStatsPermission()
        hasOverlay = permissionManager.hasOverlayPermission()
        hasAccessibility = permissionManager.hasAccessibilityPermission()
        isBatteryOptimized = permissionManager.isBatteryOptimizationIgnored()
        isDeviceAdmin = permissionManager.isDeviceAdminActive()

        missingRequired = permissionManager.missingRequired()
        missingRecommended = permissionManager.missingRecommended()

        isEmergencyPassActive = ruleStore.isEmergencyPassActive()
        isManualLocked = ruleStore.isGloballyLocked()
        isScheduleActive = scheduleManager.isScheduleActiveNow()
        focusMinsRemaining = ruleStore.getFocusSessionMinutesRemaining()
        focusSecsRemaining = ruleStore.getFocusSessionSecondsRemaining()
        passSecsRemaining = ruleStore.getEmergencyPassSecondsRemaining()
        isAnyLockActive = ruleStore.isAnyLockActive(scheduleManager)
        isSystemLocked = isManualLocked || isScheduleActive || focusSecsRemaining > 0

        isStrictModeConfigured = ruleStore.isStrictModeConfigured()
        isStrictModeActive = ruleStore.isStrictModeActive(scheduleManager)

        isBedtimeActive = scheduleManager.isBedtimeScheduleEnabled()
        isStudyActive = scheduleManager.isStudyScheduleEnabled()
    }

    fun performGatedAction(action: () -> Unit) {
        if (missingRequired.isNotEmpty() || !isServiceRunning) {
            showPermissionGateDialog = true
        } else {
            action()
        }
    }

    fun loadInstalledAppsAsync() {
        coroutineScope.launch {
            if (hasUsageAccess) {
                appsList = usageTracker.getTodayInstalledAppsUsageAsync(ruleStore)
            }
        }
    }

    fun startFocusSessionWithValidation(duration: Int) {
        if (duration > 240) {
            Toast.makeText(context, "Maximum focus session duration is 240 minutes (4 hours)", Toast.LENGTH_SHORT).show()
            return
        }
        performGatedAction {
            if (duration > 120) {
                pendingLongSessionDuration = duration
            } else {
                ruleStore.startFocusSession(duration)
                refreshCheapState()
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshCheapState()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                refreshCheapState()
                delay(1000L)
            }
        }
    }

    LaunchedEffect(selectedTab, lifecycleOwner) {
        if (selectedTab == 1 || selectedTab == 3) {
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (isActive) {
                    if (hasUsageAccess) {
                        appsList = usageTracker.getTodayInstalledAppsUsageAsync(ruleStore)
                    }
                    delay(30_000L)
                }
            }
        }
    }

    if (showPermissionGateDialog) {
        AlertDialog(
            onDismissRequest = { showPermissionGateDialog = false },
            title = { Text("Enable all required permissions first") },
            text = {
                val list = missingRequired.ifEmpty { listOf("Accessibility Service") }
                Text("FocusLock cannot enforce protection until all required permissions are enabled:\n\n• ${list.joinToString("\n• ")}")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showPermissionGateDialog = false
                        selectedTab = 4 // Jump to Permissions tab
                    }
                ) {
                    Text("Fix Permissions", color = Color(0xFF0288D1), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPermissionGateDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text("Confirm Reset All Rules") },
            text = { Text("Are you sure you want to reset all per-app rules and manual global lock? Tightening rules clear immediately; loosening rule changes will apply at midnight.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetDialog = false
                        val success = ruleStore.resetAllRulesAndUnlock(scheduleManager)
                        if (!success) {
                            Toast.makeText(context, "Strict Mode is active", Toast.LENGTH_SHORT).show()
                        }
                        refreshCheapState()
                        loadInstalledAppsAsync()
                    }
                ) {
                    Text("Reset All", color = Color(0xFFD32F2F))
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (pendingLongSessionDuration > 0) {
        AlertDialog(
            onDismissRequest = { pendingLongSessionDuration = 0 },
            title = { Text("Long Focus Session Warning") },
            text = {
                val hours = pendingLongSessionDuration / 60
                Text(
                    if (isStrictModeConfigured)
                        "Strict Mode is enabled. Starting a ${pendingLongSessionDuration}m session will make it impossible to cancel for $hours hours."
                    else
                        "Start a ${pendingLongSessionDuration}m focus session?"
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val duration = pendingLongSessionDuration
                        pendingLongSessionDuration = 0
                        ruleStore.startFocusSession(duration)
                        refreshCheapState()
                    }
                ) {
                    Text("Start Session", color = Color(0xFF2E7D32))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingLongSessionDuration = 0 }) {
                    Text("Cancel")
                }
            }
        )
    }

    // App Picker Modal Dialog
    if (pickerTargetLockType != null || pickerTargetAlwaysAllowed || pickerTargetExtraLocked) {
        val targetType = pickerTargetLockType
        val initialProfile = if (targetType != null) ruleStore.getLockProfile(targetType) else LockProfile()
        val initialSelectedPkgs = when {
            pickerTargetAlwaysAllowed -> ruleStore.getAlwaysAllowed()
            pickerTargetExtraLocked -> ruleStore.getExtraLockedApps()
            targetType != null -> initialProfile.packages
            else -> emptySet()
        }
        val initialMode = initialProfile.mode

        val modalTitle = when {
            pickerTargetAlwaysAllowed -> "Always Allowed Apps"
            pickerTargetExtraLocked -> "Extra Locked Apps"
            else -> "Edit Lock Profile (${targetType?.name})"
        }

        AppPickerModal(
            title = modalTitle,
            isAlwaysAllowedMode = pickerTargetAlwaysAllowed,
            isExtraLockedMode = pickerTargetExtraLocked,
            isLockProfileMode = targetType != null,
            initialMode = initialMode,
            initialSelectedPackages = initialSelectedPkgs,
            allApps = appsList,
            protectedApps = protectedApps,
            onDismiss = {
                pickerTargetLockType = null
                pickerTargetAlwaysAllowed = false
                pickerTargetExtraLocked = false
            },
            onSave = { newMode, newPkgs ->
                val success = when {
                    pickerTargetAlwaysAllowed -> ruleStore.setAlwaysAllowed(newPkgs, scheduleManager)
                    pickerTargetExtraLocked -> ruleStore.setExtraLockedApps(newPkgs, scheduleManager)
                    targetType != null -> ruleStore.setLockProfile(targetType, LockProfile(newMode, newPkgs), scheduleManager)
                    else -> true
                }

                if (!success) {
                    Toast.makeText(context, "Strict Mode is active", Toast.LENGTH_SHORT).show()
                }
                pickerTargetLockType = null
                pickerTargetAlwaysAllowed = false
                pickerTargetExtraLocked = false
                refreshCheapState()
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("FocusLock", fontWeight = FontWeight.Bold)

                        val serviceStatusText = when {
                            !hasAccessibility -> "Service: Not enabled in Settings 🔴"
                            !isServiceRunning -> "Service: Enabled, starting... 🟡"
                            else -> "Service: Active 🟢"
                        }
                        val serviceStatusColor = when {
                            !hasAccessibility -> Color(0xFFFF5252)
                            !isServiceRunning -> Color(0xFFFFD54F)
                            else -> Color(0xFF66BB6A)
                        }

                        Text(
                            text = serviceStatusText,
                            fontSize = 12.sp,
                            color = serviceStatusColor
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                ),
                actions = {
                    val buttonText = when {
                        isEmergencyPassActive -> "PAUSED ⏸"
                        isSystemLocked -> "LOCKED 🔒"
                        else -> "LOCK NOW 🔓"
                    }
                    val buttonColor = when {
                        isEmergencyPassActive -> Color(0xFFF57C00)
                        isSystemLocked -> Color(0xFFD32F2F)
                        else -> Color(0xFF388E3C)
                    }

                    Button(
                        onClick = {
                            if (isEmergencyPassActive) {
                                Toast.makeText(context, "Emergency Pass Active (Locks Paused)", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            if (isSystemLocked) {
                                if (isStrictModeActive) {
                                    Toast.makeText(context, "Strict Mode is active", Toast.LENGTH_SHORT).show()
                                    return@Button
                                }
                                ruleStore.setGloballyLocked(false)
                                ruleStore.stopFocusSession(scheduleManager)
                                refreshCheapState()
                            } else {
                                performGatedAction {
                                    ruleStore.setGloballyLocked(true)
                                    refreshCheapState()
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = buttonColor),
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        Text(buttonText)
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val isProtectionOff = missingRequired.isNotEmpty() || !isServiceRunning
            if (isProtectionOff) {
                val missingList = if (missingRequired.isNotEmpty()) missingRequired.joinToString(", ") else "Accessibility Service inactive"
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFD32F2F))
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Protection is OFF: missing $missingList",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        if (hasAccessibility && !isServiceRunning) {
                            Text(
                                text = "Hint: Toggle FocusLock off and on in Accessibility settings",
                                color = Color.Yellow,
                                fontSize = 11.sp
                            )
                        }
                    }
                    Button(
                        onClick = { selectedTab = 4 },
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text("Fix", color = Color(0xFFD32F2F), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            } else if (missingRecommended.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFF57C00))
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Recommended setup: ${missingRecommended.joinToString(", ")}",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { selectedTab = 4 },
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text("Fix", color = Color(0xFFF57C00), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }

            // ScrollableTabRow prevents tab text crowding
            ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 16.dp) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0; refreshCheapState() }, text = { Text("Focus") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1; refreshCheapState(); loadInstalledAppsAsync() }, text = { Text("App Limits") })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2; refreshCheapState() }, text = { Text("Schedules") })
                Tab(selected = selectedTab == 3, onClick = { selectedTab = 3; refreshCheapState(); loadInstalledAppsAsync() }, text = { Text("Allowed") })
                Tab(selected = selectedTab == 4, onClick = { selectedTab = 4; refreshCheapState() }, text = { Text("Permissions") })
            }

            when (selectedTab) {
                0 -> FocusControlsTab(
                    ruleStore = ruleStore,
                    scheduleManager = scheduleManager,
                    focusSecsRemaining = focusSecsRemaining,
                    passSecsRemaining = passSecsRemaining,
                    isStrictModeConfigured = isStrictModeConfigured,
                    isStrictModeActive = isStrictModeActive,
                    onStartSession = { duration -> startFocusSessionWithValidation(duration) },
                    onEditProfile = { pickerTargetLockType = LockType.FOCUS },
                    onRefresh = { refreshCheapState() }
                )
                1 -> AppRulesTab(
                    appsList = appsList.filter {
                        searchQuery.isEmpty() || it.appName.contains(searchQuery, ignoreCase = true) || it.packageName.contains(searchQuery, ignoreCase = true)
                    },
                    searchQuery = searchQuery,
                    onSearchQueryChange = { searchQuery = it },
                    onSetLimit = { pkg, limit ->
                        val currentLimit = ruleStore.getLimitMinutes(pkg)
                        val isTightening = currentLimit == -1 || (limit >= 0 && limit < currentLimit)

                        if (isTightening) {
                            performGatedAction {
                                val success = ruleStore.setLimitMinutes(pkg, limit, scheduleManager)
                                if (!success) {
                                    Toast.makeText(context, "Strict Mode is active", Toast.LENGTH_SHORT).show()
                                }
                                refreshCheapState()
                                loadInstalledAppsAsync()
                            }
                        } else {
                            val success = ruleStore.setLimitMinutes(pkg, limit, scheduleManager)
                            if (!success) {
                                Toast.makeText(context, "Strict Mode is active", Toast.LENGTH_SHORT).show()
                            }
                            refreshCheapState()
                            loadInstalledAppsAsync()
                        }
                    },
                    onRemoveLimit = { pkg ->
                        val success = ruleStore.removeLimit(pkg, scheduleManager)
                        if (!success) {
                            Toast.makeText(context, "Strict Mode is active", Toast.LENGTH_SHORT).show()
                        }
                        refreshCheapState()
                        loadInstalledAppsAsync()
                    },
                    onCancelPending = { pkg ->
                        ruleStore.cancelPendingLimit(pkg)
                        refreshCheapState()
                        loadInstalledAppsAsync()
                    },
                    onResetAll = {
                        showResetDialog = true
                    },
                    onRefresh = { refreshCheapState(); loadInstalledAppsAsync() }
                )
                2 -> SchedulesTab(
                    scheduleManager = scheduleManager,
                    ruleStore = ruleStore,
                    isBedtimeActive = isBedtimeActive,
                    isStudyActive = isStudyActive,
                    onPerformGatedAction = { action -> performGatedAction(action) },
                    onEditProfile = { lockType -> pickerTargetLockType = lockType },
                    onRefresh = { refreshCheapState() }
                )
                3 -> AlwaysAllowedTab(
                    ruleStore = ruleStore,
                    appsList = appsList,
                    onManageAllowed = { pickerTargetAlwaysAllowed = true },
                    onManageExtraLocked = { pickerTargetExtraLocked = true }
                )
                4 -> PermissionOnboardingTab(
                    hasUsageAccess = hasUsageAccess,
                    hasOverlay = hasOverlay,
                    hasAccessibility = hasAccessibility,
                    isBatteryOptimized = isBatteryOptimized,
                    isDeviceAdmin = isDeviceAdmin,
                    isServiceRunning = isServiceRunning,
                    isAnyLockActive = isAnyLockActive,
                    ruleStore = ruleStore,
                    scheduleManager = scheduleManager,
                    onGrantUsage = { permissionManager.openUsageStatsSettings() },
                    onGrantOverlay = { permissionManager.openOverlaySettings() },
                    onGrantAccessibility = { permissionManager.openAccessibilitySettings() },
                    onGrantBattery = { permissionManager.requestIgnoreBatteryOptimizations() },
                    onGrantAdmin = { permissionManager.openDeviceAdminSettings() },
                    onRefresh = { refreshCheapState() }
                )
            }
        }
    }
}

@Composable
fun FocusControlsTab(
    ruleStore: RuleStore,
    scheduleManager: ScheduleManager,
    focusSecsRemaining: Long,
    passSecsRemaining: Long,
    isStrictModeConfigured: Boolean,
    isStrictModeActive: Boolean,
    onStartSession: (Int) -> Unit,
    onEditProfile: () -> Unit,
    onRefresh: () -> Unit
) {
    val context = LocalContext.current
    var customDurationText by remember { mutableStateOf("30") }
    val emergencyPassesRemaining = ruleStore.getRemainingEmergencyPasses()

    val profile = ruleStore.getLockProfile(LockType.FOCUS)
    val profileSummary = if (profile.mode == ProfileMode.BLOCK_ALL_EXCEPT_ALLOWED) {
        "Blocks everything except ${profile.packages.size} allowed apps"
    } else {
        "Blocks only ${profile.packages.size} selected apps"
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (passSecsRemaining > 0) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF388E3C))
                ) {
                    val mins = passSecsRemaining / 60
                    val secs = passSecsRemaining % 60
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("🆘 Emergency Pass Active", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 16.sp)
                        Text("All locks paused for ${mins}m ${secs}s", color = Color.White, fontSize = 14.sp)
                    }
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp)
                ) {
                    Text(
                        text = "Quick Focus Timers",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Start a time-boxed focus lock. Strict mode prevents cancelling early.",
                        fontSize = 12.sp,
                        color = Color.Gray,
                        modifier = Modifier.padding(top = 2.dp, bottom = 8.dp)
                    )

                    // Apps profile row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color.Black.copy(alpha = 0.2f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = profileSummary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFFFFB74D),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = onEditProfile,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text("Edit Apps", fontSize = 11.sp)
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    if (focusSecsRemaining > 0) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF2E7D32).copy(alpha = 0.2f))
                        ) {
                            val mins = focusSecsRemaining / 60
                            val secs = focusSecsRemaining % 60
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text("Active Focus Session ⏱️", fontWeight = FontWeight.Bold, color = Color(0xFF66BB6A))
                                    Text("${mins}m ${secs}s remaining", fontSize = 14.sp, color = Color.White, fontWeight = FontWeight.Bold)
                                }
                                if (!isStrictModeActive) {
                                    OutlinedButton(onClick = {
                                        val success = ruleStore.stopFocusSession(scheduleManager)
                                        if (!success) {
                                            Toast.makeText(context, "Strict Mode is active", Toast.LENGTH_SHORT).show()
                                        }
                                        onRefresh()
                                    }) {
                                        Text("Stop")
                                    }
                                }
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(onClick = { onStartSession(15) }, modifier = Modifier.weight(1f)) {
                                    Text("15m", fontSize = 12.sp)
                                }
                                Button(onClick = { onStartSession(25) }, modifier = Modifier.weight(1f)) {
                                    Text("25m", fontSize = 12.sp)
                                }
                                Button(onClick = { onStartSession(45) }, modifier = Modifier.weight(1f)) {
                                    Text("45m", fontSize = 12.sp)
                                }
                                Button(onClick = { onStartSession(60) }, modifier = Modifier.weight(1f)) {
                                    Text("60m", fontSize = 12.sp)
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = customDurationText,
                                    onValueChange = { customDurationText = it.filter { char -> char.isDigit() } },
                                    label = { Text("Custom (mins)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f),
                                    singleLine = true
                                )
                                Button(
                                    onClick = {
                                        val duration = customDurationText.toIntOrNull() ?: 30
                                        onStartSession(duration)
                                    },
                                    modifier = Modifier.height(56.dp)
                                ) {
                                    Text("Start Custom")
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Strict Lock Mode 🛡️", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(
                            text = if (isStrictModeActive) "Strict Mode Active! Cannot be disabled during an active focus session or scheduled routine." else "Prevents cancelling timed focus sessions or routines early.",
                            fontSize = 12.sp,
                            color = if (isStrictModeActive) Color(0xFFFF5252) else Color.Gray
                        )
                    }
                    Switch(
                        checked = isStrictModeConfigured,
                        enabled = !isStrictModeActive,
                        onCheckedChange = { targetState ->
                            val success = ruleStore.setStrictModeEnabled(targetState, scheduleManager)
                            if (!success) {
                                Toast.makeText(context, "Strict Mode is active", Toast.LENGTH_SHORT).show()
                            }
                            onRefresh()
                        }
                    )
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp)
                ) {
                    Text("Emergency Pass 🆘", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(
                        "Pause all locks for 5 minutes during an emergency. Maximum 2 passes per day.",
                        fontSize = 12.sp,
                        color = Color.Gray,
                        modifier = Modifier.padding(top = 2.dp, bottom = 12.dp)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Remaining Today: $emergencyPassesRemaining/2",
                            fontWeight = FontWeight.SemiBold,
                            color = if (emergencyPassesRemaining > 0) Color(0xFF388E3C) else Color(0xFFD32F2F)
                        )

                        Button(
                            onClick = {
                                if (ruleStore.useEmergencyPass()) {
                                    Toast.makeText(context, "5-Minute Emergency Pass Activated!", Toast.LENGTH_SHORT).show()
                                    onRefresh()
                                } else {
                                    Toast.makeText(context, "No emergency passes remaining today!", Toast.LENGTH_SHORT).show()
                                }
                            },
                            enabled = emergencyPassesRemaining > 0 && passSecsRemaining <= 0L,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF57C00))
                        ) {
                            Text("Use Pass (5m)")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AppRulesTab(
    appsList: List<AppUsageInfo>,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onSetLimit: (String, Int) -> Unit,
    onRemoveLimit: (String) -> Unit,
    onCancelPending: (String) -> Unit,
    onResetAll: () -> Unit,
    onRefresh: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "App Rules (${appsList.size})",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onResetAll) {
                        Text("Reset All", fontSize = 12.sp)
                    }
                    Button(onClick = onRefresh) {
                        Text("Refresh", fontSize = 12.sp)
                    }
                }
            }
        }

        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = { Text("Search installed apps...") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
        }

        if (appsList.isEmpty()) {
            item {
                Text(
                    text = "No apps found. Try searching another app name or check Usage Stats permission.",
                    color = Color.Gray,
                    modifier = Modifier.padding(vertical = 32.dp)
                )
            }
        }

        items(appsList, key = { it.packageName }) { appInfo ->
            AppRuleItemCard(
                appInfo = appInfo,
                onSetLimit = onSetLimit,
                onRemoveLimit = onRemoveLimit,
                onCancelPending = onCancelPending
            )
        }
    }
}

@Composable
fun SchedulesTab(
    scheduleManager: ScheduleManager,
    ruleStore: RuleStore,
    isBedtimeActive: Boolean,
    isStudyActive: Boolean,
    onPerformGatedAction: (() -> Unit) -> Unit,
    onEditProfile: (LockType) -> Unit,
    onRefresh: () -> Unit
) {
    val context = LocalContext.current

    var bedtimeStartHourText by remember { mutableStateOf(scheduleManager.getBedtimeStartHour().toString()) }
    var bedtimeStartMinText by remember { mutableStateOf(scheduleManager.getBedtimeStartMin().toString().padStart(2, '0')) }
    var bedtimeEndHourText by remember { mutableStateOf(scheduleManager.getBedtimeEndHour().toString()) }
    var bedtimeEndMinText by remember { mutableStateOf(scheduleManager.getBedtimeEndMin().toString().padStart(2, '0')) }

    var studyStartHourText by remember { mutableStateOf(scheduleManager.getStudyStartHour().toString()) }
    var studyStartMinText by remember { mutableStateOf(scheduleManager.getStudyStartMin().toString().padStart(2, '0')) }
    var studyEndHourText by remember { mutableStateOf(scheduleManager.getStudyEndHour().toString()) }
    var studyEndMinText by remember { mutableStateOf(scheduleManager.getStudyEndMin().toString().padStart(2, '0')) }

    val bedtimeProfile = ruleStore.getLockProfile(LockType.BEDTIME)
    val bedtimeSummary = if (bedtimeProfile.mode == ProfileMode.BLOCK_ALL_EXCEPT_ALLOWED) {
        "Blocks everything except ${bedtimeProfile.packages.size} allowed apps"
    } else {
        "Blocks only ${bedtimeProfile.packages.size} selected apps"
    }

    val studyProfile = ruleStore.getLockProfile(LockType.STUDY)
    val studySummary = if (studyProfile.mode == ProfileMode.BLOCK_ALL_EXCEPT_ALLOWED) {
        "Blocks everything except ${studyProfile.packages.size} allowed apps"
    } else {
        "Blocks only ${studyProfile.packages.size} selected apps"
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text("Schedules & Routines 📅", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("Set custom start and end times to automatically lock your phone during specific hours.", color = Color.Gray, fontSize = 13.sp)
        }

        // Bedtime Schedule Card
        item {
            Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Bedtime Lock 🌙", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Text("Custom bedtime schedule", fontSize = 12.sp, color = Color.Gray)
                        }
                        Switch(
                            checked = isBedtimeActive,
                            onCheckedChange = { targetState ->
                                if (targetState) {
                                    onPerformGatedAction {
                                        val success = scheduleManager.setBedtimeScheduleEnabled(true, ruleStore)
                                        if (!success) {
                                            Toast.makeText(context, "Strict Mode is active", Toast.LENGTH_SHORT).show()
                                        }
                                        onRefresh()
                                    }
                                } else {
                                    val success = scheduleManager.setBedtimeScheduleEnabled(false, ruleStore)
                                    if (!success) {
                                        Toast.makeText(context, "Strict Mode is active", Toast.LENGTH_SHORT).show()
                                    }
                                    onRefresh()
                                }
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color.Black.copy(alpha = 0.2f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = bedtimeSummary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFFFFB74D),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = { onEditProfile(LockType.BEDTIME) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text("Edit Apps", fontSize = 11.sp)
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = bedtimeStartHourText,
                            onValueChange = { bedtimeStartHourText = it.filter { c -> c.isDigit() }.take(2) },
                            label = { Text("Start Hr") },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                        Text(":", fontWeight = FontWeight.Bold)
                        OutlinedTextField(
                            value = bedtimeStartMinText,
                            onValueChange = { bedtimeStartMinText = it.filter { c -> c.isDigit() }.take(2) },
                            label = { Text("Start Min") },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                        Text("to", fontWeight = FontWeight.Bold)
                        OutlinedTextField(
                            value = bedtimeEndHourText,
                            onValueChange = { bedtimeEndHourText = it.filter { c -> c.isDigit() }.take(2) },
                            label = { Text("End Hr") },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                        Text(":", fontWeight = FontWeight.Bold)
                        OutlinedTextField(
                            value = bedtimeEndMinText,
                            onValueChange = { bedtimeEndMinText = it.filter { c -> c.isDigit() }.take(2) },
                            label = { Text("End Min") },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Button(
                        onClick = {
                            val sh = bedtimeStartHourText.toIntOrNull() ?: -1
                            val sm = bedtimeStartMinText.toIntOrNull() ?: -1
                            val eh = bedtimeEndHourText.toIntOrNull() ?: -1
                            val em = bedtimeEndMinText.toIntOrNull() ?: -1

                            if (sh !in 0..23 || sm !in 0..59 || eh !in 0..23 || em !in 0..59) {
                                Toast.makeText(context, "Invalid time format (Hour 0-23, Min 0-59)", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            if (sh * 60 + sm == eh * 60 + em) {
                                Toast.makeText(context, "Start and end time can't be the same", Toast.LENGTH_SHORT).show()
                                return@Button
                            }

                            val success = scheduleManager.setBedtimeTime(sh, sm, eh, em, ruleStore)
                            if (!success) {
                                Toast.makeText(context, "Strict Mode is active", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "Bedtime schedule saved!", Toast.LENGTH_SHORT).show()
                            }
                            onRefresh()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Save Bedtime Hours")
                    }
                }
            }
        }

        // Study Schedule Card
        item {
            Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Study Hours 📚", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Text("Custom study schedule", fontSize = 12.sp, color = Color.Gray)
                        }
                        Switch(
                            checked = isStudyActive,
                            onCheckedChange = { targetState ->
                                if (targetState) {
                                    onPerformGatedAction {
                                        val success = scheduleManager.setStudyScheduleEnabled(true, ruleStore)
                                        if (!success) {
                                            Toast.makeText(context, "Strict Mode is active", Toast.LENGTH_SHORT).show()
                                        }
                                        onRefresh()
                                    }
                                } else {
                                    val success = scheduleManager.setStudyScheduleEnabled(false, ruleStore)
                                    if (!success) {
                                        Toast.makeText(context, "Strict Mode is active", Toast.LENGTH_SHORT).show()
                                    }
                                    onRefresh()
                                }
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color.Black.copy(alpha = 0.2f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = studySummary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFFFFB74D),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = { onEditProfile(LockType.STUDY) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text("Edit Apps", fontSize = 11.sp)
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = studyStartHourText,
                            onValueChange = { studyStartHourText = it.filter { c -> c.isDigit() }.take(2) },
                            label = { Text("Start Hr") },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                        Text(":", fontWeight = FontWeight.Bold)
                        OutlinedTextField(
                            value = studyStartMinText,
                            onValueChange = { studyStartMinText = it.filter { c -> c.isDigit() }.take(2) },
                            label = { Text("Start Min") },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                        Text("to", fontWeight = FontWeight.Bold)
                        OutlinedTextField(
                            value = studyEndHourText,
                            onValueChange = { studyEndHourText = it.filter { c -> c.isDigit() }.take(2) },
                            label = { Text("End Hr") },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                        Text(":", fontWeight = FontWeight.Bold)
                        OutlinedTextField(
                            value = studyEndMinText,
                            onValueChange = { studyEndMinText = it.filter { c -> c.isDigit() }.take(2) },
                            label = { Text("End Min") },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Button(
                        onClick = {
                            val sh = studyStartHourText.toIntOrNull() ?: -1
                            val sm = studyStartMinText.toIntOrNull() ?: -1
                            val eh = studyEndHourText.toIntOrNull() ?: -1
                            val em = studyEndMinText.toIntOrNull() ?: -1

                            if (sh !in 0..23 || sm !in 0..59 || eh !in 0..23 || em !in 0..59) {
                                Toast.makeText(context, "Invalid time format (Hour 0-23, Min 0-59)", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            if (sh * 60 + sm == eh * 60 + em) {
                                Toast.makeText(context, "Start and end time can't be the same", Toast.LENGTH_SHORT).show()
                                return@Button
                            }

                            val success = scheduleManager.setStudyTime(sh, sm, eh, em, ruleStore)
                            if (!success) {
                                Toast.makeText(context, "Strict Mode is active", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "Study schedule saved!", Toast.LENGTH_SHORT).show()
                            }
                            onRefresh()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Save Study Hours")
                    }
                }
            }
        }
    }
}

@Composable
fun AlwaysAllowedTab(
    ruleStore: RuleStore,
    appsList: List<AppUsageInfo>,
    onManageAllowed: () -> Unit,
    onManageExtraLocked: () -> Unit
) {
    val alwaysAllowedPkgs = ruleStore.getAlwaysAllowed()
    val alwaysAllowedApps = appsList.filter { alwaysAllowedPkgs.contains(it.packageName) }

    val extraLockedPkgs = ruleStore.getExtraLockedApps()
    val extraLockedApps = appsList.filter { extraLockedPkgs.contains(it.packageName) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text("Always Allowed & Protection 🟢", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                text = "Phone, launcher, keyboard, clock and system UI are always allowed automatically.",
                color = Color.Gray,
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 2.dp, bottom = 4.dp)
            )

            // Settings Lock Note (Requirement 1e)
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFD32F2F).copy(alpha = 0.15f))
            ) {
                Text(
                    text = "🔒 Settings and app installers are locked during any lock. Add Settings to Always allowed to unlock them.",
                    color = Color(0xFFFF8A80),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(12.dp)
                )
            }

            // Custom Always Allowed Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        text = "Custom Always Allowed List (${alwaysAllowedPkgs.size})",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Text(
                        text = "Selected apps will never be blocked by manual lock, focus sessions, bedtime, or study schedules. (Daily per-app limits still apply).",
                        fontSize = 12.sp,
                        color = Color.Gray,
                        modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
                    )
                    Button(
                        onClick = onManageAllowed,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Manage Always Allowed Apps")
                    }
                }
            }
        }

        if (alwaysAllowedApps.isNotEmpty()) {
            items(alwaysAllowedApps, key = { "allowed_" + it.packageName }) { appInfo ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (appInfo.iconBitmap != null) {
                            Image(
                                bitmap = appInfo.iconBitmap,
                                contentDescription = appInfo.appName,
                                modifier = Modifier.size(36.dp)
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .background(Color.Gray, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(appInfo.appName.take(1))
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(appInfo.appName, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(appInfo.packageName, fontSize = 11.sp, color = Color.Gray)
                        }
                        Text("ALWAYS ALLOWED", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = Color(0xFF388E3C))
                    }
                }
            }
        }

        // Extra Locked Apps Section (Requirement 1b)
        item {
            Spacer(modifier = Modifier.height(8.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        text = "Extra Locked Apps (${extraLockedPkgs.size})",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Text(
                        text = "Add phone-specific settings or security tools you discover to be locked alongside default Settings during sessions.",
                        fontSize = 12.sp,
                        color = Color.Gray,
                        modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
                    )
                    Button(
                        onClick = onManageExtraLocked,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD32F2F)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Manage Extra Locked Apps")
                    }
                }
            }
        }

        if (extraLockedApps.isNotEmpty()) {
            items(extraLockedApps, key = { "extra_" + it.packageName }) { appInfo ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (appInfo.iconBitmap != null) {
                            Image(
                                bitmap = appInfo.iconBitmap,
                                contentDescription = appInfo.appName,
                                modifier = Modifier.size(36.dp)
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .background(Color.Gray, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(appInfo.appName.take(1))
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(appInfo.appName, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(appInfo.packageName, fontSize = 11.sp, color = Color.Gray)
                        }
                        Text("EXTRA LOCKED", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = Color(0xFFD32F2F))
                    }
                }
            }
        }
    }
}

@Composable
fun AppPickerModal(
    title: String,
    isAlwaysAllowedMode: Boolean,
    isExtraLockedMode: Boolean = false,
    isLockProfileMode: Boolean = false,
    initialMode: ProfileMode,
    initialSelectedPackages: Set<String>,
    allApps: List<AppUsageInfo>,
    protectedApps: ProtectedApps,
    onDismiss: () -> Unit,
    onSave: (ProfileMode, Set<String>) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedMode by remember(initialMode) { mutableStateOf(initialMode) }
    var selectedPkgs by remember(initialSelectedPackages) { mutableStateOf(initialSelectedPackages.toSet()) }

    val filteredApps = remember(searchQuery, allApps, selectedPkgs, isLockProfileMode) {
        allApps.filter { app ->
            // Hide protected packages from per-lock app pickers (Requirement 1c)
            (!isLockProfileMode || !protectedApps.isProtected(app.packageName)) &&
            (searchQuery.isEmpty() || app.appName.contains(searchQuery, ignoreCase = true) || app.packageName.contains(searchQuery, ignoreCase = true))
        }.sortedWith(
            compareByDescending<AppUsageInfo> { selectedPkgs.contains(it.packageName) }.thenBy { it.appName }
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFF1E1E1E)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Color.White)

                if (isLockProfileMode) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Note: Protected apps (Settings, app stores, installers) are locked automatically and hidden here.",
                        fontSize = 11.sp,
                        color = Color(0xFFFFB74D)
                    )
                }

                if (!isAlwaysAllowedMode && !isExtraLockedMode) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF2D2D2D))
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("Blocking Mode", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 14.sp)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (selectedMode == ProfileMode.BLOCK_ALL_EXCEPT_ALLOWED)
                                        "Blocks all apps EXCEPT selected (Whitelist)"
                                    else
                                        "Blocks ONLY selected apps (Blacklist)",
                                    fontSize = 12.sp,
                                    color = Color(0xFFFFB74D),
                                    modifier = Modifier.weight(1f)
                                )
                                Switch(
                                    checked = selectedMode == ProfileMode.BLOCK_ONLY_SELECTED,
                                    onCheckedChange = { isBlacklist ->
                                        selectedMode = if (isBlacklist) ProfileMode.BLOCK_ONLY_SELECTED else ProfileMode.BLOCK_ALL_EXCEPT_ALLOWED
                                    }
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search apps...", color = Color.Gray) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(12.dp))

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filteredApps, key = { it.packageName }) { appInfo ->
                        val isChecked = selectedPkgs.contains(appInfo.packageName)
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = if (isChecked) Color(0xFF2E7D32).copy(alpha = 0.2f) else Color(0xFF2D2D2D))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (appInfo.iconBitmap != null) {
                                    Image(
                                        bitmap = appInfo.iconBitmap,
                                        contentDescription = appInfo.appName,
                                        modifier = Modifier.size(36.dp)
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .background(Color.Gray, CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(appInfo.appName.take(1), color = Color.White)
                                    }
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(appInfo.appName, fontWeight = FontWeight.Bold, color = Color.White, fontSize = 14.sp)
                                    Text(appInfo.packageName, fontSize = 11.sp, color = Color.Gray)
                                }

                                Checkbox(
                                    checked = isChecked,
                                    onCheckedChange = { checked ->
                                        val newSet = HashSet(selectedPkgs)
                                        if (checked) newSet.add(appInfo.packageName) else newSet.remove(appInfo.packageName)
                                        selectedPkgs = newSet
                                    }
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.padding(end = 8.dp)) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = { onSave(selectedMode, selectedPkgs) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF388E3C))
                    ) {
                        Text("Save (${selectedPkgs.size} selected)")
                    }
                }
            }
        }
    }
}

@Composable
fun PermissionOnboardingTab(
    hasUsageAccess: Boolean,
    hasOverlay: Boolean,
    hasAccessibility: Boolean,
    isBatteryOptimized: Boolean,
    isDeviceAdmin: Boolean,
    isServiceRunning: Boolean,
    isAnyLockActive: Boolean,
    ruleStore: RuleStore,
    scheduleManager: ScheduleManager,
    onGrantUsage: () -> Unit,
    onGrantOverlay: () -> Unit,
    onGrantAccessibility: () -> Unit,
    onGrantBattery: () -> Unit,
    onGrantAdmin: () -> Unit,
    onRefresh: () -> Unit
) {
    val context = LocalContext.current

    fun checkAndLaunchSettings(action: () -> Unit) {
        if (isAnyLockActive && !ruleStore.getAlwaysAllowed().contains("com.android.settings")) {
            Toast.makeText(context, "Settings is locked during sessions", Toast.LENGTH_SHORT).show()
        } else {
            action()
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "Required Permissions Checklist",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Grant all permissions below to ensure FocusLock can monitor screen time, block distraction apps, and prevent unauthorized removal.",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.Gray,
                modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)
            )

            if (hasAccessibility && !isServiceRunning) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFF57C00).copy(alpha = 0.2f))
                ) {
                    Text(
                        text = "Hint: Accessibility is enabled in Settings, but service is not running. Toggle FocusLock off and on in Accessibility settings.",
                        color = Color(0xFFFFD54F),
                        fontSize = 12.sp,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        item {
            PermissionCard(
                title = "1. Usage Stats Access",
                description = "Required to track daily per-app screen time and determine when daily limits are reached.",
                isGranted = hasUsageAccess,
                onGrantClick = { checkAndLaunchSettings(onGrantUsage) }
            )
        }

        item {
            PermissionCard(
                title = "2. Display Over Other Apps (Overlay)",
                description = "Required to launch the block screen immediately when a restricted app opens.",
                isGranted = hasOverlay,
                onGrantClick = { checkAndLaunchSettings(onGrantOverlay) }
            )
        }

        item {
            PermissionCard(
                title = "3. Accessibility Service",
                description = "Required to detect foreground app changes instantly and enforce active focus lock rules.",
                isGranted = hasAccessibility,
                onGrantClick = { checkAndLaunchSettings(onGrantAccessibility) }
            )
        }

        item {
            PermissionCard(
                title = "4. Ignore Battery Optimization",
                description = "Prevents Android OEM battery killers from stopping the FocusLock monitoring service.",
                isGranted = isBatteryOptimized,
                onGrantClick = { checkAndLaunchSettings(onGrantBattery) }
            )
        }

        item {
            PermissionCard(
                title = "5. Device Admin",
                description = "Prevents quick uninstallation of FocusLock during active lock periods.",
                isGranted = isDeviceAdmin,
                onGrantClick = { checkAndLaunchSettings(onGrantAdmin) }
            )
        }

        item {
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = onRefresh,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Refresh Permission Status")
            }
        }
    }
}

@Composable
fun PermissionCard(
    title: String,
    description: String,
    isGranted: Boolean,
    onGrantClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isGranted) Color(0xFF1B5E20).copy(alpha = 0.1f) else Color(0xFFB71C1C).copy(alpha = 0.1f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(
                        color = if (isGranted) Color(0xFF388E3C) else Color(0xFFD32F2F),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (isGranted) "✓" else "!",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
                Text(
                    text = description,
                    fontSize = 12.sp,
                    color = Color.Gray
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            if (!isGranted) {
                Button(
                    onClick = onGrantClick,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0288D1))
                ) {
                    Text("Grant", fontSize = 12.sp)
                }
            } else {
                Text(
                    text = "OK",
                    color = Color(0xFF388E3C),
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(end = 8.dp)
                )
            }
        }
    }
}

@Composable
fun AppRuleItemCard(
    appInfo: AppUsageInfo,
    onSetLimit: (String, Int) -> Unit,
    onRemoveLimit: (String) -> Unit,
    onCancelPending: (String) -> Unit
) {
    var customLimitText by remember { mutableStateOf("") }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (appInfo.iconBitmap != null) {
                    Image(
                        bitmap = appInfo.iconBitmap,
                        contentDescription = appInfo.appName,
                        modifier = Modifier.size(40.dp)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .background(Color.Gray, shape = CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(appInfo.appName.take(1))
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = appInfo.appName,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    Text(
                        text = "Today: ${appInfo.usageMinutes} mins",
                        fontSize = 13.sp,
                        color = Color.Gray
                    )
                }

                val limitText = when (appInfo.limitMinutes) {
                    -1 -> "Unlimited"
                    0 -> "BLOCKED 🚫"
                    else -> "${appInfo.limitMinutes}m limit"
                }

                Text(
                    text = limitText,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = if (appInfo.limitMinutes >= 0) Color(0xFFD32F2F) else Color(0xFF388E3C)
                )
            }

            if (appInfo.pendingLimitMinutes != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFF57C00).copy(alpha = 0.15f), shape = RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val pendingText = if (appInfo.pendingLimitMinutes == -1) "Unlimited" else "${appInfo.pendingLimitMinutes}m limit"
                    Text(
                        text = "Pending: $pendingText at midnight",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFE65100)
                    )
                    TextButton(
                        onClick = { onCancelPending(appInfo.packageName) },
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Text("Cancel", fontSize = 11.sp, color = Color(0xFFD32F2F))
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Button(
                    onClick = { onSetLimit(appInfo.packageName, 0) },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD32F2F)),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(vertical = 4.dp, horizontal = 2.dp)
                ) {
                    Text("Block 0m", fontSize = 11.sp)
                }

                Button(
                    onClick = { onSetLimit(appInfo.packageName, 15) },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1976D2)),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(vertical = 4.dp, horizontal = 2.dp)
                ) {
                    Text("Limit 15m", fontSize = 11.sp)
                }

                Button(
                    onClick = { onSetLimit(appInfo.packageName, 30) },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0288D1)),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(vertical = 4.dp, horizontal = 2.dp)
                ) {
                    Text("Limit 30m", fontSize = 11.sp)
                }

                OutlinedButton(
                    onClick = { onRemoveLimit(appInfo.packageName) },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(vertical = 4.dp, horizontal = 2.dp)
                ) {
                    Text("Reset", fontSize = 11.sp)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = customLimitText,
                    onValueChange = { customLimitText = it.filter { char -> char.isDigit() } },
                    placeholder = { Text("Custom limit (mins)", fontSize = 11.sp) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
                Button(
                    onClick = {
                        val mins = customLimitText.toIntOrNull()
                        if (mins != null && mins >= 0) {
                            onSetLimit(appInfo.packageName, mins)
                            customLimitText = ""
                        }
                    },
                    modifier = Modifier.height(56.dp)
                ) {
                    Text("Set Mins", fontSize = 11.sp)
                }
            }
        }
    }
}
