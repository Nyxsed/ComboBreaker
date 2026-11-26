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

    data object Unknown : AppError
}

/** Exception carrying an [AppError]; used where errors travel through Flow as exceptions. */
class AppException(val error: AppError, cause: Throwable? = null) : Exception(error.toString(), cause)
