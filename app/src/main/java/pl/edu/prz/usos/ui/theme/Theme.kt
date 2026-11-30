package pl.edu.prz.usos.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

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
    DARK("Ciemny")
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

@Composable
fun UsosPrzTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    MaterialTheme(
        colorScheme = if (useDark) PrzDarkColorScheme else PrzLightColorScheme,
        content = content
    )
}
