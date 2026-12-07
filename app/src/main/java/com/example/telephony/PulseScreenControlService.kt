package com.example.telephony

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Path
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.DisplayMetrics
import android.util.Log
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.data.repository.QrPairingManager
import com.example.data.repository.ScreenControlCommand
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Optional User-Enabled AccessibilityService allowing the paired Pulse SMS Website
 * to perform remote touch gestures (tap, swipe, long-press, scroll), system navigation
 * (Back, Home, Recents, Notifications, Quick Settings, Lock Screen), volume control,
 * and remote text input when live Screen Monitor is active.
 */
class PulseScreenControlService : AccessibilityService() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onServiceConnected() {
        super.onServiceConnected()
        activeInstance = this
        _isServiceConnected.value = true
        _lastActionFeedback.value = "স্ক্রিন কন্ট্রোল সার্ভিস সক্রিয়"
        Log.i(TAG, "PulseScreenControlService connected")
        val (w, h) = resolveRealScreenSize()
        serviceScope.launch {
            val targets = QrPairingManager.getAllTargetSessionIds(applicationContext)
            targets.take(3).forEach { sid ->
                QrPairingManager.publishScreenControlState(
                    context = applicationContext,
                    sessionId = sid,
                    controlEnabled = true,
                    status = "READY",
                    screenWidth = w,
                    screenHeight = h,
                    lastActionResult = "স্ক্রিন কন্ট্রোল চালু হয়েছে"
                )
            }
            QrPairingManager.syncFeatureHealthToPairedSessions(applicationContext)
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Intentional no-op: only executes explicit user-requested commands from paired Web.
    }

    override fun onInterrupt() {
        Log.w(TAG, "PulseScreenControlService interrupted")
    }

    override fun onUnbind(intent: Intent?): Boolean {
        if (activeInstance === this) {
            activeInstance = null
        }
        _isServiceConnected.value = false
        syncDisabledStatusAsync()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (activeInstance === this) {
            activeInstance = null
        }
        _isServiceConnected.value = false
        syncDisabledStatusAsync()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun syncDisabledStatusAsync() {
        val appCtx = applicationContext ?: return
        CoroutineScope(Dispatchers.IO).launch {
            val targets = QrPairingManager.getAllTargetSessionIds(appCtx)
            targets.take(3).forEach { sid ->
                QrPairingManager.publishScreenControlState(
                    context = appCtx,
                    sessionId = sid,
                    controlEnabled = false,
                    status = "PERMISSION_NEEDED",
                    lastActionResult = "স্ক্রিন কন্ট্রোল সার্ভিস বন্ধ রয়েছে"
                )
            }
            QrPairingManager.syncFeatureHealthToPairedSessions(appCtx)
        }
    }

    private fun resolveRealScreenSize(): Pair<Int, Int> {
        return try {
            val wm = getSystemService(Context.WINDOW_SERVICE) as? WindowManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && wm != null) {
                val bounds = wm.currentWindowMetrics.bounds
                Pair(bounds.width().coerceAtLeast(360), bounds.height().coerceAtLeast(640))
            } else {
                val dm = DisplayMetrics()
                @Suppress("DEPRECATION")
                wm?.defaultDisplay?.getRealMetrics(dm)
                val w = if (dm.widthPixels > 0) dm.widthPixels else resources.displayMetrics.widthPixels
                val h = if (dm.heightPixels > 0) dm.heightPixels else resources.displayMetrics.heightPixels
                Pair(w.coerceAtLeast(360), h.coerceAtLeast(640))
            }
        } catch (_: Throwable) {
            val dm = resources.displayMetrics
            Pair(dm.widthPixels.coerceAtLeast(360), dm.heightPixels.coerceAtLeast(640))
        }
    }

