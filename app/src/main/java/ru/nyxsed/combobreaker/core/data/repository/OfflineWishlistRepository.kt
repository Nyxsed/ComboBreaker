package ru.nyxsed.combobreaker.core.data.repository

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import ru.nyxsed.combobreaker.core.data.error.localCall
import ru.nyxsed.combobreaker.core.data.error.mapLocalErrors
import ru.nyxsed.combobreaker.core.database.ComboBreakerDatabase
import ru.nyxsed.combobreaker.core.database.entity.WishlistItemEntity
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.repository.WishlistRepository
import ru.nyxsed.combobreaker.core.model.WishlistItem
import javax.inject.Inject

/** [WishlistRepository] working only with the local Room database. */
class OfflineWishlistRepository @Inject constructor(
    private val db: ComboBreakerDatabase,
) : WishlistRepository {

    private val dao = db.wishlistDao()

    override val items: Flow<List<WishlistItem>> = dao.observeAll()
        .map { rows -> rows.map { WishlistItem(it.cardName, it.quantity, it.printing) } }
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
                dao.insert(WishlistItemEntity(cardName = it.name, quantity = it.quantity, printing = it.printing))
            }
        }
    }

    /** Adding is inside the caller's transaction: the lookup and the write see the same rows. */
    private suspend fun addOne(name: String) {
        val existing = dao.byName(name)
        if (existing == null) {
            dao.insert(WishlistItemEntity(cardName = name, quantity = 1))
        } else {
            dao.setQuantity(existing.cardName, existing.quantity + 1)
        }
    }
}
