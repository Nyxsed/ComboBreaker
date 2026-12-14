package ru.nyxsed.combobreaker.core.data.importer.moxfield

import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppException
import ru.nyxsed.combobreaker.core.model.MoxfieldWishlist
import ru.nyxsed.combobreaker.core.model.WishlistItem
import ru.nyxsed.combobreaker.core.model.WishlistSource
import ru.nyxsed.combobreaker.core.network.moxfield.MoxfieldDeckDto
import java.time.Instant

/**
 * Maps the deck Moxfield returns for a wish list.
 *
 * A wish list is an ordinary Moxfield deck with `format: "wishList"`; its cards lie in the
 * `mainboard` board. Other boards are ignored: the wish list page has only the main one.
 */
object MoxfieldWishlistMapper {

    const val WISHLIST_FORMAT = "wishList"

    fun map(dto: MoxfieldDeckDto, syncedAt: Instant): MoxfieldWishlist {
        if (!dto.format.equals(WISHLIST_FORMAT, ignoreCase = true)) {
            throw AppException(AppError.NotAWishlist)
        }

        val items = LinkedHashMap<String, WishlistItem>()
        dto.boards["mainboard"]?.cards?.values.orEmpty().forEach { entry ->
            if (entry.quantity <= 0) return@forEach
            val name = entry.card.name.trim()
            if (name.isEmpty()) return@forEach
            val key = name.lowercase()
            val item = WishlistItem(
                name = name,
                quantity = entry.quantity,
                printing = printing(entry.card.set, entry.card.cn, entry.finish),
                manual = false,
            )
            val listed = items[key]
            items[key] = if (listed == null) item else listed.copy(quantity = listed.quantity + item.quantity)
        }
        return MoxfieldWishlist(
            source = WishlistSource(
                publicId = dto.publicId,
                url = dto.publicUrl ?: "https://moxfield.com/decks/${dto.publicId}",
                name = dto.name.trim().ifEmpty { null },
                externalUpdatedAt = dto.lastUpdatedAtUtc?.let { runCatching { Instant.parse(it) }.getOrNull() },
                lastSyncedAt = syncedAt,
                lastAttemptAt = syncedAt,
            ),
            items = items.values.toList(),
        )
    }

    /** `(RTR) 141 *F*`, the same text the wish list editor understands; `null` without a printing. */
    private fun printing(set: String?, collectorNumber: String?, finish: String?): String? {
        val base = if (!set.isNullOrBlank() && !collectorNumber.isNullOrBlank()) {
            "(${set.uppercase()}) $collectorNumber"
        } else {
            null
        }
        val foil = when (finish?.lowercase()) {
            "foil", "etched" -> "*F*"
            else -> null
        }
        return listOfNotNull(base, foil).joinToString(" ").ifEmpty { null }
    }
}
