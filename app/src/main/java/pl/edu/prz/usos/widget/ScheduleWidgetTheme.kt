package pl.edu.prz.usos.widget

import android.content.Context
import android.content.res.Configuration
import pl.edu.prz.usos.ui.theme.CustomBaseBg
import pl.edu.prz.usos.ui.theme.ThemeMode

data class ScheduleWidgetPalette(
    val background: Int,
    val header: Int,
    val headerText: Int,
    val headerSubtext: Int,
    val buttonBackground: Int,
    val buttonText: Int,
    val itemBackground: Int,
    val ongoingBackground: Int,
    val primaryText: Int,
    val secondaryText: Int,
    val timeText: Int,
    val footerText: Int
)

object ScheduleWidgetTheme {
    private const val LIGHT_NAVY = 0xFF0E1D3B.toInt()
    private const val LIGHT_GOLD = 0xFFF0D070.toInt()
    private const val DARK_TEXT = 0xFF0E1D3B.toInt()
    private const val LIGHT_SECONDARY = 0xFF4A5A75.toInt()
    private const val DARK_PRIMARY = 0xFFECF1FA.toInt()
    private const val DARK_SECONDARY = 0xFFAAB8D0.toInt()
    private const val GOLD = 0xFFD4A843.toInt()
    private const val GOLD_LIGHT = 0xFFF0D070.toInt()
    private const val WHITE = 0xFFFFFFFF.toInt()

    fun resolve(context: Context): ScheduleWidgetPalette {
        val prefs = context.applicationContext.getSharedPreferences("matusos_theme", Context.MODE_PRIVATE)
        val savedMode = prefs.getString("mode", ThemeMode.SYSTEM.name)
        val mode = runCatching { ThemeMode.valueOf(savedMode ?: ThemeMode.SYSTEM.name) }
            .getOrDefault(ThemeMode.SYSTEM)
        val savedBg = prefs.getString("custom_bg", CustomBaseBg.DARK.name)
        val customBg = runCatching { CustomBaseBg.valueOf(savedBg ?: CustomBaseBg.DARK.name) }
            .getOrDefault(CustomBaseBg.DARK)
        val customHeader = prefs.getLong("custom_header", 0xFF0E1D3B).toInt()
        val customPrimary = prefs.getLong("custom_primary", 0xFFD4A843).toInt()
        val customSecondary = prefs.getLong("custom_secondary", 0xFF26A69A).toInt()
        val systemDark = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
            Configuration.UI_MODE_NIGHT_YES

        return paletteFor(mode, systemDark, customBg, customHeader, customPrimary, customSecondary)
    }

    internal fun paletteFor(
        mode: ThemeMode,
        systemDark: Boolean,
        customBg: CustomBaseBg,
        customHeader: Int,
        customPrimary: Int,
        customSecondary: Int
    ): ScheduleWidgetPalette {
        return when (mode) {
            ThemeMode.SYSTEM -> if (systemDark) darkPalette() else lightPalette()
            ThemeMode.LIGHT -> lightPalette()
            ThemeMode.DARK -> darkPalette()
            ThemeMode.AMOLED -> ScheduleWidgetPalette(
                background = 0xFF000000.toInt(),
                header = 0xFF000000.toInt(),
                headerText = WHITE,
                headerSubtext = 0xFFB0B8C5.toInt(),
                buttonBackground = 0xFF1C1C1C.toInt(),
                buttonText = WHITE,
                itemBackground = 0xFF0B0B0B.toInt(),
                ongoingBackground = 0xFF1C1C1C.toInt(),
                primaryText = 0xFFF5F7FA.toInt(),
                secondaryText = 0xFFB0B8C5.toInt(),
                timeText = GOLD_LIGHT,
                footerText = 0xFFB0B8C5.toInt()
            )
            ThemeMode.CUSTOM -> {
                val headerIsLight = luminance(customHeader) > 0.5
                val buttonBackground = customBg.surfaceVariantLong.toInt()
                ScheduleWidgetPalette(
                    background = customBg.bgLong.toInt(),
                    header = customHeader,
                    headerText = if (headerIsLight) DARK_TEXT else WHITE,
                    headerSubtext = customSecondary,
                    buttonBackground = buttonBackground,
                    buttonText = if (customBg.isLight) DARK_TEXT else WHITE,
                    itemBackground = customBg.surfaceLong.toInt(),
                    ongoingBackground = customBg.surfaceVariantLong.toInt(),
                    primaryText = if (customBg.isLight) DARK_TEXT else WHITE,
                    secondaryText = if (customBg.isLight) 0xFF455A64.toInt() else 0xFFB0B8C5.toInt(),
                    timeText = customPrimary,
                    footerText = if (customBg.isLight) LIGHT_SECONDARY else DARK_SECONDARY
                )
            }
        }
    }

    private fun lightPalette() = ScheduleWidgetPalette(
        background = 0xFFF4F6FA.toInt(),
        header = LIGHT_NAVY,
        headerText = WHITE,
        headerSubtext = LIGHT_GOLD,
        buttonBackground = 0xFF26395F.toInt(),
        buttonText = WHITE,
        itemBackground = WHITE,
        ongoingBackground = 0xFFFFF8E6.toInt(),
        primaryText = DARK_TEXT,
        secondaryText = LIGHT_SECONDARY,
        timeText = DARK_TEXT,
        footerText = LIGHT_SECONDARY
    )

    private fun darkPalette() = ScheduleWidgetPalette(
        background = 0xFF081124.toInt(),
        header = LIGHT_NAVY,
        headerText = WHITE,
        headerSubtext = GOLD_LIGHT,
        buttonBackground = 0xFF26395F.toInt(),
        buttonText = WHITE,
        itemBackground = 0xFF15284E.toInt(),
        ongoingBackground = 0xFF22396B.toInt(),
        primaryText = DARK_PRIMARY,
        secondaryText = DARK_SECONDARY,
        timeText = GOLD_LIGHT,
        footerText = DARK_SECONDARY
    )

    private fun luminance(color: Int): Double {
        fun channel(shift: Int): Double {
            val value = ((color shr shift) and 0xFF) / 255.0
            return if (value <= 0.04045) value / 12.92 else Math.pow((value + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }
}
