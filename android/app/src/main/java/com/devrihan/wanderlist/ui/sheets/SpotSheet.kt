package com.devrihan.wanderlist.ui.sheets

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.devrihan.wanderlist.data.Ai
import com.devrihan.wanderlist.data.AiException
import com.devrihan.wanderlist.data.CategoryId
import com.devrihan.wanderlist.data.ChatMsg
import com.devrihan.wanderlist.data.Item
import com.devrihan.wanderlist.data.Profile
import com.devrihan.wanderlist.data.SpotInfo
import com.devrihan.wanderlist.data.catOf
import com.devrihan.wanderlist.logic.PLATFORMS
import com.devrihan.wanderlist.logic.bookingFor
import com.devrihan.wanderlist.logic.bookingUrl
import com.devrihan.wanderlist.logic.closedLabel
import com.devrihan.wanderlist.logic.copyFor
import com.devrihan.wanderlist.logic.formatKm
import com.devrihan.wanderlist.logic.mapsUrl
import com.devrihan.wanderlist.ui.Avatar
import com.devrihan.wanderlist.ui.CatArt
import com.devrihan.wanderlist.ui.Field
import com.devrihan.wanderlist.ui.Haptics
import com.devrihan.wanderlist.ui.Sheet
import com.devrihan.wanderlist.ui.T
import com.devrihan.wanderlist.ui.T1
import com.devrihan.wanderlist.ui.card
import com.devrihan.wanderlist.ui.framerSpring
import com.devrihan.wanderlist.ui.icons.Icon
import com.devrihan.wanderlist.ui.icons.Lucide
import com.devrihan.wanderlist.ui.icons.LucideIcon
import com.devrihan.wanderlist.ui.inkFill
import com.devrihan.wanderlist.ui.openUrl
import com.devrihan.wanderlist.ui.press
import com.devrihan.wanderlist.ui.rememberLast
import com.devrihan.wanderlist.ui.tapArea
import com.devrihan.wanderlist.ui.theme.TIGHT
import com.devrihan.wanderlist.ui.theme.W
import com.devrihan.wanderlist.ui.theme.Wl
import com.devrihan.wanderlist.ui.theme.sans
import com.devrihan.wanderlist.ui.theme.serif
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Survive closing/reopening the sheet during a session.
private val chats = mutableMapOf<String, List<ChatMsg>>()

/** Guide lookups keep going (and get saved) after the sheet closes, like the web's promises. */
private val lookups = MainScope()

@Composable
fun SpotSheet(
    item: Item?,
    owner: Profile?,
    onClose: () -> Unit,
    onEdit: (Item) -> Unit,
    onToggleDone: (String) -> Unit,
    onInfo: (String, SpotInfo) -> Unit,
    distance: Double?,
    /** Set for a recommendation that isn't on the list: shows "Add" instead of edit / done. */
    preview: RecPreview? = null,
) {
    // Keep showing the last item while the sheet animates out.
    val shown = rememberLast(item)
    val shownPreview = rememberLast(preview)
    val title: (@Composable () -> Unit)? = if (shown != null) {
        { Header(shown, owner, distance, if (shownPreview != null) null else ({ onEdit(shown) })) }
    } else null
    Sheet(open = item != null, onClose = onClose, title = title) {
        if (shown != null) key(shown.id) { Body(shown, onToggleDone, onInfo, shownPreview) }
    }
}

/** A recommendation shown in the spot sheet: [added] once it's on the user's list. */
class RecPreview(val added: Boolean, val onAdd: () -> Unit)

