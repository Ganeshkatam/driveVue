package com.drivevue.companion.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val CompanionDarkBg = Color(0xFF101217)
val CompanionCardBg = Color(0xFF1B1E26)
val CompanionCardBorder = Color(0xFF2C3240)
val CompanionRed = Color(0xFFE50914)
val CompanionGold = Color(0xFFF5C518)
val CompanionGreen = Color(0xFF00E676)
val CompanionTextPrimary = Color(0xFFFFFFFF)
val CompanionTextSecondary = Color(0xFF9EA6B8)

private val CompanionColorScheme = darkColorScheme(
    primary = CompanionRed,
    onPrimary = Color.White,
    secondary = CompanionGold,
    background = CompanionDarkBg,
    surface = CompanionCardBg,
    onSurface = Color.White
)

@Composable
fun DriveVueCompanionTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = CompanionColorScheme,
        content = content
    )
}

