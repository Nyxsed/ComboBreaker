package ru.nyxsed.combobreaker.core.domain.repository

import kotlinx.coroutines.flow.Flow
import ru.nyxsed.combobreaker.core.domain.error.AppResult

/** What the user chose for the card finder; kept between app starts. */
interface CardFinderSettingsRepository {
    /** Search only the decks of the same format as the active deck. Off until the user turns it on. */
    val sameFormatOnly: Flow<Boolean>

    suspend fun setSameFormatOnly(enabled: Boolean): AppResult<Unit>

    /** Search basic lands too. On until the user turns it off. */
    val includeBasicLands: Flow<Boolean>

    suspend fun setIncludeBasicLands(enabled: Boolean): AppResult<Unit>
}
