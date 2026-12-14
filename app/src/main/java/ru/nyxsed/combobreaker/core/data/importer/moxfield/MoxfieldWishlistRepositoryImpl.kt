package ru.nyxsed.combobreaker.core.data.importer.moxfield

import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppException
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.repository.MoxfieldWishlistRepository
import ru.nyxsed.combobreaker.core.model.MoxfieldWishlist
import ru.nyxsed.combobreaker.core.network.moxfield.MoxfieldApi
import java.io.IOException
import java.time.Clock
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

/**
 * Reads a Moxfield wish list with the same undocumented deck API the site itself uses.
 * The link must be the one from the Share dialog: `https://moxfield.com/decks/{publicId}`.
 */
class MoxfieldWishlistRepositoryImpl @Inject constructor(
    private val api: MoxfieldApi,
    private val clock: Clock,
) : MoxfieldWishlistRepository {

    override suspend fun fetch(link: String): AppResult<MoxfieldWishlist> {
        val publicId = MoxfieldDeckImportSource.parseDeckId(link)
            ?: return AppResult.Failure(AppError.UnsupportedLink)
        return try {
            AppResult.Success(MoxfieldWishlistMapper.map(api.getDeck(publicId), clock.instant()))
        } catch (e: CancellationException) {
            throw e
        } catch (e: AppException) {
            AppResult.Failure(e.error)
        } catch (e: HttpException) {
            AppResult.Failure(
                when (e.code()) {
                    404 -> AppError.DeckNotAvailable
                    else -> AppError.Remote(e.code())
                },
            )
        } catch (e: SerializationException) {
            AppResult.Failure(AppError.InvalidData)
        } catch (e: IOException) {
            AppResult.Failure(AppError.Network)
        }
    }
}
