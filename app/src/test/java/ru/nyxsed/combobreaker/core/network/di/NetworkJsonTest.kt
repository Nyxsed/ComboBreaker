package ru.nyxsed.combobreaker.core.network.di

import kotlinx.serialization.Serializable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NetworkJsonTest {

    @Serializable
    private data class Dto(val id: String, val name: String? = null, val count: Int = 0)

    @Test
    fun `unknown fields from external API are ignored`() {
        val result = NetworkJson.decodeFromString<Dto>(
            """{"id":"a1","name":"Sol Ring","newServerField":{"x":1}}""",
        )

        assertEquals(Dto(id = "a1", name = "Sol Ring"), result)
    }

    @Test
    fun `null for non-nullable field with default falls back to default`() {
        val result = NetworkJson.decodeFromString<Dto>("""{"id":"a1","count":null}""")

        assertEquals(0, result.count)
    }

    @Test
    fun `nulls are not written when encoding`() {
        val encoded = NetworkJson.encodeToString(Dto.serializer(), Dto(id = "a1"))

        assertEquals("""{"id":"a1"}""", encoded)
        assertNull(NetworkJson.decodeFromString<Dto>(encoded).name)
    }
}
