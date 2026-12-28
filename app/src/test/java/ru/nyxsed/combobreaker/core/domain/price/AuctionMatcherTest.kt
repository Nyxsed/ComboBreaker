package ru.nyxsed.combobreaker.core.domain.price

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nyxsed.combobreaker.core.model.ActiveAuctionLot

class AuctionMatcherTest {

    private fun lot(title: String) = ActiveAuctionLot(
        id = "1",
        title = title,
        url = "https://topdeck.ru/apps/toptrade/auctions/1",
        price = 500,
    )

    @Test
    fun `a lot starting with the card and its card metadata matches`() {
        assertTrue(lot("Leeching Sliver ENG FOIL Extended Art (SLD, #632)").matchesCard("Leeching Sliver"))
        assertTrue(lot("Mana Tithe — Strixhaven Mystical Archive (STA #71), JAP, FOIL, NM").matchesCard("Mana Tithe"))
        assertTrue(lot("Windfall SLD #2571 FOIL SHOWCASE").matchesCard("Windfall"))
        assertTrue(lot("Opt (M20, #1) NM").matchesCard("Opt"))
        assertTrue(lot("Sol Ring").matchesCard("Sol Ring"))
        assertTrue(lot("Atraxa, Praetors' Voice M20 NM").matchesCard("Atraxa, Praetors' Voice"))
    }

    @Test
    fun `a longer card name that only starts with ours does not match`() {
        assertFalse(lot("Island Sanctuary ENG NM").matchesCard("Island"))
        assertFalse(lot("Caves of Chaos Adventurer (CLB #1)").matchesCard("Caves of Chaos"))
        assertFalse(lot("Optical Optic (M20)").matchesCard("Opt"))
    }

    @Test
    fun `the front face of a two-faced card matches a lot named by the front face`() {
        assertTrue(lot("Fire (MH1 #1) NM").matchesCard("Fire // Ice"))
        assertTrue(lot("Fire // Ice (MH1 #1) NM").matchesCard("Fire // Ice"))
    }
}
