// Day Tracker - Copyright (c) 2026 Lijo Thomas. Released under the MIT License (see LICENSE).
package com.example.daytracker.data

import android.content.Context
import java.io.File
import java.io.IOException
import java.net.URL
import java.security.MessageDigest

/**
 * Keeps the Google profile picture on disk (in the app's cache folder, which Android may clear
 * when space is low) so it is downloaded once instead of every time the screen opens.
 * The file name comes from the picture's address, so a new Google picture is fetched again.
 */
object GooglePhotoCache {
    private const val DIR = "google_photos"
    private const val MAX_FILES = 4
    private const val MAX_BYTES = 5 * 1024 * 1024

    /** The picture's bytes from the cache, or downloaded (and cached) if missing. Null if unavailable. */
    fun load(context: Context, url: String): ByteArray? {
        val file = File(dir(context), name(url))
        try {
            if (file.isFile) {
                val cached = file.readBytes()
                if (cached.isNotEmpty()) return cached
                file.delete()
            }
        } catch (_: IOException) {
            file.delete()
        }
        val bytes = try {
            URL(url).openStream().use { it.readBytes() }
        } catch (_: Exception) {
            return null
        }
        if (bytes.isEmpty() || bytes.size > MAX_BYTES) return bytes.takeIf { it.isNotEmpty() }
        try {
            val folder = dir(context)
            folder.mkdirs()
            // Write to a temporary file first so a half-written picture is never used
            val tmp = File(folder, file.name + ".tmp")
            tmp.writeBytes(bytes)
            if (!tmp.renameTo(file)) tmp.delete()
            trim(folder)
        } catch (_: Exception) {
            // Caching is only an optimisation
        }
        return bytes
    }

    /** Removes every cached picture (on sign out and account deletion). */
    fun clear(context: Context) {
        try {
            dir(context).deleteRecursively()
        } catch (_: Exception) {
        }
    }

    private fun dir(context: Context) = File(context.cacheDir, DIR)

    private fun name(url: String): String =
        MessageDigest.getInstance("SHA-256").digest(url.toByteArray())
            .joinToString("") { "%02x".format(it) } + ".img"

    /** Keeps only the newest few files, so old pictures don't pile up. */
    private fun trim(folder: File) {
        val files = folder.listFiles { f -> f.name.endsWith(".img") } ?: return
        files.sortedByDescending { it.lastModified() }.drop(MAX_FILES).forEach { it.delete() }
    }
}
