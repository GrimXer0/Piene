package com.piene.app.ui.theme

import android.content.Context
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import org.json.JSONObject
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamicColorScheme
import com.materialkolor.dynamiccolor.ColorSpec
import com.piene.app.model.AppThemeMode

private object NoIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = object : Modifier.Node() {}
    override fun equals(other: Any?): Boolean = other === this
    override fun hashCode(): Int = 0
}

data class SeedPalette(
    val name: String,
    val previewStart: Color,
    val previewEnd: Color,
    val dark: ColorScheme,
    val light: ColorScheme
)

val PieneSeedPalettes: List<SeedPalette> = listOf(
    // 0: Lavender / Violet
    SeedPalette(
        name = "Lavender",
        previewStart = Color(0xFF9385C9),
        previewEnd = Color(0xFF5D537B),
        dark = darkColorScheme(
            primary = Color(0xFFD0BCFF),
            onPrimary = Color(0xFF381E72),
            primaryContainer = Color(0xFF4F378B),
            onPrimaryContainer = Color(0xFFEADDFF),
            secondary = Color(0xFFCCC2DC),
            onSecondary = Color(0xFF332D41),
            secondaryContainer = Color(0xFF4A4458),
            onSecondaryContainer = Color(0xFFE8DEF8),
            background = Color(0xFF141218),
            onBackground = Color(0xFFE6E0E9),
            surface = Color(0xFF141218),
            onSurface = Color(0xFFE6E0E9),
            surfaceVariant = Color(0xFF2B2732),
            onSurfaceVariant = Color(0xFFCAC4D0),
            surfaceContainerLowest = Color(0xFF0F0D13),
            surfaceContainerLow = Color(0xFF1D1B20),
            surfaceContainer = Color(0xFF232028),
            surfaceContainerHigh = Color(0xFF2D2933),
            surfaceContainerHighest = Color(0xFF38343F),
            outline = Color(0xFF938F99),
            outlineVariant = Color(0xFF49454F)
        ),
        light = lightColorScheme(
            primary = Color(0xFF6750A4),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFEADDFF),
            onPrimaryContainer = Color(0xFF21005D),
            background = Color(0xFFFEF7FF),
            surface = Color(0xFFFEF7FF),
            surfaceContainer = Color(0xFFF3EDF7),
            surfaceContainerHigh = Color(0xFFECE6F0)
        )
    ),
    // 1: Ocean Blue
    SeedPalette(
        name = "Ocean",
        previewStart = Color(0xFF6B9AC4),
        previewEnd = Color(0xFF4B6B82),
        dark = darkColorScheme(
            primary = Color(0xFFA2C9FE),
            onPrimary = Color(0xFF003258),
            primaryContainer = Color(0xFF1D4875),
            onPrimaryContainer = Color(0xFFD3E4FF),
            secondary = Color(0xFFBBC7DB),
            onSecondary = Color(0xFF253140),
            secondaryContainer = Color(0xFF3B4858),
            onSecondaryContainer = Color(0xFFD7E3F7),
            background = Color(0xFF101418),
            onBackground = Color(0xFFE1E2E8),
            surface = Color(0xFF101418),
            onSurface = Color(0xFFE1E2E8),
            surfaceVariant = Color(0xFF252B33),
            onSurfaceVariant = Color(0xFFC3C7CF),
            surfaceContainerLowest = Color(0xFF0B0E12),
            surfaceContainerLow = Color(0xFF181C20),
            surfaceContainer = Color(0xFF1D2228),
            surfaceContainerHigh = Color(0xFF272D34),
            surfaceContainerHighest = Color(0xFF323840),
            outline = Color(0xFF8D9199),
            outlineVariant = Color(0xFF43474E)
        ),
        light = lightColorScheme(
            primary = Color(0xFF36618E),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFD1E4FF),
            onPrimaryContainer = Color(0xFF001D36),
            background = Color(0xFFF8F9FF),
            surface = Color(0xFFF8F9FF),
            surfaceContainer = Color(0xFFECEEF4),
            surfaceContainerHigh = Color(0xFFE6E8EE)
        )
    ),
    // 2: Sage Green
    SeedPalette(
        name = "Sage",
        previewStart = Color(0xFF7CA982),
        previewEnd = Color(0xFF4E6B56),
        dark = darkColorScheme(
            primary = Color(0xFFA3D39C),
            onPrimary = Color(0xFF0D3812),
            primaryContainer = Color(0xFF265027),
            onPrimaryContainer = Color(0xFFBEF0B6),
            secondary = Color(0xFFBACCB3),
            onSecondary = Color(0xFF253423),
            secondaryContainer = Color(0xFF3B4B38),
            onSecondaryContainer = Color(0xFFD6E8CE),
            background = Color(0xFF101510),
            onBackground = Color(0xFFE0E4DC),
            surface = Color(0xFF101510),
            onSurface = Color(0xFFE0E4DC),
            surfaceVariant = Color(0xFF252C24),
            onSurfaceVariant = Color(0xFFC2C9BD),
            surfaceContainerLowest = Color(0xFF0B0F0B),
            surfaceContainerLow = Color(0xFF181D18),
            surfaceContainer = Color(0xFF1D231C),
            surfaceContainerHigh = Color(0xFF272E26),
            surfaceContainerHighest = Color(0xFF323931),
            outline = Color(0xFF8C9388),
            outlineVariant = Color(0xFF424940)
        ),
        light = lightColorScheme(
            primary = Color(0xFF3D683C),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFBEF0B6),
            onPrimaryContainer = Color(0xFF002204),
            background = Color(0xFFF7FBF2),
            surface = Color(0xFFF7FBF2),
            surfaceContainer = Color(0xFFECEFE6),
            surfaceContainerHigh = Color(0xFFE6E9E0)
        )
    ),
    // 3: Warm Terracotta / Cocoa (Default matching screenshots!)
    SeedPalette(
        name = "Terracotta",
        previewStart = Color(0xFFD49A7B),
        previewEnd = Color(0xFF7A5A49),
        dark = darkColorScheme(
            primary = Color(0xFFF4B8A0),
            onPrimary = Color(0xFF482314),
            primaryContainer = Color(0xFF6B4232),
            onPrimaryContainer = Color(0xFFFFDBD0),
            secondary = Color(0xFFE7BDB0),
            onSecondary = Color(0xFF442A21),
            secondaryContainer = Color(0xFF53362B),
            onSecondaryContainer = Color(0xFFFFDBD0),
            tertiary = Color(0xFFD9C58D),
            onTertiary = Color(0xFF3B2F05),
            background = Color(0xFF1B120F),
            onBackground = Color(0xFFF3DFD8),
            surface = Color(0xFF1B120F),
            onSurface = Color(0xFFF3DFD8),
            surfaceVariant = Color(0xFF3A2A24),
            onSurfaceVariant = Color(0xFFC7B2AA),
            surfaceContainerLowest = Color(0xFF140D0B),
            surfaceContainerLow = Color(0xFF221814),
            surfaceContainer = Color(0xFF291E1A),
            surfaceContainerHigh = Color(0xFF342722),
            surfaceContainerHighest = Color(0xFF41322C),
            outline = Color(0xFF9F8C84),
            outlineVariant = Color(0xFF51413B),
            error = Color(0xFFFFB4AB),
            errorContainer = Color(0xFF7A2220),
            onErrorContainer = Color(0xFFFFDAD6)
        ),
        light = lightColorScheme(
            primary = Color(0xFF8F4C35),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFFFDBD0),
            onPrimaryContainer = Color(0xFF3A0B00),
            secondary = Color(0xFF77574D),
            onSecondary = Color.White,
            secondaryContainer = Color(0xFFFFDBD0),
            onSecondaryContainer = Color(0xFF2C150E),
            background = Color(0xFFFFF8F6),
            onBackground = Color(0xFF231917),
            surface = Color(0xFFFFF8F6),
            onSurface = Color(0xFF231917),
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = Color(0xFFFFF1EC),
            surfaceContainer = Color(0xFFFCEAE4),
            surfaceContainerHigh = Color(0xFFF6E4DE),
            surfaceContainerHighest = Color(0xFFF0DFD8),
            outline = Color(0xFF85736E),
            outlineVariant = Color(0xFFD8C2BC)
        )
    ),
    // 4: Rose / Mauve
    SeedPalette(
        name = "Rose",
        previewStart = Color(0xFFC48797),
        previewEnd = Color(0xFF75525C),
        dark = darkColorScheme(
            primary = Color(0xFFFFB1C8),
            onPrimary = Color(0xFF541D32),
            primaryContainer = Color(0xFF703349),
            onPrimaryContainer = Color(0xFFFFD9E2),
            secondary = Color(0xFFE3BDC6),
            onSecondary = Color(0xFF422931),
            secondaryContainer = Color(0xFF5A3F47),
            onSecondaryContainer = Color(0xFFFFD9E2),
            background = Color(0xFF1A1114),
            onBackground = Color(0xFFF0DEE2),
            surface = Color(0xFF1A1114),
            onSurface = Color(0xFFF0DEE2),
            surfaceVariant = Color(0xFF38272C),
            onSurfaceVariant = Color(0xFFCBB6BC),
            surfaceContainerLowest = Color(0xFF130C0E),
            surfaceContainerLow = Color(0xFF22181B),
            surfaceContainer = Color(0xFF291D21),
            surfaceContainerHigh = Color(0xFF34272B),
            surfaceContainerHighest = Color(0xFF403236),
            outline = Color(0xFF9E8C91),
            outlineVariant = Color(0xFF514146)
        ),
        light = lightColorScheme(
            primary = Color(0xFF8C4A60),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFFFD9E2),
            onPrimaryContainer = Color(0xFF3A071D),
            background = Color(0xFFFFF8F8),
            surface = Color(0xFFFFF8F8),
            surfaceContainer = Color(0xFFFAEAEE),
            surfaceContainerHigh = Color(0xFFF4E4E8)
        )
    )
)

