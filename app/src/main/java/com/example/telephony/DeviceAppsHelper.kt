package com.example.telephony

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Base64
import android.util.Log
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale

data class InstalledAppEntry(
    val packageName: String,
    val appName: String,
    val versionName: String,
    val category: String, // "SOCIAL", "MEDIA", "FINANCE", "BROWSER", "TOOLS", "GAMES", "SYSTEM", "OTHER"
    val isSystemApp: Boolean,
    val apkSizeBytes: Long,
    val lastUpdateMs: Long,
    val isLocked: Boolean,
    val iconBase64: String? = null
)

data class DeviceAppsSnapshot(
    val status: String,
    val apps: List<InstalledAppEntry>,
    val lockedPackages: Set<String>,
    val totalApps: Int,
    val userAppsCount: Int,
    val systemAppsCount: Int,
    val appsJson: String,
    val lockedPackagesJson: String,
    val lastActionPackage: String? = null,
    val lastActionStatus: String? = null,
    val errorMessage: String? = null
)

data class AppControlActionResult(
    val success: Boolean,
    val status: String,
    val message: String
)

/**
 * Play-Policy Compliant Mobile Apps Viewer & Remote Controller.
 * Uses <queries> intent filter (ACTION_MAIN + CATEGORY_LAUNCHER) instead of QUERY_ALL_PACKAGES,
 * supports remote app launch (with heads-up tap fallback if backgrounded), App Info/Settings,
 * Play Store link, official Uninstall prompt, URL launch, and persistent App Lock / Focus Pause.
 */
object DeviceAppsHelper {

    private const val TAG = "DeviceAppsHelper"
    private const val PREFS_NAME = "pulse_device_apps_prefs"
    private const val KEY_LOCKED_PACKAGES_JSON = "locked_packages_json"
    private const val CHANNEL_APP_CONTROL = "pulse_remote_app_control"
    private const val MAX_ICON_COUNT = 36
    private const val MAX_APPS_PER_SYNC = 140

