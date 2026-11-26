package ru.nyxsed.combobreaker.core.data.mapper

import org.junit.Assert.assertEquals
import org.junit.Test
import ru.nyxsed.combobreaker.core.database.entity.DeckEntity
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.DeckSource
import ru.nyxsed.combobreaker.core.model.DeckSourceType
import ru.nyxsed.combobreaker.core.model.MtgColor
import java.time.Instant

class EntityMappersTest {

    @Test
    fun `color identity string round trip uses WUBRG order`() {
        val colors = setOf(MtgColor.GREEN, MtgColor.WHITE, MtgColor.BLUE)

        assertEquals("WUG", colors.toColorString())
        assertEquals(colors, "WUG".toColorSet())
    }

    @Test
    fun `color parsing ignores case and unknown symbols`() {
        assertEquals(setOf(MtgColor.BLACK, MtgColor.RED), "b?r".toColorSet())
        assertEquals(emptySet<MtgColor>(), "".toColorSet())
    }

    @Test
    fun `deck source survives entity round trip`() {
        val source = DeckSource(
            type = DeckSourceType.MOXFIELD,
            externalUrl = "https://example.org/deck",
            externalId = "abc",
            lastSyncedAt = Instant.ofEpochMilli(1_000),
        )
        val entity = DeckEntity(
            id = 7,
            name = "Deck",
            format = DeckFormat.LEGACY,
            source = source.toEmbedded(),
            createdAt = Instant.ofEpochMilli(1),
            updatedAt = Instant.ofEpochMilli(2),
        )

        val deck = entity.toModel()

        assertEquals(source, deck.source)
        assertEquals(DeckFormat.LEGACY, deck.format)
        assertEquals(7L, deck.id)
    }
}
