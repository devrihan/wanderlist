package com.devrihan.wanderlist.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.devrihan.wanderlist.R
import com.devrihan.wanderlist.data.CategoryId

/** Every colour token from the web app's index.css, for one theme. */
@Immutable
data class WlColors(
    val dark: Boolean,
    val paper: Color,
    val paper2: Color,
    val ink: Color,
    val ink2: Color,
    val ink3: Color,
    val line: Color,
    val surface: Color,
    val accent: Color,
    val accent2: Color,
    val accentInk: Color,
    // glass
    val glassBg: Color,
    val glassStrong: Color,
    val glassRim: Color,
    val glassEdge: Color,
    val glassHi: Color,
    val glassShadow: Color,
    val sheen: Color,
    val scrim: Color,
    val sheetBg: Color,
    val glassSolid: Color,
    val sheetSolid: Color,
    // ambient light behind the glass
    val amb1: Color,
    val amb2: Color,
    val amb3: Color,
    // categories: soft tile + strong ink
    val catTint: Map<CategoryId, Color>,
    val catInk: Map<CategoryId, Color>,
    // status colours (Tailwind names, dark overrides from index.css)
    val emerald50: Color,
    val emerald600: Color,
    val emerald700: Color,
    val red50: Color,
    val red500: Color,
    val red600: Color,
    val amber50: Color,
    val amber700: Color,
    val amber800: Color,
    /** `bg-amber-500/15` */
    val amberChip: Color,
    /** `text-amber-700 dark:text-amber-300` */
    val amberChipText: Color,
    val amber400: Color,
    val blue500: Color,
) {
    fun tint(c: CategoryId) = catTint.getValue(c)
    fun catInk(c: CategoryId) = catInk.getValue(c)
}

private fun rgba(r: Int, g: Int, b: Int, a: Float) = Color(r, g, b, (a * 255).toInt().coerceIn(0, 255))

val LightColors = WlColors(
    dark = false,
    paper = Color(0xFFF6F1EA),
    paper2 = rgba(120, 100, 80, 0.09f),
    ink = Color(0xFF1C1917),
    ink2 = Color(0xFF57534E),
    ink3 = Color(0xFF8F8780),
    line = rgba(120, 100, 80, 0.16f),
    surface = rgba(255, 255, 255, 0.74f),
    accent = Color(0xFFFF4F8B),
    accent2 = Color(0xFFFF8AB3),
    accentInk = Color(0xFFBE185D),
    glassBg = rgba(255, 255, 255, 0.55f),
    glassStrong = rgba(255, 255, 255, 0.78f),
    glassRim = rgba(255, 255, 255, 0.75f),
    glassEdge = rgba(120, 100, 80, 0.12f),
    glassHi = rgba(255, 255, 255, 0.95f),
    glassShadow = rgba(70, 40, 30, 0.2f),
    sheen = rgba(255, 255, 255, 0.65f),
    scrim = rgba(28, 25, 23, 0.32f),
    sheetBg = rgba(250, 246, 241, 0.82f),
    glassSolid = rgba(252, 249, 245, 0.96f),
    sheetSolid = Color(0xFFFAF6F1),
    amb1 = rgba(255, 79, 139, 0.2f),
    amb2 = rgba(183, 148, 255, 0.2f),
    amb3 = rgba(255, 210, 122, 0.24f),
    catTint = mapOf(
        CategoryId.place to Color(0xFFFFE0EC),
        CategoryId.cafe to Color(0xFFF1E4D3),
        CategoryId.food to Color(0xFFFFE9B8),
        CategoryId.activity to Color(0xFFE6DEFF),
        CategoryId.nature to Color(0xFFDDF3E4),
        CategoryId.other to Color(0xFFE3ECF7),
    ),
    catInk = mapOf(
        CategoryId.place to Color(0xFFBE185D),
        CategoryId.cafe to Color(0xFF8A5A2B),
        CategoryId.food to Color(0xFFA16207),
        CategoryId.activity to Color(0xFF6D28D9),
        CategoryId.nature to Color(0xFF15803D),
        CategoryId.other to Color(0xFF1D4ED8),
    ),
    emerald50 = Color(0xFFECFDF5),
    emerald600 = Color(0xFF059669),
    emerald700 = Color(0xFF047857),
    red50 = Color(0xFFFEF2F2),
    red500 = Color(0xFFEF4444),
    red600 = Color(0xFFDC2626),
    amber50 = Color(0xFFFFFBEB),
    amber700 = Color(0xFFB45309),
    amber800 = Color(0xFF92400E),
    amberChip = rgba(245, 158, 11, 0.15f),
    amberChipText = Color(0xFFB45309),
    amber400 = Color(0xFFFBBF24),
    blue500 = Color(0xFF3B82F6),
)

