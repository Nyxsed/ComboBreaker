package ru.nyxsed.combobreaker.core.designsystem.component

/**
 * How the tabs of a row share its width, in pixels.
 *
 * @param textScale how much every label is shrunk: all alike, so that they keep one size.
 * @param widths of the tabs. Their sum is the width of the row, or more if the row must scroll.
 */
internal data class TabWidths(val textScale: Float, val widths: List<Int>)

/**
 * Every tab is as wide as its label with [padding] on each side, and the room that is left is
 * shared equally. Labels that do not fit are shrunk, but not below [minTextScale].
 */
internal fun tabWidths(labelWidths: List<Int>, rowWidth: Int, padding: Int, minTextScale: Float): TabWidths {
    if (labelWidths.isEmpty()) return TabWidths(1f, emptyList())
    val textRoom = rowWidth - labelWidths.size * 2 * padding
    val textScale = (textRoom.toFloat() / labelWidths.sum().coerceAtLeast(1)).coerceIn(minTextScale, 1f)
    // Rounded down: shrunk labels must not push the row past its width by a pixel.
    val natural = labelWidths.map { (it * textScale).toInt() + 2 * padding }
    val left = (rowWidth - natural.sum()).coerceAtLeast(0)
    val share = left / natural.size
    val remainder = left % natural.size
    return TabWidths(textScale, natural.mapIndexed { index, width -> width + share + if (index < remainder) 1 else 0 })
}
