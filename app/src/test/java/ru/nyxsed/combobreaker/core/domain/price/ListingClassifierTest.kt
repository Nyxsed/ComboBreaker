package ru.nyxsed.combobreaker.core.domain.price

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nyxsed.combobreaker.core.model.CardSet

/**
 * The texts are lines of real offers and lots of TOPTrade for Field of the Dead, whose printings
 * (Scryfall) are in the sets below.
 */
class ListingClassifierTest {

    private val m20 = CardSet("m20", "Core Set 2020")
    private val pm20 = CardSet("pm20", "Core Set 2020 Promos")
    private val slc = CardSet("slc", "Secret Lair Countdown")
    private val spg = CardSet("spg", "Special Guests")
    private val classifier = ListingClassifier(listOf(slc, spg, CardSet("sld", "Secret Lair Drop"), pm20, m20))

    private fun set(text: String) = classifier.classify(text).set
    private fun foil(text: String) = classifier.classify(text).isFoil

    @Test
    fun `the order of the parts does not matter`() {
        assertEquals(m20, set("\t1 Field of the Dead 1400 M20 RU NM"))
        assertEquals(m20, set("\t2    Field of the Dead    Поле Мертвецов        M20    1300"))
        assertEquals(m20, set("\t1 Поле Мертвецов 1240 ru nm m20"))
        assertEquals(m20, set("\t1x RU m20 Field of the Dead 2804р. SP"))
    }

    @Test
    fun `punctuation and markup around the code are skipped`() {
        assertEquals(m20, set("\t1 Field of the Dead 1300 (M20,RU,NM);"))
        assertEquals(m20, set("\tПоле Мертвецов / Field of the Dead (M20, #247) RU (l/r) - 1200"))
        assertEquals(m20, set("1 <b style='color:#777777'>Поле Мертвецов</b> (M20, 247, ru, NM) "))
        assertEquals(m20, set("Field of the Dead [M20#247]"))
    }

    @Test
    fun `a set is told from a promo set whose code contains it`() {
        assertEquals(pm20, set("\t\t\tField of the Dead\t\t(PM20)\t\tпромо-вилка\t\tRU\t1200\t247"))
        assertEquals(pm20, set("1 Поле Мертвецов (SP, pm20-247p)"))
        assertEquals(m20, set("4 Поле Мертвецов (SP, m20-247)"))
    }

    @Test
    fun `codes written with a number and a language are found`() {
        assertEquals(slc, set("Field of the Dead (SLC 0006 Borderless NM)"))
        assertEquals(slc, set("2 Field of the Dead (SLC 6 EN) "))
        assertEquals(spg, set("Field of the dead spg 0028"))
        assertEquals(spg, set("Field of the Dead Spg mkm 3000"))
    }

    @Test
    fun `a code of a set the card was not printed in is not a set of it`() {
        // "mkm" is a real set, but not one of Field of the Dead's printings.
        assertNull(classifier.classify("Field of the Dead mkm 3000").set)
    }

    @Test
    fun `no set or several different ones is no set`() {
        assertNull(set("\t1x Field of the Dead RUS - 1250"))
        assertNull(set("4 Field of the Dead 1400 RUS NM"))
        assertNull(set("Field of the Dead M20 or SLC"))
    }

    @Test
    fun `the same set named twice is that set`() {
        assertEquals(m20, set("Field of the Dead M20 (m20, 247)"))
    }

    @Test
    fun `foil is told in the words of the sellers`() {
        assertTrue(foil("1 Поле Мертвецов (M20, 247, ru, Foil, NM) 3999 !есть скидка!"))
        assertTrue(foil("\t1x [RU] FOIL PRE Поле Мертвецов // Field of the Dead 2000 M20"))
        assertTrue(foil("Поле Мертвецов фойл m20"))
        assertTrue(foil("Поле Мертвецов фоил m20"))
        assertTrue(foil("Поле Мертвецов в фольге"))
    }

    @Test
    fun `a card without the word is not foil`() {
        assertFalse(foil("\t1 Field of the Dead 1400 M20 RU NM"))
        assertFalse(foil("\t2x Поле Мертвецов (M20) (NM) (RU) - 1300"))
    }

    @Test
    fun `a negation of foil is not foil`() {
        assertFalse(foil("Field of the Dead m20 non-foil"))
        assertFalse(foil("Field of the Dead m20 nonfoil"))
        assertFalse(foil("Field of the Dead m20 no foil"))
        assertFalse(foil("Поле Мертвецов m20 не фойл"))
        assertFalse(foil("Поле Мертвецов m20 нефойл"))
    }

    @Test
    fun `a word that ends in no is not a negation`() {
        assertTrue(foil("Field of the Dead m20 mono foil"))
    }

    @Test
    fun `without the sets a code is told by its shape`() {
        val guessing = ListingClassifier.guessing("Field of the Dead")
        fun code(text: String) = guessing.classify(text).set?.code

        assertEquals("m20", code("1 Field of the Dead 1400 M20 RU NM"))
        assertEquals("slc", code("2 Field of the Dead (SLC 6 EN) "))
        assertEquals("pm20", code("1 Поле Мертвецов (SP, pm20-247p)"))
        assertEquals("2xm", code("Field of the Dead 2XM foil"))
    }

    @Test
    fun `words, prices and quantities are not guessed as codes`() {
        val guessing = ListingClassifier.guessing("Sol Ring")
        fun code(text: String) = guessing.classify(text).set?.code

        assertNull(code("10x Sol Ring ENG NM 100 50р"))
        assertNull(code("[RUS] PRE Sol Ring 1200 rub"))
        assertNull(code("Sol Ring C21 or CMR"))
    }

    @Test
    fun `case and no-break spaces do not matter`() {
        assertEquals(m20, set("1  Field of the Dead M20  RU"))
        assertTrue(foil("FOIL M20"))
    }
}
