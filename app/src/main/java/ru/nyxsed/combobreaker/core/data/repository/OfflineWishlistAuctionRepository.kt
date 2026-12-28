package ru.nyxsed.combobreaker.core.data.repository

import androidx.room.withTransaction
import ru.nyxsed.combobreaker.core.data.error.localCall
import ru.nyxsed.combobreaker.core.database.ComboBreakerDatabase
import ru.nyxsed.combobreaker.core.database.entity.WishlistSeenAuctionEntity
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.repository.SeenAuctionMatch
import ru.nyxsed.combobreaker.core.domain.repository.WishlistAuctionRepository
import javax.inject.Inject

/** [WishlistAuctionRepository] kept in the local Room database. */
class OfflineWishlistAuctionRepository @Inject constructor(
    private val db: ComboBreakerDatabase,
) : WishlistAuctionRepository {

    private val dao = db.wishlistSeenAuctionDao()

    override suspend fun seen(): AppResult<List<SeenAuctionMatch>> = localCall {
        dao.all().map { SeenAuctionMatch(it.auctionId, it.cardKey, it.seenAt) }
    }

    override suspend fun replaceSeen(matches: List<SeenAuctionMatch>): AppResult<Unit> = localCall<Unit> {
        db.withTransaction {
            dao.clear()
            if (matches.isNotEmpty()) {
                dao.insertAll(
                    matches.map {
                        WishlistSeenAuctionEntity(
                            auctionId = it.auctionId,
                            cardKey = it.cardKey,
                            seenAt = it.seenAt,
                        )
                    },
                )
            }
        }
    }
}
