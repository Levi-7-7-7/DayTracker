package com.example.daytracker.data

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Quick checks that run on every build (no phone needed): the migration list has no gaps. */
class MigrationChainTest {
    private val schemaDir = File("schemas/com.example.daytracker.data.AppDatabase")

    @Test fun migrationsFormAnUnbrokenChain() {
        val steps = Migrations.ALL.sortedBy { it.startVersion }
        assertEquals("one migration per version step", DATABASE_VERSION - 1, steps.size)
        steps.forEachIndexed { i, m ->
            assertEquals(i + 1, m.startVersion)
            assertEquals(i + 2, m.endVersion)
        }
    }

    @Test fun everyVersionHasAnExportedSchema() {
        for (v in 1..DATABASE_VERSION) {
            assertTrue("Missing schema file $v.json in ${schemaDir.path}", File(schemaDir, "$v.json").isFile)
        }
    }
}
