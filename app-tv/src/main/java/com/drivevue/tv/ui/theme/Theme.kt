package com.drivevue.tv.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val DarkColorScheme = darkColorScheme(
    primary = DriveVueRedAccent,
    onPrimary = DriveVueTextPrimary,
    secondary = DriveVueGold,
    background = DriveVueDarkBg,
    surface = DriveVueCardBg,
    onSurface = DriveVueTextPrimary
)

@Composable
fun DriveVueTvTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = DarkColorScheme,
        content = content
    )
}

