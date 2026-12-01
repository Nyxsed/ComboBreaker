package ru.nyxsed.combobreaker.core.domain.background

/** Work that must go on while the app is in the background or the screen is off. */
interface BackgroundWork {
    /** Runs [block]; until it ends or is cancelled, the system keeps the app working. */
    suspend fun <T> keepAlive(block: suspend () -> T): T
}
