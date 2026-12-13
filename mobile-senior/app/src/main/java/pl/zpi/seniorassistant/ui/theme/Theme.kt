package pl.zpi.seniorassistant.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

private val SeniorLightColorScheme = lightColorScheme(
    primary = BrandMid,
    onPrimary = Color.White,
    primaryContainer = BrandSoft,
    onPrimaryContainer = BrandDark,
    inversePrimary = Lavender300,
    secondary = BrandAccent,
    onSecondary = Color.White,
    secondaryContainer = SoftBorder,
    onSecondaryContainer = BrandDark,
    tertiary = StatusMauve.solid,
    onTertiary = Color.White,
    tertiaryContainer = StatusMauve.soft,
    onTertiaryContainer = StatusMauve.strong,
    background = AppBackground,
    onBackground = Gray800,
    surface = SurfaceWhite,
    onSurface = Gray800,
    surfaceVariant = BrandSoft,
    onSurfaceVariant = TextSecondary,
    surfaceTint = BrandMid,
    inverseSurface = BrandDarkest,
    inverseOnSurface = Color.White,
    error = StatusRed.strong,
    onError = Color.White,
    errorContainer = StatusRed.soft,
    onErrorContainer = StatusRed.strong,
    outline = BrandAccent,
    outlineVariant = SoftBorder,
    scrim = Color.Black,
    surfaceBright = SurfaceWhite,
    surfaceDim = AppBackground,
    surfaceContainerLowest = SurfaceWhite,
    surfaceContainerLow = SurfaceWhite,
    surfaceContainer = FieldBackground,
    surfaceContainerHigh = BrandSoft,
    surfaceContainerHighest = BrandSoft
)

val LocalSeniorColors = staticCompositionLocalOf { SeniorColors() }

val MaterialTheme.seniorColors: SeniorColors
    @Composable
    @ReadOnlyComposable
    get() = LocalSeniorColors.current

@Composable
fun SeniorAssistantTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalSeniorColors provides SeniorColors()) {
        MaterialTheme(
            colorScheme = SeniorLightColorScheme,
            typography = Typography,
            content = content
        )
    }
}
