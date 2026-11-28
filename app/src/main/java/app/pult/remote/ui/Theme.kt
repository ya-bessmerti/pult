package app.pult.remote.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Ink = Color(0xFF0B0D13)
private val Paper = Color(0xFFF4F5FA)
private val Muted = Color(0xFF9298A8)
private val Red = Color(0xFFFF4055)

private val Colors = darkColorScheme(
    background = Ink,
    surface = Color(0xFF1B1F2B),
    primary = Paper,
    onPrimary = Color(0xFF141416),
    secondary = Red,
    onSurface = Paper,
    onSurfaceVariant = Muted,
    error = Red,
)

@Composable
fun PultTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Colors, content = content)
}
