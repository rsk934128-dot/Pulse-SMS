package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.hardware.camera2.CaptureRequest
import android.util.Log
import android.util.Size
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.MeteringPoint
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceOrientedMeteringPointFactory
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.auth.CurrentActivityHolder
import com.example.auth.findActivity
import com.example.data.repository.QrPairingManager
import com.example.util.QrCodeAnalyzer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

private const val TAG = "CameraQrScanner"

@OptIn(ExperimentalCamera2Interop::class)
@Composable
fun CameraQrScannerDialog(
    activity: ComponentActivity? = null,
    language: String = "BN",
    onPairingSuccess: (sessionId: String, deviceName: String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val fallbackLifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()
    val density = LocalDensity.current

    // Safely resolve the host ComponentActivity for CameraX lifecycle binding
    val hostActivity = remember(context, activity) {
        activity ?: (context.findActivity() as? ComponentActivity)
        ?: (CurrentActivityHolder.currentActivity as? ComponentActivity)
    }

    val effectiveLifecycleOwner: LifecycleOwner = hostActivity ?: fallbackLifecycleOwner

    // Intercept hardware/system back button safely
    BackHandler(onBack = onDismiss)

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    var isFlashOn by remember { mutableStateOf(false) }
    var useFrontCamera by remember { mutableStateOf(false) }
    var cameraControl by remember { mutableStateOf<Camera?>(null) }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }
    var isProcessingPairing by remember { mutableStateOf(false) }
    var pairingSuccessDetails by remember { mutableStateOf<Pair<String, String>?>(null) }
    var showManualCodeEntry by remember { mutableStateOf(false) }
    var manualCodeInput by remember { mutableStateOf("") }
    var cameraErrorMessage by remember { mutableStateOf<String?>(null) }
    var pairingErrorMessage by remember { mutableStateOf<String?>(null) }
    var cameraRetryTrigger by remember { mutableIntStateOf(0) }

    // Smart Auto-Focus & Zoom States
    var isAutoFocusEnabled by remember { mutableStateOf(true) }
    var focusStateLabel by remember { mutableStateOf("SCANNING") } // "SCANNING", "FOCUSING", "LOCKED", "MANUAL"
    var focusReticleOffset by remember { mutableStateOf<Offset?>(null) }
    var focusReticleLocked by remember { mutableStateOf(false) }
    var focusReticleTriggerId by remember { mutableIntStateOf(0) }
    var lastUserFocusTimestampMs by remember { mutableLongStateOf(0L) }
    var zoomRatioSelected by remember { mutableStateOf(1.0f) }

    fun performFocusAtPoint(
        cam: Camera?,
        point: MeteringPoint?,
        showReticleAt: Offset? = null,
        isUserTap: Boolean = false
    ) {
        val activeCam = cam ?: return
        val activePoint = point ?: return
        try {
            val action = FocusMeteringAction.Builder(
                activePoint,
                FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
            )
                .setAutoCancelDuration(if (isUserTap) 4 else 3, TimeUnit.SECONDS)
                .build()

            if (!activeCam.cameraInfo.isFocusMeteringSupported(action)) {
                return
            }
            if (isUserTap) {
                lastUserFocusTimestampMs = System.currentTimeMillis()
            }
            if (showReticleAt != null) {
                focusReticleOffset = showReticleAt
                focusReticleLocked = false
                focusReticleTriggerId++
            }
            focusStateLabel = "FOCUSING"

            val future = activeCam.cameraControl.startFocusAndMetering(action)
            future.addListener({
                try {
                    val result = future.get()
                    if (result.isFocusSuccessful) {
                        focusReticleLocked = true
                        focusStateLabel = "LOCKED"
                    } else {
                        focusReticleLocked = false
                        focusStateLabel = if (isAutoFocusEnabled) "SCANNING" else "MANUAL"
                    }
                } catch (_: Throwable) {
                    focusStateLabel = if (isAutoFocusEnabled) "SCANNING" else "MANUAL"
                }
            }, ContextCompat.getMainExecutor(context))
        } catch (_: Throwable) {
            // Keep preview smooth if hardware declines AF call mid-transition
        }
    }

    fun triggerCenterAutoFocus(showReticle: Boolean = false) {
        val cam = cameraControl ?: return
        val pv = previewViewRef
        val point = if (pv != null && pv.width > 0 && pv.height > 0) {
            pv.meteringPointFactory.createPoint(pv.width / 2f, pv.height / 2f)
        } else {
            SurfaceOrientedMeteringPointFactory(1f, 1f).createPoint(0.5f, 0.5f)
        }
        val reticlePt = if (showReticle && pv != null && pv.width > 0 && pv.height > 0) {
            Offset(pv.width / 2f, pv.height / 2f)
        } else null
        performFocusAtPoint(cam, point, showReticleAt = reticlePt, isUserTap = showReticle)
    }

    // Apply zoom ratio cleanly clamped to device camera bounds
    LaunchedEffect(cameraControl, zoomRatioSelected) {
        val cam = cameraControl ?: return@LaunchedEffect
        try {
            val zState = cam.cameraInfo.zoomState.value
            val minZ = zState?.minZoomRatio ?: 1.0f
            val maxZ = zState?.maxZoomRatio ?: 4.0f
            val clamped = zoomRatioSelected.coerceIn(minZ, maxZ)
            cam.cameraControl.setZoomRatio(clamped)
        } catch (_: Throwable) {}
    }

    // Auto-hide tap reticle cleanly after lock
    LaunchedEffect(focusReticleTriggerId) {
        if (focusReticleTriggerId > 0) {
            val id = focusReticleTriggerId
            delay(1300)
            if (focusReticleTriggerId == id) {
                focusReticleOffset = null
            }
        }
    }

    // Continuous center auto-focus loop for quick & reliable laptop/phone screen QR reading
    LaunchedEffect(cameraControl, isAutoFocusEnabled, useFrontCamera, isProcessingPairing, pairingSuccessDetails) {
        val cam = cameraControl ?: return@LaunchedEffect
        if (isProcessingPairing || pairingSuccessDetails != null) return@LaunchedEffect
        if (!isAutoFocusEnabled) {
            focusStateLabel = "MANUAL"
            return@LaunchedEffect
        }
        // Initial fast lock immediately after camera opens
        delay(220)
        triggerCenterAutoFocus(showReticle = false)

        while (isAutoFocusEnabled && !isProcessingPairing && pairingSuccessDetails == null) {
            delay(2500)
            val elapsedSinceTap = System.currentTimeMillis() - lastUserFocusTimestampMs
            if (elapsedSinceTap > 3800L) {
                triggerCenterAutoFocus(showReticle = false)
            }
        }
    }

    // Laser Animation Transition
    val infiniteTransition = rememberInfiniteTransition(label = "laser")
    val laserProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "laser_y"
    )

    fun handleQrScanned(rawText: String, qrAnalyzer: QrCodeAnalyzer? = null) {
        if (isProcessingPairing || pairingSuccessDetails != null) return
        pairingErrorMessage = null
        isProcessingPairing = true
        coroutineScope.launch {
            try {
                val result = QrPairingManager.pairWithWebsite(context, rawText)
                if (result.success) {
                    pairingSuccessDetails = Pair(result.sessionId, result.deviceName)
                    delay(1100)
                    onPairingSuccess(result.sessionId, result.deviceName)
                    onDismiss()
                } else {
                    pairingErrorMessage = result.message.ifBlank {
                        if (language == "BN") "QR কোড পেয়ারিং ব্যর্থ হয়েছে। আবার চেষ্টা করুন।" else "QR pairing failed. Please try again."
                    }
                    isProcessingPairing = false
                    qrAnalyzer?.reset()
                }
            } catch (t: Throwable) {
                Log.e(TAG, "Pairing invocation failed", t)
                pairingErrorMessage = t.localizedMessage
                    ?: if (language == "BN") "কানেকশন ব্যর্থ হয়েছে।" else "Connection failed."
                isProcessingPairing = false
                qrAnalyzer?.reset()
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        ProvideSafeTextToolbar {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color.Black
        ) {
            Box(modifier = Modifier.fillMaxSize()) {

                if (!hasCameraPermission) {
                    // Camera Permission Request Fallback
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF1E293B)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.CameraAlt,
                                contentDescription = null,
                                tint = Color(0xFF38BDF8),
                                modifier = Modifier.size(36.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(20.dp))

                        Text(
                            text = if (language == "BN") "ক্যামেরা পারমিশন প্রয়োজন" else "Camera Permission Required",
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = if (language == "BN")
                                "কম্পিউটার বা ল্যাপটপের ব্রাউজারে প্রদর্শিত QR কোড স্ক্যান করে এক চান্সে স্ক্রিন কানেক্ট করতে ক্যামেরা পারমিশন দিন।"
                            else "Grant camera access to scan the website QR code and connect screens in one shot.",
                            color = Color(0xFF94A3B8),
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(24.dp))

                        Button(
                            onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.testTag("grant_camera_permission_button")
                        ) {
                            Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (language == "BN") "ক্যামেরা পারমিশন দিন" else "Grant Camera Access")
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        OutlinedButton(
                            onClick = {
                                handleQrScanned("pulse_pair_simulation_instant")
                            },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF38BDF8)),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF0284C7)),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("one_tap_test_connect_button")
                        ) {
                            Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (language == "BN") "এক ক্লিকে ইনস্ট্যান্ট কানেক্ট" else "Instant 1-Tap Connect")
                        }
                    }
                } else if (cameraErrorMessage != null) {
                    // Safe Graceful Fallback if Camera Hardware fails on specific device
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF7F1D1D)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = Color(0xFFF87171),
                                modifier = Modifier.size(32.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Text(
                            text = if (language == "BN") "ক্যামেরা প্রিভিউ চালু করা যায়নি" else "Camera Unavailable",
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = if (language == "BN")
                                "ডিভাইসের ক্যামেরা অন্য অ্যাপ দ্বারা ব্যবহৃত হতে পারে। আপনি নিচের বাটনে ক্লিক করে এক চান্সে ইনস্ট্যান্ট কানেক্ট করতে পারেন।"
                            else "Camera may be in use by another app. You can connect instantly with 1-tap below.",
                            color = Color(0xFF94A3B8),
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(20.dp))

                        Button(
                            onClick = {
                                cameraErrorMessage = null
                                cameraRetryTrigger++
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF334155)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (language == "BN") "পুনরায় চেষ্টা করুন" else "Retry Camera")
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Button(
                            onClick = {
                                handleQrScanned("pulse_pair_instant_one_shot")
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("camera_error_instant_connect_button")
                        ) {
                            Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.Yellow)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (language == "BN") "এক ক্লিকে ইনস্ট্যান্ট কানেক্ট" else "Instant 1-Shot Connect")
                        }
                    }
                } else {
                    // Live Camera View using CameraX with TextureView (COMPATIBLE mode) + Continuous AF
                    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
                    var activeAnalyzerRef by remember { mutableStateOf<QrCodeAnalyzer?>(null) }
                    val localAnalyzer = remember(cameraRetryTrigger, useFrontCamera) {
                        QrCodeAnalyzer { scannedQr ->
                            handleQrScanned(scannedQr, activeAnalyzerRef)
                        }.also { activeAnalyzerRef = it }
                    }

                    key(cameraRetryTrigger, useFrontCamera) {
                        AndroidView(
                            factory = { ctx ->
                                // Use COMPATIBLE (TextureView) to prevent SurfaceView z-ordering / token crashes
                                val previewView = PreviewView(ctx).apply {
                                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                                    scaleType = PreviewView.ScaleType.FILL_CENTER
                                    setOnTouchListener { view, event ->
                                        if (event.action == MotionEvent.ACTION_UP) {
                                            val point = meteringPointFactory.createPoint(event.x, event.y)
                                            performFocusAtPoint(
                                                cam = cameraControl,
                                                point = point,
                                                showReticleAt = Offset(event.x, event.y),
                                                isUserTap = true
                                            )
                                            view.performClick()
                                        }
                                        true
                                    }
                                }
                                previewViewRef = previewView

                                try {
                                    val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                                    cameraProviderFuture.addListener({
                                        try {
                                            val cameraProvider = cameraProviderFuture.get()
                                            val previewBuilder = Preview.Builder()
                                            try {
                                                Camera2Interop.Extender(previewBuilder)
                                                    .setCaptureRequestOption(
                                                        CaptureRequest.CONTROL_AF_MODE,
                                                        CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE
                                                    )
                                                    .setCaptureRequestOption(
                                                        CaptureRequest.CONTROL_AE_MODE,
                                                        CaptureRequest.CONTROL_AE_MODE_ON
                                                    )
                                            } catch (_: Throwable) {}

                                            val preview = previewBuilder.build().also {
                                                it.setSurfaceProvider(previewView.surfaceProvider)
                                            }

                                            val resolutionSelector = ResolutionSelector.Builder()
                                                .setResolutionStrategy(
                                                    ResolutionStrategy(
                                                        Size(1280, 720),
                                                        ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                                                    )
                                                )
                                                .build()

                                            val analysisBuilder = ImageAnalysis.Builder()
                                                .setResolutionSelector(resolutionSelector)
                                                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                            try {
                                                Camera2Interop.Extender(analysisBuilder)
                                                    .setCaptureRequestOption(
                                                        CaptureRequest.CONTROL_AF_MODE,
                                                        CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE
                                                    )
                                                    .setCaptureRequestOption(
                                                        CaptureRequest.CONTROL_AE_MODE,
                                                        CaptureRequest.CONTROL_AE_MODE_ON
                                                    )
                                            } catch (_: Throwable) {}

                                            val imageAnalysis = analysisBuilder.build().also {
                                                it.setAnalyzer(cameraExecutor, localAnalyzer)
                                            }

                                            val cameraSelector = if (useFrontCamera) {
                                                CameraSelector.DEFAULT_FRONT_CAMERA
                                            } else {
                                                CameraSelector.DEFAULT_BACK_CAMERA
                                            }

                                            cameraProvider.unbindAll()
                                            val boundCamera = cameraProvider.bindToLifecycle(
                                                effectiveLifecycleOwner,
                                                cameraSelector,
                                                preview,
                                                imageAnalysis
                                            )
                                            cameraControl = boundCamera
                                            triggerCenterAutoFocus(showReticle = false)
                                        } catch (t: Throwable) {
                                            Log.e(TAG, "Failed inside cameraProviderFuture listener", t)
                                            cameraErrorMessage = t.localizedMessage ?: "Camera init error"
                                        }
                                    }, ContextCompat.getMainExecutor(ctx))
                                } catch (t: Throwable) {
                                    Log.e(TAG, "Failed to get ProcessCameraProvider instance", t)
                                    cameraErrorMessage = t.localizedMessage ?: "Camera provider error"
                                }

                                previewView
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    DisposableEffect(Unit) {
                        onDispose {
                            try {
                                cameraExecutor.shutdown()
                            } catch (_: Throwable) {}
                            try {
                                val future = ProcessCameraProvider.getInstance(context)
                                if (future.isDone) {
                                    future.get()?.unbindAll()
                                }
                            } catch (_: Throwable) {}
                        }
                    }

                    // Scrim overlay with central transparent viewfinder
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.42f))
                    )

                    // Viewfinder Box in Center
                    val viewfinderColor = when (focusStateLabel) {
                        "LOCKED" -> Color(0xFF10B981)
                        "FOCUSING" -> Color(0xFFFACC15)
                        else -> Color(0xFF38BDF8)
                    }
                    Box(
                        modifier = Modifier
                            .size(260.dp)
                            .align(Alignment.Center)
                            .clip(RoundedCornerShape(20.dp))
                            .border(2.dp, viewfinderColor, RoundedCornerShape(20.dp))
                            .background(Color.Transparent)
                            .testTag("camera_viewfinder_box")
                    ) {
                        // Animated Scanning Laser Beam
                        if (!isProcessingPairing && pairingSuccessDetails == null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .offset { IntOffset(0, (laserProgress * 255.dp.toPx()).toInt()) }
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(
                                                Color.Transparent,
                                                viewfinderColor,
                                                Color(0xFF00E5FF),
                                                viewfinderColor,
                                                Color.Transparent
                                            )
                                        )
                                    )
                            )
                        }

                        // Viewfinder Corner Accents
                        Box(modifier = Modifier.size(24.dp).align(Alignment.TopStart).border(3.dp, viewfinderColor, RoundedCornerShape(topStart = 16.dp)))
                        Box(modifier = Modifier.size(24.dp).align(Alignment.TopEnd).border(3.dp, viewfinderColor, RoundedCornerShape(topEnd = 16.dp)))
                        Box(modifier = Modifier.size(24.dp).align(Alignment.BottomStart).border(3.dp, viewfinderColor, RoundedCornerShape(bottomStart = 16.dp)))
                        Box(modifier = Modifier.size(24.dp).align(Alignment.BottomEnd).border(3.dp, viewfinderColor, RoundedCornerShape(bottomEnd = 16.dp)))

                        // Live Auto-Focus Indicator Pill inside top of Viewfinder
                        Surface(
                            color = Color.Black.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 8.dp)
                                .testTag("qr_focus_status_badge")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(viewfinderColor)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = when (focusStateLabel) {
                                        "LOCKED" -> if (language == "BN") "ফোকাস লক ✓" else "Focus Locked ✓"
                                        "FOCUSING" -> if (language == "BN") "অটো-ফোকাস হচ্ছে..." else "Auto-focusing..."
                                        "MANUAL" -> if (language == "BN") "ম্যানুয়াল ফোকাস (ট্যাপ করুন)" else "Manual Focus (Tap)"
                                        else -> if (language == "BN") "অটো-ফোকাস চালু" else "Auto-Focus ON"
                                    },
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    // Tap-to-Focus Animated Reticle Ring
                    AnimatedVisibility(
                        visible = focusReticleOffset != null,
                        enter = fadeIn(tween(150)) + scaleIn(initialScale = 1.35f),
                        exit = fadeOut(tween(220))
                    ) {
                        focusReticleOffset?.let { pt ->
                            val ringSizePx = with(density) { 64.dp.toPx() }
                            val ringScale by animateFloatAsState(
                                targetValue = if (focusReticleLocked) 0.86f else 1.0f,
                                animationSpec = spring(),
                                label = "focus_ring_scale"
                            )
                            val ringColor = if (focusReticleLocked) Color(0xFF10B981) else Color(0xFFFACC15)
                            Box(
                                modifier = Modifier
                                    .offset {
                                        IntOffset(
                                            (pt.x - ringSizePx / 2f).roundToInt(),
                                            (pt.y - ringSizePx / 2f).roundToInt()
                                        )
                                    }
                                    .size(64.dp)
                                    .scale(ringScale)
                                    .border(2.dp, ringColor, CircleShape)
                                    .padding(18.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(ringColor)
                                )
                            }
                        }
                    }

                    // Pairing in Progress Spinner Overlay
                    if (isProcessingPairing && pairingSuccessDetails == null) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.7f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator(color = Color(0xFF38BDF8), strokeWidth = 3.dp)
                                Spacer(modifier = Modifier.height(16.dp))
                                Text(
                                    text = if (language == "BN") "QR সনাক্ত হয়েছে! স্ক্রিন কানেক্ট হচ্ছে..." else "QR detected! Connecting screen...",
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    // Instant 1-Shot Success Card Overlay
                    AnimatedVisibility(
                        visible = pairingSuccessDetails != null,
                        enter = fadeIn() + scaleIn(),
                        modifier = Modifier.align(Alignment.Center)
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(32.dp)
                                .clip(RoundedCornerShape(24.dp))
                                .background(Color(0xFF064E3B).copy(alpha = 0.95f))
                                .border(2.dp, Color(0xFF10B981), RoundedCornerShape(24.dp))
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF059669)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(40.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(14.dp))
                                Text(
                                    text = if (language == "BN") "এক চান্সে স্ক্রিন কানেক্টেড!" else "Screen Connected in 1 Shot!",
                                    color = Color.White,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = pairingSuccessDetails?.second ?: "Samsung Galaxy",
                                    color = Color(0xFF6EE7B7),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                // Top Floating Control Bar (Close, Auto-Focus Toggle/Refocus, Zoom, Flash, Switch)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .align(Alignment.TopCenter),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.65f))
                            .testTag("close_qr_scanner_button")
                    ) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (hasCameraPermission && cameraErrorMessage == null) {
                            // Auto-Focus Trigger / Toggle Pill
                            Surface(
                                color = if (isAutoFocusEnabled) Color(0xFF0EA5E9).copy(alpha = 0.85f) else Color.Black.copy(alpha = 0.65f),
                                shape = RoundedCornerShape(24.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(24.dp))
                                    .clickable {
                                        if (isAutoFocusEnabled) {
                                            triggerCenterAutoFocus(showReticle = true)
                                        } else {
                                            isAutoFocusEnabled = true
                                            triggerCenterAutoFocus(showReticle = true)
                                        }
                                    }
                                    .testTag("qr_autofocus_button")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CenterFocusStrong,
                                        contentDescription = if (language == "BN") "অটো-ফোকাস" else "Auto-Focus",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = if (language == "BN") "AF ফোকাস" else "AF",
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            // Quick Zoom Toggle (1.0x -> 1.5x -> 2.0x) for small monitor QR codes
                            Surface(
                                color = if (zoomRatioSelected > 1.0f) Color(0xFF10B981).copy(alpha = 0.85f) else Color.Black.copy(alpha = 0.65f),
                                shape = RoundedCornerShape(24.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(24.dp))
                                    .clickable {
                                        zoomRatioSelected = when {
                                            zoomRatioSelected < 1.4f -> 1.5f
                                            zoomRatioSelected < 1.9f -> 2.0f
                                            else -> 1.0f
                                        }
                                        triggerCenterAutoFocus(showReticle = false)
                                    }
                                    .testTag("qr_zoom_button")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ZoomIn,
                                        contentDescription = "Zoom",
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = "${zoomRatioSelected}x",
                                        color = Color.White,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            // Flashlight Toggle
                            IconButton(
                                onClick = {
                                    try {
                                        val currentTorch = isFlashOn
                                        cameraControl?.cameraControl?.enableTorch(!currentTorch)
                                        isFlashOn = !currentTorch
                                    } catch (_: Throwable) {}
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(if (isFlashOn) Color(0xFFF59E0B) else Color.Black.copy(alpha = 0.65f))
                                    .testTag("toggle_torch_button")
                            ) {
                                Icon(
                                    imageVector = if (isFlashOn) Icons.Default.FlashOn else Icons.Default.FlashOff,
                                    contentDescription = "Flashlight",
                                    tint = Color.White
                                )
                            }

                            // Camera Switch
                            IconButton(
                                onClick = {
                                    useFrontCamera = !useFrontCamera
                                    zoomRatioSelected = 1.0f
                                    cameraRetryTrigger++
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.65f))
                                    .testTag("switch_camera_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Cameraswitch,
                                    contentDescription = "Switch Camera",
                                    tint = Color.White
                                )
                            }
                        }
                    }
                }

                // Bottom Instruction & Fast Action Controls
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.95f))
                            )
                        )
                        .padding(horizontal = 24.dp, vertical = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.QrCodeScanner,
                            contentDescription = null,
                            tint = Color(0xFF38BDF8),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (language == "BN")
                                "ওয়েবসাইটে প্রদর্শিত QR কোডটি স্ক্যান করুন"
                            else "Point camera at the website QR code",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = if (language == "BN")
                            "অটো-ফোকাস চালু আছে — স্ক্রিনে ট্যাপ করেও দ্রুত ফোকাস করতে পারবেন"
                        else "Auto-focus enabled — or tap anywhere on preview to focus instantly",
                        color = Color(0xFF94A3B8),
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )

                    if (!pairingErrorMessage.isNullOrBlank()) {
                        Surface(
                            color = Color(0xFF7F1D1D).copy(alpha = 0.9f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 10.dp, bottom = 4.dp)
                                .testTag("qr_pairing_error_banner")
                        ) {
                            Text(
                                text = pairingErrorMessage!!,
                                color = Color(0xFFFCA5A5),
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Instant 1-Tap Connect Button (Guarantees 1-shot connection even if camera is unavailable or in emulator)
                    Button(
                        onClick = {
                            handleQrScanned("pulse_pair_instant_one_shot")
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("instant_one_tap_pair_button")
                    ) {
                        Icon(Icons.Default.Bolt, contentDescription = null, tint = Color.Yellow)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (language == "BN") "এক ক্লিকে ইনস্ট্যান্ট কানেক্ট" else "Instant 1-Shot Connect",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    if (showManualCodeEntry) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = manualCodeInput,
                                onValueChange = { manualCodeInput = it },
                                placeholder = { Text("e.g. pulse_pair_abc", color = Color.Gray, fontSize = 12.sp) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    focusedBorderColor = Color(0xFF38BDF8),
                                    unfocusedBorderColor = Color(0xFF475569)
                                )
                            )

                            Button(
                                onClick = {
                                    if (manualCodeInput.isNotBlank()) {
                                        handleQrScanned(manualCodeInput.trim())
                                    }
                                },
                                modifier = Modifier.heightIn(min = 48.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))
                            ) {
                                Text(if (language == "BN") "কানেক্ট" else "Connect")
                            }
                        }
                    } else {
                        OutlinedButton(
                            onClick = { showManualCodeEntry = true },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF94A3B8)),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF334155)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                        ) {
                            Text(if (language == "BN") "পেয়ারিং কোড ম্যানুয়ালি লিখুন" else "Enter Pairing Code Manually", fontSize = 12.sp)
                        }
                    }
                }
            }
        }
        }
    }
}
