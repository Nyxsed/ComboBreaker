package ru.nyxsed.combobreaker.feature.backup.domain.model

/* Saving the user's data to a file and adding the data of such a file to the library. */

/** How much a backup file holds, or how much of it was added. */
data class BackupContents(
    val decks: Int = 0,
    val matchups: Int = 0,
    /** Saved analyses of decks. */
    val analyses: Int = 0,
    /** Local metagames of formats. */
    val metagames: Int = 0,
    /** Cards of the wish list. */
    val wishlist: Int = 0,
    /** Recorded games of matchups. */
    val games: Int = 0,
)

/** A backup written as text, ready to be saved to a file. */
data class CreatedBackup(val text: String, val contents: BackupContents)

/** What a chosen file would add; nothing is changed yet. */
data class BackupPreview(
    val createdAtMillis: Long,
    val contents: BackupContents,
    /** Decks of the file that the library seems to have already. */
    val duplicateDecks: Int,
)

/** What to do with a deck of the file that the library already has. */
enum class DuplicateDecks {
    /** Leave it out, together with its matchups and analyses. */
    SKIP,

    /** Add it beside the one in the library. */
    ADD_COPY,
}

/** @param skippedMetagames left out because the library has its own for those formats. */
data class ImportReport(
    val added: BackupContents,
    val skippedDecks: Int,
    val skippedMetagames: Int = 0,
    /** Wish list cards left out because the list already has a card of that name. */
    val skippedWishlist: Int = 0,
)

sealed interface BackupProblem {
    /** The file is not a backup of this app. */
    data object NotABackup : BackupProblem

    /** Written by a newer version of the app, in a format this one does not know. */
    data class NewerVersion(val version: Int) : BackupProblem

    /** A backup whose content cannot be used. */
    data object Damaged : BackupProblem
    data object TooLarge : BackupProblem

    /** The file could not be read or written. */
    data object FileAccess : BackupProblem

    /** The data of the app could not be read or saved. */
    data object Storage : BackupProblem
}

sealed interface BackupResult<out T> {
    data class Success<T>(val value: T) : BackupResult<T>
    data class Failure(val problem: BackupProblem) : BackupResult<Nothing>
}
