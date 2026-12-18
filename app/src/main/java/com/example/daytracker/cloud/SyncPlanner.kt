// Day Tracker - Copyright (c) 2026 Lijo Thomas. Released under the MIT License (see LICENSE).
package com.example.daytracker.cloud

import com.example.daytracker.data.Category
import com.example.daytracker.data.Event
import java.time.LocalDate

/**
 * Pure sync logic (no Firebase or Room), so the merge rules are easy to test.
 *
 * Rule: for each event (matched by [Event.syncId]) the copy with the newest
 * [Event.updatedAt] wins. Deletions are events with deleted = true, so they win the same way.
 */
data class SyncPlan(
    /** Events that exist only in the cloud: add them to this device. */
    val insertLocal: List<Event>,
    /** Cloud copies that are newer than the local ones (id already set to the local row). */
    val updateLocal: List<Event>,
    /** Local events that are new or newer: upload them. */
    val push: List<Event>,
    /** Local deleted rows the cloud never had (or no longer has): nothing to sync, just remove them. */
    val purgeLocal: List<Event>,
    /** Old deletion markers in the cloud: every device has had time to see them, so delete them. */
    val purgeRemote: List<Event> = emptyList()
)

/**
 * How long a deletion marker (an event with deleted = true) stays in the cloud so that other
 * devices can still learn about the deletion. After this it is removed from the cloud.
 * A phone that stayed offline for longer than this may bring a deleted event back.
 */
const val TOMBSTONE_TTL_MS = 60L * 24 * 60 * 60 * 1000

/**
 * What [eventFromCloud] puts in [Event.image] for documents written before photos were backed
 * up (they have no photo field at all). It means "unknown": never keep it in the database.
 */
const val IMAGE_UNKNOWN = "?"

fun planSync(local: List<Event>, remote: List<Event>, now: Long = System.currentTimeMillis()): SyncPlan {
    val localBySync = local.filter { it.syncId.isNotBlank() }.associateBy { it.syncId }
    val remoteBySync = remote.associateBy { it.syncId }

    val insert = remote.filter { it.syncId !in localBySync && !it.deleted }
        .map { it.copy(id = 0, image = if (it.image == IMAGE_UNKNOWN) "" else it.image) }

    val update = remote.mapNotNull { r ->
        val l = localBySync[r.syncId] ?: return@mapNotNull null
        when {
            // Newer cloud copy wins. A legacy copy has no photo information: keep our own photo.
            r.updatedAt > l.updatedAt ->
                r.copy(id = l.id, image = if (r.image == IMAGE_UNKNOWN) l.image else r.image)
            // Same change, but the cloud knows a different photo (two phones that each only
            // had a local photo): everyone settles on the cloud's, so they stop disagreeing
            r.updatedAt == l.updatedAt && r.image.isNotEmpty() &&
                r.image != IMAGE_UNKNOWN && r.image != l.image && !l.deleted ->
                l.copy(image = r.image)
            else -> null
        }
    }

    // Old deletion markers go from the cloud, unless this device has a newer change to publish
    val purgeRemote = remote.filter { r ->
        r.deleted && now - r.updatedAt > TOMBSTONE_TTL_MS &&
            (localBySync[r.syncId]?.let { it.updatedAt <= r.updatedAt } ?: true)
    }
    val purgeRemoteIds = purgeRemote.map { it.syncId }.toSet()

    val push = localBySync.values.filter { l ->
        val r = remoteBySync[l.syncId]
        when {
            l.syncId in purgeRemoteIds -> false
            r == null -> !l.deleted
            l.updatedAt > r.updatedAt -> true
            // Legacy cloud copy without photo information: publish which photo this event has
            else -> l.updatedAt == r.updatedAt && r.image == IMAGE_UNKNOWN && !l.deleted && l.image.isNotEmpty()
        }
    }

    val purge = localBySync.values.filter {
        it.deleted && (it.syncId !in remoteBySync || it.syncId in purgeRemoteIds)
    }

    return SyncPlan(insert, update, push, purge, purgeRemote)
}

// ---- Event <-> Firestore document ----

/** The fields stored in Firestore. The date is stored as an epoch day so time zones never matter. */
fun Event.toCloudMap(): Map<String, Any> = mapOf(
    "title" to title,
    "epochDay" to date.toEpochDay(),
    "repeatsYearly" to repeatsYearly,
    "note" to note,
    "category" to category,
    "reminderEnabled" to reminderEnabled,
    "reminderMinutes" to reminderMinutes.toLong(),
    "image" to image, // the photo's file name; the picture itself lives in users/{uid}/photos
    "bestStreakDays" to bestStreakDays,
    "resetCount" to resetCount.toLong(),
    "updatedAt" to updatedAt,
    "deleted" to deleted
)

/** Reads a Firestore document back into an [Event]. Returns null if it is malformed. */
fun eventFromCloud(syncId: String, data: Map<String, Any?>?): Event? {
    if (data == null) return null
    val title = data["title"] as? String ?: return null
    val epochDay = (data["epochDay"] as? Number)?.toLong() ?: return null
    val date = try {
        LocalDate.ofEpochDay(epochDay)
    } catch (_: Exception) {
        return null
    }
    return Event(
        id = 0,
        title = title.take(100),
        date = date,
        repeatsYearly = data["repeatsYearly"] as? Boolean ?: false,
        note = (data["note"] as? String ?: "").take(500),
        category = data["category"] as? String ?: Category.OTHER.name,
        reminderEnabled = data["reminderEnabled"] as? Boolean ?: false,
        reminderMinutes = (data["reminderMinutes"] as? Number)?.toInt() ?: -1,
        bestStreakDays = (data["bestStreakDays"] as? Number)?.toLong() ?: 0L,
        resetCount = (data["resetCount"] as? Number)?.toInt() ?: 0,
        syncId = syncId,
        updatedAt = (data["updatedAt"] as? Number)?.toLong() ?: 0L,
        deleted = data["deleted"] as? Boolean ?: false,
        image = if (data.containsKey("image")) safePhotoName(data["image"] as? String) else IMAGE_UNKNOWN
    )
}

private val PHOTO_NAME = Regex("^[A-Za-z0-9-]{1,64}\\.jpg$")

/** Photo names come from the cloud and become file names, so only plain "name.jpg" is accepted. */
fun safePhotoName(name: String?): String = if (name != null && PHOTO_NAME.matches(name)) name else ""
