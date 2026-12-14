package ru.nyxsed.combobreaker.core.network.image

import android.content.Context
import coil3.ImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.svg.SvgDecoder
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import ru.nyxsed.combobreaker.core.data.image.ScryfallCardImageSource
import ru.nyxsed.combobreaker.core.network.RequestSpacingInterceptor
import javax.inject.Singleton

/**
 * Loader of card pictures. Every downloaded picture is kept in a disk cache and is then shown
 * offline. The cache lives in the app's cache directory, so the system may clear it when storage runs low.
 */
@Module
@InstallIn(SingletonComponent::class)
object ImageLoaderModule {

    @Provides
    @Singleton
    fun provideImageLoader(@ApplicationContext context: Context, client: OkHttpClient): ImageLoader {
        val imageClient = client.newBuilder()
            .addInterceptor(RequestSpacingInterceptor(ScryfallCardImageSource.API_HOST, SCRYFALL_INTERVAL_MILLIS))
            .addInterceptor { chain ->
                // Scryfall's API expects an explicit Accept header (the User-Agent is set by the shared client).
                chain.proceed(chain.request().newBuilder().header("Accept", "image/*,*/*;q=0.8").build())
            }
            .build()
        return ImageLoader.Builder(context)
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = { imageClient }))
                // Symbols missing in Mana Font come as local SVG files.
                add(SvgDecoder.Factory())
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(context.cacheDir.resolve(CARD_IMAGE_CACHE_DIR))
                    .maxSizeBytes(CACHE_SIZE_BYTES)
                    .build()
            }
            .build()
    }

    /** At most two requests per second. */
    private const val SCRYFALL_INTERVAL_MILLIS = 500L
    private const val CACHE_SIZE_BYTES = 200L * 1024 * 1024
}

/** Directory under `cacheDir` where Coil keeps the pictures of cards. */
internal const val CARD_IMAGE_CACHE_DIR = "card_images"
