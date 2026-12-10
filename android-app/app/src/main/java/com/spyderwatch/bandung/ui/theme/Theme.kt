package com.spyderwatch.bandung.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object SpiderColors {
    val BgDeep = Color(0xFF060913)
    val SurfaceNavy = Color(0xFF0B1120)
    val CardNavy = Color(0xFF111C35)
    val BorderSlate = Color(0xFF1E293B)
    val InkBlack = Color(0xFF000000)
    val SpiderCrimson = Color(0xFFE11D48)
    val ComicAmber = Color(0xFFF59E0B)
    val ElectricBlue = Color(0xFF38BDF8)
    val EmeraldGreen = Color(0xFF10B981)
    val TextPrimary = Color(0xFFF8FAFC)
    val TextSecondary = Color(0xFF94A3B8)
}

private val SpyderDarkScheme = darkColorScheme(
    primary = SpiderColors.SpiderCrimson,
    onPrimary = Color.White,
    secondary = SpiderColors.ElectricBlue,
    onSecondary = SpiderColors.BgDeep,
    tertiary = SpiderColors.ComicAmber,
    onTertiary = SpiderColors.BgDeep,
    background = SpiderColors.BgDeep,
    onBackground = SpiderColors.TextPrimary,
    surface = SpiderColors.SurfaceNavy,
    onSurface = SpiderColors.TextPrimary,
    surfaceVariant = SpiderColors.CardNavy,
    onSurfaceVariant = SpiderColors.TextSecondary,
    outline = SpiderColors.BorderSlate,
    error = SpiderColors.SpiderCrimson
)

@Composable
fun SpyderWatchTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SpyderDarkScheme,
        content = content
    )
}
