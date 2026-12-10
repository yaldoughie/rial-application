package ir.rial.device.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.NotFoundException
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import ir.rial.device.R
import java.util.concurrent.Executors

/** Full-screen QR scanner (CameraX + ZXing core), styled like the site's dark surfaces. */
@Composable
fun ScannerScreen(onResult: (String) -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) { if (!granted) launcher.launch(Manifest.permission.CAMERA) }
    BackHandler(onBack = onClose)

    var torch by remember { mutableStateOf(false) }
    var camera by remember { mutableStateOf<androidx.camera.core.Camera?>(null) }

    Box(Modifier.fillMaxSize().background(Brand.c950)) {
        if (granted) {
            CameraPreview(onResult = onResult, onCamera = { camera = it })
            ScanOverlay()
        } else {
            Column(
                Modifier.align(Alignment.Center).padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                IconTile(R.drawable.lc_qr_code, TileTone.Dark, 56.dp, 26.dp)
                Spacer(Modifier.height(16.dp))
                Text("برای اسکن کد، اجازه دسترسی به دوربین را بدهید.", style = T.sm.copy(color = Color.White.copy(alpha = .7f)), textAlign = TextAlign.Center)
                Spacer(Modifier.height(16.dp))
                RButton("اجازه دوربین", { launcher.launch(Manifest.permission.CAMERA) }, variant = BtnVariant.Outline)
            }
        }

        // Top bar
        Row(
            Modifier.fillMaxWidth().safeDrawingPadding().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            RoundIcon(R.drawable.lc_x, onClose)
            Text("اسکن کد اتصال", style = T.base.copy(fontWeight = FontWeight.Bold, color = Color.White))
            RoundIcon(if (torch) R.drawable.lc_zap_off else R.drawable.lc_zap) {
                torch = !torch
                camera?.cameraControl?.enableTorch(torch)
            }
        }

        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().safeDrawingPadding().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                "در پنل ریال، بخش «کارت‌ها و دستگاه‌ها» روی «کد اتصال» بزنید و کد QR را داخل کادر قرار دهید.",
                style = T.sm.copy(color = Color.White.copy(alpha = .7f)), textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun RoundIcon(icon: Int, onClick: () -> Unit) = Box(
    Modifier.size(44.dp).clip(CircleShape).background(Color.White.copy(alpha = .12f)).clickable(onClick = onClick),
    contentAlignment = Alignment.Center
) { Ic(icon, 20.dp, Color.White) }

@Composable
private fun ScanOverlay() {
    val t = rememberInfiniteTransition(label = "scan")
    val line by t.animateFloat(0.08f, 0.92f, infiniteRepeatable(tween(1800, easing = EaseOutQuint), RepeatMode.Reverse), label = "line")
    Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
        val side = size.minDimension * 0.68f
        val tl = Offset((size.width - side) / 2, (size.height - side) / 2 - 24.dp.toPx())
        val r = CornerRadius(28.dp.toPx())
        drawRect(Color(0xB322252D))
        drawRoundRect(Color.Transparent, tl, Size(side, side), r, blendMode = BlendMode.Clear)
        drawRoundRect(Color.White, tl, Size(side, side), r, style = Stroke(3.dp.toPx()))
        val y = tl.y + side * line
        drawLine(Color.White.copy(alpha = .85f), Offset(tl.x + 20.dp.toPx(), y), Offset(tl.x + side - 20.dp.toPx(), y), 2.dp.toPx())
    }
}

@Composable
private fun CameraPreview(onResult: (String) -> Unit, onCamera: (androidx.camera.core.Camera) -> Unit) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val executor = remember { Executors.newSingleThreadExecutor() }
    var done by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { executor.shutdown() } }

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { c ->
            val view = PreviewView(c).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
            val providerFuture = ProcessCameraProvider.getInstance(c)
            providerFuture.addListener({
                val provider = providerFuture.get()
                val preview = Preview.Builder().build().also { it.surfaceProvider = view.surfaceProvider }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                val reader = MultiFormatReader().apply {
                    setHints(mapOf(DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE), DecodeHintType.TRY_HARDER to true))
                }
                analysis.setAnalyzer(executor) { img ->
                    val text = decode(reader, img)
                    img.close()
                    if (text != null && !done) {
                        done = true
                        ContextCompat.getMainExecutor(ctx).execute { onResult(text) }
                    }
                }
                runCatching {
                    provider.unbindAll()
                    onCamera(provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis))
                }
            }, ContextCompat.getMainExecutor(c))
            view
        }
    )
}

private fun decode(reader: MultiFormatReader, img: ImageProxy): String? {
    val plane = img.planes[0]
    val buf = plane.buffer
    val w = img.width
    val h = img.height
    val rowStride = plane.rowStride
    val data = ByteArray(w * h)
    if (rowStride == w) {
        buf.get(data, 0, w * h)
    } else {
        for (row in 0 until h) {
            buf.position(row * rowStride)
            buf.get(data, row * w, w)
        }
    }
    return try {
        reader.decodeWithState(BinaryBitmap(HybridBinarizer(PlanarYUVLuminanceSource(data, w, h, 0, 0, w, h, false)))).text
    } catch (_: NotFoundException) {
        null
    } catch (_: Exception) {
        null
    } finally {
        reader.reset()
    }
}
