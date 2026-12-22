package com.stripcheck.app.ui.screens

import android.Manifest
import android.net.Uri
import android.util.Size
import android.view.ViewGroup
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.mlkit.vision.MlKitAnalyzer
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.text.Text as ReadText
import com.stripcheck.app.AppContainer
import com.stripcheck.app.R
import com.stripcheck.app.data.alerts.CheckResult
import com.stripcheck.app.data.match.BatchNormalizer
import com.stripcheck.app.ml.CodeParser
import com.stripcheck.app.ml.StripFields
import com.stripcheck.app.ml.StripParser
import com.stripcheck.app.nav.ResultRoute
import com.stripcheck.app.nav.product
import com.stripcheck.app.nav.query
import com.stripcheck.app.nav.route
import com.stripcheck.app.ui.components.AppButton
import com.stripcheck.app.ui.components.AppIcon
import com.stripcheck.app.ui.components.AppSheet
import com.stripcheck.app.ui.components.Backdrop
import com.stripcheck.app.ui.components.ButtonKind
import com.stripcheck.app.ui.components.GlassButton
import com.stripcheck.app.ui.components.IconDisc
import com.stripcheck.app.ui.components.Mark
import com.stripcheck.app.ui.components.PageBar
import com.stripcheck.app.ui.components.ResultCard
import com.stripcheck.app.ui.components.Scene
import com.stripcheck.app.ui.components.clay
import com.stripcheck.app.ui.components.darkGlass
import com.stripcheck.app.ui.components.pressable
import com.stripcheck.app.ui.components.rememberLast
import com.stripcheck.app.ui.components.rememberPermission
import com.stripcheck.app.ui.components.shimmer
import com.stripcheck.app.ui.components.systemBottom
import com.stripcheck.app.ui.theme.AppShapes
import com.stripcheck.app.ui.theme.LocalHaptics
import com.stripcheck.app.ui.theme.LocalReducedMotion
import com.stripcheck.app.ui.theme.Motion
import com.stripcheck.app.ui.theme.Palette
import com.stripcheck.app.ui.theme.Space
import com.stripcheck.app.ui.theme.batchStyle
import com.stripcheck.app.ui.theme.body
import com.stripcheck.app.ui.theme.footnote
import com.stripcheck.app.ui.theme.headline
import com.stripcheck.app.ui.theme.serif
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class ScanViewModel(private val app: AppContainer) : ViewModel() {
    val capture = StripCapture(app.photos, viewModelScope)

    /** One result per medicine when a bill was read. */
    var results by mutableStateOf<List<Pair<StripFields, CheckResult>>>(emptyList())
        private set

    fun checkAll(items: List<StripFields>) {
        viewModelScope.launch { results = items.map { it to app.alerts.check(it.query()) } }
    }

    fun closeResults() {
        results = emptyList()
    }
}

@Composable
fun ScanScreen(app: AppContainer, onBack: () -> Unit, onResult: (ResultRoute) -> Unit) {
    val vm = viewModel { ScanViewModel(app) }
    val capture = vm.capture
    Scanner(app, capture, onBack)
    DetailsOverlay(capture.confirm, capture::close) { items ->
        val photo = capture.confirm?.photo
        capture.close()
        if (items.size == 1) onResult(items[0].route(photo)) else vm.checkAll(items)
    }
    val results = rememberLast(vm.results.takeIf { it.isNotEmpty() }).orEmpty()
    AppSheet(vm.results.isNotEmpty(), vm::closeResults, stringResource(R.string.bill_results)) {
        for ((item, check) in results) ResultCard(check, { vm.closeResults(); onResult(item.route(null)) })
    }
}

/** What the camera sees right now. [seen] counts the pictures in a row that said the same. */
private data class Sighting(val fields: StripFields, val box: Rect, val isCode: Boolean, val seen: Int)

/** Printed text jumps about between pictures. It counts once two in a row agree. */
private const val SURE = 2

