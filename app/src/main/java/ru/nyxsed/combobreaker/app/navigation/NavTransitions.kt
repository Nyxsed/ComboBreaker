package ru.nyxsed.combobreaker.app.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination

/**
 * Short screen transitions instead of the slow 700 ms crossfade of NavHost: a nested screen
 * slides in from the right and slides back on "back"; switching tabs is a quick crossfade.
 */
private const val SLIDE_MS = 250
private const val TAB_FADE_MS = 120

private fun NavDestination.topLevel(): TopLevelDestination? =
    TopLevelDestination.entries.firstOrNull { isOnTopLevel(it) }

private fun AnimatedContentTransitionScope<NavBackStackEntry>.isTabSwitch(): Boolean =
    initialState.destination.topLevel() != targetState.destination.topLevel()

private val tabFadeIn = fadeIn(tween(TAB_FADE_MS))
private val tabFadeOut = fadeOut(tween(TAB_FADE_MS))

private fun <T> slideSpec() = tween<T>(SLIDE_MS, easing = FastOutSlowInEasing)

val navEnterTransition: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
    if (isTabSwitch()) tabFadeIn else slideInHorizontally(slideSpec()) { it }
}

val navExitTransition: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
    if (isTabSwitch()) tabFadeOut else slideOutHorizontally(slideSpec()) { -it / 4 }
}

val navPopEnterTransition: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
    if (isTabSwitch()) tabFadeIn else slideInHorizontally(slideSpec()) { -it / 4 }
}

val navPopExitTransition: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
    if (isTabSwitch()) tabFadeOut else slideOutHorizontally(slideSpec()) { it }
}

/*
 * The back gesture uses the same slide, following the finger. NavHost's own default for it
 * scales the leaving screen down to 70% over a fading-in one, and the two screens blend.
 */
val navPredictivePopEnterTransition:
    AnimatedContentTransitionScope<NavBackStackEntry>.(Int) -> EnterTransition = { navPopEnterTransition() }

val navPredictivePopExitTransition:
    AnimatedContentTransitionScope<NavBackStackEntry>.(Int) -> ExitTransition = { navPopExitTransition() }
