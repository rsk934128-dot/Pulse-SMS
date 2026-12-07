package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

enum class RestrictedSettingMode {
    NOTIFICATIONS,
    ACCESSIBILITY
}

/**
 * Interactive helper dialog explaining how to unlock Android 13/14/15's
 * "Restricted setting" dialog on sideloaded APKs (Stock Android, ColorOS, RealmeUI, OxygenOS, MIUI)
 * for BOTH Notification Access and Accessibility (Remote Screen Control), providing
 * direct 1-tap launchers for System Settings and App Info (⋮ -> Allow restricted settings).
 */
@Composable
fun NotificationAccessGuideDialog(
    language: String,
    hasNotificationAccess: Boolean,
    guideMode: RestrictedSettingMode = RestrictedSettingMode.NOTIFICATIONS,
    onOpenNotificationAccessSettings: () -> Unit,
    onOpenAppInfoSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val isBn = language == "BN"
    val isAccessibility = guideMode == RestrictedSettingMode.ACCESSIBILITY

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(
                                    if (hasNotificationAccess) Color(0xFF10B981).copy(alpha = 0.16f)
                                    else Color(0xFFF59E0B).copy(alpha = 0.16f)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (hasNotificationAccess) Icons.Default.CheckCircle else Icons.Default.LockOpen,
                                contentDescription = null,
                                tint = if (hasNotificationAccess) Color(0xFF10B981) else Color(0xFFD97706),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = when {
                                    isAccessibility && isBn -> "স্ক্রিন কন্ট্রোল (Accessibility) আনলক"
                                    isAccessibility -> "Screen Control & Restricted Fix"
                                    isBn -> "সব অ্যাপ নোটিফিকেশন ও Restricted আনলক"
                                    else -> "All-App Notifications & Restricted Fix"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = when {
                                    hasNotificationAccess && isAccessibility -> if (isBn) {
                                        "✅ রিমোট স্ক্রিন কন্ট্রোল সক্রিয় আছে"
                                    } else {
                                        "✅ Remote Screen Control is active"
                                    }
                                    hasNotificationAccess -> if (isBn) {
                                        "✅ নোটিফিকেশন অ্যাক্সেস সক্রিয় আছে"
                                    } else {
                                        "✅ Notification Access is active"
                                    }
                                    else -> if (isBn) {
                                        "Android 13/14/15-এ Restricted Setting আনলক গাইড"
                                    } else {
                                        "Unlock 'Restricted setting' on Android 13+"
                                    }
                                },
                                fontSize = 12.sp,
                                color = if (hasNotificationAccess) Color(0xFF059669) else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_restricted_guide_button")
                    ) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = "Close")
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                if (hasNotificationAccess) {
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFECFDF5)),
                        border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = when {
                                isAccessibility && isBn ->
                                    "আপনার ফোনের রিমোট স্ক্রিন কন্ট্রোল (Touch, Swipe, Back/Home, Text) চালু আছে! ওয়েবসাইটের লাইভ স্ক্রিন মনিটর থেকে সরাসরি মোবাইল নিয়ন্ত্রণ করতে পারবেন।"
                                isAccessibility ->
                                    "Remote Screen Control (Touch, Swipe, Back/Home, Text) is active. You can now control this phone directly from Pulse Web Screen Monitor."
                                isBn ->
                                    "আপনার ফোনের সব অ্যাপের (WhatsApp, Messenger, Gmail, bKash ইত্যাদি) নোটিফিকেশন এখন ওয়েবসাইটের সাথে রিয়েল-টাইম সিঙ্ক হচ্ছে!"
                                else ->
                                    "Notifications from all your apps (WhatsApp, Messenger, Gmail, etc.) are actively synced to Pulse Web."
                            },
                            fontSize = 13.sp,
                            color = Color(0xFF065F46),
                            modifier = Modifier.padding(14.dp),
                            lineHeight = 19.sp
                        )
                    }
                } else {
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = Color(0xFFFFFBEB)
                        ),
                        border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = if (isBn) {
                                    "⚠️ যদি 'Restricted setting' পপআপ দেখায়:"
                                } else {
                                    "⚠️ Seeing 'Restricted setting' when enabling Pulse SMS?"
                                },
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = Color(0xFF92400E)
                            )

                            StepItemRow(
                                number = "১",
                                text = when {
                                    isAccessibility && isBn ->
                                        "আগে নিচের '১. অ্যাক্সেসিবিলিটি সেটিংস খুলুন' বাটনে যান → 'Downloaded apps' থেকে Pulse SMS একবার চাপুন (প্রথমবার 'Restricted setting' দেখাবে, OK দিয়ে বের হয়ে আসুন — তবেই App Info-তে আনলক বাটন দৃশ্যমান হবে)।"
                                    isAccessibility ->
                                        "First tap '1. Open Accessibility Settings' below → open 'Downloaded apps' → tap Pulse SMS once (dismiss 'Restricted setting' with OK so Android unlocks the App Info menu option)."
                                    isBn ->
                                        "আগে নিচের '১. নোটিফিকেশন অ্যাক্সেস খুলুন' বাটনে গিয়ে Pulse SMS চাপুন (প্রথমবার 'Restricted setting' দেখালে OK দিন — তবেই App Info-তে আনলক অপশন চালু হবে)।"
                                    else ->
                                        "Tap '1. Open Notification Access' below, tap Pulse SMS once, and press OK if 'Restricted setting' appears so Android exposes the App Info unlock option."
                                }
                            )
                            StepItemRow(
                                number = "২",
                                text = if (isBn) {
                                    "এবার এই গাইডের '২. App Info খুলুন (Restricted আনলক)' বাটনে যান → উপরের ডান কোণায় ⋮ (৩-ডট মেনু) চাপুন → 'Allow restricted settings' সিলেক্ট করে ফোনের পিন/ফিঙ্গারপ্রিন্ট দিন।"
                                } else {
                                    "Now tap '2. Open App Info (Unlock Restricted)' below → tap top-right ⋮ (3-dot menu) → choose 'Allow restricted settings' and confirm PIN/biometric."
                                }
                            )
                            StepItemRow(
                                number = "৩",
                                text = when {
                                    isAccessibility && isBn ->
                                        "আবার '১. অ্যাক্সেসিবিলিটি সেটিংস খুলুন' → Downloaded apps-এ গিয়ে Pulse SMS সুইচ চালু করে Allow দিন!"
                                    isAccessibility ->
                                        "Return to '1. Open Accessibility Settings' → Downloaded apps and toggle Pulse SMS ON!"
                                    isBn ->
                                        "ফিরে এসে আবার '১. নোটিফিকেশন অ্যাক্সেস খুলুন'-এ গিয়ে Pulse SMS সুইচ চালু করে দিন!"
                                    else ->
                                        "Return to '1. Open Notification Access' and toggle Pulse SMS ON!"
                                }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = when {
                            isAccessibility && isBn ->
                                "💡 জরুরি টিপস (Realme / Oppo / ColorOS / Android 13–15): একবার 'Allow restricted settings' অন করলে একই সাথে Notification Access ও Accessibility (স্ক্রিন কন্ট্রোল) দুটোই আনলক হয়ে যায়!"
                            isAccessibility ->
                                "💡 Tip: On ColorOS/Realme/Android 13–15, 'Allow restricted settings' inside App Info ⋮ menu unlocks BOTH Notification Access and Accessibility together."
                            isBn ->
                                "💡 তথ্য: একবার App Info-তে 'Allow restricted settings' দিলে সব অ্যাপ নোটিফিকেশন ও স্ক্রিন কন্ট্রোল দুটোই আনলক হয়ে যায়।"
                            else ->
                                "💡 Tip: Granting 'Allow restricted settings' in App Info ⋮ menu unlocks both Notification Access and Accessibility together."
                        },
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 17.sp
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Action 1: Open System Settings (Notification Listener or Accessibility)
                Button(
                    onClick = onOpenNotificationAccessSettings,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag(
                            if (isAccessibility) "guide_open_accessibility_settings_button"
                            else "guide_open_notif_listener_button"
                        )
                ) {
                    Icon(
                        imageVector = if (isAccessibility) Icons.Default.AccessibilityNew else Icons.Default.NotificationsActive,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = when {
                            hasNotificationAccess && isAccessibility ->
                                if (isBn) "অ্যাক্সেসিবিলিটি সেটিংস দেখুন" else "Open Accessibility Settings"
                            isAccessibility ->
                                if (isBn) "১. অ্যাক্সেসিবিলিটি সেটিংস খুলুন" else "1. Open Accessibility Settings"
                            hasNotificationAccess ->
                                if (isBn) "নোটিফিকেশন অ্যাক্সেস সেটিংস দেখুন" else "Open Notification Access"
                            else ->
                                if (isBn) "১. নোটিফিকেশন অ্যাক্সেস খুলুন" else "1. Open Notification Access"
                        },
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Action 2: Open App Info to tap ⋮ -> Allow restricted settings
                FilledTonalButton(
                    onClick = onOpenAppInfoSettings,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = Color(0xFFF59E0B).copy(alpha = 0.16f),
                        contentColor = Color(0xFFB45309)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("guide_open_app_info_restricted_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.AdminPanelSettings,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isBn) "২. App Info খুলুন (Restricted আনলক)" else "2. Open App Info (Unlock Restricted)",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun StepItemRow(number: String, text: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(Color(0xFFD97706)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = number,
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = text,
            fontSize = 12.sp,
            color = Color(0xFF78350F),
            lineHeight = 17.sp,
            modifier = Modifier.weight(1f)
        )
    }
}
