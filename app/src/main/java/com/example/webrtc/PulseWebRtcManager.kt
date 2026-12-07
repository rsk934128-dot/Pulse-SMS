package com.example.webrtc

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.data.repository.QrPairingManager
import com.example.data.repository.WebRtcIceCandidateItem
import com.example.data.repository.WebRtcSignalState
import com.example.telephony.ScreenMonitorService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.JavaI420Buffer
import org.webrtc.MediaConstraints
import org.webrtc.MediaStreamTrack
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoFrame
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import org.webrtc.audio.JavaAudioDeviceModule
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Low-latency WebRTC P2P engine for streaming Phone Camera (headless), Microphone (Opus),
 * and Screen Monitor to the paired Pulse SMS Website via Firestore SDP + ICE signaling.
 *
 * Notice: Mobile camera film preview stays completely hidden — Camera2Enumerator renders
 * headlessly into SurfaceTextureHelper -> VideoSource -> PeerConnection only.
 */
object PulseWebRtcManager {

    private const val TAG = "PulseWebRtcManager"
    const val CHANNEL_CAMERA = "camera"
    const val CHANNEL_MIC = "mic"
    const val CHANNEL_SCREEN = "screen"

    private val iceServers: List<PeerConnection.IceServer> by lazy {
        listOf(
            PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun2.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun.cloudflare.com:3478").createIceServer()
        )
    }

