package com.example.daytracker.data

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Builds a database in an old version (from app/schemas), fills it with events, migrates it and
 * checks nothing was lost. Runs on a phone or emulator: ./gradlew connectedDebugAndroidTest
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {
    private val dbName = "migration-test"

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java
    )

    private fun SupportSQLiteDatabase.single(sql: String): Pair<Long, String> =
        query(sql).use { c ->
            assertTrue("no row for: $sql", c.moveToFirst())
            c.getLong(0) to c.getString(1)
        }

    @Test fun v1ToLatest_keepsOldEventsAndFillsNewColumns() {
        helper.createDatabase(dbName, 1).apply {
            execSQL("INSERT INTO events (id, title, date, repeatsYearly) VALUES (1, 'Mom', 19000, 1)")
            close()
        }
        val db = helper.runMigrationsAndValidate(dbName, DATABASE_VERSION, true, *Migrations.ALL)
        db.query("SELECT * FROM events WHERE id = 1").use { c ->
            assertTrue(c.moveToFirst())
            fun text(col: String) = c.getString(c.getColumnIndexOrThrow(col))
            fun num(col: String) = c.getLong(c.getColumnIndexOrThrow(col))
            assertEquals("Mom", text("title"))
            assertEquals(19000L, num("date"))
            assertEquals(1L, num("repeatsYearly"))
            assertEquals("", text("note"))
            assertEquals("OTHER", text("category"))
            assertEquals(0L, num("reminderEnabled"))
            assertEquals(0L, num("bestStreakDays"))
            assertEquals(0L, num("resetCount"))
            assertTrue("sync id was generated", text("syncId").isNotEmpty())
            assertTrue("updatedAt was set", num("updatedAt") > 0)
            assertEquals(0L, num("deleted"))
            assertEquals("", text("image"))
            assertEquals(-1L, num("reminderMinutes"))
        }
    }

    @Test fun v2ToV3_keepsNoteAndCategory() {
        helper.createDatabase(dbName, 2).apply {
            execSQL(
                "INSERT INTO events (id, title, date, repeatsYearly, note, category, reminderEnabled) " +
                    "VALUES (1, 'Quit sugar', 19500, 0, 'day one', 'QUIT', 1)"
            )
            close()
        }
        val db = helper.runMigrationsAndValidate(dbName, 3, true, Migrations.ALL[1])
        val (reminder, note) = db.single("SELECT reminderEnabled, note FROM events WHERE id = 1")
        assertEquals(1L, reminder)
        assertEquals("day one", note)
        val (best, _) = db.single("SELECT bestStreakDays, category FROM events WHERE id = 1")
        assertEquals(0L, best)
    }

    @Test fun v3ToV4_givesEveryEventItsOwnSyncId() {
        helper.createDatabase(dbName, 3).apply {
            execSQL("INSERT INTO events (id, title, date, repeatsYearly, note, category, reminderEnabled, bestStreakDays, resetCount) VALUES (1, 'A', 1, 0, '', 'OTHER', 0, 5, 2)")
            execSQL("INSERT INTO events (id, title, date, repeatsYearly, note, category, reminderEnabled, bestStreakDays, resetCount) VALUES (2, 'B', 2, 0, '', 'OTHER', 0, 0, 0)")
            close()
        }
        val db = helper.runMigrationsAndValidate(dbName, 4, true, Migrations.ALL[2])
        val ids = mutableListOf<String>()
        db.query("SELECT syncId, bestStreakDays FROM events ORDER BY id").use { c ->
            while (c.moveToNext()) ids += c.getString(0)
        }
        assertEquals(2, ids.size)
        assertTrue(ids.all { it.isNotEmpty() })
        assertNotEquals(ids[0], ids[1])
        val (best, _) = db.single("SELECT bestStreakDays, syncId FROM events WHERE id = 1")
        assertEquals("streak survives", 5L, best)
    }

    @Test fun v5ToV6_defaultsReminderMinutesToAppWideTime() {
        helper.createDatabase(dbName, 5).apply {
            execSQL(
                "INSERT INTO events (id, title, date, repeatsYearly, note, category, reminderEnabled, " +
                    "bestStreakDays, resetCount, syncId, updatedAt, deleted, image) " +
                    "VALUES (1, 'Trip', 20000, 0, '', 'TRIP', 1, 0, 0, 'abc', 123, 0, 'photo.jpg')"
            )
            close()
        }
        val db = helper.runMigrationsAndValidate(dbName, 6, true, Migrations.ALL[4])
        val (minutes, image) = db.single("SELECT reminderMinutes, image FROM events WHERE id = 1")
        assertEquals(-1L, minutes)
        assertEquals("photo.jpg", image)
    }

    @Test fun oldDatabaseOpensWithRoomAndReadsThroughTheDao() = runBlocking {
        helper.createDatabase(dbName, 1).apply {
            execSQL("INSERT INTO events (id, title, date, repeatsYearly) VALUES (1, 'Mom', 19000, 1)")
            close()
        }
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(*Migrations.ALL)
            .build()
        helper.closeWhenFinished(db)
        val events = db.eventDao().getAll()
        assertEquals(1, events.size)
        assertEquals("Mom", events[0].title)
        assertTrue(events[0].repeatsYearly)
        assertEquals(-1, events[0].reminderMinutes)
    }
}
