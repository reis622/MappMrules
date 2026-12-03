package com.notifyguard.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object Ng {
    val Bg = Color(0xFF121316)
    val Top = Color(0xFF18191D)
    val Card = Color(0xFF1E2025)
    val Border = Color(0xFF2A2D34)
    val Button = Color(0xFF1A1C20)
    val Accent = Color(0xFF2E6B8A)
    val ActiveIcon = Color(0xFF7EC8E8)
    val ActiveBorder = Color(0xFF3A7A99)
    val ActiveFill = Color(0xFF1A2E39)
    val Text = Color(0xFFE8EAED)
    val Secondary = Color(0xFF9AA0AC)
    val Muted = Color(0xFF6E7480)
    val Warn = Color(0xFFE0A35A)
    val Danger = Color(0xFFE07A7A)
    val Ok = Color(0xFF6CC28A)
    val Sheet = Color(0xFF1A1C20)
    val DangerFill = Color(0xFF2A1A1D)
    val DangerBorder = Color(0xFF7A3B3F)
}

private val scheme = darkColorScheme(
    primary = Ng.Accent, onPrimary = Color.White, secondary = Ng.ActiveIcon, onSecondary = Ng.Bg,
    background = Ng.Bg, onBackground = Ng.Text, surface = Ng.Top, onSurface = Ng.Text,
    surfaceVariant = Ng.Card, onSurfaceVariant = Ng.Secondary, outline = Ng.Border, outlineVariant = Ng.Border,
    surfaceContainer = Ng.Top, surfaceContainerHigh = Ng.Card, surfaceContainerLow = Ng.Bg,
    surfaceContainerHighest = Ng.Card, error = Ng.Danger,
)

private val typography = Typography(
    titleMedium = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Ng.Text),
    titleLarge = TextStyle(fontSize = 19.sp, fontWeight = FontWeight.SemiBold, color = Ng.Text),
    bodyMedium = TextStyle(fontSize = 13.sp, color = Ng.Secondary),
    bodySmall = TextStyle(fontSize = 12.sp, color = Ng.Muted),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium),
)

@Composable
fun NotifyGuardTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = typography, content = content)
}
