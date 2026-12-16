// Day Tracker - Copyright (c) 2026 Lijo Thomas. Released under the MIT License (see LICENSE).
package com.example.daytracker.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

/** Event photos live only in this app's private storage on the phone (they are not synced). */
object ImageStore {
    private const val DIR = "event_images"
    private const val MAX_SIDE = 1024

    fun file(context: Context, name: String): File = File(File(context.filesDir, DIR), name)

    private const val EDIT_MAX_SIDE = 2048

    /** Copies a picked image into app storage (scaled down, upright, JPEG). Returns its file name. */
    fun save(context: Context, uri: Uri): String? =
        loadForEditing(context, uri, MAX_SIDE)?.let { saveBitmap(context, it) }

    /**
     * Reads a picked image for the rotate/crop screen: upright (the camera's rotation tag is
     * applied) and no bigger than about [maxSide] pixels, so it is quick to edit.
     */
    fun loadForEditing(context: Context, uri: Uri, maxSide: Int = EDIT_MAX_SIDE): Bitmap? {
        return try {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sample = 1
            while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
            val decoded = resolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            } ?: return null

            val rotation = try {
                resolver.openInputStream(uri)?.use { stream ->
                    when (ExifInterface(stream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL
                    )) {
                        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                        else -> 0f
                    }
                } ?: 0f
            } catch (_: Exception) {
                0f
            }

            if (rotation == 0f) {
                decoded
            } else {
                val matrix = Matrix().apply { postRotate(rotation) }
                Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            }
        } catch (_: Exception) {
            null
        }
    }

    /** Stores a finished picture (scaled down to fit [MAX_SIDE], JPEG). Returns its file name. */
    fun saveBitmap(context: Context, bitmap: Bitmap): String? {
        return try {
            val scale = MAX_SIDE.toFloat() / max(bitmap.width, bitmap.height)
            val result = if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    bitmap,
                    (bitmap.width * scale).roundToInt().coerceAtLeast(1),
                    (bitmap.height * scale).roundToInt().coerceAtLeast(1),
                    true
                )
            } else {
                bitmap
            }
            val name = UUID.randomUUID().toString() + ".jpg"
            val target = file(context, name)
            target.parentFile?.mkdirs()
            target.outputStream().use { result.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            name
        } catch (_: Exception) {
            null
        }
    }

    /** Reads a stored photo, decoded no larger than needed for [maxSide] pixels. */
    fun load(context: Context, name: String, maxSide: Int): Bitmap? {
        if (name.isBlank()) return null
        return try {
            val f = file(context, name)
            if (!f.exists()) return null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(f.path, bounds)
            var sample = 1
            while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
            BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })
        } catch (_: Exception) {
            null
        }
    }

    private const val MAX_UPLOAD_BYTES = 600_000 // base64 of this stays under Firestore's 1 MiB limit

    /** The photo's bytes for the cloud copy, re-compressed if it is unusually large. Null if missing. */
    fun readForUpload(context: Context, name: String): ByteArray? {
        val f = file(context, name)
        if (name.isBlank() || !f.exists()) return null
        val bytes = f.readBytes()
        if (bytes.size <= MAX_UPLOAD_BYTES) return bytes
        val bitmap = BitmapFactory.decodeFile(f.path) ?: return null
        for (quality in intArrayOf(75, 65, 55, 45)) {
            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
            if (out.size() <= MAX_UPLOAD_BYTES) return out.toByteArray()
        }
        return null
    }

    /** Saves a photo downloaded from the cloud under its original name. */
    fun write(context: Context, name: String, bytes: ByteArray) {
        if (name.isBlank()) return
        val target = file(context, name)
        target.parentFile?.mkdirs()
        target.writeBytes(bytes)
    }

    fun delete(context: Context, name: String) {
        if (name.isNotBlank()) file(context, name).delete()
    }

    fun deleteAll(context: Context) {
        File(context.filesDir, DIR).deleteRecursively()
    }

    /** Removes photo files no live event uses any more (cancelled edits, deleted events). */
    fun prune(context: Context, keep: Set<String>) {
        File(context.filesDir, DIR).listFiles()?.forEach { if (it.name !in keep) it.delete() }
    }
}