@Composable
private fun Header(item: Item, owner: Profile?, distance: Double?, onEdit: (() -> Unit)?) {
    val c = Wl.c
    val cat = catOf(item.category)
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.size(56.dp).background(c.tint(item.category), RoundedCornerShape(18.dp)), contentAlignment = Alignment.Center) {
            CatArt(item.category, 36.dp)
        }
        Column(Modifier.weight(1f).padding(top = 2.dp)) {
            T(
                buildAnnotatedString {
                    append(cat.label.uppercase())
                    if (item.done) {
                        pushStyle(SpanStyle(color = c.emerald600))
                        append("  · BEEN THERE")
                        pop()
                    }
                },
                sans(11f, W.Bold, tracking = 0.08f),
                color = c.catInk(item.category),
            )
            T(item.title, sans(22f, W.Bold, lineHeight = 1.25f, tracking = TIGHT), Modifier.padding(top = 2.dp))
            val where = item.location?.takeIf { it.isNotEmpty() } ?: item.info?.address?.takeIf { it.isNotEmpty() }
            if (where != null) {
                Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Lucide.MapPin, c.ink3, size = 14.dp)
                    T1(where, sans(13f), color = c.ink2)
                }
            }
            if (owner != null) {
                Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Avatar(owner, 18.dp)
                    T("Added by @${owner.username}", sans(12f, W.Semibold), color = c.ink2)
                }
            }
            val lists = item.lists.orEmpty()
            if (distance != null || lists.isNotEmpty()) {
                FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (distance != null) {
                        SmallChip {
                            Icon(Lucide.Navigation2, c.accent, size = 12.dp, strokeWidth = 2.6f, rotation = 45f)
                            T("${formatKm(distance)} away", sans(11.5f, W.Semibold), color = c.ink2)
                        }
                    }
                    for (l in lists) {
                        SmallChip {
                            Icon(Lucide.Folder, c.ink2, size = 12.dp)
                            T(l, sans(11.5f, W.Semibold), color = c.ink2)
                        }
                    }
                }
            }
        }
        if (onEdit != null) Box(
            Modifier
                .press(scale = 0.9f) {
                    Haptics.tap()
                    onEdit()
                }
                .size(40.dp)
                .card(CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icon(Lucide.Pencil, c.ink2, size = 16.dp) }
    }
}

@Composable
private fun SmallChip(content: @Composable () -> Unit) {
    Row(
        Modifier.background(Wl.c.paper2, CircleShape).padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) { content() }
}

