package ru.nyxsed.combobreaker.core.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class FormatBytesTest {

    @Test
    fun `zero and negative sizes show zero bytes`() {
        assertEquals("0 Б", formatBytes(0))
        assertEquals("0 Б", formatBytes(-1))
    }

    @Test
    fun `bytes below one kilobyte stay whole bytes`() {
        assertEquals("1 Б", formatBytes(1))
        assertEquals("1023 Б", formatBytes(1023))
    }

    @Test
    fun `kilobytes and megabytes have one decimal digit`() {
        assertEquals("1,0 КБ", formatBytes(1024))
        assertEquals("12,3 КБ", formatBytes(12_595))
        assertEquals("1,0 МБ", formatBytes(1024L * 1024))
        assertEquals("45,6 МБ", formatBytes(47_815_066))
    }

    @Test
    fun `fractions are rounded to one digit`() {
        // 12.25 KiB = 12544 bytes.
        assertEquals("12,3 КБ", formatBytes(12_544))
        // 1.05 KiB = 1075.2 bytes, 1076 rounds up to 1.1.
        assertEquals("1,0 КБ", formatBytes(1075))
        assertEquals("1,1 КБ", formatBytes(1076))
    }
}
