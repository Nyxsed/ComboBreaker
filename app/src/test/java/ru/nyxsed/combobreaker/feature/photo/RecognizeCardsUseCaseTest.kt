package ru.nyxsed.combobreaker.feature.photo

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.integration.PrintingRef
import ru.nyxsed.combobreaker.testutil.FakeCardDataSource

/** How a photo becomes card names: by title first, by the set line second. */
class RecognizeCardsUseCaseTest {

    private val cards = FakeCardDataSource()

    private class Reader(private val photo: PhotoText?) : PhotoTextReader {
        override suspend fun read(uri: String): PhotoText? = photo
    }

    private fun useCase(photo: PhotoText?) = RecognizeCardsUseCase(Reader(photo), cards)

    private fun line(text: String, y: Float, height: Float = 20f) = TextLine(text, 100f, y, height)

    /** A card seen on its own, with the set line at its bottom. */
    private fun card(title: String, setLine: String, number: String) = PhotoText(
        600,
        1000,
        listOf(
            line(title, 100f),
            line(setLine, 700f, height = 8f),
            line(number, 692f, height = 8f),
        ),
    )

    @Test
    fun `a card is found by its title, the set line below it is not used then`() = runBlocking {
        cards.add("Sol Ring", setCode = "CMM", collectorNumber = "400")
        cards.add("Lightning Bolt", setCode = "CMM", collectorNumber = "100")

        val result = useCase(card("Sol Ring", "CMM • EN", "100")).deck("photo")

        assertEquals(listOf(RecognizedCard("Sol Ring", 1)), (result as PhotoResult.Success).value.cards)
        assertEquals(1, cards.lookups.size)
        assertEquals(0, cards.printingLookups.size)
    }

    @Test
    fun `a title that names no card is replaced by the card of its set line`() = runBlocking {
        cards.add("Sol Ring", setCode = "CMM", collectorNumber = "400")

        val result = useCase(card("Sob Riag", "CMM • EN", "400")).deck("photo")

        val deck = (result as PhotoResult.Success).value
        assertEquals(listOf(RecognizedCard("Sol Ring", 1)), deck.cards)
        assertEquals(emptyList<String>(), deck.notFound)
        assertEquals(listOf(PrintingRef("CMM", "400")), cards.printingLookups.single())
    }

    @Test
    fun `a card neither by title nor by set line is named as read`() = runBlocking {
        cards.add("Sol Ring", setCode = "CMM", collectorNumber = "400")

        val photo = PhotoText(
            600,
            2000,
            card("Sob Riag", "CMM • EN", "400").lines +
                listOf(
                    line("Zzz Unknown", 1000f),
                    line("XXX • EN", 1600f, height = 8f),
                    line("999", 1592f, height = 8f),
                ),
        )
        val result = useCase(photo).deck("photo")

        val deck = (result as PhotoResult.Success).value
        assertEquals(listOf(RecognizedCard("Sol Ring", 1)), deck.cards)
        assertEquals(listOf("Zzz Unknown"), deck.notFound)
    }

    @Test
    fun `a deck list keeps the quantity written before the name`() = runBlocking {
        cards.add("Sol Ring", setCode = "CMM", collectorNumber = "400")
        cards.add("Lightning Bolt", setCode = "CMM", collectorNumber = "100")
        val photo = PhotoText(
            600,
            1000,
            listOf(
                line("4 Sol Ring", 100f),
                line("2 Lightning Bolt", 140f),
            ),
        )

        val result = useCase(photo).deck("photo")

        assertEquals(
            listOf(RecognizedCard("Sol Ring", 4), RecognizedCard("Lightning Bolt", 2)),
            (result as PhotoResult.Success).value.cards,
        )
    }

    @Test
    fun `the card closest to the center of the photo is the one searched for`() = runBlocking {
        cards.add("Sol Ring", setCode = "CMM", collectorNumber = "400")
        val bolt = cards.add("Lightning Bolt", setCode = "CMM", collectorNumber = "100")
        val photo = PhotoText(
            1000,
            1000,
            listOf(
                line("Sol Ring", 100f),
                line("Lightning Bolt", 500f),
            ),
        )

        val result = useCase(photo).centralCard("photo")

        assertEquals(bolt.id, (result as PhotoResult.Success).value)
    }

    @Test
    fun `a picture that cannot be read, one without cards and a failure of Scryfall are told apart`() = runBlocking {
        assertEquals(PhotoResult.Failure(PhotoError.UnreadablePhoto), useCase(null).deck("photo"))
        assertEquals(PhotoResult.Failure(PhotoError.NoCard), useCase(PhotoText(600, 1000, emptyList())).deck("photo"))

        cards.failure = AppError.Remote(503)
        val failed = useCase(card("Sol Ring", "CMM • EN", "400")).centralCard("photo")
        assertEquals(PhotoResult.Failure(PhotoError.Data(AppError.Remote(503))), failed)
    }
}
