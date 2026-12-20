package app.greenhead.android.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object Palette {
    val Marsh = Color(0xFF1E4D2B)
    val MarshDeep = Color(0xFF14331F)
    val Sedge = Color(0xFF7FB98A)
    val Reed = Color(0xFFE9D9B0)
    val Cattail = Color(0xFFB07A3E)
    val Night = Color(0xFF101712)
    val Card = Color(0xFF1A241D)

    fun scoreColor(score: Int): Color = when {
        score >= 8 -> Color(0xFF5CC46E)
        score >= 6 -> Color(0xFFB9C95A)
        score >= 4 -> Color(0xFFE0A84A)
        else -> Color(0xFFD0654A)
    }
}

private val colors = darkColorScheme(
    primary = Palette.Sedge,
    onPrimary = Palette.MarshDeep,
    primaryContainer = Palette.Marsh,
    onPrimaryContainer = Palette.Reed,
    secondary = Palette.Cattail,
    onSecondary = Color.Black,
    secondaryContainer = Color(0xFF2C3E30),
    onSecondaryContainer = Palette.Reed,
    surfaceContainerHigh = Color(0xFF223026),
    surfaceContainerLow = Color(0xFF151D17),
    tertiary = Palette.Reed,
    background = Palette.Night,
    onBackground = Palette.Reed,
    surface = Palette.Night,
    onSurface = Color(0xFFE8ECE4),
    surfaceVariant = Palette.Card,
    onSurfaceVariant = Color(0xFFBFC9BE),
    surfaceContainer = Palette.Card,
)

@Composable
fun GreenheadTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, content = content)
}
