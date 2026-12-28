package com.example.robotoperator.ui.screens.deliveries

import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.example.robotoperator.data.model.QrScanner
import com.example.robotoperator.data.model.ScanOutcome
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Full-screen camera that reads the delivery QR. Calls [onScanned] once with the raw text of a code that belongs
 * to [deliveryId], then stops the camera. [onDismiss] closes it without a result (the typed code stays available).
 */
@androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
@Composable
fun QrScannerDialog(deliveryId: String, onScanned: (String) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hint by remember { mutableStateOf<String?>(null) }
    val done = remember { AtomicBoolean(false) }
    val executor = remember { Executors.newSingleThreadExecutor() }
    val scanner = remember {
        BarcodeScanning.getClient(BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build())
    }
    var provider by remember { mutableStateOf<ProcessCameraProvider?>(null) }

    DisposableEffect(Unit) {
        onDispose {                                    // camera off on close, rotation or leaving the screen
            provider?.unbindAll()
            scanner.close()
            executor.shutdown()
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().testTag("qr_scanner")) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    val view = PreviewView(ctx)
                    val future = ProcessCameraProvider.getInstance(ctx)
                    future.addListener({
                        try {
                            val cp = future.get()
                            provider = cp
                            val preview = Preview.Builder().build().also { it.setSurfaceProvider(view.surfaceProvider) }
                            val analysis = ImageAnalysis.Builder()
                                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
                            analysis.setAnalyzer(executor) { proxy ->
                                val media = proxy.image
                                if (media == null || done.get()) { proxy.close(); return@setAnalyzer }
                                scanner.process(InputImage.fromMediaImage(media, proxy.imageInfo.rotationDegrees))
                                    .addOnSuccessListener { codes ->
                                        for (code in codes) {
                                            when (val r = QrScanner.evaluate(code.rawValue, deliveryId)) {
                                                is ScanOutcome.Accept -> if (done.compareAndSet(false, true)) {
                                                    cp.unbindAll()
                                                    onScanned(r.raw)
                                                }
                                                is ScanOutcome.Ignore -> if (QrScanner.shouldReportHint(hint, r.hint)) hint = r.hint
                                            }
                                        }
                                    }
                                    .addOnFailureListener { Log.w("QrScanner", "decode failed", it) }
                                    .addOnCompleteListener { proxy.close() }
                            }
                            cp.unbindAll()
                            cp.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                        } catch (e: Exception) {
                            hint = "Camera unavailable. Close this and type the code under the QR."
                        }
                    }, ContextCompat.getMainExecutor(ctx))
                    view
                }
            )
            Column(
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(hint ?: "Point the camera at the QR code on the rover's screen.",
                    color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.bodyLarge)
                Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth().testTag("qr_scanner_close")) { Text("Cancel") }
            }
        }
    }
}