    private val rtcScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val rtcExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "PulseWebRtcExecutor").apply { isDaemon = true }
    }

    @Volatile
    private var initialized = false
    private var eglBase: EglBase? = null
    private var peerConnectionFactory: PeerConnectionFactory? = null

    private val _activeChannels = MutableStateFlow<Set<String>>(emptySet())
    val activeChannels: StateFlow<Set<String>> = _activeChannels.asStateFlow()

    private val _iceStates = MutableStateFlow<Map<String, String>>(emptyMap())
    val iceStates: StateFlow<Map<String, String>> = _iceStates.asStateFlow()

    // Track last handled commandSeq / answerSeq per channel
    private val lastCommandSeqByChannel = ConcurrentHashMap<String, Long>()
    private val seenRemoteIceKeys = ConcurrentHashMap<String, MutableSet<String>>()
    private val pendingScreenOfferBySession = ConcurrentHashMap<String, Pair<String, WebRtcSignalState>>()

    private data class ChannelSession(
        val channel: String,
        val sessionId: String,
        val offerSeq: Long,
        var lens: String,
        var torchOn: Boolean = false,
        var peerConnection: PeerConnection? = null,
        var videoSource: VideoSource? = null,
        var videoTrack: VideoTrack? = null,
        var audioSource: AudioSource? = null,
        var audioTrack: AudioTrack? = null,
        var cameraCapturer: CameraVideoCapturer? = null,
        var surfaceTextureHelper: SurfaceTextureHelper? = null,
        var answerApplied: Boolean = false,
        var iceState: String = "new",
        val pendingRemoteIce: MutableList<IceCandidate> = mutableListOf()
    )

    private val activeSessions = ConcurrentHashMap<String, ChannelSession>()
    private val screenFrameLock = Any()
    private val screenEncodingBusy = AtomicBoolean(false)
    @Volatile
    private var lastScreenPushMs = 0L

    fun isScreenChannelActive(): Boolean = activeSessions.containsKey(CHANNEL_SCREEN)

    fun isScreenConnected(): Boolean {
        val state = activeSessions[CHANNEL_SCREEN]?.iceState?.lowercase() ?: return false
        return state == "connected" || state == "completed"
    }

    fun isCameraChannelActive(): Boolean = activeSessions.containsKey(CHANNEL_CAMERA)

    fun isMicChannelActive(): Boolean = activeSessions.containsKey(CHANNEL_MIC)

    @Synchronized
    private fun ensureFactory(context: Context): PeerConnectionFactory {
        peerConnectionFactory?.let { return it }
        val appContext = context.applicationContext ?: context
        if (!initialized) {
            PeerConnectionFactory.initialize(
                PeerConnectionFactory.InitializationOptions.builder(appContext)
                    .setEnableInternalTracer(false)
                    .createInitializationOptions()
            )
            initialized = true
        }
        val egl = eglBase ?: EglBase.create().also { eglBase = it }
        val audioDeviceModule = JavaAudioDeviceModule.builder(appContext)
            .setUseHardwareAcousticEchoCanceler(true)
            .setUseHardwareNoiseSuppressor(true)
            .createAudioDeviceModule()
        val encoderFactory = DefaultVideoEncoderFactory(egl.eglBaseContext, true, true)
        val decoderFactory = DefaultVideoDecoderFactory(egl.eglBaseContext)
        val factory = PeerConnectionFactory.builder()
            .setAudioDeviceModule(audioDeviceModule)
            .setVideoEncoderFactory(encoderFactory)
            .setVideoDecoderFactory(decoderFactory)
            .createPeerConnectionFactory()
        audioDeviceModule.release()
        peerConnectionFactory = factory
        return factory
    }

    fun handleSignalUpdate(
        context: Context,
        sessionId: String,
        signal: WebRtcSignalState,
        onBeforeStartHardware: (channel: String) -> Unit = {},
        onPermissionNeeded: (channel: String, sessionId: String) -> Unit = { _, _ -> }
    ) {
        val appContext = context.applicationContext ?: context
        val channel = signal.channel
        if (channel !in setOf(CHANNEL_CAMERA, CHANNEL_MIC, CHANNEL_SCREEN)) return

        // 1. Check incoming Answer SDP if we already sent an Offer with matching offerSeq
        val existing = activeSessions[channel]
        if (existing != null &&
            existing.sessionId == sessionId &&
            existing.offerSeq == signal.offerSeq &&
            !existing.answerApplied &&
            !signal.answerSdp.isNullOrBlank() &&
            signal.answerSeq == existing.offerSeq
        ) {
            applyRemoteAnswer(appContext, existing, signal.answerSdp)
        }

        // 2. Ignore duplicate / already processed commandSeq
        val cmdSeq = signal.commandSeq
        if (cmdSeq <= 0L) return
        val prevSeq = lastCommandSeqByChannel[channel] ?: -1L
        if (prevSeq < 0L) {
            val fresh = signal.updatedAtMs == 0L || (System.currentTimeMillis() - signal.updatedAtMs) <= 45_000L
            lastCommandSeqByChannel[channel] = cmdSeq
            if (!fresh || signal.command == "NONE" || signal.command == "STOP") {
                return
            }
        } else if (cmdSeq <= prevSeq) {
            return
        } else {
            lastCommandSeqByChannel[channel] = cmdSeq
        }

        when (signal.command) {
            "NONE" -> Unit
            "STOP" -> {
                pendingScreenOfferBySession.remove(sessionId)
                stopChannel(appContext, sessionId, channel, reason = null)
            }
            "SWITCH_LENS" -> {
                if (channel == CHANNEL_CAMERA && existing != null) {
                    val capturer = existing.cameraCapturer
                    if (capturer != null) {
                        rtcExecutor.execute {
                            try {
                                capturer.switchCamera(object : CameraVideoCapturer.CameraSwitchHandler {
                                    override fun onCameraSwitchDone(isFront: Boolean) {
                                        val nextLens = if (isFront) "FRONT" else "BACK"
                                        existing.lens = nextLens
                                        rtcScope.launch {
                                            QrPairingManager.publishWebRtcState(
                                                context = appContext,
                                                sessionId = sessionId,
                                                channel = CHANNEL_CAMERA,
                                                status = if (existing.iceState == "connected" || existing.iceState == "completed") "CONNECTED" else "OFFERING",
                                                lens = nextLens,
                                                iceState = existing.iceState,
                                                errorMessage = ""
                                            )
                                        }
                                    }

                                    override fun onCameraSwitchError(errorDescription: String?) {
                                        Log.w(TAG, "WebRTC switchCamera error: $errorDescription")
                                    }
                                })
                            } catch (t: Throwable) {
                                Log.w(TAG, "WebRTC camera switch failed: ${t.message}")
                            }
                        }
                    } else {
                        startOffer(appContext, sessionId, signal, onBeforeStartHardware, onPermissionNeeded)
                    }
                }
            }
            "TOGGLE_TORCH" -> {
                if (channel == CHANNEL_CAMERA && existing != null) {
                    toggleTorchBestEffort(appContext, existing)
                }
            }
            "START_OFFER" -> {
                startOffer(appContext, sessionId, signal, onBeforeStartHardware, onPermissionNeeded)
            }
        }
    }

    /**
     * Called when ScreenMonitorService receives MediaProjection consent from the user after
     * WebRTC requested screen streaming. Automatically retries pending WebRTC screen offer.
     */
    fun retryPendingScreenOfferIfAny(context: Context) {
        val entries = pendingScreenOfferBySession.values.toList()
        if (entries.isEmpty()) return
        pendingScreenOfferBySession.clear()
        val (sid, sig) = entries.last()
        startOffer(context.applicationContext ?: context, sid, sig, {}, { _, _ -> })
    }

    private fun startOffer(
        appContext: Context,
        sessionId: String,
        signal: WebRtcSignalState,
        onBeforeStartHardware: (String) -> Unit,
        onPermissionNeeded: (String, String) -> Unit
    ) {
        val channel = signal.channel
        when (channel) {
            CHANNEL_CAMERA -> {
                val hasCam = ContextCompat.checkSelfPermission(appContext, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                if (!hasCam) {
                    rtcScope.launch {
                        QrPairingManager.publishWebRtcState(
                            context = appContext,
                            sessionId = sessionId,
                            channel = CHANNEL_CAMERA,
                            status = "PERMISSION_NEEDED",
                            iceState = "new",
                            errorMessage = "ক্যামেরা পারমিশন প্রয়োজন"
                        )
                    }
                    onPermissionNeeded(CHANNEL_CAMERA, sessionId)
                    return
                }
            }
            CHANNEL_MIC -> {
                val hasMic = ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                if (!hasMic) {
                    rtcScope.launch {
                        QrPairingManager.publishWebRtcState(
                            context = appContext,
                            sessionId = sessionId,
                            channel = CHANNEL_MIC,
                            status = "PERMISSION_NEEDED",
                            iceState = "new",
                            errorMessage = "মাইক্রোফোন পারমিশন প্রয়োজন"
                        )
                    }
                    onPermissionNeeded(CHANNEL_MIC, sessionId)
                    return
                }
            }
            CHANNEL_SCREEN -> {
                if (!ScreenMonitorService.isPermissionGranted.value) {
                    pendingScreenOfferBySession[sessionId] = Pair(sessionId, signal)
                    rtcScope.launch {
                        QrPairingManager.publishWebRtcState(
                            context = appContext,
                            sessionId = sessionId,
                            channel = CHANNEL_SCREEN,
                            status = "PERMISSION_NEEDED",
                            iceState = "new",
                            errorMessage = "মোবাইলে স্ক্রিন মনিটর পারমিশন অনুমোদন করুন"
                        )
                    }
                    onPermissionNeeded(CHANNEL_SCREEN, sessionId)
                    return
                }
            }
        }

        // Stop legacy Firestore loops for the same hardware channel so Camera/Mic never collide
        onBeforeStartHardware(channel)

        rtcExecutor.execute {
            try {
                teardownChannelLocked(channel, publishStopped = false)
                val factory = ensureFactory(appContext)
                val offerSeq = signal.commandSeq.coerceAtLeast(System.currentTimeMillis())

                val session = ChannelSession(
                    channel = channel,
                    sessionId = sessionId,
                    offerSeq = offerSeq,
                    lens = signal.lens
                )
                seenRemoteIceKeys[channel] = mutableSetOf()

                val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
                    sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
                    iceTransportsType = PeerConnection.IceTransportsType.ALL
                    continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
                }

                val observer = object : PeerConnection.Observer {
                    override fun onIceCandidate(candidate: IceCandidate?) {
                        if (candidate == null) return
                        rtcScope.launch {
                            QrPairingManager.publishWebRtcIceCandidate(
                                context = appContext,
                                sessionId = sessionId,
                                channel = channel,
                                offerSeq = offerSeq,
                                candidate = candidate.sdp,
                                sdpMid = candidate.sdpMid,
                                sdpMLineIndex = candidate.sdpMLineIndex
                            )
                        }
                    }

                    override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState?) {
                        val stateName = newState?.name?.lowercase() ?: "new"
                        session.iceState = stateName
                        updateIceStateMap()
                        val mappedStatus = when (newState) {
                            PeerConnection.IceConnectionState.CONNECTED,
                            PeerConnection.IceConnectionState.COMPLETED -> "CONNECTED"
                            PeerConnection.IceConnectionState.FAILED -> "ERROR"
                            PeerConnection.IceConnectionState.CLOSED -> "STOPPED"
                            else -> if (session.answerApplied) "ANSWERED" else "OFFERING"
                        }
                        rtcScope.launch {
                            QrPairingManager.publishWebRtcState(
                                context = appContext,
                                sessionId = sessionId,
                                channel = channel,
                                status = mappedStatus,
                                iceState = stateName,
                                errorMessage = if (newState == PeerConnection.IceConnectionState.FAILED) {
                                    "নেটওয়ার্ক NAT/ফায়ারওয়াল কারণে P2P সংযোগ ব্যর্থ"
                                } else ""
                            )
                        }
                    }

                    override fun onSignalingChange(newState: PeerConnection.SignalingState?) {}
                    override fun onIceConnectionReceivingChange(receiving: Boolean) {}
                    override fun onIceGatheringChange(newState: PeerConnection.IceGatheringState?) {}
                    override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}
                    override fun onAddStream(stream: org.webrtc.MediaStream?) {}
                    override fun onRemoveStream(stream: org.webrtc.MediaStream?) {}
                    override fun onDataChannel(dataChannel: org.webrtc.DataChannel?) {}
                    override fun onRenegotiationNeeded() {}
                    override fun onAddTrack(receiver: RtpReceiver?, mediaStreams: Array<out org.webrtc.MediaStream>?) {}
                }

                val pc = factory.createPeerConnection(rtcConfig, observer)
                    ?: throw IllegalStateException("PeerConnection create failed for $channel")
                session.peerConnection = pc

                val streamIds = listOf("pulse_webrtc_$channel")

                when (channel) {
                    CHANNEL_CAMERA -> {
                        val enumerator = Camera2Enumerator(appContext)
                        val devices = enumerator.deviceNames
                        val wantFront = signal.lens == "FRONT"
                        val pickedName = devices.firstOrNull { name ->
                            if (wantFront) enumerator.isFrontFacing(name) else enumerator.isBackFacing(name)
                        } ?: devices.firstOrNull()
                            ?: throw IllegalStateException("কোনো ক্যামেরা পাওয়া যায়নি")

                        val actualLens = if (enumerator.isFrontFacing(pickedName)) "FRONT" else "BACK"
                        session.lens = actualLens

                        val capturer = enumerator.createCapturer(pickedName, null)
                            ?: throw IllegalStateException("ক্যামেরা ক্যাপচার তৈরি করা যায়নি")
                        val egl = eglBase ?: throw IllegalStateException("EglBase missing")
                        val textureHelper = SurfaceTextureHelper.create("WebRtcCam_${offerSeq}", egl.eglBaseContext)
                        val vSource = factory.createVideoSource(capturer.isScreencast)
                        capturer.initialize(textureHelper, appContext, vSource.capturerObserver)
                        capturer.startCapture(640, 480, 24)

                        val vTrack = factory.createVideoTrack("pulse_cam_video_$offerSeq", vSource).apply {
                            setEnabled(true)
                        }
                        pc.addTrack(vTrack, streamIds)

                        session.cameraCapturer = capturer
                        session.surfaceTextureHelper = textureHelper
                        session.videoSource = vSource
                        session.videoTrack = vTrack

                        val hasMic = ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                        if (signal.withAudio && hasMic) {
                            attachAudioTrack(factory, pc, session, streamIds, offerSeq)
                        }
                    }

                    CHANNEL_MIC -> {
                        attachAudioTrack(factory, pc, session, streamIds, offerSeq)
                    }

                    CHANNEL_SCREEN -> {
                        val vSource = factory.createVideoSource(true)
                        val vTrack = factory.createVideoTrack("pulse_screen_video_$offerSeq", vSource).apply {
                            setEnabled(true)
                        }
                        pc.addTrack(vTrack, streamIds)
                        session.videoSource = vSource
                        session.videoTrack = vTrack
                    }
                }

                activeSessions[channel] = session
                updateActiveChannels()

                // Request a crisp immediate initial screen frame if screen channel
                if (channel == CHANNEL_SCREEN && ScreenMonitorService.isPermissionGranted.value) {
                    ScreenMonitorService.captureHdSnapshot(sessionId)
                }

                val offerConstraints = MediaConstraints().apply {
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "false"))
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "false"))
                }

                pc.createOffer(object : SdpObserver {
                    override fun onCreateSuccess(desc: SessionDescription?) {
                        if (desc == null) return
                        rtcExecutor.execute {
                            pc.setLocalDescription(object : SdpObserver {
                                override fun onSetSuccess() {
                                    rtcScope.launch {
                                        QrPairingManager.clearWebRtcIceCandidates(appContext, sessionId, channel)
                                        QrPairingManager.publishWebRtcState(
                                            context = appContext,
                                            sessionId = sessionId,
                                            channel = channel,
                                            status = "OFFERING",
                                            lens = session.lens,
                                            offerSdp = desc.description,
                                            offerSeq = offerSeq,
                                            iceState = "checking",
                                            errorMessage = ""
                                        )
                                    }
                                }

                                override fun onSetFailure(err: String?) {
                                    Log.e(TAG, "WebRTC setLocalDescription failed ($channel): $err")
                                }

                                override fun onCreateSuccess(p0: SessionDescription?) {}
                                override fun onCreateFailure(p0: String?) {}
                            }, desc)
                        }
                    }

                    override fun onCreateFailure(err: String?) {
                        Log.e(TAG, "WebRTC createOffer failed ($channel): $err")
                        rtcScope.launch {
                            QrPairingManager.publishWebRtcState(
                                context = appContext,
                                sessionId = sessionId,
                                channel = channel,
                                status = "ERROR",
                                errorMessage = err ?: "Offer তৈরি করা যায়নি"
                            )
                        }
                    }

                    override fun onSetSuccess() {}
                    override fun onSetFailure(p0: String?) {}
                }, offerConstraints)
            } catch (t: Throwable) {
                Log.e(TAG, "WebRTC startOffer failed ($channel): ${t.message}", t)
                teardownChannelLocked(channel, publishStopped = false)
                rtcScope.launch {
                    QrPairingManager.publishWebRtcState(
                        context = appContext,
                        sessionId = sessionId,
                        channel = channel,
                        status = "ERROR",
                        iceState = "failed",
                        errorMessage = t.localizedMessage ?: "WebRTC শুরু করতে ব্যর্থ"
                    )
                }
            }
        }
    }

    private fun attachAudioTrack(
        factory: PeerConnectionFactory,
        pc: PeerConnection,
        session: ChannelSession,
        streamIds: List<String>,
        offerSeq: Long
    ) {
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
        }
        val aSource = factory.createAudioSource(constraints)
        val aTrack = factory.createAudioTrack("pulse_audio_$offerSeq", aSource).apply {
            setEnabled(true)
        }
        pc.addTrack(aTrack, streamIds)
        session.audioSource = aSource
        session.audioTrack = aTrack
    }

    private fun applyRemoteAnswer(appContext: Context, session: ChannelSession, answerSdp: String) {
        rtcExecutor.execute {
            val pc = session.peerConnection ?: return@execute
            if (session.answerApplied) return@execute
            session.answerApplied = true
            val desc = SessionDescription(SessionDescription.Type.ANSWER, answerSdp)
            pc.setRemoteDescription(object : SdpObserver {
                override fun onSetSuccess() {
                    rtcExecutor.execute {
                        val queued = session.pendingRemoteIce.toList()
                        session.pendingRemoteIce.clear()
                        queued.forEach { cand ->
                            try {
                                pc.addIceCandidate(cand)
                            } catch (_: Throwable) {}
                        }
                    }
                    rtcScope.launch {
                        QrPairingManager.publishWebRtcState(
                            context = appContext,
                            sessionId = session.sessionId,
                            channel = session.channel,
                            status = "ANSWERED",
                            iceState = session.iceState,
                            errorMessage = ""
                        )
                    }
                }

                override fun onSetFailure(err: String?) {
                    session.answerApplied = false
                    Log.w(TAG, "WebRTC setRemoteDescription failed (${session.channel}): $err")
                }

                override fun onCreateSuccess(p0: SessionDescription?) {}
                override fun onCreateFailure(p0: String?) {}
            }, desc)
        }
    }

    fun handleRemoteIceCandidate(channel: String, item: WebRtcIceCandidateItem) {
        if (item.sender != "WEB") return
        val session = activeSessions[channel] ?: return
        if (item.offerSeq != session.offerSeq) return
        val seen = seenRemoteIceKeys.getOrPut(channel) { mutableSetOf() }
        if (!seen.add(item.id)) return

        val candidate = IceCandidate(item.sdpMid ?: "0", item.sdpMLineIndex, item.candidate)
        rtcExecutor.execute {
            val pc = session.peerConnection ?: return@execute
            if (session.answerApplied) {
                try {
                    pc.addIceCandidate(candidate)
                } catch (t: Throwable) {
                    Log.w(TAG, "addIceCandidate failed ($channel): ${t.message}")
                }
            } else {
                session.pendingRemoteIce.add(candidate)
            }
        }
    }

    /**
     * Pushes a live screen Bitmap from ScreenMonitorService into the active WebRTC screen VideoSource
     * at up to ~14 FPS without creating a duplicate MediaProjection token on Android 14+.
     */
    fun pushScreenBitmap(bitmap: Bitmap) {
        val session = activeSessions[CHANNEL_SCREEN] ?: return
        val vSource = session.videoSource ?: return
        val now = System.currentTimeMillis()
        if (now - lastScreenPushMs < 70L) return
        if (!screenEncodingBusy.compareAndSet(false, true)) return
        lastScreenPushMs = now

        // Copy lightweight safe snapshot because ScreenMonitorService recycles the source bitmap
        val copy = try {
            synchronized(screenFrameLock) {
                if (bitmap.isRecycled) null else bitmap.copy(Bitmap.Config.ARGB_8888, false)
            }
        } catch (_: Throwable) {
            null
        }
        if (copy == null) {
            screenEncodingBusy.set(false)
            return
        }

        rtcExecutor.execute {
            try {
                val frame = encodeBitmapToI420Frame(copy)
                try {
                    vSource.capturerObserver.onFrameCaptured(frame)
                } finally {
                    frame.release()
                }
            } catch (t: Throwable) {
                Log.w(TAG, "WebRTC pushScreenBitmap error: ${t.message}")
            } finally {
                if (!copy.isRecycled) copy.recycle()
                screenEncodingBusy.set(false)
            }
        }
    }

    private fun encodeBitmapToI420Frame(bitmap: Bitmap): VideoFrame {
        val w = (bitmap.width / 2) * 2
        val h = (bitmap.height / 2) * 2
        val scaled = if (bitmap.width != w || bitmap.height != h) {
            Bitmap.createScaledBitmap(bitmap, w.coerceAtLeast(2), h.coerceAtLeast(2), false)
        } else {
            bitmap
        }
        val finalW = scaled.width
        val finalH = scaled.height
        val pixels = IntArray(finalW * finalH)
        scaled.getPixels(pixels, 0, finalW, 0, 0, finalW, finalH)
        if (scaled !== bitmap) scaled.recycle()

        val i420 = JavaI420Buffer.allocate(finalW, finalH)
        val yBuf = i420.dataY
        val uBuf = i420.dataU
        val vBuf = i420.dataV
        val yStride = i420.strideY
        val uStride = i420.strideU
        val vStride = i420.strideV

        for (j in 0 until finalH) {
            val rowOffset = j * finalW
            val yRowOffset = j * yStride
            val evenRow = (j and 1) == 0
            val uvRowOffset = (j shr 1) * uStride
            val vRowOffset = (j shr 1) * vStride
            for (i in 0 until finalW) {
                val rgb = pixels[rowOffset + i]
                val r = (rgb shr 16) and 0xFF
                val g = (rgb shr 8) and 0xFF
                val b = rgb and 0xFF
                val yVal = (((66 * r + 129 * g + 25 * b + 128) shr 8) + 16).coerceIn(0, 255)
                yBuf.put(yRowOffset + i, yVal.toByte())
                if (evenRow && (i and 1) == 0) {
                    val uVal = (((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128).coerceIn(0, 255)
                    val vVal = (((112 * r - 94 * g - 18 * b + 128) shr 8) + 128).coerceIn(0, 255)
                    val uvCol = i shr 1
                    uBuf.put(uvRowOffset + uvCol, uVal.toByte())
                    vBuf.put(vRowOffset + uvCol, vVal.toByte())
                }
            }
        }
        return VideoFrame(i420, 0, SystemClock.elapsedRealtimeNanos())
    }

    private fun toggleTorchBestEffort(appContext: Context, session: ChannelSession) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        try {
            val cm = appContext.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return
            val backId = cm.cameraIdList.firstOrNull { id ->
                val chars = cm.getCameraCharacteristics(id)
                chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK &&
                    chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return
            val next = !session.torchOn
            cm.setTorchMode(backId, next)
            session.torchOn = next
        } catch (t: Throwable) {
            Log.w(TAG, "Torch toggle unavailable during Camera2 session: ${t.message}")
        }
    }

    fun stopChannel(context: Context, sessionId: String, channel: String, reason: String? = null) {
        val appContext = context.applicationContext ?: context
        rtcExecutor.execute {
            teardownChannelLocked(channel, publishStopped = true, contextOverride = appContext, sessionIdOverride = sessionId, reason = reason)
        }
    }

    fun stopAll(context: Context? = null) {
        val appContext = context?.applicationContext
        rtcExecutor.execute {
            listOf(CHANNEL_CAMERA, CHANNEL_MIC, CHANNEL_SCREEN).forEach { ch ->
                teardownChannelLocked(ch, publishStopped = appContext != null, contextOverride = appContext)
            }
        }
    }

    private fun teardownChannelLocked(
        channel: String,
        publishStopped: Boolean,
        contextOverride: Context? = null,
        sessionIdOverride: String? = null,
        reason: String? = null
    ) {
        val session = activeSessions.remove(channel)
        seenRemoteIceKeys.remove(channel)
        if (session != null) {
            try { session.cameraCapturer?.stopCapture() } catch (_: Throwable) {}
            try { session.cameraCapturer?.dispose() } catch (_: Throwable) {}
            try { session.surfaceTextureHelper?.dispose() } catch (_: Throwable) {}
            try { session.peerConnection?.close() } catch (_: Throwable) {}
            try { session.peerConnection?.dispose() } catch (_: Throwable) {}
            try { session.videoTrack?.setEnabled(false) } catch (_: Throwable) {}
            try { session.audioTrack?.setEnabled(false) } catch (_: Throwable) {}
            try { session.videoSource?.dispose() } catch (_: Throwable) {}
            try { session.audioSource?.dispose() } catch (_: Throwable) {}
        }
        updateActiveChannels()
        updateIceStateMap()

        val ctx = contextOverride
        val sid = sessionIdOverride ?: session?.sessionId
        if (publishStopped && ctx != null && !sid.isNullOrBlank()) {
            rtcScope.launch {
                QrPairingManager.publishWebRtcState(
                    context = ctx,
                    sessionId = sid,
                    channel = channel,
                    status = "STOPPED",
                    iceState = "closed",
                    errorMessage = reason ?: ""
                )
            }
        }
    }

    private fun updateActiveChannels() {
        _activeChannels.value = activeSessions.keys.toSet()
    }

    private fun updateIceStateMap() {
        _iceStates.value = activeSessions.mapValues { it.value.iceState }
    }
}
