package com.lilbean.keychain.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object LilBeanColors {
    // Tactile Split-Chassis x Warm Coral DeerFlow Palette
    val OledEspresso = Color(0xFF211B19)
    val OledObsidian = Color(0xFF0C0D10)
    val OledPhosphorWhite = Color(0xFFF5F0EB)
    val OledPhosphorMuted = Color(0xFFA89D96)

    // Romantic & Technical Dot-Matrix Accents
    val WarmCoralRose = Color(0xFFFF5A6E)
    val WarmCoralSoft = Color(0x33FF5A6E)
    val SignalCoral = Color(0xFFFF4D2D)
    val ChampagneGold = Color(0xFFE5C8A8)

    // Dual Hardware Chassis Finishes (Option 03)
    val CeramicStone = Color(0xFFE3DFD9)
    val CeramicStoneDark = Color(0xFFCFC9C0)
    val CeramicStoneBorder = Color(0xFFB5ADA4)
    val StoneInk = Color(0xFF2D2623)
    val StoneMuted = Color(0xFF695E58)

    val MatteObsidian = Color(0xFF17181C)
    val MatteObsidianLight = Color(0xFF25272E)
    val MatteObsidianBorder = Color(0xFF333640)

    // DeerFlow Inset Bento Tiles
    val DeerflowTile = Color(0xFF131417)
    val DeerflowTileBorder = Color(0xFF282A30)

    // Legacy compatibility aliases for secondary screens & tests
    val Cream = CeramicStone
    val CreamCard = Color(0xFF18191D)
    val Cocoa = OledPhosphorWhite
    val CocoaMuted = OledPhosphorMuted
    val Sage = WarmCoralRose
    val SageSoft = Color(0xFF252023)
    val Peach = SignalCoral
    val PeachSoft = Color(0xFF2A1E1E)
    val StrawberryMilk = Color(0xFFFDE2E4)
    val BabyRose = Color(0xFFFFCAD4)
    val FairyLilac = Color(0xFFE8DFF5)
    val HoneyButter = Color(0xFFFCF6BD)
    val OutlineSoft = DeerflowTileBorder
}

private val LilBeanDeerflowColorScheme = darkColorScheme(
    primary = LilBeanColors.WarmCoralRose,
    onPrimary = Color.White,
    primaryContainer = LilBeanColors.DeerflowTile,
    onPrimaryContainer = LilBeanColors.OledPhosphorWhite,
    secondary = LilBeanColors.SignalCoral,
    onSecondary = Color.White,
    secondaryContainer = LilBeanColors.PeachSoft,
    onSecondaryContainer = LilBeanColors.OledPhosphorWhite,
    background = LilBeanColors.OledEspresso,
    onBackground = LilBeanColors.OledPhosphorWhite,
    surface = LilBeanColors.DeerflowTile,
    onSurface = LilBeanColors.OledPhosphorWhite,
    surfaceVariant = LilBeanColors.MatteObsidianLight,
    onSurfaceVariant = LilBeanColors.OledPhosphorMuted,
    outline = LilBeanColors.DeerflowTileBorder,
    error = LilBeanColors.SignalCoral,
    onError = Color.White,
)

private val LilBeanTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = 1.sp,
        color = LilBeanColors.OledPhosphorWhite,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = 0.8.sp,
        color = LilBeanColors.OledPhosphorWhite,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        fontSize = 17.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.6.sp,
        color = LilBeanColors.OledPhosphorWhite,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        lineHeight = 19.sp,
        letterSpacing = 0.5.sp,
        color = LilBeanColors.OledPhosphorWhite,
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.4.sp,
        color = LilBeanColors.OledPhosphorWhite,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 21.sp,
        color = LilBeanColors.OledPhosphorWhite,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        color = LilBeanColors.OledPhosphorMuted,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 15.sp,
        color = LilBeanColors.OledPhosphorMuted,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.8.sp,
        color = LilBeanColors.OledPhosphorWhite,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.6.sp,
        color = LilBeanColors.OledPhosphorMuted,
    ),
)

private val LilBeanShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
)

@Composable
fun LilBeanTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LilBeanDeerflowColorScheme,
        typography = LilBeanTypography,
        shapes = LilBeanShapes,
        content = content,
    )
}
