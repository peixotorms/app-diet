package io.github.peixotorms.appdiet.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.peixotorms.appdiet.AppViewModel
import io.github.peixotorms.appdiet.R
import java.util.concurrent.ExecutionException

/** The app's own camera: one tap takes the photo and adds it, without the "retry or OK" question of camera apps. */
@Composable
fun CameraPage(model: AppViewModel, pages: Pages) = Box(Modifier.fillMaxSize().background(Color.Black)) {
    val context = LocalContext.current
    fun isAllowed() = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    var allowed by remember { mutableStateOf(isAllowed()) }
    var refused by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        allowed = it
        refused = !it
    }
    LaunchedEffect(Unit) { if (!allowed) ask.launch(Manifest.permission.CAMERA) }
    // Back from Android's settings.
    LifecycleResumeEffect(Unit) {
        allowed = isAllowed()
        onPauseOrDispose {}
    }
    WhiteStatusBarIcons()
    if (allowed) Viewfinder(model, pages)
    else if (refused) Column(
        Modifier.align(Alignment.Center).padding(32.dp), verticalArrangement = Arrangement.spacedBy(20.dp), horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "Diet needs the camera to take photos of your food. You can allow it in Android's settings, or choose photos from the gallery.",
            style = MaterialTheme.typography.bodyLarge, color = Color.White, textAlign = TextAlign.Center,
        )
        SoftButton("Open Android settings", {
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
        })
    }
    IconButton(pages::back, Modifier.statusBarsPadding().padding(8.dp)) { AppIcon(R.drawable.ic_close, "Close camera", tint = Color.White) }
}

@Composable
private fun BoxScope.Viewfinder(model: AppViewModel, pages: Pages) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var ready by remember { mutableStateOf(false) }
    var taking by remember { mutableStateOf(false) }
    var light by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    // Pinch to zoom and tap to focus come with it.
    val camera = remember {
        LifecycleCameraController(context).apply {
            setEnabledUseCases(CameraController.IMAGE_CAPTURE)
            // Waits for the focus, which small print needs.
            imageCaptureMode = ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY
        }
    }
    DisposableEffect(owner) {
        // Taking a photo before this is done would crash.
        val opened = camera.initializationFuture
        opened.addListener({
            try {
                opened.get()
                ready = true
            } catch (_: ExecutionException) {
                problem = "The camera could not be opened."
            }
        }, ContextCompat.getMainExecutor(context))
        camera.bindToLifecycle(owner)
        onDispose { camera.unbind() }
    }
    fun take() {
        taking = true
        problem = null
        camera.takePicture(
            ImageCapture.OutputFileOptions.Builder(model.captureFile()).build(),
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(results: ImageCapture.OutputFileResults) {
                    model.addCapture()
                    pages.back()
                }

                override fun onError(e: ImageCaptureException) {
                    taking = false
                    problem = "The photo could not be taken. Try again."
                }
            },
        )
    }

    AndroidView(
        // Shows all of the picture, so a label at the edge is not lost.
        factory = { PreviewView(it).apply { scaleType = PreviewView.ScaleType.FIT_CENTER; controller = camera } },
        modifier = Modifier.fillMaxSize(),
    )
    if (ready && context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH)) IconButton(
        { light = !light; camera.enableTorch(light) }, Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(8.dp),
    ) { AppIcon(if (light) R.drawable.ic_flash_on else R.drawable.ic_flash_off, if (light) "Turn light off" else "Turn light on", tint = Color.White) }
    Column(
        Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp), horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        problem?.let { Text(it, style = MaterialTheme.typography.titleMedium, color = Color.White) }
        Surface(
            ::take, Modifier.size(80.dp).semantics { contentDescription = "Take photo" }, enabled = ready && !taking,
            shape = CircleShape, color = Color.Transparent, contentColor = Color.White,
        ) {
            Box(Modifier.border(4.dp, Color.White, CircleShape).padding(8.dp), contentAlignment = Alignment.Center) {
                if (taking || !ready && problem == null) CircularProgressIndicator(Modifier.size(32.dp), color = Color.White, strokeWidth = 3.dp)
                else Spacer(Modifier.fillMaxSize().background(Color.White, CircleShape))
            }
        }
    }
}

/** The page is black in light mode too. */
@Composable
private fun WhiteStatusBarIcons() {
    val window = LocalActivity.current?.window ?: return
    val bars = WindowCompat.getInsetsController(window, LocalView.current)
    DisposableEffect(bars) {
        val status = bars.isAppearanceLightStatusBars
        val navigation = bars.isAppearanceLightNavigationBars
        bars.isAppearanceLightStatusBars = false
        bars.isAppearanceLightNavigationBars = false
        onDispose {
            bars.isAppearanceLightStatusBars = status
            bars.isAppearanceLightNavigationBars = navigation
        }
    }
}
