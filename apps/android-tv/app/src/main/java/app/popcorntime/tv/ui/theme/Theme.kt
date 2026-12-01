package app.popcorntime.tv.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme

private val Brand = Color(0xFFE5484D)

private val Colors = darkColorScheme(
    primary = Brand,
    onPrimary = Color.White,
    background = Color(0xFF0F0F12),
    surface = Color(0xFF1A1A1F),
    onSurface = Color(0xFFEDEDEF),
    onBackground = Color(0xFFEDEDEF),
)

/**
 * The whole UI is drawn at this fraction of its size. At 1.0 the 960×540 dp TV canvas fits
 * too little next to other Google TV apps; at 0.8 it works out to 1200×675.
 */
const val UI_SCALE = 0.8f

/** Overscan-safe padding: 48 dp sides and 27 dp top and bottom on screen, after [UI_SCALE]. */
object Safe {
    val horizontal = (48 / UI_SCALE).dp
    val vertical = (27 / UI_SCALE).dp
}

@Composable
fun PopcornTheme(content: @Composable () -> Unit) {
    val density = LocalDensity.current
    MaterialTheme(colorScheme = Colors) {
        CompositionLocalProvider(
            LocalDensity provides Density(density.density * UI_SCALE, density.fontScale),
            // tv-material's Text is black unless a Button, Card or Surface sets a colour.
            // Text placed straight on the background takes this one.
            LocalContentColor provides Colors.onBackground,
            content = content,
        )
    }
}