@Composable
private fun Body(item: Item, onToggleDone: (String) -> Unit, onInfo: (String, SpotInfo) -> Unit, preview: RecPreview?) {
    val c = Wl.c
    val context = LocalContext.current
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var bookOpen by remember { mutableStateOf(false) }
    val booking = bookingFor(item.category)
    val info = item.info
    val latestItem by rememberUpdatedState(item)
    val saveInfo by rememberUpdatedState(onInfo)

    fun load(force: Boolean) {
        val it = latestItem
        if (!force && (it.info != null || Ai.infoInflight.containsKey(it.id))) {
            val p = Ai.infoInflight[it.id]
            if (p != null) {
                loading = true
                lookups.launch {
                    runCatching { p.await() }
                    loading = false
                }
            }
            return
        }
        loading = true
        error = null
        val d = Ai.infoAsync(it, force = true)
        lookups.launch {
            try {
                saveInfo(it.id, d.await())
            } catch (e: AiException) {
                error = e.message
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = "Couldn’t reach the assistant"
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(Unit) { load(false) }

    // Hide the ticket button when the assistant knows entry is free and there's no booking page.
    val showBooking = booking != null &&
        !(info?.free == true && (item.category == CategoryId.place || item.category == CategoryId.nature) && info?.links.isNullOrEmpty())

    Column(Modifier.padding(top = 12.dp, bottom = 12.dp)) {
        if (!item.note.isNullOrEmpty()) {
            T(
                "“${item.note}”",
                sans(14f).copy(fontStyle = FontStyle.Italic),
                Modifier.fillMaxWidth().padding(bottom = 16.dp).background(c.paper2, RoundedCornerShape(16.dp)).padding(horizontal = 16.dp, vertical = 12.dp),
                color = c.ink2,
            )
        }

        // actions
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val r16 = RoundedCornerShape(16.dp)
            Row(
                Modifier
                    .weight(1f)
                    .press(scale = 0.96f) {
                        Haptics.tap()
                        openUrl(context, mapsUrl(item))
                    }
                    .inkFill(r16)
                    .height(48.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Lucide.Navigation, c.paper, size = 16.dp, strokeWidth = 2.6f)
                T("Navigate", sans(14f, W.Bold), color = c.paper)
            }
            if (showBooking && booking != null) {
                val bg by animateColorAsState(if (bookOpen) c.accent else c.accent.copy(alpha = 0.10f), tween(150), label = "bookBg")
                val fg by animateColorAsState(if (bookOpen) Color.White else c.accentInk, tween(150), label = "bookFg")
                Row(
                    Modifier
                        .weight(1f)
                        .press(scale = 0.96f) {
                            Haptics.tap()
                            bookOpen = !bookOpen
                        }
                        .background(bg, r16)
                        .height(48.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val icon = if (item.category == CategoryId.cafe || item.category == CategoryId.food) Lucide.CalendarCheck else Lucide.Ticket
                    Icon(icon, fg, size = 16.dp, strokeWidth = 2.6f)
                    T(booking.label, sans(14f, W.Bold), color = fg)
                }
            }
            if (preview != null) Row(
                Modifier
                    .press(enabled = !preview.added, scale = 0.94f) {
                        Haptics.success()
                        preview.onAdd()
                    }
                    .height(48.dp)
                    .background(if (preview.added) c.emerald50 else c.accent, r16)
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val fg = if (preview.added) c.emerald700 else Color.White
                Icon(if (preview.added) Lucide.Check else Lucide.Plus, fg, size = 18.dp, strokeWidth = 2.8f)
                T(if (preview.added) "On your list" else "Add", sans(14f, W.Bold), color = fg)
            } else Box(
                Modifier
                    .press(scale = 0.92f) {
                        if (!item.done) Haptics.success()
                        onToggleDone(item.id)
                    }
                    .size(48.dp)
                    .background(if (item.done) c.paper2 else c.emerald50, r16),
                contentAlignment = Alignment.Center,
            ) {
                if (item.done) Icon(Lucide.RotateCcw, c.ink2, size = 18.dp)
                else Icon(Lucide.Check, c.emerald700, size = 20.dp, strokeWidth = 2.8f)
            }
        }

        AnimatedVisibility(
            visible = showBooking && bookOpen,
            enter = expandVertically(tween(200)) + fadeIn(tween(200)),
            exit = shrinkVertically(tween(200)) + fadeOut(tween(200)),
        ) {
            Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                booking?.platforms?.forEach { p ->
                    val meta = PLATFORMS.getValue(p)
                    val direct = !info?.links?.get(p.name).isNullOrEmpty()
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .press(scale = 0.98f) {
                                Haptics.tap()
                                openUrl(context, bookingUrl(item, p))
                            }
                            .card(RoundedCornerShape(16.dp))
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(Modifier.size(10.dp).background(Color(meta.color), CircleShape))
                        Column(Modifier.weight(1f)) {
                            T(meta.label, sans(14.5f, W.Bold))
                            T(if (direct) "Open this spot’s page" else "Search on ${meta.label}", sans(12f), color = c.ink3)
                        }
                        Icon(Lucide.ExternalLink, c.ink3, size = 16.dp)
                    }
                }
            }
        }

        // AI details
        Column(
            Modifier
                .padding(top = 16.dp)
                .fillMaxWidth()
                .card(RoundedCornerShape(24.dp))
                .padding(16.dp),
        ) {
            Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                SectionTag(Lucide.Sparkles, "Quick guide", Modifier.weight(1f))
                if (info != null && !loading) {
                    Row(
                        Modifier.tapArea { load(true) },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(Lucide.RefreshCw, c.ink3, size = 12.dp)
                        T("Refresh", sans(12f, W.Semibold), color = c.ink3)
                    }
                }
            }
            when {
                loading && info == null -> Skeleton()
                error != null && info == null -> Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    T(error!!, sans(14f).copy(textAlign = TextAlign.Center), color = c.ink2)
                    Box(
                        Modifier
                            .padding(top = 8.dp)
                            .press { load(true) }
                            .inkFill(CircleShape)
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    ) { T("Try again", sans(13f, W.Bold), color = c.paper) }
                }
                info != null -> InfoView(item, info, loading)
            }
        }

        Box(Modifier.padding(top = 16.dp)) { Chat(item) }
    }
}

