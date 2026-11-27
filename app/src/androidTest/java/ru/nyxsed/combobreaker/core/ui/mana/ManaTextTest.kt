package ru.nyxsed.combobreaker.core.ui.mana

import android.graphics.Paint
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.width
import androidx.core.content.res.ResourcesCompat
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.domain.symbol.ExtraSymbol
import ru.nyxsed.combobreaker.core.domain.symbol.ExtraSymbolSource
import ru.nyxsed.combobreaker.core.domain.symbol.ManaFontGlyphs
import java.io.File
import java.util.Collections

/** Rendering of [ManaText] and [ManaCost] on a device, without any network. */
class ManaTextTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private class FakeExtras(private val pictures: Map<String, File>) : ExtraSymbolSource {
        val asked: MutableList<String> = Collections.synchronizedList(mutableListOf<String>())
        val discarded: MutableList<String> = Collections.synchronizedList(mutableListOf<String>())

        override suspend fun load(key: String): ExtraSymbol? {
            asked += key
            return pictures[key]?.let { ExtraSymbol(it, "test") }
        }

        override suspend fun discard(key: String) {
            discarded += key
        }
    }

    private fun svgFile(name: String, content: String) = File(context.cacheDir, name).apply { writeText(content) }

    /** How many pixels of the node are close to [color]. */
    private fun pixelsOf(tag: String, color: Long): Int {
        val bitmap = composeRule.onNodeWithTag(tag).captureToImage().asAndroidBitmap()
        var count = 0
        for (x in 0 until bitmap.width) {
            for (y in 0 until bitmap.height) {
                val pixel = bitmap.getPixel(x, y)
                val close = listOf(16, 8, 0).all { shift ->
                    kotlin.math.abs((pixel shr shift and 0xFF) - (color.toInt() shr shift and 0xFF)) <= 6
                }
                if (close) count++
            }
        }
        return count
    }

    @Test
    fun theFontInTheAppHasEveryCharacterOfTheTable() {
        val paint = Paint().apply { typeface = ResourcesCompat.getFont(context, R.font.mana) }

        val missing = ManaFontGlyphs.byName.filterValues { !paint.hasGlyph(it.toString()) }

        assertEquals(emptyMap<String, Char>(), missing)
    }

    @Test
    fun textKeepsItsNotationsAndSymbolsAreDrawnAsColoredCircles() {
        val text = "Add {G}{G}. Pay {2}{U}."
        composeRule.setContent {
            ManaText(
                text,
                style = TextStyle(fontSize = 24.sp, color = Color.Black),
                modifier = Modifier.background(Color.White).testTag("text"),
            )
        }

        // Found, read and copied as written.
        composeRule.onNodeWithText(text).assertIsDisplayed()
        assertTrue("green circles", pixelsOf("text", GREEN) > 100)
        assertTrue("a blue circle", pixelsOf("text", BLUE) > 50)
        assertEquals(0, pixelsOf("text", RED))
    }

    @Test
    fun symbolsScaleWithTheTextAndDoNotMakeLinesHigher() {
        composeRule.setContent {
            Column(Modifier.background(Color.White)) {
                listOf(12, 20, 32).forEach { size ->
                    val style = TextStyle(fontSize = size.sp, lineHeight = (size * 1.4f).sp, color = Color.Black)
                    Text("Add GG", style = style, modifier = Modifier.testTag("plain$size"))
                    ManaText("Add {G}{G}", style = style, modifier = Modifier.testTag("mana$size"))
                }
            }
        }

        val pixels = listOf(12, 20, 32).map { size ->
            val plain = composeRule.onNodeWithTag("plain$size").getUnclippedBoundsInRoot()
            val mana = composeRule.onNodeWithTag("mana$size").getUnclippedBoundsInRoot()
            assertEquals("line height at $size sp", plain.height.value, mana.height.value, 1f)
            pixelsOf("mana$size", GREEN)
        }

        // The area of a circle grows about with the square of the font size.
        assertTrue("$pixels", pixels[1] > pixels[0] * 1.8 && pixels[2] > pixels[1] * 1.8)
    }

    @Test
    fun hybridPhyrexianAndFontCharactersAreDrawn() {
        composeRule.setContent {
            Column(Modifier.background(Color.White)) {
                ManaText("{W/U}", style = TextStyle(fontSize = 40.sp), modifier = Modifier.testTag("hybrid"))
                ManaText("{R/P}", style = TextStyle(fontSize = 40.sp), modifier = Modifier.testTag("phyrexian"))
                ManaText(
                    "Chaos {CHAOS} {flashback}",
                    style = TextStyle(fontSize = 32.sp, color = Color.Black),
                    modifier = Modifier.testTag("plainSymbols"),
                )
            }
        }

        assertTrue(pixelsOf("hybrid", HALF_WHITE) > 100)
        assertTrue(pixelsOf("hybrid", HALF_BLUE) > 100)
        assertTrue(pixelsOf("phyrexian", RED) > 100)
        // Characters of the font: the notation is what accessibility services get.
        composeRule.onNodeWithContentDescription("Chaos {CHAOS} {flashback}").assertIsDisplayed()
    }

    @Test
    fun manaCostIsACompactRowOfEqualSymbols() {
        composeRule.setContent {
            Column(Modifier.background(Color.White)) {
                ManaCost("{G}", modifier = Modifier.testTag("one"), symbolSize = 24.sp)
                ManaCost("{4}{G}{W/U}{R/P}", modifier = Modifier.testTag("four"), symbolSize = 24.sp)
                ManaCost("{4}{G} // {G}", modifier = Modifier.testTag("split"), symbolSize = 24.sp)
            }
        }

        val one = composeRule.onNodeWithTag("one").getUnclippedBoundsInRoot()
        val four = composeRule.onNodeWithTag("four").getUnclippedBoundsInRoot()
        assertEquals(one.height.value, four.height.value, 1f)
        // Four symbols and three gaps of 2 dp.
        assertEquals(one.width.value * 4 + 6, four.width.value, 2f)
        composeRule.onNodeWithContentDescription("{4}{G} // {G}").assertIsDisplayed()
    }

    @Test
    fun unknownNotationStaysTextWhenThereIsNoPicture() {
        val extras = FakeExtras(emptyMap())
        composeRule.setContent {
            CompositionLocalProvider(LocalExtraSymbolSource provides extras) {
                ManaText("Pay {HW} or {not-a-symbol}.")
            }
        }

        composeRule.onNodeWithText("Pay {HW} or {not-a-symbol}.").assertIsDisplayed()
        composeRule.waitForIdle()
        // Only what could be a game symbol is looked up.
        assertEquals(listOf("{HW}"), extras.asked.toList())
    }

    @Test
    fun aTextWithKnownSymbolsAsksForNothing() {
        val extras = FakeExtras(emptyMap())
        composeRule.setContent {
            CompositionLocalProvider(LocalExtraSymbolSource provides extras) { ManaText("{T}: Add {G}.") }
        }

        composeRule.waitForIdle()
        assertTrue(extras.asked.isEmpty())
    }

    @Test
    fun anExtraSymbolIsShownFromItsSvgFile() {
        val picture = svgFile(
            "extra.svg",
            "<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 10 10'>" +
                "<rect width='10' height='10' fill='#FF00FF'/></svg>",
        )
        composeRule.setContent {
            CompositionLocalProvider(LocalExtraSymbolSource provides FakeExtras(mapOf("{HW}" to picture))) {
                ManaText(
                    "Pay {HW}.",
                    style = TextStyle(fontSize = 32.sp, color = Color.Black),
                    modifier = Modifier.background(Color.White).testTag("text"),
                )
            }
        }

        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithTag(ManaTestTags.extra("{HW}"), useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty() && pixelsOf("text", MAGENTA) > 100
        }
    }

    /** Like typing in the matchup editor: the preview's text gets one notation after another. */
    @Test
    fun picturesStayWhenTheTextGetsMoreExtraSymbols() {
        val picture = svgFile(
            "typed.svg",
            "<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 10 10'><rect width='10' height='10'/></svg>",
        )
        val extras = FakeExtras(mapOf("{HW}" to picture, "{HR}" to picture))
        val text = mutableStateOf("Pay {HW}")
        composeRule.setContent {
            CompositionLocalProvider(LocalExtraSymbolSource provides extras) { ManaText(text.value) }
        }
        fun shown(notation: String) = composeRule
            .onAllNodesWithTag(ManaTestTags.extra(notation), useUnmergedTree = true)
            .fetchSemanticsNodes().isNotEmpty()
        composeRule.waitUntil(5_000) { shown("{HW}") }

        text.value = "Pay {HW} or {HR}"

        composeRule.waitUntil(5_000) { shown("{HW}") && shown("{HR}") }
        text.value = "Pay {HR}"
        composeRule.waitForIdle()
        text.value = "Pay {HR} or {HW} again"
        composeRule.waitUntil(5_000) { shown("{HW}") && shown("{HR}") }
    }

    @Test
    fun aBrokenSvgBringsTheNotationBack() {
        val extras = FakeExtras(mapOf("{HW}" to svgFile("broken.svg", "<svg this is not xml")))
        composeRule.setContent {
            CompositionLocalProvider(LocalExtraSymbolSource provides extras) { ManaText("Pay {HW}.") }
        }

        composeRule.waitUntil(5_000) { extras.discarded.toList() == listOf("{HW}") }
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithTag(ManaTestTags.extra("{HW}"), useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty()
        }
        composeRule.onNodeWithText("Pay {HW}.").assertIsDisplayed()
    }

    private companion object {
        const val GREEN = 0xFF93B483
        const val BLUE = 0xFFB5CDE3
        const val RED = 0xFFDB8664
        const val HALF_WHITE = 0xFFFDFBCE
        const val HALF_BLUE = 0xFFBCDAF7
        const val MAGENTA = 0xFFFF00FF
    }
}
