package io.github.daniel_noordzij.qrapp.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.PointF
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextGeometricTransform
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.github.daniel_noordzij.qrapp.R
import io.github.daniel_noordzij.qrapp.RecognizedText
import io.github.daniel_noordzij.qrapp.ScanState
import io.github.daniel_noordzij.qrapp.ScanViewModel
import io.github.daniel_noordzij.qrapp.ScannedCode
import io.github.daniel_noordzij.qrapp.TextLine
import io.github.daniel_noordzij.qrapp.copyToClipboard
import io.github.daniel_noordzij.qrapp.openAppSettings
import io.github.daniel_noordzij.qrapp.openLink
import io.github.daniel_noordzij.qrapp.shareText
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import android.graphics.Color as AndroidColor

@Composable
fun QrApp(viewModel: ScanViewModel) {
    val context = LocalContext.current
    val activity = LocalActivity.current

    var hasCameraPermission by remember { mutableStateOf(context.hasCameraPermission()) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasCameraPermission = granted
        viewModel.cameraPermissionDeniedPermanently = !granted && activity != null &&
            !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA)
    }
    // Picks up a permission granted from the system settings screen.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        hasCameraPermission = context.hasCameraPermission()
    }

    // The system photo picker: no storage permission needed.
    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri -> if (uri != null) viewModel.scanImage(uri) }
    val pickImage: () -> Unit = {
        try {
            imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, R.string.image_unreadable, Toast.LENGTH_SHORT).show()
        }
    }

    val state = viewModel.state
    val scanning = state == ScanState.Scanning

    // Ask for the camera the first time the scanner is shown.
    LaunchedEffect(scanning, hasCameraPermission) {
        if (scanning && !hasCameraPermission && !viewModel.cameraPermissionRequested) {
            viewModel.cameraPermissionRequested = true
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    BackHandler(enabled = !scanning) { viewModel.scanAgain() }

    val showingPermissionScreen = scanning && !hasCameraPermission
    SystemBarsEffect(lightIcons = !showingPermissionScreen || isSystemInDarkTheme())

    when (state) {
        ScanState.Scanning ->
            if (hasCameraPermission) {
                ScannerScreen(viewModel, onPickImage = pickImage)
            } else {
                PermissionScreen(
                    deniedPermanently = viewModel.cameraPermissionDeniedPermanently,
                    onRequest = {
                        if (viewModel.cameraPermissionDeniedPermanently) {
                            openAppSettings(context)
                        } else {
                            permissionLauncher.launch(Manifest.permission.CAMERA)
                        }
                    },
                    onPickImage = pickImage,
                )
            }

        ScanState.Processing -> ProcessingScreen()

        is ScanState.Recognizing -> TextScreen(
            image = state.image,
            text = null,
            onReset = viewModel::scanAgain,
        )

        is ScanState.Found -> FoundScreen(
            code = state.code,
            image = state.image,
            onReadText = viewModel::recognizeText,
            onScanAgain = viewModel::scanAgain,
        )

        is ScanState.TextFound -> TextScreen(
            image = state.image,
            text = state.text,
            onReset = viewModel::scanAgain,
        )

        is ScanState.Failed -> FailedScreen(
            message = state.message,
            image = state.image,
            onPickImage = pickImage.takeIf { state.offerImagePick },
            onScanAgain = viewModel::scanAgain,
        )
    }
}

private fun Context.hasCameraPermission(): Boolean =
    ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED

/** Light status bar icons over the camera and images; theme-coloured ones elsewhere. */
@Composable
private fun SystemBarsEffect(lightIcons: Boolean) {
    val activity = LocalActivity.current as? ComponentActivity ?: return
    LaunchedEffect(activity, lightIcons) {
        activity.enableEdgeToEdge(
            statusBarStyle = if (lightIcons) {
                SystemBarStyle.dark(AndroidColor.TRANSPARENT)
            } else {
                SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
            },
        )
    }
}

@Composable
private fun ScannerScreen(viewModel: ScanViewModel, onPickImage: () -> Unit) {
    val context = LocalContext.current
    val scannerState = rememberCameraScannerState()
    var hasFlash by remember { mutableStateOf(false) }
    var cameraUnavailable by remember { mutableStateOf(false) }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        if (cameraUnavailable) {
            Text(
                text = stringResource(R.string.no_camera),
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(32.dp),
            )
        } else {
            CameraScanner(
                state = scannerState,
                scanner = viewModel.scanner,
                torchOn = viewModel.torchOn,
                onFlashAvailable = { hasFlash = it },
                onCameraUnavailable = { cameraUnavailable = true },
                onDetected = viewModel::onCodeDetected,
                modifier = Modifier.fillMaxSize(),
            )
            ScanReticle(Modifier.align(Alignment.Center))
            Text(
                text = stringResource(R.string.scan_hint),
                color = Color.White,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .safeDrawingPadding()
                    .padding(top = 24.dp, start = 24.dp, end = 24.dp)
                    .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(50))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .safeDrawingPadding()
                .padding(horizontal = 24.dp, vertical = 24.dp),
        ) {
            OverlayButton(
                icon = R.drawable.ic_image,
                label = R.string.scan_from_image,
                active = false,
                onClick = onPickImage,
                modifier = Modifier.align(Alignment.CenterStart),
            )
            if (!cameraUnavailable) {
                // Freezes the current frame and reads the text in it (OCR).
                Button(
                    onClick = {
                        val frame = scannerState.freeze()
                        if (frame != null) {
                            viewModel.recognizeText(frame)
                        } else {
                            Toast.makeText(context, R.string.camera_not_ready, Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Color.Black,
                    ),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .heightIn(min = 56.dp),
                ) {
                    ButtonContent(R.drawable.ic_text, R.string.read_text)
                }
            }
            if (hasFlash && !cameraUnavailable) {
                val torchOn = viewModel.torchOn
                OverlayButton(
                    icon = if (torchOn) R.drawable.ic_flash_on else R.drawable.ic_flash_off,
                    label = if (torchOn) R.string.flashlight_off else R.string.flashlight_on,
                    active = torchOn,
                    onClick = { viewModel.torchOn = !torchOn },
                    modifier = Modifier.align(Alignment.CenterEnd),
                )
            }
        }
    }
}

@Composable
private fun OverlayButton(
    @DrawableRes icon: Int,
    @StringRes label: Int,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FilledIconButton(
        onClick = onClick,
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = if (active) Color.White else Color.Black.copy(alpha = 0.55f),
            contentColor = if (active) Color.Black else Color.White,
        ),
        modifier = modifier.size(56.dp),
    ) {
        Icon(painterResource(icon), contentDescription = stringResource(label))
    }
}

/** Corner brackets marking the centre of the frame, where the chosen code is taken from. */
@Composable
private fun ScanReticle(modifier: Modifier = Modifier) {
    Canvas(modifier.size(240.dp)) {
        val w = size.width
        val h = size.height
        val arm = size.minDimension * 0.18f
        val r = 20.dp.toPx()
        val path = Path().apply {
            moveTo(0f, arm); lineTo(0f, r); quadraticTo(0f, 0f, r, 0f); lineTo(arm, 0f)
            moveTo(w - arm, 0f); lineTo(w - r, 0f); quadraticTo(w, 0f, w, r); lineTo(w, arm)
            moveTo(w, h - arm); lineTo(w, h - r); quadraticTo(w, h, w - r, h); lineTo(w - arm, h)
            moveTo(arm, h); lineTo(r, h); quadraticTo(0f, h, 0f, h - r); lineTo(0f, h - arm)
        }
        drawPath(path, Color.White, style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round))
    }
}

