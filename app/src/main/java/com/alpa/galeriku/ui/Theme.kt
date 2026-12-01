package com.alpa.galeriku.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

/** mode: 0 = ikut sistem, 1 = terang, 2 = gelap (abu-abu gelap), 3 = AMOLED (hitam pekat) */
@Composable
fun GalleryTheme(mode: Int, content: @Composable () -> Unit) {
    val dark = when (mode) {
        1 -> false
        2, 3 -> true
        else -> isSystemInDarkTheme()
    }
    val context = LocalContext.current
    val base = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> darkColorScheme()
        else -> lightColorScheme()
    }
    // Tema gelap: latar abu-abu gelap netral (aksen tetap dari warna sistem).
    val gray = if (dark) {
        base.copy(
            background = Color(0xFF1E1E1E),
            surface = Color(0xFF1E1E1E),
            surfaceDim = Color(0xFF1A1A1A),
            surfaceBright = Color(0xFF3A3A3A),
            surfaceContainerLowest = Color(0xFF181818),
            surfaceContainerLow = Color(0xFF222222),
            surfaceContainer = Color(0xFF282828),
            surfaceContainerHigh = Color(0xFF303030),
            surfaceContainerHighest = Color(0xFF383838),
            surfaceVariant = Color(0xFF3A3A3A),
            onBackground = Color(0xFFE6E6E6),
            onSurface = Color(0xFFE6E6E6),
            onSurfaceVariant = Color(0xFFC4C4C4),
            outline = Color(0xFF8C8C8C),
            outlineVariant = Color(0xFF444444),
        )
    } else {
        base
    }
    val scheme = if (mode == 3) {
        gray.copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceContainer = Color.Black,
            surfaceContainerLow = Color.Black,
            surfaceContainerLowest = Color.Black,
        )
    } else {
        gray
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
