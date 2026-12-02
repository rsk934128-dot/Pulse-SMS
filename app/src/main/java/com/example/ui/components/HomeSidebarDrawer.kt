package com.example.ui.components

import android.app.Activity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.ElectricBolt
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.ScreenShare
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.auth.EmailAccountSession
import com.example.data.repository.DeviceFeatureHealthSnapshot
import com.example.data.repository.ProfileAvatarSelection
import com.example.data.repository.QrPairingManager
import com.example.ui.auth.GoogleSignInButton
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.CoroutineScope

@Composable
fun HomeSidebarDrawerSheet(
    language: String,
    isWebConnected: Boolean,
    currentUser: FirebaseUser?,
    emailAccountSession: EmailAccountSession?,
    profileAvatar: ProfileAvatarSelection,
    activity: Activity?,
    authScope: CoroutineScope?,
    connectedDevicesCount: Int,
    pairedScreensCount: Int,
    isLocationActive: Boolean,
    hasCustomFolderAccess: Boolean,
    lockedAppsCount: Int,
    onCloseDrawer: () -> Unit,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    onOpenEmailAuth: (String) -> Unit,
    onConnectToWeb: () -> Unit,
    onOpenQrScanner: () -> Unit,
    onOpenWebSync: () -> Unit,
    onOpenMultiDevice: () -> Unit,
    onTurnOnLocation: () -> Unit,
    onOpenDialer: () -> Unit,
    onOpenFileManager: () -> Unit,
    onOpenDeviceApps: () -> Unit,
    onOpenAdminPanel: () -> Unit,
    onToggleLanguage: () -> Unit,
    onOpenSettings: () -> Unit,
    featureHealth: DeviceFeatureHealthSnapshot? = null,
    onFixFeature: (String) -> Unit = {},
    onResyncAllFeatures: () -> Unit = {},
    isScreenMonitorPermissionGranted: Boolean = false,
    isScreenMonitorStreaming: Boolean = false,
    onToggleScreenMonitor: () -> Unit = {}
) {
    val isBn = language == "BN"
    val effectiveSignedIn = currentUser != null || emailAccountSession != null
    val effectiveDisplayName = currentUser?.displayName?.takeIf { it.isNotBlank() }
        ?: emailAccountSession?.displayName?.takeIf { it.isNotBlank() }
        ?: (if (isBn) "লগইন করা নেই" else "Not Signed In")
    val effectiveEmail = currentUser?.email ?: emailAccountSession?.email

    ModalDrawerSheet(
        modifier = Modifier
            .widthIn(max = 330.dp)
            .testTag("home_sidebar_drawer_sheet"),
        drawerContainerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp)
        ) {
            // Top Brand & Account Header Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                            )
                        )
                    )
                    .padding(horizontal = 16.dp, vertical = 16.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Pulse SMS",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (isBn) "সব প্রোগ্রাম ও কন্ট্রোল" else "All Programs & Controls",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = onCloseDrawer,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("close_sidebar_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = if (isBn) "সাইডবার বন্ধ করুন" else "Close sidebar"
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Live Web Status Pill
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = if (isWebConnected) Color(0xFF10B981).copy(alpha = 0.16f) else Color(0xFFEF4444).copy(alpha = 0.14f),
                        border = BorderStroke(
                            1.dp,
                            if (isWebConnected) Color(0xFF059669).copy(alpha = 0.5f) else Color(0xFFDC2626).copy(alpha = 0.4f)
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (isWebConnected) Color(0xFF10B981) else Color(0xFFEF4444))
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isWebConnected) {
                                    if (isBn) "ওয়েব কানেক্টেড (Live)" else "Web Connected (Live)"
                                } else {
                                    if (isBn) "ওয়েব অফলাইন" else "Web Offline"
                                },
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isWebConnected) Color(0xFF065F46) else Color(0xFF991B1B)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Profile & Account Card
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                        tonalElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val hasCustomAvatar = profileAvatar !is ProfileAvatarSelection.DefaultInitials
                                    if (hasCustomAvatar || currentUser != null) {
                                        ProfileAvatarImage(
                                            selection = profileAvatar,
                                            currentUser = currentUser,
                                            size = 40.dp,
                                            initialFontSize = 16.sp,
                                            showGradientRing = effectiveSignedIn
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (effectiveSignedIn) MaterialTheme.colorScheme.primary
                                                    else Color(0xFF64748B)
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (effectiveSignedIn) {
                                                val initial = (effectiveDisplayName.firstOrNull()
                                                    ?: effectiveEmail?.firstOrNull()
                                                    ?: 'U').uppercaseChar()
                                                Text(
                                                    text = "$initial",
                                                    color = Color.White,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 16.sp
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = Icons.Default.AccountCircle,
                                                    contentDescription = null,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(24.dp)
                                                )
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.width(10.dp))

                                    val isAdminAccount = QrPairingManager.isAuthorizedAdminEmail(effectiveEmail)
                                    Column(modifier = Modifier.weight(1f, fill = false)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = effectiveDisplayName,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 14.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            if (isAdminAccount) {
                                                Surface(
                                                    shape = RoundedCornerShape(50),
                                                    color = Color(0xFFF59E0B).copy(alpha = 0.2f),
                                                    border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.5f))
                                                ) {
                                                    Text(
                                                        text = "ADMIN",
                                                        fontSize = 9.sp,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        color = Color(0xFFB45309),
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                                    )
                                                }
                                            }
                                        }
                                        Text(
                                            text = effectiveEmail ?: (if (isBn) "গুগল বা জিমেইল পাসওয়ার্ডে লগইন করুন" else "Sign in with Google or Gmail"),
                                            fontSize = 11.5.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                if (effectiveSignedIn) {
                                    OutlinedButton(
                                        onClick = {
                                            onCloseDrawer()
                                            onOpenSettings()
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier
                                            .heightIn(min = 40.dp)
                                            .testTag("sidebar_profile_button")
                                    ) {
                                        Text(
                                            text = if (isBn) "প্রোফাইল" else "Profile",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }

                            if (!effectiveSignedIn) {
                                Spacer(modifier = Modifier.height(10.dp))
                                GoogleSignInButton(
                                    activity = activity,
                                    actionScope = authScope,
                                    onAuthSuccess = {
                                        onCloseDrawer()
                                        onAuthSuccess()
                                    },
                                    onAuthError = onAuthError,
                                    buttonTestTag = "sidebar_google_sign_in_button",
                                    buttonText = if (isBn) "গুগল দিয়ে সাইন-ইন করুন" else "Sign in with Google",
                                    subtitleText = null
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            onCloseDrawer()
                                            onOpenEmailAuth("LOGIN")
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("sidebar_email_login_button")
                                    ) {
                                        Text(
                                            text = if (isBn) "🔑 লগইন" else "🔑 Login",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            onCloseDrawer()
                                            onOpenEmailAuth("SIGNUP")
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("sidebar_email_signup_button")
                                    ) {
                                        Text(
                                            text = if (isBn) "✨ অ্যাকাউন্ট তৈরি" else "✨ Sign Up",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (featureHealth != null && featureHealth.items.isNotEmpty()) {
                Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    FeatureHealthCenterCard(
                        snapshot = featureHealth,
                        language = language,
                        compact = true,
                        onFixFeature = { key ->
                            onCloseDrawer()
                            onFixFeature(key)
                        },
                        onResyncAll = onResyncAllFeatures,
                        testTagPrefix = "sidebar_health"
                    )
                }
            } else {
                Spacer(modifier = Modifier.height(8.dp))
            }

            // Section 1: Web & Device Sync
            SidebarSectionTitle(
                title = if (isBn) "ওয়েব ও ডিভাইস কানেকশন" else "WEB & DEVICE SYNC"
            )

            SidebarProgramItem(
                icon = if (isWebConnected) Icons.Default.CloudDone else Icons.Default.ElectricBolt,
                label = if (isWebConnected) {
                    if (isBn) "ওয়েব কানেক্টেড (Live)" else "Web Connected (Live)"
                } else {
                    if (isBn) "১-ক্লিকে ওয়েব কানেক্ট" else "1-Click Web Connect"
                },
                iconTint = if (isWebConnected) Color(0xFF059669) else Color(0xFF2563EB),
                badgeText = if (isWebConnected) "LIVE" else null,
                badgeColor = Color(0xFF059669),
                selected = isWebConnected,
                testTag = "sidebar_instant_web_connect_button",
                onClick = {
                    onCloseDrawer()
                    onConnectToWeb()
                }
            )

            SidebarProgramItem(
                icon = Icons.Default.QrCodeScanner,
                label = if (isBn) "ক্যামেরা QR স্ক্যানার" else "Camera QR Scanner",
                iconTint = MaterialTheme.colorScheme.primary,
                testTag = "sidebar_qr_scanner_button",
                onClick = {
                    onCloseDrawer()
                    onOpenQrScanner()
                }
            )

            SidebarProgramItem(
                icon = Icons.Default.Cable,
                label = if (isBn) "ওয়েব সিঙ্ক ব্রিজ ও কোড" else "Web Sync Bridge",
                iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                badgeText = if (isWebConnected) (if (isBn) "সংযুক্ত" else "On") else null,
                badgeColor = Color(0xFF10B981),
                testTag = "sidebar_web_sync_button",
                onClick = {
                    onCloseDrawer()
                    onOpenWebSync()
                }
            )

            SidebarProgramItem(
                icon = Icons.Default.Devices,
                label = if (isBn) "ডিভাইস ও লাইভ ম্যাপ" else "Devices & Live Map",
                iconTint = Color(0xFF0284C7),
                badgeText = "$connectedDevicesCount/$pairedScreensCount",
                badgeColor = Color(0xFF0284C7),
                testTag = "sidebar_multi_device_button",
                onClick = {
                    onCloseDrawer()
                    onOpenMultiDevice()
                }
            )

            SidebarProgramItem(
                icon = if (isLocationActive) Icons.Default.MyLocation else Icons.Default.LocationOn,
                label = if (isLocationActive) {
                    if (isBn) "লাইভ লোকেশন চালু" else "Live Location Active"
                } else {
                    if (isBn) "লোকেশন / GPS চালু করুন" else "Turn On Location / GPS"
                },
                iconTint = if (isLocationActive) Color(0xFF059669) else Color(0xFF0284C7),
                badgeText = if (isLocationActive) (if (isBn) "চালু" else "ON") else (if (isBn) "বন্ধ" else "OFF"),
                badgeColor = if (isLocationActive) Color(0xFF059669) else Color(0xFF64748B),
                testTag = "sidebar_location_button",
                onClick = {
                    onCloseDrawer()
                    if (isLocationActive) onOpenMultiDevice() else onTurnOnLocation()
                }
            )

            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))

            // Section 2: Programs & Remote Controls
            SidebarSectionTitle(
                title = if (isBn) "সব প্রোগ্রাম ও কন্ট্রোল" else "PROGRAMS & CONTROLS"
            )

            SidebarProgramItem(
                icon = Icons.Default.Dialpad,
                label = if (isBn) "কল ডায়ালার" else "Call Dialer",
                iconTint = Color(0xFF10B981),
                testTag = "sidebar_dialer_button",
                onClick = {
                    onCloseDrawer()
                    onOpenDialer()
                }
            )

            SidebarProgramItem(
                icon = Icons.Default.FolderOpen,
                label = if (isBn) "ফাইল ম্যানেজার" else "File Manager",
                iconTint = if (hasCustomFolderAccess) Color(0xFF059669) else MaterialTheme.colorScheme.primary,
                badgeText = if (hasCustomFolderAccess) (if (isBn) "সিঙ্ক ✓" else "Sync ✓") else null,
                badgeColor = Color(0xFF059669),
                testTag = "sidebar_file_manager_button",
                onClick = {
                    onCloseDrawer()
                    onOpenFileManager()
                }
            )

            SidebarProgramItem(
                icon = Icons.Default.Apps,
                label = if (isBn) "অ্যাপস কন্ট্রোল" else "Apps Control",
                iconTint = if (lockedAppsCount > 0) Color(0xFFDC2626) else Color(0xFF4F46E5),
                badgeText = if (lockedAppsCount > 0) "🔒 $lockedAppsCount" else null,
                badgeColor = Color(0xFFDC2626),
                testTag = "sidebar_device_apps_button",
                onClick = {
                    onCloseDrawer()
                    onOpenDeviceApps()
                }
            )

            SidebarProgramItem(
                icon = Icons.Default.ScreenShare,
                label = if (isBn) "স্ক্রিন মনিটর ও পারমিশন" else "Screen Monitor",
                iconTint = if (isScreenMonitorStreaming) Color(0xFF059669)
                else if (isScreenMonitorPermissionGranted) Color(0xFF0284C7)
                else Color(0xFF64748B),
                badgeText = when {
                    isScreenMonitorStreaming -> "LIVE"
                    isScreenMonitorPermissionGranted -> if (isBn) "চালু" else "READY"
                    else -> if (isBn) "বন্ধ" else "OFF"
                },
                badgeColor = when {
                    isScreenMonitorStreaming -> Color(0xFF059669)
                    isScreenMonitorPermissionGranted -> Color(0xFF0284C7)
                    else -> Color(0xFF64748B)
                },
                selected = isScreenMonitorPermissionGranted,
                testTag = "sidebar_screen_monitor_button",
                onClick = {
                    onCloseDrawer()
                    onToggleScreenMonitor()
                }
            )

            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))

            // Section 3: Admin & Settings
            SidebarSectionTitle(
                title = if (isBn) "অ্যাডমিন ও সেটিংস" else "ADMIN & SETTINGS"
            )

            SidebarProgramItem(
                icon = Icons.Default.AdminPanelSettings,
                label = if (isBn) "অ্যাডমিন কন্ট্রোল প্যানেল" else "Admin Control Panel",
                iconTint = Color(0xFFD97706),
                badgeText = "ADMIN",
                badgeColor = Color(0xFF0F172A),
                testTag = "sidebar_admin_panel_button",
                onClick = {
                    onCloseDrawer()
                    onOpenAdminPanel()
                }
            )

            SidebarProgramItem(
                icon = Icons.Default.Language,
                label = if (isBn) "ভাষা পরিবর্তন (বাংলা / EN)" else "Language (EN / বাংলা)",
                iconTint = MaterialTheme.colorScheme.primary,
                badgeText = if (isBn) "বাং" else "EN",
                badgeColor = MaterialTheme.colorScheme.primary,
                testTag = "sidebar_language_button",
                onClick = {
                    onToggleLanguage()
                }
            )

            SidebarProgramItem(
                icon = Icons.Default.Settings,
                label = if (isBn) "অ্যাপ সেটিংস ও অ্যাকাউন্ট" else "Settings & Account",
                iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                testTag = "sidebar_settings_button",
                onClick = {
                    onCloseDrawer()
                    onOpenSettings()
                }
            )
        }
    }
}

@Composable
private fun SidebarSectionTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
    )
}

@Composable
private fun SidebarProgramItem(
    icon: ImageVector,
    label: String,
    iconTint: Color,
    badgeText: String? = null,
    badgeColor: Color = MaterialTheme.colorScheme.primary,
    selected: Boolean = false,
    testTag: String,
    onClick: () -> Unit
) {
    NavigationDrawerItem(
        icon = {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = iconTint,
                modifier = Modifier.size(22.dp)
            )
        },
        label = {
            Text(
                text = label,
                fontSize = 14.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        badge = badgeText?.let { text ->
            {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = badgeColor.copy(alpha = 0.15f),
                    border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.35f))
                ) {
                    Text(
                        text = text,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = badgeColor,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
        },
        selected = selected,
        onClick = onClick,
        colors = NavigationDrawerItemDefaults.colors(
            selectedContainerColor = Color(0xFF10B981).copy(alpha = 0.12f),
            unselectedContainerColor = Color.Transparent
        ),
        modifier = Modifier
            .padding(horizontal = 12.dp, vertical = 2.dp)
            .heightIn(min = 48.dp)
            .testTag(testTag)
    )
}
