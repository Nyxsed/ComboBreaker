package ru.nyxsed.combobreaker.feature.sideboardassistant

import org.junit.Assert.assertEquals
import org.junit.Test
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.RequestParameters
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.CardRefNames
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.DeckSnapshotFactory

class CardRefNamesTest {

    private val names = CardRefNames(
        DeckSnapshotFactory.request(
            AssistantFixtures.snapshot,
            RequestParameters(opponentDecklist = "4 Counterspell"),
        ),
    )

    @Test
    fun `references in a text become card names`() {
        assertEquals(
            "Bring Pyroblast against Counterspell, keep Lava Spike.",
            names.apply("Bring SB_002 against OPP_001, keep MB_001."),
        )
        assertEquals("Pyroblast/[Lava Spike]-й", names.apply("SB_002/[MB_001]-й"))
    }

    @Test
    fun `a name next to its reference is not repeated`() {
        assertEquals("Lava Spike and Pyroblast", names.apply("Lava Spike (MB_001) and SB_002 (Pyroblast)"))
    }

    @Test
    fun `unknown references and other text stay`() {
        val text = "MB_099, XMB_001 and MB_0010 are not cards of the deck."
        assertEquals(text, names.apply(text))
    }
}
