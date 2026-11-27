package ru.nyxsed.combobreaker.core.designsystem

import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nyxsed.combobreaker.core.designsystem.theme.AppThemeTokens
import ru.nyxsed.combobreaker.core.designsystem.theme.appThemeTokens
import ru.nyxsed.combobreaker.core.designsystem.theme.toColorScheme
import ru.nyxsed.combobreaker.core.model.AppTheme
import kotlin.math.max
import kotlin.math.min

/** Every theme in its light and dark variant: readability by the WCAG contrast ratio. */
class ThemeTokensTest {

    private val variants = AppTheme.entries.flatMap { theme ->
        listOf(false, true).map { appThemeTokens(theme, it) }
    }

    private val AppThemeTokens.title get() = "$theme ${if (isDark) "dark" else "light"}"

    private fun contrast(first: Color, second: Color): Float {
        val a = first.luminance()
        val b = second.luminance()
        return (max(a, b) + 0.05f) / (min(a, b) + 0.05f)
    }

    private fun MutableList<String>.require(minimum: Float, name: String, foreground: Color, background: Color) {
        val ratio = contrast(foreground.compositeOver(background), background)
        if (ratio < minimum) add("$name: ${"%.2f".format(ratio)} < $minimum")
    }

    private fun check(rules: MutableList<String>.(AppThemeTokens) -> Unit) {
        val failures = variants.flatMap { tokens ->
            buildList { rules(tokens) }.map { "${tokens.title}: $it" }
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun `text is readable on every surface`() = check { tokens ->
        val c = tokens.colors
        val surfaces = mapOf(
            "background" to c.background,
            "surface" to c.surface,
            "surfaceVariant" to c.surfaceVariant,
            "surfaceElevated" to c.surfaceElevated,
            "cardBackground" to c.cardBackground,
            "selected" to c.selected,
        ) + tokens.effects.cardGradient.mapIndexed { index, color -> "cardGradient$index" to color }
        surfaces.forEach { (name, surface) ->
            require(4.5f, "textPrimary on $name", c.textPrimary, surface)
            require(4.5f, "textSecondary on $name", c.textSecondary, surface)
        }
        listOf("background", "surface", "surfaceElevated", "cardBackground", "cardGradient0").forEach { name ->
            require(4.5f, "primary on $name", c.primary, surfaces.getValue(name))
        }
        listOf(c.background, c.surface, c.cardBackground).forEach { surface ->
            require(4.5f, "error", c.error, surface)
            require(4.5f, "tertiary", c.tertiary, surface)
            require(4.5f, "secondary", c.secondary, surface)
            require(3f, "success", c.success, surface)
            require(3f, "warning", c.warning, surface)
        }
    }

    @Test
    fun `content is readable on every filled element`() = check { tokens ->
        val c = tokens.colors
        require(4.5f, "action", c.onAction, c.action)
        require(4.5f, "primary", c.onPrimary, c.primary)
        require(4.5f, "primaryContainer", c.onPrimaryContainer, c.primaryContainer)
        require(4.5f, "secondary", c.onSecondary, c.secondary)
        require(4.5f, "secondaryContainer", c.onSecondaryContainer, c.secondaryContainer)
        require(4.5f, "tertiary", c.onTertiary, c.tertiary)
        require(4.5f, "tertiaryContainer", c.onTertiaryContainer, c.tertiaryContainer)
        require(4.5f, "selected", c.onSelected, c.selected)
        require(4.5f, "warningContainer", c.onWarningContainer, c.warningContainer)
        require(4.5f, "error", c.onError, c.error)
        require(4.5f, "errorContainer", c.onErrorContainer, c.errorContainer)
    }

    @Test
    fun `chosen and focused marks stand out from the page`() = check { tokens ->
        require(3f, "selectedBorder", tokens.effects.selectedBorder, tokens.colors.background)
        require(3f, "focusBorder", tokens.effects.focusBorder, tokens.colors.background)
    }

    @Test
    fun `disabled content is fainter than secondary text but visible`() = check { tokens ->
        val c = tokens.colors
        require(2.4f, "textDisabled", c.textDisabled, c.surface)
        if (contrast(c.textDisabled, c.surface) >= contrast(c.textSecondary, c.surface)) {
            add("textDisabled is not fainter than textSecondary")
        }
    }

    @Test
    fun `the deck title stays readable over any art`() = check { tokens ->
        // The two extremes a picture behind the title can have.
        listOf(Color.White, Color.Black).forEach { art ->
            val behind = art.copy(alpha = tokens.effects.headerArtAlpha).compositeOver(tokens.colors.background)
            tokens.effects.headerOverlay.forEachIndexed { index, overlay ->
                val surface = overlay.compositeOver(behind)
                require(4.5f, "textPrimary over art, stop $index", tokens.colors.textPrimary, surface)
                require(4.5f, "textSecondary over art, stop $index", tokens.colors.textSecondary, surface)
            }
        }
    }

    @Test
    fun `every variant has its own colors and no Material default is left`() {
        assertEquals(6, variants.map { it.colors }.toSet().size)
        variants.forEach { tokens ->
            val scheme = tokens.colors.toColorScheme(tokens.isDark, tokens.effects.scrim)
            assertEquals(tokens.title, tokens.colors.primary, scheme.primary)
            assertEquals(tokens.title, tokens.colors.background, scheme.surface)
            assertEquals(tokens.title, tokens.colors.cardBackground, scheme.surfaceContainerLow)
            assertEquals(tokens.title, tokens.colors.surfaceElevated, scheme.surfaceContainerHigh)
            assertEquals(tokens.title, tokens.colors.surfaceVariant, scheme.surfaceContainerHighest)
            assertEquals(tokens.title, tokens.colors.border, scheme.outline)
        }
    }

    @Test
    fun `only the dark cyberpunk glows`() {
        variants.forEach { tokens ->
            if (tokens.theme == AppTheme.CYBERPUNK && tokens.isDark) {
                assertNotNull(tokens.effects.glow)
            } else {
                assertNull(tokens.title, tokens.effects.glow)
            }
        }
    }

    @Test
    fun `themes differ in shapes, ornament and heading type, not only in color`() {
        val dark = AppTheme.entries.map { appThemeTokens(it, isDark = true) }
        assertEquals(3, dark.map { it.shapes }.toSet().size)
        assertEquals(3, dark.map { it.ornament }.toSet().size)
        assertEquals(3, dark.map { it.typography.material.titleLarge }.toSet().size)
        // The text about cards is the same readable type everywhere.
        assertEquals(1, dark.map { it.typography.material.bodyLarge }.toSet().size)
        assertEquals(1, dark.map { it.typography.material.bodyMedium }.toSet().size)
        assertTrue(appThemeTokens(AppTheme.CYBERPUNK, true).shapes.card is CutCornerShape)
        assertTrue(appThemeTokens(AppTheme.MOXFIELD, true).shapes.card is RoundedCornerShape)
    }

    @Test
    fun `stardust is only round and upright`() {
        val tokens = appThemeTokens(AppTheme.STARDUST, isDark = true)
        val shapes = with(tokens.shapes) {
            listOf(card, button, field, chip, badge, indicator) +
                with(material) { listOf(extraSmall, small, medium, large, extraLarge) }
        }
        shapes.forEach { shape ->
            assertTrue(shape is RoundedCornerShape)
            assertEquals("all four corners alike", 1, setOf(shape.topStart, shape.topEnd, shape.bottomEnd, shape.bottomStart).size)
        }
        val headings = with(tokens.typography) {
            listOf(sectionTitle, technicalLabel, material.titleLarge, material.headlineSmall, material.titleMedium)
        }
        assertTrue(headings.none { it.fontStyle == FontStyle.Italic })
    }

    @Test
    fun `in cyberpunk yellow leads and the red has no orange in it`() {
        val dark = appThemeTokens(AppTheme.CYBERPUNK, isDark = true)
        val yellow = dark.colors.action
        assertEquals(yellow, dark.colors.primary)
        assertEquals(yellow, dark.colors.accent)
        assertEquals(yellow, dark.effects.selectedBorder)
        listOf(false, true).map { appThemeTokens(AppTheme.CYBERPUNK, it).colors }.forEach { colors ->
            listOf(colors.error, colors.tertiary).forEach { red ->
                // Orange is a red with more green than blue.
                assertTrue("$red", red.blue > red.green)
                assertTrue("$red", red.red > 0.7f && red.green < 0.15f)
            }
        }
    }
}
