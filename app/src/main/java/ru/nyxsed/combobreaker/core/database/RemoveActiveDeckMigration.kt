package ru.nyxsed.combobreaker.core.database

import androidx.room.DeleteColumn
import androidx.room.migration.AutoMigrationSpec

/** v13 -> v14: there is no active deck any more. */
@DeleteColumn(tableName = "decks", columnName = "is_active")
class RemoveActiveDeckMigration : AutoMigrationSpec
