package com.pdb.drivetube.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.pdb.drivetube.R

/** "Noir & Or": true black, ivory text, one gold accent for the main action and what plays. */
object Lux {
    val Gold = Color(0xFFEBB30A)
    val Black = Color(0xFF0A0A0A)
    val Surface = Color(0xFF141414)   // player bar, cards
    val Field = Color(0xFF161616)     // search field, segmented switch
    val Raised = Color(0xFF1C1C1C)    // sheets, dialogs
    val Line = Color(0xFF2A2A2A)
    val LineStrong = Color(0xFF3A3A3A)
    val Ivory = Color(0xFFF5F1E8)
    val Soft = Color(0xFFD9D9D9)
    val Muted = Color(0xFFA3A3A3)
    val Faint = Color(0xFF8C8C8C)
    val Danger = Color(0xFFE0896F)
}

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private fun playfair(weight: FontWeight) = Font(
    R.font.playfair_display,
    weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
)

val Playfair = FontFamily(playfair(FontWeight.Medium), playfair(FontWeight.SemiBold), playfair(FontWeight.Bold))

val BeVietnam = FontFamily(
    Font(R.font.be_vietnam_pro_regular, FontWeight.Normal),
    Font(R.font.be_vietnam_pro_medium, FontWeight.Medium),
    Font(R.font.be_vietnam_pro_semibold, FontWeight.SemiBold),
    Font(R.font.be_vietnam_pro_semibold, FontWeight.Bold),
)

private fun sans(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = BeVietnam, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight)

private fun serif(size: Int, line: Int) =
    TextStyle(fontFamily = Playfair, fontSize = size.sp, lineHeight = line.sp, fontWeight = FontWeight.SemiBold)

private val LuxType = Typography(
    displaySmall = serif(34, 40),
    headlineLarge = serif(34, 40),
    headlineMedium = serif(30, 36),
    headlineSmall = serif(26, 32),
    titleLarge = serif(24, 30),
    titleMedium = sans(15, 21, FontWeight.SemiBold),
    titleSmall = sans(14, 20, FontWeight.SemiBold),
    bodyLarge = sans(16, 24),
    bodyMedium = sans(14, 20),
    bodySmall = sans(13, 18),
    labelLarge = sans(14, 20, FontWeight.SemiBold),
    labelMedium = sans(12, 16, FontWeight.Medium),
    labelSmall = sans(11, 16, FontWeight.Medium).copy(letterSpacing = 2.4.sp),
)

@Composable
fun DriveTubeTheme(content: @Composable () -> Unit) {
    // Always dark with true black: on the A50's AMOLED screen black pixels are off,
    // which saves battery and is easier on the eyes at night in the car.
    val scheme = darkColorScheme(
        primary = Lux.Gold, onPrimary = Lux.Black,
        primaryContainer = Lux.Gold, onPrimaryContainer = Lux.Black,
        secondary = Lux.Gold, onSecondary = Lux.Black,
        secondaryContainer = Lux.Raised, onSecondaryContainer = Lux.Ivory,
        background = Lux.Black, onBackground = Lux.Ivory,
        surface = Lux.Black, onSurface = Lux.Ivory,
        surfaceVariant = Lux.Field, onSurfaceVariant = Lux.Muted,
        surfaceContainerLowest = Lux.Black,
        surfaceContainerLow = Lux.Surface,
        surfaceContainer = Lux.Surface,
        surfaceContainerHigh = Lux.Raised,
        surfaceContainerHighest = Lux.Raised,
        outline = Lux.Muted, outlineVariant = Lux.Line,
        error = Lux.Danger, onError = Lux.Black,
    )
    MaterialTheme(colorScheme = scheme, typography = LuxType, content = content)
}
