package com.archivpn.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Bg = Color(0xFF0B0D14)
val CardBg = Color(0xFF151A26)
val Neon = Color(0xFF00F0FF)
val Magenta = Color(0xFFFF2BD6)
val Green = Color(0xFF39FF88)
val Red = Color(0xFFFF4D6D)

@Composable
fun ArchivpnTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Neon, secondary = Magenta, background = Bg, surface = CardBg,
            onPrimary = Color.Black, onBackground = Color.White, onSurface = Color.White
        ), content = content
    )
}
