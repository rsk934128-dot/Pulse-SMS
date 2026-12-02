package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.auth.EmailAccountSession
import com.example.data.model.ConversationEntity
import com.example.data.repository.DeviceFeatureHealthSnapshot
import com.example.data.repository.ProfileAvatarSelection
import com.example.ui.components.ConversationItem
import com.example.ui.components.HomeSidebarDrawerSheet
import com.example.ui.components.PermissionsBanner
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
fun InboxScreen(
    conversations: List<ConversationEntity>,
    selectedCategory: String,
    searchQuery: String,
    totalUnreadCount: Int,
    isDefaultSms: Boolean,
    hasTelephonyPermissions: Boolean,
    isWebConnected: Boolean,
    language: String,
    currentUser: FirebaseUser? = null,
    emailAccountSession: EmailAccountSession? = null,
    profileAvatar: ProfileAvatarSelection = ProfileAvatarSelection.DefaultInitials,
    activity: android.app.Activity? = null,
    authScope: CoroutineScope? = null,
    onAuthSuccess: () -> Unit = {},
    onAuthError: (String) -> Unit = {},
    onOpenEmailAuth: (String) -> Unit = {},
    onCategorySelected: (String) -> Unit,
    onSearchQueryChanged: (String) -> Unit,
    onConversationClicked: (String) -> Unit,
    onTogglePin: (String, Boolean) -> Unit,
    onToggleArchive: (String, Boolean) -> Unit,
    onDeleteConversation: (String) -> Unit,
    onOpenCompose: () -> Unit,
    onOpenDialer: () -> Unit = {},
    onOpenWebSync: () -> Unit,
    onOpenQrScanner: () -> Unit = {},
    onConnectToWeb: () -> Unit = {},
    connectedDevicesCount: Int = 0,
    pairedScreensCount: Int = 0,
    isLocationActive: Boolean = false,
    onTurnOnLocation: () -> Unit = {},
    hasCustomFolderAccess: Boolean = false,
    onOpenFileManager: () -> Unit = {},
    lockedAppsCount: Int = 0,
    onOpenDeviceApps: () -> Unit = {},
    onOpenMultiDevice: () -> Unit = {},
    isMaintenanceMode: Boolean = false,
    maintenanceBanner: String = "",
    onOpenAdminPanel: () -> Unit = {},
    onToggleLanguage: () -> Unit,
    onOpenSettings: () -> Unit,
    onRequestDefaultSms: () -> Unit,
    onRequestPermissions: () -> Unit,
    onOpenRationale: () -> Unit = onRequestPermissions,
    onSyncDeviceSms: () -> Unit = {},
    featureHealth: DeviceFeatureHealthSnapshot? = null,
    onFixFeature: (String) -> Unit = {},
    onResyncAllFeatures: () -> Unit = {},
    isScreenMonitorPermissionGranted: Boolean = false,
    isScreenMonitorStreaming: Boolean = false,
    onToggleScreenMonitor: () -> Unit = {}
) {
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val drawerScope = rememberCoroutineScope()

    BackHandler(enabled = drawerState.isOpen) {
        drawerScope.launch { drawerState.close() }
    }

    val categories = listOf(
        Pair("ALL", if (language == "BN") "সব" else "All"),
        Pair("PERSONAL", if (language == "BN") "ব্যক্তিগত" else "Personal"),
        Pair("OTP", if (language == "BN") "ওটিপি" else "OTP"),
        Pair("TRANSACTION", if (language == "BN") "লেনদেন" else "Transactions"),
        Pair("PROMOTION", if (language == "BN") "অফার" else "Offers"),
        Pair("ARCHIVE", if (language == "BN") "আর্কাইভ" else "Archive")
    )

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            HomeSidebarDrawerSheet(
                language = language,
                isWebConnected = isWebConnected,
                currentUser = currentUser,
                emailAccountSession = emailAccountSession,
                profileAvatar = profileAvatar,
                activity = activity,
                authScope = authScope,
                connectedDevicesCount = connectedDevicesCount,
                pairedScreensCount = pairedScreensCount,
                isLocationActive = isLocationActive,
                hasCustomFolderAccess = hasCustomFolderAccess,
                lockedAppsCount = lockedAppsCount,
                onCloseDrawer = { drawerScope.launch { drawerState.close() } },
                onAuthSuccess = onAuthSuccess,
                onAuthError = onAuthError,
                onOpenEmailAuth = onOpenEmailAuth,
                onConnectToWeb = onConnectToWeb,
                onOpenQrScanner = onOpenQrScanner,
                onOpenWebSync = onOpenWebSync,
                onOpenMultiDevice = onOpenMultiDevice,
                onTurnOnLocation = onTurnOnLocation,
                onOpenDialer = onOpenDialer,
                onOpenFileManager = onOpenFileManager,
                onOpenDeviceApps = onOpenDeviceApps,
                onOpenAdminPanel = onOpenAdminPanel,
                onToggleLanguage = onToggleLanguage,
                onOpenSettings = onOpenSettings,
                featureHealth = featureHealth,
                onFixFeature = onFixFeature,
                onResyncAllFeatures = onResyncAllFeatures,
                isScreenMonitorPermissionGranted = isScreenMonitorPermissionGranted,
                isScreenMonitorStreaming = isScreenMonitorStreaming,
                onToggleScreenMonitor = onToggleScreenMonitor
            )
        }
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            floatingActionButton = {
                ExtendedFloatingActionButton(
                    onClick = onOpenCompose,
                    icon = { Icon(Icons.Default.Edit, contentDescription = null) },
                    text = { Text(if (language == "BN") "নতুন মেসেজ" else "New SMS") },
                    modifier = Modifier.testTag("compose_fab")
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                // Clean Messages-Only Home Top Bar with Sidebar Menu Button
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { drawerScope.launch { drawerState.open() } },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                                .testTag("open_sidebar_button")
                        ) {
                            BadgedBox(
                                badge = {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(if (isWebConnected) Color(0xFF10B981) else Color(0xFFEF4444))
                                    )
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Menu,
                                    contentDescription = if (language == "BN") "সাইডবার মেনু খুলুন" else "Open sidebar menu",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Chat,
                                contentDescription = "Pulse SMS",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        Column(modifier = Modifier.weight(1f, fill = false)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = if (language == "BN") "মেসেজসমূহ" else "Messages",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (totalUnreadCount > 0) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Badge(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    ) {
                                        Text(text = "$totalUnreadCount", fontSize = 11.sp)
                                    }
                                }
                            }
                            Text(
                                text = "Pulse SMS",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Compact Sidebar Program Hint Pill
                    val issueCount = featureHealth?.items?.count { !it.ready } ?: 0
                    Surface(
                        onClick = { drawerScope.launch { drawerState.open() } },
                        shape = RoundedCornerShape(14.dp),
                        color = if (issueCount > 0) {
                            Color(0xFFFEF3C7)
                        } else {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (issueCount > 0) Color(0xFFF59E0B).copy(alpha = 0.7f)
                            else MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                        ),
                        modifier = Modifier.testTag("sidebar_chip_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (issueCount > 0) {
                                    if (language == "BN") "⚠️ $issueCount টি বাকি ☰" else "⚠️ $issueCount Fix ☰"
                                } else {
                                    if (language == "BN") "সব প্রোগ্রাম ☰" else "Menu ☰"
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (issueCount > 0) Color(0xFF92400E) else MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                // Message Search Bar
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChanged,
                        placeholder = {
                            Text(
                                text = if (language == "BN") "মেসেজ বা কন্টাক্ট খুঁজুন..." else "Search messages or contacts...",
                                fontSize = 14.sp
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = "Search",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { onSearchQueryChanged("") }) {
                                    Icon(imageVector = Icons.Default.Clear, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(24.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                            unfocusedBorderColor = Color.Transparent
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("search_sms_field")
                    )
                }

                if (isMaintenanceMode) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFFEF3C7),
                        border = BorderStroke(1.dp, Color(0xFFF59E0B)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .testTag("inbox_maintenance_notice_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = Color(0xFFB45309),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = maintenanceBanner.ifBlank {
                                    if (language == "BN") "সিস্টেম মেইনটেন্যান্স নোটিশ সক্রিয় রয়েছে।" else "System maintenance notice active."
                                },
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF92400E),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Category Chips Row
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(categories) { (key, label) ->
                        val isSelected = selectedCategory == key
                        FilterChip(
                            selected = isSelected,
                            onClick = { onCategorySelected(key) },
                            label = {
                                Text(
                                    text = label,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.testTag("category_chip_$key")
                        )
                    }
                }

                // Permission / Default SMS prompt banner (only visible until granted)
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    PermissionsBanner(
                        isDefaultSms = isDefaultSms,
                        hasTelephonyPermissions = hasTelephonyPermissions,
                        language = language,
                        onRequestDefaultSms = onRequestDefaultSms,
                        onRequestPermissions = onRequestPermissions,
                        onOpenRationale = onOpenRationale,
                        onSyncDeviceSms = onSyncDeviceSms
                    )
                }

                // Conversations List (Messages Only)
                if (conversations.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ChatBubbleOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
                                modifier = Modifier.size(72.dp)
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = if (searchQuery.isNotEmpty()) {
                                    if (language == "BN") "\"$searchQuery\" দিয়ে কোনো মেসেজ পাওয়া যায়নি" else "No messages matching \"$searchQuery\""
                                } else {
                                    if (language == "BN") "এই ক্যাটাগরিতে কোনো মেসেজ নেই" else "No messages in this folder"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = if (language == "BN") "একটি নতুন এসএমএস শুরু করুন অথবা সাইডবার থেকে অন্যান্য প্রোগ্রাম দেখুন" else "Start a new SMS or open the sidebar for all other programs",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 88.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(
                            items = conversations,
                            key = { it.address }
                        ) { item ->
                            ConversationItem(
                                conversation = item,
                                language = language,
                                onClick = { onConversationClicked(item.address) },
                                onTogglePin = { onTogglePin(item.address, item.isPinned) },
                                onToggleArchive = { onToggleArchive(item.address, item.isArchived) },
                                onDelete = { onDeleteConversation(item.address) }
                            )
                        }
                    }
                }
            }
        }
    }
}
