package ru.nyxsed.combobreaker

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.view.WindowCompat
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.ImageLoader
import coil3.compose.setSingletonImageLoaderFactory
import dagger.Lazy
import dagger.hilt.android.AndroidEntryPoint
import ru.nyxsed.combobreaker.app.ComboBreakerApp
import ru.nyxsed.combobreaker.app.MainViewModel
import ru.nyxsed.combobreaker.core.designsystem.theme.ComboBreakerTheme
import ru.nyxsed.combobreaker.core.domain.integration.CardImageSource
import ru.nyxsed.combobreaker.core.domain.symbol.ExtraSymbolSource
import ru.nyxsed.combobreaker.core.model.ThemeMode
import ru.nyxsed.combobreaker.core.ui.LocalCardImageSource
import javax.inject.Inject
import ru.nyxsed.combobreaker.core.ui.mana.LocalExtraSymbolSource

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    @Inject
    lateinit var imageLoader: Lazy<ImageLoader>

    @Inject
    lateinit var cardImageSource: CardImageSource

    @Inject
    lateinit var extraSymbolSource: ExtraSymbolSource

    private var openWishlist by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        openWishlist = consumeOpenWishlist(intent)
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
                // The icons of the system bars follow the app's own light or dark choice.
                SideEffect {
                    WindowCompat.getInsetsController(window, window.decorView).run {
                        isAppearanceLightStatusBars = !darkTheme
                        isAppearanceLightNavigationBars = !darkTheme
                    }
                }
                ComboBreakerTheme(theme = current.theme, darkTheme = darkTheme) {
                    CompositionLocalProvider(
                        LocalCardImageSource provides cardImageSource,
                        LocalExtraSymbolSource provides extraSymbolSource,
                    ) {
                        ComboBreakerApp(
                            openWishlist = openWishlist,
                            onOpenWishlistHandled = { openWishlist = false },
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (consumeOpenWishlist(intent)) openWishlist = true
    }

    private fun consumeOpenWishlist(intent: Intent?): Boolean {
        val open = intent?.getBooleanExtra(EXTRA_OPEN_WISHLIST, false) == true
        if (open) intent.removeExtra(EXTRA_OPEN_WISHLIST)
        return open
    }

    companion object {
        const val EXTRA_OPEN_WISHLIST = "ru.nyxsed.combobreaker.OPEN_WISHLIST"
    }
}
