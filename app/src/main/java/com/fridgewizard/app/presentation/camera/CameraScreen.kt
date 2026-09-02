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
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fridgewizard.app.R
import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.presentation.common.toMessageRes
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.Executor

private const val TAG = "CameraScreen"

/**
 * CameraX ile uygulama içi çekim ve kamera izin ekranı (issue #4).
 * Cihaz rotasyonu, canlı izleme (preview), çekim rehberi ve izin durumlarını yönetir.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CameraScreen(
    onNavigateBack: () -> Unit,
    onPhotoCaptured: (String) -> Unit,
    viewModel: CameraViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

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

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is CameraEffect.PhotoReady -> onPhotoCaptured(effect.uriString)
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
                        onImageCaptureReady = { capture -> imageCapture = capture },
                        onBindError = {
                            viewModel.onAction(CameraAction.PreviewFailed(AppError.CameraUnavailable))
                        },
                        onCaptureClick = {
                            val capture = imageCapture ?: return@CameraPreviewContent
                            takePhoto(
                                context = context,
                                imageCapture = capture,
                                mainExecutor = ContextCompat.getMainExecutor(context),
                                onCaptured = { uriString ->
                                    viewModel.onAction(CameraAction.PhotoCaptured(uriString))
                                },
                                onError = { error ->
                                    viewModel.onAction(CameraAction.CaptureFailed(error))
                                },
                            )
                        },
                    )
                }
                state.permissionState == CameraPermissionState.SHOW_RATIONALE -> {
                    CameraPermissionRationaleSheet(
                        onGrantClick = {
                            permissionLauncher.launch(Manifest.permission.CAMERA)
                        },
                        onDismissClick = {
                            viewModel.onAction(CameraAction.DismissRationale)
                        },
                    )
                }
                state.permissionState == CameraPermissionState.PERMANENTLY_DENIED -> {
                    CameraPermissionDeniedContent(
                        onOpenSettings = {
                            val intent = Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", context.packageName, null),
                            )
                            context.startActivity(intent)
                        },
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
        AndroidView(
            factory = { previewView },
            modifier = Modifier
                .fillMaxSize()
                .testTag("camera_preview_view"),
        )

        // Çekim rehberi ipucu
        Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f),
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .align(Alignment.TopCenter),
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
                .padding(bottom = 32.dp)
                .align(Alignment.BottomCenter),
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

@Composable
private fun CameraPermissionDeniedContent(
    onOpenSettings: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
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
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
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

private fun takePhoto(
    context: Context,
    imageCapture: ImageCapture,
    mainExecutor: Executor,
    onCaptured: (String) -> Unit,
    onError: (AppError) -> Unit,
) {
    val photoFile = File(
        context.cacheDir,
        "capture_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(System.currentTimeMillis())}.jpg",
    )

    val outputOptions = ImageCapture.OutputFileOptions.Builder(photoFile).build()

    imageCapture.takePicture(
        outputOptions,
        mainExecutor,
        object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                val savedUri = Uri.fromFile(photoFile)
                onCaptured(savedUri.toString())
            }

            override fun onError(exception: ImageCaptureException) {
                onError(AppError.ImageUnreadable)
            }
        },
    )
}
