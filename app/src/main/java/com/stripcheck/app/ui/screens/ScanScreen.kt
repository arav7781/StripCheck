package com.stripcheck.app.ui.screens

import android.Manifest
import android.net.Uri
import android.util.Size
import android.view.ViewGroup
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
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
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
import com.stripcheck.app.nav.query
import com.stripcheck.app.nav.route
import com.stripcheck.app.ui.components.AppButton
import com.stripcheck.app.ui.components.AppSheet
import com.stripcheck.app.ui.components.ButtonKind
import com.stripcheck.app.ui.components.EmptyState
import com.stripcheck.app.ui.components.IconButton
import com.stripcheck.app.ui.components.LocalBottomSpace
import com.stripcheck.app.ui.components.PillButton
import com.stripcheck.app.ui.components.ResultCard
import com.stripcheck.app.ui.components.SegmentedControl
import com.stripcheck.app.ui.components.pressable
import com.stripcheck.app.ui.components.rememberLast
import com.stripcheck.app.ui.components.rememberPermission
import com.stripcheck.app.ui.components.shimmer
import com.stripcheck.app.ui.theme.AppShapes
import com.stripcheck.app.ui.theme.LocalHaptics
import com.stripcheck.app.ui.theme.LocalReducedMotion
import com.stripcheck.app.ui.theme.Motion
import com.stripcheck.app.ui.theme.Space
import com.stripcheck.app.ui.theme.headline
import com.stripcheck.app.ui.theme.subhead
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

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
fun ScanScreen(app: AppContainer, onResult: (ResultRoute) -> Unit) {
    val vm = viewModel { ScanViewModel(app) }
    val capture = vm.capture
    Scanner(app, capture)
    ConfirmSheet(capture.confirm, capture::close) { items ->
        val photo = capture.confirm?.photo
        capture.close()
        if (items.size == 1) onResult(items[0].route(photo)) else vm.checkAll(items)
    }
    val results = rememberLast(vm.results.takeIf { it.isNotEmpty() }).orEmpty()
    AppSheet(vm.results.isNotEmpty(), vm::closeResults, stringResource(R.string.bill_results)) {
        for ((item, check) in results) ResultCard(check, { vm.closeResults(); onResult(item.route(null)) })
    }
}

private enum class ScanMode { CODE, TEXT }

/** The live camera with everything on top of it. The chat opens the same view to photograph a strip. */
@Composable
fun Scanner(app: AppContainer, capture: StripCapture, onBack: (() -> Unit)? = null) {
    var mode by rememberSaveable { mutableStateOf(ScanMode.CODE) }
    var torch by remember { mutableStateOf(false) }
    val camera = rememberPermission(Manifest.permission.CAMERA, R.string.camera_title, R.string.camera_reason, R.drawable.ic_photo_camera)
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(capture::read) }
    val pick = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    val controller = rememberCamera(camera.granted)
    val haptics = LocalHaptics.current
    var found by remember { mutableStateOf<Pair<StripFields, Rect>?>(null) }
    LaunchedEffect(torch, camera.granted) { if (camera.granted) controller.enableTorch(torch) }
    // After the user closes the details, the same code may still be in view. Leave it alone for a moment.
    var justClosed by remember { mutableStateOf("") }
    LaunchedEffect(mode, capture.busy) {
        if (!capture.busy) {
            justClosed = found?.first?.raw.orEmpty()
            found = null
            delay(3000)
            justClosed = ""
        }
    }

    LiveReader(app, controller, mode, active = camera.granted && !capture.busy) { fields, box ->
        if (fields.raw.isNotEmpty() && fields.raw == justClosed) return@LiveReader
        val before = found?.first?.batch
        if (found == null || before != fields.batch) haptics.confirm()
        found = fields to box
    }
    // A code opens the details by itself, once the brackets have closed on it. Printed text still needs the photo.
    LaunchedEffect(found?.first?.raw, mode) {
        val fields = found?.first ?: return@LaunchedEffect
        if (mode != ScanMode.CODE) return@LaunchedEffect
        delay(Motion.BRACKET_SNAP_MS + 200L)
        capture.code(fields)
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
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
            Brackets(found?.second)
        }
        Column(
            Modifier.fillMaxSize().statusBarsPadding().padding(bottom = LocalBottomSpace.current).padding(horizontal = Space.screen, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                if (onBack != null) IconButton(R.drawable.ic_arrow_back, stringResource(R.string.back), onBack, tint = Color.White)
                SegmentedControl(
                    listOf(ScanMode.CODE to stringResource(R.string.mode_barcode), ScanMode.TEXT to stringResource(R.string.mode_text)),
                    mode, { mode = it }, Modifier.weight(1f),
                )
                IconButton(
                    if (torch) R.drawable.ic_flashlight_on_fill else R.drawable.ic_flashlight_off,
                    stringResource(if (torch) R.string.torch_off else R.string.torch_on), { torch = !torch }, tint = Color.White, enabled = camera.granted,
                )
            }
            Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
                if (!camera.granted) Column(Modifier.clip(AppShapes.card).background(MaterialTheme.colorScheme.surface).verticalScroll(rememberScrollState())) {
                    EmptyState(R.drawable.ic_photo_camera, stringResource(R.string.camera_title), stringResource(R.string.camera_reason)) {
                        AppButton(stringResource(R.string.allow_camera), { camera.ask {} })
                    }
                }
            }
            val hint = stringResource(
                when {
                    capture.failed -> R.string.photo_failed
                    mode == ScanMode.CODE -> R.string.scan_hint_code
                    found != null -> R.string.scan_hint_text_found
                    else -> R.string.scan_hint_text
                },
            )
            Text(
                hint,
                Modifier.semantics { liveRegion = LiveRegionMode.Polite }.clip(AppShapes.field).background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 14.dp, vertical = 8.dp),
                Color.White, style = MaterialTheme.typography.subhead, textAlign = TextAlign.Center,
            )
            Row(Modifier.fillMaxWidth().widthIn(max = 480.dp).padding(vertical = 12.dp), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
                IconButton(R.drawable.ic_image, stringResource(R.string.from_gallery), pick, tint = Color.White)
                Shutter(camera.granted && !capture.busy) { controller.photo(app, capture) }
                Box(Modifier.size(Space.touch))
            }
            PillButton(stringResource(R.string.type_instead), capture::type, kind = ButtonKind.FILLED, icon = R.drawable.ic_keyboard)
        }
        capture.reading?.let { Reading(it, Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.7f)), capture::close) }
    }
}

