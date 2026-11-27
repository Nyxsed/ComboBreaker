package ru.nyxsed.combobreaker.core.domain.card

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nyxsed.combobreaker.core.model.Card

class CardIdentityTest {

    private fun identity(name: String, oracleId: String? = null, sourceKey: String? = null) =
        CardIdentity.of(Card(id = 1, name = name, oracleId = oracleId, sourceKey = sourceKey))

    private fun assertSame(a: CardIdentity, b: CardIdentity) {
        assertTrue(a.isSameCard(b))
        assertTrue(b.isSameCard(a))
    }

    private fun assertDifferent(a: CardIdentity, b: CardIdentity) {
        assertFalse(a.isSameCard(b))
        assertFalse(b.isSameCard(a))
    }

    @Test
    fun `names are compared without case, accents, apostrophe style and extra spaces`() {
        assertEquals(CardNames.normalize("lim-dul's vault"), CardNames.normalize("  Lim-D\u00FBl\u2019s   Vault "))
        assertEquals(CardNames.normalize("aether vial"), CardNames.normalize("\u00C6ther Vial"))
    }

    @Test
    fun `a double-faced card is found by its full name and by its front face`() {
        val full = identity("Fire // Ice")
        assertSame(full, identity("fire//ice"))
        assertSame(full, identity("Fire"))
        assertDifferent(full, identity("Ice"))
    }

    @Test
    fun `oracle id decides even if the names differ`() {
        assertSame(identity("Old name", oracleId = "ABC"), identity("New name", oracleId = "abc"))
        assertDifferent(identity("Twin", oracleId = "a"), identity("Twin", oracleId = "b"))
    }

    @Test
    fun `without oracle ids the identifier of the same source decides`() {
        assertSame(
            identity("English name", sourceKey = "moxfield:k"),
            identity("Printed name", oracleId = "o", sourceKey = "moxfield:k"),
        )
        assertDifferent(identity("Twin", sourceKey = "moxfield:a"), identity("Twin", sourceKey = "moxfield:b"))
    }

    @Test
    fun `identifiers of different sources are not comparable, so the name decides`() {
        assertSame(identity("Opt", sourceKey = "moxfield:a"), identity("opt", sourceKey = "other:a"))
        assertDifferent(identity("Opt", sourceKey = "moxfield:a"), identity("Ponder", sourceKey = "other:a"))
    }

    @Test
    fun `an entry known only by name matches an identified card`() {
        assertSame(identity("Opt", oracleId = "o", sourceKey = "moxfield:a"), identity("Opt"))
    }

    @Test
    fun `blank identifiers are ignored`() {
        assertSame(identity("Opt", oracleId = "", sourceKey = " "), identity("Opt", oracleId = "o", sourceKey = "moxfield:a"))
    }
}