@Composable
private fun SectionTag(icon: LucideIcon, text: String, modifier: Modifier = Modifier) {
    val c = Wl.c
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(icon, c.accentInk, size = 14.dp)
        T(text.uppercase(), sans(12f, W.Bold, tracking = 0.08f), color = c.accentInk)
    }
}

/** `animate-pulse`: opacity 1 → 0.5 → 1 every 2 s. */
@Composable
private fun pulseAlpha(): Float {
    val t = rememberInfiniteTransition(label = "pulse")
    val a by t.animateFloat(1f, 0.5f, infiniteRepeatable(tween(1000, easing = androidx.compose.animation.core.CubicBezierEasing(0.4f, 0f, 0.6f, 1f)), RepeatMode.Reverse), label = "pulse")
    return a
}

@Composable
private fun Skeleton() {
    val c = Wl.c
    val a = pulseAlpha()
    Column(Modifier.graphicsLayer { alpha = a }, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.fillMaxWidth(11f / 12f).height(14.dp).background(c.paper2, CircleShape))
        Box(Modifier.fillMaxWidth(8f / 12f).height(14.dp).background(c.paper2, CircleShape))
        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(96.dp, 28.dp).background(c.paper2, CircleShape))
            Box(Modifier.size(80.dp, 28.dp).background(c.paper2, CircleShape))
        }
        Box(Modifier.fillMaxWidth().height(48.dp).background(c.paper2, RoundedCornerShape(16.dp)))
        Box(Modifier.fillMaxWidth().height(48.dp).background(c.paper2, RoundedCornerShape(16.dp)))
        T("Looking it up on the web…", sans(12f).copy(textAlign = TextAlign.Center), Modifier.fillMaxWidth().padding(top = 4.dp), color = c.ink3)
    }
}

private class Stat(val icon: LucideIcon, val text: String, val bg: Color? = null, val fg: Color? = null)

@Composable
private fun InfoView(item: Item, info: SpotInfo, refreshing: Boolean) {
    val c = Wl.c
    val copy = copyFor(item.category)
    val stats = buildList {
        closedLabel(item)?.let { add(Stat(Lucide.AlertTriangle, it, c.amberChip, c.amberChipText)) }
        info.price?.takeIf { it.isNotEmpty() }?.let {
            if (info.free == true) add(Stat(Lucide.Ticket, it, c.emerald50, c.emerald700)) else add(Stat(Lucide.Wallet, it))
        }
        info.rating?.takeIf { it.isNotEmpty() }?.let { add(Stat(Lucide.Star, it)) }
        info.hours?.takeIf { it.isNotEmpty() }?.let { add(Stat(Lucide.Clock, it)) }
        info.bestTime?.takeIf { it.isNotEmpty() }?.let { add(Stat(Lucide.Sun, it)) }
    }
    val alpha by animateFloatAsState(if (refreshing) 0.5f else 1f, tween(150), label = "refreshing")

    Column(Modifier.graphicsLayer { this.alpha = alpha }) {
        T(info.summary, sans(14.5f, lineHeight = 1.625f), color = c.ink)
        if (stats.isNotEmpty()) {
            FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (s in stats) {
                    val fg = s.fg ?: c.ink2
                    Row(
                        Modifier.background(s.bg ?: c.paper2, CircleShape).padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(s.icon, fg, size = 14.dp)
                        T(s.text, sans(12.5f, W.Semibold), color = fg)
                    }
                }
            }
        }
        if (info.highlights.isNotEmpty()) {
            SubHead(copy.highlights, Modifier.padding(top = 16.dp, bottom = 8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                info.highlights.forEachIndexed { i, h ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .background(c.paper.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        T("${i + 1}", serif(16f, italic = true, lineHeight = 1.5f), color = c.accent)
                        Column(Modifier.weight(1f)) {
                            T(h.name, sans(14.5f, W.Bold))
                            if (!h.note.isNullOrEmpty()) T(h.note, sans(12.5f), color = c.ink2)
                        }
                        if (!h.price.isNullOrEmpty()) T(h.price, sans(12.5f, W.Bold), Modifier.padding(top = 2.dp), color = c.ink2)
                    }
                }
            }
        }
        if (info.tips.isNotEmpty()) {
            SubHead("Tips", Modifier.padding(top = 16.dp, bottom = 6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (t in info.tips) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        T("•", sans(13.5f), color = c.accent)
                        T(t, sans(13.5f), color = c.ink2)
                    }
                }
            }
        }
        val date = if (info.updatedAt > 0) SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(info.updatedAt)) else ""
        T("AI summary from the web · may be out of date · $date", sans(11f), Modifier.padding(top = 16.dp), color = c.ink3)
    }
}