@Composable
private fun Shutter(enabled: Boolean, onClick: () -> Unit) {
    val label = stringResource(R.string.take_photo)
    val alpha = if (enabled) 1f else 0.4f
    Box(
        Modifier.size(76.dp).pressable(enabled, onClick = onClick).semantics { contentDescription = label }
            .border(4.dp, Color.White.copy(alpha = alpha), CircleShape).padding(8.dp).background(Color.White.copy(alpha = alpha), CircleShape),
    )
}

/** The photo with a light sweeping over it, until its details are ready. */
@Composable
private fun Reading(photo: Uri, modifier: Modifier, onCancel: () -> Unit) {
    Column(modifier, Arrangement.spacedBy(16.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        AsyncImage(photo, null, Modifier.size(260.dp).clip(AppShapes.card).shimmer(), contentScale = ContentScale.Crop)
        Text(stringResource(R.string.reading_strip), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Color.White, style = MaterialTheme.typography.headline)
        PillButton(stringResource(R.string.cancel), onCancel)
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

/** Reads codes or print from the live preview. Boxes come back in the preview's own pixels. */
@Composable
private fun LiveReader(app: AppContainer, camera: LifecycleCameraController, mode: ScanMode, active: Boolean, onFound: (StripFields, Rect) -> Unit) {
    val context = LocalContext.current
    val report by rememberUpdatedState(onFound)
    DisposableEffect(camera, mode, active) {
        if (active) {
            val codes = app.photos.codes.scanner
            val print = app.photos.print.latin
            val main = ContextCompat.getMainExecutor(context)
            val analyzer = MlKitAnalyzer(listOf(if (mode == ScanMode.CODE) codes else print), ImageAnalysis.COORDINATE_SYSTEM_VIEW_REFERENCED, main) { result ->
                if (mode == ScanMode.CODE) result.getValue(codes)?.let(::firstCode)?.let { report(it.first, it.second) }
                else result.getValue(print)?.let(::batchLine)?.let { report(it.first, it.second) }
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

/** Four corners that breathe while searching and close on the code when it is found. */
@Composable
private fun Brackets(target: Rect?) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val density = LocalDensity.current
    val width = constraints.maxWidth.toFloat()
    val height = constraints.maxHeight.toFloat()
    val side = minOf(width * 0.72f, height * 0.4f)
    val idle = Rect(Offset(width / 2, height * 0.42f), side / 2)
    val gap = with(density) { 10.dp.toPx() }
    val frame = remember { Animatable(idle, Rect.VectorConverter) }
    val reduced = LocalReducedMotion.current
    LaunchedEffect(target, idle) { frame.animateTo(target?.inflate(gap) ?: idle, tween(Motion.BRACKET_SNAP_MS, easing = Motion.ios)) }
    val loop = rememberInfiniteTransition(label = "brackets")
    val pulse by loop.animateFloat(
        1f, Motion.BRACKET_SCALE, infiniteRepeatable(tween(Motion.BRACKET_PULSE_MS / 2, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "brackets",
    )
    val color = if (target == null) Color.White else MaterialTheme.colorScheme.primary
    Canvas(Modifier.fillMaxSize()) {
        val scale = if (target == null && !reduced) pulse else 1f
        val center = frame.value.center
        val half = Offset(frame.value.width, frame.value.height) * (scale / 2)
        val r = Rect(center - half, center + half)
        val arm = minOf(28.dp.toPx(), r.width / 3, r.height / 3)
        val path = Path().apply {
            moveTo(r.left, r.top + arm); lineTo(r.left, r.top); lineTo(r.left + arm, r.top)
            moveTo(r.right - arm, r.top); lineTo(r.right, r.top); lineTo(r.right, r.top + arm)
            moveTo(r.right, r.bottom - arm); lineTo(r.right, r.bottom); lineTo(r.right - arm, r.bottom)
            moveTo(r.left + arm, r.bottom); lineTo(r.left, r.bottom); lineTo(r.left, r.bottom - arm)
        }
        drawPath(path, color, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
