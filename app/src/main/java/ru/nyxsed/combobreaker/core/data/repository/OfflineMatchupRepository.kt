package ru.nyxsed.combobreaker.core.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import ru.nyxsed.combobreaker.core.data.error.mapLocalErrors
import ru.nyxsed.combobreaker.core.data.mapper.toModel
import ru.nyxsed.combobreaker.core.database.dao.MatchupDao
import ru.nyxsed.combobreaker.core.domain.repository.MatchupRepository
import ru.nyxsed.combobreaker.core.model.Matchup
import ru.nyxsed.combobreaker.core.model.MatchupSideboardChange
import javax.inject.Inject

/** [MatchupRepository] working only with the local Room database. */
class OfflineMatchupRepository @Inject constructor(
    private val matchupDao: MatchupDao,
) : MatchupRepository {

    override fun observeMatchups(deckId: Long): Flow<List<Matchup>> =
        matchupDao.observeMatchups(deckId)
            .map { rows -> rows.map { it.toModel() } }
            .mapLocalErrors()

    override fun observeMatchup(matchupId: Long): Flow<Matchup?> =
        matchupDao.observeMatchup(matchupId)
            .map { it?.toModel() }
            .mapLocalErrors()

    override fun observeSideboardChanges(matchupId: Long): Flow<List<MatchupSideboardChange>> =
        matchupDao.observeSideboardChanges(matchupId)
            .map { rows -> rows.map { it.toModel() } }
            .mapLocalErrors()
}
