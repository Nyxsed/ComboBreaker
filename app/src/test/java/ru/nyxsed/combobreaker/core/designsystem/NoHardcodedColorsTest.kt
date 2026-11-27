package ru.nyxsed.combobreaker.core.designsystem

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Colors are written only in the theme package. Anywhere else a color of its own would not follow
 * the chosen theme.
 */
class NoHardcodedColorsTest {

    private val sources = File("src/main/java/ru/nyxsed/combobreaker")

    private val themePackage = "core/designsystem/theme/"

    // `Color.Transparent` and `Color.Unspecified` are not colors of their own.
    private val forbidden = listOf(
        Regex("""\bColor\(\s*0x"""),
        Regex("""\bColor\(\s*(red\s*=|\d)"""),
        Regex("""\bColor\.(Black|DarkGray|Gray|LightGray|White|Red|Green|Blue|Yellow|Cyan|Magenta)\b"""),
        Regex("""\bColor\.(hsl|hsv)\("""),
        Regex("""\b(parseColor|colorResource)\("""),
    )

    @Test
    fun `no composable writes a color past the design system`() {
        assertTrue("run from the app module", sources.isDirectory)
        val found = sources.walk()
            .filter { it.isFile && it.extension == "kt" }
            .filterNot { themePackage in it.invariantSeparatorsPath }
            .flatMap { file ->
                file.readLines().mapIndexedNotNull { index, line ->
                    if (forbidden.any { it.containsMatchIn(line) }) {
                        "${file.invariantSeparatorsPath}:${index + 1}: ${line.trim()}"
                    } else {
                        null
                    }
                }
            }
            .toList()
        assertTrue(found.joinToString("\n"), found.isEmpty())
    }
}
