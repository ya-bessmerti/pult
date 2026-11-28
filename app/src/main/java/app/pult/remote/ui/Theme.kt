package app.pult.remote.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Ink = Color(0xFF0B0B0C)
private val Paper = Color(0xFFE8E8EA)
private val Muted = Color(0xFFA0A0A6)
private val Red = Color(0xFFE23D3D)

private val Colors = darkColorScheme(
    background = Ink,
    surface = Color(0xFF1C1C1F),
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
