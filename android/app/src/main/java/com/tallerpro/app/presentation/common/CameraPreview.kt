package com.tallerpro.app.presentation.common

import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.tallerpro.app.data.hardware.PreviewViewTarget
import com.tallerpro.app.domain.repository.PreviewTarget

/**
 * Solo dibuja la superficie de la vista previa y la entrega al ViewModel.
 * La UI no abre ni controla la cámara: eso lo hace el caso de uso → repositorio → CameraXDataSource.
 */
@Composable
fun CameraPreview(modifier: Modifier = Modifier, onTargetReady: (PreviewTarget) -> Unit) {
    val context = LocalContext.current
    val view = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
    AndroidView(factory = { view.also { onTargetReady(PreviewViewTarget(it)) } }, modifier = modifier)
}
