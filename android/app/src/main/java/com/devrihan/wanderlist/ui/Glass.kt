package com.devrihan.wanderlist.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.draw.innerShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.LinearGradientShader
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.devrihan.wanderlist.ui.theme.Wl
import com.devrihan.wanderlist.ui.theme.WlColors
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

// ── CSS helpers ─────────────────────────────────────────────────────────────

/**
 * `linear-gradient(<angle>deg, …)` exactly as CSS lays it out: the gradient line runs through
 * the centre at that angle and is long enough to reach the corners.
 */
@Stable
class CssLinearGradient(private val angleDeg: Float, private val stops: List<Pair<Float, Color>>) : ShaderBrush() {
    override fun createShader(size: Size): Shader {
        val rad = Math.toRadians(angleDeg.toDouble())
        val dx = sin(rad).toFloat()
        val dy = -cos(rad).toFloat()
        val len = abs(size.width * dx) + abs(size.height * dy)
        val c = Offset(size.width / 2, size.height / 2)
        val half = Offset(dx * len / 2, dy * len / 2)
        return LinearGradientShader(c - half, c + half, stops.map { it.second }, stops.map { it.first })
    }

    override fun equals(other: Any?) = other is CssLinearGradient && other.angleDeg == angleDeg && other.stops == stops
    override fun hashCode() = angleDeg.hashCode() * 31 + stops.hashCode()
}

fun cssLinear(angleDeg: Float, vararg stops: Pair<Float, Color>) = CssLinearGradient(angleDeg, stops.toList())

/** `<color> → transparent` without the grey fringe a plain transparent stop gives. */
fun Color.fade() = copy(alpha = 0f)

/** framer-motion's spring(stiffness, damping, mass) in Compose terms. */
fun <T> framerSpring(stiffness: Float, damping: Float, mass: Float = 1f): SpringSpec<T> =
    spring(dampingRatio = damping / (2f * sqrt(stiffness * mass)), stiffness = stiffness / mass)

/** cubic-bezier(0.32, 0.72, 0, 1) used across the app. */
val EaseIos = androidx.compose.animation.core.CubicBezierEasing(0.32f, 0.72f, 0f, 1f)

private fun shadow(blur: Dp, color: Color, spread: Dp = 0.dp, y: Dp = 0.dp, x: Dp = 0.dp) =
    Shadow(radius = blur, color = color, spread = spread, offset = DpOffset(x, y))

// ── surfaces ────────────────────────────────────────────────────────────────

/**
 * `bg-surface card-shadow`: glass card without blur — translucent fill, a lit top rim, a soft
 * sheen from the top-left and a floating shadow.
 */
@Composable
fun Modifier.card(shape: Shape): Modifier {
    val c = Wl.c
    return card(shape, c)
}

fun Modifier.card(shape: Shape, c: WlColors): Modifier = this
    .dropShadow(shape, shadow(28.dp, c.glassShadow, spread = (-14).dp, y = 10.dp))
    .background(c.surface, shape)
    .background(cssLinear(155f, 0f to c.sheen, 0.42f to c.sheen.fade()), shape)
    .border(1.dp, c.glassEdge, shape)
    .innerShadow(shape, shadow(0.dp, c.glassHi, y = 1.dp))

/**
 * `.glass` / `.glass-strong` as the Android app draws them (lite mode): the same rim, sheen and
 * shadow over a near-opaque fill instead of a live blur.
 */
@Composable
fun Modifier.glass(shape: Shape): Modifier {
    val c = Wl.c
    return this
        .dropShadow(shape, shadow(32.dp, c.glassShadow, spread = (-12).dp, y = 12.dp))
        .background(c.glassSolid, shape)
        .background(cssLinear(160f, 0f to c.sheen, 0.55f to c.sheen.fade()), shape)
        .border(1.dp, c.glassRim, shape)
        .innerShadow(shape, shadow(0.5.dp, c.glassHi, y = 1.dp))
        .innerShadow(shape, shadow(1.dp, Color.Black.copy(alpha = 0.04f), y = (-1).dp))
}

/** Accent "gel" button: coloured glass with a specular highlight. */
@Composable
fun Modifier.gel(shape: Shape): Modifier {
    val c = Wl.c
    return this
        .dropShadow(shape, shadow(24.dp, Color(255, 79, 139).copy(alpha = 0.55f), spread = (-8).dp, y = 10.dp))
        .background(cssLinear(135f, 0f to c.accent, 1f to Color(0xFFFF7AA8)), shape)
        .background(cssLinear(180f, 0f to Color.White.copy(alpha = 0.35f), 0.5f to Color.White.copy(alpha = 0f)), shape)
        .innerShadow(shape, shadow(0.5.dp, Color.White.copy(alpha = 0.6f), y = 1.dp))
        .innerShadow(shape, shadow(4.dp, Color(160, 20, 70).copy(alpha = 0.25f), y = (-2).dp))
}

/** `bg-ink`: primary ink buttons, with the same glassy lip as the gel buttons. */
@Composable
fun Modifier.inkFill(shape: Shape): Modifier {
    val c = Wl.c
    return this
        .dropShadow(shape, shadow(22.dp, c.glassShadow, spread = (-10).dp, y = 10.dp))
        .background(c.ink, shape)
        .background(cssLinear(180f, 0f to Color.White.copy(alpha = 0.16f), 0.55f to Color.White.copy(alpha = 0f)), shape)
        .innerShadow(shape, shadow(0.5.dp, Color.White.copy(alpha = 0.28f), y = 1.dp))
}

/** Ambient colour behind everything, so the glass has something to refract. */
fun Modifier.ambient(c: WlColors): Modifier = drawBehind {
    drawRect(c.paper)
    // CSS paints the first gradient on top, so draw them last-to-first.
    fun blob(cxFrac: Float, cyFrac: Float, rxFrac: Float, ryFrac: Float, color: Color) {
        val rx = size.width * rxFrac
        val ry = size.height * ryFrac
        translate(size.width * cxFrac, size.height * cyFrac) {
            scale(1f, ry / rx, pivot = Offset.Zero) {
                drawCircle(
                    Brush.radialGradient(0f to color, 0.7f to color.fade(), 1f to color.fade(), center = Offset.Zero, radius = rx),
                    radius = rx,
                    center = Offset.Zero,
                )
            }
        }
    }
    blob(0.8f, 1f, 0.7f, 0.4f, c.amb3)
    blob(0f, 0.35f, 0.55f, 0.45f, c.amb2)
    blob(1f, 0f, 0.6f, 0.4f, c.amb1)
}

// ── interaction ─────────────────────────────────────────────────────────────

/**
 * Clickable without ripple (the web app has none), shrinking to [scale] while pressed like
 * framer-motion's `whileTap`.
 */
@Composable
fun Modifier.press(
    enabled: Boolean = true,
    scale: Float = 0.97f,
    onClick: () -> Unit,
): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val s by animateFloatAsState(
        if (pressed && enabled) scale else 1f,
        framerSpring(500f, 30f),
        label = "press",
    )
    return this
        .graphicsLayer { scaleX = s; scaleY = s }
        .clickable(interactionSource = source, indication = null, enabled = enabled, onClick = onClick)
}

/** Plain clickable, no ripple, no scale (buttons that only change colour). */
@Composable
fun Modifier.tapArea(enabled: Boolean = true, onClick: () -> Unit): Modifier =
    clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, enabled = enabled, onClick = onClick)

val SpringDefault = spring<Float>(Spring.DampingRatioNoBouncy, Spring.StiffnessMedium)
