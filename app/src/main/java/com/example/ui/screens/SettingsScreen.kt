package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.auth.EmailAccountSession
import com.example.data.repository.ProfileAvatarManager
import com.example.data.repository.ProfileAvatarSelection
import com.example.ui.auth.GoogleSignInButton
import com.example.ui.auth.GoogleUserProfileCard
import com.example.ui.components.NotificationAccessGuideDialog
import com.example.ui.components.ProfileAvatarImage
import com.example.ui.components.ProfileAvatarPickerDialog
import com.example.ui.components.ProvideSafeTextToolbar
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.CoroutineScope

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    activity: android.app.Activity? = null,
    actionScope: CoroutineScope? = null,
    isDefaultSms: Boolean,
    hasTelephonyPermissions: Boolean,
    hasNotificationAccess: Boolean = false,
    hasCallLogPermission: Boolean = false,
    isAlwaysActiveEnabled: Boolean = true,
    isKeepAliveServiceRunning: Boolean = false,
    isBatteryOptimizationIgnored: Boolean = false,
    language: String,
    currentUser: FirebaseUser?,
    emailAccountSession: EmailAccountSession? = null,
    isCloudSyncing: Boolean,
    profileAvatar: ProfileAvatarSelection = ProfileAvatarSelection.DefaultInitials,
    onSelectPresetAvatar: (String) -> Unit = {},
    onSaveCustomAvatarUri: (Uri, (Boolean, String?) -> Unit) -> Unit = { _, cb -> cb(false, null) },
    onResetAvatar: () -> Unit = {},
    onToggleLanguage: () -> Unit,
    onRequestDefaultSms: () -> Unit,
    onRequestPermissions: () -> Unit,
    onRequestCallLogSync: () -> Unit = {},
    onToggleAlwaysActiveBackground: (Boolean) -> Unit = {},
    onOpenBatteryOptimizationSettings: () -> Unit = {},
    onTriggerCloudSync: () -> Unit,
    onSignOut: () -> Unit,
    onEmailSignOut: () -> Unit = {},
    onOpenEmailAuth: (String) -> Unit = {},
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    onOpenQrScanner: () -> Unit = {},
    onOpenWebSync: () -> Unit = {},
    onOpenNotificationAccessSettings: () -> Unit = {},
    onOpenAppInfoSettings: () -> Unit = {},
    onSendSimultaneousTestNotification: () -> Unit = {},
    onOpenAdminPanel: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var inlineAuthError by remember { mutableStateOf<String?>(null) }
    var showAvatarPicker by remember { mutableStateOf(false) }
    var showRestrictedGuide by remember { mutableStateOf(false) }

    LaunchedEffect(currentUser) {
        if (currentUser != null) {
            inlineAuthError = null
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        ProvideSafeTextToolbar {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp)
                .verticalScroll(rememberScrollState())
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (language == "BN") "সেটিংস ও ক্লাউড সিঙ্ক" else "Settings & Cloud Sync",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )

                IconButton(onClick = onDismiss) {
                    Icon(imageVector = Icons.Default.Close, contentDescription = "Close")
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Admin Command Center Card
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
                border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFFF59E0B).copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.AdminPanelSettings,
                                contentDescription = null,
                                tint = Color(0xFFFBBF24)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = if (language == "BN") "অ্যাডমিন কন্ট্রোল প্যানেল" else "Admin Command Center",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = Color.White
                            )
                            Text(
                                text = if (language == "BN") "ডিভাইস ফ্লিট, পলিসি, ব্রডকাস্ট ও লগ" else "Fleet, policies, broadcast & audit logs",
                                fontSize = 11.sp,
                                color = Color(0xFF94A3B8)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = onOpenAdminPanel,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF59E0B)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("settings_open_admin_panel_btn")
                    ) {
                        Text(
                            text = if (language == "BN") "খুলুন" else "Open",
                            color = Color(0xFF0F172A),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Firebase Cloud Sync & Google Auth Card
            Text(
                text = if (language == "BN") "ফায়ারবেস ক্লাউড ব্যাকআপ ও গুগল অ্যাকাউন্ট" else "Firebase Cloud Backup & Google Account",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(8.dp))

            // Profile Avatar Selection Card in Account Settings
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showAvatarPicker = true }
                    .testTag("settings_profile_avatar_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        ProfileAvatarImage(
                            selection = profileAvatar,
                            currentUser = currentUser,
                            size = 50.dp,
                            initialFontSize = 18.sp,
                            showGradientRing = true
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = if (language == "BN") "প্রোফাইল অবতার ও ছবি" else "Profile Avatar",
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            val subtitle = when (profileAvatar) {
                                is ProfileAvatarSelection.CustomPhoto ->
                                    if (language == "BN") "কাস্টম ক্যামেরা / গ্যালারি ছবি" else "Custom camera / gallery photo"
                                is ProfileAvatarSelection.PresetAvatar -> {
                                    val preset = ProfileAvatarManager.findPreset(profileAvatar.presetId)
                                    if (language == "BN") "অবতার: ${preset?.labelBn ?: profileAvatar.presetId}"
                                    else "Avatar: ${preset?.labelEn ?: profileAvatar.presetId}"
                                }
                                is ProfileAvatarSelection.DefaultInitials ->
                                    if (language == "BN") "ক্যামেরা ছবি তুলুন বা অবতার বাছুন" else "Take camera photo or pick an avatar"
                            }
                            Text(
                                text = subtitle,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    OutlinedButton(
                        onClick = { showAvatarPicker = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("settings_change_avatar_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.CameraAlt,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (language == "BN") "পরিবর্তন" else "Edit",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (currentUser != null) {
                GoogleUserProfileCard(
                    user = currentUser,
                    isCloudSyncing = isCloudSyncing,
                    onTriggerCloudSync = onTriggerCloudSync,
                    onSignOut = onSignOut,
                    language = language,
                    avatarSelection = profileAvatar,
                    onEditAvatar = { showAvatarPicker = true }
                )
            } else {
                if (emailAccountSession != null) {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = emailAccountSession.displayName,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 15.sp
                                    )
                                    Text(
                                        text = emailAccountSession.email,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = if (language == "BN") "📧 জিমেইল ও পাসওয়ার্ড অ্যাকাউন্ট সক্রিয়" else "📧 Gmail & Password Account Active",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                OutlinedButton(
                                    onClick = onEmailSignOut,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("settings_email_sign_out_btn")
                                ) {
                                    Text(if (language == "BN") "সাইন-আউট" else "Sign Out", fontSize = 12.sp)
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }

                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CloudDone,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = if (emailAccountSession != null) {
                                        if (language == "BN") "গুগল ক্লাউড সিঙ্ক যুক্ত করুন (ঐচ্ছিক)" else "Link Google Cloud Sync (Optional)"
                                    } else {
                                        if (language == "BN") "অ্যাকাউন্ট লগইন বা তৈরি করুন" else "Sign In or Create Account"
                                    },
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (language == "BN") "জিমেইল ও পাসওয়ার্ড দিয়ে নতুন অ্যাকাউন্ট খুলুন অথবা Google দিয়ে সাইন-ইন করুন"
                                    else "Create an account with Gmail & Password or sign in with any Google account",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onOpenEmailAuth("LOGIN") },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_email_login_btn")
                            ) {
                                Text(
                                    text = if (language == "BN") "🔑 জিমেইল লগইন" else "🔑 Gmail Login",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                            OutlinedButton(
                                onClick = { onOpenEmailAuth("SIGNUP") },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_email_signup_btn")
                            ) {
                                Text(
                                    text = if (language == "BN") "✨ অ্যাকাউন্ট তৈরি" else "✨ Create Account",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        GoogleSignInButton(
                            activity = activity,
                            actionScope = actionScope,
                            onAuthSuccess = {
                                inlineAuthError = null
                                onAuthSuccess()
                            },
                            onAuthError = { msg ->
                                inlineAuthError = msg
                                onAuthError(msg)
                            },
                            buttonText = if (language == "BN") "যেকোনো গুগল অ্যাকাউন্ট দিয়ে সাইন-ইন" else "Sign in with Any Google Account",
                            subtitleText = if (language == "BN") "যেকোনো অ্যাকাউন্ট বেছে নিন বা নতুন যোগ করুন • Zero-Trust" else "Choose any account or add new • Zero-Trust"
                        )

                        if (!inlineAuthError.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("settings_auth_error_banner")
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Warning,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = inlineAuthError!!,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Web Messenger & QR Connect Card
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.QrCodeScanner,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (language == "BN") "ওয়েব মেসেঞ্জার ও QR কানেক্ট" else "Web Messenger & QR Connect",
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (language == "BN") "কম্পিউটার বা ব্রাউজারের QR কোড স্ক্যান করে সরাসরি ফোন ও ওয়েব সিঙ্ক করুন"
                                else "Scan your browser QR code to pair this phone with Pulse Web Messenger",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onOpenQrScanner,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("settings_open_qr_scanner_btn"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.QrCodeScanner,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (language == "BN") "QR স্ক্যান করুন" else "Scan QR",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp
                            )
                        }

                        OutlinedButton(
                            onClick = onOpenWebSync,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("settings_open_web_sync_btn"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Sync,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (language == "BN") "ওয়েব সিঙ্ক" else "Web Sync",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (hasNotificationAccess) {
                                    onOpenNotificationAccessSettings()
                                } else {
                                    showRestrictedGuide = true
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("settings_notification_access_btn"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                imageVector = if (hasNotificationAccess) Icons.Default.CheckCircle else Icons.Default.Notifications,
                                contentDescription = null,
                                tint = if (hasNotificationAccess) Color(0xFF10B981) else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (hasNotificationAccess) {
                                    if (language == "BN") "অ্যাপ অ্যাক্সেস চালু" else "Notif Access On"
                                } else {
                                    if (language == "BN") "অ্যাপ নোটিফিকেশন চালু" else "Enable Notif Sync"
                                },
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.sp,
                                maxLines = 1
                            )
                        }

                        Button(
                            onClick = onSendSimultaneousTestNotification,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("settings_test_notification_btn"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Notifications,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (language == "BN") "সেম-টাইম টেস্ট" else "Test Alert Sync",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.sp,
                                maxLines = 1
                            )
                        }
                    }

                    if (!hasNotificationAccess) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFFFFBEB),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (language == "BN") "'Restricted setting' দেখালে App Info থেকে ⋮ Allow restricted settings চালু করুন"
                                    else "Restricted setting? Open App Info → ⋮ Allow restricted settings",
                                    fontSize = 11.sp,
                                    color = Color(0xFF92400E),
                                    modifier = Modifier.weight(1f),
                                    lineHeight = 15.sp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                OutlinedButton(
                                    onClick = onOpenAppInfoSettings,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("settings_open_app_info_restricted_btn")
                                ) {
                                    Text(
                                        text = if (language == "BN") "App Info" else "App Info",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFFB45309)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Default SMS status
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isDefaultSms) Color(0xFFECFDF5) else Color(0xFFFEF3C7)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (isDefaultSms) Icons.Default.CheckCircle else Icons.Default.Warning,
                            contentDescription = null,
                            tint = if (isDefaultSms) Color(0xFF059669) else Color(0xFFD97706)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isDefaultSms) {
                                if (language == "BN") "সিস্টেম ডিফল্ট এসএমএস অ্যাপ (সক্রিয়)" else "Default SMS App (Active)"
                            } else {
                                if (language == "BN") "ডিফল্ট এসএমএস হিসেবে সেট করা নেই" else "Not Default SMS App"
                            },
                            fontWeight = FontWeight.Bold,
                            color = if (isDefaultSms) Color(0xFF065F46) else Color(0xFF92400E)
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (language == "BN") {
                            "Android 10+ রোল ম্যানেজারের মাধ্যমে ডিফল্ট এসএমএস অ্যাপ সেট করলে অ্যান্ড্রয়েডের সকল ইনকামিং ও আউটগোয়িং এসএমএস সরাসরি অ্যাক্সেস করা যায়।"
                        } else {
                            "Setting as Default SMS handler enables full incoming SMS interception, carrier messaging, and status reporting."
                        },
                        fontSize = 12.sp,
                        color = if (isDefaultSms) Color(0xFF047857) else Color(0xFF78350F)
                    )

                    if (!isDefaultSms) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = onRequestDefaultSms,
                            modifier = Modifier.testTag("settings_set_default_sms_btn"),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(if (language == "BN") "এখনই ডিফল্ট করুন" else "Set as Default Now")
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // 24/7 Always-Active Background & Battery Card
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (language == "BN") "⚡ ব্যাকগ্রাউন্ডে সবসময় সক্রিয় (২৪/৭)" else "⚡ Always Active in Background",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                            Text(
                                text = if (isKeepAliveServiceRunning) {
                                    if (language == "BN") "🟢 ব্যাকগ্রাউন্ড সার্ভিস চলছে (অ্যাপ বন্ধ করলেও সক্রিয়)" else "🟢 Background service running"
                                } else {
                                    if (language == "BN") "অ্যাপ থেকে বের হয়ে গেলেও কানেক্টেড থাকতে এটি চালু রাখুন" else "Keep enabled for background sync"
                                },
                                fontSize = 11.5.sp,
                                color = if (isKeepAliveServiceRunning) Color(0xFF059669) else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        androidx.compose.material3.Switch(
                            checked = isAlwaysActiveEnabled,
                            onCheckedChange = onToggleAlwaysActiveBackground,
                            modifier = Modifier.testTag("settings_always_active_switch")
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedButton(
                        onClick = onOpenBatteryOptimizationSettings,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("settings_battery_optimization_btn")
                    ) {
                        Icon(
                            imageVector = if (isBatteryOptimizationIgnored) Icons.Default.CheckCircle else Icons.Default.Security,
                            contentDescription = null,
                            tint = if (isBatteryOptimizationIgnored) Color(0xFF10B981) else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isBatteryOptimizationIgnored) {
                                if (language == "BN") "✅ ব্যাটারি অপ্টিমাইজেশন আনরেস্ট্রিক্টেড" else "✅ Unrestricted Battery Active"
                            } else {
                                if (language == "BN") "🔋 ব্যাটারি আনরেস্ট্রিক্টেড সেটিংস খুলুন" else "🔋 Set Battery to Unrestricted"
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Permissions list
            Text(
                text = if (language == "BN") "অ্যান্ড্রয়েড পারমিশন স্টেটাস" else "Android Permissions Status",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(8.dp))

            val permissionsList = listOf(
                Triple("SEND_SMS", if (language == "BN") "সিম কার্ড দিয়ে এসএমএস পাঠানো" else "Send SMS via Carrier SIM", hasTelephonyPermissions),
                Triple("RECEIVE_SMS", if (language == "BN") "রিয়েল-টাইমে ইনকামিং এসএমএস রিসিভ করা" else "Intercept Live Incoming SMS", hasTelephonyPermissions),
                Triple("READ_SMS", if (language == "BN") "ইনবক্স মেসেজ পড়ার অনুমতি" else "Read SMS Inbox", hasTelephonyPermissions),
                Triple("POST_NOTIFICATIONS", if (language == "BN") "নতুন মেসেজের পুশ নোটিফিকেশন" else "Post SMS Notifications", hasTelephonyPermissions),
                Triple("READ_CALL_LOG", if (language == "BN") "ওয়েবসাইটে কল হিস্টরি দেখানোর অনুমতি" else "Sync Call History to Website", hasCallLogPermission)
            )

            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    permissionsList.forEachIndexed { index, (perm, desc, isPermGranted) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = perm, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Text(text = desc, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Icon(
                                imageVector = if (isPermGranted) Icons.Default.CheckCircle else Icons.Default.Security,
                                contentDescription = null,
                                tint = if (isPermGranted) Color(0xFF059669) else Color(0xFFF59E0B),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        if (index < permissionsList.size - 1) {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        }
                    }

                    if (!hasTelephonyPermissions) {
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = onRequestPermissions,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("settings_grant_permissions_btn"),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(if (language == "BN") "অনুমতিগুলোর জন্য অনুরোধ করুন" else "Request Missing Permissions")
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onRequestCallLogSync,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("settings_grant_call_log_btn"),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = if (hasCallLogPermission) {
                                if (language == "BN") "📞 কল হিস্টরি ওয়েবে সিঙ্ক করুন" else "📞 Sync Call History to Web"
                            } else {
                                if (language == "BN") "📞 কল হিস্টরি পারমিশন দিন" else "📞 Grant Call History Permission"
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Language Selector
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(imageVector = Icons.Default.Language, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = if (language == "BN") "অ্যাপের ভাষা" else "App Language",
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (language == "BN") "বর্তমান: বাংলা (Bangla)" else "Current: English",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = onToggleLanguage,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(if (language == "BN") "Switch to English" else "বাংলায় পরিবর্তন")
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Architecture details
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = if (language == "BN") "টেকনোলজি স্ট্যাক ও ফায়ারবেস ব্যাকএন্ড" else "Tech Stack & Firebase Backend",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleSmall
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "• Google Firebase Auth (Jetpack Credential Manager)\n• Cloud Firestore (us-west1 Enterprise Edition)\n• Jetpack Compose Material 3 UI\n• Kotlin Coroutines & Flow\n• Room Database (Offline-First Local Persistence)\n• Telephony API (SmsManager & BroadcastReceiver)\n• Intelligent Categorization (OTP, Bank, Promo)\n• Socket.io & Cross-Platform Web Sync Simulator",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 18.sp
                    )
                }
            }
        }
        }
    }

    if (showAvatarPicker) {
        ProfileAvatarPickerDialog(
            currentSelection = profileAvatar,
            currentUser = currentUser,
            language = language,
            onSelectPreset = onSelectPresetAvatar,
            onSaveCustomPhotoUri = onSaveCustomAvatarUri,
            onResetToDefault = onResetAvatar,
            onDismiss = { showAvatarPicker = false }
        )
    }

    if (showRestrictedGuide) {
        NotificationAccessGuideDialog(
            language = language,
            hasNotificationAccess = hasNotificationAccess,
            onOpenNotificationAccessSettings = onOpenNotificationAccessSettings,
            onOpenAppInfoSettings = onOpenAppInfoSettings,
            onDismiss = { showRestrictedGuide = false }
        )
    }
}
