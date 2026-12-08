package com.devrihan.wanderlist.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.devrihan.wanderlist.data.Item
import com.devrihan.wanderlist.data.Profile
import com.devrihan.wanderlist.data.catOf
import com.devrihan.wanderlist.logic.formatKm
import com.devrihan.wanderlist.logic.isClosedOn
import com.devrihan.wanderlist.logic.priceTag
import com.devrihan.wanderlist.logic.weekdayOf
import com.devrihan.wanderlist.ui.icons.Icon
import com.devrihan.wanderlist.ui.icons.Lucide
import com.devrihan.wanderlist.ui.theme.TIGHT
import com.devrihan.wanderlist.ui.theme.W
import com.devrihan.wanderlist.ui.theme.Wl
import com.devrihan.wanderlist.ui.theme.sans
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private val CardShape = RoundedCornerShape(22.dp)
private val TileShape = RoundedCornerShape(16.dp)
private const val THRESHOLD = 96f
private val Emerald = Color(0xFF10B981)

/** framer-motion useTransform: piecewise-linear, clamped. */
private fun interp(v: Float, input: FloatArray, output: FloatArray): Float {
    if (v <= input.first()) return output.first()
    if (v >= input.last()) return output.last()
    for (i in 0 until input.size - 1) {
        if (v <= input[i + 1]) {
            val t = (v - input[i]) / (input[i + 1] - input[i])
            return output[i] + (output[i + 1] - output[i]) * t
        }
    }
    return output.last()
}

private val grayPaint = Paint().apply { colorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0.3f) }) }

/** `filter: grayscale(0.7)` */
private fun Modifier.grayscale(on: Boolean) = if (!on) this else drawWithContent {
    drawIntoCanvas { canvas ->
        canvas.saveLayer(androidx.compose.ui.geometry.Rect(Offset.Zero, size), grayPaint)
        drawContent()
        canvas.restore()
    }
}

/**
 * A spot in the list. Swipe right → "Been there" (or undo), swipe left → delete, tap → open.
 */