@Composable
private fun PermissionScreen(
    deniedPermanently: Boolean,
    onRequest: () -> Unit,
    onPickImage: () -> Unit,
) {
    Surface(Modifier.fillMaxSize()) {
        Column(
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(32.dp),
        ) {
            Icon(
                painterResource(R.drawable.ic_camera),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(48.dp),
            )
            Spacer(Modifier.size(16.dp))
            Text(
                text = stringResource(R.string.camera_permission_title),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.size(8.dp))
            Text(
                text = stringResource(R.string.camera_permission_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 480.dp),
            )
            Spacer(Modifier.size(24.dp))
            Button(onClick = onRequest) {
                Text(
                    stringResource(
                        if (deniedPermanently) R.string.camera_permission_settings else R.string.camera_permission_grant,
                    ),
                )
            }
            Spacer(Modifier.size(8.dp))
            OutlinedButton(onClick = onPickImage) {
                ButtonContent(R.drawable.ic_image, R.string.scan_from_image)
            }
        }
    }
}

@Composable
private fun ProcessingScreen() {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        CircularProgressIndicator(color = Color.White)
    }
}

/**
 * The text read from a frame or image. Each line is laid over the picture as invisible,
 * selectable text, so the text can be selected right in the picture. While [text] is null,
 * the text is still being read.
 */
