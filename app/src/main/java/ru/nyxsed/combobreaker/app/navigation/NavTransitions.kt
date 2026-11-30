package ru.nyxsed.combobreaker.app.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.navigation.NavBackStackEntry

/**
 * Short screen transitions instead of the slow 700 ms crossfade of NavHost: a nested screen
 * slides in from the right and slides back on "back".
 */
private const val SLIDE_MS = 250

private fun <T> slideSpec() = tween<T>(SLIDE_MS, easing = FastOutSlowInEasing)

val navEnterTransition: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
    slideInHorizontally(slideSpec()) { it }
}

val navExitTransition: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
    slideOutHorizontally(slideSpec()) { -it / 4 }
}

val navPopEnterTransition: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
    slideInHorizontally(slideSpec()) { -it / 4 }
}

val navPopExitTransition: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
    slideOutHorizontally(slideSpec()) { it }
}

/*
 * The back gesture uses the same slide, following the finger. NavHost's own default for it
 * scales the leaving screen down to 70% over a fading-in one, and the two screens blend.
 */
val navPredictivePopEnterTransition:
    AnimatedContentTransitionScope<NavBackStackEntry>.(Int) -> EnterTransition = { navPopEnterTransition() }

val navPredictivePopExitTransition:
    AnimatedContentTransitionScope<NavBackStackEntry>.(Int) -> ExitTransition = { navPopExitTransition() }
