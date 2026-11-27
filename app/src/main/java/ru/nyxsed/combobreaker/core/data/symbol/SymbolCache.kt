package ru.nyxsed.combobreaker.core.data.symbol

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Files of the extra symbols: the symbol list and one SVG per symbol, named after the symbol.
 * They live in the app's files (not in its cache), so a symbol seen once stays available offline.
 * All methods block and treat a failing storage as an empty one.
 */
class SymbolCache(private val directory: File) {

    /** The stored picture of [key], e.g. `{HW}`. */
    fun svg(key: String): File? = svgFile(key).takeIf { it.isFile && it.length() > 0 }

    fun putSvg(key: String, content: ByteArray): File? = svgFile(key).takeIf { write(it, content) }

    fun removeSvg(key: String) {
        svgFile(key).delete()
    }

    /** The stored symbol list and when it was stored. */
    fun list(): StoredList? {
        val file = File(directory, LIST_FILE)
        return try {
            if (file.isFile) StoredList(file.readText(), file.lastModified()) else null
        } catch (_: IOException) {
            null
        }
    }

    fun putList(content: String) {
        write(File(directory, LIST_FILE), content.toByteArray())
    }

    data class StoredList(val content: String, val storedAtMillis: Long)

    /** Hex of the symbol: any notation, also with `/`, gives a safe and unique file name. */
    private fun svgFile(key: String) =
        File(directory, key.toByteArray().joinToString("") { "%02x".format(it) } + ".svg")

    /** Written aside and then moved, so a broken write never leaves a half of a file. */
    private fun write(target: File, content: ByteArray): Boolean = try {
        directory.mkdirs()
        val temporary = File(directory, target.name + ".tmp")
        temporary.writeBytes(content)
        Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        true
    } catch (_: IOException) {
        false
    }

    private companion object {
        const val LIST_FILE = "symbology.json"
    }
}
