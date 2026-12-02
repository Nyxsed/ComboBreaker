package ru.nyxsed.combobreaker.feature.deckcoach

import org.junit.Assert.assertEquals
import org.junit.Test
import ru.nyxsed.combobreaker.feature.deckcoach.presentation.components.CoachChapter
import ru.nyxsed.combobreaker.feature.deckcoach.presentation.components.currentChapter

class CoachChaptersTest {
    private val chapters = listOf(CoachChapter(1, 2), CoachChapter(2, 3), CoachChapter(3, 8))

    @Test
    fun theChapterBeingReadIsTheLastOneThatReachedTheTop() {
        assertEquals(-1, currentChapter(chapters, firstVisibleItem = 0, isAtEnd = false))
        assertEquals(0, currentChapter(chapters, firstVisibleItem = 2, isAtEnd = false))
        assertEquals(1, currentChapter(chapters, firstVisibleItem = 7, isAtEnd = false))
        assertEquals(2, currentChapter(chapters, firstVisibleItem = 8, isAtEnd = false))
    }

    @Test
    fun atTheEndOfTheListItIsTheLastChapter() {
        assertEquals(2, currentChapter(chapters, firstVisibleItem = 4, isAtEnd = true))
    }
}
