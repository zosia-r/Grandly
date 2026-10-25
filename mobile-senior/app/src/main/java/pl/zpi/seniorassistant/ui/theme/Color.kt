package pl.zpi.seniorassistant.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

// Paleta zgodna z aplikacją webową opiekuna (web-caregiver).

// Marka (fiolety)
val BrandDarkest = Color(0xFF2A1045)
val BrandDark = Color(0xFF3A1A5C)
val BrandDeep = Color(0xFF4A2470)
val BrandMid = Color(0xFF6B4D8C)
val BrandAccent = Color(0xFF8873AD)
val BrandSoft = Color(0xFFF2F0F8)
val SoftBorder = Color(0xFFE3DEF0)
val BorderHover = Color(0xFFD2C8E6)
val FieldBackground = Color(0xFFFAF9FC)
val Lavender300 = Color(0xFFC9BCE3)
val Lavender400 = Color(0xFFB9A6E0)
val Lavender100 = Color(0xFFE4D9F7)

val AppBackground = Color(0xFFF5F5F9)
val SurfaceWhite = Color(0xFFFFFFFF)
val Gray800 = Color(0xFF1F2937)
val Gray500 = Color(0xFF6B7280)
val Gray400 = Color(0xFF9CA3AF)
val Gray200 = Color(0xFFE5E7EB)
val Gray100 = Color(0xFFF3F4F6)

val TextSecondary = Color(0xFF676E7C)

@Immutable
class StatusColor(
    val solid: Color,
    val soft: Color,
    val text: Color,
    val border: Color,
    val strong: Color
)

val StatusRed = StatusColor(
    solid = Color(0xFFF43F5E), soft = Color(0xFFFFF1F2), text = Color(0xFFE11D48),
    border = Color(0xFFFFE4E6), strong = Color(0xFFDA1C46)
)
val StatusAmber = StatusColor(
    solid = Color(0xFFF59E0B), soft = Color(0xFFFFFBEB), text = Color(0xFFD97706),
    border = Color(0xFFFEF3C7), strong = Color(0xFFAF6005)
)
val StatusGreen = StatusColor(
    solid = Color(0xFF10B981), soft = Color(0xFFECFDF5), text = Color(0xFF059669),
    border = Color(0xFFD1FAE5), strong = Color(0xFF04835C)
)
val StatusBlue = StatusColor(
    solid = Color(0xFF0EA5E9), soft = Color(0xFFF0F9FF), text = Color(0xFF0284C7),
    border = Color(0xFFE0F2FE), strong = Color(0xFF0278B5)
)
val StatusPink = StatusColor(
    solid = Color(0xFFEC4899), soft = Color(0xFFFDF2F8), text = Color(0xFFDB2777),
    border = Color(0xFFFCE7F3), strong = Color(0xFFD32371)
)
val StatusGray = StatusColor(
    solid = Color(0xFF9CA3AF), soft = Color(0xFFF3F4F6), text = Color(0xFF6B7280),
    border = Color(0xFFE5E7EB), strong = Color(0xFF69707E)
)
val StatusMauve = StatusColor(
    solid = Color(0xFFD1799F), soft = Color(0xFFFBEAF2), text = Color(0xFFB84E7E),
    border = Color(0xFFF5D5E3), strong = Color(0xFFB04776)
)
val StatusPeriwinkle = StatusColor(
    solid = Color(0xFF7A8CE0), soft = Color(0xFFECF0FD), text = Color(0xFF4F63C9),
    border = Color(0xFFD9E1FA), strong = Color(0xFF4F63C9)
)
val StatusPurple = StatusColor(
    solid = BrandMid, soft = BrandSoft, text = BrandMid, border = SoftBorder, strong = BrandMid
)
val StatusLightPurple = StatusColor(
    solid = BrandAccent, soft = BrandSoft, text = BrandAccent, border = SoftBorder,
    strong = Color(0xFF7A62A3)
)
val StatusDarkPurple = StatusColor(
    solid = BrandDark, soft = BrandSoft, text = BrandDark, border = SoftBorder, strong = BrandDark
)

@Immutable
class SeniorColors(
    val red: StatusColor = StatusRed,
    val amber: StatusColor = StatusAmber,
    val green: StatusColor = StatusGreen,
    val blue: StatusColor = StatusBlue,
    val pink: StatusColor = StatusPink,
    val gray: StatusColor = StatusGray,
    val mauve: StatusColor = StatusMauve,
    val periwinkle: StatusColor = StatusPeriwinkle,
    val purple: StatusColor = StatusPurple,
    val lightPurple: StatusColor = StatusLightPurple,
    val darkPurple: StatusColor = StatusDarkPurple
)
