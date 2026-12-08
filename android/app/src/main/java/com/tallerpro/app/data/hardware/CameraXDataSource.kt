package com.tallerpro.app.data.hardware

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.annotation.OptIn
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.tallerpro.app.domain.repository.PreviewTarget
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executors
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Superficie de la vista previa. La UI solo la crea; abrir, analizar y liberar la cámara pasa aquí. */
class PreviewViewTarget(val view: PreviewView) : PreviewTarget

/**
 * Cámara con CameraX + ML Kit: lee códigos QR y toma fotos.
 * Tiene su propio ciclo de vida: se abre al empezar a escanear y se libera (unbindAll) al cancelar el Flow,
 * es decir, cuando el usuario sale de la pantalla.
 */
@Singleton
class CameraXDataSource @Inject constructor(@ApplicationContext private val context: Context) {
    private var imageCapture: ImageCapture? = null

    fun hasPermission() =
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    @OptIn(ExperimentalGetImage::class)
    fun scanCodes(target: PreviewTarget): Flow<String> = callbackFlow {
        check(hasPermission()) { "Sin permiso de cámara" }
        val previewView = (target as PreviewViewTarget).view
        val provider = cameraProvider()
        val owner = CameraLifecycleOwner()
        val analysisExecutor = Executors.newSingleThreadExecutor()
        val scanner = BarcodeScanning.getClient(
            BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
        )

        val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
        val capture = ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build()
        val analysis = ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()
        analysis.setAnalyzer(analysisExecutor) { proxy ->
            val media = proxy.image
            if (media == null) { proxy.close(); return@setAnalyzer }
            val input = InputImage.fromMediaImage(media, proxy.imageInfo.rotationDegrees)
            scanner.process(input)
                .addOnSuccessListener { codes -> codes.firstNotNullOfOrNull { it.rawValue }?.let { trySend(it) } }
                .addOnCompleteListener { proxy.close() }
        }

        provider.unbindAll()
        provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis, capture)
        owner.start()
        imageCapture = capture

        awaitClose {
            // Liberar el recurso al salir de la pantalla
            imageCapture = null
            provider.unbindAll()
            owner.destroy()
            scanner.close()
            analysisExecutor.shutdown()
        }
    }.flowOn(Dispatchers.Main.immediate)

    /** Foto JPEG (máx. 1280 px, calidad 70) para la evidencia de devolución. */
    suspend fun takePhoto(): ByteArray {
        val capture = imageCapture ?: error("La cámara no está abierta")
        return suspendCancellableCoroutine { cont ->
            capture.takePicture(ContextCompat.getMainExecutor(context), object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    val bytes = runCatching { image.toCompressedJpeg() }
                    image.close()
                    bytes.fold({ cont.resume(it) }, { cont.resumeWithException(it) })
                }
                override fun onError(exception: ImageCaptureException) = cont.resumeWithException(exception)
            })
        }
    }

    private fun ImageProxy.toCompressedJpeg(): ByteArray {
        val rotated = toBitmap().let { bmp ->
            val m = Matrix().apply { postRotate(imageInfo.rotationDegrees.toFloat()) }
            Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        }
        val scale = 1280f / maxOf(rotated.width, rotated.height)
        val final = if (scale < 1f) Bitmap.createScaledBitmap(rotated, (rotated.width * scale).toInt(), (rotated.height * scale).toInt(), true) else rotated
        return ByteArrayOutputStream().use { out -> final.compress(Bitmap.CompressFormat.JPEG, 70, out); out.toByteArray() }
    }

    private suspend fun cameraProvider(): ProcessCameraProvider = suspendCancellableCoroutine { cont ->
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({ cont.resume(future.get()) }, ContextCompat.getMainExecutor(context))
    }

    /** Ciclo de vida propio de la cámara, independiente de la Activity. */
    private class CameraLifecycleOwner : LifecycleOwner {
        private val registry = LifecycleRegistry(this)
        override val lifecycle: Lifecycle get() = registry
        fun start() { registry.currentState = Lifecycle.State.RESUMED }
        fun destroy() { registry.currentState = Lifecycle.State.DESTROYED }
    }
}
