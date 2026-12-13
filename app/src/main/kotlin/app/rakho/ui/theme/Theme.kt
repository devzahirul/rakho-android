package app.rakho.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.rakho.R

/** Design tokens from docs/screen-spec.md. */
object Rakho {
    val Canvas = Color(0xFF101113)
    val Surface = Color(0xFF1C1D21)
    val Raised = Color(0xFF292B30)
    val Text = Color(0xFFF7F8F9)
    val Muted = Color(0xFFAAACB6)
    val Action = Color(0xFFD2FC57)
    val OnAction = Color(0xFF101113)
    val Caption = Color(0xFFC4AFFF)
    val Warning = Color(0xFFFFB478)
}

@OptIn(ExperimentalTextApi::class)
private fun bengali(weight: Int) = Font(
    R.font.noto_sans_bengali, FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

/**
 * Manrope for Latin text with Noto Sans Bengali for Bangla. Android's font fallback shapes
 * each run with HarfBuzz, so mixed lines such as "ঢাকা 1080p" keep their conjuncts.
 */
val Manrope = FontFamily(
    Font(R.font.manrope, FontWeight.Normal),
    Font(R.font.manrope, FontWeight.Medium),
    Font(R.font.manrope, FontWeight.SemiBold),
    Font(R.font.manrope, FontWeight.Bold),
)
val Bengali = FontFamily(bengali(400), bengali(500), bengali(600), bengali(700))

private fun style(size: Int, weight: FontWeight, family: FontFamily) =
    TextStyle(fontFamily = family, fontWeight = weight, fontSize = size.sp, lineHeight = (size * 1.3f).sp)

fun typography(family: FontFamily) = Typography(
    headlineLarge = style(30, FontWeight.Bold, family),
    headlineMedium = style(24, FontWeight.Bold, family),
    titleLarge = style(20, FontWeight.Bold, family),
    titleMedium = style(17, FontWeight.SemiBold, family),
    bodyLarge = style(16, FontWeight.Normal, family),
    bodyMedium = style(14, FontWeight.Normal, family),
    labelLarge = style(16, FontWeight.Bold, family),
    labelMedium = style(13, FontWeight.Medium, family),
    labelSmall = style(12, FontWeight.Medium, family),
)

private val colors = darkColorScheme(
    primary = Rakho.Action,
    onPrimary = Rakho.OnAction,
    secondary = Rakho.Caption,
    onSecondary = Rakho.OnAction,
    tertiary = Rakho.Warning,
    background = Rakho.Canvas,
    onBackground = Rakho.Text,
    surface = Rakho.Surface,
    onSurface = Rakho.Text,
    surfaceVariant = Rakho.Raised,
    onSurfaceVariant = Rakho.Muted,
    surfaceContainer = Rakho.Surface,
    surfaceContainerHigh = Rakho.Raised,
    error = Rakho.Warning,
    onError = Rakho.OnAction,
)

@Composable
fun RakhoTheme(bangla: Boolean = false, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, typography = typography(if (bangla) Bengali else Manrope), content = content)
}
