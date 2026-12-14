package ru.nyxsed.combobreaker.core.domain.error

/**
 * Errors the app knows how to explain to the user.
 * Technical exceptions are translated into these in the data layer.
 */
sealed interface AppError {
    /** Network is unavailable or a remote service did not respond. */
    data object Network : AppError

    /** A remote service answered with an HTTP error. */
    data class Remote(val httpCode: Int) : AppError

    /** Requested item does not exist (e.g. a deleted deck). */
    data object NotFound : AppError

    /** Local storage (database or settings file) failed. */
    data object Storage : AppError

    /** Input data could not be understood (e.g. malformed deck list or response). */
    data object InvalidData : AppError

    /** The link does not point to a supported deck-building site. */
    data object UnsupportedLink : AppError

    /** The linked deck does not exist or is not public. */
    data object DeckNotAvailable : AppError

    /** The Moxfield link points to a deck, but not to a wish list. */
    data object NotAWishlist : AppError

    /** The deck list contains no recognizable cards. */
    data object EmptyDeckList : AppError

    /** Neither the user nor the source gave the deck a name. */
    data object DeckNameRequired : AppError

    /** A matchup has no opponent name. */
    data object OpponentNameRequired : AppError

    /** A sideboard plan does not fit the current deck. */
    data object InvalidSideboardPlan : AppError

    /** A remote service did not answer in time. */
    data object Timeout : AppError

    /** A remote service asked to slow down (HTTP 429); try again after [retryAfterSeconds]. */
    data class RateLimited(val retryAfterSeconds: Long) : AppError

    /** A card search the card database could not understand (it is written in its own syntax). */
    data object InvalidQuery : AppError

    /** The deck is larger than the external service accepts. */
    data object DeckTooLarge : AppError

    data object Unknown : AppError
}

/** Exception carrying an [AppError]; used where errors travel through Flow as exceptions. */
class AppException(val error: AppError, cause: Throwable? = null) : Exception(error.toString(), cause)
