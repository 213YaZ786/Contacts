package com.yaz.contacts.feature.scan

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.compose.CameraXViewfinder
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceRequest
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.yaz.contacts.core.contacts.Details
import com.yaz.contacts.core.ocr.CardText
import com.yaz.contacts.core.ocr.OcrModels
import com.yaz.contacts.core.security.SafeImages
import com.yaz.contacts.feature.common.ActionTile
import com.yaz.contacts.feature.common.EvenRows
import com.yaz.contacts.ui.component.BoldButton
import com.yaz.contacts.ui.component.EmptyZone
import com.yaz.contacts.ui.component.FloatingFrame
import com.yaz.contacts.ui.component.FloatingTop
import com.yaz.contacts.ui.component.LoadingMark
import com.yaz.contacts.ui.component.rememberHaptics
import com.yaz.contacts.ui.component.PageGutter
import com.yaz.contacts.ui.icon.AppIcons
import kotlinx.coroutines.launch

/**
 * A paper business card read into a new contact: photographed (or picked
 * from the photos), read on the phone, sorted into fields; the editor then
 * opens with them for the user to check and save. The picture is dropped.
 */
@Composable
fun CardScanScreen(
    onBack: () -> Unit, onDetails: (Details) -> Unit,
    // How the reading data is fetched; a test gives one that asks no server.
    fetch: suspend (android.content.Context, (Float) -> Unit) -> Boolean = OcrModels::fetch
) {
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    var ready by remember { mutableStateOf(OcrModels.ready(context)) }
    var fetching by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var failed by remember { mutableStateOf(false) }
    var reading by remember { mutableStateOf(false) }
    var allowed by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }

    fun readBitmap(bitmap: Bitmap) {
        reading = true
        scope.launch {
            val text = OcrModels.read(context, bitmap)
            reading = false
            val details = text?.let { CardText.parse(it, OcrModels.region(context)) }
            if (details == null || details.name.isEmpty && details.phones.isEmpty() && details.emails.isEmpty()) {
                haptics.reject()
                failed = true
            } else {
                haptics.done()
                onDetails(details)
            }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch { SafeImages.decode(context, uri, 2400)?.let(::readBitmap) ?: haptics.reject() }
    }
    var capture by remember { mutableStateOf<ImageCapture?>(null) }

    // The title bare and pinned, no back arrow: the system back leaves (Frontr's point 55).
    // https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/feature/search/SearchScreen.kt#SearchScreen
    FloatingFrame(
        bottom = 24.dp,
        softEdge = true,
        top = { FloatingTop(title = "Business card") }
    ) { padding ->
        when {
            !ready -> Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp)
            ) {
                EmptyZone(
                    title = "Read business cards",
                    message = "${(OcrModels.sizeToFetch(context) + 500_000) / 1_000_000} MB to download once",
                    icon = AppIcons.Download
                )
                // The bar takes the button's place, which keeps its room: the card above does not move.
                Box(contentAlignment = Alignment.Center) {
                    BoldButton(filled = true, enabled = !fetching, modifier = if (fetching) Modifier.alpha(0f).clearAndSetSemantics {} else Modifier, onClick = {
                        fetching = true
                        scope.launch {
                            val ok = fetch(context) { progress = it }
                            fetching = false
                            ready = ok && OcrModels.ready(context)
                            if (ready) haptics.done() else haptics.reject()
                        }
                    }) { Text("Get it") }
                    if (fetching) LinearProgressIndicator(progress = { progress }, modifier = Modifier.widthIn(max = 360.dp).fillMaxWidth())
                }
            }
            reading -> Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                modifier = Modifier.fillMaxSize()
            ) {
                LoadingMark(size = 96.dp)
                Text("Reading the card…", style = MaterialTheme.typography.titleMedium)
            }
            // Refused: the same zone as Scan says it, a photo of the card still there to pick.
            !allowed -> Column(Modifier.fillMaxSize().padding(padding).navigationBarsPadding().padding(horizontal = PageGutter, vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                LaunchedEffect(Unit) { ask.launch(Manifest.permission.CAMERA) }
                EmptyZone(title = "Camera not allowed", message = "", icon = AppIcons.ContactPage, actionLabel = "Allow the camera", onAction = { ask.launch(Manifest.permission.CAMERA) }, modifier = Modifier.weight(1f).fillMaxWidth())
                EvenRows(minSlot = 120.dp, modifier = Modifier.widthIn(max = 520.dp)) {
                    ActionTile(AppIcons.Photo, "From photos") { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                }
            }
            else -> Box(Modifier.fillMaxSize()) {
                // White is for the camera's picture alone: until there is one, the frame and the hint are the scheme's
                // own colours over the app's ground.
                // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/ColorScheme.kt#ColorScheme
                // not ported: copy, toString (platform: Compose ships ColorScheme)
                var picture by remember { mutableStateOf(false) }
                CardCamera(onReady = { capture = it }, onPicture = { picture = true })
                // The card's shape to frame it in.
                val frame = if (picture) Color.White.copy(alpha = 0.9f) else MaterialTheme.colorScheme.outline
                Canvas(Modifier.align(Alignment.Center).padding(24.dp).widthIn(max = 520.dp).fillMaxWidth().aspectRatio(85.6f / 54f)) {
                    drawRoundRect(frame, Offset.Zero, Size(size.width, size.height), CornerRadius(18.dp.toPx()), style = Stroke(3.dp.toPx()))
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = PageGutter, vertical = 16.dp).widthIn(max = 520.dp).fillMaxWidth()
                ) {
                    // The hint does nothing, so it is plain text on the picture, no pane; a soft shadow
                    // to read on any picture (https://developer.android.com/develop/ui/compose/text/style-text#add-shadow).
                    Text(
                        if (failed) "Nothing could be read" else "Fit the card in the frame",
                        style = MaterialTheme.typography.bodyLarge.copy(shadow = if (picture) Shadow(Color.Black.copy(alpha = 0.7f), Offset(0f, 2f), 8f) else null),
                        color = if (picture) Color.White else MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp)
                    )
                    EvenRows(minSlot = 120.dp) {
                        ActionTile(AppIcons.PhotoCamera, "Take it", accent = true) {
                            val shot = capture ?: return@ActionTile
                            haptics.firm()
                            shot.takePicture(ContextCompat.getMainExecutor(context), object : ImageCapture.OnImageCapturedCallback() {
                                override fun onCaptureSuccess(image: ImageProxy) {
                                    val bitmap = runCatching { upright(image) }.getOrNull()
                                    image.close()
                                    if (bitmap != null) readBitmap(bitmap) else haptics.reject()
                                }
                                override fun onError(exception: ImageCaptureException) = haptics.reject()
                            })
                        }
                        ActionTile(AppIcons.Photo, "From photos") { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                    }
                }
            }
        }
    }
}

/** The camera's picture, turned the way the phone was held. */
private fun upright(image: ImageProxy): Bitmap {
    val bitmap = image.toBitmap()
    val degrees = image.imageInfo.rotationDegrees
    if (degrees == 0) return bitmap
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, Matrix().apply { postRotate(degrees.toFloat()) }, true)
}

@Composable
private fun CardCamera(onReady: (ImageCapture) -> Unit, onPicture: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var request by remember { mutableStateOf<SurfaceRequest?>(null) }
    DisposableEffect(owner) {
        var provider: ProcessCameraProvider? = null
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            val p = runCatching { future.get() }.getOrNull() ?: return@addListener
            provider = p
            val preview = Preview.Builder().build().apply { setSurfaceProvider { request = it; onPicture() } }
            val capture = ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY).build()
            runCatching {
                p.unbindAll()
                p.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, capture)
                onReady(capture)
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose { provider?.unbindAll() }
    }
    request?.let { CameraXViewfinder(surfaceRequest = it, modifier = Modifier.fillMaxSize()) }
}

