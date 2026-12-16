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
    /** Local deleted rows the cloud never had: nothing to sync, just remove them. */
    val purgeLocal: List<Event>
)

fun planSync(local: List<Event>, remote: List<Event>): SyncPlan {
    val localBySync = local.filter { it.syncId.isNotBlank() }.associateBy { it.syncId }
    val remoteBySync = remote.associateBy { it.syncId }

    val insert = remote.filter { it.syncId !in localBySync && !it.deleted }
        .map { it.copy(id = 0) }

    val update = remote.mapNotNull { r ->
        val l = localBySync[r.syncId]
        // The photo is local-only, so the cloud copy (which has none) must not wipe it
        if (l != null && r.updatedAt > l.updatedAt) r.copy(id = l.id, image = l.image) else null
    }

    val push = localBySync.values.filter { l ->
        val r = remoteBySync[l.syncId]
        if (r == null) !l.deleted else l.updatedAt > r.updatedAt
    }

    val purge = localBySync.values.filter { it.deleted && it.syncId !in remoteBySync }

    return SyncPlan(insert, update, push, purge)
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
        deleted = data["deleted"] as? Boolean ?: false
    )
}
