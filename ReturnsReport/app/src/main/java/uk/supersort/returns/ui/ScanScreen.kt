package uk.supersort.returns.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import uk.supersort.returns.BarcodeRules
import uk.supersort.returns.Rank
import uk.supersort.returns.ReportViewModel
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

private const val FALLBACK_WAIT_MS = 2000L

@Composable
fun ScanScreen(vm: ReportViewModel) {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) { if (!granted) launcher.launch(Manifest.permission.CAMERA) }

    // Codes the camera read but the rules don't recognise (e.g. a collection label): shown to tap.
    val others = remember { mutableStateListOf<Pair<String, String>>() }

    Box(Modifier.fillMaxSize()) {
        if (granted) {
            CameraPreview(
                onResult = { value, format ->
                    vibrate(context)
                    vm.onScanned(value, format)
                },
                onOther = { value, format ->
                    if (others.none { it.first == value } && others.size < 5) others.add(value to format)
                },
            )
            Text(
                "Aim at the code at the top-left of the white label",
                color = androidx.compose.ui.graphics.Color.White,
                modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(24.dp),
            )
        } else {
            Column(Modifier.align(Alignment.Center).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Camera permission is needed to scan parcels.")
                Spacer(Modifier.height(12.dp))
                Button(onClick = { launcher.launch(Manifest.permission.CAMERA) }) { Text("Allow camera") }
            }
        }
        if (others.isNotEmpty()) {
            Card(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 84.dp).fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Other codes seen. Tap one to use it:", style = MaterialTheme.typography.labelLarge)
                    others.forEach { (value, format) ->
                        OutlinedButton(
                            onClick = { vibrate(context); vm.onScanned(value, format) },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("$format · ${if (value.length > 34) value.take(33) + "…" else value}", maxLines = 1) }
                    }
                }
            }
        }
        Row(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedButton(onClick = { vm.cancelAdding() }, colors = ButtonDefaults.outlinedButtonColors(containerColor = androidx.compose.ui.graphics.Color.White)) { Text("Cancel") }
            Button(onClick = { vm.enterManually() }) { Text("Type code instead") }
        }
    }
}

@SuppressLint("UnsafeOptInUsageError")
@Composable
private fun CameraPreview(
    onResult: (value: String, format: String) -> Unit,
    onOther: (value: String, format: String) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val executor = remember { Executors.newSingleThreadExecutor() }
    val scanner = remember {
        BarcodeScanning.getClient(
            BarcodeScannerOptions.Builder()
                .setBarcodeFormats(BarcodeRules.formats[0], *BarcodeRules.formats.drop(1).toIntArray())
                .build()
        )
    }
    val handled = remember { AtomicBoolean(false) }
    val fallbackSeen = remember { LongArray(2) } // [first seen, last seen] of a fallback code
    val latest = rememberUpdatedState(onResult)
    val latestOther = rememberUpdatedState(onOther)

    DisposableEffect(Unit) { onDispose { scanner.close(); executor.shutdown() } }

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            val previewView = PreviewView(ctx)
            val providerFuture = ProcessCameraProvider.getInstance(ctx)
            providerFuture.addListener({
                val provider = providerFuture.get()
                val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                analysis.setAnalyzer(executor) { proxy ->
                    val media = proxy.image
                    if (media == null || handled.get()) { proxy.close(); return@setAnalyzer }
                    val image = InputImage.fromMediaImage(media, proxy.imageInfo.rotationDegrees)
                    scanner.process(image)
                        .addOnSuccessListener { codes ->
                            val now = SystemClock.elapsedRealtime()
                            val found = codes.mapNotNull { b ->
                                val v = b.rawValue?.let(BarcodeRules::normalise) ?: return@mapNotNull null
                                BarcodeRules.classify(v)?.let { Triple(v, b.format, it) }
                            }
                            // Report readable codes the rules ignore (not web links) so the driver can pick one.
                            codes.forEach { b ->
                                val v = b.rawValue?.let(BarcodeRules::normalise)
                                if (v != null && v.isNotBlank() && !v.startsWith("http", true) && BarcodeRules.classify(v) == null) {
                                    latestOther.value(v, BarcodeRules.formatName(b.format))
                                }
                            }
                            val primary = found.firstOrNull { it.third == Rank.PRIMARY }
                            val fallback = found.firstOrNull { it.third == Rank.FALLBACK }
                            if (fallback != null) {
                                if (now - fallbackSeen[1] > 1000) fallbackSeen[0] = now
                                fallbackSeen[1] = now
                            }
                            // The top-left code wins; the bottom codes are used only if it hasn't
                            // been read after FALLBACK_WAIT_MS of seeing them.
                            val pick = primary ?: fallback?.takeIf { now - fallbackSeen[0] >= FALLBACK_WAIT_MS }
                            if (pick != null && handled.compareAndSet(false, true)) {
                                latest.value(pick.first, BarcodeRules.formatName(pick.second))
                            }
                        }
                        .addOnCompleteListener { proxy.close() }
                }
                provider.unbindAll()
                provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
            }, ContextCompat.getMainExecutor(ctx))
            previewView
        },
    )
}

@Suppress("DEPRECATION")
private fun vibrate(context: Context) {
    val v = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
    v.vibrate(VibrationEffect.createOneShot(80, VibrationEffect.DEFAULT_AMPLITUDE))
}