/** The live camera with everything on top of it. The chat opens the same view to photograph a strip. */
@Composable
fun Scanner(app: AppContainer, capture: StripCapture, onBack: () -> Unit) {
    var torch by remember { mutableStateOf(false) }
    val camera = rememberPermission(Manifest.permission.CAMERA, R.string.camera_title, R.string.camera_reason, R.drawable.ln_camera)
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(capture::read) }
    val pick = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    val controller = rememberCamera(camera.granted)
    val haptics = LocalHaptics.current
    var sighting by remember { mutableStateOf<Sighting?>(null) }
    val found = sighting?.takeIf { it.isCode || it.seen >= SURE }
    LaunchedEffect(torch, camera.granted) { if (camera.granted) controller.enableTorch(torch) }
    // After the user closes the details, the same code may still be in view. Leave it alone for a moment.
    var justClosed by remember { mutableStateOf("") }
    LaunchedEffect(capture.busy) {
        if (!capture.busy) {
            justClosed = sighting?.fields?.raw.orEmpty()
            sighting = null
            delay(3000)
            justClosed = ""
        }
    }
    LightStatusIcons(capture.confirm == null)

    LiveReader(app, controller, active = camera.granted && !capture.busy) { fields, box, isCode ->
        val before = sighting
        if (isCode && fields.raw.isNotEmpty() && fields.raw == justClosed) return@LiveReader
        // A code says more than print, so print next to it does not replace it.
        if (!isCode && before?.isCode == true) return@LiveReader
        val same = before != null && before.isCode == isCode && BatchNormalizer.norm(before.fields.batch) == BatchNormalizer.norm(fields.batch)
        val now = Sighting(fields, box, isCode, if (same) before.seen + 1 else 1)
        if (if (isCode) !same else now.seen == SURE) haptics.confirm()
        sighting = now
    }
    // A code opens the details by itself, once the frame has closed on it. Print waits for the button.
    LaunchedEffect(found?.takeIf { it.isCode }?.fields?.raw) {
        val code = found?.takeIf { it.isCode } ?: return@LaunchedEffect
        delay(Motion.BRACKET_SNAP_MS + 200L)
        capture.code(code.fields)
    }

    Scene(Backdrop.SCAN) {
        if (camera.granted) {
            AndroidView(
                { context ->
                    PreviewView(context).apply {
                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                        this.controller = controller
                    }
                },
                Modifier.fillMaxSize(),
            )
            Lens(found?.box)
        }
        Column(Modifier.align(Alignment.TopCenter).widthIn(max = 640.dp).fillMaxSize()) {
            PageBar("", onBack, dark = true, live = camera.granted) {
                GlassButton(
                    R.drawable.ln_torch, stringResource(if (torch) R.string.torch_off else R.string.torch_on), { torch = !torch },
                    dark = true, live = camera.granted, tint = if (torch) Palette.lamp else Color.White, enabled = camera.granted,
                )
            }
            Text(
                stringResource(R.string.scan_title), Modifier.padding(horizontal = Space.screen, vertical = 8.dp).semantics { heading() },
                Palette.paper, style = MaterialTheme.typography.serif,
            )
            Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = Space.screen, vertical = 12.dp), Alignment.Center) {
                if (!camera.granted) Column(
                    Modifier.fillMaxWidth().darkGlass().verticalScroll(rememberScrollState()).padding(22.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally,
                ) {
                    AppIcon(R.drawable.ln_camera, null, size = 34.dp, tint = Palette.paper)
                    Text(stringResource(R.string.camera_reason), color = Palette.paper, style = MaterialTheme.typography.body, textAlign = TextAlign.Center)
                    AppButton(stringResource(R.string.allow_camera), { camera.ask {} }, Modifier.fillMaxWidth())
                }
            }
            ScanPanel(found, capture, camera.granted, pick) { if (found != null) capture.code(found.fields) else controller.photo(app, capture) }
        }
        capture.reading?.let { Reading(it, Modifier.fillMaxSize().background(Palette.night.copy(alpha = 0.88f)), capture::close) }
    }
}

