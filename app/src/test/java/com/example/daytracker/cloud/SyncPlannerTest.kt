package com.example.daytracker.cloud

import com.example.daytracker.data.Event
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncPlannerTest {
    private fun ev(sync: String, at: Long, image: String = "", deleted: Boolean = false) = Event(
        id = 1, title = "t", date = LocalDate.of(2027, 1, 1), syncId = sync,
        updatedAt = at, image = image, deleted = deleted
    )

    @Test fun newCloudEvent_isInsertedWithItsPhotoName() {
        val plan = planSync(emptyList(), listOf(ev("a", 5, "p.jpg")))
        assertEquals("p.jpg", plan.insertLocal.single().image)
    }

    @Test fun legacyCloudEvent_isInsertedWithoutPhoto() {
        val plan = planSync(emptyList(), listOf(ev("a", 5, IMAGE_UNKNOWN)))
        assertEquals("", plan.insertLocal.single().image)
    }

    @Test fun newerCloudCopy_bringsItsPhoto() {
        val plan = planSync(listOf(ev("a", 1, "old.jpg")), listOf(ev("a", 2, "new.jpg")))
        assertEquals("new.jpg", plan.updateLocal.single().image)
    }

    @Test fun newerCloudCopy_removingPhoto_removesItHere() {
        val plan = planSync(listOf(ev("a", 1, "old.jpg")), listOf(ev("a", 2, "")))
        assertEquals("", plan.updateLocal.single().image)
    }

    @Test fun newerLegacyCloudCopy_keepsLocalPhoto() {
        val plan = planSync(listOf(ev("a", 1, "mine.jpg")), listOf(ev("a", 2, IMAGE_UNKNOWN)))
        assertEquals("mine.jpg", plan.updateLocal.single().image)
    }

    @Test fun legacyCloudCopy_localPhotoIsPublished() {
        val plan = planSync(listOf(ev("a", 3, "mine.jpg")), listOf(ev("a", 3, IMAGE_UNKNOWN)))
        assertEquals(1, plan.push.size)
        assertTrue(plan.updateLocal.isEmpty())
    }

    @Test fun sameChangeSamePhoto_doesNothing() {
        val plan = planSync(listOf(ev("a", 3, "p.jpg")), listOf(ev("a", 3, "p.jpg")))
        assertTrue(plan.push.isEmpty() && plan.updateLocal.isEmpty() && plan.insertLocal.isEmpty())
    }

    @Test fun sameChangeDifferentPhoto_settlesOnCloudAndStopsThere() {
        val first = planSync(listOf(ev("a", 3, "mine.jpg")), listOf(ev("a", 3, "cloud.jpg")))
        assertEquals("cloud.jpg", first.updateLocal.single().image)
        assertTrue(first.push.isEmpty())
        val second = planSync(listOf(ev("a", 3, "cloud.jpg")), listOf(ev("a", 3, "cloud.jpg")))
        assertTrue(second.updateLocal.isEmpty() && second.push.isEmpty())
    }

    @Test fun newerLocalEdit_isPushed() {
        assertEquals(1, planSync(listOf(ev("a", 9, "p.jpg")), listOf(ev("a", 3, "p.jpg"))).push.size)
    }

    @Test fun photoNames_fromCloudAreChecked() {
        assertEquals("1b2c-3d.jpg", safePhotoName("1b2c-3d.jpg"))
        assertEquals("", safePhotoName("../../etc/passwd"))
        assertEquals("", safePhotoName("a/b.jpg"))
        assertEquals("", safePhotoName("x.png"))
        assertEquals("", safePhotoName(null))
    }

    @Test fun eventFromCloud_readsPhotoAndLegacy() {
        val base = mapOf<String, Any?>("title" to "t", "epochDay" to 100L)
        assertEquals("p.jpg", eventFromCloud("a", base + ("image" to "p.jpg"))!!.image)
        assertEquals("", eventFromCloud("a", base + ("image" to ""))!!.image)
        assertEquals(IMAGE_UNKNOWN, eventFromCloud("a", base)!!.image)
    }

    private val now = 10L * TOMBSTONE_TTL_MS
    private val old = now - TOMBSTONE_TTL_MS - 1
    private val recent = now - 1_000L

    @Test fun oldCloudDeletionMarker_isRemovedFromCloud() {
        val plan = planSync(emptyList(), listOf(ev("a", old, deleted = true)), now)
        assertEquals("a", plan.purgeRemote.single().syncId)
        assertTrue(plan.insertLocal.isEmpty() && plan.push.isEmpty())
    }

    @Test fun recentCloudDeletionMarker_isKept() {
        val plan = planSync(emptyList(), listOf(ev("a", recent, deleted = true)), now)
        assertTrue(plan.purgeRemote.isEmpty())
    }

    @Test fun oldLiveCloudEvent_isNeverRemoved() {
        val plan = planSync(emptyList(), listOf(ev("a", old)), now)
        assertTrue(plan.purgeRemote.isEmpty())
    }

    @Test fun oldMarker_andLocalDeletedRow_areBothRemovedAndNotPushedAgain() {
        val plan = planSync(listOf(ev("a", old, deleted = true)), listOf(ev("a", old, deleted = true)), now)
        assertEquals(1, plan.purgeRemote.size)
        assertEquals(1, plan.purgeLocal.size)
        assertTrue(plan.push.isEmpty())
    }

    @Test fun oldMarker_localLiveEventWithOlderChange_getsDeletedHere() {
        val plan = planSync(listOf(ev("a", old - 5)), listOf(ev("a", old, deleted = true)), now)
        assertEquals(1, plan.purgeRemote.size)
        assertTrue(plan.updateLocal.single().deleted)
    }

    @Test fun oldMarker_localNewerChange_winsAndIsPushed() {
        val plan = planSync(listOf(ev("a", recent)), listOf(ev("a", old, deleted = true)), now)
        assertTrue(plan.purgeRemote.isEmpty())
        assertEquals(1, plan.push.size)
    }
}
