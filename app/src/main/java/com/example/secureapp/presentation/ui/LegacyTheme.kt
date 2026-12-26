package com.example.secureapp.presentation.ui

import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.secureapp.R

/**
 * Design tokens mirrored 1:1 from the LEGACY login page (assets/login.html)
 * so the WebView login and the Compose app share one visual language.
 */
object LegacyColors {
    /* Core palette — Linen & Espresso */
    val Linen = Color(0xFFFAF7F2)        // app background
    val Espresso = Color(0xFF2C221E)     // primary ink / brand header
    val Terracotta = Color(0xFFB85D3B)   // accent
    val Clay = Color(0xFF6E625C)         // muted text
    val Sand = Color(0xFFE5DCD2)         // hairline borders
    val Subtle = Color(0xFFF2ECE3)       // soft fill / surface variant
    val LinenSoft = Color(0xFFF7F3ED)    // raised surface (low container)
    val SandDeep = Color(0xFFEDE5DA)     // pressed / high container
    val Card = Color(0xFFFFFFFF)         // card surface

    /* Espresso depths (hero gradient) */
    val EspressoDeep = Color(0xFF1B1411)
    val EspressoSoft = Color(0xFF3A2E28)

    /* Retail status badges */
    val BadgeInBg = Color(0xFFE8F3EC)
    val BadgeInFg = Color(0xFF1E5C3A)
    val BadgeLowBg = Color(0xFFFEF2E4)
    val BadgeLowFg = Color(0xFF9C5314)
    val BadgeOutBg = Color(0xFFFCEAEA)
    val BadgeOutFg = Color(0xFF9B2C2C)

    /* Soft tints for icon chips (derived from the accent family) */
    val TintTerracotta = Color(0xFFF6E7E0)
    val TintSage = Color(0xFFE6EFE9)
    val TintSageDeep = Color(0xFFDDE9E1)
    val SageInk = Color(0xFF2F5548)
    val TintSand = Color(0xFFF3EBE2)
    val TintClay = Color(0xFFEFE9E4)
}

/** Bundled brand typefaces with graceful system fallbacks. */
object LegacyFonts {
    val Serif = FontFamily(
        Font(R.font.playfair_display_semibold, FontWeight.SemiBold),
        Font(R.font.playfair_display_bold, FontWeight.Bold)
    )
    val Sans = FontFamily(
        Font(R.font.inter_regular, FontWeight.Normal),
        Font(R.font.inter_medium, FontWeight.Medium),
        Font(R.font.inter_semibold, FontWeight.SemiBold)
    )
}

/**
 * One uniform type scale for the whole app:
 * Playfair Display (editorial serif) for headings, Inter for everything else.
 * Sizes follow a single rhythm: 11 · 12 · 13 · 14 · 15 · 16 · 20 · 22 · 24 · 28 · 32.
 */
val LegacyTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = LegacyFonts.Serif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 32.sp,
        lineHeight = 38.sp
    ),
    headlineLarge = TextStyle(
        fontFamily = LegacyFonts.Serif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp,
        lineHeight = 34.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = LegacyFonts.Serif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 30.sp
    ),
    headlineSmall = TextStyle(
        fontFamily = LegacyFonts.Serif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp
    ),
    titleLarge = TextStyle(
        fontFamily = LegacyFonts.Serif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp
    ),
    titleMedium = TextStyle(
        fontFamily = LegacyFonts.Sans,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    titleSmall = TextStyle(
        fontFamily = LegacyFonts.Sans,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = LegacyFonts.Sans,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = LegacyFonts.Sans,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = LegacyFonts.Sans,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelLarge = TextStyle(
        fontFamily = LegacyFonts.Sans,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontFamily = LegacyFonts.Sans,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = LegacyFonts.Sans,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.2.sp
    )
)

/** Corner rhythm taken from the login page: 14px controls · 22px cards. */
val LegacyShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(22.dp)
)