@Composable
fun ItemCard(
    item: Item,
    onOpen: (Item) -> Unit,
    onToggle: (String) -> Unit,
    onDelete: (String) -> Unit,
    owner: Profile?,
    distance: Double?,
    modifier: Modifier = Modifier,
) {
    val c = Wl.c
    val cat = catOf(item.category)
    val price = remember(item.info) { priceTag(item.info) }
    val closedToday = remember(item.info) { isClosedOn(item, weekdayOf(System.currentTimeMillis())) }
    val closed = !item.done && closedToday
    val hasMeta = !item.done && (distance != null || price != null || closed)

    val density = LocalDensity.current.density
    val x = remember { Animatable(0f) }
    var raw by remember { mutableFloatStateOf(0f) }
    var dragged by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Box(modifier.fillMaxWidth()) {
        // swipe backgrounds
        Row(
            Modifier
                .matchParentSize()
                .clip(CardShape)
                .padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HRow(
                8.dp,
                Modifier.graphicsLayer {
                    val v = x.value / density
                    alpha = interp(v, floatArrayOf(24f, THRESHOLD), floatArrayOf(0f, 1f))
                    val s = interp(v, floatArrayOf(24f, THRESHOLD, THRESHOLD * 1.4f), floatArrayOf(0.6f, 1f, 1.15f))
                    scaleX = s; scaleY = s
                },
            ) {
                Icon(Lucide.Check, c.emerald600, size = 20.dp, strokeWidth = 2.8f)
                T(if (item.done) "Undo" else "Been there", sans(14f, W.Bold, lineHeight = 20f / 14f), color = c.emerald600)
            }
            Spacer(Modifier.weight(1f))
            HRow(
                8.dp,
                Modifier.graphicsLayer {
                    val v = x.value / density
                    alpha = interp(v, floatArrayOf(-THRESHOLD, -24f), floatArrayOf(1f, 0f))
                    val s = interp(v, floatArrayOf(-THRESHOLD * 1.4f, -THRESHOLD, -24f), floatArrayOf(1.15f, 1f, 0.6f))
                    scaleX = s; scaleY = s
                },
            ) {
                T("Delete", sans(14f, W.Bold, lineHeight = 20f / 14f), color = c.red500)
                Icon(Lucide.Trash2, c.red500, size = 20.dp, strokeWidth = 2.4f)
            }
        }

        HRow(
            14.dp,
            Modifier
                .offset { IntOffset(x.value.roundToInt(), 0) }
                .draggable(
                    rememberDraggableState { delta ->
                        raw += delta
                        // dragConstraints 0/0 with dragElastic 0.55
                        scope.launch { x.snapTo(raw * 0.55f) }
                    },
                    Orientation.Horizontal,
                    onDragStarted = {
                        dragged = true
                        raw = x.value / 0.55f
                    },
                    onDragStopped = {
                        val off = raw / density
                        raw = 0f
                        when {
                            off < -THRESHOLD -> {
                                Haptics.thud()
                                x.animateTo(-500f * density, tween(200))
                                onDelete(item.id)
                            }
                            off > THRESHOLD -> {
                                Haptics.success()
                                onToggle(item.id)
                                x.animateTo(0f, framerSpring(500f, 35f))
                            }
                            else -> x.animateTo(0f, framerSpring(500f, 40f))
                        }
                        dragged = false
                    },
                )
                .press(scale = 0.985f) {
                    if (dragged || abs(x.value / density) > 4f) return@press
                    onOpen(item)
                }
                .fillMaxWidth()
                .card(CardShape)
                .padding(start = 14.dp, top = 14.dp, bottom = 14.dp, end = 12.dp),
        ) {
            Box {
                Box(
                    Modifier
                        .size(48.dp)
                        .grayscale(item.done)
                        .background(c.tint(item.category), TileShape),
                    contentAlignment = Alignment.Center,
                ) { CatArt(item.category, 30.dp) }
                if (owner != null) {
                    Avatar(owner, 22.dp, ring = true, modifier = Modifier.align(Alignment.BottomEnd).offset(6.dp, 6.dp))
                }
            }
            Column(Modifier.weight(1f)) {
                T1(
                    item.title,
                    sans(15.5f, W.Bold, tracking = TIGHT).let {
                        if (item.done) it.copy(textDecoration = TextDecoration.LineThrough) else it
                    },
                    color = if (item.done) c.ink3 else c.ink,
                )
                HRow(4.dp, Modifier.padding(top = 2.dp)) {
                    val sub = sans(13f)
                    if (owner != null) T("@${owner.username} ·", sans(13f, W.Semibold), color = c.ink2, maxLines = 1)
                    when {
                        !item.location.isNullOrEmpty() -> {
                            Icon(Lucide.MapPin, c.ink3, size = 14.dp)
                            T1(item.location, sub, color = c.ink2)
                        }
                        !item.note.isNullOrEmpty() -> T1(item.note, sub, color = c.ink2)
                        else -> T1(cat.label, sans(13f, W.Semibold), color = c.catInk(item.category))
                    }
                }
                if (hasMeta) {
                    HRow(6.dp, Modifier.padding(top = 4.dp)) {
                        val meta = sans(11.5f, W.Semibold)
                        val pill = Modifier.background(c.paper2, CircleShape).padding(horizontal = 8.dp, vertical = 2.dp)
                        if (distance != null) {
                            HRow(4.dp, pill) {
                                Icon(Lucide.Navigation2, c.accent, size = 12.dp, strokeWidth = 2.6f, rotation = 45f)
                                T(formatKm(distance), meta, color = c.ink2)
                            }
                        }
                        if (price != null) T(price, meta, pill, color = c.ink2)
                        if (closed) {
                            T(
                                "Closed today",
                                meta,
                                Modifier.background(c.amberChip, CircleShape).padding(horizontal = 8.dp, vertical = 2.dp),
                                color = c.amberChipText,
                            )
                        }
                    }
                }
            }
            CheckButton(item.done) { onToggle(item.id) }
        }
    }
}

private val TICK: Path = PathParser().parsePathString("M5 12.5l4.5 4.5L19 7.5").toPath()

@Composable
private fun CheckButton(done: Boolean, onToggle: () -> Unit) {
    val c = Wl.c
    val fill by animateColorAsState(if (done) Emerald else Emerald.copy(alpha = 0f), tween(350), label = "fill")
    val border by animateColorAsState(if (done) Emerald else c.line, tween(350), label = "border")
    val pop = remember { Animatable(1f) }
    val length = remember { Animatable(if (done) 1f else 0f) }
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(done) {
        if (first) {
            first = false
            return@LaunchedEffect
        }
        if (done) {
            launch {
                pop.animateTo(1f, keyframes { durationMillis = 350; 1f at 0; 1.25f at 175; 1f at 350 })
            }
            length.animateTo(1f, tween(300, delayMillis = 80))
        } else {
            length.animateTo(0f, tween(300))
        }
    }
    val measure = remember { PathMeasure().apply { setPath(TICK, false) } }
    val partial = remember { Path() }

    Box(
        Modifier
            .size(44.dp)
            .press(scale = 0.85f) {
                if (!done) Haptics.success()
                onToggle()
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(28.dp)
                .graphicsLayer { scaleX = pop.value; scaleY = pop.value }
                .background(fill, CircleShape)
                .border(2.dp, border, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(16.dp)) {
                val l = length.value
                if (l <= 0f) return@Canvas
                partial.rewind()
                measure.getSegment(0f, measure.length * l, partial, true)
                val k = size.minDimension / 24f
                scale(k, k, pivot = Offset.Zero) {
                    drawPath(partial, Color.White, style = Stroke(3.2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
        }
    }
}
