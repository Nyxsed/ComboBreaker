package ru.nyxsed.combobreaker.core.domain.integration

import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.model.Combo
import ru.nyxsed.combobreaker.core.model.ComboCategory

/**
 * A combo database. Screens and use cases know only this contract; another database is another
 * implementation bound in DI.
 */
interface ComboProvider {
    /** Name shown to credit the source of the data. */
    val providerName: String

    /** Website of the source, linked wherever its data is shown. */
    val websiteUrl: String

    suspend fun findCombos(query: ComboQuery): AppResult<ComboProviderResult>
}

/** The deck to search combos in. Sideboard and other non-deck sections are not part of it. */
data class ComboQuery(
    val commanders: List<ComboQueryCard>,
    val main: List<ComboQueryCard>,
) {
    val isEmpty: Boolean get() = commanders.isEmpty() && main.isEmpty()
}

data class ComboQueryCard(val name: String, val quantity: Int)

data class ComboProviderResult(
    /** Results in the provider's order, each with its category. */
    val entries: List<ComboProviderEntry>,
    val totalAvailable: Int? = null,
    /** Why only a part of the results was loaded; `null` if everything was loaded. */
    val incompleteReason: IncompleteReason? = null,
)

data class ComboProviderEntry(val category: ComboCategory, val combo: Combo)

sealed interface IncompleteReason {
    /** The result is larger than the app is willing to download. */
    data object TooManyResults : IncompleteReason

    /** A later part of the result could not be loaded. */
    data class Failed(val error: AppError) : IncompleteReason
}