@Composable
private fun SubHead(text: String, modifier: Modifier = Modifier) {
    T(text.uppercase(), sans(12f, W.Bold, tracking = 0.08f), modifier, color = Wl.c.ink3)
}

// ── chat ────────────────────────────────────────────────────────────────────

/** `-mx-4 px-4`: let a row bleed to the card's edges. */
private fun Modifier.bleed(by: Dp) = layout { measurable, constraints ->
    val extra = by.roundToPx() * 2
    val p = measurable.measure(constraints.copy(maxWidth = constraints.maxWidth + extra, minWidth = constraints.minWidth + extra))
    layout(p.width - extra, p.height) { p.place(-extra / 2, 0) }
}

@Composable
private fun Chat(item: Item) {
    val c = Wl.c
    var msgs by remember { mutableStateOf(chats[item.id] ?: emptyList()) }
    var text by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val end = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    val suggestions = copyFor(item.category).suggestions

    fun setMsgs(m: List<ChatMsg>) {
        msgs = m
        chats[item.id] = m
    }

    fun send(content: String) {
        val q = content.trim()
        if (q.isEmpty() || busy) return
        Haptics.tap()
        val next = msgs + ChatMsg("user", q)
        setMsgs(next)
        text = ""
        busy = true
        error = null
        scope.launch {
            runCatching { end.bringIntoView() }
            try {
                val reply = Ai.askSpot(item, next)
                setMsgs(msgs + ChatMsg("assistant", reply))
            } catch (e: AiException) {
                error = e.message
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = "Couldn’t reach the assistant"
            } finally {
                busy = false
            }
            runCatching { end.bringIntoView() }
        }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .card(RoundedCornerShape(24.dp))
            .padding(16.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            SectionTag(Lucide.Sparkles, "Ask anything", Modifier.weight(1f))
            if (msgs.isNotEmpty()) {
                T("Clear", sans(12f, W.Semibold), Modifier.tapArea { setMsgs(emptyList()) }, color = c.ink3)
            }
        }

        if (msgs.isNotEmpty()) {
            BoxWithConstraints(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                val maxW = maxWidth * 0.88f
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    msgs.forEachIndexed { i, m ->
                        key(i) {
                            val user = m.role == "user"
                            val shape = if (user) RoundedCornerShape(18.dp, 18.dp, 6.dp, 18.dp) else RoundedCornerShape(18.dp, 18.dp, 18.dp, 6.dp)
                            val appear = remember { Animatable(0f) }
                            LaunchedEffect(Unit) { appear.animateTo(1f, framerSpring(300f, 30f)) }
                            val dy = with(LocalDensity.current) { 6.dp.toPx() }
                            Box(Modifier.fillMaxWidth(), contentAlignment = if (user) Alignment.CenterEnd else Alignment.CenterStart) {
                                Box(
                                    Modifier
                                        .widthIn(max = maxW)
                                        .graphicsLayer {
                                            alpha = appear.value.coerceIn(0f, 1f)
                                            translationY = (1f - appear.value) * dy
                                        }
                                        .background(if (user) c.ink else c.paper2, shape)
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                ) {
                                    if (user) T(m.content, sans(14f, lineHeight = 1.625f), color = c.paper)
                                    else Rich(m.content)
                                }
                            }
                        }
                    }
                    if (busy) TypingDots()
                    error?.let { T(it, sans(12.5f), color = c.red600) }
                    Spacer(Modifier.height(1.dp).bringIntoViewRequester(end))
                }
            }
        }

        Row(
            Modifier
                .bleed(16.dp)
                .padding(bottom = 12.dp)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (s in suggestions) {
                T(
                    s,
                    sans(12.5f, W.Semibold),
                    Modifier
                        .graphicsLayer { alpha = if (busy) 0.5f else 1f }
                        .press(enabled = !busy, scale = 0.95f) { send(s) }
                        .background(c.paper.copy(alpha = 0.6f), CircleShape)
                        .border(1.5.dp, c.line, CircleShape)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    color = c.ink2,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }

        val canSend = text.isNotBlank() && !busy
        Field(
            value = text,
            onValueChange = { text = it },
            placeholder = "Ask about ${item.title}…",
            height = 48.dp,
            endPadding = 48.dp,
            maxLength = 300,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { send(text) }),
            trailing = {
                Box(
                    Modifier
                        .padding(end = 6.dp)
                        .size(36.dp)
                        .graphicsLayer { alpha = if (canSend) 1f else 0.3f }
                        .background(c.accent, RoundedCornerShape(12.dp))
                        .tapArea(enabled = canSend) { send(text) },
                    contentAlignment = Alignment.Center,
                ) { Icon(Lucide.ArrowUp, Color.White, size = 18.dp, strokeWidth = 2.6f) }
            },
        )
    }
}

