package ru.nyxsed.combobreaker.core.network.image

import okhttp3.Interceptor
import okhttp3.Response

/**
 * Keeps a minimum interval between the starts of requests to [host]; other hosts are not delayed.
 * Used to stay within an external API's rate limit when a screen asks for many pictures at once.
 *
 * Runs once per call (application interceptor), so the redirect to the image host is not delayed.
 */
class RequestSpacingInterceptor(
    private val host: String,
    private val minIntervalMillis: Long,
    private val now: () -> Long = { System.nanoTime() / 1_000_000 },
    private val sleep: (Long) -> Unit = Thread::sleep,
) : Interceptor {

    private var nextStartAt = Long.MIN_VALUE

    override fun intercept(chain: Interceptor.Chain): Response {
        if (chain.request().url.host == host) {
            val delay = reserveSlot()
            if (delay > 0) sleep(delay)
        }
        return chain.proceed(chain.request())
    }

    /** Reserves the next start time and returns how long to wait for it. */
    @Synchronized
    internal fun reserveSlot(): Long {
        val current = now()
        val start = maxOf(current, nextStartAt)
        nextStartAt = start + minIntervalMillis
        return start - current
    }
}
