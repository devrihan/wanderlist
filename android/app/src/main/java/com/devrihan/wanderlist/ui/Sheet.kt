package com.devrihan.wanderlist.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.draw.innerShadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.devrihan.wanderlist.ui.theme.Wl
import kotlinx.coroutines.launch

val SheetShape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)

/** `.glass-sheet` (lite): frosted look over a solid fill. */
@Composable
fun Modifier.glassSheet(): Modifier {
    val c = Wl.c
    val sheenEnd = with(LocalDensity.current) { 120.dp.toPx() }
    return this
        .dropShadow(SheetShape, Shadow(40.dp, c.glassShadow, spread = (-16).dp, offset = DpOffset(0.dp, (-12).dp)))
        .background(c.sheetSolid, SheetShape)
        .background(Brush.verticalGradient(0f to c.sheen, 1f to c.sheen.fade(), endY = sheenEnd), SheetShape)
        .innerShadow(SheetShape, Shadow(0.dp, c.glassHi, offset = DpOffset(0.dp, 1.dp)))
        .innerShadow(SheetShape, Shadow(0.dp, c.glassEdge, spread = 1.dp))
}

/** Keeps the last non-null value while a sheet animates out. */
@Composable
fun <T : Any> rememberLast(value: T?): T? {
    var last by remember { mutableStateOf(value) }
    if (value != null && value != last) last = value
    return value ?: last
}

/**
 * Bottom sheet: scrim, slide up (0.26 s, iOS curve), drag the handle down to close
 * (past 110 px or flicked), back button closes. Content scrolls; [title] sits under the handle.
 * Place it in a full-screen Box; later sheets draw on top of earlier ones.
 */
@Composable
fun Sheet(
    open: Boolean,
    onClose: () -> Unit,
    title: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    var mounted by remember { mutableStateOf(open) }
    val progress = remember { Animatable(if (open) 1f else 0f) }
    val drag = remember { Animatable(0f) }
    var raw by remember { mutableFloatStateOf(0f) }
    var height by remember { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    LaunchedEffect(open) {
        if (open) {
            mounted = true
            raw = 0f
            drag.snapTo(0f)
            if (progress.value == 1f) progress.snapTo(0f)
            progress.animateTo(1f, tween(260, easing = EaseIos))
        } else {
            progress.animateTo(0f, tween(260, easing = EaseIos))
            mounted = false
            raw = 0f
            drag.snapTo(0f)
        }
    }
    if (!mounted) return

    BackHandler(enabled = open, onBack = onClose)

    val c = Wl.c
    val closeDistance = with(density) { 110.dp.toPx() }
    val closeVelocity = with(density) { 600.dp.toPx() }

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .matchParentSize()
                .graphicsLayer { alpha = progress.value }
                .background(c.scrim)
                .tapArea(enabled = open, onClick = onClose),
        )
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.ime),
            contentAlignment = Alignment.BottomCenter,
        ) {
            val maxH = maxHeight * 0.92f
            Column(
                Modifier
                    .widthIn(max = 512.dp)
                    .fillMaxWidth()
                    .heightIn(max = maxH)
                    .onSizeChanged { height = it.height.toFloat() }
                    .graphicsLayer {
                        translationY = (1f - progress.value) * (if (height > 0f) height else size.height) + drag.value
                    }
                    .glassSheet()
                    // Swallow taps so they don't reach the scrim behind.
                    .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } },
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .draggable(
                            rememberDraggableState { delta ->
                                raw += delta
                                // dragElastic: 0.02 upwards, 0.7 downwards
                                val v = if (raw > 0) raw * 0.7f else raw * 0.02f
                                scope.launch { drag.snapTo(v) }
                            },
                            Orientation.Vertical,
                            onDragStopped = { velocity ->
                                if (raw > closeDistance || velocity > closeVelocity) onClose()
                                else {
                                    raw = 0f
                                    drag.animateTo(0f, framerSpring(500f, 40f))
                                }
                            },
                        )
                        .padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.width(44.dp).height(6.dp).background(c.ink.copy(alpha = 0.15f), CircleShape))
                    if (title != null) {
                        Box(Modifier.padding(top = 16.dp).fillMaxWidth()) { title() }
                    }
                }
                Column(
                    Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 24.dp),
                ) {
                    content()
                    Spacer(Modifier.height(12.dp))
                    Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
                }
            }
        }
    }
}

/** Sheet heading: "Edit *spot*" — bold sans plus an accent serif italic word. */
@Composable
fun SheetTitle(lead: String, accent: String, modifier: Modifier = Modifier) {
    val c = Wl.c
    T(
        androidx.compose.ui.text.buildAnnotatedString {
            append(lead)
            pushStyle(
                androidx.compose.ui.text.SpanStyle(
                    fontFamily = com.devrihan.wanderlist.ui.theme.Serif,
                    fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Normal,
                    fontSize = androidx.compose.ui.unit.TextUnit(30f, androidx.compose.ui.unit.TextUnitType.Sp),
                    color = c.accent,
                    letterSpacing = androidx.compose.ui.unit.TextUnit.Unspecified,
                ),
            )
            append(accent)
            pop()
        },
        com.devrihan.wanderlist.ui.theme.sans(26f, com.devrihan.wanderlist.ui.theme.W.Bold, tracking = com.devrihan.wanderlist.ui.theme.TIGHT),
        modifier,
    )
}

/** Unused-size helper so callers can match `size-N` quickly. */
fun Modifier.sq(n: Int) = this.size(n.dp)