@Composable
private fun TypingDots() {
    val c = Wl.c
    val t = rememberInfiniteTransition(label = "dots")
    val time by t.animateFloat(0f, 1000f, infiniteRepeatable(tween(1000, easing = LinearEasing)), label = "dots")
    Row(
        Modifier
            .background(c.paper2, RoundedCornerShape(18.dp, 18.dp, 18.dp, 6.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        for (i in 0..2) {
            Box(
                Modifier
                    .size(6.dp)
                    .graphicsLayer {
                        // opacity 0.3 → 1 → 0.3 over 1 s, each dot 0.15 s later
                        val p = (((time - i * 150f) % 1000f) + 1000f) % 1000f / 1000f
                        alpha = 0.3f + 0.7f * (1f - kotlin.math.abs(p * 2f - 1f))
                    }
                    .background(c.ink3, CircleShape),
            )
        }
    }
}

private val BULLET = Regex("""^\s*(?:[-*•]|\d+[.)])\s+(.*)""")
private val BOLD = Regex("""(\*\*[^*]+\*\*)""")

private fun bold(s: String): AnnotatedString = buildAnnotatedString {
    var last = 0
    for (m in BOLD.findAll(s)) {
        append(s.substring(last, m.range.first))
        pushStyle(SpanStyle(fontWeight = W.Bold))
        append(m.value.substring(2, m.value.length - 2))
        pop()
        last = m.range.last + 1
    }
    append(s.substring(last))
}

/** Tiny formatter: **bold** and "- " bullet lines. */
@Composable
private fun Rich(text: String) {
    val c = Wl.c
    val style = sans(14f, lineHeight = 1.625f)
    val raw = text.split("\n")
    val lines = raw.filterIndexed { i, l -> l.isNotBlank() || (i > 0 && raw[i - 1].isNotBlank()) }
    Column {
        for (l in lines) {
            val m = BULLET.find(l)
            when {
                m != null -> Row(Modifier.padding(start = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    T("•", style, color = c.accent)
                    T(bold(m.groupValues[1]), style, color = c.ink)
                }
                l.isNotBlank() -> T(bold(l), style, color = c.ink)
                else -> Spacer(Modifier.height(6.dp))
            }
        }
    }
}