@Composable
private fun TextScreen(image: Bitmap, text: RecognizedText?, onReset: () -> Unit) {
    val context = LocalContext.current
    // The last text copied, shown so a misread or missed part is easy to spot: Android hides
    // the clipboard preview for sensitive text.
    var copied by remember(text) { mutableStateOf<String?>(null) }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                ),
        ) {
            // Text selection only works on level text, so turn the picture to level the text.
            val turn = remember(text) { text?.lines?.levellingTurn() ?: 0f }
            TextPicture(image, text?.lines, turn, Modifier.fillMaxSize())
            if (text == null) {
                CircularProgressIndicator(color = Color.White)
            } else {
                SensitiveCopies(onCopied = { copied = it }) {
                    SelectionContainer(Modifier.fillMaxSize()) {
                        SelectableLines(image, text.lines, turn, Modifier.fillMaxSize())
                    }
                }
            }
        }
        BottomPanel {
            Text(
                text = when {
                    text == null -> stringResource(R.string.reading_text)
                    copied != null -> stringResource(R.string.copied_text, copied.orEmpty())
                    else -> stringResource(R.string.select_text_hint)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        text?.let {
                            copyToClipboard(context, it.fullText)
                            copied = it.fullText
                        }
                    },
                    enabled = text != null,
                ) {
                    ButtonContent(R.drawable.ic_copy, R.string.copy_all)
                }
                OutlinedButton(onClick = onReset) {
                    ButtonContent(R.drawable.ic_refresh, R.string.reset)
                }
            }
        }
    }
}

/**
 * The picture, turned by [turn] degrees. Once the text is read ([lines] not null), everything
 * but the lines of text is dimmed, so it's clear what can be selected; until then, all of it is.
 */
@Composable
private fun TextPicture(image: Bitmap, lines: List<TextLine>?, turn: Float, modifier: Modifier = Modifier) {
    val bitmap = remember(image) { image.asImageBitmap() }
    Canvas(modifier) {
        val picture = PictureMapping(size, image, turn)
        with(picture) { drawPicture(bitmap) }
        if (lines == null) {
            drawRect(Color.Black.copy(alpha = 0.4f))
            return@Canvas
        }
        val outlines = Path().apply {
            for (line in lines) addOutline(line.corners.map(picture::map))
        }
        val scrim = Path().apply {
            fillType = PathFillType.EvenOdd
            addRect(Rect(Offset.Zero, size))
            addPath(outlines)
        }
        drawPath(scrim, Color.Black.copy(alpha = 0.45f))
        drawPath(
            outlines,
            Color.White.copy(alpha = 0.6f),
            style = Stroke(width = 1.dp.toPx(), join = StrokeJoin.Round),
        )
    }
}

/**
 * How far to turn the picture so its text is level: the slant most of the text has (the
 * median slant of the lines, weighted by their length), so one odd line doesn't tip the rest.
 * Small slants are left alone.
 */
private fun List<TextLine>.levellingTurn(): Float {
    class Slant(val degrees: Double, val length: Double)
    val slants = mapNotNull { line ->
        val dx = (line.corners[1].x - line.corners[0].x).toDouble()
        val dy = (line.corners[1].y - line.corners[0].y).toDouble()
        val length = hypot(dx, dy)
        if (length > 0) Slant(Math.toDegrees(atan2(dy, dx)), length) else null
    }
    if (slants.isEmpty()) return 0f
    // Measure the slants from their overall direction, so text that is upside down doesn't
    // wrap around from +180 to -180 degrees.
    val overall = Math.toDegrees(
        atan2(
            slants.sumOf { sin(Math.toRadians(it.degrees)) * it.length },
            slants.sumOf { cos(Math.toRadians(it.degrees)) * it.length },
        ),
    )
    val relative = slants
        .map { Slant(normalizeDegrees(it.degrees - overall), it.length) }
        .sortedBy { it.degrees }
    var remaining = relative.sumOf { it.length } / 2
    var median = relative.last().degrees
    for (slant in relative) {
        remaining -= slant.length
        if (remaining <= 0) {
            median = slant.degrees
            break
        }
    }
    val slant = normalizeDegrees(overall + median).toFloat()
    return if (abs(slant) < MIN_TURN_DEGREES) 0f else -slant
}

