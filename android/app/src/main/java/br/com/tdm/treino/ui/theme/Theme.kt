package br.com.tdm.treino.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import br.com.tdm.treino.domain.Tone

val Blue = Color(0xFF3B82F6)
val Red = Color(0xFFEF4444)
val Green = Color(0xFF10B981)
val Amber = Color(0xFFF59E0B)
val Violet = Color(0xFF8B5CF6)
val Slate = Color(0xFF64748B)

private val LightColors = lightColorScheme(
    primary = Blue,
    onPrimary = Color.White,
    secondary = Green,
    background = Color(0xFFF8FAFC),
    surface = Color.White,
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFF1F5F9),
    onSurfaceVariant = Color(0xFF334155),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color(0xFFF8FAFC),
    surfaceContainerHighest = Color(0xFFF1F5F9),
    error = Red,
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF60A5FA),
    onPrimary = Color(0xFF0B1220),
    secondary = Color(0xFF34D399),
    background = Color(0xFF0F172A),
    surface = Color(0xFF1E293B),
    onSurface = Color(0xFFE2E8F0),
    surfaceVariant = Color(0xFF273449),
    onSurfaceVariant = Color(0xFFCBD5E1),
    surfaceContainerLowest = Color(0xFF111C30),
    surfaceContainerLow = Color(0xFF1A2537),
    surfaceContainer = Color(0xFF1E293B),
    surfaceContainerHigh = Color(0xFF253147),
    surfaceContainerHighest = Color(0xFF2C3A52),
    error = Color(0xFFF87171),
)

/** Colours the analysis tones map to, in the current light/dark scheme. */
object ToneColors {
    @Composable
    fun of(tone: Tone): Color {
        val dark = isSystemInDarkTheme()
        return when (tone) {
            Tone.GOOD -> if (dark) Color(0xFF34D399) else Color(0xFF059669)
            Tone.NEUTRAL -> if (dark) Color(0xFF94A3B8) else Color(0xFF475569)
            Tone.INFO -> if (dark) Color(0xFF60A5FA) else Color(0xFF2563EB)
            Tone.WARN -> if (dark) Color(0xFFFBBF24) else Color(0xFFD97706)
            Tone.DANGER -> if (dark) Color(0xFFF87171) else Color(0xFFDC2626)
        }
    }

    @Composable
    fun container(tone: Tone): Color = of(tone).copy(alpha = if (isSystemInDarkTheme()) 0.18f else 0.10f)
}

/** Parses "#RRGGBB" from the stored entities; falls back to blue. */
fun parseHexColor(hex: String): Color = try {
    Color(android.graphics.Color.parseColor(hex))
} catch (e: IllegalArgumentException) {
    Blue
}

@Composable
fun TreinoTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        content = content,
    )
}
