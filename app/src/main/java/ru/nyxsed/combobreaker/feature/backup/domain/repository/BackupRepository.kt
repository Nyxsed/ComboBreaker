package ru.nyxsed.combobreaker.feature.backup.domain.repository

import ru.nyxsed.combobreaker.feature.backup.domain.model.BackupPreview
import ru.nyxsed.combobreaker.feature.backup.domain.model.BackupResult
import ru.nyxsed.combobreaker.feature.backup.domain.model.CreatedBackup
import ru.nyxsed.combobreaker.feature.backup.domain.model.DuplicateDecks
import ru.nyxsed.combobreaker.feature.backup.domain.model.ImportReport

interface BackupRepository {

    /** All decks with their matchups, notes and analyses. Never includes API keys. */
    suspend fun create(): BackupResult<CreatedBackup>

    /** Checks the text of a file and tells what it would add. Changes nothing. */
    suspend fun preview(text: String): BackupResult<BackupPreview>

    /**
     * Adds the content of a file, all of it or nothing. What the library has is neither changed
     * nor removed.
     */
    suspend fun import(text: String, duplicates: DuplicateDecks): BackupResult<ImportReport>
}

/** The files the user picks. [uri] is what the system's file picker returned. */
interface BackupFiles {
    suspend fun read(uri: String): BackupResult<String>

    suspend fun write(uri: String, text: String): BackupResult<Unit>
}
