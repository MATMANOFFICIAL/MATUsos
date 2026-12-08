package pl.edu.prz.usos.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

// Logo-inspired Navy & Gold palette (from MATUsos logo)
val PrzNavy = Color(0xFF0E1D3B)
val PrzNavySurface = Color(0xFF15284E)
val PrzNavyDarkBg = Color(0xFF081124)
val PrzBlue = Color(0xFF1E4E8C)
val PrzGold = Color(0xFFD4A843)
val PrzGoldLight = Color(0xFFF0D070)
val PrzGoldDark = Color(0xFFA67C24)
val PrzLightBlue = Color(0xFFE6ECF5)
val PrzTeal = Color(0xFF26A69A)
val PrzBg = Color(0xFFF4F6FA)
val PrzSurface = Color(0xFFFFFFFF)

enum class ThemeMode(val label: String) {
    SYSTEM("Systemowy"),
    LIGHT("Jasny"),
    DARK("Ciemny"),
    AMOLED("AMOLED"),
    CUSTOM("Własny")
}

enum class CustomBaseBg(
    val label: String,
    val bgLong: Long,
    val surfaceLong: Long,
    val surfaceVariantLong: Long,
    val isLight: Boolean
) {
    LIGHT("Białe", 0xFFF4F6FA, 0xFFFFFFFF, 0xFFE6ECF5, true),
    CREAM("Kremowe", 0xFFFAF6EE, 0xFFFFFDF8, 0xFFEFE7D6, true),
    MINT("Miętowe", 0xFFEEF7F4, 0xFFFFFFFF, 0xFFD9EFE8, true),
    LAVENDER("Lawendowe", 0xFFF3F0FA, 0xFFFFFFFF, 0xFFE6DFF5, true),
    DARK("Granatowe", 0xFF081124, 0xFF122347, 0xFF1A315E, false),
    AMOLED("Czarne (AMOLED)", 0xFF000000, 0xFF0D0D0D, 0xFF171717, false),
    GRAPHITE("Grafitowe", 0xFF141619, 0xFF1E2228, 0xFF282D35, false),
    FOREST("Ciemnozielone", 0xFF091A15, 0xFF102A22, 0xFF183D32, false),
    PURPLE("Fioletowe", 0xFF170D26, 0xFF231538, 0xFF321E4F, false),
    BURGUNDY("Bordowe", 0xFF210B12, 0xFF31121C, 0xFF451928, false)
}

data class ThemeAccentOption(
    val name: String,
    val colorLong: Long
)

val AccentPalette = listOf(
    ThemeAccentOption("Złoty", 0xFFD4A843),
    ThemeAccentOption("Granat PRz", 0xFF0E1D3B),
    ThemeAccentOption("Czarny", 0xFF000000),
    ThemeAccentOption("Błękit", 0xFF1E88E5),
    ThemeAccentOption("Szmaragd", 0xFF26A69A),
    ThemeAccentOption("Fiolet", 0xFF8E24AA),
    ThemeAccentOption("Koral", 0xFFE53935),
    ThemeAccentOption("Pomarańcz", 0xFFFB8C00),
    ThemeAccentOption("Róż", 0xFFD81B60)
)

data class AppHeaderColors(
    val background: Color,
    val content: Color,
    val subContent: Color,
    val accent: Color
)

val LocalAppHeaderColors = staticCompositionLocalOf {
    AppHeaderColors(
        background = PrzNavy,
        content = Color.White,
        subContent = Color(0xFFD8E2F3),
        accent = PrzGoldLight
    )
}

private val PrzLightColorScheme = lightColorScheme(
    primary = PrzNavy,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFF3D1),
    onPrimaryContainer = PrzNavy,
    secondary = PrzGoldDark,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE6ECF5),
    onSecondaryContainer = PrzNavy,
    tertiary = PrzTeal,
    background = PrzBg,
    onBackground = Color(0xFF0E1D3B),
    surface = PrzSurface,
    onSurface = Color(0xFF0E1D3B),
    surfaceVariant = Color(0xFFE4E9F2),
    onSurfaceVariant = Color(0xFF4A5A75),
    outline = Color(0xFFC4CFE0)
)