val PieneTypography = Typography(
    displaySmall = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.5).sp
    ),
    headlineLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.3).sp
    ),
    headlineMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 21.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 19.sp
    ),
    bodySmall = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )
)

fun liftDynamicDarkScheme(scheme: ColorScheme): ColorScheme = scheme.copy(
    background = lerp(scheme.background, scheme.primary, 0.03f),
    surface = lerp(scheme.surface, scheme.primary, 0.03f),
    surfaceContainerLowest = lerp(scheme.surfaceContainerLowest, scheme.primary, 0.02f),
    surfaceContainerLow = lerp(scheme.surfaceContainerLow, scheme.onSurface, 0.04f),
    surfaceContainer = lerp(scheme.surfaceContainer, scheme.onSurface, 0.06f),
    surfaceContainerHigh = lerp(scheme.surfaceContainerHigh, scheme.onSurface, 0.09f),
    surfaceContainerHighest = lerp(scheme.surfaceContainerHighest, scheme.onSurface, 0.12f)
)

private fun readSystemThemeCustomization(context: Context): Pair<PaletteStyle, Int?> {
    val raw = runCatching {
        Settings.Secure.getString(context.contentResolver, "theme_customization_overlay_packages")
    }.getOrNull() ?: return PaletteStyle.TonalSpot to null

    return runCatching {
        val json = JSONObject(raw)
        val styleName = json.optString("android.theme.customization.theme_style", "").uppercase()
        val style = when (styleName) {
            "TONAL_SPOT" -> PaletteStyle.TonalSpot
            "VIBRANT" -> PaletteStyle.Vibrant
            "EXPRESSIVE" -> PaletteStyle.Expressive
            "SPRITZ", "NEUTRAL" -> PaletteStyle.Neutral
            "RAINBOW" -> PaletteStyle.Rainbow
            "FRUIT_SALAD" -> PaletteStyle.FruitSalad
            "MONOCHROMATIC", "MONOCHROME" -> PaletteStyle.Monochrome
            "CONTENT" -> PaletteStyle.Content
            "FIDELITY" -> PaletteStyle.Fidelity
            else -> PaletteStyle.TonalSpot
        }

        val paletteHex = json.optString("android.theme.customization.system_palette", "")
            .trim()
            .removePrefix("#")
        val seedArgb = when (paletteHex.length) {
            6 -> (0xFF000000L or paletteHex.toLong(16)).toInt()
            8 -> paletteHex.toLong(16).toInt()
            else -> null
        }

        style to seedArgb
    }.getOrDefault(PaletteStyle.TonalSpot to null)
}

