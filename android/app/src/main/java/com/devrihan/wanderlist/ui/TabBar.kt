package com.devrihan.wanderlist.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import com.devrihan.wanderlist.ui.icons.Icon
import com.devrihan.wanderlist.ui.icons.Lucide
import com.devrihan.wanderlist.ui.icons.LucideIcon
import com.devrihan.wanderlist.ui.theme.W
import com.devrihan.wanderlist.ui.theme.Wl
import com.devrihan.wanderlist.ui.theme.sans
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class Tab { list, discover, map, weekend }

private data class TabDef(val id: Tab, val label: String, val icon: LucideIcon)

private val TABS = listOf(
    TabDef(Tab.list, "My list", Lucide.ListTodo),
    TabDef(Tab.discover, "Discover", Lucide.Compass),
    TabDef(Tab.map, "Map", Lucide.Map),
    TabDef(Tab.weekend, "Weekend", Lucide.Sparkles),
)

/** Floating glass tab bar with a sliding ink pill, plus the gel "+" button. */
@Composable
fun BoxScope.TabBar(tab: Tab, onTab: (Tab) -> Unit, onAdd: () -> Unit, badge: Int) {
    val c = Wl.c
    val density = LocalDensity.current
    // Entrance: rise in after a beat.
    val enter = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(150)
        enter.animateTo(1f, framerSpring(300f, 28f))
    }
    val bounds = remember { mutableStateMapOf<Tab, Pair<IntOffset, IntSize>>() }
    val target = bounds[tab]
    val pillX = remember { Animatable(0f) }
    val pillW = remember { Animatable(0f) }
    LaunchedEffect(target) {
        val t = target ?: return@LaunchedEffect
        if (pillW.value == 0f) {
            pillX.snapTo(t.first.x.toFloat()); pillW.snapTo(t.second.width.toFloat())
        } else {
            launch { pillX.animateTo(t.first.x.toFloat(), framerSpring(480f, 36f)) }
            pillW.animateTo(t.second.width.toFloat(), framerSpring(480f, 36f))
        }
    }

    Row(
        Modifier
            .align(Alignment.BottomCenter)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(bottom = 14.dp, start = 20.dp, end = 20.dp)
            .graphicsLayer {
                translationY = (1f - enter.value) * 80.dp.toPx()
                alpha = enter.value.coerceIn(0f, 1f)
            },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.glass(CircleShape).padding(6.dp)) {
            if (target != null && pillW.value > 0f) {
                Box(
                    Modifier
                        .offset { IntOffset(pillX.value.toInt(), 0) }
                        .size(with(density) { pillW.value.toDp() }, 48.dp)
                        .inkFill(CircleShape),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                for (t in TABS) {
                    val active = tab == t.id
                    val fg by animateColorAsState(if (active) c.paper else c.ink2, tween(150), label = "tabfg")
                    Row(
                        Modifier
                            .onPlaced { bounds[t.id] = it.positionInParent().let { p -> IntOffset(p.x.toInt(), p.y.toInt()) } to it.size }
                            .height(48.dp)
                            .clip48()
                            .tapArea {
                                if (!active) Haptics.tap()
                                onTab(t.id)
                            }
                            .animateContentSize(framerSpring(480f, 36f))
                            .padding(horizontal = if (active) 16.dp else 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(t.icon, fg, size = 18.dp, strokeWidth = 2.4f)
                        // Only the current tab shows its name, so three tabs and + fit a small phone.
                        if (active) T(t.label, sans(14f, W.Bold), color = fg, maxLines = 1)
                        if (t.id == Tab.weekend && badge > 0 && !active) {
                            Box(Modifier.size(20.dp).background(c.accent, CircleShape), contentAlignment = Alignment.Center) {
                                T(badge.toString(), sans(11f, W.Bold, lineHeight = 1f), color = Color.White)
                            }
                        }
                    }
                }
            }
        }
        AddButton(onAdd)
    }
}

private fun Modifier.clip48() = this.clip(CircleShape)

@Composable
private fun AddButton(onAdd: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val k by animateFloatAsState(if (pressed) 1f else 0f, framerSpring(400f, 25f), label = "add")
    Box(
        Modifier
            .graphicsLayer {
                val s = 1f - 0.12f * k
                scaleX = s; scaleY = s
            }
            .size(60.dp)
            .gel(CircleShape)
            .clickable(source, null) {
                Haptics.tap()
                onAdd()
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(Lucide.Plus, Color.White, Modifier.graphicsLayer { rotationZ = 90f * k }, size = 28.dp, strokeWidth = 2.6f)
    }
}

@Immutable
data class ToastData(val id: Long, val message: String, val actionLabel: String? = null, val action: (() -> Unit)? = null)

/** Small glass toast above the tab bar, with an optional action (Undo). */
@Composable
fun BoxScope.Toast(toast: ToastData?, onDismiss: () -> Unit) {
    val c = Wl.c
    val density = LocalDensity.current
    Box(
        Modifier
            .align(Alignment.BottomCenter)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(bottom = 92.dp, start = 20.dp, end = 20.dp)
            .fillMaxWidth(),
        contentAlignment = Alignment.BottomCenter,
    ) {
        AnimatedContent(
            targetState = toast,
            transitionSpec = {
                (slideInVertically(framerSpring(450f, 32f)) { with(density) { 30.dp.roundToPx() } } + fadeIn(tween(150)) + scaleIn(framerSpring(450f, 32f), 0.9f)) togetherWith
                    (slideOutVertically(tween(150)) { with(density) { 20.dp.roundToPx() } } + fadeOut(tween(150)) + scaleOut(tween(150), 0.95f))
            },
            contentKey = { it?.id },
            label = "toast",
        ) { t ->
            if (t == null) Box(Modifier) else Row(
                Modifier
                    .widthIn(max = 384.dp)
                    .glass(RoundedCornerShape(16.dp))
                    .padding(start = 16.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                T1(t.message, sans(14f, W.Semibold), Modifier.weight(1f, fill = false), color = c.ink)
                if (t.action != null && t.actionLabel != null) {
                    Box(
                        Modifier
                            .background(c.accent.copy(alpha = 0.15f), RoundedCornerShape(12.dp))
                            .tapArea {
                                t.action.invoke()
                                onDismiss()
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) { T(t.actionLabel, sans(13f, W.Bold), color = c.accentInk) }
                }
            }
        }
    }
}

