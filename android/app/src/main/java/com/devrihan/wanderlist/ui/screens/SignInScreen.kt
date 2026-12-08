package com.devrihan.wanderlist.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.devrihan.wanderlist.ui.Art
import com.devrihan.wanderlist.ui.CatArt
import com.devrihan.wanderlist.ui.Haptics
import com.devrihan.wanderlist.ui.T
import com.devrihan.wanderlist.ui.fade
import com.devrihan.wanderlist.ui.framerSpring
import com.devrihan.wanderlist.ui.glass
import com.devrihan.wanderlist.ui.inkFill
import com.devrihan.wanderlist.ui.press
import com.devrihan.wanderlist.ui.theme.Serif
import com.devrihan.wanderlist.ui.theme.W
import com.devrihan.wanderlist.ui.theme.Wl
import com.devrihan.wanderlist.ui.theme.sans
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class FloatTile(val art: Art, val x: Float, val y: Float, val d: Float)

private val FLOAT = listOf(
    FloatTile(Art.cafe, 0.12f, 0.14f, 0f),
    FloatTile(Art.map, 0.78f, 0.10f, 0.4f),
    FloatTile(Art.activity, 0.84f, 0.38f, 0.8f),
    FloatTile(Art.nature, 0.08f, 0.42f, 1.1f),
    FloatTile(Art.food, 0.62f, 0.24f, 0.6f),
    FloatTile(Art.place, 0.30f, 0.28f, 1.4f),
)

@Composable
fun SignInScreen(configured: Boolean, onSignIn: suspend () -> Unit) {
    val c = Wl.c
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun go() {
        Haptics.tap()
        busy = true
        error = null
        scope.launch {
            try {
                onSignIn()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = e.message ?: e.toString()
                error = if (msg.contains("cancel", ignoreCase = true)) null else msg
            } finally {
                busy = false
            }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(c.paper).clipToBounds(), contentAlignment = Alignment.TopCenter) {
        val screenH = maxHeight
        val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

        // glow (scale / drift play once on Android)
        // 0 → 1 → 0 bumps: scale 1 → 1.1 → 1 over 9 s, x 0 → 30 → 0 over 11 s
        val glow1 = remember { Animatable(0f) }
        val glow2 = remember { Animatable(0f) }
        LaunchedEffect(Unit) {
            launch { glow1.animateTo(1f, tween(9000, easing = LinearEasing)) }
            launch { glow2.animateTo(1f, tween(11000, easing = LinearEasing)) }
        }
        Glows(Modifier.matchParentSize(), { bump(glow1.value) }, { bump(glow2.value) })

        Box(Modifier.widthIn(max = 512.dp).fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                // floating tiles
                BoxWithConstraints(Modifier.fillMaxWidth().height(screenH * 0.46f)) {
                    val w = maxWidth
                    val h = maxHeight
                    FLOAT.forEachIndexed { i, f ->
                        FloatingTile(f, i, Modifier.offset(x = w * f.x, y = h * f.y + statusTop))
                    }
                }

                Column(
                    Modifier.weight(1f).fillMaxWidth().padding(horizontal = 28.dp),
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    T(
                        buildAnnotatedString {
                            append("Wander")
                            withStyle(
                                SpanStyle(
                                    fontFamily = Serif,
                                    fontStyle = FontStyle.Italic,
                                    fontWeight = FontWeight.Normal,
                                    fontSize = 62.sp,
                                    letterSpacing = TextUnit.Unspecified,
                                    color = c.accent,
                                ),
                            ) { append("list") }
                        },
                        sans(52f, W.Extrabold, lineHeight = 0.95f, tracking = -0.04f),
                        Modifier.entrance(300, 20.dp, framerSpring(200f, 24f)),
                    )
                    T(
                        "Save the cafés, places and plans you keep meaning to try — with your buddies. We'll pick a few every weekend.",
                        sans(16f, lineHeight = 1.375f),
                        Modifier.padding(top = 12.dp).widthIn(max = 300.dp).entrance(420, 14.dp),
                        color = c.ink2,
                    )

                    val disabled = busy || !configured
                    Row(
                        Modifier
                            .padding(top = 32.dp, bottom = 8.dp)
                            .entrance(550, 20.dp, framerSpring(220f, 22f))
                            .fillMaxWidth()
                            .height(58.dp)
                            .graphicsLayer { alpha = if (disabled) 0.6f else 1f }
                            .press(enabled = !disabled) { go() }
                            .inkFill(RoundedCornerShape(16.dp)),
                        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (busy) {
                            RingSpinner(c.paper)
                        } else {
                            Box(Modifier.size(28.dp).background(Color.White, CircleShape), contentAlignment = Alignment.Center) {
                                GoogleG(Modifier.size(18.dp))
                            }
                        }
                        T(if (busy) "Signing in…" else "Continue with Google", sans(16f, W.Bold), color = c.paper)
                    }

                    error?.let {
                        T(it, sans(13f).copy(textAlign = TextAlign.Center), Modifier.fillMaxWidth().padding(top = 8.dp).entrance(), color = c.red600)
                    }
                    if (!configured) {
                        T(
                            "Backend not configured yet (missing Supabase keys).",
                            sans(13f).copy(textAlign = TextAlign.Center),
                            Modifier.fillMaxWidth().padding(top = 8.dp),
                            color = c.amber700,
                        )
                    }
                    T(
                        "Your list syncs across devices and with buddies you invite.",
                        sans(12f).copy(textAlign = TextAlign.Center),
                        Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp),
                        color = c.ink3,
                    )
                    Spacer(Modifier.height(12.dp))
                    Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
                }
            }
        }
    }
}

