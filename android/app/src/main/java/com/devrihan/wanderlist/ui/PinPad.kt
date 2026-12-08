package com.devrihan.wanderlist.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsBottomHeight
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
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.devrihan.wanderlist.ui.icons.Icon
import com.devrihan.wanderlist.ui.icons.Lucide
import com.devrihan.wanderlist.ui.theme.W
import com.devrihan.wanderlist.ui.theme.Wl
import com.devrihan.wanderlist.ui.theme.sans
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val LENGTH = 4

/**
 * Four-digit PIN entry for private mode. 'set': enter twice, must match. 'unlock': a wrong PIN
 * shakes and closes.
 */
@Composable
fun PinPad(open: Boolean, mode: PinMode, onClose: () -> Unit, onSet: (String) -> Unit, onUnlock: suspend (String) -> Boolean) {
    var mounted by remember { mutableStateOf(open) }
    val progress = remember { Animatable(if (open) 1f else 0f) }
    var height by remember { mutableFloatStateOf(0f) }
    var pin by remember { mutableStateOf("") }
    var first by remember { mutableStateOf<String?>(null) }
    var mismatch by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val shake = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(open) {
        if (open) {
            mounted = true
            progress.animateTo(1f, framerSpring(420f, 36f, 0.9f))
        } else {
            pin = ""
            first = null
            mismatch = false
            busy = false
            progress.animateTo(0f, framerSpring(420f, 36f, 0.9f))
            mounted = false
        }
    }
    if (!mounted) return

    BackHandler(enabled = open, onBack = onClose)

    suspend fun wrong() {
        Haptics.thud()
        shake.snapTo(0f)
        shake.animateTo(0f, keyframes {
            durationMillis = 420
            0f at 0
            -14f at 70
            12f at 140
            -9f at 210
            6f at 280
            -3f at 350
            0f at 420
        })
    }

    suspend fun complete(value: String) {
        if (mode == PinMode.unlock) {
            busy = true
            val ok = onUnlock(value)
            if (ok) {
                Haptics.success()
                onClose()
                return
            }
            wrong()
            onClose()
            return
        }
        if (first == null) {
            first = value
            pin = ""
            mismatch = false
            return
        }
        if (value == first) {
            Haptics.success()
            onSet(value)
            onClose()
            return
        }
        wrong()
        first = null
        pin = ""
        mismatch = true
    }

    fun press(d: String) {
        if (busy || pin.length >= LENGTH) return
        Haptics.tap()
        val next = pin + d
        pin = next
        if (next.length == LENGTH) scope.launch {
            delay(120)
            complete(next)
        }
    }

    fun back() {
        if (busy || pin.isEmpty()) return
        Haptics.tap()
        pin = pin.dropLast(1)
    }

    val c = Wl.c
    val heading = when {
        mode == PinMode.unlock -> null
        mismatch -> "PINs didn't match — try again"
        first == null -> "Choose a 4-digit PIN"
        else -> "Enter it once more"
    }
    val panelShape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Box(
            Modifier
                .matchParentSize()
                .graphicsLayer { alpha = progress.value.coerceIn(0f, 1f) }
                .background(c.ink.copy(alpha = 0.4f))
                .tapArea(enabled = open && !busy, onClick = onClose),
        )
        Column(
            Modifier
                .widthIn(max = 512.dp)
                .fillMaxWidth()
                .onSizeChanged { height = it.height.toFloat() }
                .graphicsLayer { translationY = (1f - progress.value) * (if (height > 0f) height else size.height) }
                .dropShadow(panelShape, Shadow(50.dp, Color.Black.copy(alpha = 0.25f), spread = (-12).dp, offset = DpOffset(0.dp, 25.dp)))
                .background(c.paper, panelShape)
                .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
                .padding(start = 32.dp, end = 32.dp, top = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (heading != null) {
                T(heading, sans(16f, W.Bold).copy(textAlign = TextAlign.Center), color = if (mismatch) c.accent else c.ink)
                if (first == null && !mismatch) {
                    T(
                        "You'll need it to bring your list back",
                        sans(13f).copy(textAlign = TextAlign.Center),
                        Modifier.padding(top = 4.dp),
                        color = c.ink2,
                    )
                }
            }
            Row(
                Modifier
                    .padding(top = if (heading != null) 20.dp else 8.dp)
                    .offset(x = shake.value.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                repeat(LENGTH) { i ->
                    val filled = i < pin.length
                    val s by animateFloatAsState(if (filled) 1f else 0.7f, framerSpring(500f, 30f), label = "dot")
                    Box(
                        Modifier
                            .size(14.dp)
                            .graphicsLayer { scaleX = s; scaleY = s }
                            .background(if (filled) c.ink else c.ink.copy(alpha = 0.15f), CircleShape),
                    )
                }
            }
            Column(
                Modifier
                    .padding(top = 24.dp, bottom = 16.dp)
                    .widthIn(max = 300.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                for (row in listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"))) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        for (d in row) Key(onClick = { press(d) }) { T(d, sans(24f, W.Bold), color = c.ink) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Spacer(Modifier.weight(1f))
                    Key(onClick = { press("0") }) { T("0", sans(24f, W.Bold), color = c.ink) }
                    Key(onClick = { back() }, subtle = true) { Icon(Lucide.Delete, c.ink2, size = 24.dp) }
                }
            }
            Spacer(Modifier.height(12.dp))
            Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
        }
    }
}

@Composable
private fun RowScope.Key(onClick: () -> Unit, subtle: Boolean = false, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        Modifier
            .weight(1f)
            .height(64.dp)
            .press(scale = 0.9f, onClick = onClick)
            .let { if (subtle) it else it.card(shape) },
        contentAlignment = Alignment.Center,
    ) { content() }
}
