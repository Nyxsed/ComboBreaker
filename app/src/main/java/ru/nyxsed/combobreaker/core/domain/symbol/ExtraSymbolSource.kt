package ru.nyxsed.combobreaker.core.domain.symbol

import java.io.File

/** A picture of a symbol that Mana Font does not have. */
data class ExtraSymbol(
    /** A local SVG file. */
    val file: File,
    /** What the symbol means, in English. */
    val description: String,
)

/**
 * Pictures of symbols missing in the font. Entirely optional: text with such a notation is fully
 * readable without them, as written.
 */
interface ExtraSymbolSource {
    /**
     * The picture of [key] (a notation such as `{HW}`), from the device or else from the network;
     * `null` if there is none or it cannot be loaded now. Never throws (except cancellation).
     */
    suspend fun load(key: String): ExtraSymbol?

    /** Reports that the picture of [key] cannot be displayed, so it is dropped. */
    suspend fun discard(key: String)
}
