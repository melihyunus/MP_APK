package com.sademuzik.player.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

private val dark = darkColorScheme(
    primary = Color(0xFFFF7A5C), onPrimary = Color(0xFF2B0A03),
    primaryContainer = Color(0xFF3A2019), onPrimaryContainer = Color(0xFFFFC9BB),
    secondaryContainer = Color(0xFF2A2329), onSecondaryContainer = Color(0xFFF1E7E4),
    background = Color(0xFF0F1014), onBackground = Color(0xFFF3F1EF),
    surface = Color(0xFF0F1014), onSurface = Color(0xFFF3F1EF),
    surfaceVariant = Color(0xFF1C1D24), onSurfaceVariant = Color(0xFFA3A2AB),
    surfaceContainerLowest = Color(0xFF0B0C0F), surfaceContainerLow = Color(0xFF17181E),
    surfaceContainer = Color(0xFF1C1D24), surfaceContainerHigh = Color(0xFF22232B), surfaceContainerHighest = Color(0xFF2B2C35),
    outline = Color(0xFF6C6B75), outlineVariant = Color(0xFF2B2C35),
)

private val light = lightColorScheme(
    primary = Color(0xFFCB3A20), onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE0D8), onPrimaryContainer = Color(0xFF6B1B0B),
    secondaryContainer = Color(0xFFF1E6E1), onSecondaryContainer = Color(0xFF2B2422),
    background = Color(0xFFFAF7F4), onBackground = Color(0xFF1B1A1C),
    surface = Color(0xFFFAF7F4), onSurface = Color(0xFF1B1A1C),
    surfaceVariant = Color(0xFFEFEAE6), onSurfaceVariant = Color(0xFF66626A),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF6F1ED),
    surfaceContainer = Color(0xFFF0EAE6), surfaceContainerHigh = Color(0xFFEAE4DF), surfaceContainerHighest = Color(0xFFE3DCD7),
    outline = Color(0xFF8B858A), outlineVariant = Color(0xFFE0D9D4),
)

private val type = Typography().run {
    copy(
        headlineMedium = headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.02).em),
        headlineSmall = headlineSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.01).em),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp),
        bodyLarge = bodyLarge.copy(fontWeight = FontWeight.Medium, letterSpacing = 0.sp),
    )
}

@Composable
fun SadeTheme(content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) dark else light, typography = type, content = content)
