package com.fridgewizard.app.presentation.camera

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.fridgewizard.app.R
import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.domain.model.CapturedPhoto
import com.fridgewizard.app.presentation.common.toMessageRes
import java.nio.ByteBuffer
import java.util.concurrent.Executor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val TAG = "CameraScreen"

/**
 * CameraX ile uygulama içi çekim ve kamera izin ekranı (issue #4, #234).
 * Cihaz rotasyonu, canlı izleme (preview), çekim rehberi ve izin durumlarını yönetir;
 * çekilen fotoğrafı diske hiç yazmadan bellekte yakalar.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CameraScreen(
    onNavigateBack: () -> Unit,
    onPhotoCaptured: (String) -> Boolean,
    viewModel: CameraViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val currentOnPhotoCaptured by rememberUpdatedState(onPhotoCaptured)

    var imageCapture: ImageCapture? by remember { mutableStateOf(null) }

    // Çekim gibi kurtarılabilir hataları snackbar ile yüzeye çıkar; önizleme
    // bağlama hatası tam ekran "kullanılamıyor" durumuyla ele alındığı için
    // kamera kullanılabilirken (yalnız çekim hataları) gösterilir.
    val errorMessage = state.error?.let { stringResource(it.toMessageRes()) }
    LaunchedEffect(errorMessage) {
        if (errorMessage != null && state.isCameraAvailable) {
            snackbarHostState.showSnackbar(errorMessage)
            viewModel.onAction(CameraAction.ErrorShown)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { isGranted ->
        val activity = context as? android.app.Activity
        val shouldShowRationale = activity?.let {
            ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.CAMERA)
        } ?: false
        viewModel.onAction(CameraAction.PermissionResult(isGranted, shouldShowRationale))
    }

    LaunchedEffect(Unit) {
        val permissionCheck = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA)
        if (permissionCheck == PackageManager.PERMISSION_GRANTED) {
            viewModel.onAction(CameraAction.PermissionResult(isGranted = true, shouldShowRationale = false))
        } else {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    // Tek seferlik kamera efektleri yalnız ekran `STARTED` iken toplanır:
    // döndürme veya arka plana geçişte `onSaveInstanceState` sonrası düşen
    // sonuç eski `NavHostController` üzerinde pop yapmaz, yeni yaşam döngüsü
    // `STARTED` olunca güvenle teslim edilir (issue #234).
    LaunchedEffect(viewModel, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            withContext(Dispatchers.Main.immediate) {
                viewModel.effects.collect { effect ->
                    when (effect) {
                        is CameraEffect.PhotoReady -> {
                            if (currentOnPhotoCaptured(effect.photoToken)) {
                                viewModel.onAction(CameraAction.PhotoHandedOff(effect.photoToken))
                            } else {
                                viewModel.onAction(CameraAction.PhotoHandoffFailed(effect.photoToken))
                            }
                        }
                        CameraEffect.OpenAppSettings -> {
                            val intent = Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", context.packageName, null),
                            )
                            context.startActivity(intent)
                        }
                    }
                }
            }
        }
    }

    CameraContent(
        state = state,
        onNavigateBack = onNavigateBack,
        onRequestPermission = { permissionLauncher.launch(Manifest.permission.CAMERA) },
        onDismissRationale = { viewModel.onAction(CameraAction.DismissRationale) },
        onOpenSettings = {
            val intent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null),
            )
            context.startActivity(intent)
        },
        onImageCaptureReady = { capture -> imageCapture = capture },
        onBindError = {
            viewModel.onAction(CameraAction.PreviewFailed(AppError.CameraUnavailable))
        },
        onCaptureClick = {
            val capture = imageCapture ?: return@CameraContent
            if (!viewModel.tryBeginCapture()) return@CameraContent
            takePhoto(
                imageCapture = capture,
                captureExecutor = viewModel.captureExecutor,
                mainExecutor = ContextCompat.getMainExecutor(context),
                isActive = viewModel::isActive,
                onCaptured = { photo ->
                    viewModel.onAction(CameraAction.PhotoCaptured(photo))
                },
                onCancelled = {
                    viewModel.onAction(CameraAction.CaptureCancelled)
                },
                onError = { error ->
                    viewModel.onAction(CameraAction.CaptureFailed(error))
                },
            )
        },
        snackbarHostState = snackbarHostState,
    )
}

/**
 * Kamera ekranının durumsuz gövdesi (issue #239).
 *
 * Görsel, erişilebilirlik ve adaptif kapıların önizleme dışı durumları
 * (`PERMANENTLY_DENIED`, kamera yok) Hilt ve CameraX olmadan doğrudan
 * çizebilmesi için ayrı tutulur.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CameraContent(
    state: CameraUiState,
    onNavigateBack: () -> Unit,
    onRequestPermission: () -> Unit,
    onDismissRationale: () -> Unit,
    onOpenSettings: () -> Unit,
    onImageCaptureReady: (ImageCapture) -> Unit,
    onBindError: () -> Unit,
    onCaptureClick: () -> Unit,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.title_camera)) },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back_content_desc),
                        )
                    }
                },
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            when {
                !state.isCameraAvailable -> {
                    CameraUnavailableContent(onNavigateBack = onNavigateBack)
                }
                state.permissionState == CameraPermissionState.GRANTED -> {
                    CameraPreviewContent(
                        context = context,
                        lifecycleOwner = lifecycleOwner,
                        isCapturing = state.isCapturing,
                        onImageCaptureReady = onImageCaptureReady,
                        onBindError = onBindError,
                        onCaptureClick = onCaptureClick,
                    )
                }
                state.permissionState == CameraPermissionState.SHOW_RATIONALE -> {
                    CameraPermissionRationaleSheet(
                        onGrantClick = onRequestPermission,
                        onDismissClick = onDismissRationale,
                    )
                }
                state.permissionState == CameraPermissionState.PERMANENTLY_DENIED -> {
                    CameraPermissionDeniedContent(
                        onOpenSettings = onOpenSettings,
                    )
                }
                else -> Unit
            }
        }
    }
}

@Composable
private fun CameraPreviewContent(
    context: Context,
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
    isCapturing: Boolean,
    onImageCaptureReady: (ImageCapture) -> Unit,
    onBindError: () -> Unit,
    onCaptureClick: () -> Unit,
) {
    val previewView = remember { PreviewView(context) }

    DisposableEffect(lifecycleOwner) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        cameraProviderFuture.addListener({
            val cameraProvider = cameraProviderFuture.get()
            val preview = Preview.Builder().build().also {
                it.surfaceProvider = previewView.surfaceProvider
            }
            val capture = ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .build()

            val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA

            try {
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    cameraSelector,
                    preview,
                    capture,
                )
                onImageCaptureReady(capture)
            } catch (e: Exception) {
                // Bağlama hatası sessizce yutulmaz: kaydedilir ve kullanıcıya
                // görünür bir duruma (kamera kullanılamıyor) çevrilir.
                Log.e(TAG, "CameraX bindToLifecycle başarısız", e)
                onBindError()
            }
        }, ContextCompat.getMainExecutor(context))

        onDispose {
            try {
                cameraProviderFuture.get().unbindAll()
            } catch (e: Exception) {
                // Yaşam döngüsü sonlanırken yayılacak yer yok; en azından kaydedilir.
                Log.w(TAG, "CameraX unbindAll (dispose) başarısız", e)
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Önizleme yüzeyi kaydırma kapsayıcısının dışında ve sabit kalır.
        AndroidView(
            factory = { previewView },
            modifier = Modifier
                .fillMaxSize()
                .testTag("camera_preview_view"),
        )

        // Üst ipucu ve alt çekim alanı sığdığında SpaceBetween ile üstte ve altta
        // konumlanır; %200 yazı ölçeği gibi taşma durumlarında kaydırılabilir.
        ScrollableViewportColumn(
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Çekim rehberi ipucu
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
            ) {
                Text(
                    text = stringResource(R.string.camera_quality_tip),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }

            // Çekim butonu
            val captureContentDesc = stringResource(R.string.camera_capture_content_desc)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 32.dp),
                contentAlignment = Alignment.Center,
            ) {
                IconButton(
                    onClick = onCaptureClick,
                    enabled = !isCapturing,
                    modifier = Modifier
                        .size(72.dp)
                        .background(
                            color = MaterialTheme.colorScheme.primary,
                            shape = CircleShape,
                        )
                        .padding(6.dp)
                        .semantics { contentDescription = captureContentDesc }
                        .testTag("camera_capture_button"),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                color = MaterialTheme.colorScheme.onPrimary,
                                shape = CircleShape,
                            ),
                    )
                }
            }
        }
    }
}

@Composable
private fun CameraPermissionDeniedContent(
    onOpenSettings: () -> Unit,
) {
    ScrollableViewportColumn(
        contentPadding = PaddingValues(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = stringResource(R.string.camera_permission_denied_title),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        Text(
            text = stringResource(R.string.camera_permission_denied_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 24.dp),
        )
        Button(
            onClick = onOpenSettings,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("open_settings_button"),
        ) {
            Text(text = stringResource(R.string.camera_permission_open_settings))
        }
    }
}

@Composable
private fun CameraUnavailableContent(
    onNavigateBack: () -> Unit,
) {
    ScrollableViewportColumn(
        contentPadding = PaddingValues(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = stringResource(R.string.error_camera_unavailable),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 24.dp),
        )
        OutlinedButton(
            onClick = onNavigateBack,
            modifier = Modifier.heightIn(min = 48.dp),
        ) {
            Text(text = stringResource(R.string.onboarding_back))
        }
    }
}

/**
 * Dikey kaydırma kapsayıcısı içinde en az görünüm alanı yüksekliğini koruyan sütun
 * (issue #239): `verticalScroll` yükseklik kısıtını sınırsızlaştırdığı için
 * `SpaceBetween` veya `Center` düzenlerinin içeriği üste yığmasını önler.
 */
