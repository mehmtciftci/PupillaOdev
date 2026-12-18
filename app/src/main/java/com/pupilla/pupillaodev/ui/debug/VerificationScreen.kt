package com.pupilla.pupillaodev.ui.debug

import android.Manifest
import android.content.res.Configuration
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.Switch
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.pupilla.pupillaodev.Config
import com.pupilla.pupillaodev.R
import com.pupilla.pupillaodev.data.CapturedPhotoStore
import com.pupilla.pupillaodev.camera.CameraFacing
import com.pupilla.pupillaodev.camera.ImageLoadResult
import com.pupilla.pupillaodev.camera.OrientedImage
import com.pupilla.pupillaodev.camera.OrientedImageLoader
import com.pupilla.pupillaodev.measure.CalibrationResult
import com.pupilla.pupillaodev.measure.BinocularPd
import com.pupilla.pupillaodev.measure.BinocularPdResult
import com.pupilla.pupillaodev.measure.IrisCalibration
import com.pupilla.pupillaodev.measure.IrisCalibrationResult
import com.pupilla.pupillaodev.measure.MeasurementScale
import com.pupilla.pupillaodev.measure.MeasurementScaleSource
import com.pupilla.pupillaodev.measure.QualityVerdict
import com.pupilla.pupillaodev.ui.calibration.CardCalibrationScreen
import com.pupilla.pupillaodev.ui.calibration.FittingHeightScreen
import com.pupilla.pupillaodev.ui.calibration.FittingHeightSelection
import com.pupilla.pupillaodev.ui.calibration.IrisCenterReviewScreen
import com.pupilla.pupillaodev.vision.FaceLandmarkerRunner
import com.pupilla.pupillaodev.vision.FaceQualityAnalyzer
import com.pupilla.pupillaodev.vision.IrisDebugOverlay
import com.pupilla.pupillaodev.vision.IrisMappingResult
import com.pupilla.pupillaodev.vision.IrisCenters
import com.pupilla.pupillaodev.vision.LandmarkMapper
import com.pupilla.pupillaodev.vision.LandmarkRunResult
import com.pupilla.pupillaodev.vision.NormalizedLandmark
import com.pupilla.pupillaodev.vision.QualityAnalysis
import com.pupilla.pupillaodev.vision.SubjectEye
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

private const val CAPTURE_FILE_NAME = "verification_capture.jpg"

private sealed interface ScreenState {
    data object Idle : ScreenState
    data object Working : ScreenState
    data class Failed(val reason: String) : ScreenState
    data class Ready(
        val image: OrientedImage,
        val displayRotationDegrees: Int?,
        val iris: IrisMappingResult,
        val irisCalibration: IrisCalibrationResult,
        val quality: QualityAnalysis? = null,
        val landmarks: List<NormalizedLandmark>? = null,
    ) : ScreenState
}

