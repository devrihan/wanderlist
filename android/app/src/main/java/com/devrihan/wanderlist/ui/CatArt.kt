package com.devrihan.wanderlist.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.devrihan.wanderlist.data.CategoryId

/** Category art plus a few extra illustrations (same names as the web's CatArt). */
enum class Art { place, cafe, food, activity, nature, other, map, flag, camera, search, offline }

fun CategoryId.art(): Art = Art.valueOf(name)

/**
 * Small glossy illustrations used instead of emoji. Each is drawn on a 48×48 grid with its own
 * gradients and a soft top-left highlight, so they sit well on glass.
 */
@Composable
fun CatArt(name: Art, size: Dp = 28.dp, modifier: Modifier = Modifier) {
    val ops = artOps(name)
    Canvas(modifier.size(size)) { drawArt(ops) }
}

@Composable
fun CatArt(name: CategoryId, size: Dp = 28.dp, modifier: Modifier = Modifier) = CatArt(name.art(), size, modifier)

fun DrawScope.drawArt(ops: List<Op>) {
    val k = size.minDimension / 48f
    scale(k, k, pivot = Offset.Zero) {
        for (op in ops) {
            op.fill?.let { drawPath(op.path, it.brush(op.bounds), alpha = op.opacity * it.alpha, style = Fill) }
            op.stroke?.let {
                drawPath(
                    op.path,
                    it.brush(op.bounds),
                    alpha = op.opacity * it.alpha,
                    style = Stroke(width = op.strokeWidth, cap = op.cap, pathEffect = op.dash?.let { d -> PathEffect.dashPathEffect(d) }),
                )
            }
        }
    }
}

// ── tiny SVG model ──────────────────────────────────────────────────────────

sealed interface Paint {
    val alpha: Float
    fun brush(bounds: Rect): Brush
}

class Solid(private val color: Color, override val alpha: Float = 1f) : Paint {
    private val b = androidx.compose.ui.graphics.SolidColor(color)
    override fun brush(bounds: Rect) = b
}

/** linearGradient in objectBoundingBox units from (0,0) to (x2,y2). */
class Lin(private val a: Color, private val b: Color, private val x2: Float = 0f, private val y2: Float = 1f) : Paint {
    override val alpha = 1f
    override fun brush(bounds: Rect) = Brush.linearGradient(
        listOf(a, b),
        start = bounds.topLeft,
        end = Offset(bounds.left + bounds.width * x2, bounds.top + bounds.height * y2),
    )
}

/** radialGradient with default (50% / 50% / 50%) geometry. */
class Rad(private val a: Color, private val b: Color) : Paint {
    override val alpha = 1f
    override fun brush(bounds: Rect) = Brush.radialGradient(listOf(a, b), center = bounds.center, radius = maxOf(bounds.width, bounds.height) / 2f)
}

class Op(
    val path: Path,
    val fill: Paint? = null,
    val stroke: Paint? = null,
    val strokeWidth: Float = 1f,
    val cap: StrokeCap = StrokeCap.Butt,
    val dash: FloatArray? = null,
    val opacity: Float = 1f,
) {
    val bounds: Rect = path.getBounds()
}

private fun d(s: String) = PathParser().parsePathString(s).toPath()
private fun circle(cx: Float, cy: Float, r: Float) = Path().apply { addOval(Rect(cx - r, cy - r, cx + r, cy + r)) }
private fun ellipse(cx: Float, cy: Float, rx: Float, ry: Float) = Path().apply { addOval(Rect(cx - rx, cy - ry, cx + rx, cy + ry)) }
private fun rect(x: Float, y: Float, w: Float, h: Float, rx: Float) =
    Path().apply { addRoundRect(RoundRect(Rect(x, y, x + w, y + h), CornerRadius(rx, rx))) }

private fun hex(v: Long) = Color(v or 0xFF000000)
private val white = Color.White
private val gloss = Lin(Color.White.copy(alpha = 0.75f), Color.White.copy(alpha = 0f))
private val R = StrokeCap.Round

private val cache = HashMap<Art, List<Op>>()

fun artOps(name: Art): List<Op> = cache.getOrPut(name) { build(name) }

