package ru.nyxsed.combobreaker.core.data.repository

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import ru.nyxsed.combobreaker.core.data.error.localCall
import ru.nyxsed.combobreaker.core.data.error.mapLocalErrors
import ru.nyxsed.combobreaker.core.database.ComboBreakerDatabase
import ru.nyxsed.combobreaker.core.database.entity.WishlistItemEntity
import ru.nyxsed.combobreaker.core.database.entity.WishlistSourceEntity
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.repository.WishlistRepository
import ru.nyxsed.combobreaker.core.model.WishlistItem
import ru.nyxsed.combobreaker.core.model.WishlistSource
import java.time.Instant
import javax.inject.Inject

/** [WishlistRepository] working only with the local Room database. */
class OfflineWishlistRepository @Inject constructor(
    private val db: ComboBreakerDatabase,
) : WishlistRepository {

    private val dao = db.wishlistDao()

    override val items: Flow<List<WishlistItem>> = dao.observeAll()
        .map { rows ->
            rows.map {
                WishlistItem(
                    name = it.cardName,
                    quantity = it.quantity,
                    printing = it.printing,
                    manual = it.isManual,
                )
            }
        }
        .mapLocalErrors()

    override val source: Flow<WishlistSource?> = dao.observeSource()
        .map { it?.toModel() }
        .mapLocalErrors()

    override suspend fun add(cardName: String): AppResult<Unit> = localCall<Unit> {
        val name = cardName.trim()
        if (name.isNotEmpty()) {
            db.withTransaction { addOne(name) }
        }
    }

    override suspend fun setQuantity(cardName: String, quantity: Int): AppResult<Unit> = localCall<Unit> {
        val name = cardName.trim()
        if (name.isNotEmpty()) {
            if (quantity <= 0) dao.delete(name) else dao.setQuantity(name, quantity)
        }
    }

    override suspend fun replaceAll(items: List<WishlistItem>): AppResult<Unit> = localCall<Unit> {
        db.withTransaction {
            dao.deleteAll()
            items.forEach {
                dao.insert(
                    WishlistItemEntity(
                        cardName = it.name,
                        quantity = it.quantity,
                        printing = it.printing,
                        isManual = true,
                    ),
                )
            }
        }
    }

    override suspend fun applySource(source: WishlistSource, items: List<WishlistItem>): AppResult<Unit> =
        localCall<Unit> {
            db.withTransaction {
                dao.insertSource(source.toEntity())
                // Cards of the old source are replaced; cards added in the app stay.
                dao.deleteSourceItems()
                items.forEach { remote ->
                    val existing = dao.byName(remote.name)
                    if (existing == null) {
                        dao.insert(
                            WishlistItemEntity(
                                cardName = remote.name,
                                quantity = remote.quantity,
                                printing = remote.printing,
                                isManual = false,
                            ),
                        )
                    } else {
                        // A card changed in the app stays manual until Moxfield has the same
                        // number of copies; then it becomes a source card again.
                        if (remote.quantity == existing.quantity) {
                            dao.updateFromSource(existing.cardName, remote.quantity, remote.printing)
                        }
                    }
                }
            }
        }

    override suspend fun unlinkSource(): AppResult<Unit> = localCall<Unit> {
        db.withTransaction {
            dao.deleteSource()
            dao.markAllManual()
        }
    }

    override suspend fun markSourceAttempt(at: Instant): AppResult<Unit> = localCall<Unit> {
        dao.setSourceAttempt(at)
    }

    /** Adding is inside the caller's transaction: the lookup and the write see the same rows. */
    private suspend fun addOne(name: String) {
        val existing = dao.byName(name)
        if (existing == null) {
            dao.insert(WishlistItemEntity(cardName = name, quantity = 1, isManual = true))
        } else {
            // A copy added in the app must not be lost by the next refresh from the source.
            dao.incrementManually(existing.cardName)
        }
    }

    private fun WishlistSourceEntity.toModel() = WishlistSource(
        publicId = publicId,
        url = url,
        name = name,
        externalUpdatedAt = externalUpdatedAt,
        lastSyncedAt = lastSyncedAt,
        lastAttemptAt = lastAttemptAt,
    )

    private fun WishlistSource.toEntity() = WishlistSourceEntity(
        publicId = publicId,
        url = url,
        name = name,
        externalUpdatedAt = externalUpdatedAt,
        lastSyncedAt = lastSyncedAt,
        lastAttemptAt = lastAttemptAt,
    )
}
