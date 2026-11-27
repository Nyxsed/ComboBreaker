package ru.nyxsed.combobreaker.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Lets the screen on top have a say before a tap on the current bottom bar tab returns to the
 * tab's root, so that unsaved input is not dropped silently.
 */
class TabReselectGuard {
    private var interceptor: ((proceed: () -> Unit) -> Unit)? = null

    /** Runs [proceed], or hands it to the screen that has to confirm leaving first. */
    fun reselect(proceed: () -> Unit) {
        interceptor?.invoke(proceed) ?: proceed()
    }

    fun register(interceptor: (proceed: () -> Unit) -> Unit): () -> Unit {
        this.interceptor = interceptor
        return { if (this.interceptor === interceptor) this.interceptor = null }
    }
}

val LocalTabReselectGuard = staticCompositionLocalOf { TabReselectGuard() }

/**
 * While [enabled], a reselection of the tab calls [onReselect] instead of leaving the screen;
 * call `proceed` once leaving is confirmed.
 */
@Composable
fun InterceptTabReselect(enabled: Boolean, onReselect: (proceed: () -> Unit) -> Unit) {
    val guard = LocalTabReselectGuard.current
    val current by rememberUpdatedState(onReselect)
    DisposableEffect(guard, enabled) {
        val unregister = if (enabled) guard.register { proceed -> current(proceed) } else null
        onDispose { unregister?.invoke() }
    }
}