private fun build(name: Art): List<Op> = when (name) {
    Art.cafe -> listOf(
        Op(d("M18 9c-2 2.5 2 4 0 7M24 7c-2 3 2 4.5 0 8M30 9c-2 2.5 2 4 0 7"), stroke = Solid(hex(0xc9a37e)), strokeWidth = 2f, cap = R, opacity = 0.8f),
        Op(ellipse(24f, 39f, 17f, 4.5f), fill = Lin(hex(0xfff6ec), hex(0xe3c9aa))),
        Op(d("M35 23h2.5a5 5 0 0 1 0 10H34"), stroke = Solid(hex(0xd9b48c)), strokeWidth = 3f),
        Op(d("M11 20h26l-2.2 13.5A6 6 0 0 1 28.9 38h-9.8a6 6 0 0 1-5.9-4.5z"), fill = Lin(hex(0xf7e7d4), hex(0xd9b48c))),
        Op(ellipse(24f, 20.5f, 13f, 3.2f), fill = Lin(hex(0x8a5a2b), hex(0x4a2c12))),
        Op(d("M14 22h9l-1.5 12h-4.2a3 3 0 0 1-2.9-2.3z"), fill = gloss, opacity = 0.55f),
    )
    Art.place -> listOf(
        Op(ellipse(24f, 42f, 9f, 2.6f), fill = Rad(Color.Black.copy(alpha = 0.25f), Color.Black.copy(alpha = 0f))),
        Op(d("M24 42s-13-12.6-13-22.5a13 13 0 0 1 26 0C37 29.4 24 42 24 42z"), fill = Lin(hex(0xff8ab3), hex(0xd6246a), 0.4f, 1f)),
        Op(circle(24f, 19.5f, 5.2f), fill = Solid(white)),
        Op(d("M14.5 16a10 10 0 0 1 8-8"), stroke = Solid(white, 0.7f), strokeWidth = 2.4f, cap = R),
    )
    Art.food -> listOf(
        Op(d("M29 6l8 14M33 5l6 15"), stroke = Solid(hex(0x8a5a2b)), strokeWidth = 2.2f, cap = R),
        Op(ellipse(24f, 22f, 17f, 4f), fill = Lin(hex(0xffe39a), hex(0xf4b94a))),
        Op(d("M14 21.5c3-2 5 1 8-1s5 1 8-1 4 1 5 0"), stroke = Solid(hex(0xfff6d6)), strokeWidth = 1.8f, cap = R),
        Op(circle(30f, 20.5f, 3f), fill = Solid(white)),
        Op(circle(30f, 20.5f, 1.5f), fill = Solid(hex(0xffb627))),
        Op(d("M7 22h34a17 15 0 0 1-34 0z"), fill = Lin(hex(0xffb347), hex(0xe0631a))),
        Op(d("M18 40h12l-1.5 3h-9z"), fill = Solid(hex(0xc24d12))),
        Op(d("M10 24h10a12 11 0 0 0 6 9.5A15 14 0 0 1 10 24z"), fill = gloss, opacity = 0.5f),
    )
    Art.activity -> listOf(
        Op(d("M24 7C13 7 6 14.5 6 23.5S13 41 22 41c3.5 0 4-2.5 3-4.5s-.5-4.5 3-4.5h4c5.5 0 10-3.5 10-9.5C42 14 34 7 24 7z"), fill = Lin(hex(0xf4e9ff), hex(0xc9b2f5))),
        Op(circle(16f, 18f, 3.3f), fill = Solid(hex(0xff4f8b))),
        Op(circle(25f, 14f, 3.3f), fill = Solid(hex(0xffb627))),
        Op(circle(33.5f, 19.5f, 3.3f), fill = Solid(hex(0x22c55e))),
        Op(circle(14f, 28f, 3.3f), fill = Solid(hex(0x3b82f6))),
        Op(circle(31f, 27f, 2.6f), fill = Solid(hex(0xf6f1ea))),
        Op(d("M9 17a15 13 0 0 1 10-8"), stroke = Solid(white, 0.8f), strokeWidth = 2f, cap = R),
        Op(d("M40 30L28.5 41.5"), stroke = Lin(hex(0xa78bfa), hex(0x6d28d9)), strokeWidth = 3.4f, cap = R),
        Op(d("M28.5 41.5c-1.5 1.5-4 1.8-5 .8s.5-3 2-4z"), fill = Solid(hex(0xff4f8b))),
    )
    Art.nature -> listOf(
        Op(circle(34f, 13f, 6f), fill = Lin(hex(0xffe08a), hex(0xffb020))),
        Op(d("M4 40l13-21 8 12 5-6 14 15z"), fill = Lin(hex(0x86efac), hex(0x16a34a))),
        Op(d("M17 19l-4.5 7.3 3-1.5 2 2 2.5-2.3z"), fill = Solid(white), opacity = 0.9f),
        Op(d("M14 40l12-14 12 14z"), fill = Lin(hex(0x4ade80), hex(0x15803d))),
        Op(d("M6 40h36"), stroke = Solid(hex(0x15803d)), strokeWidth = 2f, cap = R),
    )
    Art.other -> listOf(
        Op(d("M22 6c1.2 8.5 4.5 11.8 13 13-8.5 1.2-11.8 4.5-13 13-1.2-8.5-4.5-11.8-13-13 8.5-1.2 11.8-4.5 13-13z"), fill = Lin(hex(0x93c5fd), hex(0x4f46e5), 1f, 1f)),
        Op(d("M37 28c.6 3.8 2 5.2 5.8 5.8-3.8.6-5.2 2-5.8 5.8-.6-3.8-2-5.2-5.8-5.8 3.8-.6 5.2-2 5.8-5.8z"), fill = Solid(hex(0xff8ab3))),
        Op(circle(11f, 36f, 2.2f), fill = Solid(hex(0xffd27a))),
        Op(d("M19 13.5a10 10 0 0 0 2.2-4"), stroke = Solid(white, 0.8f), strokeWidth = 1.6f, cap = R),
    )
    Art.map -> listOf(
        Op(d("M5 12l12-4 14 4 12-4v28l-12 4-14-4-12 4z"), fill = Lin(hex(0xfef3e2), hex(0xf3d9b5))),
        Op(d("M17 8v28M31 12v28"), stroke = Solid(hex(0xe2c49a)), strokeWidth = 1.5f),
        Op(d("M9 30c4-2 6-8 11-6s6 5 11 1 7-6 9-5"), stroke = Solid(hex(0xff4f8b)), strokeWidth = 2f, cap = R, dash = floatArrayOf(3f, 3f)),
        Op(circle(38f, 19f, 3.4f), fill = Solid(hex(0xff4f8b))),
        Op(circle(38f, 19f, 1.3f), fill = Solid(white)),
    )
    Art.flag -> listOf(
        Op(d("M12 6v36"), stroke = Solid(hex(0x8f8780)), strokeWidth = 3f, cap = R),
        Op(d("M13 8c6-3 10 3 16 0s8-1 10 0v16c-2-1-4-3-10 0s-10-3-16 0z"), fill = Lin(hex(0xff8ab3), hex(0xd6246a), 1f, 1f)),
        Op(d("M16 11c3-1 5 0 7 1"), stroke = Solid(white, 0.7f), strokeWidth = 1.8f, cap = R),
        Op(ellipse(12f, 42f, 6f, 1.8f), fill = Solid(Color.Black), opacity = 0.12f),
    )
    Art.camera -> listOf(
        Op(d("M17 12l2.5-4h9L31 12z"), fill = Solid(hex(0x6d28d9))),
        Op(rect(5f, 12f, 38f, 27f, 7f), fill = Lin(hex(0xc4b5fd), hex(0x7c3aed))),
        Op(circle(24f, 25.5f, 8.5f), fill = Solid(white)),
        Op(circle(24f, 25.5f, 6.3f), fill = Lin(hex(0x1e1b4b), hex(0x4338ca), 1f, 1f)),
        Op(circle(21.8f, 23.3f, 1.8f), fill = Solid(white), opacity = 0.8f),
        Op(rect(34f, 16f, 5f, 3f, 1.5f), fill = Solid(hex(0xffd27a))),
        Op(d("M8 18a6 6 0 0 1 5-4"), stroke = Solid(white, 0.7f), strokeWidth = 1.8f, cap = R),
    )
    Art.search -> listOf(
        Op(d("M30 30l10 10"), stroke = Solid(hex(0x8f8780)), strokeWidth = 5f, cap = R),
        Op(circle(21f, 21f, 13f), fill = Lin(hex(0xe0f2fe), hex(0x7dd3fc), 1f, 1f), stroke = Solid(hex(0xff4f8b)), strokeWidth = 3.5f),
        Op(d("M13.5 17a9 9 0 0 1 6-5"), stroke = Solid(white), strokeWidth = 2.4f, cap = R),
    )
    Art.offline -> listOf(
        Op(d("M14 36a8 8 0 0 1-.8-16A11 11 0 0 1 34.6 17 9.5 9.5 0 0 1 35 36z"), fill = Lin(hex(0xe0e7ff), hex(0xa5b4fc))),
        Op(d("M8 8l32 32"), stroke = Solid(hex(0xff4f8b)), strokeWidth = 3.4f, cap = R),
        Op(d("M16 23a7 7 0 0 1 6-6"), stroke = Solid(white, 0.8f), strokeWidth = 2f, cap = R),
    )
}
