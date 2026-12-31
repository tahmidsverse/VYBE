package app.vybe

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val Black = Color(0xFF000000)
val Charcoal = Color(0xFF171717)
val White = Color(0xFFFFFFFF)
val Grey = Color(0xFFA1A1AA)
val Lime = Color(0xFFB9F36B)

private val Inter = FontFamily(Font(R.font.inter_regular), Font(R.font.inter_semibold, FontWeight.SemiBold))
private val Grotesk = FontFamily(Font(R.font.space_grotesk_bold, FontWeight.Bold))

// Four sizes only: 32, 20, 16, 12.
private val Display = TextStyle(fontFamily = Grotesk, fontWeight = FontWeight.Bold, fontSize = 32.sp, lineHeight = 40.sp)
private val Title = TextStyle(fontFamily = Grotesk, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 24.sp)
private val Body = TextStyle(fontFamily = Inter, fontSize = 16.sp, lineHeight = 24.sp)
private val Small = TextStyle(fontFamily = Inter, fontSize = 12.sp, lineHeight = 16.sp)

@Composable
fun VybeTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = darkColorScheme(
        primary = Lime, onPrimary = Black, secondary = Lime, onSecondary = Black,
        secondaryContainer = Charcoal, onSecondaryContainer = Lime,
        background = Black, onBackground = White, surface = Black, onSurface = White,
        surfaceVariant = Charcoal, onSurfaceVariant = Grey, surfaceContainer = Charcoal,
        surfaceContainerHigh = Charcoal, surfaceContainerHighest = Charcoal, outline = Grey,
    ),
    typography = Typography(
        headlineLarge = Display, titleLarge = Title, titleMedium = Title,
        bodyLarge = Body, bodyMedium = Body, labelLarge = Body, bodySmall = Small, labelMedium = Small, labelSmall = Small,
    ),
    content = content,
)
