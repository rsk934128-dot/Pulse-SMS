package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import android.content.Intent
import com.example.ai.configureAppCheck
import com.example.auth.CurrentActivityHolder
import com.example.auth.findActivity
import com.example.telephony.DeviceAppsHelper
import com.example.telephony.PulseKeepAliveService
import com.example.telephony.SmsNotificationManager
import com.example.telephony.SmsPermissionManager
import com.example.ui.SmsViewModel
import com.example.ui.auth.AuthManager
import com.example.ui.auth.EmailAccountAuthSheet
import com.example.ui.components.AdminPanelSheet
import com.example.ui.components.CallDialerDialog
import com.example.ui.components.CameraQrScannerDialog
import com.example.ui.components.ComposeDialog
import com.example.ui.components.DeviceAppsSheet
import com.example.ui.components.FileManagerSheet
import com.example.ui.components.MultiDeviceDialog
import com.example.ui.components.ProvideSafeTextToolbar
import com.example.ui.components.RemoteCameraBridgeOverlay
import com.example.ui.components.RemoteMicBridgeOverlay
import com.example.ui.components.SmsPermissionRationaleDialog
import com.example.ui.components.WebSyncSheet
import com.example.ui.screens.ChatThreadScreen
import com.example.ui.screens.InboxScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val _notificationThreadAddress = MutableStateFlow<String?>(null)
    val notificationThreadAddress: StateFlow<String?> = _notificationThreadAddress.asStateFlow()

    private val _openWebSyncFromNotification = MutableStateFlow(false)
    val openWebSyncFromNotification: StateFlow<Boolean> = _openWebSyncFromNotification.asStateFlow()

    private val _startRemoteCameraFromNotification = MutableStateFlow<String?>(null)
    val startRemoteCameraFromNotification: StateFlow<String?> = _startRemoteCameraFromNotification.asStateFlow()

    private val _requestScreenMonitorFromNotification = MutableStateFlow(false)
    val requestScreenMonitorFromNotification: StateFlow<Boolean> = _requestScreenMonitorFromNotification.asStateFlow()

    private val _requestScreenControlFromNotification = MutableStateFlow(false)
    val requestScreenControlFromNotification: StateFlow<Boolean> = _requestScreenControlFromNotification.asStateFlow()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        try {
            CurrentActivityHolder.currentActivity = this
            try {
                configureAppCheck(this, intent)
            } catch (t: Throwable) {
                android.util.Log.e("MainActivity", "configureAppCheck notice", t)
            }
            try {
                AuthManager.authenticator.ensureInitialized(this)
            } catch (t: Throwable) {
                android.util.Log.e("MainActivity", "FirebaseAuthenticator init notice", t)
            }
            handleNotificationIntent(intent)
        } catch (t: Throwable) {
            android.util.Log.e("MainActivity", "onCreate init error", t)
        }

        lifecycleScope.launch(Dispatchers.IO) {
            try {
                SmsNotificationManager.createNotificationChannel(this@MainActivity)
            } catch (t: Throwable) {
                android.util.Log.e("MainActivity", "createNotificationChannel notice", t)
            }
        }

        setContent {
            MyApplicationTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    ProvideSafeTextToolbar {
                        SmsAppRoot(
                            notificationThreadAddress = notificationThreadAddress,
                            openWebSyncSignal = openWebSyncFromNotification,
                            onConsumedWebSyncSignal = { _openWebSyncFromNotification.value = false },
                            startRemoteCameraLensSignal = startRemoteCameraFromNotification,
                            onConsumedRemoteCameraSignal = { _startRemoteCameraFromNotification.value = null },
                            requestScreenMonitorSignal = requestScreenMonitorFromNotification,
                            onConsumedScreenMonitorSignal = { _requestScreenMonitorFromNotification.value = false },
                            requestScreenControlSignal = requestScreenControlFromNotification,
                            onConsumedScreenControlSignal = { _requestScreenControlFromNotification.value = false }
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        CurrentActivityHolder.currentActivity = this
        PulseKeepAliveService.setUiForeground(true)
        if (PulseKeepAliveService.isAlwaysActiveEnabled(this)) {
            PulseKeepAliveService.startOrRefresh(this, fromBoot = false)
        }
    }

    override fun onPause() {
        PulseKeepAliveService.setUiForeground(false)
        super.onPause()
    }

    override fun onDestroy() {
        PulseKeepAliveService.setUiForeground(false)
        super.onDestroy()
        if (CurrentActivityHolder.currentActivity === this) {
            CurrentActivityHolder.currentActivity = null
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationIntent(intent)
    }

    private fun handleNotificationIntent(intent: Intent?) {
        val address = intent?.getStringExtra(SmsNotificationManager.EXTRA_THREAD_ADDRESS)
        if (!address.isNullOrBlank()) {
            _notificationThreadAddress.value = address
        }
        if (intent?.getBooleanExtra(SmsNotificationManager.EXTRA_OPEN_WEB_SYNC, false) == true) {
            _openWebSyncFromNotification.value = true
        }
        val camLens = intent?.getStringExtra(PulseKeepAliveService.EXTRA_START_REMOTE_CAMERA_LENS)
        if (!camLens.isNullOrBlank()) {
            _startRemoteCameraFromNotification.value = camLens
        }
        if (intent?.getBooleanExtra(PulseKeepAliveService.EXTRA_REQUEST_SCREEN_MONITOR, false) == true) {
            _requestScreenMonitorFromNotification.value = true
        }
        if (intent?.getBooleanExtra(PulseKeepAliveService.EXTRA_REQUEST_SCREEN_CONTROL, false) == true) {
            _requestScreenControlFromNotification.value = true
        }
    }
}

@Composable
fun SmsAppRoot(
    viewModel: SmsViewModel = viewModel(),
    notificationThreadAddress: StateFlow<String?>? = null,
    openWebSyncSignal: StateFlow<Boolean>? = null,
    onConsumedWebSyncSignal: () -> Unit = {},
    startRemoteCameraLensSignal: StateFlow<String?>? = null,
    onConsumedRemoteCameraSignal: () -> Unit = {},
    requestScreenMonitorSignal: StateFlow<Boolean>? = null,
    onConsumedScreenMonitorSignal: () -> Unit = {},
    requestScreenControlSignal: StateFlow<Boolean>? = null,
    onConsumedScreenControlSignal: () -> Unit = {}
) {
    val context = LocalContext.current
    val activity = remember(context) { (context as? android.app.Activity) ?: context.findActivity() }
    val coroutineScope = rememberCoroutineScope()
    val credentialManager = remember(activity, context) {
        CredentialManager.create(activity ?: context)
    }

    // Auto-open conversation when user taps on Heads-Up SMS notification
    LaunchedEffect(notificationThreadAddress) {
        notificationThreadAddress?.collect { address ->
            if (!address.isNullOrBlank()) {
                viewModel.openThread(address)
            }
        }
    }

    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val totalUnreadCount by viewModel.totalUnreadCount.collectAsStateWithLifecycle()
    val isDefaultSms by viewModel.isDefaultSmsApp.collectAsStateWithLifecycle()
    val isWebConnected by viewModel.isWebConnected.collectAsStateWithLifecycle()
    val syncLogs by viewModel.syncLogs.collectAsStateWithLifecycle()
    val currentLanguage by viewModel.currentLanguage.collectAsStateWithLifecycle()
    val activePairingSessionId by viewModel.activePairingSessionId.collectAsStateWithLifecycle()
    val mirroredNotifications by viewModel.mirroredNotifications.collectAsStateWithLifecycle()
    val latestIncomingWebNotification by viewModel.latestIncomingWebNotification.collectAsStateWithLifecycle()
    val hasNotificationAccess by viewModel.hasNotificationAccess.collectAsStateWithLifecycle()
    val hasPostNotificationPermission by viewModel.hasPostNotificationPermission.collectAsStateWithLifecycle()
    val isRemoteCameraActive by viewModel.isRemoteCameraActive.collectAsStateWithLifecycle()
    val remoteCameraLens by viewModel.remoteCameraLens.collectAsStateWithLifecycle()
    val isRemoteTorchOn by viewModel.isRemoteTorchOn.collectAsStateWithLifecycle()
    val remoteCameraFrameCount by viewModel.remoteCameraFrameCount.collectAsStateWithLifecycle()
    val remoteCameraPendingHdCapture by viewModel.remoteCameraPendingHdCapture.collectAsStateWithLifecycle()
    val remoteCameraPermissionNeeded by viewModel.remoteCameraPermissionNeeded.collectAsStateWithLifecycle()
    val hasCameraPermission by viewModel.hasCameraPermission.collectAsStateWithLifecycle()
    val isScreenMonitorPermissionGranted by viewModel.isScreenMonitorPermissionGranted.collectAsStateWithLifecycle()
    val isScreenMonitorStreaming by viewModel.isScreenMonitorStreaming.collectAsStateWithLifecycle()
    val screenMonitorFrameCount by viewModel.screenMonitorFrameCount.collectAsStateWithLifecycle()
    val screenMonitorQuality by viewModel.screenMonitorQuality.collectAsStateWithLifecycle()
    val screenMonitorPermissionNeeded by viewModel.screenMonitorPermissionNeeded.collectAsStateWithLifecycle()
    val isScreenControlEnabled by viewModel.isScreenControlEnabled.collectAsStateWithLifecycle()
    val screenControlExecutedCount by viewModel.screenControlExecutedCount.collectAsStateWithLifecycle()
    val screenControlPermissionNeeded by viewModel.screenControlPermissionNeeded.collectAsStateWithLifecycle()
    val isRemoteMicActive by viewModel.isRemoteMicActive.collectAsStateWithLifecycle()
    val remoteMicChunkCount by viewModel.remoteMicChunkCount.collectAsStateWithLifecycle()
    val remoteMicPermissionNeeded by viewModel.remoteMicPermissionNeeded.collectAsStateWithLifecycle()
    val hasMicPermission by viewModel.hasMicPermission.collectAsStateWithLifecycle()
    val hasCallLogPermission by viewModel.hasCallLogPermission.collectAsStateWithLifecycle()
    val callLogPermissionNeeded by viewModel.callLogPermissionNeeded.collectAsStateWithLifecycle()
    val syncedCallLogsCount by viewModel.syncedCallLogsCount.collectAsStateWithLifecycle()
    val autoCallRecordingEnabled by viewModel.autoCallRecordingEnabled.collectAsStateWithLifecycle()
    val isCallRecordingNow by viewModel.isCallRecordingNow.collectAsStateWithLifecycle()
    val callRecordingDurationSec by viewModel.callRecordingDurationSec.collectAsStateWithLifecycle()
    val callRecordingTargetNumber by viewModel.callRecordingTargetNumber.collectAsStateWithLifecycle()
    val recordedCallsCount by viewModel.recordedCallsCount.collectAsStateWithLifecycle()
    val pendingOfflineCallRecordingsCount by viewModel.pendingOfflineCallRecordingsCount.collectAsStateWithLifecycle()
    val hasLocationPermission by viewModel.hasLocationPermission.collectAsStateWithLifecycle()
    val isSystemLocationEnabled by viewModel.isSystemLocationEnabled.collectAsStateWithLifecycle()
    val isLiveLocationSharingEnabled by viewModel.isLiveLocationSharingEnabled.collectAsStateWithLifecycle()
    val currentDeviceLocation by viewModel.currentDeviceLocation.collectAsStateWithLifecycle()
    val isRefreshingLocation by viewModel.isRefreshingLocation.collectAsStateWithLifecycle()
    val isDeviceLocationActive = hasLocationPermission && isSystemLocationEnabled && isLiveLocationSharingEnabled
    val callRecorderPermissionNeeded by viewModel.callRecorderPermissionNeeded.collectAsStateWithLifecycle()
    val recentCallNumbers by viewModel.recentCallNumbers.collectAsStateWithLifecycle()
    val isAlwaysActiveEnabled by viewModel.isAlwaysActiveEnabled.collectAsStateWithLifecycle()
    val isKeepAliveServiceRunning by viewModel.isKeepAliveServiceRunning.collectAsStateWithLifecycle()
    val isBatteryOptimizationIgnored by viewModel.isBatteryOptimizationIgnored.collectAsStateWithLifecycle()
    val isBackgroundMicStreaming by viewModel.isBackgroundMicStreaming.collectAsStateWithLifecycle()
    val backgroundMicAudioLevel by viewModel.backgroundMicAudioLevel.collectAsStateWithLifecycle()
    val isBackgroundCameraStreaming by viewModel.isBackgroundCameraStreaming.collectAsStateWithLifecycle()
    val backgroundCameraPreviewJpeg by viewModel.backgroundCameraPreviewJpeg.collectAsStateWithLifecycle()
    val hasCallPhonePermission by viewModel.hasCallPhonePermission.collectAsStateWithLifecycle()
    val callPhonePermissionNeeded by viewModel.callPhonePermissionNeeded.collectAsStateWithLifecycle()
    val dialerContacts by viewModel.dialerContacts.collectAsStateWithLifecycle()
    val dialerRecentCalls by viewModel.dialerRecentCalls.collectAsStateWithLifecycle()
    val dialerSimAccounts by viewModel.dialerSimAccounts.collectAsStateWithLifecycle()
    val pairedSessions by viewModel.pairedSessions.collectAsStateWithLifecycle()
    val connectedPeerDevices by viewModel.connectedPeerDevices.collectAsStateWithLifecycle()
    val currentBatteryStatus by viewModel.currentBatteryStatus.collectAsStateWithLifecycle()
    val fileManagerRoots by viewModel.fileManagerRoots.collectAsStateWithLifecycle()
    val hasCustomFolderAccess by viewModel.hasCustomFolderAccess.collectAsStateWithLifecycle()
    val currentFileRootId by viewModel.currentFileRootId.collectAsStateWithLifecycle()
    val currentFilePath by viewModel.currentFilePath.collectAsStateWithLifecycle()
    val fileBreadcrumbs by viewModel.fileBreadcrumbs.collectAsStateWithLifecycle()
    val fileEntries by viewModel.fileEntries.collectAsStateWithLifecycle()
    val isLoadingFiles by viewModel.isLoadingFiles.collectAsStateWithLifecycle()
    val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()
    val lockedAppPackages by viewModel.lockedAppPackages.collectAsStateWithLifecycle()
    val isLoadingApps by viewModel.isLoadingApps.collectAsStateWithLifecycle()
    val adminConfig by viewModel.adminConfig.collectAsStateWithLifecycle()
    val isAdminActionRunning by viewModel.isAdminActionRunning.collectAsStateWithLifecycle()
    val featureHealth by viewModel.featureHealth.collectAsStateWithLifecycle()

    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val emailAccountSession by viewModel.emailAccountSession.collectAsStateWithLifecycle()
    val isCloudSyncing by viewModel.isCloudSyncing.collectAsStateWithLifecycle()
    val profileAvatar by viewModel.profileAvatar.collectAsStateWithLifecycle()

    val smartReplies by viewModel.smartReplies.collectAsStateWithLifecycle()
    val aiSummary by viewModel.aiSummary.collectAsStateWithLifecycle()
    val aiSafetyReport by viewModel.aiSafetyReport.collectAsStateWithLifecycle()
    val isAiLoading by viewModel.isAiLoading.collectAsStateWithLifecycle()
    val aiErrorMessage by viewModel.aiErrorMessage.collectAsStateWithLifecycle()

    val currentThreadAddress by viewModel.currentThreadAddress.collectAsStateWithLifecycle()
    val activeThreadMessages by viewModel.activeThreadMessages.collectAsStateWithLifecycle()
    val currentConversation by viewModel.currentConversation.collectAsStateWithLifecycle()

    var showCompose by remember { mutableStateOf(false) }
    var showCallDialer by remember { mutableStateOf(false) }
    var dialerInitialNumber by remember { mutableStateOf("") }
    var showWebSync by remember { mutableStateOf(false) }
    var showFileManager by remember { mutableStateOf(false) }
    var showDeviceApps by remember { mutableStateOf(false) }
    var showMultiDevice by remember { mutableStateOf(false) }
    var showAdminPanel by remember { mutableStateOf(false) }
    var showEmailAuthSheet by remember { mutableStateOf(false) }
    var emailAuthInitialMode by remember { mutableStateOf("LOGIN") }
    var showQrScanner by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }

    LaunchedEffect(openWebSyncSignal) {
        openWebSyncSignal?.collect { open ->
            if (open) {
                showWebSync = true
                onConsumedWebSyncSignal()
            }
        }
    }

    LaunchedEffect(startRemoteCameraLensSignal) {
        startRemoteCameraLensSignal?.collect { lens ->
            if (!lens.isNullOrBlank()) {
                viewModel.startRemoteCameraFromMobile(lens)
                onConsumedRemoteCameraSignal()
            }
        }
    }

    LaunchedEffect(requestScreenMonitorSignal) {
        requestScreenMonitorSignal?.collect { shouldRequest ->
            if (shouldRequest) {
                viewModel.requestScreenMonitorPermissionPrompt()
                onConsumedScreenMonitorSignal()
            }
        }
    }

    LaunchedEffect(requestScreenControlSignal) {
        requestScreenControlSignal?.collect { shouldRequest ->
            if (shouldRequest) {
                viewModel.requestScreenControlPermissionPrompt()
                onConsumedScreenControlSignal()
            }
        }
    }

    LaunchedEffect(latestIncomingWebNotification?.id) {
        if (latestIncomingWebNotification != null) {
            delay(6500)
            viewModel.dismissWebNotificationBanner()
        }
    }

    // Stagger silent Auto-Sign-In until after first Compose frame & SurfaceSyncGroup finish
    LaunchedEffect(Unit) {
        withFrameNanos { }
        delay(900)
        AuthManager.attemptAutoSignIn(
            context = activity ?: context,
            credentialManager = credentialManager,
            onAuthSuccess = { },
            onUnauthenticated = { },
            scope = coroutineScope
        )
    }

    val hasSmsPermissions by viewModel.hasSmsPermissions.collectAsStateWithLifecycle()
    var showPermissionRationaleDialog by remember { mutableStateOf(false) }

    // Lifecycle-aware auto-refresh when app resumes from background or device settings
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissionState()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Runtime Permission Launcher for Remote Camera Streaming
    val remoteCameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.onCameraPermissionResultForRemote(granted)
    }

    // On-Demand Runtime Permission Launcher for Remote Microphone Streaming
    val remoteMicPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.onMicPermissionResultForRemote(granted)
    }

    // MediaProjection System Consent Launcher for Live Screen Monitor
    val screenCaptureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        viewModel.onScreenMonitorPermissionResult(result.resultCode, result.data) { _, msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    val launchScreenMonitorConsent: () -> Unit = {
        try {
            val mgr = context.getSystemService(MediaProjectionManager::class.java)
            if (mgr != null) {
                screenCaptureLauncher.launch(mgr.createScreenCaptureIntent())
            } else {
                Toast.makeText(
                    context,
                    if (currentLanguage == "BN") "এই ডিভাইসে স্ক্রিন ক্যাপচার সাপোর্টেড নয়" else "Screen capture is not supported on this device",
                    Toast.LENGTH_SHORT
                ).show()
            }
        } catch (t: Throwable) {
            Toast.makeText(
                context,
                if (currentLanguage == "BN") "স্ক্রিন পারমিশন ডায়ালগ খোলা যায়নি" else "Could not open screen capture prompt",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    // On-Demand Least-Privilege Permission Launcher for Call History Web Sync
    val callLogPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.onCallLogPermissionResult(granted)
        if (granted) {
            Toast.makeText(
                context,
                if (currentLanguage == "BN") "কল হিস্টরি পারমিশন চালু হয়েছে — ওয়েবে সিঙ্ক হচ্ছে!" else "Call log permission granted — syncing to web!",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val onSyncCallLogsOrRequestPermission: () -> Unit = {
        if (hasCallLogPermission) {
            viewModel.syncDeviceCallLogsNow(promptIfMissing = false) { _, msg ->
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
        } else {
            callLogPermissionLauncher.launch(Manifest.permission.READ_CALL_LOG)
        }
    }

    // On-Demand Runtime Permission Launcher for Direct Phone Calling (CALL_PHONE)
    val callPhonePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.onCallPhonePermissionResult(granted) { outcome ->
            Toast.makeText(context, outcome.message, Toast.LENGTH_SHORT).show()
        }
    }

    // On-Demand Least-Privilege Permission Launcher for Call Recording & Coarse Map Location
    val callRecorderPermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        viewModel.onCallRecorderPermissionsResult(results)
        val micOk = results[Manifest.permission.RECORD_AUDIO] == true || hasMicPermission
        val locOk = results[Manifest.permission.ACCESS_COARSE_LOCATION] == true || hasLocationPermission
        if (micOk) {
            Toast.makeText(
                context,
                if (currentLanguage == "BN") {
                    if (locOk) "✅ কল রেকর্ডিং ও লোকেশন ম্যাপ পারমিশন চালু হয়েছে!" else "✅ মাইক্রোফোন চালু হয়েছে!"
                } else {
                    if (locOk) "✅ Call recording & location map permissions granted!" else "✅ Microphone permission granted!"
                },
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val requestCallRecorderAndLocationPermissions: () -> Unit = {
        val perms = buildList {
            add(Manifest.permission.RECORD_AUDIO)
            add(Manifest.permission.READ_PHONE_STATE)
            add(Manifest.permission.READ_CALL_LOG)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
        callRecorderPermissionsLauncher.launch(perms)
    }

    // Dedicated Runtime Permission & System GPS Flow for Device Location Map
    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.onLocationPermissionGrantedResult(
            granted = granted,
            onNeedSystemLocation = {
                Toast.makeText(
                    context,
                    if (currentLanguage == "BN") "ফোনের Location/GPS সুইচ চালু করুন" else "Please turn on device Location (GPS)",
                    Toast.LENGTH_LONG
                ).show()
                viewModel.openSystemLocationSettings()
            }
        )
        if (granted) {
            Toast.makeText(
                context,
                if (currentLanguage == "BN") "📍 লোকেশন চালু হয়েছে — ম্যাপে আপডেট হচ্ছে!" else "📍 Location enabled — updating map!",
                Toast.LENGTH_SHORT
            ).show()
        } else {
            Toast.makeText(
                context,
                if (currentLanguage == "BN") "ম্যাপে ডিভাইস দেখতে লোকেশন পারমিশন প্রয়োজন" else "Location permission is needed to show device on map",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val onTurnOnDeviceLocation: () -> Unit = {
        when {
            !hasLocationPermission -> {
                locationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
            }
            !isSystemLocationEnabled -> {
                Toast.makeText(
                    context,
                    if (currentLanguage == "BN") "ফোনের Location / GPS সুইচ চালু করুন" else "Turn on phone Location / GPS",
                    Toast.LENGTH_LONG
                ).show()
                viewModel.openSystemLocationSettings()
            }
            !isLiveLocationSharingEnabled -> {
                viewModel.toggleLiveLocationSharing(true)
                Toast.makeText(
                    context,
                    if (currentLanguage == "BN") "📍 লাইভ লোকেশন চালু করা হয়েছে!" else "📍 Live location turned ON!",
                    Toast.LENGTH_SHORT
                ).show()
            }
            else -> {
                viewModel.refreshLocationAndPresence(includeFresh = true) { _, msg ->
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    // Play-Policy Compliant SAF Folder & File Pickers for Mobile/Website File Manager
    val folderTreePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        viewModel.onFolderTreeGranted(uri) { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
        }
    }

    val pinnedFilesPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        viewModel.onPinnedFilesSelected(uris) { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
        }
    }

    LaunchedEffect(isRemoteCameraActive, isRemoteMicActive, remoteCameraPermissionNeeded, remoteMicPermissionNeeded) {
        if (isRemoteCameraActive && showQrScanner) {
            showQrScanner = false
        }
        if (isRemoteCameraActive || isRemoteMicActive || remoteCameraPermissionNeeded || remoteMicPermissionNeeded) {
            if (showWebSync) showWebSync = false
            if (showSettings) showSettings = false
        }
    }

    // Runtime Permission Launcher for SMS Read, Receive, Send, and Contacts
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val readGranted = results[Manifest.permission.READ_SMS] == true
        val receiveGranted = results[Manifest.permission.RECEIVE_SMS] == true
        val allGranted = results.values.all { it }

        viewModel.refreshPermissionState()

        if (allGranted || (readGranted && receiveGranted)) {
            Toast.makeText(
                context,
                if (currentLanguage == "BN") "এসএমএস পারমিশন সক্রিয় হয়েছে!" else "SMS permissions granted!",
                Toast.LENGTH_SHORT
            ).show()
        } else {
            // Show educational rationale dialog if denied
            showPermissionRationaleDialog = true
        }
    }

    // Default SMS Role Launcher
    val roleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { _ ->
        viewModel.checkDefaultSmsStatus()
    }

    val onRequestDefaultSms: () -> Unit = {
        val intent = viewModel.getDefaultSmsIntent()
        if (intent != null) {
            try {
                roleLauncher.launch(intent)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    val onRequestPermissions: () -> Unit = {
        permissionLauncher.launch(SmsPermissionManager.getAllRequiredPermissions())
    }

    val onResyncAllFeatures: () -> Unit = {
        viewModel.resyncAllConnectedFeatures { snap ->
            Toast.makeText(
                context,
                if (currentLanguage == "BN") {
                    "🔄 ${snap.readyCount}/${snap.totalCount} প্রোগ্রাম ওয়েবসাইটে রি-সিঙ্ক সম্পন্ন!"
                } else {
                    "🔄 ${snap.readyCount}/${snap.totalCount} programs re-synced to website!"
                },
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val onFixFeature: (String) -> Unit = { featureKey ->
        when (featureKey) {
            "sms" -> onRequestPermissions()
            "notifications" -> viewModel.openNotificationAccessSettings()
            "callLogs" -> onSyncCallLogsOrRequestPermission()
            "callRecorder" -> requestCallRecorderAndLocationPermissions()
            "location" -> onTurnOnDeviceLocation()
            "camera" -> {
                showWebSync = false
                if (!hasCameraPermission) {
                    remoteCameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                } else {
                    viewModel.resyncAllConnectedFeatures()
                }
            }
            "mic" -> {
                showWebSync = false
                if (!hasMicPermission) {
                    remoteMicPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                } else {
                    viewModel.resyncAllConnectedFeatures()
                }
            }
            "screenMonitor" -> {
                if (!isScreenMonitorPermissionGranted) {
                    launchScreenMonitorConsent()
                } else {
                    if (!isScreenMonitorStreaming) {
                        viewModel.resumeScreenMonitor()
                    }
                    viewModel.resyncAllConnectedFeatures()
                }
            }
            "screenControl" -> {
                if (!isScreenControlEnabled) {
                    viewModel.requestScreenControlPermissionPrompt()
                } else {
                    viewModel.resyncAllConnectedFeatures()
                }
            }
            "fileManager" -> {
                try {
                    folderTreePickerLauncher.launch(null)
                } catch (_: Exception) {
                    Toast.makeText(
                        context,
                        if (currentLanguage == "BN") "ফোল্ডার পিকার খুলতে পারেনি" else "Could not open folder picker",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
            "keepAlive" -> {
                if (!isAlwaysActiveEnabled) {
                    viewModel.toggleAlwaysActiveBackground(true)
                }
                if (!isBatteryOptimizationIgnored) {
                    viewModel.openBatteryOptimizationSettings()
                } else {
                    onResyncAllFeatures()
                }
            }
            "apps" -> {
                showWebSync = false
                viewModel.refreshDeviceApps(pushToWeb = true)
                showDeviceApps = true
            }
            else -> onResyncAllFeatures()
        }
    }

    // Auto-prompt essential telephony and SMS permissions only after first frame renders cleanly
    var hasPromptedStartupPermissions by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        delay(450)
        if (!hasPromptedStartupPermissions && !SmsPermissionManager.hasEssentialSmsPermissions(context)) {
            hasPromptedStartupPermissions = true
            onRequestPermissions()
        }
    }

    val activeThread = currentThreadAddress
    if (activeThread != null) {
        ChatThreadScreen(
            conversation = currentConversation,
            messages = activeThreadMessages,
            language = currentLanguage,
            onBack = { viewModel.closeThread() },
            onSendMessage = { recipient, body, simSlot ->
                viewModel.sendMessage(recipient, body, simSlot)
            },
            onDeleteMessage = { id ->
                viewModel.deleteMessage(id, activeThread)
            },
            onDeleteConversation = {
                viewModel.deleteConversation(activeThread)
            },
            smartReplies = smartReplies,
            aiSummary = aiSummary,
            aiSafetyReport = aiSafetyReport,
            isAiLoading = isAiLoading,
            aiErrorMessage = aiErrorMessage,
            onRequestSmartReplies = { viewModel.generateSmartRepliesForThread(activeThreadMessages) },
            onRequestSummary = { viewModel.summarizeThread(activeThreadMessages) },
            onRequestSafetyCheck = { msg -> viewModel.analyzeMessageSafety(msg) },
            onDismissSummary = { viewModel.dismissSummary() },
            onDismissSafetyReport = { viewModel.dismissSafetyReport() },
            onPolishDraft = { draft, tone, callback -> viewModel.polishDraft(draft, tone, callback) },
            onDialNumber = { number ->
                dialerInitialNumber = number
                viewModel.loadDialerSuggestions()
                showCallDialer = true
            }
        )
    } else {
        InboxScreen(
            conversations = conversations,
            selectedCategory = selectedCategory,
            searchQuery = searchQuery,
            totalUnreadCount = totalUnreadCount,
            isDefaultSms = isDefaultSms,
            hasTelephonyPermissions = hasSmsPermissions,
            isWebConnected = isWebConnected,
            language = currentLanguage,
            currentUser = currentUser,
            emailAccountSession = emailAccountSession,
            profileAvatar = profileAvatar,
            activity = activity,
            authScope = coroutineScope,
            onAuthSuccess = {
                Toast.makeText(
                    context,
                    if (currentLanguage == "BN") "গুগল সাইন-ইন সফল হয়েছে! ক্লাউড সিঙ্ক সক্রিয়।" else "Google Sign-In successful! Cloud sync active.",
                    Toast.LENGTH_SHORT
                ).show()
            },
            onAuthError = { errorMsg ->
                Toast.makeText(context, errorMsg, Toast.LENGTH_LONG).show()
            },
            onOpenEmailAuth = { mode ->
                emailAuthInitialMode = mode
                showEmailAuthSheet = true
            },
            onCategorySelected = { viewModel.setCategory(it) },
            onSearchQueryChanged = { viewModel.setSearchQuery(it) },
            onConversationClicked = { viewModel.openThread(it) },
            onTogglePin = { address, isPinned -> viewModel.togglePin(address, isPinned) },
            onToggleArchive = { address, isArchived -> viewModel.toggleArchive(address, isArchived) },
            onDeleteConversation = { viewModel.deleteConversation(it) },
            onOpenCompose = { showCompose = true },
            onOpenDialer = {
                dialerInitialNumber = ""
                viewModel.loadDialerSuggestions()
                showCallDialer = true
            },
            onOpenWebSync = { showWebSync = true },
            onOpenQrScanner = {
                if (isRemoteCameraActive) viewModel.stopRemoteCamera()
                showQrScanner = true
            },
            onConnectToWeb = {
                viewModel.connectToWeb { success, msg ->
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
            },
            connectedDevicesCount = connectedPeerDevices.size,
            pairedScreensCount = pairedSessions.size,
            isLocationActive = isDeviceLocationActive,
            onTurnOnLocation = onTurnOnDeviceLocation,
            hasCustomFolderAccess = hasCustomFolderAccess,
            onOpenFileManager = {
                viewModel.refreshFileManager(pushToWeb = true)
                showFileManager = true
            },
            lockedAppsCount = lockedAppPackages.size,
            onOpenDeviceApps = {
                viewModel.refreshDeviceApps(pushToWeb = true)
                showDeviceApps = true
            },
            onOpenMultiDevice = {
                viewModel.refreshPairedDevicesAndPresence()
                showMultiDevice = true
            },
            isMaintenanceMode = adminConfig.maintenanceMode,
            maintenanceBanner = adminConfig.maintenanceBanner,
            onOpenAdminPanel = {
                viewModel.refreshPairedDevicesAndPresence()
                showAdminPanel = true
            },
            onToggleLanguage = { viewModel.toggleLanguage() },
            onOpenSettings = { showSettings = true },
            onRequestDefaultSms = onRequestDefaultSms,
            onRequestPermissions = onRequestPermissions,
            onOpenRationale = { showPermissionRationaleDialog = true },
            onSyncDeviceSms = { viewModel.syncDeviceSms() },
            featureHealth = featureHealth,
            onFixFeature = onFixFeature,
            onResyncAllFeatures = onResyncAllFeatures,
            isScreenMonitorPermissionGranted = isScreenMonitorPermissionGranted,
            isScreenMonitorStreaming = isScreenMonitorStreaming,
            onToggleScreenMonitor = {
                if (!isScreenMonitorPermissionGranted) {
                    launchScreenMonitorConsent()
                } else {
                    showWebSync = true
                }
            }
        )
    }

    // Educational SMS Permission Rationale Dialog
    if (showPermissionRationaleDialog) {
        SmsPermissionRationaleDialog(
            language = currentLanguage,
            onDismiss = { showPermissionRationaleDialog = false },
            onRequestPermissions = onRequestPermissions
        )
    }

    // Compose SMS Bottom Sheet
    if (showCompose) {
        ComposeDialog(
            language = currentLanguage,
            onSendMessage = { recipient, body, simSlot ->
                viewModel.sendMessage(recipient, body, simSlot)
                viewModel.openThread(recipient)
            },
            onDismiss = { showCompose = false }
        )
    }

    // Web Sync Bridge / SMS Simulator Bottom Sheet
    if (showWebSync) {
        WebSyncSheet(
            isConnected = isWebConnected,
            syncLogs = syncLogs,
            language = currentLanguage,
            activePairingSessionId = activePairingSessionId,
            hasNotificationAccess = hasNotificationAccess,
            hasPostNotificationPermission = hasPostNotificationPermission,
            isRemoteCameraActive = isRemoteCameraActive,
            isRemoteMicActive = isRemoteMicActive,
            hasCallLogPermission = hasCallLogPermission,
            syncedCallLogsCount = syncedCallLogsCount,
            autoCallRecordingEnabled = autoCallRecordingEnabled,
            isCallRecordingNow = isCallRecordingNow,
            callRecordingDurationSec = callRecordingDurationSec,
            callRecordingTargetNumber = callRecordingTargetNumber,
            recordedCallsCount = recordedCallsCount,
            pendingOfflineCallRecordingsCount = pendingOfflineCallRecordingsCount,
            hasLocationPermission = hasLocationPermission,
            isSystemLocationEnabled = isSystemLocationEnabled,
            isLiveLocationSharingEnabled = isLiveLocationSharingEnabled,
            isRefreshingLocation = isRefreshingLocation,
            currentLocationLabel = currentDeviceLocation?.label,
            recentCallNumbers = recentCallNumbers,
            isAlwaysActiveEnabled = isAlwaysActiveEnabled,
            isKeepAliveServiceRunning = isKeepAliveServiceRunning,
            isBatteryOptimizationIgnored = isBatteryOptimizationIgnored,
            mirroredNotifications = mirroredNotifications,
            onToggleConnection = { viewModel.toggleWebConnection() },
            onSimulateIncoming = { sender, body ->
                viewModel.simulateIncomingSms(sender, body)
            },
            onOpenQrScanner = {
                if (isRemoteCameraActive) viewModel.stopRemoteCamera()
                showWebSync = false
                showQrScanner = true
            },
            onConnectToWeb = {
                viewModel.connectToWeb { success, msg ->
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
            },
            onOpenNotificationAccessSettings = {
                viewModel.openNotificationAccessSettings()
            },
            onOpenAppInfoSettings = {
                viewModel.openAppInfoSettings()
            },
            onToggleRemoteCamera = {
                if (isRemoteCameraActive) {
                    viewModel.stopRemoteCamera()
                } else {
                    showWebSync = false
                    if (!hasCameraPermission) {
                        remoteCameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    } else {
                        viewModel.startRemoteCameraFromMobile()
                    }
                }
            },
            onToggleRemoteMic = {
                if (isRemoteMicActive) {
                    viewModel.stopRemoteMic()
                } else {
                    showWebSync = false
                    if (!hasMicPermission) {
                        remoteMicPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    } else {
                        viewModel.startRemoteMicFromMobile()
                    }
                }
            },
            onSyncCallLogsOrRequestPermission = onSyncCallLogsOrRequestPermission,
            onToggleAutoCallRecording = { enabled ->
                if (!viewModel.toggleAutoCallRecording(enabled) && enabled) {
                    requestCallRecorderAndLocationPermissions()
                }
            },
            onStartManualCallRecording = { number ->
                viewModel.startManualCallRecording(targetNumber = number, callType = "MANUAL") { ok, msg ->
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    if (!ok && !hasMicPermission) {
                        requestCallRecorderAndLocationPermissions()
                    }
                }
            },
            onStopManualCallRecording = {
                viewModel.stopManualCallRecording { _, msg ->
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                }
            },
            onRequestCallLocationPermissions = requestCallRecorderAndLocationPermissions,
            onTurnOnLocation = onTurnOnDeviceLocation,
            onToggleLocationSharing = { enabled ->
                viewModel.toggleLiveLocationSharing(enabled)
                Toast.makeText(
                    context,
                    if (enabled) {
                        if (currentLanguage == "BN") "📍 লাইভ লোকেশন শেয়ারিং চালু হয়েছে" else "📍 Live location sharing ON"
                    } else {
                        if (currentLanguage == "BN") "লোকেশন শেয়ারিং বন্ধ রাখা হয়েছে" else "Location sharing paused"
                    },
                    Toast.LENGTH_SHORT
                ).show()
            },
            onRefreshLocation = {
                viewModel.refreshLocationAndPresence(includeFresh = true) { _, msg ->
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
            },
            onToggleAlwaysActiveBackground = { enabled ->
                viewModel.toggleAlwaysActiveBackground(enabled)
            },
            onOpenBatteryOptimizationSettings = {
                viewModel.openBatteryOptimizationSettings()
            },
            onRequestPermissions = onRequestPermissions,
            onSendSimultaneousTestNotification = {
                viewModel.sendSimultaneousTestNotification { _, msg ->
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
            },
            onOpenCallDialer = {
                showWebSync = false
                dialerInitialNumber = ""
                viewModel.loadDialerSuggestions()
                showCallDialer = true
            },
            pairedScreensCount = pairedSessions.size,
            connectedPeerDevicesCount = connectedPeerDevices.size,
            hasCustomFolderAccess = hasCustomFolderAccess,
            onOpenFileManager = {
                showWebSync = false
                viewModel.refreshFileManager(pushToWeb = true)
                showFileManager = true
            },
            onGrantFileFolder = {
                try {
                    folderTreePickerLauncher.launch(null)
                } catch (_: Exception) {
                    Toast.makeText(
                        context,
                        if (currentLanguage == "BN") "ফোল্ডার পিকার খুলতে পারেনি" else "Could not open folder picker",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            },
            installedAppsCount = installedApps.size,
            lockedAppsCount = lockedAppPackages.size,
            onOpenDeviceApps = {
                showWebSync = false
                viewModel.refreshDeviceApps(pushToWeb = true)
                showDeviceApps = true
            },
            onOpenMultiDevice = {
                showWebSync = false
                viewModel.refreshPairedDevicesAndPresence()
                showMultiDevice = true
            },
            onOpenAdminPanel = {
                showWebSync = false
                viewModel.refreshPairedDevicesAndPresence()
                showAdminPanel = true
            },
            featureHealth = featureHealth,
            onFixFeature = onFixFeature,
            onResyncAllFeatures = onResyncAllFeatures,
            isScreenMonitorPermissionGranted = isScreenMonitorPermissionGranted,
            isScreenMonitorStreaming = isScreenMonitorStreaming,
            screenMonitorFrameCount = screenMonitorFrameCount,
            screenMonitorQuality = screenMonitorQuality,
            onStartOrRequestScreenMonitor = {
                if (isScreenMonitorPermissionGranted) {
                    viewModel.resumeScreenMonitor()
                } else {
                    launchScreenMonitorConsent()
                }
            },
            onPauseScreenMonitor = { viewModel.pauseScreenMonitor() },
            onStopScreenMonitor = { viewModel.stopScreenMonitorPermission() },
            onSelectScreenMonitorQuality = { q -> viewModel.setScreenMonitorQuality(q) },
            isScreenControlEnabled = isScreenControlEnabled,
            screenControlExecutedCount = screenControlExecutedCount,
            onOpenScreenControlSettings = { viewModel.openScreenControlSettings() },
            onDismiss = { showWebSync = false }
        )
    }

    // Play-Policy Compliant Device File Manager Sheet
    if (showFileManager) {
        FileManagerSheet(
            language = currentLanguage,
            roots = fileManagerRoots,
            currentRootId = currentFileRootId,
            currentPath = currentFilePath,
            breadcrumbs = fileBreadcrumbs,
            entries = fileEntries,
            hasCustomFolderAccess = hasCustomFolderAccess,
            isLoading = isLoadingFiles,
            onGrantFolder = {
                try {
                    folderTreePickerLauncher.launch(null)
                } catch (_: Exception) {
                    Toast.makeText(
                        context,
                        if (currentLanguage == "BN") "ফোল্ডার পিকার খুলতে পারেনি" else "Could not open folder picker",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            },
            onPickPhotosOrFiles = {
                try {
                    pinnedFilesPickerLauncher.launch(arrayOf("*/*"))
                } catch (_: Exception) {
                    Toast.makeText(
                        context,
                        if (currentLanguage == "BN") "ফাইল পিকার খুলতে পারেনি" else "Could not open file picker",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            },
            onOpenDirectory = { rootId, path ->
                viewModel.refreshFileManager(targetRootId = rootId, targetPath = path, pushToWeb = true)
            },
            onRefresh = {
                viewModel.refreshFileManager(pushToWeb = true)
            },
            onCreateFolder = { folderName ->
                viewModel.createFileFolder(folderName) { ok ->
                    Toast.makeText(
                        context,
                        if (ok) {
                            if (currentLanguage == "BN") "📁 ফোল্ডার তৈরি হয়েছে ও ওয়েবে সিঙ্ক হয়েছে!" else "📁 Folder created & synced to web!"
                        } else {
                            if (currentLanguage == "BN") "ফোল্ডার তৈরি করা যায়নি" else "Could not create folder"
                        },
                        Toast.LENGTH_SHORT
                    ).show()
                }
            },
            onDeleteEntry = { rootId, fileId ->
                viewModel.deleteLocalFileEntry(rootId, fileId) { ok ->
                    Toast.makeText(
                        context,
                        if (ok) {
                            if (currentLanguage == "BN") "🗑️ ফাইল/ফোল্ডার মুছে ফেলা হয়েছে" else "🗑️ Deleted successfully"
                        } else {
                            if (currentLanguage == "BN") "ডিলিট করা যায়নি" else "Could not delete item"
                        },
                        Toast.LENGTH_SHORT
                    ).show()
                }
            },
            onRemoveRoot = { rootId ->
                viewModel.removeFileRoot(rootId)
                Toast.makeText(
                    context,
                    if (currentLanguage == "BN") "ফোল্ডার শেয়ারিং বন্ধ করা হয়েছে" else "Removed shared folder",
                    Toast.LENGTH_SHORT
                ).show()
            },
            onDismiss = { showFileManager = false }
        )
    }

    // Play-Policy Compliant Mobile Apps Viewer & Remote Controller Sheet
    if (showDeviceApps) {
        DeviceAppsSheet(
            language = currentLanguage,
            apps = installedApps,
            lockedPackages = lockedAppPackages,
            isLoading = isLoadingApps,
            onRefreshAndSync = {
                viewModel.refreshDeviceApps(pushToWeb = true)
            },
            onLaunchApp = { pkg ->
                viewModel.launchInstalledApp(pkg) { msg ->
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
            },
            onToggleLock = { pkg, locked ->
                viewModel.toggleAppLock(pkg, locked) { msg ->
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
            },
            onOpenAppSettings = { pkg ->
                viewModel.openInstalledAppSettings(pkg) { msg ->
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
            },
            onOpenStore = { pkg ->
                val res = DeviceAppsHelper.openStorePage(context, pkg)
                Toast.makeText(context, res.message, Toast.LENGTH_SHORT).show()
            },
            onRequestUninstall = { pkg ->
                viewModel.requestUninstallInstalledApp(pkg) { msg ->
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = { showDeviceApps = false }
        )
    }

    // Multi-Device & Multi-Screen Manager Bottom Sheet
    if (showMultiDevice) {
        MultiDeviceDialog(
            language = currentLanguage,
            currentDeviceId = viewModel.currentDeviceId,
            currentBatteryLevel = currentBatteryStatus.first,
            isCurrentCharging = currentBatteryStatus.second,
            activeSessionId = activePairingSessionId,
            pairedSessions = pairedSessions,
            connectedPeerDevices = connectedPeerDevices,
            currentLocation = currentDeviceLocation,
            hasLocationPermission = hasLocationPermission,
            isSystemLocationEnabled = isSystemLocationEnabled,
            isLiveLocationSharingEnabled = isLiveLocationSharingEnabled,
            isRefreshingLocation = isRefreshingLocation,
            onTurnOnLocation = onTurnOnDeviceLocation,
            onToggleLocationSharing = { enabled ->
                viewModel.toggleLiveLocationSharing(enabled)
                Toast.makeText(
                    context,
                    if (enabled) {
                        if (currentLanguage == "BN") "📍 লাইভ লোকেশন চালু হয়েছে" else "📍 Live location ON"
                    } else {
                        if (currentLanguage == "BN") "লোকেশন শেয়ারিং বন্ধ করা হয়েছে" else "Location sharing paused"
                    },
                    Toast.LENGTH_SHORT
                ).show()
            },
            onRefreshLocation = {
                viewModel.refreshLocationAndPresence(includeFresh = true) { _, msg ->
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
            },
            onRefreshDevices = {
                viewModel.refreshPairedDevicesAndPresence()
                Toast.makeText(
                    context,
                    if (currentLanguage == "BN") "🔄 ডিভাইস তালিকা আপডেট করা হয়েছে" else "🔄 Device list refreshed",
                    Toast.LENGTH_SHORT
                ).show()
            },
            onOpenQrScanner = {
                if (isRemoteCameraActive) viewModel.stopRemoteCamera()
                showMultiDevice = false
                showQrScanner = true
            },
            onOneClickConnect = {
                viewModel.connectToWeb { _, msg ->
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
            },
            onPairWithCode = { code ->
                viewModel.pairWithManualCode(code) { _, msg ->
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
            },
            onSwitchPrimarySession = { sessionId ->
                viewModel.switchActivePairingSession(sessionId)
                Toast.makeText(
                    context,
                    if (currentLanguage == "BN") "✅ প্রাইমারি স্ক্রিন পরিবর্তন করা হয়েছে" else "✅ Switched primary screen",
                    Toast.LENGTH_SHORT
                ).show()
            },
            onRemoveSession = { sessionId ->
                viewModel.removePairedSession(sessionId)
                Toast.makeText(
                    context,
                    if (currentLanguage == "BN") "🔌 সেশন বিচ্ছিন্ন করা হয়েছে" else "🔌 Session disconnected",
                    Toast.LENGTH_SHORT
                ).show()
            },
            onRemoteDialPeer = { targetSessionId, phoneNumber ->
                viewModel.sendRemoteDialToPeerDevice(targetSessionId, phoneNumber) { _, msg ->
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
            },
            onRemoteSmsPeer = { targetSessionId, recipient, body ->
                viewModel.sendRemoteSmsViaPeerDevice(targetSessionId, recipient, body) { _, msg ->
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
            },
            onPingPeerDevice = { targetSessionId, deviceName ->
                viewModel.pingPeerDevice(targetSessionId, deviceName) { _, msg ->
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = { showMultiDevice = false }
        )
    }

    // Call Dialer Pad Bottom Sheet
    if (showCallDialer) {
        CallDialerDialog(
            initialNumber = dialerInitialNumber,
            language = currentLanguage,
            hasCallPhonePermission = hasCallPhonePermission,
            contacts = dialerContacts,
            recentCalls = dialerRecentCalls,
            simAccounts = dialerSimAccounts,
            onCall = { number, simSlot, openDialerOnly ->
                showCallDialer = false
                viewModel.dialPhoneNumber(
                    phoneNumber = number,
                    simSlotIndex = simSlot,
                    openDialerOnly = openDialerOnly
                ) { outcome ->
                    Toast.makeText(context, outcome.message, Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = { showCallDialer = false }
        )
    }

    // Camera QR Code Scanner Dialog (Instant Screen Pairing)
    if (showQrScanner) {
        val hostComponentActivity = (activity as? ComponentActivity)
            ?: (context.findActivity() as? ComponentActivity)
            ?: (CurrentActivityHolder.currentActivity as? ComponentActivity)
        CameraQrScannerDialog(
            activity = hostComponentActivity,
            language = currentLanguage,
            onPairingSuccess = { sessionId, deviceName ->
                viewModel.onQrPairingCompleted(sessionId, deviceName)
                Toast.makeText(
                    context,
                    if (currentLanguage == "BN") "🎉 এক চান্সে ওয়েব স্ক্রিন কানেক্টেড হয়েছে! ($deviceName)"
                    else "🎉 Web screen connected in 1 shot! ($deviceName)",
                    Toast.LENGTH_LONG
                ).show()
            },
            onDismiss = { showQrScanner = false }
        )
    }

    // Settings Bottom Sheet
    if (showSettings) {
        val hostActivity = activity ?: context.findActivity() ?: CurrentActivityHolder.currentActivity
        SettingsScreen(
            activity = hostActivity,
            actionScope = coroutineScope,
            isDefaultSms = isDefaultSms,
            hasTelephonyPermissions = hasSmsPermissions,
            hasNotificationAccess = hasNotificationAccess,
            hasCallLogPermission = hasCallLogPermission,
            isAlwaysActiveEnabled = isAlwaysActiveEnabled,
            isKeepAliveServiceRunning = isKeepAliveServiceRunning,
            isBatteryOptimizationIgnored = isBatteryOptimizationIgnored,
            language = currentLanguage,
            currentUser = currentUser,
            emailAccountSession = emailAccountSession,
            isCloudSyncing = isCloudSyncing,
            profileAvatar = profileAvatar,
            onSelectPresetAvatar = { viewModel.selectPresetAvatar(it) },
            onSaveCustomAvatarUri = { uri, callback -> viewModel.saveCustomAvatarFromUri(uri, callback) },
            onResetAvatar = { viewModel.resetProfileAvatar() },
            onToggleLanguage = { viewModel.toggleLanguage() },
            onRequestDefaultSms = onRequestDefaultSms,
            onRequestPermissions = onRequestPermissions,
            onRequestCallLogSync = onSyncCallLogsOrRequestPermission,
            onToggleAlwaysActiveBackground = { enabled -> viewModel.toggleAlwaysActiveBackground(enabled) },
            onOpenBatteryOptimizationSettings = { viewModel.openBatteryOptimizationSettings() },
            onTriggerCloudSync = { viewModel.triggerCloudSyncNow() },
            onSignOut = {
                val targetContext = hostActivity ?: context
                AuthManager.signOut(
                    context = targetContext,
                    credentialManager = credentialManager,
                    onSignOutComplete = {
                        viewModel.logoutEmailAccount()
                        Toast.makeText(
                            context,
                            if (currentLanguage == "BN") "সাইন-আউট হয়েছে। এখন যেকোনো নতুন অ্যাকাউন্ট দিয়ে লগইন করতে পারবেন।" else "Signed out. You can now sign in with any account.",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    scope = coroutineScope
                )
            },
            onEmailSignOut = {
                viewModel.logoutEmailAccount()
                Toast.makeText(
                    context,
                    if (currentLanguage == "BN") "জিমেইল অ্যাকাউন্ট থেকে সাইন-আউট সম্পন্ন।" else "Signed out of Gmail account.",
                    Toast.LENGTH_SHORT
                ).show()
            },
            onOpenEmailAuth = { mode ->
                showSettings = false
                emailAuthInitialMode = mode
                showEmailAuthSheet = true
            },
            onAuthSuccess = {
                Toast.makeText(
                    context,
                    if (currentLanguage == "BN") "গুগল সাইন-ইন সফল হয়েছে! ক্লাউড সিঙ্ক সক্রিয়।" else "Google Sign-In successful! Cloud sync active.",
                    Toast.LENGTH_SHORT
                ).show()
            },
            onAuthError = { errorMsg: String ->
                Toast.makeText(context, errorMsg, Toast.LENGTH_LONG).show()
            },
            onOpenQrScanner = {
                if (isRemoteCameraActive) viewModel.stopRemoteCamera()
                showSettings = false
                showQrScanner = true
            },
            onOpenWebSync = {
                showSettings = false
                showWebSync = true
            },
            onOpenNotificationAccessSettings = {
                viewModel.openNotificationAccessSettings()
            },
            onOpenAppInfoSettings = {
                viewModel.openAppInfoSettings()
            },
            onSendSimultaneousTestNotification = {
                viewModel.sendSimultaneousTestNotification { _, msg ->
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
            },
            onOpenAdminPanel = {
                showSettings = false
                viewModel.refreshPairedDevicesAndPresence()
                showAdminPanel = true
            },
            onDismiss = { showSettings = false }
        )
    }

    // Unified Admin Control Panel Bottom Sheet
    if (showAdminPanel) {
        AdminPanelSheet(
            language = currentLanguage,
            adminEmail = currentUser?.email ?: emailAccountSession?.email ?: adminConfig.adminEmail,
            activeSessionId = activePairingSessionId,
            adminConfig = adminConfig,
            isAdminActionRunning = isAdminActionRunning,
            connectedPeerDevices = connectedPeerDevices,
            pairedSessions = pairedSessions,
            totalConversationsCount = conversations.size,
            totalUnreadCount = totalUnreadCount,
            syncedCallLogsCount = syncedCallLogsCount,
            recordedCallsCount = recordedCallsCount,
            installedAppsCount = installedApps.size,
            lockedAppsCount = lockedAppPackages.size,
            fileRootsCount = fileManagerRoots.size,
            mirroredNotificationsCount = mirroredNotifications.size,
            isDefaultSms = isDefaultSms,
            hasSmsPermissions = hasSmsPermissions,
            hasNotificationAccess = hasNotificationAccess,
            hasCallLogPermission = hasCallLogPermission,
            isDeviceLocationActive = isDeviceLocationActive,
            isKeepAliveServiceRunning = isKeepAliveServiceRunning,
            isBatteryOptimizationIgnored = isBatteryOptimizationIgnored,
            syncLogs = syncLogs,
            onUpdatePolicy = { transform ->
                viewModel.updateAdminPolicyConfig(transform) { _, msg ->
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
            },
            onSendBroadcast = { title, body ->
                viewModel.broadcastAdminMessageToAll(title, body) { _, msg ->
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
            },
            onSwitchPrimarySession = { sid ->
                viewModel.switchActivePairingSession(sid)
                Toast.makeText(
                    context,
                    if (currentLanguage == "BN") "✅ প্রাইমারি ডিভাইস পরিবর্তন হয়েছে" else "✅ Primary device switched",
                    Toast.LENGTH_SHORT
                ).show()
            },
            onPingDevice = { sid, devName ->
                viewModel.pingPeerDevice(sid, devName) { _, msg ->
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
            },
            onForceDisconnectDevice = { sid, did, devName ->
                viewModel.forceDisconnectDeviceFromAdmin(sid, did, devName) { _, msg ->
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
            },
            onRefreshAllTelemetry = {
                viewModel.refreshAllAdminTelemetry { _, msg ->
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
            },
            onClearLogs = {
                viewModel.clearSyncLogs()
                Toast.makeText(
                    context,
                    if (currentLanguage == "BN") "🧹 অডিট লগ পরিষ্কার করা হয়েছে" else "🧹 Audit logs cleared",
                    Toast.LENGTH_SHORT
                ).show()
            },
            onOpenMultiDevice = {
                showAdminPanel = false
                viewModel.refreshPairedDevicesAndPresence()
                showMultiDevice = true
            },
            onOpenFileManager = {
                showAdminPanel = false
                viewModel.refreshFileManager(pushToWeb = true)
                showFileManager = true
            },
            onOpenDeviceApps = {
                showAdminPanel = false
                viewModel.refreshDeviceApps(pushToWeb = true)
                showDeviceApps = true
            },
            onOpenWebSync = {
                showAdminPanel = false
                showWebSync = true
            },
            onDismiss = { showAdminPanel = false }
        )
    }

    if (showEmailAuthSheet) {
        EmailAccountAuthSheet(
            language = currentLanguage,
            initialMode = emailAuthInitialMode,
            onAuthSuccess = { session, isSignUp ->
                showEmailAuthSheet = false
                viewModel.logEmailAccountAuth(session.email, isSignUp)
                Toast.makeText(
                    context,
                    if (isSignUp) {
                        if (currentLanguage == "BN") "✨ ${session.email} অ্যাকাউন্ট সফলভাবে তৈরি হয়েছে!" else "✨ Account created for ${session.email}"
                    } else {
                        if (currentLanguage == "BN") "✅ ${session.email} দিয়ে লগইন সফল!" else "✅ Signed in as ${session.email}"
                    },
                    Toast.LENGTH_SHORT
                ).show()
            },
            onDismiss = { showEmailAuthSheet = false }
        )
    }

    // Live In-App Heads-Up Banner whenever a mirrored Web notification arrives
    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = latestIncomingWebNotification != null,
            enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            latestIncomingWebNotification?.let { notif ->
                Card(
                    onClick = {
                        viewModel.dismissWebNotificationBanner()
                        showWebSync = true
                    },
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.NotificationsActive,
                                contentDescription = null,
                                tint = Color(0xFF38BDF8),
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "🌐 ${notif.title}",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    maxLines = 1
                                )
                                if (notif.body.isNotBlank()) {
                                    Text(
                                        text = notif.body,
                                        color = Color(0xFFCBD5E1),
                                        fontSize = 12.sp,
                                        maxLines = 2
                                    )
                                }
                            }
                        }
                        IconButton(onClick = { viewModel.dismissWebNotificationBanner() }) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Dismiss notification banner",
                                tint = Color(0xFF94A3B8)
                            )
                        }
                    }
                }
            }
        }
    }

    val hostCameraActivity = (activity as? ComponentActivity)
        ?: (context.findActivity() as? ComponentActivity)
        ?: (CurrentActivityHolder.currentActivity as? ComponentActivity)
    RemoteCameraBridgeOverlay(
        activity = hostCameraActivity,
        isActive = isRemoteCameraActive,
        lens = remoteCameraLens,
        isTorchOn = isRemoteTorchOn,
        frameCount = remoteCameraFrameCount,
        pendingHdCapture = remoteCameraPendingHdCapture,
        permissionNeeded = remoteCameraPermissionNeeded,
        hasCameraPermission = hasCameraPermission,
        isServiceOwningCameraStream = isBackgroundCameraStreaming,
        externalPreviewJpeg = backgroundCameraPreviewJpeg,
        language = currentLanguage,
        onRequestCameraPermission = {
            remoteCameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        },
        onDismissPermissionPrompt = { viewModel.dismissRemoteCameraPermissionPrompt() },
        onSwitchLens = { viewModel.switchRemoteCameraLens() },
        onToggleTorch = { viewModel.toggleRemoteCameraTorch() },
        onStopCamera = { viewModel.stopRemoteCamera() },
        onFrameCaptured = { base64Jpeg, w, h, isHd ->
            viewModel.onRemoteCameraFrameCaptured(base64Jpeg, w, h, isHd)
        },
        onHardwareError = { err ->
            viewModel.onRemoteCameraHardwareError(err)
            Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
        }
    )

    RemoteMicBridgeOverlay(
        isActive = isRemoteMicActive,
        chunkCount = remoteMicChunkCount,
        permissionNeeded = remoteMicPermissionNeeded,
        hasMicPermission = hasMicPermission,
        isCameraOverlayVisible = isRemoteCameraActive,
        isServiceOwningMicStream = isBackgroundMicStreaming || isKeepAliveServiceRunning,
        externalAudioLevel = backgroundMicAudioLevel,
        language = currentLanguage,
        onRequestMicPermission = {
            remoteMicPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        },
        onDismissPermissionPrompt = { viewModel.dismissRemoteMicPermissionPrompt() },
        onStopMic = { viewModel.stopRemoteMic() },
        onAudioChunkCaptured = { base64Pcm, sampleRate, audioLevel ->
            viewModel.onRemoteMicChunkCaptured(base64Pcm, sampleRate, audioLevel)
        },
        onHardwareError = { err ->
            viewModel.onRemoteMicHardwareError(err)
            Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
        }
    )

    if (callLogPermissionNeeded) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissCallLogPermissionPrompt() },
            title = {
                Text(
                    text = if (currentLanguage == "BN") "📞 কল হিস্টরি পারমিশন দিন" else "📞 Allow Call History Access",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = if (currentLanguage == "BN") {
                        "ওয়েবসাইট থেকে ফোনের ইনকামিং, আউটগোয়িং ও মিসড কল হিস্টরি দেখার জন্য কল লগ (READ_CALL_LOG) পারমিশন প্রয়োজন।"
                    } else {
                        "Call Log permission is required to view incoming, outgoing, and missed calls on your paired website."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.dismissCallLogPermissionPrompt()
                        callLogPermissionLauncher.launch(Manifest.permission.READ_CALL_LOG)
                    }
                ) {
                    Text(if (currentLanguage == "BN") "অনুমতি দিন" else "Allow Call Log")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissCallLogPermissionPrompt() }) {
                    Text(if (currentLanguage == "BN") "পরে" else "Later")
                }
            }
        )
    }

    if (callRecorderPermissionNeeded) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissCallRecorderPermissionPrompt() },
            title = {
                Text(
                    text = if (currentLanguage == "BN") "🎙️ কল রেকর্ডিং ও ম্যাপ পারমিশন দিন" else "🎙️ Call Recorder & Map Permissions",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = if (currentLanguage == "BN") {
                        "কল রেকর্ড করে নাম্বার ও লোকেশন ম্যাপসহ ওয়েবসাইটে পাঠানোর জন্য মাইক্রোফোন (RECORD_AUDIO), কল স্টেট (READ_PHONE_STATE) ও লোকেশন (ACCESS_COARSE_LOCATION) পারমিশন প্রয়োজন।"
                    } else {
                        "Microphone, Phone State, and Coarse Location permissions are needed to record calls and map them to phone numbers on the website."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.dismissCallRecorderPermissionPrompt()
                        requestCallRecorderAndLocationPermissions()
                    }
                ) {
                    Text(if (currentLanguage == "BN") "অনুমতি দিন" else "Allow")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissCallRecorderPermissionPrompt() }) {
                    Text(if (currentLanguage == "BN") "পরে" else "Later")
                }
            }
        )
    }

    if (callPhonePermissionNeeded) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissCallPhonePermissionPrompt() },
            title = {
                Text(
                    text = if (currentLanguage == "BN") "📞 সরাসরি কল করার পারমিশন দিন" else "📞 Allow Direct Phone Calls",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = if (currentLanguage == "BN") {
                        "অ্যাপ ও ওয়েবসাইট থেকে সরাসরি কল ডায়াল করার জন্য CALL_PHONE পারমিশন দিন, অথবা সিস্টেম ডায়ালার ব্যবহার করুন।"
                    } else {
                        "Grant CALL_PHONE permission to place direct calls from the app and website, or open the system dialer."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        callPhonePermissionLauncher.launch(Manifest.permission.CALL_PHONE)
                    }
                ) {
                    Text(if (currentLanguage == "BN") "পারমিশন দিন" else "Allow Calling")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        viewModel.onCallPhonePermissionResult(false) { outcome ->
                            Toast.makeText(context, outcome.message, Toast.LENGTH_SHORT).show()
                        }
                    }
                ) {
                    Text(if (currentLanguage == "BN") "সিস্টেম ডায়ালার" else "System Dialer")
                }
            }
        )
    }

    if (screenMonitorPermissionNeeded) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissScreenMonitorPermissionPrompt() },
            title = {
                Text(
                    text = if (currentLanguage == "BN") "🖥️ স্ক্রিন মনিটর পারমিশন দিন" else "🖥️ Allow Screen Monitor Access",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = if (currentLanguage == "BN") {
                        "আপনার পেয়ার করা ওয়েবসাইট থেকে ফোনের স্ক্রিন লাইভ দেখার জন্য স্ক্রিন ক্যাপচার (Screen Monitor) পারমিশন অন করুন। একবার পারমিশন দিলে ওয়েবসাইট থেকে যেকোনো সময় স্ক্রিন দেখা, পজ করা বা HD স্ক্রিনশট নেওয়া যাবে।"
                    } else {
                        "Enable Screen Capture permission so your paired website can view this device screen live, pause anytime, or capture HD screenshots."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.dismissScreenMonitorPermissionPrompt()
                        launchScreenMonitorConsent()
                    }
                ) {
                    Text(if (currentLanguage == "BN") "🖥️ স্ক্রিন মনিটর পারমিশন অন করুন" else "🖥️ Enable Screen Monitor")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissScreenMonitorPermissionPrompt() }) {
                    Text(if (currentLanguage == "BN") "পরে" else "Later")
                }
            }
        )
    }

    if (screenControlPermissionNeeded) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissScreenControlPermissionPrompt() },
            title = {
                Text(
                    text = if (currentLanguage == "BN") "🎮 রিমোট স্ক্রিন কন্ট্রোল চালু করুন" else "🎮 Enable Remote Screen Control",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = if (currentLanguage == "BN") {
                        "ওয়েবসাইট থেকে মোবাইলের স্ক্রিনে টাচ, সোয়াইপ, ব্যাক/হোম এবং টেক্সট ইনপুট নিয়ন্ত্রণ করতে Accessibility Settings → 'Pulse SMS Screen Control' অন করুন।"
                    } else {
                        "Turn on Accessibility Settings → 'Pulse SMS Screen Control' so your paired website can tap, swipe, navigate (Back/Home/Recents), and type on this phone."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.openScreenControlSettings()
                    }
                ) {
                    Text(if (currentLanguage == "BN") "🎮 কন্ট্রোল সেটিংস খুলুন" else "🎮 Open Control Settings")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissScreenControlPermissionPrompt() }) {
                    Text(if (currentLanguage == "BN") "পরে" else "Later")
                }
            }
        )
    }
}
