package ru.nyxsed.combobreaker.core.database

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Migration safety net. For every new schema version add a test that creates the previous
 * version with [MigrationTestHelper.createDatabase], fills it with data, runs the migration
 * via [MigrationTestHelper.runMigrationsAndValidate] and checks the data survived.
 */
@RunWith(AndroidJUnit4::class)
class DatabaseMigrationTest {

    private val testDbName = "migration-test.db"

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        ComboBreakerDatabase::class.java,
    )

    /** The exported schema v1 must match the entities, otherwise Room fails on open. */
    @Test
    fun exportedSchemaMatchesEntities() {
        helper.createDatabase(testDbName, 1).close()

        Room.databaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext,
            ComboBreakerDatabase::class.java,
            testDbName,
        ).addMigrations(*DatabaseMigrations.ALL)
            .build()
            .apply { openHelper.writableDatabase.close() }
            .close()
    }
}
