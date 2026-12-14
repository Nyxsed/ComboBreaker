package ru.nyxsed.combobreaker.core.ui

import java.util.Locale

private const val KIB = 1024L
private const val MIB = KIB * 1024L

/** A human-readable size, e.g. `0 Б`, `12,3 КБ`, `45,6 МБ`. */
fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 Б"
    return when {
        bytes < KIB -> "$bytes Б"
        bytes < MIB -> "${oneDecimal(bytes.toDouble() / KIB)} КБ"
        else -> "${oneDecimal(bytes.toDouble() / MIB)} МБ"
    }
}

private fun oneDecimal(value: Double): String =
    String.format(Locale.US, "%.1f", value).replace('.', ',')
