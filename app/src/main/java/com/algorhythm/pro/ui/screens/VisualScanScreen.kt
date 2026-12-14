package com.algorhythm.pro.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.algorhythm.pro.R
import com.algorhythm.pro.ui.AlgoViewModel
import com.algorhythm.pro.ui.VisualMatchState
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors
import androidx.camera.core.ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST

@Composable
fun VisualScanScreen(viewModel: AlgoViewModel, onClose: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val visualState by viewModel.visualMatchState.collectAsStateWithLifecycle()
    var cameraGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var deniedOnce by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        cameraGranted = granted
        deniedOnce = !granted
    }

    LaunchedEffect(Unit) {
        if (!cameraGranted) permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    val analyzerExecutor = remember { Executors.newSingleThreadExecutor() }
    val barcodeScanner = remember { BarcodeScanning.getClient() }

    DisposableEffect(Unit) {
        onDispose {
            analyzerExecutor.shutdown()
            barcodeScanner.close()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (cameraGranted) {
            AndroidView(
                factory = { ctx ->
                    val previewView = PreviewView(ctx)
                    val providerFuture = ProcessCameraProvider.getInstance(ctx)
                    providerFuture.addListener(
                        {
                            val provider = providerFuture.get()
                            val preview = Preview.Builder().build().also {
                                it.setSurfaceProvider(previewView.surfaceProvider)
                            }
                            val analysis = ImageAnalysis.Builder()
                                .setBackpressureStrategy(STRATEGY_KEEP_ONLY_LATEST)
                                .build()
                            analysis.setAnalyzer(analyzerExecutor) { proxy ->
                                processFrame(
                                    viewModel = viewModel,
                                    proxy = proxy,
                                    scanner = barcodeScanner
                                )
                            }
                            provider.unbindAll()
                            provider.bindToLifecycle(
                                lifecycleOwner,
                                CameraSelector.DEFAULT_BACK_CAMERA,
                                preview,
                                analysis
                            )
                        },
                        ContextCompat.getMainExecutor(ctx)
                    )
                    previewView
                },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = stringResource(R.string.visual_hint),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (deniedOnce) {
                    Text(
                        text = stringResource(R.string.error_visual_unavailable),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                androidx.compose.material3.TextButton(onClick = {
                    permissionLauncher.launch(Manifest.permission.CAMERA)
                }) {
                    Text(text = stringResource(R.string.action_visual_search))
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            when (visualState) {
                is VisualMatchState.Analyzing -> Text(
                    text = stringResource(R.string.visual_scanning),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimary
                )
                is VisualMatchState.Ready -> {
                    Text(
                        text = stringResource(R.string.visual_result_hint),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Text(
                        text = (visualState as VisualMatchState.Ready).query,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    androidx.compose.material3.TextButton(onClick = onClose) {
                        Text(text = stringResource(R.string.action_close))
                    }
                }
                is VisualMatchState.Failed -> {
                    Text(
                        text = (visualState as VisualMatchState.Failed).message,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    androidx.compose.material3.TextButton(onClick = onClose) {
                        Text(text = stringResource(R.string.action_close))
                    }
                }
                VisualMatchState.Idle -> Text(
                    text = stringResource(R.string.visual_hint),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimary
                )
            }
        }
    }
}

@androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
private fun processFrame(
    viewModel: AlgoViewModel,
    proxy: ImageProxy,
    scanner: com.google.mlkit.vision.barcode.BarcodeScanner
) {
    if (viewModel.visualMatchState.value is VisualMatchState.Analyzing ||
        viewModel.visualMatchState.value is VisualMatchState.Ready
    ) {
        proxy.close()
        return
    }
    if (!com.algorhythm.pro.imaging.YuvToRgb.isSupportedFormat(proxy.format)) {
        proxy.close()
        return
    }

    val mediaImage = proxy.image
    if (mediaImage == null) {
        proxy.close()
        return
    }

    val width = proxy.width
    val height = proxy.height
    val yBuffer = proxy.planes[0].buffer
    val uBuffer = proxy.planes[1].buffer
    val vBuffer = proxy.planes[2].buffer
    val yRowStride = proxy.planes[0].rowStride
    val uvRowStride = proxy.planes[1].rowStride
    val uvPixelStride = proxy.planes[1].pixelStride

    val yBytes = ByteArray(yBuffer.remaining())
    yBuffer.get(yBytes)
    val uBytes = ByteArray(uBuffer.remaining())
    uBuffer.get(uBytes)
    val vBytes = ByteArray(vBuffer.remaining())
    vBuffer.get(vBytes)

    val inputImage = InputImage.fromMediaImage(mediaImage, proxy.imageInfo.rotationDegrees)
    scanner.process(inputImage)
        .addOnSuccessListener { barcodes ->
            val barcode = barcodes.firstNotNullOfOrNull { it.rawValue }
            viewModel.runVisualMatch(
                yPlane = yBytes,
                uPlane = uBytes,
                vPlane = vBytes,
                width = width,
                height = height,
                yRowStride = yRowStride,
                uvRowStride = uvRowStride,
                uvPixelStride = uvPixelStride,
                barcode = barcode
            )
        }
        .addOnCompleteListener {
            proxy.close()
        }
}
