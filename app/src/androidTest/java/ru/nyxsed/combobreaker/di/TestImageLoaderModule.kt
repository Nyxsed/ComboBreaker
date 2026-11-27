package ru.nyxsed.combobreaker.di

import android.content.Context
import coil3.ImageLoader
import coil3.serviceLoaderEnabled
import coil3.svg.SvgDecoder
import dagger.Module
import dagger.Provides
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import ru.nyxsed.combobreaker.core.network.image.ImageLoaderModule
import javax.inject.Singleton

/**
 * UI tests never load pictures from the network: without any network component every picture fails,
 * which also checks that screens work fully without pictures.
 */
@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [ImageLoaderModule::class])
object TestImageLoaderModule {

    @Provides
    @Singleton
    fun provideImageLoader(@ApplicationContext context: Context): ImageLoader =
        ImageLoader.Builder(context)
            .serviceLoaderEnabled(false)
            // Local SVG files (extra symbols) can still be shown.
            .components { add(SvgDecoder.Factory()) }
            .diskCache(null)
            .build()
}
