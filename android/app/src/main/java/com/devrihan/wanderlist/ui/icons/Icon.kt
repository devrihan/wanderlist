package com.devrihan.wanderlist.ui.icons

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** A Lucide icon: stroked paths on a 24×24 grid. */
@Immutable
class LucideIcon(vararg val d: String) {
    val paths: List<Path> by lazy { d.map { PathParser().parsePathString(it).toPath() } }
}

/**
 * Draws a Lucide icon like lucide-react does: round caps and joins, stroke scaling with size.
 * [rotation] in degrees (e.g. Navigation2 `rotate-45`).
 */
@Composable
fun Icon(
    icon: LucideIcon,
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    strokeWidth: Float = 2f,
    rotation: Float = 0f,
) {
    Canvas(modifier.size(size)) {
        val k = this.size.minDimension / 24f
        rotate(rotation) {
            scale(k, k, pivot = androidx.compose.ui.geometry.Offset.Zero) {
                val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
                for (p in icon.paths) drawPath(p, color, style = stroke)
            }
        }
    }
}

/** Loader2 with `animate-spin` (1 s linear). */
@Composable
fun Spinner(color: Color, modifier: Modifier = Modifier, size: Dp = 20.dp, strokeWidth: Float = 2f) {
    val t = rememberInfiniteTransition(label = "spin")
    val angle by t.animateFloat(0f, 360f, infiniteRepeatable(tween(1000, easing = LinearEasing), RepeatMode.Restart), label = "spin")
    Icon(Lucide.Loader2, color, modifier, size, strokeWidth, rotation = angle)
}
