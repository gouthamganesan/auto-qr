package dev.goutham.autoqr

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

val AutoYellow = Color(0xFFF5C400)
val Ink = Color(0xFF15130C)

/** The app icon's background, light behind the auto and deep at the edges. */
val Teal = Color(0xFF2A9D94)
val DeepTeal = Color(0xFF064A4A)

/** The auto's own two colours: yellow holds the picture (primaryContainer), ink does the talking. */
private val Light = lightColorScheme(
    primary = Ink, onPrimary = AutoYellow,
    primaryContainer = AutoYellow, onPrimaryContainer = Ink,
    secondaryContainer = Color(0xFFFFEFA8), onSecondaryContainer = Ink,
    background = Color.White, onBackground = Ink, surface = Color.White, onSurface = Ink,
    surfaceVariant = Color(0xFFF1EFE6), onSurfaceVariant = Color(0xFF5C5848),
    surfaceContainerLow = Color.White, surfaceContainer = Color.White, surfaceContainerHighest = Color(0xFFE9E6DA),
    outline = Color(0xFF857F6B), outlineVariant = Color(0xFFDDD9CA),
    error = Color(0xFFB3261E), onError = Color.White,
    errorContainer = Color(0xFFFBE3E0), onErrorContainer = Color(0xFF5E120D),
    inverseSurface = Ink, inverseOnSurface = Color.White, inversePrimary = AutoYellow,
)
private val Dark = darkColorScheme(
    primary = AutoYellow, onPrimary = Ink,
    primaryContainer = Color(0xFF1F1C10), onPrimaryContainer = Color(0xFFF7E9B0),
    secondaryContainer = Color(0xFF4A3F0C), onSecondaryContainer = Color(0xFFFFEFA8),
    background = Color(0xFF0D0C08), onBackground = Color(0xFFF3F0E4), surface = Color(0xFF0D0C08), onSurface = Color(0xFFF3F0E4),
    surfaceVariant = Color(0xFF26241A), onSurfaceVariant = Color(0xFFBDB8A5),
    surfaceContainerLow = Color(0xFF1C1A12), surfaceContainer = Color(0xFF26241A), surfaceContainerHighest = Color(0xFF343124),
    outline = Color(0xFF8F8A77), outlineVariant = Color(0xFF3A372A),
    error = Color(0xFFFFB4AB), onError = Color(0xFF5E120D),
    errorContainer = Color(0xFF5E1A14), onErrorContainer = Color(0xFFFFDAD5),
    inverseSurface = Color(0xFFF3F0E4), inverseOnSurface = Ink, inversePrimary = Ink,
)

@OptIn(ExperimentalTextApi::class)
private fun anek(weight: Int, width: Float = 100f) = Font(
    R.font.anek_latin, FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight), FontVariation.width(width)),
)
private val Text = FontFamily(anek(400), anek(500), anek(600), anek(700))
private val Tight = FontFamily(anek(700, 86f))

private val Type = Typography().run {
    fun TextStyle.set(size: Int, line: Int, weight: Int, family: FontFamily = Text) =
        copy(fontFamily = family, fontSize = size.sp, lineHeight = line.sp, fontWeight = FontWeight(weight), letterSpacing = 0.sp)
    copy(
        headlineLarge = headlineLarge.set(34, 42, 700, Tight).copy(letterSpacing = (-0.015).em),
        headlineMedium = headlineMedium.set(28, 36, 700, Tight).copy(letterSpacing = (-0.01).em),
        titleLarge = titleLarge.set(22, 28, 600), titleMedium = titleMedium.set(18, 24, 600),
        bodyLarge = bodyLarge.set(18, 26, 400), bodyMedium = bodyMedium.set(16, 22, 400), bodySmall = bodySmall.set(14, 19, 400),
        labelLarge = labelLarge.set(18, 24, 600), labelMedium = labelMedium.set(15, 20, 600),
    )
}

@Composable
fun AutoQrTheme(content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, typography = Type, content = content)
