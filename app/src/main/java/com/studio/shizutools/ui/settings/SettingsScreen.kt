package com.studio.shizutools.ui.settings

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.studio.shizutools.data.backup.BackupManager
import com.studio.shizutools.ui.theme.adaptiveStatusGreen
import com.studio.shizutools.ui.theme.adaptiveStatusRed
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val statusGreen = adaptiveStatusGreen()
    val statusRed = adaptiveStatusRed()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val dryRunPreview by viewModel.dryRunPreview.collectAsStateWithLifecycle()
    val settings = uiState.userSettings
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var showImportJsonDialog by remember { mutableStateOf(false) }
    var importJsonText by remember { mutableStateOf("") }
    var isImportJsonPreview by remember { mutableStateOf(false) }
    var showCustomTimeoutDialog by remember { mutableStateOf(false) }
    var customTimeoutInputText by remember { mutableStateOf("") }
    var showAllHistory by rememberSaveable { mutableStateOf(false) }
    val displayedHistory = remember(uiState.freezeHistoryList, showAllHistory) {
        if (showAllHistory) uiState.freezeHistoryList else uiState.freezeHistoryList.take(10)
    }

    var hasNotificationPermission by remember { mutableStateOf(true) }
    var canPostPromotedNotifications by remember { mutableStateOf(false) }
    var canDrawOverlays by remember { mutableStateOf(true) }

    fun refreshPermissionStates() {
        val nmCompat = NotificationManagerCompat.from(context)
        hasNotificationPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED && nmCompat.areNotificationsEnabled()
        } else {
            nmCompat.areNotificationsEnabled()
        }
        canPostPromotedNotifications = if (Build.VERSION.SDK_INT >= 36) {
            nmCompat.canPostPromotedNotifications()
        } else {
            false
        }
        canDrawOverlays = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(context)
        } else {
            true
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        refreshPermissionStates()
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            viewModel.exportBackupToUri(uri)
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importBackupFromUri(uri)
        }
    }

    BackHandler {
        onNavigateBack()
    }

    // Refresh battery, notification, Live Update, and overlay statuses when returning from system settings
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.loadInitialState()
                refreshPermissionStates()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.loadInitialState()
        refreshPermissionStates()
    }

    LaunchedEffect(uiState.backupMessage) {
        uiState.backupMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBackupMessage()
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Settings",
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                windowInsets = WindowInsets.statusBars.union(
                    WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)
                ),
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                .navigationBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 48.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Background & Battery Optimization (Prevents Force Stop on Phone & Android TV)
            item {
                SectionHeader(title = "Background & Battery Keep-Alive", icon = Icons.Default.BatteryChargingFull)

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Prevent Force Stop / App Killing",
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 15.sp
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Keeps Open App alive in background on Android phones & Android TV so Shizuku and temporary launch countdowns run without interruption.",
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Status Badge
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (uiState.isBatteryOptimizationIgnored) {
                                statusGreen.copy(alpha = 0.15f)
                            } else {
                                statusRed.copy(alpha = 0.15f)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (uiState.isBatteryOptimizationIgnored) Icons.Default.CheckCircle else Icons.Default.Warning,
                                    contentDescription = null,
                                    tint = if (uiState.isBatteryOptimizationIgnored) statusGreen else statusRed,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (uiState.isBatteryOptimizationIgnored) {
                                        "Battery Usage: Unrestricted (Safe from background kill)"
                                    } else {
                                        "Battery Usage: Restricted (System may kill/force-stop)"
                                    },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (uiState.isBatteryOptimizationIgnored) statusGreen else statusRed
                                )
                            }
                        }

                        if (!uiState.isBatteryOptimizationIgnored) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = {
                                    try {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                                            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                                data = Uri.parse("package:${context.packageName}")
                                            }
                                            context.startActivity(intent)
                                        }
                                    } catch (e: Exception) {
                                        try {
                                            val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                            context.startActivity(intent)
                                        } catch (e2: Exception) {
                                            Toast.makeText(context, "Please set Battery to Unrestricted in Device Settings", Toast.LENGTH_LONG).show()
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Allow Unrestricted Background Battery")
                            }
                        }
                    }
                }
            }

            // 2. Backup & Restore Data Section
            item {
                SectionHeader(title = "Backup & Restore Data", icon = Icons.Default.Backup)

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Data Backup & Recovery",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Safeguard your pinned apps list, automation timeouts, custom commands, and freeze history. Easily restore data after clearing or deleting apps.",
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        // Snapshot info
                        uiState.latestBackup?.let { backup ->
                            Spacer(modifier = Modifier.height(10.dp))
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    val backupDateFormatter = remember {
                                        SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())
                                    }
                                    val dateStr = remember(backup.timestamp) {
                                        backupDateFormatter.format(Date(backup.timestamp))
                                    }
                                    Text(
                                        text = "Latest Backup: $dateStr",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "${backup.pinnedCount} pinned apps • ${backup.historyCount} history logs • ${backup.timeoutMinutes}m timeout",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // Backup Actions Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { viewModel.createBackup() },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp),
                                enabled = !uiState.isOperationInProgress
                            ) {
                                if (uiState.isOperationInProgress) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                } else {
                                    Icon(imageVector = Icons.Default.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Backup Now")
                                }
                            }

                            OutlinedButton(
                                onClick = {
                                    if (uiState.latestBackup != null) {
                                        isImportJsonPreview = false
                                        viewModel.requestDryRunPreview()
                                    } else {
                                        Toast.makeText(context, "No backup found yet. Create one first!", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp),
                                enabled = !uiState.isOperationInProgress
                            ) {
                                Icon(imageVector = Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Restore", maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // Secondary actions: Copy JSON, Share & Import
                        @OptIn(ExperimentalLayoutApi::class)
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        val json = BackupManager.getBackupJsonString(context)
                                        if (json != null) {
                                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            val clip = ClipData.newPlainText("OpenAppBackup", json)
                                            clipboard.setPrimaryClip(clip)
                                            Toast.makeText(context, "Backup copied to clipboard!", Toast.LENGTH_SHORT).show()
                                        } else {
                                            Toast.makeText(context, "Please create a backup first", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(imageVector = Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Copy JSON", fontSize = 12.sp, maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            }

                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        val json = BackupManager.getBackupJsonString(context)
                                        if (json != null) {
                                            val sendIntent = Intent().apply {
                                                action = Intent.ACTION_SEND
                                                putExtra(Intent.EXTRA_TEXT, json)
                                                type = "application/json"
                                            }
                                            context.startActivity(Intent.createChooser(sendIntent, "Share Open App Backup"))
                                        } else {
                                            Toast.makeText(context, "Please create a backup first", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(imageVector = Icons.Default.Share, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Share", fontSize = 12.sp, maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            }

                            OutlinedButton(
                                onClick = {
                                    val dateTag = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
                                    exportBackupLauncher.launch("openapp_backup_$dateTag.json")
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("btn_export_backup_file")
                            ) {
                                Text("Export File", fontSize = 12.sp, maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            }

                            OutlinedButton(
                                onClick = {
                                    importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("btn_import_backup_file")
                            ) {
                                Text("Import File", fontSize = 12.sp, maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            }

                            OutlinedButton(
                                onClick = { showImportJsonDialog = true },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Paste JSON", fontSize = 12.sp, maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }

            // 3. Automation Section
            item {
                SectionHeader(title = "Automation", icon = Icons.Default.Timer)

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Auto-Disable Timeout Duration",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                        Text(
                            text = "Duration an app remains unfrozen after temporary launch.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        val presetOptions = listOf(1, 5, 10, 15, 20, 30)
                        val isCustomSelected = settings.timeoutMinutes !in presetOptions

                        @OptIn(ExperimentalLayoutApi::class)
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            presetOptions.forEach { minutes ->
                                FilterChip(
                                    selected = settings.timeoutMinutes == minutes,
                                    onClick = { viewModel.setTimeoutMinutes(minutes) },
                                    label = { Text("${minutes}m") },
                                    modifier = Modifier.testTag("chip_timeout_$minutes")
                                )
                            }

                            FilterChip(
                                selected = isCustomSelected,
                                onClick = {
                                    customTimeoutInputText = settings.timeoutMinutes.toString()
                                    showCustomTimeoutDialog = true
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Tune,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        text = if (isCustomSelected) "${settings.timeoutMinutes}m (Custom)" else "Custom..."
                                    )
                                },
                                modifier = Modifier.testTag("chip_timeout_custom")
                            )
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Auto-disable on Recent Apps Clear",
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp
                                )
                                Text(
                                    text = "Re-freeze app immediately when swiped away from recent tasks.",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = settings.autoDisableOnRecentClear,
                                onCheckedChange = { viewModel.setAutoDisableOnRecentClear(it) },
                                modifier = Modifier.testTag("switch_recent_clear")
                            )
                        }
                    }
                }
            }

            // 4. Notifications Section
            item {
                SectionHeader(title = "Notifications", icon = Icons.Default.Notifications)

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Show Persistent Notification",
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp
                                )
                                Text(
                                    text = "Display countdown controls while an app is temporarily unfrozen.",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = settings.showPersistentNotification,
                                onCheckedChange = { viewModel.setShowPersistentNotification(it) },
                                modifier = Modifier.testTag("switch_notif")
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Notification Permission Status
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (hasNotificationPermission) {
                                statusGreen.copy(alpha = 0.14f)
                            } else {
                                statusRed.copy(alpha = 0.14f)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = if (hasNotificationPermission) Icons.Default.CheckCircle else Icons.Default.Warning,
                                        contentDescription = null,
                                        tint = if (hasNotificationPermission) statusGreen else statusRed,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (hasNotificationPermission) {
                                            "Notifications: Allowed"
                                        } else {
                                            "Notifications: Blocked (Required for timer & Freeze buttons)"
                                        },
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = if (hasNotificationPermission) statusGreen else statusRed
                                    )
                                }
                            }
                        }

                        if (!hasNotificationPermission) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(
                                onClick = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.POST_NOTIFICATIONS
                                        ) != PackageManager.PERMISSION_GRANTED
                                    ) {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        try {
                                            val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                            }
                                            context.startActivity(intent)
                                        } catch (_: ActivityNotFoundException) {
                                            Toast.makeText(context, "Unable to open notification settings", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("btn_request_notifications"),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Enable Notifications Permission")
                            }
                        }

                        // Android 16 (API 36+) Live Updates Promoted Notifications
                        if (Build.VERSION.SDK_INT >= 36) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (canPostPromotedNotifications) {
                                    statusGreen.copy(alpha = 0.14f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (canPostPromotedNotifications) Icons.Default.CheckCircle else Icons.Default.Notifications,
                                        contentDescription = null,
                                        tint = if (canPostPromotedNotifications) statusGreen else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (canPostPromotedNotifications) {
                                            "Android 16 Live Updates: Enabled"
                                        } else {
                                            "Android 16 Live Updates: Disabled"
                                        },
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = if (canPostPromotedNotifications) statusGreen else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = {
                                    try {
                                        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS).apply {
                                            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                        }
                                        context.startActivity(intent)
                                    } catch (_: ActivityNotFoundException) {
                                        Toast.makeText(
                                            context,
                                            "Live Update promotion settings unavailable on this device",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("btn_live_update_settings"),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Configure Android 16 Live Updates")
                            }
                        }
                    }
                }
            }

            // 5. Floating Window Appearance & Customization Studio
            item {
                SectionHeader(title = "Floating Window Appearance", icon = Icons.Default.Layers)

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Overlay Window Permission",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Required to display the floating pinned folder instantly over other apps with zero transition delay.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (canDrawOverlays) {
                                statusGreen.copy(alpha = 0.14f)
                            } else {
                                statusRed.copy(alpha = 0.14f)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (canDrawOverlays) Icons.Default.CheckCircle else Icons.Default.Warning,
                                    contentDescription = null,
                                    tint = if (canDrawOverlays) statusGreen else statusRed,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (canDrawOverlays) {
                                        "Display Over Other Apps: Granted"
                                    } else {
                                        "Display Over Other Apps: Not Granted"
                                    },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (canDrawOverlays) statusGreen else statusRed
                                )
                            }
                        }

                        if (!canDrawOverlays && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(
                                onClick = {
                                    try {
                                        val intent = Intent(
                                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                            Uri.parse("package:${context.packageName}")
                                        )
                                        context.startActivity(intent)
                                    } catch (_: ActivityNotFoundException) {
                                        Toast.makeText(
                                            context,
                                            "Overlay permission settings not available",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("btn_overlay_permission"),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Grant Display Over Other Apps")
                            }
                        }
                    }
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Floating Folder Shortcut",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Pin a home screen shortcut to open your floating pinned apps folder from anywhere.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = {
                                val created = viewModel.createPinnedFolderShortcut()
                                if (created) {
                                    Toast.makeText(
                                        context,
                                        "Pinned Folder shortcut requested",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                } else {
                                    Toast.makeText(
                                        context,
                                        "Pinned shortcuts not supported by launcher",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("btn_pin_folder_shortcut"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.FolderSpecial,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Pin Folder to Home Screen")
                        }
                    }
                }

                FloatingThemeSettingsCard(
                    settings = settings,
                    onPresetSelected = { viewModel.setFloatingThemePreset(it) },
                    onUseDynamicWallpaperChanged = { viewModel.setFloatingUseDynamicWallpaperColor(it) },
                    onCustomBgColorSelected = { viewModel.setFloatingCustomBgColor(it) },
                    onOpacityChanged = { viewModel.setFloatingBgOpacity(it) },
                    onScrimDimChanged = { viewModel.setFloatingScrimDim(it) },
                    onWindowWidthChanged = { viewModel.setFloatingWindowWidth(it) },
                    onMaxHeightChanged = { viewModel.setFloatingMaxHeight(it) },
                    onIconScaleChanged = { viewModel.setFloatingIconScale(it) },
                    onGridColumnsChanged = { viewModel.setFloatingGridColumns(it) },
                    onHeaderTitleChanged = { viewModel.setFloatingHeaderTitle(it) },
                    onShowSubtitleChanged = { viewModel.setFloatingShowSubtitle(it) },
                    onSubtitleTextChanged = { viewModel.setFloatingSubtitleText(it) },
                    onHeaderLayoutChanged = { viewModel.setFloatingHeaderLayout(it) },
                    onCardPaddingChanged = { viewModel.setFloatingCardPadding(it) }
                )
            }

            // 6. General & Preferences
            item {
                SectionHeader(title = "General", icon = Icons.Default.Palette)

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Theme Appearance",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        val themeOptions = listOf("SYSTEM", "DARK", "LIGHT")
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            themeOptions.forEachIndexed { index, mode ->
                                SegmentedButton(
                                    selected = settings.themeMode == mode,
                                    onClick = { viewModel.setThemeMode(mode) },
                                    shape = SegmentedButtonDefaults.itemShape(index = index, count = themeOptions.size)
                                ) {
                                    Text(mode)
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Text(
                            text = "Optimization Profile",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        val profileOptions = listOf(
                            "BALANCED" to "Balanced",
                            "AGGRESSIVE" to "Aggressive",
                            "BATTERY_SAVER" to "Saver"
                        )
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            profileOptions.forEachIndexed { index, (profKey, profLabel) ->
                                SegmentedButton(
                                    selected = settings.optimizationProfile == profKey,
                                    onClick = { viewModel.setOptimizationProfile(profKey) },
                                    shape = SegmentedButtonDefaults.itemShape(index = index, count = profileOptions.size)
                                ) {
                                    Text(
                                        text = profLabel,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = when (settings.optimizationProfile) {
                                "AGGRESSIVE" -> "Force-stops apps via Shizuku before freezing to immediately reclaim RAM."
                                "BATTERY_SAVER" -> "Disables packages cleanly with minimal background overhead."
                                else -> "Standard freeze mode preserving smooth app state restoration."
                            },
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // 6. Freeze History & Log Section
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionHeader(title = "Freeze History Log", icon = Icons.Default.History)

                    if (uiState.freezeHistoryList.isNotEmpty()) {
                        IconButton(onClick = { viewModel.clearFreezeHistory() }) {
                            Icon(imageVector = Icons.Default.DeleteSweep, contentDescription = "Clear History")
                        }
                    }
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = "Save Activity History",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.5.sp
                            )
                            Text(
                                text = "Records freeze, unfreeze, and launch logs. Disable to skip background database writes.",
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.freezeHistoryEnabled,
                            onCheckedChange = { viewModel.setFreezeHistoryEnabled(it) },
                            modifier = Modifier.testTag("switch_freeze_history")
                        )
                    }
                }

                if (uiState.freezeHistoryList.isEmpty()) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (settings.freezeHistoryEnabled) {
                                "No recent freeze activities recorded."
                            } else {
                                "Freeze history recording is disabled."
                            },
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }

            items(
                items = displayedHistory,
                key = { log -> "${log.id}_${log.packageName}_${log.timestamp}" }
            ) { log ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = log.appName,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                            Text(
                                text = "${log.action} • ${log.packageName}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        val timeFormatter = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
                        val dateStr = remember(log.timestamp) { timeFormatter.format(Date(log.timestamp)) }
                        Text(
                            text = dateStr,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (uiState.freezeHistoryList.size > 10) {
                item {
                    TextButton(
                        onClick = { showAllHistory = !showAllHistory },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("btn_toggle_all_history")
                    ) {
                        Text(
                            text = if (showAllHistory) {
                                "Show fewer logs (10)"
                            } else {
                                "Show all (${uiState.freezeHistoryList.size})"
                            },
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // 7. App Version Info
            item {
                Spacer(modifier = Modifier.height(8.dp))
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.Build,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(32.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Open App v${com.studio.shizutools.BuildConfig.VERSION_NAME}",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        Text(
                            text = "High-Performance App Launcher & ADB Freeze Engine",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    // Dry-Run Restore Preview Dialog
    if (dryRunPreview != null) {
        val preview = dryRunPreview!!
        AlertDialog(
            onDismissRequest = { viewModel.clearDryRunPreview() },
            icon = {
                Icon(
                    imageVector = if (preview.isValid) Icons.Default.CheckCircle else Icons.Default.Warning,
                    contentDescription = null,
                    tint = if (preview.isValid) statusGreen else MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(30.dp)
                )
            },
            title = {
                Text(
                    text = if (preview.isValid) "Restore Preview (Dry-Run)" else "Invalid Backup",
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            },
            text = {
                if (preview.isValid) {
                    val previewDateFormatter = remember {
                        SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())
                    }
                    val dateStr = remember(preview.timestamp) {
                        previewDateFormatter.format(Date(preview.timestamp))
                    }
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Backup Snapshot: $dateStr",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "📦 Pinned Apps: ${preview.pinnedAppsCount}",
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp
                                )
                                if (preview.pinnedPackageNames.isNotEmpty()) {
                                    Text(
                                        text = preview.pinnedPackageNames.take(4).joinToString(", ") + if (preview.pinnedPackageNames.size > 4) "..." else "",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "⏱️ Automation Timeout: ${preview.timeoutMinutes}m",
                                    fontSize = 12.sp
                                )
                                Text(
                                    text = "🎨 Floating Theme: ${preview.floatingPreset} (Max ${preview.floatingMaxHeightDp}dp)",
                                    fontSize = 12.sp
                                )
                                Text(
                                    text = "📜 History Logs: ${preview.historyCount} records",
                                    fontSize = 12.sp
                                )
                            }
                        }

                        Text(
                            text = "Are you sure you want to restore these saved apps and settings?",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                } else {
                    Text(
                        text = "Could not preview backup: ${preview.error ?: "Corrupted data"}",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            confirmButton = {
                if (preview.isValid) {
                    Button(
                        onClick = {
                            val isJson = isImportJsonPreview
                            val json = importJsonText
                            viewModel.clearDryRunPreview()
                            if (isJson) {
                                viewModel.restoreFromJson(json.trim())
                                importJsonText = ""
                            } else {
                                viewModel.restoreBackup()
                            }
                        }
                    ) {
                        Text("Confirm Restore")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.clearDryRunPreview() }) {
                    Text(if (preview.isValid) "Cancel" else "Close")
                }
            }
        )
    }

    // Dialog for JSON Import
    if (showImportJsonDialog) {
        AlertDialog(
            onDismissRequest = { showImportJsonDialog = false },
            title = { Text("Import Backup JSON") },
            text = {
                Column {
                    Text(
                        text = "Paste your Open App backup JSON text below. A dry-run preview will verify the file before restoring:",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = importJsonText,
                        onValueChange = { importJsonText = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp),
                        placeholder = { Text("Paste JSON here...") },
                        maxLines = 8
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (importJsonText.isNotBlank()) {
                            showImportJsonDialog = false
                            isImportJsonPreview = true
                            viewModel.requestDryRunPreview(importJsonText.trim())
                        } else {
                            Toast.makeText(context, "Please paste valid JSON", Toast.LENGTH_SHORT).show()
                        }
                    }
                ) {
                    Text("Preview & Restore")
                }
            },
            dismissButton = {
                TextButton(onClick = { showImportJsonDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Dialog for Custom Timeout Input
    if (showCustomTimeoutDialog) {
        AlertDialog(
            onDismissRequest = { showCustomTimeoutDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Default.Timer,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
            },
            title = {
                Text(
                    text = "Custom Auto-Freeze Timeout",
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Enter how many minutes an app should remain unfrozen before returning to frozen state (1 to 720 min):",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = customTimeoutInputText,
                        onValueChange = { input ->
                            if (input.all { it.isDigit() } && input.length <= 3) {
                                customTimeoutInputText = input
                            }
                        },
                        label = { Text("Timeout (Minutes)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth().testTag("input_custom_timeout")
                    )

                    // Quick bump chips
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(25, 45, 60, 90).forEach { bump ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                onClick = { customTimeoutInputText = bump.toString() }
                            ) {
                                Text(
                                    text = "${bump}m",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val parsed = customTimeoutInputText.toIntOrNull()
                        if (parsed != null && parsed in 1..720) {
                            viewModel.setTimeoutMinutes(parsed)
                            showCustomTimeoutDialog = false
                            Toast.makeText(context, "Timeout set to ${parsed}m", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "Please enter a value between 1 and 720 minutes", Toast.LENGTH_SHORT).show()
                        }
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCustomTimeoutDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun SectionHeader(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(vertical = 4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = title,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            color = MaterialTheme.colorScheme.onBackground
        )
    }
}
