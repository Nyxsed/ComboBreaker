package ru.nyxsed.combobreaker.feature.sideboardassistant.domain.jobs

import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.ParseError
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.validator.PlanError
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMError

/** Why an API request gave no result. It is sent again only when the user asks. */
sealed interface GenerationFailure {
    data class Api(val error: LLMError) : GenerationFailure

    /** The service answered, but not with a result that can be read. */
    data class Unreadable(val error: ParseError) : GenerationFailure

    /** A discovery answer that does not belong to this request. */
    data class Rejected(val errors: List<PlanError>) : GenerationFailure

    /** The answer was read, but does not pass the checks, so it cannot be saved. */
    data object Invalid : GenerationFailure

    /** The result could not be read from or written to the database. */
    data class Storage(val error: AppError) : GenerationFailure
}
