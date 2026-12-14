package ru.nyxsed.combobreaker.core.domain.repository

import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.model.AppStorageInfo

/** Space used by the app's files and clearing of the card images cache. */
interface AppStorageRepository {
    suspend fun info(): AppResult<AppStorageInfo>

    /** Removes only the cached card images; decks, notes, settings and keys stay. */
    suspend fun clearCardImages(): AppResult<Unit>
}
