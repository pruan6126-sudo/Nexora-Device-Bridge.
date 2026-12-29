package com.nexora.devicebridge.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val NexoraPurple = Color(0xFFB388FF)

private val NexoraDarkColors = darkColorScheme(
    primary = NexoraPurple,
    onPrimary = Color(0xFF1B1028),
    background = Color(0xFF0D0B12),
    surface = Color(0xFF19151F),
    surfaceVariant = Color(0xFF241D2E),
    onBackground = Color(0xFFF4EFFA),
    onSurface = Color(0xFFF4EFFA),
    onSurfaceVariant = Color(0xFFB8AFC3)
)

@Composable
fun NexoraTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = NexoraDarkColors,
        content = content
    )
}
