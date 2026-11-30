package ru.nyxsed.combobreaker.core.designsystem.component

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TabWidthsTest {

    @Test
    fun `a longer label gets a wider tab and the tabs fill the row`() {
        val result = tabWidths(listOf(40, 70, 50), rowWidth = 300, padding = 10, minTextScale = 0.7f)

        assertEquals(1f, result.textScale)
        // 80 pixels are left over: 27, 27 and 26.
        assertEquals(listOf(87, 117, 96), result.widths)
    }

    @Test
    fun `labels that do not fit are shrunk all alike`() {
        val result = tabWidths(listOf(100, 200), rowWidth = 260, padding = 5, minTextScale = 0.7f)

        assertEquals(240f / 300f, result.textScale, 0.001f)
        assertEquals(260, result.widths.sum())
    }

    @Test
    fun `below the smallest size the row becomes wider than the screen`() {
        val result = tabWidths(listOf(200, 200), rowWidth = 200, padding = 5, minTextScale = 0.7f)

        assertEquals(0.7f, result.textScale)
        assertEquals(listOf(150, 150), result.widths)
        assertTrue(result.widths.sum() > 200)
    }
}
