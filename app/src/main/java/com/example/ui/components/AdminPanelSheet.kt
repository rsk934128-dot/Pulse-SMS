package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.repository.AdminPanelConfig
import com.example.data.repository.ConnectedPeerDevice
import com.example.data.repository.PairedSessionRecord
import com.example.data.repository.QrPairingManager
import com.example.data.repository.WebSyncEvent
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminPanelSheet(
    language: String,
    adminEmail: String,
    activeSessionId: String?,
    adminConfig: AdminPanelConfig,
    isAdminActionRunning: Boolean,
    connectedPeerDevices: List<ConnectedPeerDevice>,
    pairedSessions: List<PairedSessionRecord>,
    totalConversationsCount: Int,
    totalUnreadCount: Int,
    syncedCallLogsCount: Int,
    recordedCallsCount: Int,
    installedAppsCount: Int,
    lockedAppsCount: Int,
    fileRootsCount: Int,
    mirroredNotificationsCount: Int,
    isDefaultSms: Boolean,
    hasSmsPermissions: Boolean,
    hasNotificationAccess: Boolean,
    hasCallLogPermission: Boolean,
    isDeviceLocationActive: Boolean,
    isKeepAliveServiceRunning: Boolean,
    isBatteryOptimizationIgnored: Boolean,
    syncLogs: List<WebSyncEvent>,
    onUpdatePolicy: ((AdminPanelConfig) -> AdminPanelConfig) -> Unit,
    onSendBroadcast: (title: String, body: String) -> Unit,
    onSwitchPrimarySession: (String) -> Unit,
    onPingDevice: (sessionId: String, deviceName: String) -> Unit,
    onForceDisconnectDevice: (sessionId: String, deviceId: String?, deviceName: String) -> Unit,
    onRefreshAllTelemetry: () -> Unit,
    onClearLogs: () -> Unit,
    onOpenMultiDevice: () -> Unit,
    onOpenFileManager: () -> Unit,
    onOpenDeviceApps: () -> Unit,
    onOpenWebSync: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isBn = language == "BN"
    var selectedTab by remember { mutableStateOf("OVERVIEW") } // OVERVIEW, DEVICES, POLICY, LOGS
    var broadcastTitle by remember { mutableStateOf("") }
    var broadcastBody by remember { mutableStateOf("") }
    var maintenanceDraft by remember(adminConfig.maintenanceBanner) {
        mutableStateOf(adminConfig.maintenanceBanner)
    }
    var logFilter by remember { mutableStateOf("ALL") }
    var deviceFilter by remember { mutableStateOf("ALL") } // ALL, PAIRED, UNPAIRED, ONLINE

    val combinedFleet = remember(connectedPeerDevices, pairedSessions) {
        val seenSids = mutableSetOf<String>()
        val result = mutableListOf<ConnectedPeerDevice>()
        connectedPeerDevices.forEach { dev ->
            seenSids.add(dev.sessionId)
            result.add(dev)
        }
        pairedSessions.forEach { sess ->
            if (!seenSids.contains(sess.sessionId)) {
                result.add(
                    ConnectedPeerDevice(
                        deviceId = "",
                        deviceName = sess.deviceName,
                        sessionId = sess.sessionId,
                        platform = "WEB/ANDROID",
                        batteryLevel = -1,
                        isCharging = false,
                        isOnline = sess.isPrimary,
                        appVersion = "1.0",
                        updatedAtMs = sess.connectedAtMs,
                        isPaired = true
                    )
                )
            }
        }
        result
    }

    val totalInstalledCount = remember(combinedFleet) {
        combinedFleet
            .map { dev -> dev.deviceId.takeIf { it.isNotBlank() } ?: dev.sessionId }
            .distinct()
            .size
    }
    val pairedDevicesCount = remember(combinedFleet) {
        combinedFleet
            .filter { it.isPaired || !it.sessionId.startsWith("pulse_pair_dev_") }
            .map { dev -> dev.deviceId.takeIf { it.isNotBlank() } ?: dev.sessionId }
            .distinct()
            .size
    }
    val onlineCount = remember(connectedPeerDevices) { connectedPeerDevices.count { it.isOnline } }
    val gpsCount = remember(connectedPeerDevices) {
        connectedPeerDevices.count { it.latitude != null && it.longitude != null }
    }
    val totalDevicesCount = totalInstalledCount

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        ProvideSafeTextToolbar {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp)
        ) {
            // Hero Command Center Header Card
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
                border = BorderStroke(
                    1.dp,
                    if (adminConfig.maintenanceMode) Color(0xFFF59E0B).copy(alpha = 0.6f)
                    else Color(0xFF38BDF8).copy(alpha = 0.35f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color(0xFFF59E0B).copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AdminPanelSettings,
                                    contentDescription = if (isBn) "অ্যাডমিন প্যানেল" else "Admin Panel",
                                    tint = Color(0xFFFBBF24),
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                val effectiveAdminEmail = adminEmail.ifBlank { adminConfig.adminEmail }
                                val isVerifiedAdmin = QrPairingManager.isAuthorizedAdminEmail(effectiveAdminEmail)
                                Text(
                                    text = if (isBn) "অ্যাডমিন কন্ট্রোল প্যানেল" else "Admin Command Center",
                                    color = Color.White,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 16.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = effectiveAdminEmail,
                                        color = Color(0xFF94A3B8),
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (isVerifiedAdmin) {
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = Color(0xFFF59E0B).copy(alpha = 0.22f)
                                        ) {
                                            Text(
                                                text = if (isBn) "✓ অ্যাডমিন" else "✓ ADMIN",
                                                color = Color(0xFFFCD34D),
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = if (isBn) {
                                        "অনুমোদিত: ${QrPairingManager.AUTHORIZED_ADMIN_EMAILS.joinToString(" · ")}"
                                    } else {
                                        "Admins: ${QrPairingManager.AUTHORIZED_ADMIN_EMAILS.joinToString(" · ")}"
                                    },
                                    color = Color(0xFF64748B),
                                    fontSize = 9.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = onRefreshAllTelemetry,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("admin_refresh_all_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = if (isBn) "সব রিফ্রেশ" else "Refresh All",
                                    tint = Color(0xFF38BDF8)
                                )
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("admin_close_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = if (isBn) "বন্ধ করুন" else "Close",
                                    tint = Color(0xFFCBD5E1)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (adminConfig.maintenanceMode) Color(0xFFF59E0B).copy(alpha = 0.22f)
                            else Color(0xFF10B981).copy(alpha = 0.2f)
                        ) {
                            Text(
                                text = if (adminConfig.maintenanceMode) {
                                    if (isBn) "🟠 মেইনটেন্যান্স মোড" else "🟠 Maintenance Mode"
                                } else {
                                    if (isBn) "🟢 সিস্টেম সক্রিয়" else "🟢 System Healthy"
                                },
                                color = if (adminConfig.maintenanceMode) Color(0xFFFCD34D) else Color(0xFF6EE7B7),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Color.White.copy(alpha = 0.08f)
                        ) {
                            Text(
                                text = if (isBn) "📲 মোট ইনস্টল: $totalDevicesCount · 🟢 অনলাইন: $onlineCount" else "📲 Installs: $totalDevicesCount · 🟢 Online: $onlineCount",
                                color = Color(0xFFE2E8F0),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            if (isAdminActionRunning) {
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Scrollable Navigation Tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    Triple("OVERVIEW", if (isBn) "ওভারভিউ" else "Overview", "admin_tab_overview"),
                    Triple("DEVICES", if (isBn) "ইনস্টলড মোবাইল ($totalDevicesCount)" else "Installs ($totalDevicesCount)", "admin_tab_devices"),
                    Triple("POLICY", if (isBn) "ব্রডকাস্ট ও পলিসি" else "Broadcast & Policy", "admin_tab_policy"),
                    Triple("LOGS", if (isBn) "অডিট লগ (${syncLogs.size})" else "Audit Logs (${syncLogs.size})", "admin_tab_logs")
                ).forEach { (key, label, tag) ->
                    FilterChip(
                        selected = selectedTab == key,
                        onClick = { selectedTab = key },
                        label = { Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag(tag)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            when (selectedTab) {
                "OVERVIEW" -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 470.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AdminKpiCard(
                                title = if (isBn) "মোট অ্যাপ ইনস্টল" else "Total App Installs",
                                value = "$totalDevicesCount",
                                subtitle = if (isBn) "🟢 অনলাইন: $onlineCount · 🔗 পেয়ার্ড: $pairedDevicesCount · 📍 GPS: $gpsCount" else "🟢 $onlineCount On · 🔗 $pairedDevicesCount Paired · 📍 $gpsCount GPS",
                                icon = Icons.Default.Devices,
                                accentColor = Color(0xFF059669),
                                modifier = Modifier.weight(1f)
                            )
                            AdminKpiCard(
                                title = if (isBn) "মেসেজ ও আনরিড" else "Inbox & Unread",
                                value = "$totalConversationsCount",
                                subtitle = if (isBn) "📩 আনরিড: $totalUnreadCount টি" else "📩 Unread: $totalUnreadCount",
                                icon = Icons.Default.Chat,
                                accentColor = Color(0xFF0284C7),
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AdminKpiCard(
                                title = if (isBn) "কল ও রেকর্ডিং" else "Calls & Recs",
                                value = "$syncedCallLogsCount",
                                subtitle = if (isBn) "🎙️ রেকর্ড: $recordedCallsCount টি" else "🎙️ Recs: $recordedCallsCount",
                                icon = Icons.Default.Call,
                                accentColor = Color(0xFF7C3AED),
                                modifier = Modifier.weight(1f)
                            )
                            AdminKpiCard(
                                title = if (isBn) "অ্যাপ ও ফাইল" else "Apps & Files",
                                value = "$installedAppsCount",
                                subtitle = if (isBn) "🔒 $lockedAppsCount · 📁 $fileRootsCount · 🔔 $mirroredNotificationsCount" else "🔒 $lockedAppsCount · 📁 $fileRootsCount · 🔔 $mirroredNotificationsCount",
                                icon = Icons.Default.Apps,
                                accentColor = Color(0xFFD97706),
                                modifier = Modifier.weight(1f)
                            )
                        }

                        // Quick Control Modules Card
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = if (isBn) "⚡ দ্রুত অ্যাডমিন শর্টকাট" else "⚡ Quick Admin Modules",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = onOpenMultiDevice,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("admin_jump_multi_device")
                                    ) {
                                        Icon(Icons.Default.LocationOn, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(if (isBn) "ডিভাইস ও ম্যাপ" else "Fleet & Map", fontSize = 11.5.sp, maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = onOpenDeviceApps,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("admin_jump_apps")
                                    ) {
                                        Icon(Icons.Default.Apps, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(if (isBn) "অ্যাপস কন্ট্রোল" else "Apps Control", fontSize = 11.5.sp, maxLines = 1)
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = onOpenFileManager,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("admin_jump_files")
                                    ) {
                                        Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(if (isBn) "ফাইল ম্যানেজার" else "File Manager", fontSize = 11.5.sp, maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = onOpenWebSync,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("admin_jump_web_sync")
                                    ) {
                                        Icon(Icons.Default.Cable, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(if (isBn) "ওয়েব সিঙ্ক ব্রিজ" else "Web Sync", fontSize = 11.5.sp, maxLines = 1)
                                    }
                                }
                            }
                        }

                        // System Health & Compliance Checklist
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = if (isBn) "🩺 সিস্টেম হেলথ ডায়াগনস্টিকস" else "🩺 System Health Diagnostics",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                val checks = listOf(
                                    Pair(if (isBn) "ডিফল্ট SMS অ্যাপ" else "Default SMS Handler", isDefaultSms),
                                    Pair(if (isBn) "টেলিফোনি পারমিশন" else "SMS & Telephony", hasSmsPermissions),
                                    Pair(if (isBn) "নোটিফিকেশন অ্যাক্সেস" else "Notification Sync Access", hasNotificationAccess),
                                    Pair(if (isBn) "কল লগ সিঙ্ক" else "Call Log Sync Access", hasCallLogPermission),
                                    Pair(if (isBn) "লাইভ GPS লোকেশন" else "Live GPS Sharing", isDeviceLocationActive),
                                    Pair(if (isBn) "২৪/৭ ব্যাকগ্রাউন্ড সার্ভিস" else "24/7 Keep-Alive Service", isKeepAliveServiceRunning),
                                    Pair(if (isBn) "ব্যাটারি আনরেস্ট্রিক্টেড" else "Unrestricted Battery", isBatteryOptimizationIgnored)
                                )
                                checks.forEachIndexed { idx, (label, ok) ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(label, fontSize = 12.sp)
                                        Icon(
                                            imageVector = if (ok) Icons.Default.CheckCircle else Icons.Default.Warning,
                                            contentDescription = null,
                                            tint = if (ok) Color(0xFF059669) else Color(0xFFD97706),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    if (idx < checks.lastIndex) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                                    }
                                }
                            }
                        }
                    }
                }

                "DEVICES" -> {
                    val installDateFmt = remember { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()) }
                    val filteredFleet = remember(combinedFleet, deviceFilter) {
                        combinedFleet.filter { dev ->
                            val isDevPaired = dev.isPaired || !dev.sessionId.startsWith("pulse_pair_dev_")
                            when (deviceFilter) {
                                "PAIRED" -> isDevPaired
                                "UNPAIRED" -> !isDevPaired
                                "ONLINE" -> dev.isOnline
                                else -> true
                            }
                        }
                    }

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                "ALL" to (if (isBn) "সব ($totalDevicesCount)" else "All ($totalDevicesCount)"),
                                "ONLINE" to (if (isBn) "🟢 অনলাইন ($onlineCount)" else "🟢 Online ($onlineCount)"),
                                "PAIRED" to (if (isBn) "🔗 পেয়ার্ড ($pairedDevicesCount)" else "🔗 Paired ($pairedDevicesCount)"),
                                "UNPAIRED" to (if (isBn) "📲 শুধু ইনস্টল" else "📲 Unpaired")
                            ).forEach { (key, label) ->
                                FilterChip(
                                    selected = deviceFilter == key,
                                    onClick = { deviceFilter = key },
                                    label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }

                        if (filteredFleet.isEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(Icons.Default.Devices, contentDescription = null, modifier = Modifier.size(40.dp), tint = MaterialTheme.colorScheme.primary)
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = if (isBn) "এই ফিল্টারে কোনো মোবাইল পাওয়া যায়নি" else "No installed devices in this filter",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp
                                    )
                                }
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 420.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                contentPadding = PaddingValues(bottom = 8.dp)
                            ) {
                                items(filteredFleet, key = { "${it.sessionId}_${it.deviceId}" }) { dev ->
                                    val isPrimary = dev.sessionId == activeSessionId
                                    val isDevPaired = dev.isPaired || !dev.sessionId.startsWith("pulse_pair_dev_")
                                    val installedLabel = if (dev.firstInstalledAtMs > 0L) {
                                        installDateFmt.format(Date(dev.firstInstalledAtMs))
                                    } else null
                                    Card(
                                        shape = RoundedCornerShape(16.dp),
                                        colors = CardDefaults.cardColors(
                                            containerColor = if (isPrimary) Color(0xFF059669).copy(alpha = 0.1f)
                                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                                        ),
                                        border = if (isPrimary) BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.5f)) else null,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "${if (dev.isOnline) "🟢" else "⚫"} ${dev.deviceName}",
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 14.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = buildString {
                                                            append(if (isDevPaired) (if (isBn) "🔗 পেয়ার্ড" else "🔗 Paired") else (if (isBn) "📲 ইনস্টলড" else "📲 Installed"))
                                                            if (dev.appVersion.isNotBlank()) append(" · v${dev.appVersion}")
                                                            if (dev.osVersion.isNotBlank()) append(" · ${dev.osVersion}")
                                                        },
                                                        fontSize = 10.5.sp,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = buildString {
                                                            if (dev.deviceId.isNotBlank()) append("ID: ${dev.deviceId}")
                                                            if (installedLabel != null) {
                                                                if (isNotEmpty()) append(" · ")
                                                                append(if (isBn) "ইনস্টল: $installedLabel" else "Installed: $installedLabel")
                                                            }
                                                        }.ifBlank { dev.sessionId },
                                                        fontFamily = FontFamily.Monospace,
                                                        fontSize = 10.sp,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                if (dev.batteryLevel >= 0) {
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Icon(
                                                            imageVector = if (dev.isCharging) Icons.Default.BatteryChargingFull else Icons.Default.BatteryStd,
                                                            contentDescription = null,
                                                            tint = if (dev.batteryLevel < 20) Color(0xFFDC2626) else Color(0xFF059669),
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                        Text("${dev.batteryLevel}%", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                                    }
                                                }
                                            }

                                            if (!dev.locationLabel.isNullOrBlank()) {
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(
                                                    text = "📍 ${dev.locationLabel}",
                                                    fontSize = 11.sp,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }

                                        Spacer(modifier = Modifier.height(8.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            if (!isPrimary) {
                                                OutlinedButton(
                                                    onClick = { onSwitchPrimarySession(dev.sessionId) },
                                                    shape = RoundedCornerShape(10.dp),
                                                    modifier = Modifier.heightIn(min = 48.dp)
                                                ) {
                                                    Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(15.dp))
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(if (isBn) "সুইচ" else "Switch", fontSize = 11.sp)
                                                }
                                            }
                                            OutlinedButton(
                                                onClick = { onPingDevice(dev.sessionId, dev.deviceName) },
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 48.dp)
                                            ) {
                                                Icon(Icons.Default.NotificationsActive, contentDescription = null, modifier = Modifier.size(15.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(if (isBn) "পিং" else "Ping", fontSize = 11.sp)
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    onForceDisconnectDevice(
                                                        dev.sessionId,
                                                        dev.deviceId.takeIf { it.isNotBlank() },
                                                        dev.deviceName
                                                    )
                                                },
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFDC2626)),
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) {
                                                Icon(Icons.Default.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(15.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(if (isBn) "ডিসকানেক্ট" else "Kick", fontSize = 11.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            "POLICY" -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 470.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Broadcast Card
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Campaign, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (isBn) "📢 সব ডিভাইসে গ্লোবাল ব্রডকাস্ট" else "📢 Global Device Broadcast",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp
                                    )
                                }

                                OutlinedTextField(
                                    value = broadcastTitle,
                                    onValueChange = { broadcastTitle = it },
                                    label = { Text(if (isBn) "ঘোষণার শিরোনাম" else "Broadcast Title") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("admin_broadcast_title_input")
                                )
                                OutlinedTextField(
                                    value = broadcastBody,
                                    onValueChange = { broadcastBody = it },
                                    label = { Text(if (isBn) "সব ডিভাইসের জন্য বার্তা" else "Message for all paired devices") },
                                    minLines = 2,
                                    maxLines = 4,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("admin_broadcast_body_input")
                                )

                                Button(
                                    onClick = {
                                        onSendBroadcast(broadcastTitle, broadcastBody)
                                        if (broadcastTitle.isNotBlank() && broadcastBody.isNotBlank()) {
                                            broadcastTitle = ""
                                            broadcastBody = ""
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("admin_send_broadcast_btn")
                                ) {
                                    Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (isBn) "সব ডিভাইসে পাঠান" else "Broadcast to All Devices", fontWeight = FontWeight.Bold)
                                }

                                if (adminConfig.lastBroadcastTitle.isNotBlank()) {
                                    Text(
                                        text = if (isBn) "সর্বশেষ: ${adminConfig.lastBroadcastTitle}" else "Last: ${adminConfig.lastBroadcastTitle}",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        // Remote Policy Switches Card
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Security, contentDescription = null, tint = Color(0xFFD97706))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (isBn) "🛡️ রিমোট সিকিউরিটি ও পলিসি" else "🛡️ Remote Policies & Controls",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp
                                    )
                                }

                                AdminPolicySwitchRow(
                                    title = if (isBn) "📷 রিমোট লাইভ ক্যামেরা অনুমতি" else "📷 Allow Remote Live Camera",
                                    subtitle = if (isBn) "বন্ধ করলে ওয়েব থেকে ক্যামেরা স্ট্রিম ব্লক থাকবে" else "Block web camera stream when disabled",
                                    checked = adminConfig.remoteCameraAllowed,
                                    testTag = "admin_policy_camera_switch",
                                    onCheckedChange = { enabled ->
                                        onUpdatePolicy { it.copy(remoteCameraAllowed = enabled) }
                                    }
                                )
                                HorizontalDivider()
                                AdminPolicySwitchRow(
                                    title = if (isBn) "🎙️ রিমোট লাইভ মাইক্রোফোন অনুমতি" else "🎙️ Allow Remote Live Mic",
                                    subtitle = if (isBn) "বন্ধ করলে রিমোট অডিও স্ট্রিমিং বন্ধ থাকবে" else "Restrict remote microphone streaming",
                                    checked = adminConfig.remoteMicAllowed,
                                    testTag = "admin_policy_mic_switch",
                                    onCheckedChange = { enabled ->
                                        onUpdatePolicy { it.copy(remoteMicAllowed = enabled) }
                                    }
                                )
                                HorizontalDivider()
                                AdminPolicySwitchRow(
                                    title = if (isBn) "📞 গ্লোবাল অটো কল রেকর্ডিং" else "📞 Auto Call Recording Policy",
                                    subtitle = if (isBn) "সিঙ্কড ডিভাইসে অটো কল রেকর্ড চালু/বন্ধ" else "Sync auto call recording preference",
                                    checked = adminConfig.autoCallRecordingPolicy,
                                    testTag = "admin_policy_call_rec_switch",
                                    onCheckedChange = { enabled ->
                                        onUpdatePolicy { it.copy(autoCallRecordingPolicy = enabled) }
                                    }
                                )
                                HorizontalDivider()
                                AdminPolicySwitchRow(
                                    title = if (isBn) "📍 লাইভ GPS লোকেশন পলিসি" else "📍 Live GPS Location Policy",
                                    subtitle = if (isBn) "ডিভাইসের লোকেশন ম্যাপে শেয়ার চালু/বন্ধ" else "Control live GPS sharing to fleet map",
                                    checked = adminConfig.locationTrackingPolicy,
                                    testTag = "admin_policy_location_switch",
                                    onCheckedChange = { enabled ->
                                        onUpdatePolicy { it.copy(locationTrackingPolicy = enabled) }
                                    }
                                )
                                HorizontalDivider()
                                AdminPolicySwitchRow(
                                    title = if (isBn) "🚧 মেইনটেন্যান্স নোটিশ মোড" else "🚧 Maintenance Notice Mode",
                                    subtitle = if (isBn) "অ্যাপ ও ওয়েবে জরুরি নোটিশ ব্যানার দেখান" else "Show admin notice banner on web & app",
                                    checked = adminConfig.maintenanceMode,
                                    testTag = "admin_policy_maintenance_switch",
                                    onCheckedChange = { enabled ->
                                        onUpdatePolicy {
                                            it.copy(
                                                maintenanceMode = enabled,
                                                maintenanceBanner = maintenanceDraft.ifBlank { it.maintenanceBanner }
                                            )
                                        }
                                    }
                                )

                                OutlinedTextField(
                                    value = maintenanceDraft,
                                    onValueChange = { maintenanceDraft = it },
                                    label = { Text(if (isBn) "মেইনটেন্যান্স নোটিশ বার্তা" else "Maintenance Notice Text") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedButton(
                                    onClick = {
                                        onUpdatePolicy {
                                            it.copy(maintenanceBanner = maintenanceDraft.trim().take(300))
                                        }
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("admin_save_banner_btn")
                                ) {
                                    Text(if (isBn) "নোটিশ ব্যানার সেভ করুন" else "Save Notice Banner")
                                }
                            }
                        }
                    }
                }

                "LOGS" -> {
                    val filteredLogs = remember(syncLogs, logFilter) {
                        if (logFilter == "ALL") syncLogs
                        else syncLogs.filter { it.type.equals(logFilter, ignoreCase = true) }
                    }
                    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf("ALL", "ADMIN", "WEB_PAIRING", "MULTI_DEVICE", "FIRESTORE").forEach { key ->
                                    FilterChip(
                                        selected = logFilter == key,
                                        onClick = { logFilter = key },
                                        label = { Text(key, fontSize = 10.5.sp) },
                                        modifier = Modifier.heightIn(min = 40.dp)
                                    )
                                }
                            }
                            IconButton(
                                onClick = onClearLogs,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("admin_clear_logs_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteSweep,
                                    contentDescription = if (isBn) "লগ পরিষ্কার" else "Clear Logs",
                                    tint = Color(0xFFDC2626)
                                )
                            }
                        }

                        if (filteredLogs.isEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = if (isBn) "এই ক্যাটাগরিতে কোনো অডিট লগ নেই" else "No audit logs in this category",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(20.dp)
                                )
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 390.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                items(filteredLogs, key = { it.id }) { item ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp, vertical = 8.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.Top
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "[${item.type}]",
                                                    fontFamily = FontFamily.Monospace,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (item.type == "ADMIN") Color(0xFFD97706) else MaterialTheme.colorScheme.primary
                                                )
                                                Text(
                                                    text = item.description,
                                                    fontSize = 11.5.sp,
                                                    lineHeight = 16.sp
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = timeFmt.format(Date(item.timestamp)),
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 10.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun AdminKpiCard(
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = accentColor.copy(alpha = 0.1f)),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.28f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(16.dp)
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AdminPolicySwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(text = title, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp)
            Text(text = subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
