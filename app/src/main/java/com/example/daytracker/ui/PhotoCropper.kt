// Day Tracker - Copyright (c) 2026 Lijo Thomas. Released under the MIT License (see LICENSE).
@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package com.example.daytracker.ui

import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

import com.example.daytracker.R
import androidx.compose.ui.res.stringResource
import android.graphics.Bitmap
import android.graphics.Matrix
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.daytracker.data.ImageStore
import com.example.daytracker.util.CropHandle
import com.example.daytracker.util.CropRect
import com.example.daytracker.util.drag
import com.example.daytracker.util.fullCrop
import com.example.daytracker.util.initialCrop
import com.example.daytracker.util.withAspect
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Full-screen editor shown after a photo is picked: rotate it, drag the frame to crop, and pick
 * a shape (free, 1:1, 4:3, 3:4, 16:9). Calls [onDone] with the finished picture.
 * With [squareOnly] (profile pictures) the frame is locked to 1:1 and the shapes are hidden.
 */
@Composable
fun PhotoCropDialog(uri: Uri, onCancel: () -> Unit, onDone: (Bitmap) -> Unit, squareOnly: Boolean = false) {
    val context = LocalContext.current
    var bitmap by remember(uri) { mutableStateOf<Bitmap?>(null) }
    var failed by remember(uri) { mutableStateOf(false) }

    LaunchedEffect(uri) {
        val loaded = withContext(Dispatchers.IO) { ImageStore.loadForEditing(context, uri) }
        if (loaded == null) failed = true else bitmap = loaded
    }
    LaunchedEffect(failed) {
        if (failed) {
            Toast.makeText(context, context.getString(R.string.crop_toast_read_failed), Toast.LENGTH_SHORT).show()
            onCancel()
        }
    }

    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF0B0B10)) {
            val loaded = bitmap
            if (loaded == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                CropContent(loaded, squareOnly, onCancel, onDone)
            }
        }
    }
}

private val ASPECTS: List<Pair<Int, Float?>> = listOf(
    R.string.crop_aspect_free to null,
    R.string.crop_aspect_1_1 to 1f,
    R.string.crop_aspect_4_3 to 4f / 3f,
    R.string.crop_aspect_3_4 to 3f / 4f,
    R.string.crop_aspect_16_9 to 16f / 9f
)