@Composable
private fun ScrollableViewportColumn(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    content: @Composable ColumnScope.() -> Unit,
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val viewportHeight = if (constraints.hasBoundedHeight) maxHeight else 0.dp
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = viewportHeight)
                    .padding(contentPadding),
                verticalArrangement = verticalArrangement,
                horizontalAlignment = horizontalAlignment,
                content = content,
            )
        }
    }
}

/**
 * Fotoğrafı diske hiç yazmadan CameraX bellek içi geri çağrısıyla yakalar (issue #234).
 *
 * JPEG bayt kopyası [captureExecutor] (IO) üzerinde yapılır; sonuç [mainExecutor]
 * üzerinden [CameraViewModel]'e teslim edilir. [isActive] konfigürasyon değişikliğinden
 * sağ çıkan ViewModel'e bağlıdır: döndürme sırasında çekim sessizce düşmez, yalnız
 * ekran gerçekten kapandığında [ImageProxy] ve tampon bırakılır.
 */
private fun takePhoto(
    imageCapture: ImageCapture,
    captureExecutor: Executor,
    mainExecutor: Executor,
    isActive: () -> Boolean,
    onCaptured: (CapturedPhoto) -> Unit,
    onCancelled: () -> Unit,
    onError: (AppError) -> Unit,
) {
    imageCapture.takePicture(
        captureExecutor,
        createInMemoryCaptureCallback(
            mainExecutor = mainExecutor,
            isActive = isActive,
            onCaptured = onCaptured,
            onCancelled = onCancelled,
            onError = onError,
        ),
    )
}

