package `in`.yaad.diary.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val JeevanSwarColorScheme = lightColorScheme(
    primary = TealPrimary,
    onPrimary = Color.White,
    primaryContainer = SoftSageSurface,
    onPrimaryContainer = TealInk,
    secondary = TerracottaAccent,
    onSecondary = Color.White,
    secondaryContainer = ApricotSurface,
    onSecondaryContainer = ApricotInk,
    tertiary = MarigoldAccent,
    onTertiary = Color.White,
    background = CreamBackground,
    onBackground = TealInk,
    surface = IvorySurface,
    onSurface = TealInk,
    surfaceVariant = InsetBg,
    onSurfaceVariant = TealMuted,
    outline = SageBorder,
    outlineVariant = Color(0xFFE6EADF),
    error = SosRed,
    onError = Color.White,
)

private val JeevanSwarShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(26.dp),
)

@Composable
fun JeevanSwarTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = JeevanSwarColorScheme,
        typography = JeevanSwarTypography,
        shapes = JeevanSwarShapes,
        content = content,
    )
}
