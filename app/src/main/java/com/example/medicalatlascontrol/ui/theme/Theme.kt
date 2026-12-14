package com.example.medicalatlascontrol.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val AtlasColors = lightColorScheme(
    primary = Color(0xFF126E70), onPrimary = Color.White,
    primaryContainer = Color(0xFFDCEEEE), onPrimaryContainer = Color(0xFF183446),
    secondary = Color(0xFF546875), secondaryContainer = Color(0xFFE2EDEF),
    onSecondaryContainer = Color(0xFF183446),
    background = Color(0xFFF3F6F7), onBackground = Color(0xFF183446),
    surface = Color.White, onSurface = Color(0xFF183446),
    onSurfaceVariant = Color(0xFF546875), outline = Color(0xFFAEBFC6),
    outlineVariant = Color(0xFFD6E0E4), error = Color(0xFFB22C38),
    errorContainer = Color(0xFFFFF0F0), onErrorContainer = Color(0xFF9A2631)
)

@Suppress("UNUSED_PARAMETER")
@Composable
fun MedicalAtlasControlTheme(
    darkTheme: Boolean = false, dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    MaterialTheme(colorScheme = AtlasColors, typography = Typography, content = content)
}