    fun getLockedPackages(context: Context): Set<String> {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LOCKED_PACKAGES_JSON, null) ?: return emptySet()
        return try {
            val arr = JSONArray(raw)
            buildSet {
                for (i in 0 until arr.length()) {
                    val pkg = arr.optString(i).trim()
                    if (pkg.isNotBlank()) add(pkg)
                }
            }
        } catch (_: Exception) {
            emptySet()
        }
    }

    fun setPackageLocked(context: Context, packageName: String, locked: Boolean): Set<String> {
        val cleanPkg = packageName.trim()
        if (cleanPkg.isBlank() || cleanPkg == context.packageName) {
            return getLockedPackages(context)
        }
        val current = getLockedPackages(context).toMutableSet()
        if (locked) current.add(cleanPkg) else current.remove(cleanPkg)
        val arr = JSONArray()
        current.sorted().forEach { arr.put(it) }
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LOCKED_PACKAGES_JSON, arr.toString())
            .apply()
        return current
    }

    suspend fun scanInstalledApps(
        context: Context,
        lastActionPackage: String? = null,
        lastActionStatus: String? = null
    ): DeviceAppsSnapshot = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext ?: context
        val pm = appContext.packageManager
        val lockedSet = getLockedPackages(appContext)

        return@withContext try {
            val mainIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(mainIntent, PackageManager.MATCH_ALL)
            }

            val seenPackages = HashSet<String>()
            val rawList = mutableListOf<InstalledAppEntry>()

            for (info in resolveInfos) {
                val actInfo = info.activityInfo ?: continue
                val pkg = actInfo.packageName ?: continue
                if (!seenPackages.add(pkg)) continue

                val appInfo = try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))
                    } else {
                        @Suppress("DEPRECATION")
                        pm.getApplicationInfo(pkg, 0)
                    }
                } catch (_: Exception) {
                    actInfo.applicationInfo
                }

                val pkgInfo = try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
                    } else {
                        @Suppress("DEPRECATION")
                        pm.getPackageInfo(pkg, 0)
                    }
                } catch (_: Exception) {
                    null
                }

                val label = try {
                    info.loadLabel(pm)?.toString()?.trim()?.takeIf { it.isNotBlank() }
                        ?: appInfo?.loadLabel(pm)?.toString()?.trim()
                        ?: pkg
                } catch (_: Exception) {
                    pkg
                }

                val isSystem = appInfo != null && (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                    (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0

                val apkSize = try {
                    val srcDir = appInfo?.publicSourceDir ?: appInfo?.sourceDir
                    if (!srcDir.isNullOrBlank()) File(srcDir).length().coerceAtLeast(0L) else 0L
                } catch (_: Exception) {
                    0L
                }

                val versionName = pkgInfo?.versionName?.trim()?.ifBlank { "1.0" } ?: "1.0"
                val lastUpdateMs = pkgInfo?.lastUpdateTime ?: 0L
                val category = classifyAppCategory(pkg, label, appInfo)

                rawList.add(
                    InstalledAppEntry(
                        packageName = pkg,
                        appName = label.take(80),
                        versionName = versionName.take(30),
                        category = category,
                        isSystemApp = isSystem,
                        apkSizeBytes = apkSize,
                        lastUpdateMs = lastUpdateMs,
                        isLocked = lockedSet.contains(pkg),
                        iconBase64 = null
                    )
                )
            }

            // Sort: Locked first or User apps first, then alphabetical
            val sorted = rawList.sortedWith(
                compareByDescending<InstalledAppEntry> { it.isLocked }
                    .thenBy { it.isSystemApp }
                    .thenBy { it.appName.lowercase(Locale.ROOT) }
            ).take(MAX_APPS_PER_SYNC)

            // Encode compact icons for top user/priority apps while staying well below Firestore limits
            var iconsEncoded = 0
            val withIcons = sorted.map { entry ->
                val shouldEncodeIcon = iconsEncoded < MAX_ICON_COUNT && (!entry.isSystemApp || entry.isLocked)
                if (shouldEncodeIcon) {
                    val b64 = encodeAppIconBase64(pm, entry.packageName)
                    if (!b64.isNullOrBlank()) {
                        iconsEncoded++
                        entry.copy(iconBase64 = b64)
                    } else {
                        entry
                    }
                } else {
                    entry
                }
            }

            val userCount = withIcons.count { !it.isSystemApp }
            val systemCount = withIcons.count { it.isSystemApp }
            val appsJson = serializeAppsJson(withIcons)
            val lockedJson = serializeLockedJson(lockedSet)

            DeviceAppsSnapshot(
                status = "READY",
                apps = withIcons,
                lockedPackages = lockedSet,
                totalApps = withIcons.size,
                userAppsCount = userCount,
                systemAppsCount = systemCount,
                appsJson = appsJson,
                lockedPackagesJson = lockedJson,
                lastActionPackage = lastActionPackage,
                lastActionStatus = lastActionStatus
            )
        } catch (e: Exception) {
            Log.e(TAG, "scanInstalledApps error: ${e.message}", e)
            DeviceAppsSnapshot(
                status = "ERROR",
                apps = emptyList(),
                lockedPackages = lockedSet,
                totalApps = 0,
                userAppsCount = 0,
                systemAppsCount = 0,
                appsJson = "[]",
                lockedPackagesJson = serializeLockedJson(lockedSet),
                lastActionPackage = lastActionPackage,
                lastActionStatus = lastActionStatus,
                errorMessage = e.message?.take(240) ?: "অ্যাপ তালিকা স্ক্যান করা যায়নি"
            )
        }
    }

    fun launchApp(context: Context, packageName: String): AppControlActionResult {
        val cleanPkg = packageName.trim()
        if (cleanPkg.isBlank()) {
            return AppControlActionResult(false, "ERROR", "অ্যাপ প্যাকেজ পাওয়া যায়নি")
        }
        val locked = getLockedPackages(context)
        if (locked.contains(cleanPkg)) {
            val label = resolveAppLabel(context, cleanPkg)
            return AppControlActionResult(
                false,
                "LOCKED_BLOCKED",
                "🔒 '$label' ওয়েবসাইট থেকে লক করা আছে — ওপেন করতে আগে আনলক করুন।"
            )
        }
        val launchIntent = context.packageManager.getLaunchIntentForPackage(cleanPkg)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        } ?: return AppControlActionResult(false, "ERROR", "এই অ্যাপটি সরাসরি লঞ্চযোগ্য নয়")

        val appLabel = resolveAppLabel(context, cleanPkg)
        return try {
            context.startActivity(launchIntent)
            // Also post a non-intrusive control notification if triggered from background service
            if (!PulseKeepAliveService.isUiForeground) {
                postRemoteControlNotification(
                    context = context,
                    title = "📱 ওয়েবসাইট থেকে ওপেন: $appLabel",
                    body = "স্ক্রিনে খুলে না গেলে এখানে ট্যাপ করুন।",
                    intent = launchIntent,
                    notifId = ("launch_$cleanPkg").hashCode()
                )
            }
            AppControlActionResult(true, "ACTION_DONE", "▶️ '$appLabel' ফোনে ওপেন করা হয়েছে!")
        } catch (e: Exception) {
            Log.w(TAG, "Direct startActivity blocked/failed for $cleanPkg: ${e.message}")
            postRemoteControlNotification(
                context = context,
                title = "📱 '$appLabel' ওপেন করুন",
                body = "ওয়েবসাইট থেকে অ্যাপটি খোলার রিকোয়েস্ট এসেছে — খুলতে ট্যাপ করুন।",
                intent = launchIntent,
                notifId = ("launch_$cleanPkg").hashCode()
            )
            AppControlActionResult(
                true,
                "ACTION_DONE",
                "🔔 ব্যাকগ্রাউন্ড সীমাবদ্ধতার কারণে ফোনে '$appLabel' খোলার নোটিফিকেশন পাঠানো হয়েছে!"
            )
        }
    }

    fun openAppInfo(context: Context, packageName: String): AppControlActionResult {
        val cleanPkg = packageName.trim()
        if (cleanPkg.isBlank()) return AppControlActionResult(false, "ERROR", "অবৈধ প্যাকেজ")
        val appLabel = resolveAppLabel(context, cleanPkg)
        val settingsIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:$cleanPkg")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(settingsIntent)
            if (!PulseKeepAliveService.isUiForeground) {
                postRemoteControlNotification(
                    context = context,
                    title = "⚙️ অ্যাপ সেটিংস: $appLabel",
                    body = "পারমিশন বা ফোর্স-স্টপ করতে এখানে ট্যাপ করুন।",
                    intent = settingsIntent,
                    notifId = ("info_$cleanPkg").hashCode()
                )
            }
            AppControlActionResult(true, "ACTION_DONE", "⚙️ '$appLabel' এর অ্যাপ সেটিংস খোলা হয়েছে!")
        } catch (e: Exception) {
            postRemoteControlNotification(
                context = context,
                title = "⚙️ অ্যাপ সেটিংস: $appLabel",
                body = "অ্যাপ ইনফো খুলতে ট্যাপ করুন।",
                intent = settingsIntent,
                notifId = ("info_$cleanPkg").hashCode()
            )
            AppControlActionResult(true, "ACTION_DONE", "🔔 '$appLabel' সেটিংসের নোটিফিকেশন পাঠানো হয়েছে!")
        }
    }

    fun openStorePage(context: Context, packageName: String): AppControlActionResult {
        val cleanPkg = packageName.trim()
        if (cleanPkg.isBlank()) return AppControlActionResult(false, "ERROR", "অবৈধ প্যাকেজ")
        val appLabel = resolveAppLabel(context, cleanPkg)
        val storeIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://play.google.com/store/apps/details?id=$cleanPkg")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(storeIntent)
            AppControlActionResult(true, "ACTION_DONE", "🛍️ '$appLabel' Play Store পেজ খোলা হয়েছে!")
        } catch (e: Exception) {
            postRemoteControlNotification(
                context = context,
                title = "🛍️ Play Store: $appLabel",
                body = "স্টোর পেজ খুলতে ট্যাপ করুন।",
                intent = storeIntent,
                notifId = ("store_$cleanPkg").hashCode()
            )
            AppControlActionResult(true, "ACTION_DONE", "🔔 Play Store লিংক নোটিফিকেশন পাঠানো হয়েছে!")
        }
    }

    fun requestUninstallApp(context: Context, packageName: String): AppControlActionResult {
        val cleanPkg = packageName.trim()
        if (cleanPkg.isBlank()) return AppControlActionResult(false, "ERROR", "অবৈধ প্যাকেজ")
        if (cleanPkg == context.packageName) {
            return AppControlActionResult(false, "ERROR", "Pulse SMS নিজে আনইনস্টল করা যাবে না")
        }
        val appLabel = resolveAppLabel(context, cleanPkg)
        val delIntent = Intent(Intent.ACTION_DELETE, Uri.parse("package:$cleanPkg")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(delIntent)
            if (!PulseKeepAliveService.isUiForeground) {
                postRemoteControlNotification(
                    context = context,
                    title = "🗑️ আনইনস্টল অনুরোধ: $appLabel",
                    body = "অ্যাপটি আনইনস্টল নিশ্চিত করতে এখানে ট্যাপ করুন।",
                    intent = delIntent,
                    notifId = ("del_$cleanPkg").hashCode()
                )
            }
            AppControlActionResult(true, "ACTION_DONE", "🗑️ ফোনে '$appLabel' আনইনস্টল কনফার্মেশন পাঠানো হয়েছে!")
        } catch (e: Exception) {
            postRemoteControlNotification(
                context = context,
                title = "🗑️ আনইনস্টল অনুরোধ: $appLabel",
                body = "আনইনস্টল ডায়ালগ খুলতে ট্যাপ করুন।",
                intent = delIntent,
                notifId = ("del_$cleanPkg").hashCode()
            )
            AppControlActionResult(true, "ACTION_DONE", "🔔 '$appLabel' আনইনস্টল নোটিফিকেশন পাঠানো হয়েছে!")
        }
    }

    fun openUrlOnPhone(context: Context, rawUrl: String): AppControlActionResult {
        val trimmed = rawUrl.trim()
        val normalized = if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else if (trimmed.contains(".")) {
            "https://$trimmed"
        } else {
            return AppControlActionResult(false, "ERROR", "সঠিক ওয়েবসাইট লিংক লিখুন (https://...)")
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(normalized)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            if (!PulseKeepAliveService.isUiForeground) {
                postRemoteControlNotification(
                    context = context,
                    title = "🌐 ওয়েবসাইট থেকে পাঠানো লিংক",
                    body = normalized,
                    intent = intent,
                    notifId = ("url_$normalized").hashCode()
                )
            }
            AppControlActionResult(true, "ACTION_DONE", "🌐 ফোনের ব্রাউজারে লিংক খোলা হয়েছে!")
        } catch (e: Exception) {
            postRemoteControlNotification(
                context = context,
                title = "🌐 ওয়েবসাইট থেকে পাঠানো লিংক",
                body = normalized,
                intent = intent,
                notifId = ("url_$normalized").hashCode()
            )
            AppControlActionResult(true, "ACTION_DONE", "🔔 ব্রাউজারে খোলার জন্য ফোনে নোটিফিকেশন পাঠানো হয়েছে!")
        }
    }

    fun resolveAppLabel(context: Context, packageName: String): String {
        return try {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(packageName, 0)
            }
            pm.getApplicationLabel(info)?.toString()?.trim()?.ifBlank { packageName } ?: packageName
        } catch (_: Exception) {
            packageName
        }
    }

    private fun postRemoteControlNotification(
        context: Context,
        title: String,
        body: String,
        intent: Intent,
        notifId: Int
    ) {
        try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val ch = NotificationChannel(
                    CHANNEL_APP_CONTROL,
                    "Remote App Control",
                    NotificationManager.IMPORTANCE_HIGH
                )
                nm.createNotificationChannel(ch)
            }
            val pi = PendingIntent.getActivity(
                context,
                notifId,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notif = NotificationCompat.Builder(context, CHANNEL_APP_CONTROL)
                .setSmallIcon(android.R.drawable.sym_def_app_icon)
                .setContentTitle(title)
                .setContentText(body)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pi)
                .build()
            nm.notify(notifId, notif)
        } catch (e: Exception) {
            Log.w(TAG, "postRemoteControlNotification error: ${e.message}")
        }
    }

    private fun encodeAppIconBase64(pm: PackageManager, packageName: String): String? {
        return try {
            val drawable = pm.getApplicationIcon(packageName)
            val bmp = drawableToScaledBitmap(drawable, 32)
            val out = ByteArrayOutputStream()
            val fmt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
            }
            bmp.compress(fmt, 55, out)
            bmp.recycle()
            val bytes = out.toByteArray()
            if (bytes.size > 1600) null else Base64.encodeToString(bytes, Base64.NO_WRAP)
        } catch (_: Throwable) {
            null
        }
    }

    private fun drawableToScaledBitmap(drawable: Drawable, targetPx: Int): Bitmap {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            return Bitmap.createScaledBitmap(drawable.bitmap, targetPx, targetPx, true)
        }
        val bmp = Bitmap.createBitmap(targetPx, targetPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bmp
    }

    private fun classifyAppCategory(pkg: String, label: String, appInfo: ApplicationInfo?): String {
        val p = pkg.lowercase(Locale.ROOT)
        val n = label.lowercase(Locale.ROOT)
        if (p.contains("whatsapp") || p.contains("telegram") || p.contains("imo") ||
            p.contains("facebook") || p.contains("orca") || p.contains("instagram") ||
            p.contains("messenger") || p.contains("snapchat") || p.contains("viber") ||
            p.contains("tiktok") || p.contains("linkedin") || p.contains("twitter") || p.contains("x.android")
        ) {
            return "SOCIAL"
        }
        if (p.contains("bkash") || p.contains("nagad") || p.contains("rocket") ||
            p.contains("upay") || p.contains("bank") || p.contains("wallet") ||
            p.contains("paypal") || n.contains("bkash") || n.contains("nagad") || n.contains("pay")
        ) {
            return "FINANCE"
        }
        if (p.contains("chrome") || p.contains("firefox") || p.contains("opera") ||
            p.contains("edge") || p.contains("brave") || p.contains("browser")
        ) {
            return "BROWSER"
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && appInfo != null) {
            when (appInfo.category) {
                ApplicationInfo.CATEGORY_SOCIAL -> return "SOCIAL"
                ApplicationInfo.CATEGORY_AUDIO,
                ApplicationInfo.CATEGORY_VIDEO,
                ApplicationInfo.CATEGORY_IMAGE -> return "MEDIA"
                ApplicationInfo.CATEGORY_GAME -> return "GAMES"
                ApplicationInfo.CATEGORY_PRODUCTIVITY,
                ApplicationInfo.CATEGORY_MAPS,
                ApplicationInfo.CATEGORY_NEWS -> return "TOOLS"
            }
        }
        if (p.contains("youtube") || p.contains("spotify") || p.contains("camera") ||
            p.contains("gallery") || p.contains("photos") || p.contains("music") || p.contains("video")
        ) {
            return "MEDIA"
        }
        val isSys = appInfo != null && (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
            (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
        return if (isSys) "SYSTEM" else "TOOLS"
    }

    private fun serializeAppsJson(apps: List<InstalledAppEntry>): String {
        val arr = JSONArray()
        var approxSize = 2
        for (a in apps) {
            val obj = JSONObject().apply {
                put("pkg", a.packageName)
                put("name", a.appName)
                put("ver", a.versionName)
                put("cat", a.category)
                put("sys", a.isSystemApp)
                put("size", a.apkSizeBytes)
                put("upd", a.lastUpdateMs)
                put("locked", a.isLocked)
                if (!a.iconBase64.isNullOrBlank()) {
                    put("ico", a.iconBase64)
                }
            }
            val serialized = obj.toString()
            if (approxSize + serialized.length + 2 > 340_000) break
            approxSize += serialized.length + 1
            arr.put(obj)
        }
        return arr.toString()
    }

    private fun serializeLockedJson(locked: Set<String>): String {
        val arr = JSONArray()
        locked.sorted().forEach { arr.put(it) }
        return arr.toString()
    }

    fun formatApkSize(bytes: Long): String {
        if (bytes <= 0L) return "--"
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb < 1.0) {
            String.format(Locale.US, "%.0f KB", bytes / 1024.0)
        } else {
            String.format(Locale.US, "%.1f MB", mb)
        }
    }
}