@Composable
private fun CropContent(initial: Bitmap, squareOnly: Boolean, onCancel: () -> Unit, onDone: (Bitmap) -> Unit) {
    var bmp by remember(initial) { mutableStateOf(initial) }
    var aspect by remember(initial) { mutableStateOf<Float?>(if (squareOnly) 1f else null) }
    var crop by remember(initial) {
        mutableStateOf(
            if (squareOnly) initialCrop(initial.width.toFloat(), initial.height.toFloat(), 1f)
            else fullCrop(initial.width.toFloat(), initial.height.toFloat())
        )
    }
    var viewSize by remember { mutableStateOf(IntSize.Zero) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val slopPx = with(density) { 28.dp.toPx() }
    val handlePx = with(density) { 7.dp.toPx() }
    val linePx = with(density) { 2.dp.toPx() }

    val bw = bmp.width.toFloat()
    val bh = bmp.height.toFloat()
    val imageBitmap = remember(bmp) { bmp.asImageBitmap() }
    // The picture is drawn "fit" and centred: map between image pixels and screen pixels
    val s = if (viewSize.width > 0) min(viewSize.width / bw, viewSize.height / bh) else 1f
    val ox = (viewSize.width - bw * s) / 2f
    val oy = (viewSize.height - bh * s) / 2f

    fun rotate(degrees: Float) {
        val matrix = Matrix().apply { postRotate(degrees) }
        val turned = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true)
        bmp = turned
        crop = initialCrop(turned.width.toFloat(), turned.height.toFloat(), aspect)
    }

    Column(modifier = Modifier.fillMaxSize().systemBarsPadding()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            TextButton(onClick = onCancel, enabled = !busy) { Text(stringResource(R.string.action_cancel), color = Color.White) }
            Text(stringResource(R.string.crop_title), color = Color.White)
            Button(
                onClick = {
                    busy = true
                    val frame = crop
                    scope.launch {
                        val out = withContext(Dispatchers.Default) { cropBitmap(bmp, frame) }
                        onDone(out)
                    }
                },
                enabled = !busy
            ) { Text(stringResource(R.string.action_done)) }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(16.dp)
                .onSizeChanged { viewSize = it }
        ) {
            Image(
                bitmap = imageBitmap,
                contentDescription = stringResource(R.string.cd_photo_being_edited),
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
            val cropAreaLabel = stringResource(R.string.cd_crop_area)
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .semantics { contentDescription = cropAreaLabel }
                    .pointerInput(bmp, viewSize, aspect) {
                        var handle: CropHandle? = null
                        detectDragGestures(
                            onDragStart = { pos ->
                                handle = hitTest(crop, pos, s, ox, oy, slopPx, aspect == null)
                            },
                            onDragEnd = { handle = null },
                            onDragCancel = { handle = null },
                            onDrag = { change, amount ->
                                val h = handle
                                if (h != null) {
                                    change.consume()
                                    crop = crop.drag(
                                        h, amount.x / s, amount.y / s, bw, bh, aspect,
                                        minSize = 48f
                                    )
                                }
                            }
                        )
                    }
            ) {
                val l = ox + crop.left * s
                val t = oy + crop.top * s
                val r = ox + crop.right * s
                val b = oy + crop.bottom * s
                val dim = Color.Black.copy(alpha = 0.6f)
                // Darken everything outside the frame
                drawRect(dim, Offset(0f, 0f), Size(size.width, t))
                drawRect(dim, Offset(0f, b), Size(size.width, size.height - b))
                drawRect(dim, Offset(0f, t), Size(l, b - t))
                drawRect(dim, Offset(r, t), Size(size.width - r, b - t))
                // Frame, thirds grid and handles
                drawRect(Color.White, Offset(l, t), Size(r - l, b - t), style = Stroke(linePx))
                val grid = Color.White.copy(alpha = 0.35f)
                for (i in 1..2) {
                    val x = l + (r - l) * i / 3f
                    val y = t + (b - t) * i / 3f
                    drawLine(grid, Offset(x, t), Offset(x, b), strokeWidth = linePx / 2)
                    drawLine(grid, Offset(l, y), Offset(r, y), strokeWidth = linePx / 2)
                }
                listOf(Offset(l, t), Offset(r, t), Offset(l, b), Offset(r, b)).forEach {
                    drawCircle(Color.White, handlePx, it)
                }
                if (aspect == null) {
                    val mx = (l + r) / 2
                    val my = (t + b) / 2
                    listOf(Offset(mx, t), Offset(mx, b), Offset(l, my), Offset(r, my)).forEach {
                        drawCircle(Color.White, handlePx * 0.7f, it)
                    }
                }
            }
        }

        if (!squareOnly) Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ASPECTS.forEach { (labelRes, ratio) ->
                FilterChip(
                    selected = aspect == ratio,
                    onClick = {
                        aspect = ratio
                        crop = crop.withAspect(ratio, bw, bh)
                    },
                    label = { Text(stringResource(labelRes)) }
                )
            }
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)
        ) {
            OutlinedButton(onClick = { rotate(-90f) }, enabled = !busy) { Text(stringResource(R.string.crop_rotate_left)) }
            OutlinedButton(onClick = { rotate(90f) }, enabled = !busy) { Text(stringResource(R.string.crop_rotate_right)) }
        }
    }
}

/** Which part of the frame a touch at [pos] (screen pixels) grabs, or null if it misses. */
private fun hitTest(
    crop: CropRect,
    pos: Offset,
    s: Float,
    ox: Float,
    oy: Float,
    slop: Float,
    free: Boolean
): CropHandle? {
    val l = ox + crop.left * s
    val t = oy + crop.top * s
    val r = ox + crop.right * s
    val b = oy + crop.bottom * s
    fun dist(x: Float, y: Float) = maxOf(abs(pos.x - x), abs(pos.y - y))

    val corners = listOf(
        CropHandle.TOP_LEFT to dist(l, t),
        CropHandle.TOP_RIGHT to dist(r, t),
        CropHandle.BOTTOM_LEFT to dist(l, b),
        CropHandle.BOTTOM_RIGHT to dist(r, b)
    ).filter { it.second <= slop }.minByOrNull { it.second }
    if (corners != null) return corners.first

    if (free) {
        val edges = listOf(
            CropHandle.LEFT to if (pos.y in t..b) abs(pos.x - l) else Float.MAX_VALUE,
            CropHandle.RIGHT to if (pos.y in t..b) abs(pos.x - r) else Float.MAX_VALUE,
            CropHandle.TOP to if (pos.x in l..r) abs(pos.y - t) else Float.MAX_VALUE,
            CropHandle.BOTTOM to if (pos.x in l..r) abs(pos.y - b) else Float.MAX_VALUE
        ).filter { it.second <= slop }.minByOrNull { it.second }
        if (edges != null) return edges.first
    }
    return if (pos.x in l..r && pos.y in t..b) CropHandle.MOVE else null
}

/** Cuts the frame out of the picture (returns the picture itself when nothing is cropped). */
private fun cropBitmap(source: Bitmap, frame: CropRect): Bitmap {
    val x = frame.left.roundToInt().coerceIn(0, source.width - 1)
    val y = frame.top.roundToInt().coerceIn(0, source.height - 1)
    val w = frame.width.roundToInt().coerceIn(1, source.width - x)
    val h = frame.height.roundToInt().coerceIn(1, source.height - y)
    return if (x == 0 && y == 0 && w == source.width && h == source.height) {
        source
    } else {
        Bitmap.createBitmap(source, x, y, w, h)
    }
}