fun resolveM3ExpressiveDynamicScheme(context: Context, isDark: Boolean): ColorScheme {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val (systemStyle, systemSeedArgb) = readSystemThemeCustomization(context)
        val seedArgb = systemSeedArgb ?: runCatching {
            ContextCompat.getColor(context, android.R.color.system_accent1_500)
        }.getOrNull()
        if (seedArgb != null) {
            return runCatching {
                dynamicColorScheme(
                    seedColor = Color(seedArgb),
                    isDark = isDark,
                    isAmoled = false,
                    style = systemStyle,
                    specVersion = ColorSpec.SpecVersion.SPEC_2025
                )
            }.getOrElse {
                if (isDark) liftDynamicDarkScheme(dynamicDarkColorScheme(context))
                else dynamicLightColorScheme(context)
            }
        }
        return if (isDark) liftDynamicDarkScheme(dynamicDarkColorScheme(context))
        else dynamicLightColorScheme(context)
    }
    val fallback = PieneSeedPalettes[3]
    return if (isDark) fallback.dark else fallback.light
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PieneTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    dynamicTheme: Boolean = false,
    seedIndex: Int = 3,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val context = LocalContext.current
    val uiMode = LocalConfiguration.current.uiMode
    val colorScheme = remember(dynamicTheme, darkTheme, seedIndex, uiMode) {
        val palette = PieneSeedPalettes[seedIndex.coerceIn(0, PieneSeedPalettes.lastIndex)]
        when {
            dynamicTheme && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                resolveM3ExpressiveDynamicScheme(context, darkTheme)
            }
            darkTheme -> palette.dark
            else -> palette.light
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = PieneTypography
    ) {
        CompositionLocalProvider(
            LocalContentColor provides colorScheme.onBackground,
            LocalIndication provides NoIndication,
            LocalRippleConfiguration provides null
        ) {
            content()
        }
    }
}
