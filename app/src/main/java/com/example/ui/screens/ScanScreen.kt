package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.domain.parseShopQr
import com.example.ui.CustomerUiState
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StampMateBody
import com.example.ui.components.StampMateButton
import com.example.ui.components.StampMateCard
import com.example.ui.components.StampMateScreen
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors

@Composable
fun CustomerScanScreen(
    state: CustomerUiState,
    onValidShopScanned: (String) -> Unit,
    onClearScanFeedback: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionRequested by remember { mutableStateOf(false) }
    var canAskAgain by remember { mutableStateOf(true) }
    var invalidCodeScanned by remember { mutableStateOf(false) }
    var awaitingResult by remember { mutableStateOf(false) }
    var cameraError by remember { mutableStateOf<String?>(null) }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasPermission = granted
        permissionRequested = true
        if (!granted) {
            val activity = context.findActivity()
            canAskAgain = if (activity != null) {
                ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA)
            } else {
                false
            }
        }
    }

    if (!hasPermission) {
        StampMateScreen(modifier = modifier) {
            EmptyStateCard(
                icon = Icons.Filled.PhotoCamera,
                title = stringResource(R.string.scan_permission_title),
                message = stringResource(R.string.scan_permission_message),
            )
            if (!permissionRequested || canAskAgain) {
                StampMateButton(
                    label = stringResource(R.string.scan_allow_camera),
                    onClick = { launcher.launch(Manifest.permission.CAMERA) },
                    testTag = "allow_camera_button",
                )
            } else {
                StampMateButton(
                    label = stringResource(R.string.scan_open_settings),
                    onClick = {
                        val intent = Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", context.packageName, null),
                        )
                        context.startActivity(intent)
                    },
                    testTag = "open_settings_button",
                )
            }
        }
        return
    }

    StampMateScreen(modifier = modifier) {
        StampMateBody(
            text = stringResource(R.string.scan_hint),
            muted = true,
            center = true,
        )

        val currentError = cameraError
        when {
            currentError != null -> {
                StampMateCard {
                    StampMateBody(text = "The camera could not start: $currentError")
                }
            }
            state.submittingScan -> {
                StampMateCard {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
                    StampMateBody(text = "Sending stamp request...", center = true, muted = true)
                }
            }
            invalidCodeScanned -> {
                StampMateCard {
                    StampMateBody(text = stringResource(R.string.scan_invalid_qr))
                    StampMateButton(
                        label = stringResource(R.string.scan_again),
                        onClick = {
                            invalidCodeScanned = false
                            awaitingResult = false
                            onClearScanFeedback()
                        },
                        testTag = "scan_again_button",
                    )
                }
            }
            state.scanMessage != null || state.scanError != null -> {
                StampMateCard {
                    if (state.scanMessage != null) {
                        StatusBadge(text = "Request update", positive = true)
                        StampMateBody(text = state.scanMessage)
                    }
                    if (state.scanError != null) {
                        StampMateBody(text = state.scanError)
                    }
                    StampMateButton(
                        label = stringResource(R.string.scan_again),
                        onClick = {
                            awaitingResult = false
                            onClearScanFeedback()
                        },
                        testTag = "scan_again_button",
                    )
                }
            }
            !awaitingResult -> {
                QrCameraPreview(
                    onQrScanned = { rawValue ->
                        awaitingResult = true
                        val shopId = parseShopQr(rawValue)
                        if (shopId != null) {
                            onValidShopScanned(shopId)
                        } else {
                            invalidCodeScanned = true
                        }
                    },
                    onError = { message ->
                        cameraError = message
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalGetImage::class)
@Composable
internal fun QrCameraPreview(
    onQrScanned: (String) -> Unit,
    onError: (String) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember { PreviewView(context) }
    val executor = remember { Executors.newSingleThreadExecutor() }
    val scanner = remember {
        BarcodeScanning.getClient(
            BarcodeScannerOptions.Builder()
                .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
                .build()
        )
    }
    var scannedOnce by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        var boundProvider: ProcessCameraProvider? = null

        val listener = Runnable {
            try {
                val cameraProvider = cameraProviderFuture.get()
                boundProvider = cameraProvider

                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }

                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()

                analysis.setAnalyzer(executor) { imageProxy ->
                    val mediaImage = imageProxy.image
                    if (mediaImage != null && !scannedOnce) {
                        val image = InputImage.fromMediaImage(
                            mediaImage,
                            imageProxy.imageInfo.rotationDegrees,
                        )
                        scanner.process(image)
                            .addOnSuccessListener { barcodes ->
                                val raw = barcodes.firstOrNull()?.rawValue
                                if (!raw.isNullOrEmpty() && !scannedOnce) {
                                    scannedOnce = true
                                    onQrScanned(raw)
                                }
                            }
                            .addOnCompleteListener {
                                imageProxy.close()
                            }
                    } else {
                        imageProxy.close()
                    }
                }

                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    analysis,
                )
            } catch (e: Exception) {
                onError(e.message ?: "Unable to initialize camera.")
            }
        }

        cameraProviderFuture.addListener(listener, ContextCompat.getMainExecutor(context))

        onDispose {
            boundProvider?.unbindAll()
            scanner.close()
            executor.shutdown()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(20.dp)),
    ) {
        AndroidView(
            factory = { previewView },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
