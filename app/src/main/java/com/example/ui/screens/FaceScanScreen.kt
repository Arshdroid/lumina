package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.mlkit.vision.MlKitAnalyzer
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FaceRetouchingNatural
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.model.PhotoEvent
import com.example.model.UserProfile
import com.example.ui.components.AuroraGlowBackdrop
import com.example.ui.components.AuroraMood
import com.example.ui.theme.LuminaLavenderText
import com.example.ui.theme.LuminaSuccess
import com.example.ui.theme.LuminaVioletAccent
import com.example.util.ImageStorageUtils
import com.example.viewmodel.FaceScanState
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@Composable
fun FaceScanScreen(
    events: List<PhotoEvent>,
    initialEventId: String?,
    userProfile: UserProfile?,
    scanState: FaceScanState,
    onGrantConsent: (autoDeleteSelfie: Boolean) -> Unit,
    onStartMatch: (event: PhotoEvent, selfie: Bitmap, threshold: Int, autoDelete: Boolean) -> Unit,
    onResetScan: () -> Unit,
    onViewMyPhotos: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var selectedEventId by remember(initialEventId, events) {
        mutableStateOf(
            initialEventId?.takeIf { id -> events.any { it.id == id } }
                ?: events.firstOrNull()?.id
        )
    }
    val selectedEvent = events.firstOrNull { it.id == selectedEventId }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var autoDeleteSelfie by remember(userProfile) {
        mutableStateOf(userProfile?.autoDeleteSelfie ?: true)
    }
    var threshold by remember(userProfile) {
        mutableFloatStateOf((userProfile?.defaultThreshold ?: 65L).toFloat())
    }

    var liveFaceReady by remember { mutableStateOf(false) }
    var liveGuidance by remember { mutableStateOf("Position your face inside the circle") }
    var isCapturing by remember { mutableStateOf(false) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    val selfiePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val targetEvent = selectedEvent ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            scope.launch {
                val decoded = ImageStorageUtils.decodeAndCompressUri(context, uri, 640)
                if (decoded != null) {
                    onStartMatch(targetEvent, decoded.first, threshold.roundToInt(), autoDeleteSelfie)
                }
            }
        }
    }

    val isDarkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f

    // Explicit Biometric Consent Gate
    if (userProfile?.biometricConsentGranted != true) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            AuroraGlowBackdrop(
                mood = AuroraMood.COBALT,
                isDarkTheme = isDarkTheme,
                glowHeight = 320.dp,
                modifier = Modifier.align(Alignment.TopCenter)
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 20.dp)
                    .padding(bottom = 104.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.size(54.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Shield,
                                contentDescription = null,
                                tint = LuminaVioletAccent,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                    Text(
                        text = "Biometric Face Scan Consent",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        text = "Before Lumina scans your selfie to locate your photographs:\n\n" +
                            "• Your facial features are used solely to find your photos inside selected event galleries.\n" +
                            "• Facial embeddings are never exposed via public APIs or used to train external AI models.\n" +
                            "• You can delete all match history and face data anytime from Privacy Settings.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text("Auto-delete selfie after match", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Recommended for maximum privacy",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = autoDeleteSelfie,
                                onCheckedChange = { autoDeleteSelfie = it }
                            )
                        }
                    }
                    Button(
                        onClick = { onGrantConsent(autoDeleteSelfie) },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("consent_accept_button")
                    ) {
                        Text("I Consent & Continue", fontWeight = FontWeight.SemiBold)
                    }
                    }
                }
            }
        }
        return
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        AuroraGlowBackdrop(
            mood = AuroraMood.COBALT,
            isDarkTheme = isDarkTheme,
            glowHeight = 320.dp,
            modifier = Modifier.align(Alignment.TopCenter)
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp)
                .padding(bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "AI FACE MATCHING",
                    style = MaterialTheme.typography.labelSmall,
                    color = LuminaLavenderText
                )
                Text("Face Scanner", style = MaterialTheme.typography.headlineLarge)
            }

        // Event Target Selector Pill Row
        if (events.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Select gallery to scan:",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(end = 8.dp)
                ) {
                    items(events, key = { it.id }) { event ->
                        val selected = event.id == selectedEventId
                        Surface(
                            shape = CircleShape,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                1.dp,
                                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                            ),
                            modifier = Modifier
                                .height(38.dp)
                                .clickable { selectedEventId = event.id }
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            ) {
                                Text(
                                    text = event.title,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        } else {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Text(
                    text = "No galleries available yet. Open Discover or scan an event QR code first.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(14.dp)
                )
            }
        }

        // Camera Preview / Progress / Completion Box
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(350.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(Color(0xFF141418)),
            contentAlignment = Alignment.Center
        ) {
            when (scanState) {
                is FaceScanState.AnalyzingSelfie,
                is FaceScanState.Matching -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        CircularProgressIndicator(
                            color = LuminaVioletAccent,
                            modifier = Modifier.size(52.dp)
                        )
                        val title = when (scanState) {
                            is FaceScanState.AnalyzingSelfie -> "Mapping facial landmarks..."
                            is FaceScanState.Matching -> "Scanning photo ${scanState.processedCount} of ${scanState.totalCount}"
                            else -> ""
                        }
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            textAlign = TextAlign.Center
                        )
                        if (scanState is FaceScanState.Matching && scanState.totalCount > 0) {
                            LinearProgressIndicator(
                                progress = { scanState.processedCount.toFloat() / scanState.totalCount },
                                color = LuminaVioletAccent,
                                modifier = Modifier
                                    .fillMaxWidth(0.75f)
                                    .clip(CircleShape)
                            )
                            Text(
                                text = "${scanState.matchesFoundSoFar} match(es) found so far",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.8f)
                            )
                        }
                    }
                }

                is FaceScanState.Completed -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = LuminaSuccess,
                            modifier = Modifier.size(56.dp)
                        )
                        Text(
                            text = if (scanState.matchedCount > 0)
                                "Found ${scanState.matchedCount} photo(s)!"
                            else "No matches above ${scanState.thresholdUsed}%",
                            style = MaterialTheme.typography.headlineSmall,
                            color = Color.White
                        )
                        Text(
                            text = "Scanned ${scanState.scannedCount} photographs in ${scanState.eventTitle}.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.8f),
                            textAlign = TextAlign.Center
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = onResetScan,
                                shape = CircleShape,
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.4f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Scan Again")
                            }
                            Button(
                                onClick = onViewMyPhotos,
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = LuminaVioletAccent,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier.testTag("view_my_photos_after_scan")
                            ) {
                                Text("View My Photos")
                            }
                        }
                    }
                }

                is FaceScanState.Error -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Text(
                            text = scanState.message,
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color(0xFFFFB4AB),
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = onResetScan,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF141418))
                        ) {
                            Text("Try Again")
                        }
                    }
                }

                FaceScanState.Idle -> {
                    if (hasCameraPermission) {
                        val cameraController = remember {
                            LifecycleCameraController(context).apply {
                                cameraSelector = CameraSelector.DEFAULT_FRONT_CAMERA
                            }
                        }
                        val faceDetector = remember {
                            val opts = FaceDetectorOptions.Builder()
                                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                                .setMinFaceSize(0.18f)
                                .build()
                            FaceDetection.getClient(opts)
                        }

                        DisposableEffect(lifecycleOwner) {
                            cameraController.bindToLifecycle(lifecycleOwner)
                            cameraController.setImageAnalysisAnalyzer(
                                ContextCompat.getMainExecutor(context),
                                MlKitAnalyzer(
                                    listOf(faceDetector),
                                    CameraController.COORDINATE_SYSTEM_VIEW_REFERENCED,
                                    ContextCompat.getMainExecutor(context)
                                ) { result ->
                                    val faces = result.getValue(faceDetector).orEmpty()
                                    when {
                                        faces.isEmpty() -> {
                                            liveFaceReady = false
                                            liveGuidance = "Center your face inside the circle"
                                        }
                                        faces.size > 1 -> {
                                            liveFaceReady = false
                                            liveGuidance = "Multiple faces detected — scan one person"
                                        }
                                        else -> {
                                            val f = faces.first()
                                            if (abs(f.headEulerAngleY) > 22f) {
                                                liveFaceReady = false
                                                liveGuidance = "Look straight toward the front lens"
                                            } else {
                                                liveFaceReady = true
                                                liveGuidance = "Face aligned — tap Capture Selfie"
                                            }
                                        }
                                    }
                                }
                            )
                            onDispose {
                                cameraController.clearImageAnalysisAnalyzer()
                                faceDetector.close()
                            }
                        }

                        AndroidView(
                            factory = { ctx ->
                                PreviewView(ctx).apply {
                                    controller = cameraController
                                    scaleType = PreviewView.ScaleType.FILL_CENTER
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )

                        // Circular Face Positioning Guide Overlay
                        val guideColor by animateColorAsState(
                            targetValue = if (liveFaceReady) LuminaSuccess else LuminaVioletAccent,
                            label = "guideColor"
                        )
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val radius = minOf(size.width, size.height) * 0.34f
                            val center = Offset(size.width / 2f, size.height / 2f)
                            drawCircle(
                                color = Color.Black.copy(alpha = 0.22f),
                                radius = radius,
                                center = center
                            )
                            drawCircle(
                                color = guideColor,
                                radius = radius,
                                center = center,
                                style = Stroke(
                                    width = 6f,
                                    pathEffect = if (liveFaceReady) null
                                    else PathEffect.dashPathEffect(floatArrayOf(18f, 12f), 0f)
                                )
                            )
                        }

                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.92f),
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 14.dp)
                        ) {
                            Text(
                                text = liveGuidance,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (liveFaceReady) LuminaSuccess else Color(0xFF141418),
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        }

                        // Capture Selfie Button
                        Surface(
                            shape = CircleShape,
                            color = LuminaVioletAccent,
                            shadowElevation = 6.dp,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 16.dp)
                                .size(64.dp)
                                .clickable(enabled = !isCapturing && selectedEvent != null) {
                                    val targetEvent = selectedEvent ?: return@clickable
                                    isCapturing = true
                                    cameraController.takePicture(
                                        ContextCompat.getMainExecutor(context),
                                        object : ImageCapture.OnImageCapturedCallback() {
                                            override fun onCaptureSuccess(image: ImageProxy) {
                                                val raw = image.toBitmap()
                                                val rot = image.imageInfo.rotationDegrees
                                                image.close()
                                                val oriented = ImageStorageUtils.rotateAndMirrorBitmap(
                                                    raw, rot, mirrorHorizontally = true
                                                )
                                                isCapturing = false
                                                onStartMatch(
                                                    targetEvent,
                                                    oriented,
                                                    threshold.roundToInt(),
                                                    autoDeleteSelfie
                                                )
                                            }

                                            override fun onError(exception: ImageCaptureException) {
                                                isCapturing = false
                                            }
                                        }
                                    )
                                }
                                .testTag("capture_selfie_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (isCapturing) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        modifier = Modifier.size(28.dp)
                                    )
                                } else {
                                    Icon(
                                        Icons.Filled.CameraAlt,
                                        contentDescription = "Capture Selfie",
                                        tint = Color.White,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }
                        }
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.FaceRetouchingNatural,
                                contentDescription = null,
                                tint = LuminaVioletAccent,
                                modifier = Modifier.size(48.dp)
                            )
                            Text(
                                text = "Grant front camera permission for a guided live selfie, or upload a selfie from your library.",
                                style = MaterialTheme.typography.bodyLarge,
                                color = Color.White,
                                textAlign = TextAlign.Center
                            )
                            Button(
                                onClick = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = LuminaVioletAccent,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier.testTag("grant_face_camera_button")
                            ) {
                                Text("Allow Camera")
                            }
                        }
                    }
                }
            }
        }

        // Upload Selfie Alternative + Threshold Control
        OutlinedButton(
            onClick = {
                selfiePickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            enabled = selectedEvent != null && scanState is FaceScanState.Idle,
            shape = CircleShape,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("upload_selfie_button")
        ) {
            Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Upload a Selfie Instead")
        }

        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Similarity Threshold", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "${threshold.roundToInt()}%",
                        style = MaterialTheme.typography.labelLarge,
                        color = LuminaVioletAccent
                    )
                }
                Slider(
                    value = threshold,
                    onValueChange = { threshold = it },
                    valueRange = 45f..90f,
                    steps = 8,
                    colors = SliderDefaults.colors(
                        thumbColor = LuminaVioletAccent,
                        activeTrackColor = LuminaVioletAccent
                    )
                )
                Text(
                    text = "65% is balanced for varying lighting and smiles; 80%+ is ultra-strict.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        }
    }
}