/** easeInOut 0 → 1 → 0 over the animation's progress. */
private fun bump(p: Float): Float = FastOutSlowInEasing.transform(if (p < 0.5f) p * 2f else (1f - p) * 2f)

/**
 * The two big blurred radial glows (`<a> 0%, <b> 45%, transparent 70%`, `blur-3xl`): pink
 * 420px at -top-32 -right-24, violet 360px at top-40 -left-32. One canvas so they can overflow.
 */
@Composable
private fun Glows(modifier: Modifier, pink: () -> Float, violet: () -> Float) {
    Canvas(modifier.blur(64.dp, BlurredEdgeTreatment.Rectangle)) {
        fun glow(cx: Float, cy: Float, r: Float, a: Color, b: Color, alpha: Float) {
            drawCircle(
                Brush.radialGradient(0f to a, 0.45f to b, 0.7f to b.fade(), 1f to b.fade(), center = Offset(cx, cy), radius = r),
                radius = r,
                center = Offset(cx, cy),
                alpha = alpha,
            )
        }
        val r1 = 210.dp.toPx() * (1f + 0.1f * pink())
        glow(size.width + 96.dp.toPx() - 210.dp.toPx(), (-128).dp.toPx() + 210.dp.toPx(), r1, Color(0xFFFF8AB3), Color(0x55FF4F8B), 0.7f)
        val r2 = 180.dp.toPx()
        glow((-128).dp.toPx() + r2 + 30.dp.toPx() * violet(), 160.dp.toPx() + r2, r2, Color(0xFFB794FF), Color(0x44B794FF), 0.6f)
    }
}

@Composable
private fun FloatingTile(f: FloatTile, i: Int, modifier: Modifier) {
    val appear = remember { Animatable(0f) }
    val pop = remember { Animatable(0.4f) }
    val rot = remember { Animatable(if (i % 2 == 1) 12f else -12f) }
    val bob = remember { Animatable(0f) }
    val startDelay = ((0.1f + f.d * 0.25f) * 1000).toLong()
    LaunchedEffect(Unit) {
        launch { delay(startDelay); appear.animateTo(1f, tween(300)) }
        launch { delay(startDelay); pop.animateTo(1f, framerSpring(260f, 16f)) }
        launch { delay(startDelay); rot.animateTo(if (i % 2 == 1) 6f else -6f, framerSpring(260f, 16f)) }
        launch {
            // one y bob (0 → -12 → 0); the web loops it, the lite Android build played it once
            val dur = ((3.2f + i * 0.3f) * 1000).toInt()
            delay((f.d * 1000).toLong())
            bob.animateTo(1f, tween(dur, easing = LinearEasing))
        }
    }
    val density = LocalDensity.current.density
    Box(
        modifier
            .graphicsLayer {
                alpha = appear.value
                scaleX = pop.value
                scaleY = pop.value
                rotationZ = rot.value
                translationY = -12f * bump(bob.value) * density
            }
            .size(64.dp)
            .glass(RoundedCornerShape(22.dp)),
        contentAlignment = Alignment.Center,
    ) { CatArt(f.art, 38.dp) }
}

/** `size-5 rounded-full border-[2.5px] border-paper/30 border-t-paper`, spinning. */
@Composable
private fun RingSpinner(color: Color) {
    val t = rememberInfiniteTransition(label = "ring")
    val angle by t.animateFloat(0f, 360f, infiniteRepeatable(tween(800, easing = LinearEasing), RepeatMode.Restart), label = "ring")
    Canvas(Modifier.size(20.dp).graphicsLayer { rotationZ = angle }) {
        val w = 2.5.dp.toPx()
        val inset = w / 2
        val s = androidx.compose.ui.geometry.Size(size.width - w, size.height - w)
        val tl = Offset(inset, inset)
        drawArc(color.copy(alpha = 0.3f), 0f, 360f, false, tl, s, style = Stroke(w))
        drawArc(color, -135f, 90f, false, tl, s, style = Stroke(w, cap = StrokeCap.Butt))
    }
}

private val G_PATHS = listOf(
    0xFFFFC107 to "M43.6 20.5H42V20H24v8h11.3C33.7 32.7 29.2 36 24 36c-6.6 0-12-5.4-12-12s5.4-12 12-12c3.1 0 5.8 1.2 7.9 3.1l5.7-5.7C34 6.1 29.3 4 24 4 12.9 4 4 12.9 4 24s8.9 20 20 20 20-8.9 20-20c0-1.3-.1-2.4-.4-3.5z",
    0xFFFF3D00 to "M6.3 14.7l6.6 4.8C14.7 15.1 19 12 24 12c3.1 0 5.8 1.2 7.9 3.1l5.7-5.7C34 6.1 29.3 4 24 4 16.3 4 9.7 8.3 6.3 14.7z",
    0xFF4CAF50 to "M24 44c5.2 0 9.9-2 13.4-5.2l-6.2-5.2C29.2 35.1 26.7 36 24 36c-5.2 0-9.6-3.3-11.3-8l-6.5 5C9.5 39.6 16.2 44 24 44z",
    0xFF1976D2 to "M43.6 20.5H42V20H24v8h11.3c-.8 2.2-2.2 4.2-4.1 5.6l6.2 5.2C37 39.2 44 34 44 24c0-1.3-.1-2.4-.4-3.5z",
).map { (color, d) -> Color(color) to PathParser().parsePathString(d).toPath() }

@Composable
private fun GoogleG(modifier: Modifier) {
    Canvas(modifier) {
        val k = size.minDimension / 48f
        scale(k, k, pivot = Offset.Zero) {
            for ((color, path) in G_PATHS) drawPath(path, color)
        }
    }
}