/** What was read, and the three ways to go on: a photo from the gallery, the camera, or typing. */
@Composable
private fun ColumnScope.ScanPanel(found: Sighting?, capture: StripCapture, live: Boolean, onGallery: () -> Unit, onMain: () -> Unit) {
    val small = MaterialTheme.typography.footnote.copy(fontWeight = FontWeight.SemiBold)
    val side = @Composable { icon: Int, text: Int, onClick: () -> Unit ->
        Column(
            Modifier.weight(1f).heightIn(min = Space.touch).pressable(onClick = onClick), Arrangement.spacedBy(5.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
        ) {
            AppIcon(icon, null, size = 24.dp, tint = Palette.paper)
            Text(stringResource(text), color = Palette.paper, style = small, textAlign = TextAlign.Center)
        }
    }
    Column(
        Modifier.padding(horizontal = Space.screen).padding(bottom = systemBottom() + 16.dp).fillMaxWidth().darkGlass(live = live).padding(18.dp),
        Arrangement.spacedBy(16.dp),
    ) {
        val status = when {
            capture.failed -> R.string.photo_failed
            found != null -> R.string.batch_read
            live -> R.string.scan_looking
            else -> R.string.scan_without_camera
        }
        Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            if (found != null) IconDisc(R.drawable.ln_check, Palette.turmeric, size = 42.dp, tint = Palette.ink)
            else Mark(size = 42.dp, busy = live && !capture.busy, lens = Palette.paper)
            Column(Modifier.weight(1f)) {
                if (found != null) Text(found.fields.batch.ifBlank { found.fields.product }, color = Palette.paper, style = batchStyle(19), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(stringResource(status), color = Palette.nightText, style = MaterialTheme.typography.footnote)
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            side(R.drawable.ln_gallery, R.string.gallery, onGallery)
            val enabled = found != null || (live && !capture.busy)
            Box(Modifier.size(78.dp).pressable(enabled, onClick = onMain).graphicsLayer { alpha = if (enabled) 1f else 0.45f }.clay(), Alignment.Center) {
                AppIcon(
                    if (found != null) R.drawable.ln_arrow else R.drawable.ln_camera, stringResource(if (found != null) R.string.use_reading else R.string.take_photo),
                    size = 28.dp, tint = Palette.ink,
                )
            }
            side(R.drawable.ln_keyboard, R.string.type_instead, capture::type)
        }
        Text(stringResource(R.string.scan_reads), Modifier.fillMaxWidth(), Palette.nightText, style = MaterialTheme.typography.footnote, textAlign = TextAlign.Center)
    }
}

/** White clock and icons over the camera, dark ones again when the page closes. */
@Composable
private fun LightStatusIcons(on: Boolean) {
    val view = LocalView.current
    val window = LocalActivity.current?.window ?: return
    DisposableEffect(window, on) {
        val bars = WindowCompat.getInsetsController(window, view)
        bars.isAppearanceLightStatusBars = !on
        bars.isAppearanceLightNavigationBars = !on
        onDispose {
            bars.isAppearanceLightStatusBars = true
            bars.isAppearanceLightNavigationBars = true
        }
    }
}

/** The photo with a light sweeping over it, until its details are ready. */
@Composable
private fun Reading(photo: Uri, modifier: Modifier, onCancel: () -> Unit) {
    Column(modifier, Arrangement.spacedBy(16.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        AsyncImage(photo, null, Modifier.size(260.dp).clip(AppShapes.card).shimmer(), contentScale = ContentScale.Crop)
        Mark(size = 56.dp, busy = true, lens = Palette.paper)
        Text(stringResource(R.string.reading_strip), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Palette.paper, style = MaterialTheme.typography.headline)
        AppButton(stringResource(R.string.cancel), onCancel, Modifier.widthIn(min = 160.dp), ButtonKind.GLASS)
    }
}

@Composable
private fun rememberCamera(granted: Boolean): LifecycleCameraController {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val controller = remember {
        LifecycleCameraController(context).apply {
            cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
            setEnabledUseCases(CameraController.IMAGE_CAPTURE or CameraController.IMAGE_ANALYSIS)
            imageCaptureMode = ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY
            imageAnalysisBackpressureStrategy = ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST
            imageAnalysisResolutionSelector = ResolutionSelector.Builder()
                .setResolutionStrategy(ResolutionStrategy(Size(1280, 720), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)).build()
        }
    }
    DisposableEffect(granted, owner) {
        if (granted) controller.bindToLifecycle(owner)
        onDispose { controller.unbind() }
    }
    return controller
}

private fun LifecycleCameraController.photo(app: AppContainer, capture: StripCapture) {
    val file: File = app.photos.newPhotoFile()
    takePicture(
        ImageCapture.OutputFileOptions.Builder(file).build(), app.mainExecutor,
        object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(result: ImageCapture.OutputFileResults) = capture.read(file.toUri())
            override fun onError(e: ImageCaptureException) = capture.photoFailed()
        },
    )
}

/** Reads codes and print from the live preview. Boxes come back in the preview's own pixels. */
@Composable
private fun LiveReader(app: AppContainer, camera: LifecycleCameraController, active: Boolean, onFound: (StripFields, Rect, Boolean) -> Unit) {
    val context = LocalContext.current
    val report by rememberUpdatedState(onFound)
    DisposableEffect(camera, active) {
        if (active) {
            val codes = app.photos.codes.scanner
            val print = app.photos.print.latin
            val main = ContextCompat.getMainExecutor(context)
            val analyzer = MlKitAnalyzer(listOf(codes, print), ImageAnalysis.COORDINATE_SYSTEM_VIEW_REFERENCED, main) { result ->
                val code = result.getValue(codes)?.let(::firstCode)
                if (code != null) report(code.first, code.second, true)
                else result.getValue(print)?.let(::batchLine)?.let { report(it.first, it.second, false) }
            }
            camera.setImageAnalysisAnalyzer(main, analyzer)
        }
        onDispose { camera.clearImageAnalysisAnalyzer() }
    }
}

private fun firstCode(codes: List<Barcode>): Pair<StripFields, Rect>? {
    val code = codes.firstOrNull { it.rawValue != null && it.boundingBox != null } ?: return null
    return CodeParser.parse(code.rawValue!!) to code.boundingBox!!.toCompose()
}

/** The printed line that holds the batch number, if the camera can read one. */
private fun batchLine(text: ReadText): Pair<StripFields, Rect>? {
    val fields = StripParser.parse(text.text)
    val batch = BatchNormalizer.norm(fields.batch).ifEmpty { return null }
    val line = text.textBlocks.flatMap { it.lines }.firstOrNull { batch in BatchNormalizer.norm(it.text) }
    return line?.boundingBox?.let { fields to it.toCompose() }
}

private fun android.graphics.Rect.toCompose() = Rect(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat())

/** The glass to hold the batch number in. It breathes while searching and closes on what was read. */
@Composable
private fun Lens(target: Rect?) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val density = LocalDensity.current
    val width = constraints.maxWidth.toFloat()
    val height = constraints.maxHeight.toFloat()
    val idle = with(density) {
        val half = Offset(minOf(width * 0.41f, 200.dp.toPx()), 52.dp.toPx())
        val center = Offset(width / 2, height * 0.44f)
        Rect(center - half, center + half)
    }
    val gap = with(density) { 12.dp.toPx() }
    val frame = remember { Animatable(idle, Rect.VectorConverter) }
    val reduced = LocalReducedMotion.current
    LaunchedEffect(target, idle) { frame.animateTo(target?.inflate(gap) ?: idle, tween(Motion.BRACKET_SNAP_MS, easing = Motion.ios)) }
    val loop = rememberInfiniteTransition(label = "lens")
    val pulse by loop.animateFloat(
        1f, Motion.BRACKET_SCALE, infiniteRepeatable(tween(Motion.BRACKET_PULSE_MS / 2, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "lens",
    )
    val edge by animateColorAsState(if (target == null) Color.White else Palette.clay, label = "edge")
    Canvas(Modifier.fillMaxSize()) {
        val scale = if (target == null && !reduced) pulse else 1f
        val center = frame.value.center
        val half = Offset(frame.value.width, frame.value.height) * (scale / 2)
        val box = Rect(center - half, center + half)
        val round = CornerRadius(minOf(box.height / 2, 40.dp.toPx()))
        val hole = Path().apply {
            fillType = PathFillType.EvenOdd
            addRect(Rect(Offset.Zero, size))
            addRoundRect(RoundRect(box, round))
        }
        drawPath(hole, Palette.night.copy(alpha = 0.55f))
        drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.18f), Color.Transparent), box.top, box.bottom), box.topLeft, box.size, round)
        drawRoundRect(edge, box.topLeft, box.size, round, Stroke(3.5.dp.toPx()))
    }
}
