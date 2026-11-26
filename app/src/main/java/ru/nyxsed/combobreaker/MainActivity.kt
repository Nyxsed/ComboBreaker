package ru.nyxsed.combobreaker

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.ImageLoader
import coil3.compose.setSingletonImageLoaderFactory
import dagger.Lazy
import dagger.hilt.android.AndroidEntryPoint
import ru.nyxsed.combobreaker.app.ComboBreakerApp
import ru.nyxsed.combobreaker.app.MainViewModel
import ru.nyxsed.combobreaker.core.designsystem.theme.ComboBreakerTheme
import ru.nyxsed.combobreaker.core.model.ThemeMode
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    @Inject
    lateinit var imageLoader: Lazy<ImageLoader>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            // The injected loader (disk cache, rate limit) is the one used by all pictures in the app.
            setSingletonImageLoaderFactory { imageLoader.get() }
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            // Wait for the first read of local settings (milliseconds) to avoid a theme flash.
            settings?.let { current ->
                val darkTheme = when (current.themeMode) {
                    ThemeMode.SYSTEM -> isSystemInDarkTheme()
                    ThemeMode.LIGHT -> false
                    ThemeMode.DARK -> true
                }
                ComboBreakerTheme(darkTheme = darkTheme, dynamicColor = current.useDynamicColor) {
                    ComboBreakerApp()
                }
            }
        }
    }
}
