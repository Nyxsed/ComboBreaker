package ru.nyxsed.combobreaker.feature.photo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhotoPromptTest {

    @Test
    fun `cards are read, repeats are summed and blank names dropped`() {
        val answer = """{"cards":[{"name":"Thoughtseize","quantity":2},{"name":" ","quantity":1},
            |{"name":"thoughtseize","quantity":1},{"name":"Baleful\nStrix","quantity":0}]}""".trimMargin()

        assertEquals(
            listOf(RecognizedCard("Thoughtseize", 3), RecognizedCard("Baleful Strix", 1)),
            PhotoPrompt.parse(answer),
        )
    }

    @Test
    fun `another answer is not read`() {
        assertNull(PhotoPrompt.parse("I see two cards"))
        assertNull(PhotoPrompt.parse("""{"names":[]}"""))
    }
}
