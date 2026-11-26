package ru.nyxsed.combobreaker.core.database

import androidx.room.migration.Migration

/**
 * Manual migrations between schema versions, registered in the database builder.
 * Simple schema additions use `@AutoMigration` in [ComboBreakerDatabase] instead.
 */
object DatabaseMigrations {
    val ALL: Array<Migration> = emptyArray()
}
