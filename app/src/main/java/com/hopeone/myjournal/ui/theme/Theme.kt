package com.hopeone.myjournal.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

private val DarkColorScheme = darkColorScheme(
    primary = Purple80,
    secondary = PurpleGrey80,
    tertiary = Pink80
)

private val LightColorScheme = lightColorScheme(
    primary = DayoraBlue,
    onPrimary = DayoraCard,
    primaryContainer = DayoraSelected,
    onPrimaryContainer = DayoraBlue,
    secondary = DayoraBlue,
    onSecondary = DayoraCard,
    secondaryContainer = DayoraSelected,
    onSecondaryContainer = DayoraBlue,
    background = DayoraBackground,
    onBackground = DayoraText,
    surface = DayoraBackground,
    onSurface = DayoraText,
    onSurfaceVariant = DayoraSecondaryText,
    surfaceVariant = DayoraSelected,
    surfaceContainerLow = DayoraCard,
    surfaceContainer = DayoraCard,
    surfaceContainerHigh = DayoraCard,
    outline = DayoraSecondaryText,
    outlineVariant = DayoraOutline,
    surfaceTint = DayoraBlue,
)

@Composable
fun DayoraTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    // 밝은 테마에는 지정된 팔레트를 적용하고, 기존 동적 색상은 다크 모드에서 유지한다.
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        darkTheme && dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            dynamicDarkColorScheme(LocalContext.current)

        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}