    private fun performCommand(
        cmd: ScreenControlCommand,
        onComplete: (ok: Boolean, w: Int, h: Int, msg: String) -> Unit
    ) {
        mainHandler.post {
            val (screenW, screenH) = resolveRealScreenSize()
            try {
                when (cmd.action) {
                    "PING_STATUS" -> {
                        onComplete(true, screenW, screenH, "স্ক্রিন কন্ট্রোল প্রস্তুত (${screenW}x${screenH})")
                    }

                    "TAP" -> {
                        val px = (cmd.xNorm.coerceIn(0.005, 0.995) * screenW).toFloat()
                        val py = (cmd.yNorm.coerceIn(0.005, 0.995) * screenH).toFloat()
                        val dur = cmd.durationMs.coerceIn(25L, 250L)
                        dispatchSingleStroke(px, py, px, py, dur) { dispatched ->
                            val msg = if (dispatched) "ট্যাপ সম্পন্ন (${px.toInt()}, ${py.toInt()})" else "ট্যাপ ব্যর্থ হয়েছে"
                            recordFeedback(dispatched, msg)
                            onComplete(dispatched, screenW, screenH, msg)
                        }
                    }

                    "LONG_PRESS" -> {
                        val px = (cmd.xNorm.coerceIn(0.005, 0.995) * screenW).toFloat()
                        val py = (cmd.yNorm.coerceIn(0.005, 0.995) * screenH).toFloat()
                        val dur = cmd.durationMs.coerceIn(500L, 1800L)
                        dispatchSingleStroke(px, py, px, py, dur) { dispatched ->
                            val msg = if (dispatched) "লং-প্রেস সম্পন্ন (${px.toInt()}, ${py.toInt()})" else "লং-প্রেস ব্যর্থ"
                            recordFeedback(dispatched, msg)
                            onComplete(dispatched, screenW, screenH, msg)
                        }
                    }

                    "SWIPE" -> {
                        val sx = (cmd.xNorm.coerceIn(0.01, 0.99) * screenW).toFloat()
                        val sy = (cmd.yNorm.coerceIn(0.01, 0.99) * screenH).toFloat()
                        val ex = (cmd.endXNorm.coerceIn(0.01, 0.99) * screenW).toFloat()
                        val ey = (cmd.endYNorm.coerceIn(0.01, 0.99) * screenH).toFloat()
                        val dur = cmd.durationMs.coerceIn(120L, 1500L)
                        dispatchSingleStroke(sx, sy, ex, ey, dur) { dispatched ->
                            val msg = if (dispatched) "সোয়াইপ সম্পন্ন" else "সোয়াইপ ব্যর্থ"
                            recordFeedback(dispatched, msg)
                            onComplete(dispatched, screenW, screenH, msg)
                        }
                    }

                    "SCROLL_UP" -> {
                        val cx = screenW * 0.5f
                        dispatchSingleStroke(cx, screenH * 0.34f, cx, screenH * 0.74f, 320L) { dispatched ->
                            val msg = if (dispatched) "উপরে স্ক্রল সম্পন্ন" else "স্ক্রল ব্যর্থ"
                            recordFeedback(dispatched, msg)
                            onComplete(dispatched, screenW, screenH, msg)
                        }
                    }

                    "SCROLL_DOWN" -> {
                        val cx = screenW * 0.5f
                        dispatchSingleStroke(cx, screenH * 0.74f, cx, screenH * 0.30f, 320L) { dispatched ->
                            val msg = if (dispatched) "নিচে স্ক্রল সম্পন্ন" else "স্ক্রল ব্যর্থ"
                            recordFeedback(dispatched, msg)
                            onComplete(dispatched, screenW, screenH, msg)
                        }
                    }

                    "BACK" -> {
                        val ok = performGlobalAction(GLOBAL_ACTION_BACK)
                        val msg = if (ok) "◀ ব্যাক বাটন কাজ করেছে" else "ব্যাক অ্যাকশন ব্যর্থ"
                        recordFeedback(ok, msg)
                        onComplete(ok, screenW, screenH, msg)
                    }

                    "HOME" -> {
                        val ok = performGlobalAction(GLOBAL_ACTION_HOME)
                        val msg = if (ok) "● হোম স্ক্রিন ওপেন" else "হোম অ্যাকশন ব্যর্থ"
                        recordFeedback(ok, msg)
                        onComplete(ok, screenW, screenH, msg)
                    }

                    "RECENTS" -> {
                        val ok = performGlobalAction(GLOBAL_ACTION_RECENTS)
                        val msg = if (ok) "▢ রিসেন্ট অ্যাপস ওপেন" else "রিসেন্টস অ্যাকশন ব্যর্থ"
                        recordFeedback(ok, msg)
                        onComplete(ok, screenW, screenH, msg)
                    }

                    "NOTIFICATIONS" -> {
                        val ok = performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
                        val msg = if (ok) "🔔 নোটিফিকেশন বার খোলা হয়েছে" else "নোটিফিকেশন বার খোলা যায়নি"
                        recordFeedback(ok, msg)
                        onComplete(ok, screenW, screenH, msg)
                    }

                    "QUICK_SETTINGS" -> {
                        val ok = performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
                        val msg = if (ok) "⚙️ কুইক সেটিংস খোলা হয়েছে" else "কুইক সেটিংস খোলা যায়নি"
                        recordFeedback(ok, msg)
                        onComplete(ok, screenW, screenH, msg)
                    }

                    "POWER_DIALOG" -> {
                        val ok = performGlobalAction(GLOBAL_ACTION_POWER_DIALOG)
                        val msg = if (ok) "⏻ পাওয়ার মেনু খোলা হয়েছে" else "পাওয়ার মেনু খোলা যায়নি"
                        recordFeedback(ok, msg)
                        onComplete(ok, screenW, screenH, msg)
                    }

                    "LOCK_SCREEN" -> {
                        val ok = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                            performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
                        } else {
                            false
                        }
                        val msg = if (ok) "🔒 স্ক্রিন লক করা হয়েছে" else "Android 9+ ডিভাইসে স্ক্রিন লক সমর্থিত"
                        recordFeedback(ok, msg)
                        onComplete(ok, screenW, screenH, msg)
                    }

                    "VOLUME_UP", "VOLUME_DOWN" -> {
                        val audioMgr = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                        if (audioMgr != null) {
                            val dir = if (cmd.action == "VOLUME_UP") AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER
                            audioMgr.adjustStreamVolume(AudioManager.STREAM_MUSIC, dir, AudioManager.FLAG_SHOW_UI)
                            val msg = if (cmd.action == "VOLUME_UP") "🔊 ভলিউম বাড়ানো হয়েছে" else "🔉 ভলিউম কমানো হয়েছে"
                            recordFeedback(true, msg)
                            onComplete(true, screenW, screenH, msg)
                        } else {
                            onComplete(false, screenW, screenH, "AudioManager পাওয়া যায়নি")
                        }
                    }

                    "INPUT_TEXT" -> {
                        val text = cmd.inputText
                        val (ok, msg) = inputTextIntoFocusedField(text)
                        recordFeedback(ok, msg)
                        onComplete(ok, screenW, screenH, msg)
                    }

                    else -> {
                        onComplete(false, screenW, screenH, "অজানা কন্ট্রোল কমান্ড: ${cmd.action}")
                    }
                }
            } catch (t: Throwable) {
                Log.e(TAG, "Screen control command failed: ${t.message}", t)
                val msg = t.localizedMessage ?: "স্ক্রিন কন্ট্রোল ব্যর্থ"
                recordFeedback(false, msg)
                onComplete(false, screenW, screenH, msg)
            }
        }
    }

    private fun dispatchSingleStroke(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        durationMs: Long,
        onDone: (Boolean) -> Unit
    ) {
        val path = Path().apply {
            moveTo(startX, startY)
            if (startX != endX || startY != endY) {
                lineTo(endX, endY)
            }
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs.coerceIn(20L, 4500L))
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        val ok = dispatchGesture(
            gesture,
            object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    onDone(true)
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    onDone(false)
                }
            },
            mainHandler
        )
        if (!ok) {
            onDone(false)
        }
    }

    private fun inputTextIntoFocusedField(text: String): Pair<Boolean, String> {
        if (text.isEmpty()) return Pair(false, "খালি টেক্সট পাঠানো যাবে না")
        val root = rootInActiveWindow
        var target: AccessibilityNodeInfo? = root?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        if (target == null && root != null) {
            target = findFirstEditableNode(root)
        }
        if (target == null) {
            return Pair(false, "ফোনে কোনো টেক্সট ইনপুট বক্স ফোকাস করা নেই (আগে বক্সে ট্যাপ করুন)")
        }

        val existing = if (target.text != null && target.hintText == null) {
            target.text.toString()
        } else {
            ""
        }
        val combined = if (existing.isNotEmpty() && existing != text) "$existing$text" else text
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, combined)
        }
        var ok = target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        if (!ok) {
            try {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("PulseText", text))
                ok = target.performAction(AccessibilityNodeInfo.ACTION_PASTE)
            } catch (_: Throwable) {}
        }
        return if (ok) {
            Pair(true, "⌨️ টেক্সট টাইপ সম্পন্ন: ${text.take(25)}")
        } else {
            Pair(false, "বর্তমান বক্সে রিমোট টেক্সট লেখা যায়নি")
        }
    }

    private fun findFirstEditableNode(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isEditable && node.isVisibleToUser) return node
        for (i in 0 until node.childCount) {
            val found = findFirstEditableNode(node.getChild(i))
            if (found != null) return found
        }
        return null
    }

    private fun recordFeedback(ok: Boolean, msg: String) {
        if (ok) {
            _executedCount.value = _executedCount.value + 1
        }
        _lastActionFeedback.value = msg
    }

    companion object {
        private const val TAG = "PulseScreenControl"

        @Volatile
        private var activeInstance: PulseScreenControlService? = null

        private val _isServiceConnected = MutableStateFlow(false)
        val isServiceConnected: StateFlow<Boolean> = _isServiceConnected.asStateFlow()

        private val _executedCount = MutableStateFlow(0)
        val executedCount: StateFlow<Int> = _executedCount.asStateFlow()

        private val _lastActionFeedback = MutableStateFlow<String?>(null)
        val lastActionFeedback: StateFlow<String?> = _lastActionFeedback.asStateFlow()

        fun isServiceReady(context: Context? = null): Boolean {
            if (activeInstance != null) return true
            return context != null && isEnabledInSystemSettings(context)
        }

        fun isEnabledInSystemSettings(context: Context): Boolean {
            if (activeInstance != null) return true
            return try {
                val expected = ComponentName(context.packageName, PulseScreenControlService::class.java.name).flattenToString()
                val shortExpected = ComponentName(context.packageName, ".telephony.PulseScreenControlService").flattenToString()
                val enabled = Settings.Secure.getString(
                    context.contentResolver,
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
                ) ?: return false
                val accEnabled = Settings.Secure.getInt(context.contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 0) == 1
                accEnabled && (
                    enabled.contains(expected, ignoreCase = true) ||
                        enabled.contains(shortExpected, ignoreCase = true) ||
                        enabled.contains(PulseScreenControlService::class.java.simpleName, ignoreCase = true)
                    )
            } catch (_: Throwable) {
                false
            }
        }

        fun openAccessibilitySettings(context: Context): Boolean {
            val componentFlat = ComponentName(
                context.packageName,
                PulseScreenControlService::class.java.name
            ).flattenToString()
            return try {
                val args = Bundle().apply {
                    putString(":settings:fragment_args_key", componentFlat)
                }
                val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                    putExtra(":settings:fragment_args_key", componentFlat)
                    putExtra(":settings:show_fragment_args", args)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                true
            } catch (_: Throwable) {
                try {
                    val fallbackIntent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(fallbackIntent)
                    true
                } catch (t: Throwable) {
                    Log.w(TAG, "Could not open accessibility settings: ${t.message}")
                    false
                }
            }
        }

        fun executeRemoteAction(
            cmd: ScreenControlCommand,
            onComplete: (ok: Boolean, w: Int, h: Int, msg: String) -> Unit
        ): Boolean {
            val instance = activeInstance ?: return false
            instance.performCommand(cmd, onComplete)
            return true
        }
    }
}