internal fun createInMemoryCaptureCallback(
    mainExecutor: Executor,
    isActive: () -> Boolean,
    onCaptured: (CapturedPhoto) -> Unit,
    onCancelled: () -> Unit,
    onError: (AppError) -> Unit,
    extractor: (ImageProxy) -> CapturedPhoto? = ::extractCapturedPhoto,
): ImageCapture.OnImageCapturedCallback = object : ImageCapture.OnImageCapturedCallback() {
    override fun onCaptureSuccess(image: ImageProxy) {
        if (!isActive()) {
            image.close()
            return
        }
        val photo = extractor(image)
        mainExecutor.execute {
            if (!isActive()) {
                photo?.wipe()
                return@execute
            }
            if (photo != null) {
                onCaptured(photo)
            } else {
                onError(AppError.ImageUnreadable)
            }
        }
    }

    override fun onError(exception: ImageCaptureException) {
        mainExecutor.execute {
            if (!isActive()) return@execute
            if (exception.imageCaptureError == ImageCapture.ERROR_CAMERA_CLOSED) {
                onCancelled()
            } else {
                onError(AppError.ImageUnreadable)
            }
        }
    }
}

/**
 * [ImageProxy] içindeki JPEG düzlemini bellek içi bayt dizisine kopyalar ve
 * [ImageProxy.close] çağrısını her durumda garanti eder.
 */
internal fun extractCapturedPhoto(image: ImageProxy): CapturedPhoto? =
    try {
        image.use { proxy ->
            extractCapturedPhotoFromBuffer(
                buffer = proxy.planes.firstOrNull()?.buffer,
                rotationDegrees = proxy.imageInfo.rotationDegrees,
            )
        }
    } catch (_: OutOfMemoryError) {
        null
    } catch (_: Exception) {
        null
    }

internal fun extractCapturedPhotoFromBuffer(
    buffer: ByteBuffer?,
    rotationDegrees: Int,
): CapturedPhoto? {
    if (buffer == null) return null
    buffer.rewind()
    val bytes = ByteArray(buffer.remaining())
    if (bytes.isEmpty()) return null
    buffer.get(bytes)
    return CapturedPhoto(
        jpegBytes = bytes,
        rotationDegrees = rotationDegrees,
    )
}