/** The same angle, between -180 and 180 degrees. */
private fun normalizeDegrees(degrees: Double): Double = (degrees % 360 + 540) % 360 - 180

/** Below this slant, the level selection boxes still cover the text well enough. */
private const val MIN_TURN_DEGREES = 2f

/**
 * Each line as invisible text over the same spot in the picture, sized to cover it, so
 * selecting it looks like selecting the text in the picture itself. Selecting across lines
 * copies them with a line break between each.
 */
@Composable
private fun SelectableLines(image: Bitmap, lines: List<TextLine>, turn: Float, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier) {
        val density = LocalDensity.current
        val measurer = rememberTextMeasurer()
        val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
        val placed = remember(image, lines, turn, area, density, measurer) {
            val picture = PictureMapping(area, image, turn)
            lines.mapNotNull { it.placeOn(picture, measurer, density) }
        }
        Layout(
            content = {
                for (line in placed) {
                    Text(
                        text = line.text,
                        color = Color.Transparent,
                        style = line.style,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            },
            modifier = Modifier.fillMaxSize(),
        ) { measurables, constraints ->
            val placeables = measurables.mapIndexed { i, measurable ->
                measurable.measure(Constraints.fixedWidth(placed[i].width))
            }
            layout(constraints.maxWidth, constraints.maxHeight) {
                placeables.forEachIndexed { i, placeable ->
                    val center = placed[i].center
                    placeable.place(
                        (center.x - placeable.width / 2f).roundToInt(),
                        (center.y - placeable.height / 2f).roundToInt(),
                    )
                }
            }
        }
    }
}

private class PlacedLine(val text: String, val style: TextStyle, val center: Offset, val width: Int)

/**
 * Empty room before and after each line, relative to its height, where pressing or dragging
 * still reaches the first or last letter. ML Kit's line boxes can stop short of the first letter.
 */
private const val END_REACH = 0.6f

/**
 * Sizes the line's text to cover the line in the picture: the font follows the height of the
 * line and the text is stretched to its width, with [END_REACH] of empty room at each end. A
 * line that is still slanted (when lines lean different ways) gets a level box through its
 * middle that spans the same width.
 */
private fun TextLine.placeOn(picture: PictureMapping, measurer: TextMeasurer, density: Density): PlacedLine? {
    val points = corners.map(picture::map)
    val height = (points[3] - points[0]).getDistance()
    if (height < 1f) return null
    val width = max(abs(points[1].x - points[0].x), height)
    val reach = height * END_REACH
    val style = with(density) {
        TextStyle(
            fontSize = (height * 0.8f).toSp(),
            lineHeight = height.toSp(),
            lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
        )
    }
    val naturalWidth = measurer.measure(text, style, maxLines = 1, softWrap = false).size.width
    if (naturalWidth <= 0) return null
    val center = Offset(points.map { it.x }.average().toFloat(), points.map { it.y }.average().toFloat())
    return PlacedLine(
        text = text,
        style = style.copy(
            textGeometricTransform = TextGeometricTransform(scaleX = width / naturalWidth),
            textIndent = with(density) { TextIndent(firstLine = reach.toSp()) },
        ),
        center = center,
        width = (width + 2 * reach).roundToInt(),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FoundScreen(
    code: ScannedCode,
    image: Bitmap?,
    onReadText: (Bitmap) -> Unit,
    onScanAgain: () -> Unit,
) {
    val context = LocalContext.current
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        FrozenFrame(image, code.outlines, Modifier.fillMaxSize())
        BottomPanel(Modifier.align(Alignment.BottomCenter)) {
            Text(
                text = stringResource(code.formatName),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            val windowHeight = LocalWindowInfo.current.containerSize.height
            val maxTextHeight = with(LocalDensity.current) { (windowHeight * 0.3f).toDp() }
            SensitiveCopies {
                SelectionContainer {
                    Text(
                        text = code.text,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = maxTextHeight)
                            .verticalScroll(rememberScrollState()),
                    )
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(onClick = { copyToClipboard(context, code.text) }) {
                    ButtonContent(R.drawable.ic_copy, R.string.copy)
                }
                FilledTonalButton(onClick = { shareText(context, code.text) }) {
                    ButtonContent(R.drawable.ic_share, R.string.share)
                }
                code.link?.let { link ->
                    FilledTonalButton(onClick = { openLink(context, link) }) {
                        ButtonContent(R.drawable.ic_open_in_new, R.string.open)
                    }
                }
                if (image != null) {
                    FilledTonalButton(onClick = { onReadText(image) }) {
                        ButtonContent(R.drawable.ic_text, R.string.read_text)
                    }
                }
                OutlinedButton(onClick = onScanAgain) {
                    ButtonContent(R.drawable.ic_refresh, R.string.scan_again)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FailedScreen(
    @StringRes message: Int,
    image: Bitmap?,
    onPickImage: (() -> Unit)?,
    onScanAgain: () -> Unit,
) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        FrozenFrame(image, emptyList(), Modifier.fillMaxSize())
        BottomPanel(Modifier.align(Alignment.BottomCenter)) {
            Text(stringResource(message), style = MaterialTheme.typography.bodyLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (onPickImage != null) {
                    Button(onClick = onPickImage) {
                        ButtonContent(R.drawable.ic_image, R.string.pick_another_image)
                    }
                }
                OutlinedButton(onClick = onScanAgain) {
                    ButtonContent(R.drawable.ic_refresh, R.string.scan_again)
                }
            }
        }
    }
}

@Composable
private fun BottomPanel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        tonalElevation = 3.dp,
        shadowElevation = 8.dp,
        modifier = modifier
            .widthIn(max = 640.dp)
            .fillMaxWidth(),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
                )
                .padding(20.dp),
            content = content,
        )
    }
}

@Composable
private fun ButtonContent(@DrawableRes icon: Int, @StringRes label: Int) {
    Icon(
        painterResource(icon),
        contentDescription = null,
        modifier = Modifier.size(ButtonDefaults.IconSize),
    )
    Spacer(Modifier.size(ButtonDefaults.IconSpacing))
    Text(stringResource(label))
}

/** The frozen camera frame (or the scanned image), with the chosen code outlined. */
@Composable
private fun FrozenFrame(image: Bitmap?, outlines: List<List<PointF>>, modifier: Modifier = Modifier) {
    if (image == null) return
    val imageBitmap = remember(image) { image.asImageBitmap() }
    val highlight = MaterialTheme.colorScheme.primary
    Box(modifier) {
        Image(
            bitmap = imageBitmap,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
        )
        val shapes = outlines.filter { it.size >= 3 }
        if (shapes.isNotEmpty()) {
            Canvas(Modifier.fillMaxSize()) {
                val picture = PictureMapping(size, image)
                val path = Path().apply {
                    for (outline in shapes) addOutline(outline.map(picture::map))
                }
                drawPath(path, highlight.copy(alpha = 0.3f))
                drawPath(
                    path,
                    highlight,
                    style = Stroke(width = 3.dp.toPx(), join = StrokeJoin.Round),
                )
            }
        }
    }
}

/**
 * Where the picture appears in an area: turned by [turn] degrees (clockwise) around its centre,
 * then scaled to fit and centred. With no turn, this is how [ContentScale.Fit] shows it.
 */
private class PictureMapping(area: Size, private val image: Bitmap, private val turn: Float = 0f) {
    private val cos: Float
    private val sin: Float
    private val scale: Float
    private val center = Offset(area.width / 2f, area.height / 2f)

    init {
        val radians = Math.toRadians(turn.toDouble())
        cos = kotlin.math.cos(radians).toFloat()
        sin = kotlin.math.sin(radians).toFloat()
        val turnedWidth = image.width * abs(cos) + image.height * abs(sin)
        val turnedHeight = image.width * abs(sin) + image.height * abs(cos)
        scale = min(area.width / turnedWidth, area.height / turnedHeight)
    }

    /** Maps a point in the image to the area. */
    fun map(point: PointF): Offset {
        val x = (point.x - image.width / 2f) * scale
        val y = (point.y - image.height / 2f) * scale
        return Offset(center.x + x * cos - y * sin, center.y + x * sin + y * cos)
    }

    fun DrawScope.drawPicture(bitmap: ImageBitmap) {
        withTransform({
            translate(center.x, center.y)
            rotate(turn, pivot = Offset.Zero)
            scale(scale, scale, pivot = Offset.Zero)
            translate(-image.width / 2f, -image.height / 2f)
        }) {
            drawImage(bitmap)
        }
    }
}

private fun Path.addOutline(points: List<Offset>) {
    if (points.size < 3) return
    points.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }
    close()
}
