package com.example.telephony

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.util.Base64
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.repository.QrPairingManager
import com.example.data.repository.SmsRepository
import com.example.webrtc.PulseWebRtcManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Dedicated Play-Policy & Android 14+ compliant Foreground Service (`foregroundServiceType="mediaProjection"`)
 * for user-consented live mobile screen monitoring from the paired Pulse SMS Website.
 *
 * Keeps the active MediaProjection + single VirtualDisplay alive while enabled so the paired Website
 * can view live screen frames, pause/resume without re-prompting, switch SD/HD quality, and capture HD screenshots.
 */
class ScreenMonitorService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var repository: SmsRepository? = null

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var captureThread: HandlerThread? = null
    private var captureHandler: Handler? = null

    private var captureWidth: Int = 540
    private var captureHeight: Int = 1170
    private var activeSessionId: String? = null

    private val uploadInFlight = AtomicBoolean(false)
    private val pendingHdCapture = AtomicBoolean(false)
    private val lastFrameUploadedMs = AtomicLong(0L)
    private var hdSeqCounter = 0

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            Log.i(TAG, "System stopped MediaProjection session")
            Handler(Looper.getMainLooper()).post {
                stopSelfCleanly(publishStopped = true, reason = "সিস্টেম থেকে স্ক্রিন মনিটর বন্ধ করা হয়েছে")
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        activeInstance = this
        _isServiceRunning.value = true
        repository = SmsRepository(applicationContext)
        ensureNotificationChannel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        when (action) {
            ACTION_STOP_SERVICE -> {
                stopSelfCleanly(publishStopped = true)
                return START_NOT_STICKY
            }

            ACTION_GRANT_AND_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                @Suppress("DEPRECATION")
                val resultData: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }
                val startStreaming = intent.getBooleanExtra(EXTRA_START_STREAMING, true)
                val requestedSid = intent.getStringExtra(EXTRA_SESSION_ID)?.takeIf { it.isNotBlank() }
                val requestedQuality = intent.getStringExtra(EXTRA_QUALITY)?.takeIf { it == "SD" || it == "HD" }

                if (resultCode != Activity.RESULT_OK || resultData == null) {
                    Log.w(TAG, "Invalid MediaProjection resultCode=$resultCode; cannot start foreground projection")
                    _isPermissionGranted.value = false
                    _isStreaming.value = false
                    _errorMessage.value = "স্ক্রিন মনিটর পারমিশন বাতিল করা হয়েছে"
                    stopSelf()
                    return START_NOT_STICKY
                }

                if (!startMediaProjectionForeground()) {
                    _isPermissionGranted.value = false
                    _isStreaming.value = false
                    _errorMessage.value = "Android স্ক্রিন মনিটর সার্ভিস চালু করতে পারেনি"
                    stopSelf()
                    return START_NOT_STICKY
                }

                if (requestedSid != null) activeSessionId = requestedSid
                if (requestedQuality != null) _qualityMode.value = requestedQuality

                initProjection(resultCode, resultData, startStreaming)
                return START_NOT_STICKY
            }

            ACTION_PAUSE_STREAM -> {
                setStreamingInternal(false, intent.getStringExtra(EXTRA_SESSION_ID))
                return START_NOT_STICKY
            }

            ACTION_START_STREAM -> {
                if (_isPermissionGranted.value && mediaProjection != null) {
                    setStreamingInternal(true, intent.getStringExtra(EXTRA_SESSION_ID))
                } else {
                    stopSelf()
                }
                return START_NOT_STICKY
            }

            ACTION_CAPTURE_HD -> {
                if (_isPermissionGranted.value && mediaProjection != null) {
                    triggerHdSnapshotInternal(intent.getStringExtra(EXTRA_SESSION_ID))
                }
                return START_NOT_STICKY
            }

            ACTION_SET_QUALITY -> {
                val q = intent.getStringExtra(EXTRA_QUALITY)?.takeIf { it == "SD" || it == "HD" } ?: "SD"
                _qualityMode.value = q
                publishStateToCloud(
                    sessionOverride = intent.getStringExtra(EXTRA_SESSION_ID),
                    status = if (_isStreaming.value) "ACTIVE" else "READY",
                    permissionGranted = _isPermissionGranted.value,
                    quality = q,
                    errorMessage = ""
                )
                return START_NOT_STICKY
            }

            else -> {
                if (!_isPermissionGranted.value) {
                    stopSelf()
                }
                return START_NOT_STICKY
            }
        }
    }

    override fun onDestroy() {
        if (activeInstance === this) {
            activeInstance = null
        }
        releaseProjectionResources()
        _isServiceRunning.value = false
        _isPermissionGranted.value = false
        _isStreaming.value = false
        _latestPreviewJpeg.value = null
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startMediaProjectionForeground(): Boolean {
        return try {
            val notif = buildNotification(isStreaming = _isStreaming.value)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notif,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                )
            } else {
                startForeground(NOTIFICATION_ID, notif)
            }
            true
        } catch (t: Throwable) {
            Log.e(TAG, "Failed starting foreground mediaProjection service: ${t.message}", t)
            false
        }
    }

    private fun initProjection(resultCode: Int, resultData: Intent, startStreaming: Boolean) {
        releaseProjectionResources()
        try {
            val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
                ?: throw IllegalStateException("MediaProjectionManager unavailable")
            val projection = mgr.getMediaProjection(resultCode, resultData)
                ?: throw IllegalStateException("MediaProjection token null")
            mediaProjection = projection

            val metrics = applicationContext.resources.displayMetrics
            val rawW = metrics.widthPixels.coerceAtLeast(360)
            val rawH = metrics.heightPixels.coerceAtLeast(640)
            val densityDpi = metrics.densityDpi.coerceAtLeast(160)

            // Keep single VirtualDisplay capped cleanly around 900px max dimension so both SD & HD stay crisp & fast
            val maxVirtualDim = 900f
            val scale = minOf(maxVirtualDim / rawW, maxVirtualDim / rawH, 1f)
            captureWidth = ((rawW * scale).toInt().coerceAtLeast(320) / 2) * 2
            captureHeight = ((rawH * scale).toInt().coerceAtLeast(480) / 2) * 2

            val thread = HandlerThread("PulseScreenCapture").apply { start() }
            captureThread = thread
            val handler = Handler(thread.looper)
            captureHandler = handler

            // Required on Android 14+ (API 34+) BEFORE createVirtualDisplay
            projection.registerCallback(projectionCallback, Handler(Looper.getMainLooper()))

            val reader = ImageReader.newInstance(captureWidth, captureHeight, PixelFormat.RGBA_8888, 2)
            imageReader = reader
            reader.setOnImageAvailableListener({ r ->
                handleImageAvailable(r)
            }, handler)

            virtualDisplay = projection.createVirtualDisplay(
                "PulseScreenMonitor",
                captureWidth,
                captureHeight,
                densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                handler
            )

            _isPermissionGranted.value = true
            _frameCount.value = 0
            _errorMessage.value = null
            _isStreaming.value = startStreaming
            if (startStreaming) {
                pendingHdCapture.set(true) // Capture immediate clean initial frame for Website!
            }
            updateNotification()
            PulseWebRtcManager.retryPendingScreenOfferIfAny(applicationContext)

            serviceScope.launch {
                val targets = QrPairingManager.getAllTargetSessionIds(applicationContext, activeSessionId)
                val statusStr = if (startStreaming) "ACTIVE" else "READY"
                targets.take(3).forEach { sid ->
                    QrPairingManager.publishScreenMonitorState(
                        context = applicationContext,
                        sessionId = sid,
                        status = statusStr,
                        permissionGranted = true,
                        quality = _qualityMode.value,
                        width = captureWidth,
                        height = captureHeight,
                        errorMessage = ""
                    )
                }
                QrPairingManager.syncFeatureHealthToPairedSessions(applicationContext, activeSessionId)
                repository?.emitSyncLog(
                    "SCREEN_MONITOR",
                    if (startStreaming) "🖥️ স্ক্রিন মনিটর পারমিশন অন ও লাইভ স্ট্রিম চালু হয়েছে"
                    else "🖥️ স্ক্রিন মনিটর পারমিশন চালু হয়েছে (ওয়েব থেকে দেখার জন্য প্রস্তুত)"
                )
            }
        } catch (t: Throwable) {
            Log.e(TAG, "initProjection failed: ${t.message}", t)
            _errorMessage.value = t.localizedMessage ?: "স্ক্রিন ক্যাপচার শুরু করা যায়নি"
            stopSelfCleanly(publishStopped = true, reason = _errorMessage.value)
        }
    }

    private fun handleImageAvailable(reader: ImageReader) {
        val image = try {
            reader.acquireLatestImage()
        } catch (_: Throwable) {
            null
        } ?: return

        try {
            val isHdSnap = pendingHdCapture.compareAndSet(true, false)
            val webRtcActive = PulseWebRtcManager.isScreenChannelActive()
            val webRtcConnected = PulseWebRtcManager.isScreenConnected()
            if (!_isStreaming.value && !isHdSnap && !webRtcActive) {
                return
            }

            val now = System.currentTimeMillis()
            val minIntervalMs = when {
                webRtcActive -> 70L // Smooth ~14 FPS for WebRTC screen track
                _qualityMode.value == "HD" -> 700L
                else -> 480L
            }
            if (!isHdSnap && (now - lastFrameUploadedMs.get()) < minIntervalMs) {
                return
            }
            if (!isHdSnap && !webRtcActive && uploadInFlight.get()) {
                return
            }
            lastFrameUploadedMs.set(now)

            val planes = image.planes
            if (planes.isEmpty()) return
            val buffer = planes[0].buffer
            val pixelStride = planes[0].pixelStride
            val rowStride = planes[0].rowStride
            val rowPadding = rowStride - pixelStride * captureWidth
            val bitmapWidth = captureWidth + (if (pixelStride > 0) rowPadding / pixelStride else 0)

            val rawBitmap = Bitmap.createBitmap(bitmapWidth, captureHeight, Bitmap.Config.ARGB_8888)
            rawBitmap.copyPixelsFromBuffer(buffer)
            val cropped = if (bitmapWidth != captureWidth) {
                Bitmap.createBitmap(rawBitmap, 0, 0, captureWidth, captureHeight).also {
                    if (it !== rawBitmap) rawBitmap.recycle()
                }
            } else {
                rawBitmap
            }

            val isHdQuality = _qualityMode.value == "HD"
            val maxDim = when {
                isHdSnap -> 900
                isHdQuality -> 760
                else -> 540
            }
            val jpegQuality = when {
                isHdSnap -> 78
                isHdQuality -> 62
                else -> 50
            }

            val scale = minOf(
                maxDim.toFloat() / cropped.width.coerceAtLeast(1),
                maxDim.toFloat() / cropped.height.coerceAtLeast(1),
                1f
            )
            val outW = (cropped.width * scale).toInt().coerceAtLeast(1)
            val outH = (cropped.height * scale).toInt().coerceAtLeast(1)
            val finalBitmap = if (scale < 0.99f) {
                Bitmap.createScaledBitmap(cropped, outW, outH, true).also {
                    if (it !== cropped) cropped.recycle()
                }
            } else {
                cropped
            }

            if (webRtcActive) {
                PulseWebRtcManager.pushScreenBitmap(finalBitmap)
            }

            // If WebRTC P2P is connected and delivering live video directly, skip redundant Firestore base64 frames unless HD snapshot requested
            if (webRtcConnected && !isHdSnap) {
                finalBitmap.recycle()
                return
            }
            if (!isHdSnap && uploadInFlight.get()) {
                finalBitmap.recycle()
                return
            }

            val baos = ByteArrayOutputStream()
            finalBitmap.compress(Bitmap.CompressFormat.JPEG, jpegQuality, baos)
            val w = finalBitmap.width
            val h = finalBitmap.height
            finalBitmap.recycle()

            val jpegBytes = baos.toByteArray()
            if (PulseKeepAliveService.isUiForeground) {
                _latestPreviewJpeg.value = jpegBytes
            } else if (_latestPreviewJpeg.value != null) {
                _latestPreviewJpeg.value = null
            }

            val b64 = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
            if (b64.length > 720_000) return
            val dataUri = "data:image/jpeg;base64,$b64"

            uploadInFlight.set(true)
            val nextSeq = _frameCount.value + 1
            _frameCount.value = nextSeq
            if (isHdSnap) hdSeqCounter++
            val hdSeqVal = if (isHdSnap) hdSeqCounter else null
            val qualitySnapshot = _qualityMode.value
            val streamingNow = _isStreaming.value

            serviceScope.launch {
                try {
                    val targets = QrPairingManager.getAllTargetSessionIds(applicationContext, activeSessionId)
                    targets.take(2).forEach { sid ->
                        QrPairingManager.publishScreenMonitorState(
                            context = applicationContext,
                            sessionId = sid,
                            status = if (streamingNow) "ACTIVE" else "READY",
                            permissionGranted = true,
                            quality = qualitySnapshot,
                            frameBase64 = if (!isHdSnap || streamingNow) dataUri else null,
                            hdFrameBase64 = if (isHdSnap) dataUri else null,
                            frameSeq = nextSeq,
                            hdSeq = hdSeqVal,
                            width = w,
                            height = h,
                            errorMessage = ""
                        )
                    }
                } finally {
                    uploadInFlight.set(false)
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Screen frame capture skipped: ${t.message}")
        } finally {
            try { image.close() } catch (_: Throwable) {}
        }
    }

    private fun setStreamingInternal(enable: Boolean, sessionOverride: String?) {
        if (!sessionOverride.isNullOrBlank()) {
            activeSessionId = sessionOverride
        }
        if (!_isPermissionGranted.value || mediaProjection == null) {
            _isStreaming.value = false
            return
        }
        _isStreaming.value = enable
        if (enable) {
            lastFrameUploadedMs.set(0L)
            pendingHdCapture.set(true)
        }
        updateNotification()
        publishStateToCloud(
            sessionOverride = sessionOverride,
            status = if (enable) "ACTIVE" else "PAUSED",
            permissionGranted = true,
            quality = _qualityMode.value,
            errorMessage = ""
        )
    }

    private fun triggerHdSnapshotInternal(sessionOverride: String?) {
        if (!sessionOverride.isNullOrBlank()) {
            activeSessionId = sessionOverride
        }
        if (!_isPermissionGranted.value || mediaProjection == null) return
        pendingHdCapture.set(true)
    }

    private fun publishStateToCloud(
        sessionOverride: String?,
        status: String,
        permissionGranted: Boolean,
        quality: String? = null,
        errorMessage: String? = null
    ) {
        serviceScope.launch {
            val targets = QrPairingManager.getAllTargetSessionIds(applicationContext, sessionOverride ?: activeSessionId)
            targets.take(3).forEach { sid ->
                QrPairingManager.publishScreenMonitorState(
                    context = applicationContext,
                    sessionId = sid,
                    status = status,
                    permissionGranted = permissionGranted,
                    quality = quality,
                    errorMessage = errorMessage
                )
            }
            QrPairingManager.syncFeatureHealthToPairedSessions(applicationContext, sessionOverride ?: activeSessionId)
        }
    }

    private fun stopSelfCleanly(publishStopped: Boolean, reason: String? = null) {
        _isStreaming.value = false
        _isPermissionGranted.value = false
        _latestPreviewJpeg.value = null
        releaseProjectionResources()
        if (publishStopped) {
            serviceScope.launch {
                val targets = QrPairingManager.getAllTargetSessionIds(applicationContext, activeSessionId)
                targets.take(3).forEach { sid ->
                    QrPairingManager.publishScreenMonitorState(
                        context = applicationContext,
                        sessionId = sid,
                        status = if (reason.isNullOrBlank()) "STOPPED" else "ERROR",
                        permissionGranted = false,
                        errorMessage = reason ?: ""
                    )
                }
                QrPairingManager.syncFeatureHealthToPairedSessions(applicationContext, activeSessionId)
                repository?.emitSyncLog("SCREEN_MONITOR", "⏹️ স্ক্রিন মনিটর বন্ধ করা হয়েছে")
            }
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
        } catch (_: Throwable) {}
        stopSelf()
    }

    private fun releaseProjectionResources() {
        try { virtualDisplay?.release() } catch (_: Throwable) {}
        virtualDisplay = null
        try {
            imageReader?.setOnImageAvailableListener(null, null)
            imageReader?.close()
        } catch (_: Throwable) {}
        imageReader = null
        try {
            mediaProjection?.unregisterCallback(projectionCallback)
            mediaProjection?.stop()
        } catch (_: Throwable) {}
        mediaProjection = null
        try { captureThread?.quitSafely() } catch (_: Throwable) {}
        captureThread = null
        captureHandler = null
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    "Pulse SMS Live Screen Monitor",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Active while screen monitoring permission is enabled for paired website"
                    setShowBadge(false)
                }
                nm.createNotificationChannel(ch)
            }
        }
    }

    private fun updateNotification() {
        try {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            nm.notify(NOTIFICATION_ID, buildNotification(isStreaming = _isStreaming.value))
        } catch (_: Throwable) {}
    }

    private fun buildNotification(isStreaming: Boolean): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(SmsNotificationManager.EXTRA_OPEN_WEB_SYNC, true)
        }
        val openPi = PendingIntent.getActivity(
            this, 7701, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, ScreenMonitorService::class.java).apply {
            action = ACTION_STOP_SERVICE
        }
        val stopPi = PendingIntent.getService(
            this, 7702, stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (isStreaming) {
            "🖥️ স্ক্রিন মনিটর লাইভ চলছে"
        } else {
            "🖥️ স্ক্রিন মনিটর পারমিশন চালু (রেডি)"
        }
        val text = if (isStreaming) {
            "পেয়ার করা ওয়েবসাইটে লাইভ স্ক্রিন দেখা যাচ্ছে · বন্ধ করতে ট্যাপ করুন"
        } else {
            "ওয়েবসাইট থেকে যেকোনো সময় স্ক্রিন দেখার জন্য প্রস্তুত"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openPi)
            .addAction(0, "বন্ধ করুন", stopPi)
            .build()
    }

    companion object {
        private const val TAG = "ScreenMonitorService"
        private const val CHANNEL_ID = "pulse_screen_monitor_channel"
        private const val NOTIFICATION_ID = 7705

        const val ACTION_GRANT_AND_START = "com.example.action.SCREEN_MONITOR_GRANT_AND_START"
        const val ACTION_START_STREAM = "com.example.action.SCREEN_MONITOR_START_STREAM"
        const val ACTION_PAUSE_STREAM = "com.example.action.SCREEN_MONITOR_PAUSE_STREAM"
        const val ACTION_CAPTURE_HD = "com.example.action.SCREEN_MONITOR_CAPTURE_HD"
        const val ACTION_SET_QUALITY = "com.example.action.SCREEN_MONITOR_SET_QUALITY"
        const val ACTION_STOP_SERVICE = "com.example.action.SCREEN_MONITOR_STOP"

        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"
        const val EXTRA_START_STREAMING = "extra_start_streaming"
        const val EXTRA_SESSION_ID = "extra_session_id"
        const val EXTRA_QUALITY = "extra_quality"

        @Volatile
        private var activeInstance: ScreenMonitorService? = null

        private val _isServiceRunning = MutableStateFlow(false)
        val isServiceRunning: StateFlow<Boolean> = _isServiceRunning.asStateFlow()

        private val _isPermissionGranted = MutableStateFlow(false)
        val isPermissionGranted: StateFlow<Boolean> = _isPermissionGranted.asStateFlow()

        private val _isStreaming = MutableStateFlow(false)
        val isStreaming: StateFlow<Boolean> = _isStreaming.asStateFlow()

        private val _frameCount = MutableStateFlow(0)
        val frameCount: StateFlow<Int> = _frameCount.asStateFlow()

        private val _qualityMode = MutableStateFlow("SD")
        val qualityMode: StateFlow<String> = _qualityMode.asStateFlow()

        private val _errorMessage = MutableStateFlow<String?>(null)
        val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

        private val _latestPreviewJpeg = MutableStateFlow<ByteArray?>(null)
        val latestPreviewJpeg: StateFlow<ByteArray?> = _latestPreviewJpeg.asStateFlow()

        fun startWithConsent(
            context: Context,
            resultCode: Int,
            resultData: Intent,
            startStreaming: Boolean = true,
            sessionId: String? = null,
            quality: String = _qualityMode.value
        ): Boolean {
            return try {
                val appContext = context.applicationContext ?: context
                val intent = Intent(appContext, ScreenMonitorService::class.java).apply {
                    action = ACTION_GRANT_AND_START
                    putExtra(EXTRA_RESULT_CODE, resultCode)
                    putExtra(EXTRA_RESULT_DATA, resultData)
                    putExtra(EXTRA_START_STREAMING, startStreaming)
                    if (!sessionId.isNullOrBlank()) putExtra(EXTRA_SESSION_ID, sessionId)
                    putExtra(EXTRA_QUALITY, quality)
                }
                ContextCompat.startForegroundService(appContext, intent)
                true
            } catch (t: Throwable) {
                Log.e(TAG, "Failed starting ScreenMonitorService: ${t.message}", t)
                _errorMessage.value = t.localizedMessage ?: "ScreenMonitorService start error"
                false
            }
        }

        fun resumeStreaming(sessionId: String? = null): Boolean {
            val instance = activeInstance ?: return false
            if (!_isPermissionGranted.value) return false
            Handler(Looper.getMainLooper()).post {
                instance.setStreamingInternal(true, sessionId)
            }
            return true
        }

        fun pauseStreaming(sessionId: String? = null): Boolean {
            val instance = activeInstance ?: return false
            if (!_isPermissionGranted.value) return false
            Handler(Looper.getMainLooper()).post {
                instance.setStreamingInternal(false, sessionId)
            }
            return true
        }

        fun captureHdSnapshot(sessionId: String? = null): Boolean {
            val instance = activeInstance ?: return false
            if (!_isPermissionGranted.value) return false
            Handler(Looper.getMainLooper()).post {
                instance.triggerHdSnapshotInternal(sessionId)
            }
            return true
        }

        fun setQuality(quality: String, sessionId: String? = null) {
            val clean = if (quality == "HD") "HD" else "SD"
            _qualityMode.value = clean
            val instance = activeInstance ?: return
            Handler(Looper.getMainLooper()).post {
                instance.publishStateToCloud(
                    sessionOverride = sessionId,
                    status = if (_isStreaming.value) "ACTIVE" else "READY",
                    permissionGranted = _isPermissionGranted.value,
                    quality = clean,
                    errorMessage = ""
                )
            }
        }

        fun stopCompletely(context: Context, sessionId: String? = null) {
            val instance = activeInstance
            if (instance != null) {
                Handler(Looper.getMainLooper()).post {
                    if (!sessionId.isNullOrBlank()) instance.activeSessionId = sessionId
                    instance.stopSelfCleanly(publishStopped = true)
                }
            } else {
                _isStreaming.value = false
                _isPermissionGranted.value = false
                _isServiceRunning.value = false
                try {
                    context.applicationContext.stopService(Intent(context.applicationContext, ScreenMonitorService::class.java))
                } catch (_: Throwable) {}
            }
        }
    }
}