/** Photo capture, calibration and preliminary measurement UI. */
@Composable
fun VerificationScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val activity = context as ComponentActivity
    val scope = rememberCoroutineScope()
    val runner = remember { FaceLandmarkerRunner(context.applicationContext) }
    val captureFile = remember { File(context.cacheDir, CAPTURE_FILE_NAME) }
    val previewView = remember {
        PreviewView(context).apply { scaleType = PreviewView.ScaleType.FIT_CENTER }
    }

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var cameraOpened by remember { mutableStateOf(false) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        hasPermission = it
        cameraOpened = it
        if (!it) cameraError = "Kamera izni verilmedi. Fotoğrafı galeriden seçebilirsiniz."
    }

    var lensFacing by remember { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var hasFlashUnit by remember { mutableStateOf(false) }
    var flashEnabled by remember { mutableStateOf(false) }
    var cameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var state by remember { mutableStateOf<ScreenState>(ScreenState.Idle) }
    var reviewingEyeCenters by remember { mutableStateOf(false) }
    var editedIrisCenters by remember { mutableStateOf<IrisCenters?>(null) }
    var calibrating by remember { mutableStateOf(false) }
    var markingFittingHeight by remember { mutableStateOf(false) }
    var showingResult by remember { mutableStateOf(false) }
    var calibration by remember { mutableStateOf<MeasurementScale?>(null) }
    var fittingHeightSelection by remember { mutableStateOf<FittingHeightSelection?>(null) }
    var showIrisCalibration by remember { mutableStateOf(false) }
    var galleryPickerOpen by remember { mutableStateOf(false) }
    var saveCaptures by remember { mutableStateOf(false) }
    var saveStatus by remember { mutableStateOf("") }
    var savedCaptureCount by remember { mutableIntStateOf(0) }
    val storagePermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        saveCaptures = it
        if (!it) saveStatus = "Galeriye kaydetmek için depolama izni gerekli."
    }

    fun resetPhotoState() {
        reviewingEyeCenters = false
        editedIrisCenters = null
        calibrating = false
        markingFittingHeight = false
        showingResult = false
        calibration = null
        fittingHeightSelection = null
        showIrisCalibration = false
        state = ScreenState.Working
    }

    fun startNewMeasurement() {
        resetPhotoState()
        captureFile.delete()
        saveStatus = ""
        cameraError = null
        cameraOpened = false
        state = ScreenState.Idle
    }

    suspend fun processPhoto(file: File, facing: CameraFacing, rotationDegrees: Int?) {
        try {
            val loaded = withContext(Dispatchers.IO) { OrientedImageLoader().load(file, facing) }
            when (loaded) {
                is ImageLoadResult.Failure -> state = ScreenState.Failed(loaded.reason)
                is ImageLoadResult.Success -> {
                    val image = loaded.image
                    val run = withContext(Dispatchers.Default) { runner.detect(image.bitmap) }
                    val iris = when (run) {
                        is LandmarkRunResult.Success -> LandmarkMapper.irisCenters(run.landmarks, image.imageSpace)
                        LandmarkRunResult.NoFace -> IrisMappingResult.Failure("Yüz bulunamadı.")
                        is LandmarkRunResult.Error -> IrisMappingResult.Failure(run.reason)
                    }
                    val quality = withContext(Dispatchers.Default) {
                        (run as? LandmarkRunResult.Success)?.let {
                            FaceQualityAnalyzer.analyze(image.bitmap, image.imageSpace, it, Config.QUALITY_THRESHOLDS)
                        }
                    }
                    val irisCalibration = when {
                        iris is IrisMappingResult.Failure -> IrisCalibrationResult.Failure(iris.reason)
                        quality?.report?.verdict == QualityVerdict.REJECTED ->
                            IrisCalibrationResult.Failure("Fotoğraf kalite kontrolünde reddedildi.")
                        run is LandmarkRunResult.Success ->
                            IrisCalibration.calibrate(run.landmarks, image.imageSpace)
                        else -> IrisCalibrationResult.Failure("İris kenar noktaları bulunamadı.")
                    }
                    editedIrisCenters = (iris as? IrisMappingResult.Success)?.centers
                    reviewingEyeCenters = editedIrisCenters != null
                    state = ScreenState.Ready(
                        image = image,
                        displayRotationDegrees = rotationDegrees,
                        iris = iris,
                        irisCalibration = irisCalibration,
                        quality = quality,
                        landmarks = (run as? LandmarkRunResult.Success)?.landmarks,
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            state = ScreenState.Failed("Fotoğraf işlenemedi. Başka bir fotoğraf seçin veya tekrar çekin.")
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        galleryPickerOpen = false
        if (uri != null) {
            resetPhotoState()
            scope.launch {
                var importedFile: File? = null
                try {
                    val file = withContext(Dispatchers.IO) {
                        File.createTempFile("gallery_import_", ".image", context.cacheDir)
                    }
                    importedFile = file
                    withContext(Dispatchers.IO) {
                        val input = context.contentResolver.openInputStream(uri)
                            ?: throw java.io.IOException("Seçilen fotoğraf açılamadı.")
                        input.use { source -> file.outputStream().use { target -> source.copyTo(target) } }
                    }
                    processPhoto(file, CameraFacing.UNKNOWN, null)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    state = ScreenState.Failed("Galerideki fotoğraf okunamadı. Başka bir fotoğraf seçin.")
                } finally {
                    importedFile?.delete()
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            cameraProvider?.unbindAll()
            runner.close()
            captureFile.delete()
        }
    }

    LaunchedEffect(hasPermission, lensFacing, cameraOpened) {
        imageCapture = null
        hasFlashUnit = false
        flashEnabled = false
        cameraError = null
        if (!hasPermission || !cameraOpened) {
            cameraProvider?.unbindAll()
            return@LaunchedEffect
        }
        try {
            val provider = ProcessCameraProvider.awaitInstance(context)
            val preview = Preview.Builder().build()
            preview.setSurfaceProvider(previewView.surfaceProvider)
            val capture = ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                .setFlashMode(ImageCapture.FLASH_MODE_OFF)
                .build()
            val selector = CameraSelector.Builder().requireLensFacing(lensFacing).build()
            provider.unbindAll()
            val camera = provider.bindToLifecycle(activity, selector, preview, capture)
            cameraProvider = provider
            hasFlashUnit = camera.cameraInfo.hasFlashUnit()
            imageCapture = capture
        } catch (e: Exception) {
            cameraError = "Kamera açılamadı: ${e.message}"
        }
    }

    fun takePhoto() {
        val capture = imageCapture ?: return
        val display = previewView.display
        if (display == null) {
            state = ScreenState.Failed("Ekran yönü okunamadı; fotoğraf çekilmedi.")
            return
        }
        val facingAtCapture =
            if (lensFacing == CameraSelector.LENS_FACING_FRONT) CameraFacing.FRONT else CameraFacing.BACK
        capture.targetRotation = display.rotation
        val rotationDegrees = surfaceRotationToDegrees(capture.targetRotation)
        val saveThisCapture = saveCaptures
        capture.flashMode = if (hasFlashUnit && flashEnabled)
            ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF

        resetPhotoState()
        captureFile.delete()

        // CameraX records this choice in saved-image orientation metadata; the real R test remains required.
        val metadata = ImageCapture.Metadata().apply { isReversedHorizontal = false }
        val options = ImageCapture.OutputFileOptions.Builder(captureFile).setMetadata(metadata).build()

        capture.takePicture(
            options,
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                    scope.launch {
                        if (saveThisCapture) {
                            try {
                                val name = withContext(Dispatchers.IO) {
                                    CapturedPhotoStore.save(context.contentResolver, captureFile)
                                }
                                savedCaptureCount += 1
                                saveStatus = "Galeriye kaydedildi ($savedCaptureCount): $name"
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                saveStatus = "Bu fotoğraf galeriye kaydedilemedi. Yeni çekimden önce kaydı kontrol edin."
                            }
                        }
                        processPhoto(captureFile, facingAtCapture, rotationDegrees)
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    state = ScreenState.Failed("Fotoğraf çekilemedi: ${exception.message}")
                }
            }
        )
    }

    val readyForCalibration = state as? ScreenState.Ready
    if (reviewingEyeCenters && readyForCalibration != null && editedIrisCenters != null) {
        IrisCenterReviewScreen(
            image = readyForCalibration.image,
            automaticCenters = (readyForCalibration.iris as IrisMappingResult.Success).centers,
            centers = editedIrisCenters!!,
            onCentersChanged = { editedIrisCenters = it },
            onNext = {
                reviewingEyeCenters = false
                markingFittingHeight = true
            },
            onBack = { reviewingEyeCenters = false },
            modifier = modifier,
        )
        return
    }
    if (calibrating && readyForCalibration != null) {
        // Full-screen: the zoomable photo must not sit inside the scrolling column below.
        CardCalibrationScreen(
            image = readyForCalibration.image,
            irisEstimateAvailable = readyForCalibration.irisCalibration is IrisCalibrationResult.Success &&
                readyForCalibration.quality?.report?.verdict != QualityVerdict.REJECTED,
            irisEstimateStatus = when {
                readyForCalibration.quality?.report?.verdict == QualityVerdict.REJECTED ->
                    "Fotoğraf kalite kontrolünde reddedildi; yedek kalibrasyon kullanılamaz."
                readyForCalibration.irisCalibration is IrisCalibrationResult.Failure ->
                    "İris yedek kalibrasyonu kullanılamıyor: ${readyForCalibration.irisCalibration.reason}"
                else -> "İris yedek kalibrasyonu kullanılamıyor."
            },
            onConfirmed = {
                calibration = it
                showIrisCalibration = false
                calibrating = false
                showingResult = true
            },
            onUseIrisEstimate = {
                calibration = readyForCalibration.irisCalibration as? IrisCalibrationResult.Success
                showIrisCalibration = false
                calibrating = false
                showingResult = calibration != null
            },
            onCancel = { calibrating = false },
            modifier = modifier,
        )
        return
    }

    if (markingFittingHeight && readyForCalibration != null) {
        val activeCalibration = calibration?.takeIf { it.imageSpace === readyForCalibration.image.imageSpace }
        val activeFittingSelection = fittingHeightSelection?.takeIf {
            it.rightBottomA.imageSpace === readyForCalibration.image.imageSpace
        }
        FittingHeightScreen(
            image = readyForCalibration.image,
            centers = editedIrisCenters,
            meanIrisDiameterPx = (readyForCalibration.irisCalibration as? IrisCalibrationResult.Success)?.meanDiameterPx,
            initialSelection = activeFittingSelection,
            onConfirmed = {
                fittingHeightSelection = it
                markingFittingHeight = false
                if (activeCalibration == null) {
                    calibrating = true
                    showingResult = false
                } else {
                    showingResult = true
                }
            },
            onCancel = { markingFittingHeight = false },
            modifier = modifier,
        )
        return
    }

    if (showingResult && readyForCalibration != null) {
        PdResultScreen(
            centers = editedIrisCenters,
            irisFailureReason = (readyForCalibration.iris as? IrisMappingResult.Failure)?.reason,
            landmarks = readyForCalibration.landmarks,
            imageSpace = readyForCalibration.image.imageSpace,
            imageIsMirrored = readyForCalibration.image.sourceOrientation.includesMirror,
            calibration = calibration?.takeIf { it.imageSpace === readyForCalibration.image.imageSpace },
            fittingHeightSelection = fittingHeightSelection?.takeIf {
                it.rightBottomA.imageSpace === readyForCalibration.image.imageSpace
            },
            quality = readyForCalibration.quality,
            cameraFacing = readyForCalibration.image.cameraFacing,
            exifValue = readyForCalibration.image.sourceOrientation.exifValue,
            onMarkFittingHeight = { markingFittingHeight = true },
            onReviewEyeCenters = { reviewingEyeCenters = true },
            onBack = { showingResult = false },
            onRecalibrate = { calibrating = true },
            onNewMeasurement = { startNewMeasurement() },
            modifier = modifier,
        )
        return
    }

    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val contentScrollState = rememberScrollState()
    LaunchedEffect(state is ScreenState.Ready) { contentScrollState.scrollTo(0) }
    BoxWithConstraints(modifier = modifier) {
        val viewportMaxHeight = maxHeight
        Column(Modifier.fillMaxSize().verticalScroll(contentScrollState).padding(12.dp)) {
            MeasurementStepIndicator(if (state is ScreenState.Ready) 2 else 1, Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            if (state !is ScreenState.Ready && !cameraOpened && state !is ScreenState.Working) {
                Card(Modifier.fillMaxWidth()) {
                    Column(
                        Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("Çekimden önce", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                        Text("• Gözlüğünüzü her zaman taktığınız gibi takın; burnunuzda kaymış olmasın.")
                        Text("• Telefonu dik ve göz hizanızda, yaklaşık 45–60 cm uzakta tutun.")
                        Text("• Başınızı doğal duruşunuzda tutun; ekrana değil, kameranın merceğine bakın.")
                        Text("• Işık yüzünüze önden gelsin; camlarda parlama varsa hafifçe yön değiştirin.")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                enabled = !galleryPickerOpen,
                                onClick = {
                                    if (hasPermission) {
                                        cameraOpened = true
                                        cameraError = null
                                    } else {
                                        permissionLauncher.launch(Manifest.permission.CAMERA)
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            ) { Text("Kamerayı aç") }
                            Button(
                                enabled = !galleryPickerOpen,
                                onClick = {
                                    try {
                                        galleryPickerOpen = true
                                        galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    } catch (_: Exception) {
                                        galleryPickerOpen = false
                                        cameraError = "Fotoğraf seçici açılamadı."
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            ) { Text("Fotoğraf yükle") }
                        }
                        Text(
                            "Ölçüm cihazınızda yapılır. Fotoğraflar sunucuya gönderilmez; galeriye yalnızca kaydetmeyi açarsanız eklenir.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (cameraOpened && state !is ScreenState.Ready && state !is ScreenState.Working) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(
                        checked = saveCaptures,
                        enabled = state !is ScreenState.Working && !galleryPickerOpen,
                        onCheckedChange = { enabled ->
                            if (enabled && Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
                                ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
                                PackageManager.PERMISSION_GRANTED
                            ) {
                                storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                            } else {
                                saveCaptures = enabled
                            }
                        },
                    )
                    Text("Galeriye kaydet")
                }
                if (saveCaptures) {
                    Text("Yeni çekimler galeriye kaydedilir.")
                }
                if (saveStatus.isNotEmpty()) Text(saveStatus)

            }

            if (cameraOpened && !hasPermission && state !is ScreenState.Ready) {
                Text("Kamera izni gerekli.")
                Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                    Text("Kamera iznini ver")
                }
                if (state !is ScreenState.Ready && state !is ScreenState.Working) return@Column
            }

            val switchCamera = {
                lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK)
                    CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK
            }
            val captureEnabled = hasPermission && imageCapture != null &&
                state !is ScreenState.Working && !galleryPickerOpen

            if (state is ScreenState.Ready) {
                Button(onClick = { startNewMeasurement() }) { Text("Yeni ölçüm yap") }
            } else if (cameraOpened && hasPermission && state !is ScreenState.Ready && isLandscape) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BoxWithConstraints(
                        modifier = Modifier.weight(1f).height(viewportMaxHeight * 0.72f),
                        contentAlignment = Alignment.Center,
                    ) {
                        val previewHeight = minOf(maxHeight, maxWidth * 3f / 4f)
                        val previewWidth = previewHeight * 4f / 3f
                        CameraPreviewWithControls(
                            previewView = previewView,
                            flashAvailable = hasFlashUnit,
                            flashEnabled = flashEnabled,
                            controlsEnabled = captureEnabled,
                            onToggleFlash = { flashEnabled = !flashEnabled },
                            modifier = Modifier.width(previewWidth).height(previewHeight),
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Button(enabled = state !is ScreenState.Working && !galleryPickerOpen, onClick = switchCamera) {
                            Text(if (lensFacing == CameraSelector.LENS_FACING_BACK) "Ön kameraya geç" else "Arka kameraya geç")
                        }
                        Spacer(Modifier.height(8.dp))
                        Button(enabled = captureEnabled, onClick = { takePhoto() }) {
                            Text("Fotoğraf çek")
                        }
                    }
                }
            } else if (cameraOpened && hasPermission && state !is ScreenState.Ready) {
                CameraPreviewWithControls(
                    previewView = previewView,
                    flashAvailable = hasFlashUnit,
                    flashEnabled = flashEnabled,
                    controlsEnabled = captureEnabled,
                    onToggleFlash = { flashEnabled = !flashEnabled },
                    modifier = Modifier.fillMaxWidth().aspectRatio(3f / 4f),
                )
                Row {
                    Button(enabled = state !is ScreenState.Working && !galleryPickerOpen, onClick = switchCamera) {
                        Text(if (lensFacing == CameraSelector.LENS_FACING_BACK) "Ön kameraya geç" else "Arka kameraya geç")
                    }
                    Spacer(Modifier.padding(4.dp))
                    Button(enabled = captureEnabled, onClick = { takePhoto() }) {
                        Text("Fotoğraf çek")
                    }
                }
            }
            cameraError?.let { Text(it) }
            Spacer(Modifier.height(8.dp))

            when (val s = state) {
            ScreenState.Idle -> if (cameraOpened) Text("Kamera hazır. Fotoğraf çekebilir veya yeni ölçümden önce galeriden seçebilirsiniz.")
                ScreenState.Working -> Text("İşleniyor…")
                is ScreenState.Failed -> Text(s.reason)
                is ScreenState.Ready -> ReadyContent(
                    s,
                    editedIrisCenters,
                    isLandscape,
                    viewportMaxHeight,
                    calibration?.takeIf { it.imageSpace === s.image.imageSpace },
                    { calibrating = true },
                    showIrisCalibration,
                    { showIrisCalibration = !showIrisCalibration },
                    { reviewingEyeCenters = true },
                )
            }
        }
    }
}

/** UI controls are drawn over the preview only; saved photo pixels stay untouched. */
@Composable
private fun CameraPreviewWithControls(
    previewView: PreviewView,
    flashAvailable: Boolean,
    flashEnabled: Boolean,
    controlsEnabled: Boolean,
    onToggleFlash: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier) {
        AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
        Row(
            modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(8.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Surface(
                modifier = Modifier.weight(1f).padding(end = 8.dp),
                color = Color.Black.copy(alpha = 0.7f),
                contentColor = Color.White,
                shape = MaterialTheme.shapes.small,
            ) {
                Text(
                    "Kamerayı göz hizasında tutun. Kart kalibrasyonu isteğe bağlıdır.",
                    modifier = Modifier.padding(10.dp),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Surface(color = Color.Black.copy(alpha = 0.7f), shape = MaterialTheme.shapes.extraLarge) {
                IconButton(enabled = controlsEnabled && flashAvailable, onClick = onToggleFlash) {
                    Icon(
                        painter = painterResource(if (flashEnabled) R.drawable.ic_flash_on else R.drawable.ic_flash_off),
                        contentDescription = when {
                            !flashAvailable -> "Bu kamerada flaş desteklenmiyor"
                            flashEnabled -> "Flaş açık, kapatmak için dokunun"
                            else -> "Flaş kapalı, açmak için dokunun"
                        },
                        tint = when {
                            !controlsEnabled || !flashAvailable -> Color.White.copy(alpha = 0.38f)
                            flashEnabled -> Color.Yellow
                            else -> Color.White
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ReadyContent(
    s: ScreenState.Ready,
    centers: IrisCenters?,
    isLandscape: Boolean,
    viewportHeight: androidx.compose.ui.unit.Dp,
    calibration: MeasurementScale?,
    onCalibrate: () -> Unit,
    showIrisCalibration: Boolean,
    onToggleIrisCalibration: () -> Unit,
    onReviewEyeCenters: () -> Unit,
) {
    val image = s.image
    var selectedEye by remember(image) { mutableStateOf(SubjectEye.RIGHT) }

    if (isLandscape) {
        Row(
            modifier = Modifier.fillMaxWidth().height(viewportHeight * 0.88f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BoxWithConstraints(
                modifier = Modifier.weight(0.38f).height(viewportHeight * 0.58f),
                contentAlignment = Alignment.Center,
            ) {
                val imageAspect = image.bitmap.width.toFloat() / image.bitmap.height.toFloat()
                val displayWidth = minOf(maxWidth, maxHeight * imageAspect)
                val displayHeight = displayWidth / imageAspect
                IrisDebugOverlay(
                    image = image,
                    centers = centers,
                    selectedEye = selectedEye,
                    modifier = Modifier.width(displayWidth).height(displayHeight),
                )
            }
            Column(
                modifier = Modifier.weight(0.62f).fillMaxHeight().verticalScroll(rememberScrollState())
            ) {
                ReadyDetails(s, centers, calibration, onCalibrate,
                    showIrisCalibration, onToggleIrisCalibration, selectedEye, { selectedEye = it }, onReviewEyeCenters)
            }
        }
    } else {
        IrisDebugOverlay(
            image = image,
            centers = centers,
            selectedEye = selectedEye,
        )
        Spacer(Modifier.height(8.dp))
        ReadyDetails(s, centers, calibration, onCalibrate,
            showIrisCalibration, onToggleIrisCalibration, selectedEye, { selectedEye = it }, onReviewEyeCenters)
    }
}

@Composable
private fun ReadyDetails(
    s: ScreenState.Ready,
    centers: IrisCenters?,
    calibration: MeasurementScale?,
    onCalibrate: () -> Unit,
    showIrisCalibration: Boolean,
    onToggleIrisCalibration: () -> Unit,
    selectedEye: SubjectEye,
    onSelectedEyeChange: (SubjectEye) -> Unit,
    onReviewEyeCenters: () -> Unit,
) {
    val image = s.image
    val orientation = image.sourceOrientation

    var showPhotoInformation by remember(image) { mutableStateOf(false) }
    val pdResult = centers?.let { BinocularPd.measure(it, calibration, s.quality?.report?.verdict) }
    val pdWarningReason = when (val iris = s.iris) {
        is IrisMappingResult.Failure -> iris.reason
        is IrisMappingResult.Success -> (pdResult as? BinocularPdResult.Failure)?.error?.messageTr
    }
    if (pdWarningReason != null &&
        (calibration != null || s.quality?.report?.verdict == QualityVerdict.REJECTED || centers == null)
    ) {
        PdMeasurementWarning(pdWarningReason)
    }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
        if (selectedEye == SubjectEye.RIGHT) Button(onClick = { onSelectedEyeChange(SubjectEye.RIGHT) }, modifier = Modifier.weight(1f)) {
            Text("Sağ gözü kontrol et")
        } else androidx.compose.material3.OutlinedButton(onClick = { onSelectedEyeChange(SubjectEye.RIGHT) }, modifier = Modifier.weight(1f)) {
            Text("Sağ gözü kontrol et")
        }
        if (selectedEye == SubjectEye.LEFT) Button(onClick = { onSelectedEyeChange(SubjectEye.LEFT) }, modifier = Modifier.weight(1f)) {
            Text("Sol gözü kontrol et")
        } else androidx.compose.material3.OutlinedButton(onClick = { onSelectedEyeChange(SubjectEye.LEFT) }, modifier = Modifier.weight(1f)) {
            Text("Sol gözü kontrol et")
        }
    }
    Text("Fotoğraftaki kırmızı ve mavi merkez işaretlerini kontrol edin.")
    OutlinedButton(onClick = onReviewEyeCenters, modifier = Modifier.fillMaxWidth()) {
        Text("Göz merkezlerini düzenle")
    }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
        Button(onClick = onCalibrate, modifier = Modifier.weight(1f)) {
            Text(if (calibration == null) "Kartla kalibre et (önerilen)" else "Kalibrasyonu yeniden yap")
        }
        Button(onClick = { showPhotoInformation = !showPhotoInformation }, modifier = Modifier.weight(1f)) {
            Text(if (showPhotoInformation) "Fotoğraf bilgilerini gizle" else "Fotoğraf bilgileri")
        }
    }
    if (showPhotoInformation) {
        Text("Kamera: ${image.cameraFacing.labelTr}")
        Text("Ekran dönüşü (çekim anı): ${s.displayRotationDegrees?.let { "$it°" } ?: "bilinmiyor"}")
        if (image.cameraFacing == CameraFacing.UNKNOWN) {
            Text("Galeri fotoğrafı: orijinal fotoğrafı kullanın. Eksik EXIF yönü döndürme yapılmadan işlenir; görüntünün doğru yönde olduğunu kontrol edin.")
        }
        Text("EXIF yönü: ${orientation.exifValue} (${orientation.name})")
        Text("includesMirror (EXIF'te ayna var mı): ${orientation.includesMirror}")
        Text("Dik bitmap: ${image.imageSpace.width} x ${image.imageSpace.height} px")
        when (val iris = s.iris) {
            is IrisMappingResult.Failure -> Text("İris noktaları yok: ${iris.reason}")
            is IrisMappingResult.Success -> {
                val c = centers ?: iris.centers
                Text("468 (kırmızı): ${fmt(c.landmark468.xPx)}, ${fmt(c.landmark468.yPx)} px | görüntü içinde: ${c.landmark468.isInsideImage}")
                Text("473 (mavi): ${fmt(c.landmark473.xPx)}, ${fmt(c.landmark473.yPx)} px | görüntü içinde: ${c.landmark473.isInsideImage}")
                if (c != iris.centers) Text("Koordinatlar kullanıcı tarafından düzeltildi.")
                Text("Sağ/sol eşleme: doğrulanmadı (bu ekran ölçüm sonucuna bağlı değil).")
            }
        }

        PoseQualityPanel(s.quality)

        Spacer(Modifier.height(12.dp))
        if (calibration == null) {
            Text("Kart kalibrasyonu yapılmadı.")
        } else {
            val sourceLabel = if (calibration.source == MeasurementScaleSource.CARD) "Kart" else "Yaklaşık iris yedeği"
            Text("Kalibrasyon ($sourceLabel): ${String.format(Locale.US, "%.5f", calibration.mmPerPx)} mm/piksel")
            if (calibration is CalibrationResult.Success) {
                Text(
                    "Kart ucu 1: ${fmt(calibration.pointA.xPx)}, ${fmt(calibration.pointA.yPx)} px | " +
                        "uç 2: ${fmt(calibration.pointB.xPx)}, ${fmt(calibration.pointB.yPx)} px | " +
                        "mesafe: ${fmt(calibration.distancePx)} px"
                )
            } else {
                Text("İris çapı kişiden kişiye değişir; bu ölçek yaklaşık ön kontrol içindir.")
            }
        }
    }

    Spacer(Modifier.height(8.dp))
    if (pdResult is BinocularPdResult.Success) {
        val pdMm = String.format(Locale.forLanguageTag("tr-TR"), "%.2f", pdResult.pdMm)
        val pdPx = String.format(Locale.forLanguageTag("tr-TR"), "%.2f", pdResult.pdPx)
        Text("Binoküler PD: $pdMm mm ($pdPx piksel)")
        Text("Kart ile gözler farklı derinlikteyse ölçüm sapabilir.")
    }

    var showReferenceComparison by remember(image) { mutableStateOf(false) }
    PdComparisonPanel(
        centers = centers,
        calibration = calibration,
        quality = s.quality,
        cameraFacing = image.cameraFacing,
        exifValue = orientation.exifValue,
        expanded = showReferenceComparison,
        onExpandedChange = { expanded ->
            showReferenceComparison = expanded
            if (expanded && showIrisCalibration) onToggleIrisCalibration()
        },
        trailingAction = {
            Button(onClick = {
                if (!showIrisCalibration) showReferenceComparison = false
                onToggleIrisCalibration()
            }, modifier = Modifier.weight(1f)) {
                Text(if (showIrisCalibration) "Yedek kalibrasyonu gizle" else "Yedek kalibrasyon (iris)")
            }
        },
    )

    if (showIrisCalibration) {
        when (val result = s.irisCalibration) {
            is IrisCalibrationResult.Failure -> Text("Yedek kalibrasyon ölçülemedi: ${result.reason}")
            is IrisCalibrationResult.Success -> {
                val scale = String.format(Locale.US, "%.5f", result.mmPerPx)
                Text("Yedek kalibrasyon (iris): $scale mm/piksel")
                Text("İki irisin ortalama çapı: ${fmt(result.meanDiameterPx)} piksel")
                Text("Yaklaşık ${fmt(result.referenceDiameterMm)} mm referans kullanılır. İris çapı kişiden kişiye değiştiği için kartla kalibrasyon daha güvenilirdir.")
                if (s.quality?.report?.verdict == QualityVerdict.UNDETERMINED) {
                    Text("Fotoğraf kalitesi henüz doğrulanmadı. Bu ölçek ön kontrol içindir.")
                }
            }
        }
    }

}

@Composable
private fun PdMeasurementWarning(reason: String) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shape = MaterialTheme.shapes.medium,
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
            Icon(
                painterResource(R.drawable.ic_warning),
                contentDescription = null,
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("Binoküler PD ölçülemedi", style = MaterialTheme.typography.titleSmall)
                Text(reason, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

private fun fmt(v: Double) = String.format(Locale.US, "%.1f", v)
