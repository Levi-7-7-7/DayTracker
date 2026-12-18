package com.example.daytracker.ui

import com.example.daytracker.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/**
 * Shows a photo on a black full screen. Pinch or double-tap to zoom and drag to move around;
 * a single tap or back closes it.
 */
@Composable
fun PhotoViewerDialog(bitmap: ImageBitmap, onClose: () -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    // Zooms keeping the point under the fingers in place, without dragging the photo off screen
    fun transform(focus: Offset, pan: Offset, zoom: Float, size: IntSize) {
        val newScale = (scale * zoom).coerceIn(1f, 5f)
        val fromCentre = focus - Offset(size.width / 2f, size.height / 2f)
        val moved = fromCentre - (fromCentre - offset) * (newScale / scale) + pan
        val fit = minOf(size.width / bitmap.width.toFloat(), size.height / bitmap.height.toFloat())
        val maxX = ((bitmap.width * fit * newScale - size.width) / 2f).coerceAtLeast(0f)
        val maxY = ((bitmap.height * fit * newScale - size.height) / 2f).coerceAtLeast(0f)
        scale = newScale
        offset = Offset(moved.x.coerceIn(-maxX, maxX), moved.y.coerceIn(-maxY, maxY))
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .pointerInput(bitmap) {
                    detectTapGestures(
                        onTap = { onClose() },
                        onDoubleTap = { tap ->
                            if (scale > 1f) {
                                scale = 1f
                                offset = Offset.Zero
                            } else {
                                transform(tap, Offset.Zero, 2.5f, size)
                            }
                        }
                    )
                }
                .pointerInput(bitmap) {
                    detectTransformGestures { centroid, pan, zoom, _ ->
                        transform(centroid, pan, zoom, size)
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Image(
                bitmap = bitmap,
                contentDescription = stringResource(R.string.cd_full_screen_photo),
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    }
            )
        }
    }
}

/** Full-screen view of a stored event photo, loaded at its full saved size. */
@Composable
fun EventPhotoViewer(name: String, onClose: () -> Unit) {
    val full = rememberEventBitmap(name, 1024)
    if (full != null) PhotoViewerDialog(full, onClose)
}
