// Day Tracker - Copyright (c) 2026 Lijo Thomas. Released under the MIT License (see LICENSE).
package com.example.daytracker.data

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * The current database version. When the [Event] table changes:
 *  1. raise this number,
 *  2. add a Migration below and list it in [Migrations.ALL],
 *  3. build the app once: Room writes the new app/schemas/.../N.json (commit it),
 *  4. add a test for the new step in MigrationTest (androidTest).
 */
const val DATABASE_VERSION = 6

/** Every step from version 1 up to [DATABASE_VERSION]. Existing events must survive each one. */
object Migrations {
    /** Adds note, category and reminder columns while keeping existing events. */
    private val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE events ADD COLUMN note TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE events ADD COLUMN category TEXT NOT NULL DEFAULT 'OTHER'")
            db.execSQL("ALTER TABLE events ADD COLUMN reminderEnabled INTEGER NOT NULL DEFAULT 0")
        }
    }

    /** Adds best-streak and reset-count columns for habit counters. */
    private val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE events ADD COLUMN bestStreakDays INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE events ADD COLUMN resetCount INTEGER NOT NULL DEFAULT 0")
        }
    }

    /**
     * Adds the fields cloud sync needs. Every existing event gets a random sync id
     * and "last changed" time so it can be uploaded on first sign-in.
     */
    private val MIGRATION_3_4 = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE events ADD COLUMN syncId TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE events ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE events ADD COLUMN deleted INTEGER NOT NULL DEFAULT 0")
            db.execSQL(
                "UPDATE events SET syncId = lower(hex(randomblob(16))), " +
                    "updatedAt = ${System.currentTimeMillis()}"
            )
        }
    }

    /** Adds the local-only event photo. */
    private val MIGRATION_4_5 = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE events ADD COLUMN image TEXT NOT NULL DEFAULT ''")
        }
    }

    /** Adds the optional per-event reminder time (-1 = use the app-wide time). */
    private val MIGRATION_5_6 = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE events ADD COLUMN reminderMinutes INTEGER NOT NULL DEFAULT -1")
        }
    }

    val ALL: Array<Migration> =
        arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
}
