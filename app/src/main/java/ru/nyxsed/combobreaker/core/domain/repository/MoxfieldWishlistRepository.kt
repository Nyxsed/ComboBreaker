package ru.nyxsed.combobreaker.core.domain.repository

import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.model.MoxfieldWishlist

/** Reads a public or unlisted Moxfield wish list by its share link. */
interface MoxfieldWishlistRepository {
    /**
     * @param link a link from the Share dialog of a Moxfield wish list,
     *   e.g. `https://moxfield.com/decks/i_aZBPbL00-qrPK2-Ury1Q`.
     */
    suspend fun fetch(link: String): AppResult<MoxfieldWishlist>
}
