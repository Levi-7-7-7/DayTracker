// Day Tracker - Copyright (c) 2026 Lijo Thomas. Released under the MIT License (see LICENSE).
package com.example.daytracker.util

/** A crop frame in image pixels. Pure maths (no Android), so it is easy to test. */
data class CropRect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
    val centerX: Float get() = (left + right) / 2
    val centerY: Float get() = (top + bottom) / 2
}

/** Which part of the frame the finger is dragging. */
enum class CropHandle { MOVE, TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT, LEFT, RIGHT, TOP, BOTTOM }

fun fullCrop(bw: Float, bh: Float) = CropRect(0f, 0f, bw, bh)

/**
 * The biggest frame with the given [aspect] (width / height) centred on ([cx], [cy]), no larger
 * than [maxW] x [maxH], and kept inside the [bw] x [bh] image.
 */
fun fitAspect(aspect: Float, bw: Float, bh: Float, maxW: Float, maxH: Float, cx: Float, cy: Float): CropRect {
    val w = minOf(maxW, maxH * aspect, bw, bh * aspect)
    val h = w / aspect
    val left = (cx - w / 2).coerceIn(0f, bw - w)
    val top = (cy - h / 2).coerceIn(0f, bh - h)
    return CropRect(left, top, left + w, top + h)
}

/** The starting frame: the whole image, or the biggest centred frame with the chosen shape. */
fun initialCrop(bw: Float, bh: Float, aspect: Float?): CropRect =
    if (aspect == null) fullCrop(bw, bh) else fitAspect(aspect, bw, bh, bw, bh, bw / 2, bh / 2)

/** Changes the frame's shape when another aspect ratio is chosen, around its current centre. */
fun CropRect.withAspect(aspect: Float?, bw: Float, bh: Float): CropRect =
    if (aspect == null) this else fitAspect(aspect, bw, bh, width, height, centerX, centerY)

/**
 * Applies a drag of ([dx], [dy]) image pixels to [handle]. The frame stays inside the
 * [bw] x [bh] image and never gets smaller than [minSize]. With a fixed [aspect] only moving
 * and the four corners work (edges are ignored).
 */
fun CropRect.drag(
    handle: CropHandle,
    dx: Float,
    dy: Float,
    bw: Float,
    bh: Float,
    aspect: Float?,
    minSize: Float
): CropRect {
    val min = minOf(minSize, bw, bh)
    if (handle == CropHandle.MOVE) {
        val l = (left + dx).coerceIn(0f, bw - width)
        val t = (top + dy).coerceIn(0f, bh - height)
        return CropRect(l, t, l + width, t + height)
    }
    if (aspect == null) {
        var l = left; var t = top; var r = right; var b = bottom
        val moveLeft = handle == CropHandle.LEFT || handle == CropHandle.TOP_LEFT || handle == CropHandle.BOTTOM_LEFT
        val moveRight = handle == CropHandle.RIGHT || handle == CropHandle.TOP_RIGHT || handle == CropHandle.BOTTOM_RIGHT
        val moveTop = handle == CropHandle.TOP || handle == CropHandle.TOP_LEFT || handle == CropHandle.TOP_RIGHT
        val moveBottom = handle == CropHandle.BOTTOM || handle == CropHandle.BOTTOM_LEFT || handle == CropHandle.BOTTOM_RIGHT
        if (moveLeft) l = (left + dx).coerceIn(0f, right - min)
        if (moveRight) r = (right + dx).coerceIn(left + min, bw)
        if (moveTop) t = (top + dy).coerceIn(0f, bottom - min)
        if (moveBottom) b = (bottom + dy).coerceIn(top + min, bh)
        return CropRect(l, t, r, b)
    }
    // Fixed shape: resize from the corner, keeping the opposite corner where it is
    val movesLeft = handle == CropHandle.TOP_LEFT || handle == CropHandle.BOTTOM_LEFT
    val movesTop = handle == CropHandle.TOP_LEFT || handle == CropHandle.TOP_RIGHT
    val isCorner = movesLeft || movesTop || handle == CropHandle.BOTTOM_RIGHT
    if (!isCorner) return this
    val anchorX = if (movesLeft) right else left
    val anchorY = if (movesTop) bottom else top
    val x = (if (movesLeft) left else right) + dx
    val y = (if (movesTop) top else bottom) + dy
    val w = if (movesLeft) anchorX - x else x - anchorX
    val h = if (movesTop) anchorY - y else y - anchorY
    val wanted = maxOf(w, h * aspect)
    val maxW = minOf(
        if (movesLeft) anchorX else bw - anchorX,
        (if (movesTop) anchorY else bh - anchorY) * aspect
    )
    val minW = minOf(maxW, min * maxOf(1f, aspect))
    val newW = wanted.coerceIn(minW, maxW)
    val newH = newW / aspect
    val l = if (movesLeft) anchorX - newW else anchorX
    val t = if (movesTop) anchorY - newH else anchorY
    return CropRect(l, t, l + newW, t + newH)
}
