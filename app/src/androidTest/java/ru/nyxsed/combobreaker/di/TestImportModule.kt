package ru.nyxsed.combobreaker.di

import dagger.Module
import dagger.Provides
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import dagger.multibindings.IntoSet
import ru.nyxsed.combobreaker.core.data.di.ImportModule
import ru.nyxsed.combobreaker.core.data.importer.moxfield.MoxfieldDeckImportSource
import ru.nyxsed.combobreaker.core.data.importer.text.TextDeckImportSource
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.DeckImportSource
import ru.nyxsed.combobreaker.core.domain.integration.ImportInputKind
import ru.nyxsed.combobreaker.core.domain.integration.ImportedCardData
import ru.nyxsed.combobreaker.core.domain.integration.ImportedDeck
import ru.nyxsed.combobreaker.core.domain.integration.ImportedDeckCard
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.DeckSource
import ru.nyxsed.combobreaker.core.model.DeckSourceType

/** UI tests never call Moxfield: its links are answered here, and read like the real ones. */
class TestLinkImportSource : DeckImportSource {
    override val type = DeckSourceType.MOXFIELD
    override val kind = ImportInputKind.LINK

    override fun canHandle(input: String): Boolean = externalDeckId(input) != null

    override fun externalDeckId(input: String): String? = MoxfieldDeckImportSource.parseDeckId(input)

    override suspend fun import(input: String): AppResult<ImportedDeck> {
        val id = checkNotNull(externalDeckId(input))
        return AppResult.Success(
            ImportedDeck(
                source = DeckSource(type, externalUrl = input, externalId = id),
                cards = listOf(
                    ImportedDeckCard(
                        cardName = "Linked Elf",
                        quantity = 4,
                        board = DeckBoard.MAIN,
                        cardData = ImportedCardData(typeLine = "Creature — Elf"),
                    ),
                ),
                providedBoards = DeckBoard.entries.toSet(),
                name = "Deck $id",
                format = DeckFormat.PAUPER,
            ),
        )
    }
}

@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [ImportModule::class])
object TestImportModule {

    @Provides
    @IntoSet
    fun provideTextSource(source: TextDeckImportSource): DeckImportSource = source

    @Provides
    @IntoSet
    fun provideLinkSource(): DeckImportSource = TestLinkImportSource()
}
