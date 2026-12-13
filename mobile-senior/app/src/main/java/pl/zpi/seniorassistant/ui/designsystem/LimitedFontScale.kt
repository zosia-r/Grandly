package pl.zpi.seniorassistant.core.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density

const val BAR_MAX_FONT_SCALE = 1.3f

@Composable
fun LimitedFontScale(
    maxScale: Float = BAR_MAX_FONT_SCALE,
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides Density(density.density, minOf(density.fontScale, maxScale)),
        content = content
    )
}
