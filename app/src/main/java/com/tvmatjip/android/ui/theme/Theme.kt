package com.tvmatjip.android.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val TvMatjipColors = lightColorScheme(
    primary = Color(0xFFE8462F),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFDAD3),
    onPrimaryContainer = Color(0xFF3C0800),
    secondary = Color(0xFF77574E),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFFDBCF),
    onSecondaryContainer = Color(0xFF2C160F),
    tertiary = Color(0xFF6C5D2F),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFF6E1A7),
    onTertiaryContainer = Color(0xFF241A00),
    background = Color(0xFFFDF8F4),
    onBackground = Color(0xFF221A17),
    surface = Color(0xFFFFFBF8),
    onSurface = Color(0xFF221A17),
    surfaceVariant = Color(0xFFF4E0DA),
    onSurfaceVariant = Color(0xFF52443F),
    outline = Color(0xFF85736D),
    outlineVariant = Color(0xFFD8C2BC)
)

@Composable
fun TvMatjipTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = TvMatjipColors,
        content = content
    )
}
