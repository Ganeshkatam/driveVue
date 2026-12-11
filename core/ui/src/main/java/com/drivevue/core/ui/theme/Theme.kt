package com.drivevue.core.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val DriveVueDarkColorScheme = darkColorScheme(
    primary = DriveVueRedAccent,
    onPrimary = DriveVueTextPrimary,
    secondary = DriveVueGold,
    background = DriveVueDarkBg,
    surface = DriveVueCardBg,
    onSurface = DriveVueTextPrimary
)

@Composable
fun DriveVueTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = DriveVueDarkColorScheme,
        content = content
    )
}