private val PrzDarkColorScheme = darkColorScheme(
    primary = PrzGoldLight,
    onPrimary = PrzNavyDarkBg,
    primaryContainer = Color(0xFF2A3B5E),
    onPrimaryContainer = PrzGoldLight,
    secondary = PrzGold,
    onSecondary = PrzNavyDarkBg,
    secondaryContainer = Color(0xFF1D3158),
    onSecondaryContainer = Color(0xFFE6ECF5),
    tertiary = PrzTeal,
    background = PrzNavyDarkBg,
    onBackground = Color(0xFFECF1FA),
    surface = PrzNavySurface,
    onSurface = Color(0xFFECF1FA),
    surfaceVariant = Color(0xFF1E3259),
    onSurfaceVariant = Color(0xFFAAB8D0),
    outline = Color(0xFF334973)
)

private val PrzAmoledColorScheme = darkColorScheme(
    primary = PrzGoldLight,
    onPrimary = Color.Black,
    primaryContainer = Color(0xFF1C1C1C),
    onPrimaryContainer = PrzGoldLight,
    secondary = PrzGold,
    onSecondary = Color.Black,
    secondaryContainer = Color(0xFF181818),
    onSecondaryContainer = Color(0xFFECF1FA),
    tertiary = PrzTeal,
    background = Color.Black,
    onBackground = Color(0xFFF5F7FA),
    surface = Color(0xFF0B0B0B),
    onSurface = Color(0xFFF5F7FA),
    surfaceVariant = Color(0xFF161616),
    onSurfaceVariant = Color(0xFFB0B8C5),
    outline = Color(0xFF2C2C2C)
)

@Composable
fun UsosPrzTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    customBaseBg: CustomBaseBg = CustomBaseBg.DARK,
    customHeader: Color = PrzNavy,
    customPrimary: Color = PrzGoldLight,
    customSecondary: Color = PrzTeal,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val scheme = when (themeMode) {
        ThemeMode.SYSTEM -> if (systemDark) PrzDarkColorScheme else PrzLightColorScheme
        ThemeMode.LIGHT -> PrzLightColorScheme
        ThemeMode.DARK -> PrzDarkColorScheme
        ThemeMode.AMOLED -> PrzAmoledColorScheme
        ThemeMode.CUSTOM -> {
            val onPrimary = if (customPrimary.luminance() > 0.45f) Color(0xFF081124) else Color.White
            val onSecondary = if (customSecondary.luminance() > 0.45f) Color(0xFF081124) else Color.White
            val containerAlpha = if (customBaseBg.isLight) 0.16f else 0.28f
            val base = if (customBaseBg.isLight) PrzLightColorScheme else PrzDarkColorScheme
            base.copy(
                background = Color(customBaseBg.bgLong),
                surface = Color(customBaseBg.surfaceLong),
                surfaceVariant = Color(customBaseBg.surfaceVariantLong),
                onBackground = if (customBaseBg.isLight) Color(0xFF0E1D3B) else Color.White,
                onSurface = if (customBaseBg.isLight) Color(0xFF0E1D3B) else Color.White,
                onSurfaceVariant = if (customBaseBg.isLight) Color(0xFF455A64) else Color(0xFFB0B8C5),
                primary = customPrimary,
                onPrimary = onPrimary,
                primaryContainer = customSecondary.copy(alpha = containerAlpha),
                onPrimaryContainer = customPrimary,
                secondary = customSecondary,
                onSecondary = onSecondary,
                secondaryContainer = customSecondary.copy(alpha = containerAlpha),
                onSecondaryContainer = if (customBaseBg.isLight) Color(0xFF0E1D3B) else Color.White,
                tertiary = customSecondary
            )
        }
    }

    val headerColors = when (themeMode) {
        ThemeMode.AMOLED -> AppHeaderColors(
            background = Color.Black,
            content = Color.White,
            subContent = Color(0xFFB0B8C5),
            accent = PrzGoldLight
        )
        ThemeMode.CUSTOM -> {
            val isLightHeader = customHeader.luminance() > 0.5f
            AppHeaderColors(
                background = customHeader,
                content = if (isLightHeader) Color(0xFF0E1D3B) else Color.White,
                subContent = if (isLightHeader) Color(0xFF3A4A65) else Color(0xFFD8E2F3),
                accent = customSecondary
            )
        }
        else -> AppHeaderColors(
            background = PrzNavy,
            content = Color.White,
            subContent = Color(0xFFD8E2F3),
            accent = PrzGoldLight
        )
    }

    CompositionLocalProvider(LocalAppHeaderColors provides headerColors) {
        MaterialTheme(
            colorScheme = scheme,
            content = content
        )
    }
}