val DarkColors = WlColors(
    dark = true,
    paper = Color(0xFF09090F),
    paper2 = rgba(255, 255, 255, 0.07f),
    ink = Color(0xFFF5F2F8),
    ink2 = Color(0xFFB8B3C4),
    ink3 = Color(0xFF827D8F),
    line = rgba(255, 255, 255, 0.11f),
    surface = rgba(255, 255, 255, 0.055f),
    accent = Color(0xFFFF5C96),
    accent2 = Color(0xFFFF8AB3),
    accentInk = Color(0xFFFF8FB8),
    glassBg = rgba(28, 26, 40, 0.5f),
    glassStrong = rgba(30, 28, 42, 0.78f),
    glassRim = rgba(255, 255, 255, 0.14f),
    glassEdge = rgba(255, 255, 255, 0.08f),
    glassHi = rgba(255, 255, 255, 0.2f),
    glassShadow = rgba(0, 0, 0, 0.55f),
    sheen = rgba(255, 255, 255, 0.07f),
    scrim = rgba(0, 0, 0, 0.55f),
    sheetBg = rgba(20, 19, 30, 0.78f),
    glassSolid = rgba(30, 28, 42, 0.96f),
    sheetSolid = Color(0xFF15141E),
    amb1 = rgba(255, 79, 139, 0.24f),
    amb2 = rgba(124, 92, 255, 0.3f),
    amb3 = rgba(56, 189, 248, 0.14f),
    catTint = mapOf(
        CategoryId.place to rgba(255, 92, 150, 0.16f),
        CategoryId.cafe to rgba(214, 160, 108, 0.16f),
        CategoryId.food to rgba(250, 204, 21, 0.14f),
        CategoryId.activity to rgba(167, 139, 250, 0.18f),
        CategoryId.nature to rgba(74, 222, 128, 0.14f),
        CategoryId.other to rgba(96, 165, 250, 0.16f),
    ),
    catInk = mapOf(
        CategoryId.place to Color(0xFFFF9CC0),
        CategoryId.cafe to Color(0xFFE8BD8F),
        CategoryId.food to Color(0xFFFCD34D),
        CategoryId.activity to Color(0xFFC4B5FD),
        CategoryId.nature to Color(0xFF86EFAC),
        CategoryId.other to Color(0xFF93C5FD),
    ),
    emerald50 = rgba(16, 185, 129, 0.14f),
    emerald600 = Color(0xFF34D399),
    emerald700 = Color(0xFF6EE7B7),
    red50 = rgba(244, 63, 94, 0.14f),
    red500 = Color(0xFFFB7185),
    red600 = Color(0xFFFB7185),
    amber50 = rgba(245, 158, 11, 0.14f),
    amber700 = Color(0xFFFCD34D),
    amber800 = Color(0xFFFDE68A),
    amberChip = rgba(245, 158, 11, 0.15f),
    amberChipText = Color(0xFFFCD34D),
    amber400 = Color(0xFFFBBF24),
    blue500 = Color(0xFF3B82F6),
)

val LocalWl = staticCompositionLocalOf { LightColors }

/** Theme tokens: `Wl.c.ink`, `Wl.c.accent`… */
object Wl {
    val c: WlColors
        @Composable @ReadOnlyComposable get() = LocalWl.current
}

@Composable
fun WanderlistTheme(dark: Boolean, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalWl provides if (dark) DarkColors else LightColors, content = content)
}

// ── type ─────────────────────────────────────────────────────────────────────

private fun jakarta(w: Int) = Font(R.font.plus_jakarta_sans, FontWeight(w), FontStyle.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(w)))

val Sans = FontFamily(jakarta(300), jakarta(400), jakarta(500), jakarta(600), jakarta(700), jakarta(800))
val Serif = FontFamily(
    Font(R.font.instrument_serif, FontWeight.Normal, FontStyle.Normal),
    Font(R.font.instrument_serif_italic, FontWeight.Normal, FontStyle.Italic),
)

/** Tailwind weights. */
object W {
    val Medium = FontWeight(500)
    val Semibold = FontWeight(600)
    val Bold = FontWeight(700)
    val Extrabold = FontWeight(800)
    val Normal = FontWeight(400)
}

private val centered = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

/**
 * A text style like the web's: Plus Jakarta Sans, CSS's default 1.5 line height unless given.
 * `tracking` is letter-spacing in em (Tailwind tracking-tight = -0.025).
 */
fun sans(
    size: Float,
    weight: FontWeight = W.Normal,
    lineHeight: Float = 1.5f,
    tracking: Float = 0f,
    color: Color = Color.Unspecified,
): TextStyle = TextStyle(
    fontFamily = Sans,
    fontSize = size.sp,
    fontWeight = weight,
    lineHeight = lineHeight.em,
    letterSpacing = if (tracking == 0f) TextUnit.Unspecified else tracking.em,
    lineHeightStyle = centered,
    color = color,
)

fun serif(size: Float, italic: Boolean = false, lineHeight: Float = 1.5f, tracking: Float = 0f, color: Color = Color.Unspecified): TextStyle = TextStyle(
    fontFamily = Serif,
    fontSize = size.sp,
    fontWeight = FontWeight.Normal,
    fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
    lineHeight = lineHeight.em,
    letterSpacing = if (tracking == 0f) TextUnit.Unspecified else tracking.em,
    lineHeightStyle = centered,
    color = color,
)

/** Tailwind `tracking-tight`. */
const val TIGHT = -0.025f
