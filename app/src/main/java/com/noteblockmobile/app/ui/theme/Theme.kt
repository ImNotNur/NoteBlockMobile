package com.noteblockmobile.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object StudioColors {
    val BgDark = Color(0xFF12151C)
    val Surface = Color(0xFF1A1F2B)
    val SurfaceElevated = Color(0xFF232A38)
    val Border = Color(0xFF2F384A)
    val Emerald = Color(0xFF22C55E)
    val Redstone = Color(0xFFEF4444)
    val Gold = Color(0xFFFACC15)
    val Diamond = Color(0xFF38BDF8)
    val TextPrimary = Color(0xFFF1F5F9)
    val TextSecondary = Color(0xFF94A3B8)
    val Playhead = Color(0xFFF59E0B)
    val PianoWhite = Color(0xFFF8FAFC)
    val PianoWhitePressed = Color(0xFFBAE6FD)
    val PianoBlack = Color(0xFF1E293B)
    val PianoBlackPressed = Color(0xFF0EA5E9)
}

private val DarkPalette = darkColorScheme(
    primary = StudioColors.Emerald,
    onPrimary = Color(0xFF062111),
    secondary = StudioColors.Diamond,
    onSecondary = Color(0xFF082F49),
    tertiary = StudioColors.Gold,
    background = StudioColors.BgDark,
    onBackground = StudioColors.TextPrimary,
    surface = StudioColors.Surface,
    onSurface = StudioColors.TextPrimary,
    surfaceVariant = StudioColors.SurfaceElevated,
    onSurfaceVariant = StudioColors.TextSecondary,
    error = StudioColors.Redstone,
    outline = StudioColors.Border
)

@Composable
fun NoteBlockMobileTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkPalette,
        content = content
    )
}
